/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.github.ysbbbbbb.kaleidoscopecookery.api.event.SickleHarvestEvent;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

/** Original client Use, native server packet and area sweep over arranged fixture plants. */
final class ClientCookerySickleProbe {
    private record Plant(String name, String id, int x, int z, boolean mature) {
        BlockPos pos() { return BASE.offset(x, 0, z); }
    }
    private static final Minecraft MC = Minecraft.getInstance();
    private static final BlockPos BASE = new BlockPos(0, 81, 0);
    private static final List<Plant> PLANTS = List.of(
            new Plant("mature-berry", "minecraft:sweet_berry_bush", 1, 1, true),
            new Plant("immature-berry", "minecraft:sweet_berry_bush", -1, 1, false),
            new Plant("chili", "kaleidoscope_cookery:chili_crop", 2, 0, true),
            new Plant("tea", "kaleidoscope_cookery:tea_tree", -2, 0, true),
            new Plant("wheat", "minecraft:wheat", 1, -1, true),
            new Plant("flower", "minecraft:dandelion", -1, -1, true),
            new Plant("blacklisted-stem", "minecraft:melon_stem", 2, -1, true),
            new Plant("canceled-berry", "minecraft:sweet_berry_bush", -2, -1, true));
    private static final Map<String, Integer> HARVESTS = new LinkedHashMap<>();
    private static final JsonArray LOOT = new JsonArray();
    private static final java.util.Set<java.util.UUID> DROP_IDS = new java.util.HashSet<>();
    private static volatile boolean active;
    private static boolean armed, repaired, used, waitingForCapture, captured;
    private static int ticks, frames, useFrame, nativeUses;
    private static java.util.UUID actor;
    private static ServerPlayer serverPlayer;
    private static ItemStack serverTool;
    private static JsonObject proof, afterUse;
    private static CompletableFuture<JsonObject> pending;
    static {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (SickleHarvestEvent event) -> {
            if (!owns(event.getEntity()) || !armed) return;
            check(event.getSickle() == serverTool, "Native sweep replaced the held tool");
            PLANTS.stream().filter(p -> p.pos().equals(event.getHarvestPos())).findFirst()
                    .ifPresent(p -> HARVESTS.merge(p.name, 1, Integer::sum));
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, (SickleHarvestEvent event) -> {
            if (owns(event.getEntity()) && armed && event.getHarvestPos().equals(PLANTS.get(7).pos())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,
                (net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) -> {
                    if (owns(event.getEntity()) && armed && event.getPos().equals(BASE)
                            && event.getHand() == InteractionHand.MAIN_HAND) nativeUses++;
                });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,
                (net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) -> {
                    if (!active || !armed || serverPlayer == null || event.getLevel() != serverPlayer.level()
                            || !(event.getEntity() instanceof ItemEntity item)) return;
                    PLANTS.stream().filter(p -> p.pos().getX() == item.blockPosition().getX()
                            && p.pos().getZ() == item.blockPosition().getZ() && Math.abs(item.getY() - BASE.getY()) < 2)
                            .findFirst().ifPresent(p -> {
                                check(DROP_IDS.add(item.getUUID()), "Native item publication counted twice");
                                var row = new JsonObject();row.addProperty("plant", p.name);row.addProperty("entity", item.getUUID().toString());
                                row.add("item", stack(item.getItem(), serverPlayer.registryAccess()));LOOT.add(row);
                            });
                });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) -> {
            if (active && armed && nativeUses > 0 && afterUse == null && event.getServer() == serverPlayer.server)
                afterUse = observe();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            if (active && MC.screen == null) frames++;
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> {
            if (!active) return;
            try { tick(); }
            catch (Throwable failure) { active = false;proof.addProperty("status", "FAIL");proof.addProperty("error", failure.toString());write(); }
        });
    }
    static void start(String mode) throws Exception {
        check(!active && List.of("original", "repaired").contains(mode), "Explicit nonoverlapping sickle expectation required");
        var marker = MC.gameDirectory.toPath().resolve("misc-review-fixture.json");
        check(JsonParser.parseString(Files.readString(marker)).getAsJsonObject().get("owner").getAsString().equals("portfolio8-sickle-player"), "Wrong sickle fixture owner");
        check(MC.getSingleplayerServer() != null && MC.player != null && MC.level != null && MC.screen == null, "Owned integrated player required");
        repaired = mode.equals("repaired");
        check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.COOKERY_SICKLE) == repaired, "Loaded sickle choice differs");
        proof = new JsonObject();proof.addProperty("status", "RUNNING");proof.addProperty("mode", mode);
        proof.addProperty("scope", "Original client Use on the actual crosshair solid block, native integrated server packet and area sweep; real player, eight arranged plant controls, original item publications/cost/cooldown and synchronized blocks. No OS button, TCP, protection-plugin or whole-pack acceptance.");
        actor = MC.player.getUUID();ticks = frames = useFrame = 0;armed = used = waitingForCapture = captured = false;active = true;
        pending = new CompletableFuture<>();var future = pending;
        MC.getSingleplayerServer().execute(() -> {
            try {
                var server = MC.getSingleplayerServer();check(server != null && server.getPlayerCount() == 1, "Wrong sickle server owner");
                serverPlayer = server.getPlayerList().getPlayer(actor);check(serverPlayer != null && serverPlayer.getGameProfile().getName().equals("ViewerWitness"), "Wrong native sickle actor");
                var level = serverPlayer.serverLevel();armed = false;HARVESTS.clear();LOOT.asList().clear();DROP_IDS.clear();nativeUses = 0;afterUse = null;
                level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, server);
                for (var pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, 3, 4)))
                    level.setBlockAndUpdate(pos, pos.getY() == BASE.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(BASE, Blocks.STONE.defaultBlockState());
                for (var plant : PLANTS) {
                    var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(plant.id));check(block != Blocks.AIR, "Native plant missing: " + plant.id);
                    var state = block.defaultBlockState();var property = state.getBlock().getStateDefinition().getProperty("age");
                    if (property instanceof IntegerProperty age) state = state.setValue(age, plant.mature ? age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElseThrow() : 1);
                    level.setBlockAndUpdate(plant.pos().below(), plant.id.contains("berry") || plant.id.contains("tea") || plant.name.equals("flower")
                            ? Blocks.DIRT.defaultBlockState() : Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
                    level.setBlockAndUpdate(plant.pos(), state);
                    if (plant.name.equals("blacklisted-stem")) check(state.is(com.github.ysbbbbbb.kaleidoscopecookery.init.tag.TagMod.SICKLE_HARVEST_BLACKLIST), "Native blacklist not loaded");
                }
                serverPlayer.setGameMode(GameType.SURVIVAL);serverPlayer.getInventory().clearContent();serverPlayer.getInventory().selected = 0;
                serverTool = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:sickle")));
                serverTool.set(DataComponents.CUSTOM_NAME, Component.literal("Native player sickle"));serverPlayer.getInventory().setItem(0, serverTool);
                serverPlayer.getInventory().setItem(20, new ItemStack(Items.DIAMOND, 7));serverPlayer.inventoryMenu.broadcastFullState();
                serverPlayer.connection.teleport(.5, 81, 3.5, 180, 20);level.setDayTime(6000);level.random.setSeed(1234);
                check(!serverPlayer.getCooldowns().isOnCooldown(serverTool.getItem()), "Sickle starts on cooldown");armed = true;future.complete(observe());
            } catch (Throwable failure) { future.completeExceptionally(failure); }
        });write();
    }
    private static void tick() throws Exception {
        check(MC.isSameThread() && MC.player != null && MC.level != null && !MC.isPaused() && ++ticks < 600, "Sickle actor/deadline changed");
        var lease = JsonParser.parseString(Files.readString(MC.gameDirectory.toPath().resolve("config-review-lease.json"))).getAsJsonObject();
        check(!lease.get("paused").getAsBoolean() && lease.get("validUntilEpochMillis").getAsLong() > System.currentTimeMillis() && MC.isWindowActive(), "Sickle desktop access lost");
        if (!pending.isDone()) return;var state = pending.join();
        if (!used) {
            if (MC.player.isCreative() || frames < 3 || !state.get("tool").equals(stack(MC.player.getMainHandItem(), MC.player.registryAccess()))
                    || !(MC.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(BASE)) return;
            proof.add("before", state);proof.addProperty("actualCrosshair", MC.hitResult.toString());
            proof.addProperty("clientUseResult", MC.gameMode.useItemOn(MC.player, InteractionHand.MAIN_HAND, hit).toString());
            used = true;useFrame = frames;pending = snapshot();write();return;
        }
        if (!state.has("afterUse")) { pending = snapshot();return; }
        var result = state.getAsJsonObject("afterUse");
        if (frames < useFrame + 3) return;
        for (var plant : PLANTS) if (!result.getAsJsonObject("plants").get(plant.name).getAsString().equals(MC.level.getBlockState(plant.pos()).toString())) { pending = snapshot();return; }
        check(result.get("nativeUses").getAsInt() == 1 && result.get("toolDamage").getAsInt() == 1
                && result.get("sameToolIdentity").getAsBoolean() && result.get("cooldown").getAsBoolean(), "Native packet/tool/cooldown differs");
        check(result.get("cargoExact").getAsBoolean(), "Native sickle action changed unrelated cargo");
        var plants = result.getAsJsonObject("plants");
        for (var plant : PLANTS) {
            var actual = MC.level.getBlockState(plant.pos());int age = switch (plant.name) {
                case "mature-berry" -> repaired ? 1 : -1;
                case "immature-berry" -> repaired ? 1 : -1;
                case "chili" -> repaired ? 5 : 0;
                case "tea" -> repaired ? 3 : 0;
                case "wheat" -> 0;
                case "blacklisted-stem" -> 7;
                case "canceled-berry" -> 3;
                default -> -1;
            };
            check(age < 0 ? actual.isAir() : BuiltInRegistries.BLOCK.getKey(actual.getBlock()).toString().equals(plant.id)
                    && actual.getValue((IntegerProperty) actual.getBlock().getStateDefinition().getProperty("age")) == age, "Native sickle regrowth differs: " + plant.name + "=" + actual);
            int events = result.getAsJsonObject("harvestEvents").has(plant.name) ? result.getAsJsonObject("harvestEvents").get(plant.name).getAsInt() : 0;
            check(events == (plant.name.equals("blacklisted-stem") ? 0 : 1), "Native area/blacklist event count differs: " + plant.name);
        }
        check(result.getAsJsonArray("loot").size() > 0 && plants.size() == PLANTS.size(), "No native item publications or plant coverage");
        proof.add("serverAfter", result);proof.addProperty("clientPlantsSynchronized", true);
        if (!captured) { waitingForCapture = true;proof.addProperty("awaitingCapture", true);write();return; }
        proof.addProperty("status", "PASS");proof.addProperty("nativeUses", 1);proof.addProperty("nativeWorldFrames", frames);active = false;write();
    }
    static void continueAfterCapture() { check(active && waitingForCapture, "No sickle capture barrier");captured = true;waitingForCapture = false;proof.addProperty("awaitingCapture", false);write(); }
    private static CompletableFuture<JsonObject> snapshot() {
        var future = new CompletableFuture<JsonObject>();MC.getSingleplayerServer().execute(() -> {
            try { var row = new JsonObject();if (afterUse != null) row.add("afterUse", afterUse.deepCopy());future.complete(row); }
            catch (Throwable failure) { future.completeExceptionally(failure); }
        });return future;
    }
    private static JsonObject observe() {
        var row = new JsonObject();var plants = new JsonObject();for (var plant : PLANTS) plants.addProperty(plant.name, serverPlayer.level().getBlockState(plant.pos()).toString());row.add("plants", plants);
        row.add("tool", stack(serverPlayer.getMainHandItem(), serverPlayer.registryAccess()));row.addProperty("toolDamage", serverPlayer.getMainHandItem().getDamageValue());row.addProperty("sameToolIdentity", serverPlayer.getMainHandItem() == serverTool);
        row.addProperty("nativeUses", nativeUses);row.addProperty("cooldown", serverPlayer.getCooldowns().isOnCooldown(serverTool.getItem()));row.addProperty("cargoExact", ItemStack.matches(serverPlayer.getInventory().getItem(20), new ItemStack(Items.DIAMOND, 7)));
        var events = new JsonObject();HARVESTS.forEach(events::addProperty);row.add("harvestEvents", events);row.add("loot", LOOT.deepCopy());return row;
    }
    private static boolean owns(net.minecraft.world.entity.player.Player player) { return active && serverPlayer != null && player == serverPlayer && player.getUUID().equals(actor) && !player.level().isClientSide(); }
    private static com.google.gson.JsonElement stack(ItemStack value, net.minecraft.core.HolderLookup.Provider registry) { return ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registry), value).getOrThrow(); }
    private static void write() { try { ProbeStateFiles.write(MC.gameDirectory.toPath().resolve("cookery-sickle-player-proof.json"), proof.toString()); } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); } }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
