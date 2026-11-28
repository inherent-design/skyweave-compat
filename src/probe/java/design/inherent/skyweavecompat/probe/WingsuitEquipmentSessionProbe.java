/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitRig;
import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Actual connected player and native Use journal; mutation is limited to explicit owned-case setup. */
public final class WingsuitEquipmentSessionProbe {
    private static WingsuitEquipmentSessionProbe active;
    private static final List<String> MODES = List.of("main-body", "main-pass-off-potion", "off-body-swap", "retired-main-off-potion", "main-potion-off-wing", "retired-drink-off-potion", "cancelled-pass-wing", "cancelled-fail-wing");
    private final Path root;
    private final JsonObject report = new JsonObject();
    private final JsonArray cases = new JsonArray(), calls = new JsonArray(), events = new JsonArray();
    private final boolean bodyOnly, drinkRemoval;
    private ServerPlayer player;
    private MinecraftServer server;
    private String phase = "await-join", mode = "none", equipControl;
    private int sequence, worldTicks, startedAt, lastReturnTick;
    private boolean desiredCrouch, finished, admittedDedicated;
    private JsonObject before, expected, current;
    private final List<InteractionHand> returns = new ArrayList<>();
    private final List<InteractionResult> outcomes = new ArrayList<>();
    private final List<Boolean> usingAtReturn = new ArrayList<>();

    WingsuitEquipmentSessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath();
            var marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session") && marker.get("equipment").getAsBoolean(), "Wrong equipment session owner");
            check(marker.get("equipmentCaseCount").getAsInt() == MODES.size(), "Declared server equipment case roster differs");
            bodyOnly = marker.get("wingsuitOnly").getAsBoolean();
            drinkRemoval = marker.get("drinkRemoval").getAsBoolean();
            check(bodyOnly == design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_WINGSUIT_ONLY), "Actual server equipment policy differs");
            check(drinkRemoval == design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_RED_BULL), "Actual server drink policy differs");
            var file = ModList.get().getModFileById("skyweave_compat").getFile().getFilePath();
            check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))).equals(marker.get("productSha256").getAsString()), "Loaded equipment product differs");
            report.add("marker", marker);
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked connected equipment fixture", e); }
        report.addProperty("scope", "Original connected ServerPlayerGameMode.useItem and native right-click events, full item components and native preference; only marked case setup mutates equipment. No equipment GUI, disk migration, flight or tracked render claim.");
        report.add("cases", cases); active = this;
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> {
            if (!e.getServer().isDedicatedServer()) return;
            try {
                var marker = report.getAsJsonObject("marker");
                var processRoot = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toRealPath();
                var owned = JsonParser.parseString(Files.readString(processRoot.resolve("owned-startup-fixture.json"))).getAsJsonObject();
                check(owned.get("owner").getAsString().equals("startup_probe.py") && owned.get("artifactSha256").equals(marker.get("productSha256"))
                        && e.getServer().getPort() == marker.get("tcpPort").getAsInt(), "Unmatched dedicated equipment fixture");
                var enabled = Class.forName("io.wispforest.owo.network.OwoHandshake").getDeclaredField("ENABLED"); enabled.setAccessible(true);
                check(enabled.getBoolean(null), "Native dedicated library handshake must stay enabled");
                report.addProperty("dedicatedOwoHandshakeEnabled", true);
                admittedDedicated = true; report.addProperty("dedicatedRoot", processRoot.toString());
                var bootstrap = new JsonObject(); bootstrap.addProperty("dedicatedPort", e.getServer().getPort()); bootstrap.addProperty("admitted", true);
                atomic(root.resolve("wingsuit-server-bootstrap.json"), bootstrap);
            } catch (Exception failure) { throw new IllegalStateException("Refusing unowned dedicated equipment server", failure); }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer joined)) return;
            check(player == null && joined.getGameProfile().getName().equals("E0WingProbe"), "Unexpected connected equipment actor");
            try { check(joined.server.isDedicatedServer() ? admittedDedicated : net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toRealPath().equals(root), "Unowned integrated/dedicated equipment server"); }
            catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
            player = joined; server = joined.server;
            var packs = server.getPackRepository().getSelectedIds();
            check(packs.contains("skyweave_compat/parachutist-wingsuit-only") == bodyOnly
                    && packs.contains("skyweave_compat/parachutist-red-bull-removal") == drinkRemoval, "Connected policy data admission differs");
            var selected = new JsonArray(); packs.forEach(selected::add); report.add("nativeServerDataPacks", selected);
            report.addProperty("uuid", player.getUUID().toString());
            report.addProperty("memoryConnection", player.connection.getConnection().isMemoryConnection());
            phase = "ready"; write();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, (PlayerInteractEvent.RightClickItem e) -> {
            if (e.getEntity() != player || finished || !phase.equals("armed")) return;
            check(events.size() < 8, "Native equipment event bound exceeded");
            var row = new JsonObject(); row.addProperty("hand", e.getHand().name()); row.addProperty("cancelled", e.isCanceled());
            row.addProperty("cancellationResult", e.getCancellationResult().name()); events.add(row);
        });
        // Explicit negative fixture: an earlier owner refuses only this marked wingsuit action.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false, (PlayerInteractEvent.RightClickItem e) -> {
            if (e.getEntity() != player || finished || !phase.equals("armed") || e.getHand() != InteractionHand.MAIN_HAND) return;
            if (!mode.equals("cancelled-pass-wing") && !mode.equals("cancelled-fail-wing")) return;
            e.setCancellationResult(mode.equals("cancelled-pass-wing") ? InteractionResult.PASS : InteractionResult.FAIL); e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() != player) return;
            report.addProperty("nativeLogout", true);
            if (!finished) fail(new IllegalStateException("Connected client left before equipment completion"));
            write();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> {
            if (server != e.getServer()) return;
            report.addProperty("nativeServerStopping", true); write(); active = null;
        });
    }

    private void tick(MinecraftServer value) {
        if (player == null || value != server || finished) return;
        try {
            check(++worldTicks < 1200 && value.getPlayerCount() == 1 && player.serverLevel() == value.overworld(), "Equipment actor/level/tick boundary changed");
            Path file = root.resolve("wingsuit-command.json");
            if (Files.isRegularFile(file)) {
                check(Files.size(file) < 2048, "Equipment command bound exceeded");
                var command = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                int next = command.get("sequence").getAsInt();
                if (next > sequence) {
                    check(next == ++sequence, "Nonsequential equipment command");
                    if (command.get("operation").getAsString().equals("start")) begin(command.get("case").getAsString());
                    else {
                        check(command.get("operation").getAsString().equals("finish") && cases.size() == MODES.size() && phase.equals("case-complete"), "Unexpected equipment finish");
                        finished = true; phase = "complete"; report.addProperty("passed", true); write(); return;
                    }
                }
            }
            if (phase.equals("settling") && server.getTickCount() - startedAt >= 20) {
                before = gear(player); expected = expected(); current.add("before", before); current.add("expected", expected);
                phase = "armed";
            }
            if (phase.equals("armed")) {
                check(server.getTickCount() - startedAt < 160, "Native equipment input/result deadline exceeded");
                int count = expectedHands().size();
                check(returns.size() <= count && events.size() <= count, "Duplicate/foreign-hand native Use");
                if (returns.size() == count && server.getTickCount() - lastReturnTick >= 6 && !player.isUsingItem()) {
                    check(returns.equals(expectedHands()) && calls.size() == count && events.size() == count, "Native per-hand Use order/count differs");
                    check(gear(player).equals(expected), "Original connected equipment/component custody differs");
                    check(control().equals(equipControl), "Native equipment preference changed");
                    for (int i = 0; i < count; i++) {
                        boolean passing = (bodyOnly && mode.equals("main-pass-off-potion") || mode.equals("cancelled-pass-wing")) && i == 0;
                        boolean refused = (bodyOnly && mode.equals("retired-main-off-potion") || drinkRemoval && mode.equals("retired-drink-off-potion") || mode.equals("cancelled-fail-wing")) && i == 0;
                        check(passing ? outcomes.get(i) == InteractionResult.PASS : refused ? outcomes.get(i) == InteractionResult.FAIL : outcomes.get(i).consumesAction(), "Original native Use result differs");
                    }
                    boolean potion = mode.startsWith("cancelled-") || mode.equals("main-potion-off-wing") || mode.equals("retired-drink-off-potion") || bodyOnly && (mode.equals("main-pass-off-potion") || mode.equals("retired-main-off-potion"));
                    check(usingAtReturn.get(count - 1) == potion, "Ordinary potion start ownership differs");
                    current.add("calls", calls.deepCopy()); current.add("events", events.deepCopy()); current.add("after", gear(player));
                    current.addProperty("nativeReleaseObserved", !player.isUsingItem()); current.addProperty("passed", true);
                    cases.add(current); phase = "case-complete";
                }
            }
            write();
        } catch (Throwable failure) { fail(failure); }
    }

    private void begin(String name) {
        check((phase.equals("ready") || phase.equals("case-complete")) && cases.size() < MODES.size() && MODES.get(cases.size()).equals(name), "Unexpected equipment case");
        mode = name; current = new JsonObject(); current.addProperty("mode", name);
        returns.clear(); outcomes.clear(); usingAtReturn.clear(); calls.asList().clear(); events.asList().clear();
        player.stopUsingItem(); player.stopFallFlying(); player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        var inv = CuriosApi.getCuriosInventory(player).orElseThrow();
        var body = inv.getStacksHandler("body").orElseThrow().getStacks();
        var back = inv.getStacksHandler("back").orElseThrow().getStacks();
        body.extractItem(0, 1, false); back.extractItem(0, 1, false);
        check(body.getSlots() == 1 && back.getSlots() == 1, "Actual Body/Back capacities differ");
        check(back.insertItem(0, named("travelersbackpack:standard", "Connected Back backpack"), false).isEmpty(), "Backpack setup failed");
        if (!name.equals("main-body")) check(body.insertItem(0, named("parachutist:red_wingsuit", "Previous Body source"), false).isEmpty(), "Body setup failed");
        var armor = new ItemStack(Items.IRON_CHESTPLATE); armor.setDamageValue(17); player.setItemSlot(EquipmentSlot.CHEST, armor);
        var suit = named("parachutist:wingsuit", "Connected incoming suit"); suit.setDamageValue(43);
        suit.set(WingsuitRig.ATTACHED.get(), ItemContainerContents.fromItems(List.of(named("parachutist:blue_parachute", "Retained attached data"))));
        var potion = named("minecraft:potion", "Ordinary offhand use");
        if (name.equals("off-body-swap")) { player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); player.setItemInHand(InteractionHand.OFF_HAND, suit); }
        else if (name.equals("main-potion-off-wing")) { player.setItemInHand(InteractionHand.MAIN_HAND, potion); player.setItemInHand(InteractionHand.OFF_HAND, suit); }
        else { player.setItemInHand(InteractionHand.MAIN_HAND, name.equals("retired-main-off-potion") ? named("parachutist:blue_parachute", "Retained canopy") : name.equals("retired-drink-off-potion") ? named("parachutist:red_bull", "Native drink control") : suit); player.setItemInHand(InteractionHand.OFF_HAND, potion); }
        equipControl = control(); check(!equipControl.equals("DISABLED"), "This fixture requires a native enabled equip shortcut; do not rewrite the preference");
        desiredCrouch = equipControl.equals("MUST_CROUCH");
        if (name.equals("main-pass-off-potion")) desiredCrouch = !desiredCrouch;
        current.addProperty("nativeEquipControl", equipControl); current.addProperty("requestedCrouch", desiredCrouch);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) player.serverLevel().setBlock(new BlockPos(x, 100, z), Blocks.STONE.defaultBlockState(), 3);
        player.connection.teleport(.5, 101, .5, 0, -20); player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        startedAt = server.getTickCount(); phase = "settling";
    }

    private JsonObject expected() {
        var result = before.deepCopy();
        if (mode.equals("main-body") || mode.equals("main-pass-off-potion") || mode.equals("off-body-swap")) {
            String hand = mode.equals("off-body-swap") ? "off" : "main";
            if (bodyOnly) {
                if (!mode.equals("main-pass-off-potion")) { result.add("body", before.get(hand).deepCopy()); result.add(hand, before.get("body").deepCopy()); }
            } else { result.add("chest", before.get(hand).deepCopy()); result.add(hand, before.get("chest").deepCopy()); }
        } else if (mode.equals("retired-main-off-potion") && !bodyOnly) {
            var suit = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks().getStackInSlot(0).copy();
            suit.set(WingsuitRig.ATTACHED.get(), ItemContainerContents.fromItems(List.of(player.getMainHandItem().copy())));
            result.add("body", stack(player, suit)); result.add("main", stack(player, ItemStack.EMPTY));
        }
        return result;
    }

    private List<InteractionHand> expectedHands() {
        if (mode.startsWith("cancelled-")) return List.of(InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND);
        if (mode.equals("off-body-swap")) return List.of(InteractionHand.OFF_HAND);
        if (drinkRemoval && mode.equals("retired-drink-off-potion")) return List.of(InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND);
        if (bodyOnly && (mode.equals("main-pass-off-potion") || mode.equals("retired-main-off-potion"))) return List.of(InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND);
        return List.of(InteractionHand.MAIN_HAND);
    }

    public static void use(ServerPlayer actor, InteractionHand hand, InteractionResult result, boolean after) {
        var self = active;
        if (self == null || self.finished || self.player != actor || !actor.server.isSameThread()) return;
        try {
            check(self.phase.equals("armed"), "Unrequested native Use outside its equipped case");
            if (!after) {
                check(self.calls.size() < 8, "Equipment native-call bound exceeded");
                var row = new JsonObject(); row.addProperty("hand", hand.name()); row.addProperty("headTick", actor.server.getTickCount());
                row.add("before", gear(actor)); self.calls.add(row);
            } else {
                int index = self.returns.size(); check(index < self.calls.size(), "Native return without original Use");
                self.returns.add(hand); self.outcomes.add(result); self.usingAtReturn.add(actor.isUsingItem());
                var row = self.calls.get(index).getAsJsonObject(); check(row.get("hand").getAsString().equals(hand.name()), "Nested/reordered native Use");
                row.addProperty("result", result.name()); row.addProperty("usingItem", actor.isUsingItem()); row.add("after", gear(actor));
                self.lastReturnTick = actor.server.getTickCount();
            }
        } catch (Throwable failure) { self.fail(failure); }
    }

    private static JsonObject gear(ServerPlayer actor) {
        var inv = CuriosApi.getCuriosInventory(actor).orElseThrow(); var out = new JsonObject();
        out.add("body", stack(actor, inv.getStacksHandler("body").orElseThrow().getStacks().getStackInSlot(0)));
        out.add("back", stack(actor, inv.getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0)));
        out.add("chest", stack(actor, actor.getItemBySlot(EquipmentSlot.CHEST)));
        out.add("main", stack(actor, actor.getMainHandItem())); out.add("off", stack(actor, actor.getOffhandItem()));
        var other = new JsonArray();
        for (int i = 0; i < actor.getInventory().items.size(); i++) if (i != actor.getInventory().selected) other.add(stack(actor, actor.getInventory().getItem(i)));
        out.add("otherInventory", other); out.add("cursor", stack(actor, actor.inventoryMenu.getCarried())); return out;
    }
    private static JsonElement stack(ServerPlayer actor, ItemStack stack) { return ItemStack.OPTIONAL_CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, actor.registryAccess()), stack).getOrThrow(); }
    private static ItemStack named(String id, String label) { var stack = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)).getDefaultInstance(); check(!stack.isEmpty(), "Unknown fixture item " + id); stack.set(DataComponents.CUSTOM_NAME, Component.literal(label)); return stack; }
    private String control() { return io.wispforest.accessories.api.AccessoriesCapability.get(player).getHolder().equipControl().name(); }
    private void fail(Throwable failure) {
        failure.printStackTrace(); report.addProperty("error", failure.toString()); report.addProperty("passed", false);
        report.addProperty("phaseAtFailure", phase);
        if (current != null) { current.add("calls", calls.deepCopy()); current.add("events", events.deepCopy()); current.add("atFailure", gear(player)); report.add("failedCase", current); }
        phase = "failed"; finished = true; write();
    }
    private void write() {
        try {
            var out = new JsonObject(); out.addProperty("phase", phase); out.addProperty("case", mode); out.addProperty("sequence", sequence); out.addProperty("completedCases", cases.size());
            if (player != null) { out.add("gear", gear(player)); out.addProperty("shift", player.isShiftKeyDown()); out.addProperty("equipControl", control()); }
            out.addProperty("requestedCrouch", desiredCrouch); if (before != null) out.add("before", before); if (expected != null) out.add("expected", expected);
            if (report.has("error")) out.add("error", report.get("error"));
            if (finished || phase.equals("case-complete")) atomic(root.resolve("wingsuit-server-trace.json"), report);
            atomic(root.resolve("wingsuit-server-state.json"), out);
        } catch (Exception e) { throw new IllegalStateException("Cannot retain equipment session evidence", e); }
    }
    private static void atomic(Path target, JsonObject value) throws java.io.IOException { var temp = target.resolveSibling(target.getFileName() + ".pending"); Files.writeString(temp, value.toString()); Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
