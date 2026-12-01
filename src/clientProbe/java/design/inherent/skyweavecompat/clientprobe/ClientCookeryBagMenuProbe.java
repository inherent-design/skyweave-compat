/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.github.ysbbbbbb.kaleidoscopecookery.item.TransmutationLunchBagItem;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Native integrated inventory input and item stream codec, without replacing menu transactions. */
final class ClientCookeryBagMenuProbe {
    private static final Minecraft MC = Minecraft.getInstance();
    private static JsonObject proof;
    private static CompletableFuture<JsonObject> pending;
    private static int step, frames, lastFrame, ticks;
    private static boolean active, repaired, reopening, waitingForCapture, captured, opened;
    private static java.nio.file.Path remoteRoot;
    private static String remoteNonce;
    private static int remoteSequence;
    static {
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> { if (active && MC.screen instanceof InventoryScreen) frames++; });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> {
            if (!active) return;
            try { tick(); }
            catch (Throwable failure) { active = false; proof.addProperty("status", "FAIL");proof.addProperty("error", failure.toString());write(); }
        });
    }
    static void start(String mode) throws Exception {
        check(!active && List.of("original", "repaired", "original-reopen", "repaired-reopen").contains(mode), "Explicit nonoverlapping bag menu expectation required");
        reopening = mode.endsWith("-reopen");
        var marker = MC.gameDirectory.toPath().resolve("misc-review-fixture.json");
        check(Files.isRegularFile(marker) && JsonParser.parseString(Files.readString(marker)).getAsJsonObject().get("owner").getAsString().equals("portfolio8-cookery-bag-menu"), "Wrong bag menu fixture owner");
        check(MC.player != null && MC.level != null && MC.getConnection() != null, "Owned connected player required");
        remoteRoot = null;remoteSequence = 0;
        if (MC.getSingleplayerServer() == null) {
            var path = System.getProperty("skyweave_compat.probe.cookeryBagRoot");check(path != null, "Explicit owned TCP fixture root required");remoteRoot = java.nio.file.Path.of(path).toRealPath();
            var identity = JsonParser.parseString(Files.readString(remoteRoot.resolve("cookery-bag-session.json"))).getAsJsonObject();check(identity.get("owner").getAsString().equals("portfolio8-cookery-bag-tcp"), "Wrong TCP bag fixture owner");remoteNonce = identity.get("nonce").getAsString();java.util.UUID.fromString(remoteNonce);
            check(reopening == (identity.has("reopen") && identity.get("reopen").getAsBoolean()), "Bag reader mode differs from the served session");
            var connection = MC.getConnection().getConnection();check(!connection.isMemoryConnection() && connection.getRemoteAddress() instanceof java.net.InetSocketAddress address && address.getAddress().isLoopbackAddress() && address.getPort() == identity.get("tcpPort").getAsInt(), "Actual matching loopback TCP connection required");
        }
        check(!reopening || remoteRoot != null, "Reopen requires a distinct owned TCP server");
        repaired = mode.startsWith("repaired");
        check(design.inherent.skyweavecompat.OptionalIntegrations.selection().enabled(design.inherent.skyweavecompat.Feature.COOKERY_LUNCH_BAG_COPIES) == repaired, "Bag menu expectation differs from the loaded startup choice");
        proof = new JsonObject();proof.addProperty("status", "RUNNING");proof.addProperty("mode", mode);proof.add("clicks", new JsonArray());
        proof.addProperty("transport", remoteRoot == null ? "integrated" : "loopback TCP");
        proof.addProperty("scope", remoteRoot == null ? "Arranged native server ItemStack.copy pair, original InventoryScreen mouse press/release, integrated native menu synchronization and native OPTIONAL_STREAM_CODEC on the client. No TCP, actual wire transport, disk reopen, survival duplication or whole pack acceptance." : "Actual accepted loopback TCP player, server-arranged native copied bags, original InventoryScreen mouse input and native inventory packets; file requests only arrange fixed inputs/read state. Direct native client item codec separately checked. No Mojang online authentication, saved reopen, survival duplication or whole pack acceptance.");
        if (reopening) proof.addProperty("scope", "Fresh JVM/server native player-data login and original InventoryScreen observation over actual TCP; fixed file channel reads state only and performs no inventory setup. Exact saved item components/cargo/cursor checked against the closed native writer. No personal world or full-pack acceptance.");
        step = frames = lastFrame = ticks = 0;waitingForCapture = captured = opened = false;active = true;pending = server(!reopening);write();
    }
    private static void tick() throws Exception {
        check(MC.isSameThread() && MC.player != null && MC.level != null && !MC.isPaused() && ++ticks < 600, "Bag menu actor/deadline changed");
        var access = JsonParser.parseString(Files.readString(MC.gameDirectory.toPath().resolve("config-review-lease.json"))).getAsJsonObject();
        check(!access.get("paused").getAsBoolean() && access.get("validUntilEpochMillis").getAsLong() > System.currentTimeMillis(), "Bag menu desktop access expired");
        check(MC.isWindowActive() && org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(MC.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_FOCUSED) == org.lwjgl.glfw.GLFW.GLFW_TRUE, "Bag menu lost its native foreground window");
        pollRemote();
        if (!pending.isDone() || MC.player.isCreative()) return;
        var state = pending.join();
        if (!opened) { MC.setScreen(new InventoryScreen(MC.player));opened = true;return; }
        if (!(MC.screen instanceof InventoryScreen screen) || frames < lastFrame + 3) return;
        var menu = screen.getMenu();
        if (state.get("menuId").getAsInt() != menu.containerId || !state.get("cursor").equals(stack(menu.getCarried(), MC.player.registryAccess()))) { pending = server(false);return; }
        for (int index : new int[]{10, 12, 13, 20}) {
            if (!state.getAsJsonArray("inventory").get(index).equals(stack(MC.player.getInventory().getItem(index), MC.player.registryAccess()))) { pending = server(false);return; }
        }
        if (reopening) {
            if (!state.getAsJsonArray("inventory").get(9).equals(stack(MC.player.getInventory().getItem(9), MC.player.registryAccess()))) { pending = server(false);return; }
            check(state.get("nativeLoginReopened").getAsBoolean() && count(MC.player.getInventory().getItem(9)) == (repaired ? 3 : 0)
                    && ItemStack.matches(MC.player.getInventory().getItem(13), emptyBag()) && MC.player.getInventory().getItem(10).isEmpty()
                    && ItemStack.matches(MC.player.getInventory().getItem(12), food()) && menu.getCarried().isEmpty()
                    && ItemStack.matches(MC.player.getInventory().getItem(20), new ItemStack(Items.DIAMOND, 7)), "Reopened native inventory/cursor/cargo differs");
            if (!captured) { waitingForCapture = true;proof.addProperty("awaitingCapture", true);write();return; }
            proof.add("serverFinal", state);proof.addProperty("clientRetainedFood", count(MC.player.getInventory().getItem(9)));proof.addProperty("nativeClicks", 0);proof.addProperty("nativeLoginReopened", true);proof.addProperty("status", "PASS");active = false;MC.player.closeContainer();write();return;
        }
        if (step == 0) {
            if (!state.getAsJsonArray("inventory").get(9).equals(stack(MC.player.getInventory().getItem(9), MC.player.registryAccess()))) { pending = server(false);return; }
            proof.add("serverInitial", state);proof.add("nativeClientCodec", codec(MC.player.getInventory().getItem(10)));
        }
        if (step == 2 && !captured) { waitingForCapture = true;proof.addProperty("awaitingCapture", true);write();return; }
        if (step == 3) {
            check(ItemStack.matches(MC.player.getInventory().getItem(13), emptyBag()) && MC.player.getInventory().getItem(10).isEmpty()
                    && menu.getCarried().isEmpty() && ItemStack.matches(MC.player.getInventory().getItem(12), food())
                    && ItemStack.matches(MC.player.getInventory().getItem(20), new ItemStack(Items.DIAMOND, 7)), "Client extraction/cargo/cursor custody changed");
            check(state.get("retainedFood").getAsInt() == (repaired ? 3 : 0) && state.get("copiedFood").getAsInt() == 0 && state.get("emptyBagExact").getAsBoolean() && state.get("extractedExact").getAsBoolean(), "Server copy extraction expectation differs");
            var clientOriginal = MC.player.getInventory().getItem(9);
            proof.addProperty("clientRetainedFood", count(clientOriginal));proof.addProperty("retainedSourceSynchronized", state.getAsJsonArray("inventory").get(9).equals(stack(clientOriginal, MC.player.registryAccess())));
            if (repaired) check(count(clientOriginal) == 3 && proof.get("retainedSourceSynchronized").getAsBoolean(), "Untouched original lost food or synchronized contents");
            proof.add("serverFinal", state);proof.addProperty("status", "PASS");proof.addProperty("nativeClicks", step);active = false;MC.player.closeContainer();write();return;
        }
        int index = step == 0 ? 10 : step == 1 ? 12 : 13;int button = step == 1 ? 1 : 0;
        var slot = menu.slots.stream().filter(s -> s.container == MC.player.getInventory() && s.getContainerSlot() == index).findFirst().orElseThrow();
        double x = screen.getGuiLeft() + slot.x + 8, y = screen.getGuiTop() + slot.y + 8;
        check(x >= 0 && y >= 0 && x < screen.width && y < screen.height, "Native inventory slot outside screen");
        check(screen.mouseClicked(x, y, button), "Native inventory screen refused mouse press");screen.mouseReleased(x, y, button);
        var click = new JsonObject();click.addProperty("step", step);click.addProperty("slot", slot.index);click.addProperty("inventorySlot", index);click.addProperty("button", button);click.addProperty("renderedFrames", frames);click.addProperty("x", x);click.addProperty("y", y);proof.getAsJsonArray("clicks").add(click);
        step++;lastFrame = frames;pending = server(false);write();
    }
    static void continueAfterCapture() { check(active && waitingForCapture, "No bag menu capture barrier");captured = true;waitingForCapture = false;proof.addProperty("awaitingCapture", false);write(); }
    private static CompletableFuture<JsonObject> server(boolean setup) {
        if (remoteRoot != null) {
            var request = new JsonObject();request.addProperty("sequence", ++remoteSequence);request.addProperty("operation", setup ? "setup" : "snapshot");request.addProperty("nonce", remoteNonce);request.addProperty("actor", MC.player.getUUID().toString());
            try { ProbeStateFiles.write(remoteRoot.resolve("bag-request.json"), request.toString()); } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
            return new CompletableFuture<>();
        }
        var server = MC.getSingleplayerServer();check(server != null, "Owned bag menu server disappeared");var actor = MC.player.getUUID();var future = new CompletableFuture<JsonObject>();
        server.execute(() -> {
            try {
                check(server.isSameThread() && server.getPlayerCount() == 1, "Wrong bag menu server owner");var player = server.getPlayerList().getPlayer(actor);
                check(player != null && player.getGameProfile().getName().equals("ViewerWitness"), "Owned bag menu actor missing");
                if (setup) {
                    player.closeContainer();player.setGameMode(GameType.SURVIVAL);player.getInventory().clearContent();
                    var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:transmutation_lunch_bag"));check(item instanceof TransmutationLunchBagItem, "Native lunch bag missing");
                    var bag = new ItemStack(item);bag.set(DataComponents.CUSTOM_NAME, Component.literal("Native menu lunch bag"));var contents = new ItemStackHandler(24);contents.setStackInSlot(0, food());TransmutationLunchBagItem.setItems(bag, contents);
                    var copy = bag.copy();check((TransmutationLunchBagItem.getItems(bag) == TransmutationLunchBagItem.getItems(copy)) != repaired, "Server copy ownership differs before native input");
                    player.getInventory().setItem(9, bag);player.getInventory().setItem(10, copy);player.getInventory().setItem(20, new ItemStack(Items.DIAMOND, 7));player.inventoryMenu.broadcastFullState();
                }
                check(player.containerMenu == player.inventoryMenu && !player.isCreative() && !player.isSpectator(), "Bag menu owner/game mode changed");
                var row = new JsonObject();row.addProperty("actor", actor.toString());row.addProperty("menuId", player.containerMenu.containerId);var inventory = new JsonArray();for (int i = 0; i < player.getInventory().getContainerSize(); i++) inventory.add(stack(player.getInventory().getItem(i), server.registryAccess()));row.add("inventory", inventory);row.add("cursor", stack(player.containerMenu.getCarried(), server.registryAccess()));
                row.addProperty("emptyBagExact", ItemStack.matches(player.getInventory().getItem(13), emptyBag()));row.addProperty("retainedFood", count(player.getInventory().getItem(9)));row.addProperty("copiedFood", count(player.getInventory().getItem(13)));row.addProperty("extractedExact", ItemStack.matches(player.getInventory().getItem(12), food()));future.complete(row);
            } catch (Throwable failure) { future.completeExceptionally(failure); }
        });return future;
    }
    private static void pollRemote() throws java.io.IOException {
        if (remoteRoot == null || pending.isDone()) return;
        var file = remoteRoot.resolve("bag-response.json");if (!Files.isRegularFile(file) || Files.size(file) > 131072) return;
        var response = JsonParser.parseString(Files.readString(file)).getAsJsonObject();if (response.get("sequence").getAsInt() != remoteSequence) return;
        check(response.get("nonce").getAsString().equals(remoteNonce), "Bag response belongs to another fixture");
        if (!response.get("passed").getAsBoolean()) { pending.completeExceptionally(new IllegalStateException(response.get("error").getAsString()));return; }
        var value = response.getAsJsonObject("state");check(value.get("actor").getAsString().equals(MC.player.getUUID().toString()) && value.get("tcp").getAsBoolean(), "Bag response belongs to another TCP actor");pending.complete(value);
    }
    private static JsonObject codec(ItemStack source) {
        var before = stack(source, MC.player.registryAccess());var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), MC.player.registryAccess());
        try {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, source);int bytes = buffer.readableBytes();var decoded = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
            check(!buffer.isReadable() && before.equals(stack(decoded, MC.player.registryAccess())), "Native item stream codec lost or retained bytes/components");
            check(ItemStack.matches(source, decoded) == repaired, "Native client decoded component value equality differs");
            if (repaired) check(ItemStack.hashItemAndComponents(source) == ItemStack.hashItemAndComponents(decoded), "Equal decoded client bag hashes differ");
            TransmutationLunchBagItem.getItems(decoded).getStackInSlot(0).shrink(1);check(count(source) == 3 && before.equals(stack(source, MC.player.registryAccess())), "Native decoded bag mutated caller contents");
            var row = new JsonObject();row.addProperty("passed", true);row.addProperty("encodedBytes", bytes);row.addProperty("decodedActionIndependent", true);row.addProperty("logicalEquality", repaired);return row;
        } finally { buffer.release(); }
    }
    private static ItemStack emptyBag() { var bag = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:transmutation_lunch_bag")));bag.set(DataComponents.CUSTOM_NAME, Component.literal("Native menu lunch bag"));return bag; }
    private static ItemStack food() { var food = new ItemStack(Items.APPLE, 3);food.set(DataComponents.CUSTOM_NAME, Component.literal("Menu retained fruit"));return food; }
    private static int count(ItemStack stack) { if (!(stack.getItem() instanceof TransmutationLunchBagItem)) return 0;var contents = TransmutationLunchBagItem.getItems(stack);int count = 0;for (int i = 0; i < contents.getSlots(); i++) count += contents.getStackInSlot(i).getCount();return count; }
    private static com.google.gson.JsonElement stack(ItemStack stack, net.minecraft.core.HolderLookup.Provider registry) { return ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registry), stack).getOrThrow(); }
    private static void write() { proof.addProperty("nativeInventoryRenders", frames);try { ProbeStateFiles.write(MC.gameDirectory.toPath().resolve("cookery-bag-menu-proof.json"), proof.toString()); } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); } }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
