/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.SteamerBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.SteamerBlockEntity;
import com.github.ysbbbbbb.kaleidoscopecookery.client.resources.ItemRenderReplacerReloadListener;
import com.github.ysbbbbbb.kaleidoscopecookery.inventory.tooltip.ItemContainerTooltip;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.joml.Matrix4f;

/** Real renderer, overlay and tooltip observations on an explicitly owned client fixture. */
public final class ClientCookerySteamerPresentation {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final BlockPos BASE = new BlockPos(0, 81, 0);
    private static final List<String> PHASES = List.of("open-eight", "lid-eight", "sparse-three", "empty-half", "off-target", "tooltip-four", "tooltip-empty", "tooltip-absent");
    private record Snapshot(BlockPos pos, net.minecraft.world.level.block.state.BlockState state, JsonElement slots, ItemStack filled, ItemStack empty, ItemStack plain, JsonElement blockNbt) { }
    private record WorldContext(SteamerBlockEntity entity, Matrix4f base, int[] calls) { }
    private record TooltipContext(int x, int y, int size, int[] calls) { }
    private static final ThreadLocal<WorldContext> WORLD = new ThreadLocal<>();
    private static final ThreadLocal<TooltipContext> TOOLTIP = new ThreadLocal<>();
    private static final Map<Integer, JsonObject> worldRows = new TreeMap<>();
    private static final Map<Integer, JsonObject> overlayRows = new TreeMap<>();
    private static final Map<Integer, JsonObject> tooltipRows = new TreeMap<>();
    private static CompletableFuture<Snapshot> pending;
    private static ItemStack filledSnapshot;
    private static List<ItemStack> tooltipContents = List.of();
    private static int phase = -1, worldEntries, overlayEntries, tooltipEntries, tooltipItemCalls, emptyTextCalls;
    private static boolean armed, screenPrepared;
    private static String error;
    private static double largestPoseError, smallestOldPoseDifference;

    private static long renderedFrame;
    private static int frameOverlayCalls;
    private static String requestedCapture;
    static {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) -> {
            renderedFrame++; frameOverlayCalls = 0;
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            if (requestedCapture == null) return;
            String name = requestedCapture; requestedCapture = null;
            var proof = new JsonObject(); proof.addProperty("phase", phase); proof.addProperty("frame", renderedFrame); proof.addProperty("nativeOverlayCallsThisFrame", frameOverlayCalls);
            proof.addProperty("capturePoint", "RenderFrameEvent.Post"); proof.addProperty("screenAbsent", MC.screen == null); proof.addProperty("windowActive", MC.isWindowActive());
            proof.addProperty("framebufferWidth", MC.getMainRenderTarget().width); proof.addProperty("framebufferHeight", MC.getMainRenderTarget().height);
            net.minecraft.client.Screenshot.grab(MC.gameDirectory, name, MC.getMainRenderTarget(), ignored -> {});
            try { ProbeStateFiles.write(MC.gameDirectory.toPath().resolve(name + ".json"), proof.toString()); }
            catch (Exception failure) { error = "Owned end-frame capture receipt failed"; }
        });
    }
    private ClientCookerySteamerPresentation() { }

    static void capture(String name) {
        check(armed && phase >= 0 && phase <= 2 && requestedCapture == null && MC.level != null && MC.screen == null, "Settled owned world presentation required");
        check(name.matches("reform-steamer-frame-[a-z0-9-]+\\.png") && !Files.exists(MC.gameDirectory.toPath().resolve("screenshots").resolve(name)), "Fresh owned end-frame capture name required");
        requestedCapture = name;
    }

    static void prepare(int next) throws Exception {
        check(next >= 0 && next < PHASES.size() && next == phase + 1, "Sequential native steamer presentation phase required");
        check(Boolean.getBoolean("skyweave_compat.probe.steamerPresentation") && MC.player != null && MC.level != null && MC.getSingleplayerServer() != null, "Owned integrated steamer presentation required");
        var marker = MC.gameDirectory.toPath().resolve("misc-review-fixture.json");
        check(JsonParser.parseString(Files.readString(marker)).getAsJsonObject().get("owner").getAsString().equals("portfolio8-steamer-presentation"), "Wrong steamer presentation owner");
        check(requestedCapture == null, "Previous native frame capture still pending");
        armed = false; phase = next; screenPrepared = false; if (MC.screen != null) MC.screen.onClose();
        worldEntries = overlayEntries = tooltipEntries = tooltipItemCalls = emptyTextCalls = 0;
        worldRows.clear(); overlayRows.clear(); tooltipRows.clear(); error = null; largestPoseError = 0; smallestOldPoseDifference = Double.POSITIVE_INFINITY;
        var server = MC.getSingleplayerServer(); var actor = MC.player.getUUID();
        pending = CompletableFuture.supplyAsync(() -> {
            var player = server.getPlayerList().getPlayer(actor); check(player != null && player.getGameProfile().getName().equals("ViewerWitness"), "Wrong steamer presentation actor");
            var level = player.serverLevel(); player.closeContainer(); player.setGameMode(GameType.SURVIVAL); player.getInventory().clearContent(); player.getInventory().selected = 0;
            for (var pos : BlockPos.betweenClosed(BASE.offset(-2, -1, -2), BASE.offset(3, 3, 4)))
                level.setBlockAndUpdate(pos, pos.getY() == BASE.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("kaleidoscope_cookery:steamer")); check(block instanceof SteamerBlock, "Native steamer missing");
            boolean empty = phase >= 3;
            level.setBlockAndUpdate(BASE, block.defaultBlockState().setValue(SteamerBlock.HALF, empty).setValue(SteamerBlock.HAS_LID, phase == 1));
            var entity = (SteamerBlockEntity) level.getBlockEntity(BASE); check(entity != null, "Native steamer entity missing");
            if (!empty) {
                for (int slot = 0; slot < 8; slot++) {
                    var food = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(List.of("kaleidoscope_cookery:raw_dough", "kaleidoscope_cookery:stuffed_dough_food", "minecraft:slime_ball", "kaleidoscope_cookery:raw_bamboo_tube_rice").get(slot % 4))));
                    food.set(DataComponents.CUSTOM_NAME, Component.literal("Native steamer slot " + slot));
                    check(entity.placeFood(level, player, food) && food.isEmpty(), "Native steamer food admission/debit differs");
                }
                if (phase == 0) filledSnapshot = entity.dropAsItem(level).getFirst().copy();
                if (phase == 2) for (int slot : List.of(1, 2, 4, 5, 6)) entity.getItems().set(slot, ItemStack.EMPTY);
            }
            var filled = filledSnapshot.copy(); var plain = new ItemStack(block.asItem()); var emptyItem = plain.copy();
            // A legitimate native empty block-entity serialization supplies the Items[] tooltip guard.
            if (empty) BlockItem.setBlockEntityData(emptyItem, entity.getType(), entity.saveWithoutMetadata(level.registryAccess()));
            else {
                var emptyTag = entity.saveWithoutMetadata(level.registryAccess()).copy();
                emptyTag.put("Items", new net.minecraft.nbt.ListTag()); BlockItem.setBlockEntityData(emptyItem, entity.getType(), emptyTag);
            }
            player.getInventory().setItem(9, filled.copy()); player.getInventory().setItem(10, emptyItem.copy()); player.getInventory().setItem(11, plain.copy());
            var cargo = new ItemStack(Items.DIAMOND, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated steamer presentation cargo")); player.getInventory().setItem(20, cargo);
            level.setBlockAndUpdate(BASE.offset(0, 1, 2), Blocks.STONE.defaultBlockState()); player.connection.teleport(.5, 83, 2.5, phase == 4 ? 0 : 180, 60); level.setDayTime(6000);
            entity.setChanged(); level.sendBlockUpdated(BASE, entity.getBlockState(), entity.getBlockState(), 3); player.inventoryMenu.broadcastFullState();
            return new Snapshot(BASE, entity.getBlockState(), slots(entity), filled, emptyItem, plain, nbt(entity.saveWithoutMetadata(level.registryAccess())));
        }, server);
    }

    static JsonObject observe() throws Exception {
        var result = new JsonObject(); result.addProperty("ready", false); result.addProperty("phase", phase); result.addProperty("name", PHASES.get(phase));
        check(pending != null && MC.player != null && MC.level != null, "Native steamer presentation owner missing");
        if (!pending.isDone()) return result; var snapshot = pending.join();
        if (!(MC.level.getBlockEntity(BASE) instanceof SteamerBlockEntity entity) || !entity.getBlockState().equals(snapshot.state) || !slots(entity).equals(snapshot.slots)
                || !ItemStack.matches(MC.player.getInventory().getItem(9), snapshot.filled) || !ItemStack.matches(MC.player.getInventory().getItem(10), snapshot.empty)) return result;
        boolean targeting = MC.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(BASE);
        if (phase < 5 && targeting != (phase != 4)) return result;
        if (phase >= 5 && !screenPrepared) {
            MC.setScreen(new InventoryScreen(MC.player)); var screen = (AbstractContainerScreen<?>) MC.screen;
            int target = phase == 5 ? 9 : phase == 6 ? 10 : 11;
            var slot = screen.getMenu().slots.stream().filter(s -> s.container == MC.player.getInventory() && s.getContainerSlot() == target).findFirst().orElseThrow();
            var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class); move.setAccessible(true);
            double x = screen.getGuiLeft() + slot.x + 8, y = screen.getGuiTop() + slot.y + 8;
            move.invoke(MC.mouseHandler, MC.getWindow().getWindow(), x * MC.getWindow().getScreenWidth() / MC.getWindow().getGuiScaledWidth(), y * MC.getWindow().getScreenHeight() / MC.getWindow().getGuiScaledHeight());
            screenPrepared = true; return result;
        }
        if (!armed) { tooltipQueries(snapshot, result); armed = true; return result; }
        check(error == null, "Native steamer presentation observation failed: " + error);
        if (phase < 5) {
            if (overlayEntries < 3 || phase != 4 && worldEntries < 3) return result;
            int expected = phase == 0 || phase == 1 ? 8 : phase == 2 ? 3 : 0;
            check(overlayRows.size() == expected, "Native overlay item count differs");
            check(worldRows.size() == (phase == 1 ? 0 : expected), "Native world item count/lid gate differs");
            check(worldRows.isEmpty() || largestPoseError < 1.0e-5 && smallestOldPoseDifference > .01, "Native35degree input pose not observed");
        } else {
            var screen = (AbstractContainerScreen<?>) MC.screen;
            if (screen.getSlotUnderMouse() == null || screen.getSlotUnderMouse().container != MC.player.getInventory()
                    || screen.getSlotUnderMouse().getContainerSlot() != (phase == 5 ? 9 : phase == 6 ? 10 : 11)) return result;
            if (tooltipItemCalls < 3 || phase != 7 && tooltipEntries < 3) return result;
            check(tooltipRows.size() == (phase == 5 ? 4 : 0), "Native tooltip item count differs");
            check(phase != 6 || emptyTextCalls >= 3, "Native empty tooltip text not drawn");
        }
        check(ItemStack.matches(MC.player.getInventory().getItem(9), snapshot.filled) && ItemStack.matches(MC.player.getInventory().getItem(10), snapshot.empty), "Presentation changed filled/empty item components");
        var cargo = new ItemStack(Items.DIAMOND, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated steamer presentation cargo")); check(ItemStack.matches(MC.player.getInventory().getItem(20), cargo), "Presentation changed unrelated cargo");
        result.addProperty("ready", true); result.addProperty("passed", true); result.addProperty("targetingSteamer", targeting);
        result.addProperty("clientBlockStateMatchesServer", true); result.addProperty("nativeHasLid", entity.getBlockState().getValue(SteamerBlock.HAS_LID));
        result.addProperty("nativeTooltipQueriesPreserveSource", true);
        result.addProperty("worldRendererEntries", worldEntries); result.addProperty("overlayEntries", overlayEntries); result.addProperty("tooltipEntries", tooltipEntries); result.addProperty("nativeTooltipItemCalls", tooltipItemCalls); result.addProperty("emptyTooltipTextCalls", emptyTextCalls);
        result.addProperty("maximumNativeInputPoseError", largestPoseError); if (!worldRows.isEmpty()) result.addProperty("minimumDifferenceFromOldUntiltedInputPose", smallestOldPoseDifference);
        result.add("worldItems", array(worldRows)); result.add("overlayCells", array(overlayRows)); result.add("tooltipCells", array(tooltipRows)); result.add("slots", snapshot.slots);
        result.addProperty("replacementMapEntries", ItemRenderReplacerReloadListener.INSTANCE.steamer().size()); result.addProperty("scope", "Actual native renderer/overlay/hover tooltip callbacks; input pose at ItemRenderer call, not final baked vertex pose. Original delegation exactly once. Native insertion except explicit sparse fixture edits, server/client contents and held components/cargo; no physical input/TCP/cooking/shader/fullcohort or disk claim.");
        return result;
    }

    private static void tooltipQueries(Snapshot snapshot, JsonObject result) {
        var original = snapshot.filled.copy(); var image = original.getTooltipImage().orElseThrow(); check(image instanceof ItemContainerTooltip, "Native item-container tooltip missing");
        var handler = ((ItemContainerTooltip) image).handler(); check(handler.getSlots() == 4, "Native per-layer tooltip slots differ");
        var expected = new java.util.ArrayList<ItemStack>(); for (int slot = 0; slot < handler.getSlots(); slot++) if (!handler.getStackInSlot(slot).isEmpty()) expected.add(handler.getStackInSlot(slot).copy());
        tooltipContents = phase == 5 ? List.copyOf(expected) : List.of(); check(expected.size() == 4, "Filled native layer tooltip lost contents");
        var originalBefore = original.copy(); handler.getStackInSlot(0).setCount(3); check(ItemStack.matches(original, originalBefore), "Tooltip handler mutation changed source item data");
        check(snapshot.plain.getTooltipImage().isEmpty(), "Plain steamer acquired contents tooltip");
        var empty = snapshot.empty.getTooltipImage().orElseThrow(); check(empty instanceof ItemContainerTooltip && ((ItemContainerTooltip) empty).handler().getSlots() == 4, "Native empty Items tooltip guard differs");
        result.addProperty("nativeTooltipQueriesPreserveSource", true);
    }

    static JsonObject disconnectGuard() {
        armed = false; check(phase == 7 && filledSnapshot != null, "Completed tooltip fixture required");
        if (MC.screen != null) MC.screen.onClose(); var server = MC.getSingleplayerServer(); check(server != null, "Owned integrated server missing"); server.halt(false); MC.disconnect(new TitleScreen());
        check(MC.level == null && MC.player == null && filledSnapshot.getTooltipImage().isEmpty(), "Native no-level tooltip guard failed");
        requestedCapture = null; filledSnapshot = null; pending = null; tooltipContents = List.of(); WORLD.remove(); TOOLTIP.remove(); var result = new JsonObject(); result.addProperty("passed", true); result.addProperty("actualDisconnectedLevelAbsent", true); result.addProperty("nativeMissingLevelTooltipEmpty", true); result.addProperty("observerContextsRetired", WORLD.get() == null && TOOLTIP.get() == null); return result;
    }

    public static Object beginWorld(SteamerBlockEntity entity, PoseStack pose) {
        var previous = WORLD.get(); WORLD.set(armed && entity.getLevel() == MC.level && entity.getBlockPos().equals(BASE) ? new WorldContext(entity, new Matrix4f(pose.last().pose()), new int[1]) : null); return previous;
    }
    public static void endWorld(Object previous) {
        var context = WORLD.get(); if (context != null) {
            worldEntries++; int expected = context.entity.getBlockState().getValue(SteamerBlock.HAS_LID) ? 0 : (int) context.entity.getItems().stream().filter(s -> !s.isEmpty()).count();
            if (context.calls[0] != expected) error = "Native world draw count differs";
        }
        if (previous == null) WORLD.remove(); else WORLD.set((WorldContext) previous);
    }
    public static void worldItem(ItemStack stack, PoseStack pose, BakedModel model) {
        var context = WORLD.get(); if (context == null) return; context.calls[0]++;
        int slot = -1; for (int index = 0; index < context.entity.getItems().size(); index++) if (context.entity.getItems().get(index) == stack) slot = index;
        if (slot < 0) { error = "Rendered world item lacks native slot identity"; return; }
        boolean mapped = ItemRenderReplacerReloadListener.INSTANCE.steamer().containsKey(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        var expected = new Matrix4f(context.base).translate((float) (slot % 2 * .3 + .35), (float) (slot / 4 * .5 + .25 + slot % 4 * .01), (float) (slot / 2 % 2 * .3 + .35));
        var old = new Matrix4f(expected);
        if (mapped) { expected.translate(0, .4375f, .4375f).rotate(com.mojang.math.Axis.ZP.rotationDegrees(-35)); old.translate(0, .4375f, .4375f); }
        else { expected.rotate(com.mojang.math.Axis.ZP.rotationDegrees(-35)).rotate(com.mojang.math.Axis.XN.rotationDegrees(90)); old.rotate(com.mojang.math.Axis.XN.rotationDegrees(90)); }
        expected.scale(.5f); old.scale(.5f); double delta = difference(expected, pose.last().pose()); largestPoseError = Math.max(largestPoseError, delta); smallestOldPoseDifference = Math.min(smallestOldPoseDifference, difference(old, pose.last().pose()));
        if (delta > 1.0e-5 || model == MC.getModelManager().getMissingModel()) error = "Native world input pose/model differs";
        var row = item(stack); row.addProperty("slot", slot); row.addProperty("mappedReplacement", mapped); row.addProperty("inputPoseError", delta); worldRows.put(slot, row);
    }
    public static void unchanged(ItemStack before, ItemStack after) { if (armed && !ItemStack.matches(before, after)) error = "Native item draw changed contents"; }
    public static void overlayEntry() { if (armed) overlayEntries++; }
    public static void overlayItem(ItemStack stack, int x, int y) {
        if (!armed) return;
        frameOverlayCalls++;
        if (!(MC.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(BASE) || !(MC.level.getBlockEntity(BASE) instanceof SteamerBlockEntity entity)) { error = "Native overlay drew outside the steamer target"; return; }
        int index = 0; boolean found = false; for (var value : entity.getItems()) { if (value == stack) { found = true; break; } if (!value.isEmpty()) index++; }
        if (!found) error = "Native overlay item lacks native slot identity";
        if (x != MC.getWindow().getGuiScaledWidth() / 2 - 38 + index % 4 * 20 || y != MC.getWindow().getGuiScaledHeight() / 2 + 4 + index / 4 * 20) error = "Native four-column overlay layout differs";
        var row = item(stack); row.addProperty("x", x); row.addProperty("y", y); overlayRows.put(index, row);
    }
    public static void tooltipItemQuery(ItemStack stack, boolean present) {
        if (!armed || phase < 5 || !(MC.screen instanceof AbstractContainerScreen<?> screen) || screen.getSlotUnderMouse() == null || screen.getSlotUnderMouse().getItem() != stack) return;
        tooltipItemCalls++; if (present != (phase != 7)) error = "Native hovered item tooltip image guard differs";
    }
    public static Object beginTooltip(int x, int y, int size) { var previous = TOOLTIP.get(); TOOLTIP.set(armed && phase >= 5 ? new TooltipContext(x, y, size, new int[1]) : null); return previous; }
    public static void endTooltip(Object previous) {
        var context = TOOLTIP.get(); if (context != null) { tooltipEntries++; if (context.calls[0] != context.size) error = "Native tooltip draw count differs"; }
        if (previous == null) TOOLTIP.remove(); else TOOLTIP.set((TooltipContext) previous);
    }
    public static void tooltipCell(ItemStack stack, int x, int y) {
        var context = TOOLTIP.get(); if (context == null) return; int index = context.calls[0]++;
        if (index >= tooltipContents.size() || !ItemStack.matches(stack, tooltipContents.get(index))) error = "Native tooltip cell contents differ from held layer";
        if (x != context.x + index % 8 * 20 || y != context.y + index / 8 * 20) error = "Native tooltip image layout differs";
        var row = item(stack); row.addProperty("x", x); row.addProperty("y", y); tooltipRows.put(index, row);
    }
    public static void emptyText(Component text) { if (TOOLTIP.get() != null && phase == 6 && !text.getString().isBlank()) emptyTextCalls++; }
    private static JsonObject item(ItemStack stack) { var row = new JsonObject(); row.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()); row.addProperty("count", stack.getCount()); row.addProperty("name", stack.getHoverName().getString()); return row; }
    private static JsonArray array(Map<Integer, JsonObject> values) { var result = new JsonArray(); values.values().forEach(result::add); return result; }
    private static JsonArray slots(SteamerBlockEntity entity) { var result = new JsonArray(); for (var stack : entity.getItems()) result.add(ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, entity.getLevel().registryAccess()), stack).getOrThrow()); return result; }
    private static JsonElement nbt(net.minecraft.nbt.CompoundTag tag) { return net.minecraft.nbt.NbtOps.INSTANCE.convertTo(com.mojang.serialization.JsonOps.INSTANCE, tag); }
    private static double difference(Matrix4f a, Matrix4f b) { float[] x = new float[16], y = new float[16]; a.get(x); b.get(y); double result = 0; for (int i = 0; i < 16; i++) result = Math.max(result, Math.abs(x[i] - y[i])); return result; }
    private static void check(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
