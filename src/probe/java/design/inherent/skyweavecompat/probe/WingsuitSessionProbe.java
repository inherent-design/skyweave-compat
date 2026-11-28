/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Read-only native operation journal plus explicit owned-fixture arrangement; never a shipping adapter. */
public final class WingsuitSessionProbe {
    private static WingsuitSessionProbe active;
    private final Path root;
    private final JsonObject report = new JsonObject();
    private final JsonArray trace = new JsonArray();
    private final JsonArray cases = new JsonArray();
    private final IdentityHashMap<ItemStack, Integer> sources = new IdentityHashMap<>();
    private MinecraftServer server;
    private ServerPlayer player;
    private String phase = "await-join", mode = "none";
    private int sequence, startedAt, worldTicks, starts, movements, fallEvents, sourceCounter;
    private boolean flew, exhausted, finished, protection, climbing;
    private boolean expectClimbingRetirement;
    private int climbTicks, flyingClimbTicks;
    private int cancelledFalls, fallResults;
    private JsonObject current;

    WingsuitSessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath();
            var marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session"), "Wrong session fixture owner");
            protection = marker.has("safeLanding") && marker.get("safeLanding").getAsBoolean();
            climbing = marker.has("climbing") && marker.get("climbing").getAsBoolean();
            expectClimbingRetirement = marker.has("expectClimbingRetirement") && marker.get("expectClimbingRetirement").getAsBoolean();
            report.addProperty("climbing", climbing);
            check(protection == design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                    design.inherent.skyweavecompat.Feature.PARACHUTIST_SAFE_LANDING), "Actual server landing selection differs");
            report.addProperty("safeLanding", protection);
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked wingsuit session", e); }
        report.addProperty("scope", climbing
                ? "Real integrated or loopback native ladder Jump and flight-into-ladder journal; owned Body-suit survival fixture, no inherited landing or custom-rope acceptance"
                : "Real integrated or loopback client native jump/start/movement/fall journal; owned platform, Body suit, survival/maxhealth100 fixture setup; marked landing policy independently read back");
        report.addProperty("schema", 1);
        report.add("trace", trace); report.add("cases", cases);
        active = this;
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            if (!event.getServer().isDedicatedServer()) return;
            try {
                var marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
                var processRoot = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toRealPath();
                var owned = JsonParser.parseString(Files.readString(processRoot.resolve("owned-startup-fixture.json"))).getAsJsonObject();
                check(owned.get("owner").getAsString().equals("startup_probe.py")
                        && owned.get("artifactSha256").equals(marker.get("productSha256")), "Unmatched dedicated fixture root/product");
                check(event.getServer().getPort() == marker.get("tcpPort").getAsInt(), "Dedicated loopback fixture port mismatch");
                report.addProperty("dedicatedRoot", processRoot.toString());
                report.addProperty("dedicatedPort", event.getServer().getPort());
                report.addProperty("owoDebug", (Boolean)Class.forName("io.wispforest.owo.Owo").getField("DEBUG").get(null));
                var enabled = Class.forName("io.wispforest.owo.network.OwoHandshake").getDeclaredField("ENABLED");
                enabled.setAccessible(true);
                report.addProperty("owoHandshakeEnabled", enabled.getBoolean(null));
                check(enabled.getBoolean(null), "Native library handshake checks must be enabled");
                atomic(root.resolve("wingsuit-server-bootstrap.json"), report);
            } catch (Exception e) { throw new IllegalStateException("Refusing unmarked dedicated wingsuit server", e); }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer joined)) return;
            check(joined.getGameProfile().getName().equals("E0WingProbe"), "Unexpected fixture player");
            check(player == null, "Only one baseline fixture actor is admitted");
            player = joined; server = joined.server;
            report.addProperty("uuid", joined.getUUID().toString());
            report.addProperty("memoryConnection", joined.connection.getConnection().isMemoryConnection());
            phase = "waiting-spawn-grace"; record("login"); write();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() != player) return;
            record("logout"); report.addProperty("nativeLogoutObserved", true);
            if (!finished) {
                finished = true; phase = "interrupted"; report.addProperty("passed", false);
                report.addProperty("error", "Native client disconnected before the fixture completed");
            }
            write();
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Pre event) -> {
            if (event.getEntity() == player && !finished) record("player-tick-pre");
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (event.getEntity() == player && !finished) record("player-tick-post");
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, (LivingFallEvent event) -> {
            if (event.getEntity() != player || finished) return;
            fallEvents++;
            var row = record("fall-event"); row.addProperty("distance", event.getDistance());
            row.addProperty("cancelled", event.isCanceled());

        });
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            if (event.getEntity() != player || finished) return;
            var row = record("damage-post"); row.addProperty("damage", event.getNewDamage());
            row.addProperty("damageType", event.getSource().getMsgId());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            if (server != event.getServer()) return;
            record("server-stopping"); report.addProperty("nativeServerStopping", true); write(); active = null;
        });
    }

    private void tick(MinecraftServer value) {
        if (player == null || server != value || finished) return;
        try {
            check(value.getPlayerCount() == 1 && player.serverLevel() == value.overworld(), "Fixture actor/level changed");
            check(++worldTicks <= 1600, "Session tick bound exceeded");
            if (phase.equals("waiting-spawn-grace") && spawnGrace() <= 0) {
                phase = "ready"; record("native-spawn-grace-ended");
            }
            Path command = root.resolve("wingsuit-command.json");
            if (Files.isRegularFile(command)) {
                check(Files.size(command) < 2048, "Session command bound exceeded");
                var request = JsonParser.parseString(Files.readString(command)).getAsJsonObject();
                if (request.get("sequence").getAsInt() > sequence) {
                    check(request.get("sequence").getAsInt() == sequence + 1, "Nonsequential session request");
                    sequence++;
                    if (request.get("operation").getAsString().equals("start")) begin(request.get("case").getAsString());
                    else {
                        check(request.get("operation").getAsString().equals("finish") && cases.size() == (climbing ? 2 : 3) && phase.equals("landed"), "Unexpected session finish");
                        finished = true; phase = "complete"; report.addProperty("passed", true);
                        write(); return;
                    }
                }
            }
            if (phase.equals("airborne")) {
                boolean flying = WingsuitState.flying(player);
                flew |= flying;
                if (climbing) {
                    if (player.onClimbable()) {
                        climbTicks++;
                        if (flying) flyingClimbTicks++;
                    }
                    int age = server.getTickCount() - startedAt;
                    check(age < 240, "Climbing observation deadline exceeded");
                    if (age >= (mode.equals("ladder-jump") ? 60 : 120)) {
                        check(climbTicks >= 10, "Actual ladder contact was not observed long enough");
                        if (mode.equals("flight-into-ladder")) check(flew && starts > 0, "Original airborne native start was not observed");
                        if (expectClimbingRetirement) check(flyingClimbTicks == 0 && WingsuitState.equipped(player).getDamageValue() == 0,
                                "Connected ladder retained wingsuit flight or wear");
                        current.addProperty("climbTicks", climbTicks);
                        current.addProperty("flyingClimbTicks", flyingClimbTicks);
                        current.addProperty("flew", flew); current.addProperty("startCommands", starts);
                        current.addProperty("suitDamage", WingsuitState.equipped(player).getDamageValue());
                        current.addProperty("movementPackets", movements);
                        cases.add(current); phase = "landed"; record("climbing-observation-complete");
                    }
                    write(); return;
                }
                if (mode.equals("exhausted-after-flight") && flying && player.getFallFlyingTicks() >= 3 && !exhausted) {
                    var suit = WingsuitState.equipped(player);
                    suit.setDamageValue(suit.getMaxDamage() - 2);
                    exhausted = true; record("arrange-native-wear-exhaustion");
                }
                check(server.getTickCount() - startedAt < 400, "Native landing deadline exceeded");
                if (fallEvents > 0 && player.onGround()) {
                    boolean expectedProtection = protection && !mode.equals("never-flew");
                    check(fallEvents == 1 && fallResults == 1 && cancelledFalls == (expectedProtection ? 1 : 0), "Native fall cancellation missing/duplicated");
                    check(expectedProtection ? player.getHealth() == 100 : player.getHealth() < 100,
                            "Native connected landing health differs from selected policy");
                    check(mode.equals("never-flew") ? !flew && starts == 0 : flew && starts > 0, "Native start/flight observation differs");
                    if (mode.equals("exhausted-after-flight")) {
                        var suit = WingsuitState.equipped(player);
                        check(exhausted && !suit.isEmpty() && suit.getDamageValue() == suit.getMaxDamage() - 1,
                                "Native timed exhaustion not observed");
                    }
                    current.addProperty("healthAfter", player.getHealth()); current.addProperty("flew", flew);
                    current.addProperty("startCommands", starts); current.addProperty("movementPackets", movements);
                    current.addProperty("finalFallResults", fallResults);
                    current.addProperty("cancelledFalls", cancelledFalls);
                    current.addProperty("fallEvents", fallEvents); current.addProperty("suitDamage", WingsuitState.equipped(player).getDamageValue());
                    cases.add(current); phase = "landed"; record("landed");
                }
            }
            write();
        } catch (Throwable failure) {
            failure.printStackTrace(); finished = true; phase = "failed";
            report.addProperty("error", failure.toString()); report.addProperty("passed", false); write();
        }
    }

    private void begin(String name) {
        check(phase.equals("ready") || phase.equals("landed"), "Previous case is still active");
        check((climbing ? java.util.List.of("ladder-jump", "flight-into-ladder") : java.util.List.of("never-flew", "severe-flight", "exhausted-after-flight")).get(cases.size()).equals(name), "Unexpected case order");
        mode = name; current = new JsonObject(); current.addProperty("case", name);
        check(spawnGrace() <= 0, "Original spawn protection still active");
        current.addProperty("spawnGraceAtSetup", spawnGrace());
        starts = movements = fallEvents = cancelledFalls = fallResults = 0; flew = exhausted = false;
        climbTicks = flyingClimbTicks = 0;
        player.setGameMode(GameType.SURVIVAL);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100); player.setHealth(100);
        player.stopFallFlying(); player.fallDistance = 0;
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        var body = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks();
        body.extractItem(0, 1, false);
        var suit = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance();
        check(body.insertItem(0, suit, false).isEmpty(), "Native Body suit admission failed");
        check(WingsuitState.equipped(player) == body.getStackInSlot(0), "Native Body source missing");
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            player.serverLevel().setBlock(new BlockPos(x, 100, z), Blocks.STONE.defaultBlockState(), 3);
        if (climbing) for (int y = 101; y <= 200; y++) {
            player.serverLevel().setBlock(new BlockPos(0, y, -1), Blocks.STONE.defaultBlockState(), 3);
            player.serverLevel().setBlock(new BlockPos(0, y, 0), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), 3);
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(.5, climbing ? (name.equals("ladder-jump") ? 140 : 210) : 160, .5, 0, 90);
        player.setOnGround(false); startedAt = server.getTickCount(); phase = "airborne"; record("case-arranged");
    }

    private JsonObject record(String operation) {
        check(trace.size() < 12000, "Native journal bound exceeded");
        var row = new JsonObject(); row.addProperty("operation", operation); row.addProperty("case", mode);
        row.addProperty("serverTick", server == null ? -1 : server.getTickCount());
        if (player != null) {
            var suit = WingsuitState.equipped(player);
            check(sources.size() < 128, "Native source identity bound exceeded");
            int identity = suit.isEmpty() ? 0 : sources.computeIfAbsent(suit, ignored -> ++sourceCounter);
            row.addProperty("source", identity); row.addProperty("suitDamage", suit.getDamageValue());
            row.addProperty("wingFlying", WingsuitState.flying(player)); row.addProperty("fallFlying", player.isFallFlying());
            row.addProperty("onGround", player.onGround()); row.addProperty("y", player.getY());
            row.addProperty("fallDistance", player.fallDistance); row.addProperty("health", player.getHealth());
            row.addProperty("fallFlyingTicks", player.getFallFlyingTicks());
            row.addProperty("spawnGrace", spawnGrace());
            row.addProperty("verticalCollision", player.verticalCollision);
            row.addProperty("verticalCollisionBelow", player.verticalCollisionBelow);
            row.addProperty("horizontalCollision", player.horizontalCollision);
            row.addProperty("velocityY", player.getDeltaMovement().y);
            row.addProperty("onClimbable", player.onClimbable()); row.addProperty("passenger", player.isPassenger());
            row.addProperty("nativeSupport", player.mainSupportingBlockPos.isPresent());
            row.addProperty("supportPosition", player.mainSupportingBlockPos.map(BlockPos::toShortString).orElse(""));
        }
        trace.add(row); return row;
    }

    public static void fallResult(net.minecraft.world.entity.LivingEntity actor, float distance, float multiplier, float[] result) {
        var self = active;
        if (self == null || actor != self.player || !self.player.server.isSameThread() || self.finished) return;
        self.fallResults++;
        if (result == null) self.cancelledFalls++;
        var row = self.record("fall-result");
        row.addProperty("originalDistance", distance); row.addProperty("originalMultiplier", multiplier);
        row.addProperty("finalCancelled", result == null);
        if (result != null) {
            row.addProperty("returnedDistance", result[0]); row.addProperty("returnedMultiplier", result[1]);
        }
    }

    public static void movement(ServerPlayer actor, ServerboundMovePlayerPacket packet, boolean after) {
        var self = active;
        if (self == null || actor != self.player || !actor.server.isSameThread() || self.finished) return;
        if (!after) self.movements++;
        var row = self.record(after ? "move-packet-return" : "move-packet-head");
        row.addProperty("packetOnGround", packet.isOnGround()); row.addProperty("packetY", packet.getY(actor.getY()));
    }

    public static void command(ServerPlayer actor, ServerboundPlayerCommandPacket packet, boolean after) {
        var self = active;
        if (self == null || actor != self.player || !actor.server.isSameThread() || self.finished) return;
        if (!after && packet.getAction() == ServerboundPlayerCommandPacket.Action.START_FALL_FLYING) self.starts++;
        var row = self.record(after ? "command-packet-return" : "command-packet-head");
        row.addProperty("action", packet.getAction().name());
    }

    private void write() {
        try {
            var state = new JsonObject(); state.addProperty("phase", phase); state.addProperty("case", mode);
            state.addProperty("sequence", sequence); state.addProperty("completedCases", cases.size());
            if (player != null) { state.addProperty("y", player.getY()); state.addProperty("wingFlying", WingsuitState.flying(player)); state.addProperty("health", player.getHealth()); state.addProperty("suitDamage", WingsuitState.equipped(player).getDamageValue()); state.addProperty("onClimbable", player.onClimbable()); }
            if (report.has("error")) state.add("error", report.get("error"));
            if (finished || phase.equals("landed")) atomic(root.resolve("wingsuit-server-trace.json"), report);
            atomic(root.resolve("wingsuit-server-state.json"), state);
        } catch (Exception e) { throw new IllegalStateException("Cannot retain session evidence", e); }
    }
    private int spawnGrace() {
        try {
            var field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true); return field.getInt(player);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot observe native spawn grace", e); }
    }
    private static void atomic(Path target, JsonObject value) throws java.io.IOException {
        Path temporary = target.resolveSibling(target.getFileName() + ".pending");
        Files.writeString(temporary, value.toString()); Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
