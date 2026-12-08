/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.b1n_ry.yigd.block.entity.GraveBlockEntity;
import com.b1n_ry.yigd.components.GraveComponent;
import com.b1n_ry.yigd.config.YigdConfig;
import com.b1n_ry.yigd.data.DeathInfoManager;
import com.b1n_ry.yigd.data.GraveStatus;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native death and TCP claim observer. File commands arrange the case, never restore the grave. */
final class GraveRecoverySessionProbe {
    private final Path root = Path.of(System.getProperty("neighbors.probe.graveRoot"));
    private final JsonObject marker, report = new JsonObject();
    private ServerPlayer actor;
    private GraveComponent grave;
    private ItemStack sword;
    private int ticks, sequence, phaseAt, expectedXp;
    private String phase = "joining";
    private boolean finished;
    private GraveRecoveryScene scene;
    private int acquiredCobble, publishedCobbleOverflow;

    interface GraveRecoveryScene {
        void arrange(ServerPlayer actor);
        boolean supported(ServerPlayer actor);
        net.minecraft.world.phys.Vec3 claimPoint(GraveComponent grave);
    }

    GraveRecoverySessionProbe() {
        try {
            marker = JsonParser.parseString(Files.readString(root.resolve("grave-client-fixture.json"))).getAsJsonObject();
            require(marker.get("owner").getAsString().equals("skyweave-grave-session"), "Wrong grave fixture owner");
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) -> {
            if (actor != null && event.getLevel() == actor.serverLevel() && event.getEntity() instanceof ItemEntity item
                    && item.getItem().is(Items.COBBLESTONE)) publishedCobbleOverflow += item.getItem().getCount();
        });
    }

    private void tick(ServerTickEvent.Post event) {
        if (finished) return;
        var server = event.getServer();
        try {
            require(++ticks < 1800, "Grave TCP fixture timed out at " + phase);
            var player = server.getPlayerList().getPlayerByName("Development");
            if (player == null && server.getPlayerCount() == 1) player = server.getPlayerList().getPlayers().getFirst();
            if (actor == null && player != null) {
                actor = player;
                require(!YigdConfig.getConfig().inventoryConfig.itemLoss.enabled, "Native random item loss must remain disabled");
                require(YigdConfig.getConfig().graveConfig.generateOnLastGroundPos, "Native last-ground policy not loaded");
                require(YigdConfig.getConfig().graveConfig.generateGraveInVoid, "Native void policy not loaded");
                actor.setGameMode(GameType.SURVIVAL);
                actor.getInventory().clearContent();
                var level = actor.serverLevel();
                for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
                    level.setBlockAndUpdate(new BlockPos(x, 100, z), Blocks.STONE.defaultBlockState());
                actor.connection.teleport(.5, 101.5, .5, 0, 0);
                if (marker.has("construct") && marker.get("construct").getAsBoolean()) {
                    scene = new SableGraveRecoveryScene();
                    scene.arrange(actor);
                }
                sword = new ItemStack(Items.DIAMOND_SWORD);
                sword.set(DataComponents.CUSTOM_NAME, Component.literal("TCP restored sword"));
                sword.setDamageValue(71);
                actor.getInventory().setItem(9, sword.copy());
                actor.getInventory().setItem(11, new ItemStack(Items.DIAMOND, 7));
                if (overflow()) actor.getInventory().setItem(8, new ItemStack(Items.GOLD_INGOT, 2));
                actor.getInventory().armor.set(0, new ItemStack(Items.IRON_BOOTS));
                actor.giveExperiencePoints(280);
                expectedXp = actor.getExperienceReward(level, null);
                actor.inventoryMenu.broadcastFullState();
                phase = "settling"; phaseAt = ticks;
            }
            if (actor == null) return;
            if (player != null && player.getUUID().equals(actor.getUUID())) actor = player; // Original respawn replaces the actor.
            if (phase.equals("settling") && ticks - phaseAt >= 40) {
                require(scene == null ? actor.onGround() && Math.abs(actor.getY() - 101) < .01 : scene.supported(actor),
                        "No actual selected island/construct collision support");
                phase = "ready";
            }
            Path command = root.resolve("grave-command.json");
            if (Files.isRegularFile(command)) {
                require(Files.size(command) < 4096, "Grave command exceeds bound");
                var value = JsonParser.parseString(Files.readString(command)).getAsJsonObject();
                require(value.get("nonce").equals(marker.get("nonce")), "Foreign grave command nonce");
                int next = value.get("sequence").getAsInt();
                if (next > sequence) {
                    require(next == sequence + 1, "Out-of-order grave command");
                    sequence = next;
                    switch (value.get("operation").getAsString()) {
                        case "die" -> {
                            require(phase.equals("ready"), "Death arrangement lost its owner");
                            actor.teleportTo(actor.serverLevel(), 30, actor.level().getMinBuildHeight() - 90, 30, 0, 0);
                            phase = "dying"; phaseAt = ticks;
                        }
                        case "pickup" -> {
                            require(phase.equals("claimed"), "Pickup control preceded native claim");
                            require(!overflow(), "Overflow control must not overwrite acquired inventory");
                            actor.getInventory().setItem(10, new ItemStack(Items.EMERALD, 3));
                            actor.inventoryMenu.broadcastFullState();
                            phase = "pickup"; phaseAt = ticks;
                        }
                        case "overflow" -> {
                            require(overflow() && phase.equals("claimed"), "Wrong overflow control phase");
                            phase = "pickup"; phaseAt = ticks;
                        }
                        case "finish" -> {
                            require(phase.equals("pickup") && ticks - phaseAt >= 40, "Pickup control not observed long enough");
                            report.addProperty("restoredSlotRetained", ItemStack.matches(sword, actor.getInventory().getItem(9)));
                            var inventory = inventory();
                            report.add("claimedInventory", inventory);
                            var drops = new com.google.gson.JsonArray();
                            for (var entity : actor.serverLevel().getAllEntities()) if (entity instanceof ItemEntity item)
                                drops.add(item.getItem().save(actor.registryAccess()).toString());
                            report.add("loadedWorldItemDrops", drops);
                            report.addProperty("inventorySwordCount", actor.getInventory().countItem(Items.DIAMOND_SWORD));
                            report.addProperty("inventoryDiamondCount", actor.getInventory().countItem(Items.DIAMOND));
                            if (overflow()) {
                                int dropped = actor.serverLevel().getEntitiesOfClass(ItemEntity.class, actor.getBoundingBox().inflate(16)).stream()
                                        .filter(item -> item.getItem().is(Items.COBBLESTONE)).mapToInt(item -> item.getItem().getCount()).sum();
                                int cursor = actor.containerMenu.getCarried().is(Items.COBBLESTONE) ? actor.containerMenu.getCarried().getCount() : 0;
                                require(publishedCobbleOverflow > 0, "No actual native overflow item publication observed");
                                require(actor.getInventory().countItem(Items.COBBLESTONE) + cursor + dropped == acquiredCobble,
                                        "Acquired inventory/overflow/cursor custody differs");
                                require(actor.getInventory().countItem(Items.GOLD_INGOT) == 2, "Additional grave gold was not restored");
                                report.addProperty("acquiredCobblestone", acquiredCobble);
                                report.addProperty("publishedCobblestoneOverflow", publishedCobbleOverflow);
                                report.addProperty("retainedCobblestoneDrops", dropped);
                            }
                            if (marker.get("repair").getAsBoolean()) {
                                require(actor.getInventory().countItem(Items.DIAMOND_SWORD) == 1, "Restored sword custody differs");
                                require(actor.getInventory().countItem(Items.DIAMOND) == 7, "Diamond custody differs");
                                require(actor.getInventory().armor.getFirst().is(Items.IRON_BOOTS), "Native armor restoration differs");
                                require(actor.totalExperience == expectedXp, "Native XP claim policy differs");
                            }
                            require(grave.getStatus() == GraveStatus.CLAIMED, "Native claim status differs");
                            // YiGD intentionally retains the inventory in its historical backup.
                            // Claim authority, rather than an empty backup, defines custody.
                            require(grave.claim(actor, actor.serverLevel(), Blocks.AIR.defaultBlockState(), grave.getPos(), ItemStack.EMPTY)
                                    == net.minecraft.world.InteractionResult.FAIL, "Claimed backup was redeemable twice");
                            require(inventory.equals(inventory()), "Refused repeat claim changed inventory or XP custody");
                            report.addProperty("historicalBackupRetained", !grave.getInventoryComponent().isEmpty());
                            report.addProperty("repeatClaimRefusedWithoutMutation", true);
                            require(!marker.get("repair").getAsBoolean() || actor.serverLevel().getEntitiesOfClass(ItemEntity.class, actor.getBoundingBox().inflate(8)).stream()
                                    .noneMatch(e -> e.getItem().is(Items.DIAMOND) || e.getItem().is(Items.DIAMOND_SWORD)), "Unexpected valuable drops");
                            report.addProperty("expectedVanillaXp", expectedXp);
                            report.addProperty("claimedXp", actor.totalExperience);
                            report.addProperty("passed", true);
                            finish(server);
                        }
                        default -> throw new IllegalArgumentException("Unknown grave fixture operation");
                    }
                }
            }
            if (phase.equals("dying") && !actor.isAlive()) {
                grave = DeathInfoManager.INSTANCE.getBackupData(new ResolvableProfile(actor.getGameProfile())).getLast();
                require(grave.getExpComponent().getStoredXp() == expectedXp, "Stored native death XP differs");
                phase = "respawning";
            }
            if (phase.equals("respawning") && actor.isAlive()
                    && actor.serverLevel().getBlockEntity(grave.getPos()) instanceof GraveBlockEntity be) {
                require(be.getGraveId().equals(grave.getGraveId()), "Physical grave identity differs");
                if (scene == null) require(grave.getPos().getY() >= 101 && grave.getPos().distSqr(new BlockPos(0, 101, 0)) < 100,
                        "Ordinary island grave did not use native last ground");
                report.addProperty("graveId", grave.getGraveId().toString());
                report.addProperty("gravePosition", grave.getPos().toShortString());
                report.addProperty("nativeVoidDeathAndLastGround", scene == null);
                report.addProperty("nativeConstructSupportAndPlacement", scene != null);
                if (overflow()) {
                    // Native newly acquired inventory competes with grave-priority restoration.
                    // Keep the two original empty locks empty until the actual claim.
                    for (int slot = 0; slot < 36; slot++) if (slot != 9 && slot != 10 && actor.getInventory().getItem(slot).isEmpty()) {
                        actor.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64)); acquiredCobble += 64;
                    }
                    actor.inventoryMenu.broadcastFullState();
                }
                var point = scene == null ? grave.getPos().getCenter() : scene.claimPoint(grave);
                actor.connection.teleport(point.x, point.y - .5, point.z + 2.5, 180, 25);
                if (scene != null) {
                    com.b1n_ry.yigd.util.GraveCompassHelper.giveCompass(actor, grave.getGraveId(), grave.getPos(), actor.level().dimension());
                    report.addProperty("claimWorldTarget", point.toString());
                    phase = "projecting"; phaseAt = ticks;
                } else phase = "claim-ready";
            }
            if (phase.equals("projecting") && ticks - phaseAt >= 25) {
                var compass = actor.getInventory().items.stream().filter(stack -> stack.is(Items.COMPASS)
                        && grave.getGraveId().equals(stack.get(com.b1n_ry.yigd.Yigd.GRAVE_ID))).findFirst().orElseThrow();
                require(compass.get(com.b1n_ry.yigd.Yigd.GRAVE_LOCATION).pos().equals(BlockPos.containing(scene.claimPoint(grave))),
                        "Native tracked compass exposed the physical plot instead of its world target");
                report.addProperty("nativeCompassProjectedToWorld", true);
                phase = "claim-ready";
            }
            if (phase.equals("claim-ready") && grave.getStatus() == GraveStatus.CLAIMED) {
                phase = "claimed"; phaseAt = ticks;
            }
            publish();
        } catch (Throwable failure) {
            failure.printStackTrace(); report.addProperty("error", failure.toString()); report.addProperty("passed", false);
            finish(server);
        }
    }

    private void publish() throws java.io.IOException {
        var value = new JsonObject(); value.addProperty("phase", phase); value.addProperty("sequence", sequence);
        if (grave != null) {
            value.addProperty("x", grave.getPos().getX()); value.addProperty("y", grave.getPos().getY()); value.addProperty("z", grave.getPos().getZ());
            var point = scene == null ? grave.getPos().getCenter() : scene.claimPoint(grave);
            value.addProperty("aimX", point.x); value.addProperty("aimY", point.y); value.addProperty("aimZ", point.z);
        }
        var pending = root.resolve("grave-state.pending"); Files.writeString(pending, value.toString());
        Files.move(pending, root.resolve("grave-state.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }

    private JsonObject inventory() {
        var value = new JsonObject(); var slots = new com.google.gson.JsonArray();
        for (int i = 0; i < actor.getInventory().getContainerSize(); i++) {
            var stack = actor.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            var row = new JsonObject(); row.addProperty("slot", i); row.addProperty("stack", stack.save(actor.registryAccess()).toString()); slots.add(row);
        }
        value.add("slots", slots); value.addProperty("cursor", actor.containerMenu.getCarried().isEmpty() ? "empty" : actor.containerMenu.getCarried().save(actor.registryAccess()).toString());
        value.addProperty("xp", actor.totalExperience); return value;
    }

    private boolean overflow() { return marker.has("overflow") && marker.get("overflow").getAsBoolean(); }

    private void finish(net.minecraft.server.MinecraftServer server) {
        finished = true;
        try { Files.writeString(root.resolve("grave-server-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        // Client reads the final report and closes; the wrapper owns normal server shutdown.
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
