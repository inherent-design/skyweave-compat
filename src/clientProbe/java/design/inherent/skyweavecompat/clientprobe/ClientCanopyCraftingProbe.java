/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;

/** Actual owned integrated player and original CraftingScreen clicks, not constructed menu transactions. */
final class ClientCanopyCraftingProbe {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final int[] PLAN = {9, -1, 10, -2, 0, 17, 17, -1, 0, 18, -1, 19};
    private static final com.google.gson.JsonArray CLICKS = new com.google.gson.JsonArray();
    private static JsonObject proof;
    private static CompletableFuture<JsonObject> pending;
    private static ItemStack canopy, blank, expected;
    private static int step, frames, lastFrame, ticks;
    private static boolean active;
    private static boolean waitingForCapture;
    private static final java.util.Set<Integer> capturedSteps = new java.util.HashSet<>();
    static {
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            if (active && MC.screen instanceof CraftingScreen) frames++;
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> {
            if (!active) return;
            try { tick(); }
            catch (Throwable error) {
                proof.addProperty("status", "FAIL"); proof.addProperty("error", error.toString()); active = false; write();
            }
        });
    }
    static void start(String variant) throws Exception {
        check(!active && List.of("red", "patterned").contains(variant), "Invalid or overlapping crafting scene");
        var root = MC.gameDirectory.toPath(); var marker = root.resolve("misc-review-fixture.json");
        check(Files.isRegularFile(marker), "Explicit owned crafting fixture required");
        var identity = com.google.gson.JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
        check(identity.has("owner") && identity.get("owner").getAsString().equals("portfolio8-canopy-crafting"), "Wrong crafting fixture owner");
        check(MC.getSingleplayerServer() != null && MC.player != null, "Owned integrated player required");
        proof = new JsonObject(); proof.addProperty("status", "RUNNING"); proof.addProperty("variant", variant);
        proof.addProperty("scope", "Original CraftingScreen mouse press/release, native integrated connection/menu synchronization and server result debit/remainder. Arranged ingredients; not authenticated TCP or ingredient gathering.");
        CLICKS.asList().clear(); capturedSteps.clear(); waitingForCapture = false;
        proof.add("clicks", CLICKS); step = frames = lastFrame = ticks = 0;
        active = true; pending = server(true, variant); write();
    }
    private static void tick() throws Exception {
        check(MC.isSameThread() && !MC.isPaused() && ++ticks < 600, "Crafting owner/deadline changed");
        var lease = MC.gameDirectory.toPath().resolve("config-review-lease.json");
        var access = com.google.gson.JsonParser.parseString(Files.readString(lease)).getAsJsonObject();
        check(!access.get("paused").getAsBoolean() && access.get("validUntilEpochMillis").getAsLong() > System.currentTimeMillis(), "Crafting desktop access expired");
        if (!pending.isDone()) return;
        var state = pending.join();
        if (!(MC.screen instanceof CraftingScreen screen) || frames < lastFrame + 3) return;
        var menu = screen.getMenu();
        if (state.get("menuId").getAsInt() != menu.containerId || !state.get("slots").equals(slots(menu, MC.player.registryAccess()))
                || !state.get("cursor").equals(stack(menu.getCarried(), MC.player.registryAccess()))) { pending = server(false, ""); return; }
        if ((step == 4 || step == 8) && !capturedSteps.contains(step)) {
            waitingForCapture = true; proof.addProperty("awaitingCapture", true);
            proof.addProperty("captureStage", step == 4 ? "module-output" : "recovery-output"); write(); return;
        }
        if (step == PLAN.length) {
            check(menu.getCarried().isEmpty(), "Cursor retained an item");
            for (int i = 1; i <= 9; i++) check(menu.getSlot(i).getItem().isEmpty(), "Crafting grid retained an ingredient");
            var inventory = MC.player.getInventory();
            check(ItemStack.matches(inventory.getItem(18), blank) && ItemStack.matches(inventory.getItem(19), canopy), "Client recovery components changed");
            check(inventory.getItem(17).isEmpty() && ItemStack.matches(inventory.getItem(20), new ItemStack(Items.DIAMOND, 7)), "Client module/cargo accounting changed");
            check(state.get("recoveredExact").getAsBoolean(), "Server recovery components changed");
            proof.add("serverFinal", state); proof.addProperty("nativeClicks", step); proof.addProperty("status", "PASS");
            active = false; MC.player.closeContainer(); write(); return;
        }
        Slot slot = PLAN[step] <= 0 ? menu.getSlot(-PLAN[step]) : menu.slots.stream()
                .filter(value -> value.container == MC.player.getInventory() && value.getContainerSlot() == PLAN[step]).findFirst().orElseThrow();
        if (step == 4) check(ItemStack.matches(slot.getItem(), expected), "Client module output lost source components");
        if (step == 8) check(ItemStack.matches(slot.getItem(), blank), "Client recovered blank differs");
        var left = AbstractContainerScreen.class.getDeclaredField("leftPos"); var top = AbstractContainerScreen.class.getDeclaredField("topPos");
        left.setAccessible(true); top.setAccessible(true);
        double x = left.getInt(screen) + slot.x + 8, y = top.getInt(screen) + slot.y + 8;
        check(x >= 0 && y >= 0 && x < screen.width && y < screen.height, "Crafting slot outside native screen");
        var click = new JsonObject(); click.addProperty("step", step); click.addProperty("slot", slot.index);
        click.addProperty("containerId", menu.containerId); click.addProperty("renderedFrames", frames);
        click.addProperty("x", x); click.addProperty("y", y);
        check(screen.mouseClicked(x, y, 0), "Original crafting screen refused click"); screen.mouseReleased(x, y, 0);
        CLICKS.add(click); step++; lastFrame = frames; pending = server(false, ""); write();
    }
    static void continueAfterCapture() {
        check(active && waitingForCapture, "No native crafting output waiting for capture");
        capturedSteps.add(step); waitingForCapture = false; proof.addProperty("awaitingCapture", false); write();
    }
    static void observeCustody() {
        check(!active && canopy != null && blank != null && MC.player != null && MC.getSingleplayerServer() != null,
                "Completed owned crafting scene required");
        var row = new JsonObject();
        row.addProperty("actor", MC.player.getUUID().toString());
        row.addProperty("clientLevelIdentity", System.identityHashCode(MC.level));
        row.addProperty("clientPlayerIdentity", System.identityHashCode(MC.player));
        row.addProperty("clientConnectionIdentity", System.identityHashCode(MC.getConnection()));
        row.addProperty("integratedServerIdentity", System.identityHashCode(MC.getSingleplayerServer()));
        var inventory = MC.player.getInventory();
        row.addProperty("clientRecoveredExact", ItemStack.matches(inventory.getItem(18), blank)
                && ItemStack.matches(inventory.getItem(19), canopy) && inventory.getItem(17).isEmpty()
                && ItemStack.matches(inventory.getItem(20), new ItemStack(Items.DIAMOND, 7))
                && MC.player.containerMenu.getCarried().isEmpty());
        server(false, "").whenComplete((state, failure) -> {
            row.addProperty("status", failure == null ? "OBSERVED" : "FAIL");
            if (failure == null) row.add("server", state);
            else row.addProperty("error", failure.toString());
            try { ProbeStateFiles.write(MC.gameDirectory.toPath().resolve("canopy-crafting-custody.json"), row.toString()); }
            catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
        });
    }
    private static CompletableFuture<JsonObject> server(boolean setup, String variant) {
        var server = MC.getSingleplayerServer(); check(server != null, "Owned integrated server disappeared");
        var actor = MC.player.getUUID(); var result = new CompletableFuture<JsonObject>();
        server.execute(() -> {
            try {
                check(server.isSameThread() && server.getPlayerCount() == 1, "Wrong crafting server owner");
                var player = server.getPlayerList().getPlayer(actor);
                check(player != null && player.getGameProfile().getName().equals("ViewerWitness"), "Connected crafting player missing");
                if (setup) {
                    player.setGameMode(GameType.SURVIVAL); player.getInventory().clearContent();
                    canopy = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("parachutist:red_parachute")));
                    if (variant.equals("patterned")) {
                        var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 1, List.of(canopy, new ItemStack(Items.YELLOW_DYE), new ItemStack(Items.BLUE_DYE)));
                        canopy = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, player.serverLevel()).orElseThrow().value().assemble(input, server.registryAccess());
                        check(com.diggydwarff.parachutist.FabricData.painted(canopy), "Native pattern missing");
                    }
                    canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained " + variant + " assembly"));
                    blank = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("travelersbackpack:blank_upgrade")));
                    blank.set(DataComponents.CUSTOM_NAME, Component.literal("Retained blank")); expected = CanopyModule.create(canopy, blank);
                    check(!expected.isEmpty(), "Fixture ingredients unavailable");
                    player.getInventory().setItem(9, canopy.copy()); player.getInventory().setItem(10, blank.copy());
                    player.getInventory().setItem(20, new ItemStack(Items.DIAMOND, 7));
                    var pos = new BlockPos(0, 100, 0); var level = player.serverLevel();
                    for (int x=-3;x<=3;x++) for (int z=-3;z<=3;z++) level.setBlock(pos.offset(x,-1,z), Blocks.STONE.defaultBlockState(), 3);
                    level.setBlock(pos, Blocks.CRAFTING_TABLE.defaultBlockState(), 3); player.connection.teleport(.5,100,2.5,180,0);
                    player.openMenu(new SimpleMenuProvider((id, inv, who) -> new CraftingMenu(id, inv, ContainerLevelAccess.create(level,pos)), Component.translatable("container.crafting")));
                }
                check(!player.isCreative() && !player.isSpectator(), "Crafting actor is not survival");
                var row = new JsonObject(); row.addProperty("actor", actor.toString()); row.addProperty("menuId", player.containerMenu.containerId);
                row.add("slots", slots(player.containerMenu, server.registryAccess())); row.add("cursor", stack(player.containerMenu.getCarried(), server.registryAccess()));
                row.addProperty("recoveredExact", ItemStack.matches(player.getInventory().getItem(18), blank) && ItemStack.matches(player.getInventory().getItem(19), canopy));
                result.complete(row);
            } catch (Throwable failure) { result.completeExceptionally(failure); }
        }); return result;
    }
    private static com.google.gson.JsonElement stack(ItemStack value, net.minecraft.core.HolderLookup.Provider registry) {
        return ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registry), value).getOrThrow();
    }
    private static com.google.gson.JsonArray slots(net.minecraft.world.inventory.AbstractContainerMenu menu, net.minecraft.core.HolderLookup.Provider registry) {
        var result = new com.google.gson.JsonArray(); for (var slot : menu.slots) result.add(stack(slot.getItem(), registry)); return result;
    }
    private static void write() {
        proof.addProperty("nativeCraftScreenRenders", frames);
        try { ProbeStateFiles.write(MC.gameDirectory.toPath().resolve("canopy-crafting-proof.json"), proof.toString()); }
        catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
    }
    private static void check(boolean value, String reason) { if (!value) throw new AssertionError(reason); }
}
