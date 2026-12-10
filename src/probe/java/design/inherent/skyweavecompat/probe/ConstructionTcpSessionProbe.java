package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** One marked loopback actor and original payload handler. Not a shipping protocol or fake player. */
final class ConstructionTcpSessionProbe {
    private static final BlockPos AT = new BlockPos(6, 83, 0), PAD = new BlockPos(6, 82, 2), FAR_PAD = new BlockPos(0, 82, 2);
    private final List<String> modes;
    private final boolean cnm;
    private final boolean history;
    private ConstructionHistoryTcpJourney historyJourney;
    private final Path root, bench;
    private final JsonObject marker;
    private final JsonArray cases = new JsonArray();
    private final JsonObject report = new JsonObject();
    private MinecraftServer server;
    private ServerPlayer actor;
    private ItemStack tool;
    private JsonObject before;
    private String stage = "joining";
    private int index, ticks, phaseAt, receiptStart;
    private boolean finished;

    ConstructionTcpSessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.constructionTcpRoot")).toRealPath();
            marker = read(root.resolve("pair-request.json"));
            cnm = marker.has("packetFamily") && marker.get("packetFamily").getAsString().equals("cnm");
            history = marker.has("packetFamily") && marker.get("packetFamily").getAsString().equals("effortless");
            require(!marker.has("packetFamily") || cnm || history, "Unknown selected TCP packet family");
            modes = history ? ConstructionHistoryTcpJourney.MODES : cnm ? List.of("ordinary", "stale-menu", "spectator", "unsupported", "negative-index", "ordinary")
                    : List.of("ordinary", "distant", "adventure", "occupied", "unsupported", "ordinary");
            require(marker.get("owner").getAsString().equals("construction7-tcp"), "Foreign construction pair owner");
            require(marker.get("sessionId").getAsString().matches("[0-9a-f]{32}"), "Invalid pair identity");
            bench = Path.of(marker.get("benchRoot").getAsString()).toRealPath();
            require(Files.isRegularFile(bench.resolve("saves/construction-review/.construction7-world.json"), LinkOption.NOFOLLOW_LINKS), "Missing owned review world");
            report.addProperty("sessionId", marker.get("sessionId").getAsString()); report.addProperty("pid", ProcessHandle.current().pid()); report.add("cases", cases);
            report.addProperty("scope", "Actual dedicated loopback actor and native decoded dispatcher before original Chalk packet handler; arranged fixture state. No physical symbol-menu gesture, foreign protection, WAN, or other packet-family acceptance");
            if (cnm) report.addProperty("scope", "Actual dedicated loopback actor and original CNM codec/decoded dispatcher; named held conversion and native refusal controls. No physical shape UI, Effortless, WAN or foreign inventory acceptance");
            if (history) report.addProperty("scope", "Six original Effortless wire operations in one native retained history: place/undo/redo/permission controls. Plain materials only; no named-BE, offsets, physical UI or moving acceptance");
        } catch (Exception e) { throw new IllegalStateException("Construction TCP server admission", e); }
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ServerTickEvent.Post event) {
        if (finished) return;
        server = event.getServer();
        try {
            require(++ticks <= 9000, "Construction TCP server tick deadline"); authorized();
            require(server.isDedicatedServer() && server.getWorldPath(LevelResource.ROOT).toRealPath().equals(bench.resolve("saves/construction-review").toRealPath()), "Foreign world or integrated server");
            require(server.getPlayerCount() <= 1, "Unexpected second connected actor");
            if (stage.equals("joining")) {
                publish("listening", null);
                actor = server.getPlayerList().getPlayerByName("Construction7");
                if (actor == null) return;
                require(!(actor instanceof net.neoforged.neoforge.common.util.FakePlayer), "Fake actor is not TCP coverage");
                var initialInventory = new JsonArray();
                for (int slot = 0; slot < actor.getInventory().getContainerSize(); slot++) {
                    var item = actor.getInventory().getItem(slot); if (item.isEmpty()) continue;
                    var entry = new JsonObject(); entry.addProperty("slot", slot); entry.addProperty("nativeStack", item.save(actor.registryAccess()).toString()); initialInventory.add(entry);
                }
                report.add("initialInventory", initialInventory);
                require(actor.containerMenu.getCarried().isEmpty(), "Owned pair actor cursor is not empty");
                if (marker.has("resumeFromSession")) { require(!cnm && !history, "Selected packet family has no interrupted-fixture recovery"); recoverInterruptedDistantCase(initialInventory); }
                if (!actor.getInventory().isEmpty()) {
                    // First native login grants these two guides. Retire only this exact task actor's known setup.
                    require(actor.getUUID().toString().equals("d0dbff04-d5ec-3771-8227-dfbc45cc6891")
                            && initialInventory.size() == 2
                            && ItemStack.matches(actor.getInventory().getItem(0), new ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("starcatcher:starcatcher_guide"))))
                            && ItemStack.matches(actor.getInventory().getItem(1), new ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("tide:fishing_journal")))), "Owned pair actor has unknown inventory; preserving it");
                    actor.getInventory().clearContent(); actor.inventoryMenu.sendAllDataToRemote();
                    report.addProperty("exactNativeFirstLoginGuidesRetired", true);
                }
                require(actor.isAlive() && actor.getHealth() == 20, "Owned pair actor is not healthy");
                ConstructionTcpWitness.bind(actor.getUUID());
                if (history) historyJourney = new ConstructionHistoryTcpJourney(actor, marker.has("isolateFlatAutoQuests") && marker.get("isolateFlatAutoQuests").getAsBoolean());
                stage = "prepare";
            }
            if (stage.equals("prepare")) {
                if (index == modes.size()) { stage = "done"; publish("done", null); return; }
                if (history) {
                    historyJourney.prepare(index); tool = actor.getMainHandItem();
                    receiptStart = ConstructionTcpWitness.snapshot().size(); before = state(); phaseAt = ticks; stage = "await-payload"; publish("ready", null); return;
                }
                var level = actor.serverLevel();
                for (var p : List.of(AT, AT.below(), PAD, FAR_PAD)) {
                    var cell = dev.tazer.offgrid.world.Cells.get(level, p);
                    require(level.getBlockState(p).isAir() && level.getBlockEntity(p) == null && (cell == null || cell.isEmpty()), "Occupied TCP fixture: " + p);
                }
                require(level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(3)).isEmpty(), "Unexpected TCP station items");
                String mode = modes.get(index);
                actor.setGameMode(mode.equals("spectator") ? GameType.SPECTATOR : mode.equals("adventure") ? GameType.ADVENTURE : GameType.SURVIVAL);
                level.setBlockAndUpdate(PAD, Blocks.SMOOTH_STONE.defaultBlockState()); level.setBlockAndUpdate(FAR_PAD, Blocks.SMOOTH_STONE.defaultBlockState());
                if (!cnm && !mode.equals("unsupported")) level.setBlockAndUpdate(AT.below(), Blocks.SMOOTH_STONE.defaultBlockState());
                if (!cnm && mode.equals("occupied")) level.setBlockAndUpdate(AT, Blocks.STONE.defaultBlockState());
                actor.connection.teleport(mode.equals("distant") ? .5 : 6.5, 83, 2.5, 180, 0);
                if (cnm) {
                    tool = new ItemStack(mode.equals("unsupported") ? BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("sim_copycats:heavy_copycat")) : net.minecraft.world.item.Items.OAK_PLANKS, 7);
                    require(!tool.isEmpty(), "Selected CNM specimen absent"); tool.set(DataComponents.CUSTOM_NAME, Component.literal("construction-tcp-material"));
                } else {
                    var chalk = BuiltInRegistries.ITEM.stream().filter(i -> i.getClass().getName().equals("io.github.mortuusars.chalk.world.item.ChalkItem")).findFirst().orElseThrow();
                    tool = new ItemStack(chalk); tool.set(DataComponents.CUSTOM_NAME, Component.literal("construction-tcp-chalk"));
                }
                actor.getInventory().selected = 0; actor.setItemInHand(InteractionHand.MAIN_HAND, tool); actor.inventoryMenu.sendAllDataToRemote(); actor.connection.send(new ClientboundSetCarriedItemPacket(0));
                receiptStart = ConstructionTcpWitness.snapshot().size(); before = state(); phaseAt = ticks; stage = "await-payload"; publish("ready", null); return;
            }
            if (stage.equals("await-payload")) {
                int received = ConstructionTcpWitness.snapshot().size() - receiptStart;
                require(ticks - phaseAt <= 400, history ? "Native Effortless payload did not arrive" : cnm ? "Native CNM payload did not arrive" : "Native Chalk payload did not arrive");
                if (received == 0) return;
                require(received == 1, "Duplicate native construction payload");
                String mode = modes.get(index); var after = state(); boolean ordinary = mode.equals("ordinary");
                if (history) historyJourney.verify(index, before);
                else if (cnm) {
                    var held = actor.getMainHandItem();
                    require(held.is(ordinary ? net.minecraft.world.item.Items.OAK_SLAB : tool.getItem()) && held.getCount() == 7
                            && held.getComponentsPatch().equals(tool.getComponentsPatch()), "CNM native material/components/count outcome differs: " + mode);
                    require(levelTargetEmpty(), "CNM inventory operation changed world target");
                } else {
                    require(after.get("mark").getAsBoolean() == ordinary, "Native Chalk placement policy differs: " + mode);
                    require(tool.getDamageValue() == (ordinary ? 1 : 0), "Native Chalk durability policy differs: " + mode);
                }
                if (!history) require(ordinary || before.get("block").equals(after.get("block")), "Rejected payload changed target");
                require(actor.getHealth() == 20 && actor.isAlive(), "TCP case injured actor");
                var row = new JsonObject(); row.addProperty("ordinal", index); row.addProperty("mode", mode); row.add("before", before); row.add("after", after);
                row.add("nativeHandlerEntry", ConstructionTcpWitness.snapshot().get(receiptStart)); row.addProperty("passed", true); cases.add(row);
                stage = "await-client"; phaseAt = ticks; publish("observed", row); return;
            }
            if (stage.equals("await-client")) {
                require(ticks - phaseAt <= 400, "Client did not observe native result");
                Path path = root.resolve("client-ack.json"); if (!Files.isRegularFile(path)) return;
                var ack = read(path); require(ack.get("sessionId").equals(marker.get("sessionId")), "Foreign client acknowledgement");
                if (ack.get("ordinal").getAsInt() != index) return;
                require(ack.get("tcp").getAsBoolean() && ack.get("block").equals(state().get("block")) && ack.get("damage").getAsInt() == tool.getDamageValue()
                        && (!(cnm || history) || ack.get("heldStack").equals(state().get("heldStack")))
                        && (!history || ack.get("nativeState").equals(state().get("nativeState"))), "Client projection differs from server");
                cases.get(index).getAsJsonObject().add("client", ack); retire(); index++; stage = "prepare"; return;
            }
            if (stage.equals("done")) {
                if (server.getPlayerCount() != 0) return;
                report.addProperty("passed", true); report.addProperty("closedConnections", true); finish(null);
            }
        } catch (Throwable error) { finish(error); }
    }

    private void recoverInterruptedDistantCase(JsonArray initialInventory) throws Exception {
        String previousPair = marker.has("resumeFromPair") ? marker.get("resumeFromPair").getAsString() : "tcp-pair-0003";
        require(previousPair.equals("tcp-pair-0003") || previousPair.equals("tcp-pair-0005"), "Unknown interrupted pair locator");
        Path priorRoot = root.resolveSibling(previousPair);
        var prior = read(priorRoot.resolve("server-result.json")); var previous = read(priorRoot.resolve("server-state.json"));
        require(marker.get("resumeFromSession").equals(prior.get("sessionId")) && previous.get("sessionId").equals(prior.get("sessionId"))
                && !prior.get("passed").getAsBoolean() && prior.get("error").getAsString().equals("java.lang.IllegalStateException: Native Chalk payload did not arrive")
                && prior.getAsJsonArray("cases").size() == 1 && prior.getAsJsonArray("nativeHandlerEntries").size() == 1
                && prior.getAsJsonArray("cases").get(0).getAsJsonObject().get("exactFixtureRetired").getAsBoolean()
                && previous.get("ordinal").getAsInt() == 1 && previous.get("phase").getAsString().equals("ready") && previous.get("mode").getAsString().equals("distant"), "Unknown interrupted TCP session");
        var expected = new ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("chalk:chalk")));
        expected.set(DataComponents.CUSTOM_NAME, Component.literal("construction-tcp-chalk"));
        require(actor.getUUID().toString().equals("d0dbff04-d5ec-3771-8227-dfbc45cc6891") && initialInventory.size() == 1
                && ItemStack.matches(actor.getInventory().getItem(0), expected) && actor.getInventory().selected == 0
                && actor.position().distanceTo(new net.minecraft.world.phys.Vec3(.5, 83, 2.5)) < .01
                && actor.isAlive() && actor.getHealth() == 20 && actor.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "Interrupted TCP actor differs; preserving custody");
        var level = actor.serverLevel(); require(level.getBlockState(AT).isAir(), "Interrupted TCP target changed");
        for (var p : List.of(AT, AT.below(), PAD, FAR_PAD)) {
            var cell = dev.tazer.offgrid.world.Cells.get(level, p);
            require(level.getBlockEntity(p) == null && (cell == null || cell.isEmpty())
                    && (p.equals(AT) || level.getBlockState(p).is(Blocks.SMOOTH_STONE)), "Interrupted TCP station differs: " + p);
        }
        require(level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(3)).isEmpty(), "Interrupted TCP items remain");
        report.add("exactInterruptedFixtureInventoryRetired", initialInventory.deepCopy()); report.add("interruptedSourceSession", prior.get("sessionId"));
        actor.getInventory().clearContent(); actor.inventoryMenu.sendAllDataToRemote();
        for (var p : List.of(AT.below(), PAD, FAR_PAD)) level.removeBlock(p, false);
    }

    private JsonObject state() {
        if (historyJourney != null) return historyJourney.state();
        var row = new JsonObject(); var level = actor.serverLevel(); var state = level.getBlockState(AT);
        row.addProperty("block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()); row.addProperty("mark", state.getBlock().getClass().getName().equals("io.github.mortuusars.chalk.world.block.MarkBlock"));
        row.addProperty("tool", BuiltInRegistries.ITEM.getKey(tool.getItem()).toString()); row.addProperty("damage", tool.getDamageValue());
        row.addProperty("components", tool.getComponentsPatch().toString()); row.addProperty("health", actor.getHealth()); row.addProperty("actor", actor.getUUID().toString());
        row.addProperty("heldStack", actor.getMainHandItem().isEmpty() ? "empty" : actor.getMainHandItem().save(actor.registryAccess()).toString());
        row.addProperty("gameMode", actor.gameMode.getGameModeForPlayer().getName()); row.addProperty("targetLoaded", level.hasChunkAt(AT)); return row;
    }

    private boolean levelTargetEmpty() { return actor.serverLevel().getBlockState(AT).isAir() && actor.serverLevel().getBlockEntity(AT) == null; }

    private void retire() {
        if (history) {
            historyJourney.boundary(index == modes.size() - 1);
            cases.get(index).getAsJsonObject().addProperty("typedJourneyBoundaryVerified", true);
            cases.get(index).getAsJsonObject().addProperty("exactFixtureRetired", index == modes.size() - 1);
            return;
        }
        var level = actor.serverLevel();
        require((cnm || actor.getMainHandItem() == tool) && actor.getInventory().items.stream().filter(s -> !s.isEmpty()).count() == 1 && actor.containerMenu.getCarried().isEmpty(), "TCP custody changed before reset");
        if (cnm) require(state().get("heldStack").equals(cases.get(index).getAsJsonObject().getAsJsonObject("after").get("heldStack")), "CNM material changed after client acknowledgement");
        var target = level.getBlockState(AT);
        require(target.isAir() || target.is(Blocks.STONE) || target.getBlock().getClass().getName().equals("io.github.mortuusars.chalk.world.block.MarkBlock"), "Unexpected TCP target before reset");
        level.removeBlock(AT, false);
        for (var p : List.of(AT.below(), PAD, FAR_PAD)) { var s = level.getBlockState(p); require(s.isAir() || s.is(Blocks.SMOOTH_STONE), "TCP support changed"); level.removeBlock(p, false); }
        actor.getInventory().clearContent(); actor.setGameMode(GameType.SURVIVAL); actor.connection.teleport(.5, 82, 2.5, 0, 0); actor.inventoryMenu.sendAllDataToRemote();
        cases.get(index).getAsJsonObject().addProperty("exactFixtureRetired", true);
    }

    private void publish(String phase, JsonObject observation) throws Exception {
        var value = new JsonObject(); value.addProperty("sessionId", marker.get("sessionId").getAsString()); value.addProperty("pid", ProcessHandle.current().pid());
        value.addProperty("ordinal", index); value.addProperty("phase", phase);
        if (index < modes.size()) value.addProperty("mode", modes.get(index));
        if (actor != null && tool != null) value.add("state", state()); if (observation != null) value.add("observation", observation);
        write(root.resolve("server-state.json"), value);
    }

    private void authorized() throws Exception {
        var lease = read(root.resolve("desktop-control.json"));
        require(lease.get("sessionId").equals(marker.get("sessionId")) && lease.get("allowed").getAsBoolean() && lease.get("expiresEpochMillis").getAsLong() > System.currentTimeMillis(), "Construction TCP desktop access expired");
    }
    private void finish(Throwable error) {
        if (finished) return; finished = true;
        try { if (error != null) { report.addProperty("passed", false); report.addProperty("error", error.toString()); } report.add("nativeHandlerEntries", ConstructionTcpWitness.snapshot()); write(root.resolve("server-result.json"), report); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
        finally { if (server != null) server.halt(false); }
    }
    private static JsonObject read(Path path) throws Exception { require(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Files.size(path) <= 8192, "Missing bounded regular fixture JSON: " + path.getFileName()); return JsonParser.parseString(Files.readString(path)).getAsJsonObject(); }
    private static void write(Path path, JsonObject value) throws Exception { var next = path.resolveSibling(path.getFileName() + ".tmp"); Files.writeString(next, value + "\n"); Files.move(next, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
