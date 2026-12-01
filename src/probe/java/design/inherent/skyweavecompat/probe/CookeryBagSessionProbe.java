/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.item.TransmutationLunchBagItem;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

/** File requests arrange fixed fixture inputs or read state; inventory actions remain native TCP. */
final class CookeryBagSessionProbe {
    private final Path root;
    private final JsonObject marker;
    private MinecraftServer server;
    private int sequence = -1;
    private UUID actor;
    private boolean arranged;
    private JsonObject latest;
    private JsonObject reopened;
    CookeryBagSessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.cookeryBagRoot")).toRealPath();
            marker = JsonParser.parseString(Files.readString(root.resolve("cookery-bag-session.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("portfolio8-cookery-bag-tcp"), "Wrong bag TCP fixture owner");
            UUID.fromString(marker.get("nonce").getAsString());
            check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.COOKERY_LUNCH_BAG_COPIES) == marker.get("repaired").getAsBoolean(), "Bag TCP startup choice differs");
            if (marker.has("reopen") && marker.get("reopen").getAsBoolean()) {
                reopened = JsonParser.parseString(Files.readString(FMLPaths.GAMEDIR.get().resolve("cookery-bag-reopen-expected.json"))).getAsJsonObject();
                check(reopened.get("owner").getAsString().equals("portfolio8-cookery-bag-player-store") && reopened.get("nativeClosed").getAsBoolean(), "Closed bag player input required");
            }
        } catch (Exception failure) { throw new IllegalStateException("Invalid explicit bag TCP fixture", failure); }
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> server = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> exportClosedPlayer());
    }
    private void tick() {
        if (server == null) return;
        try {
            var file = root.resolve("bag-request.json");if (!Files.isRegularFile(file) || Files.size(file) > 8192) return;
            var request = JsonParser.parseString(Files.readString(file)).getAsJsonObject();int next = request.get("sequence").getAsInt();if (next == sequence) return;
            check(next > sequence && next <= 1000 && request.get("nonce").getAsString().equals(marker.get("nonce").getAsString()), "Wrong bag TCP request identity");sequence = next;
            var result = new JsonObject();result.addProperty("sequence", next);result.addProperty("nonce", marker.get("nonce").getAsString());
            try {
                check(server.isSameThread() && server.isDedicatedServer() && server.getPort() == marker.get("tcpPort").getAsInt() && server.getPlayerCount() == 1, "Wrong native bag TCP server");
                var id = UUID.fromString(request.get("actor").getAsString());var player = server.getPlayerList().getPlayer(id);
                check(player != null && player.getGameProfile().getName().equals("ViewerWitness") && !player.connection.getConnection().isMemoryConnection(), "Actual accepted TCP actor required");
                check(player.connection.getConnection().getRemoteAddress() instanceof java.net.InetSocketAddress address && address.getAddress().isLoopbackAddress(), "Bag actor is not a loopback TCP peer");
                if (actor == null) actor = id;check(actor.equals(id), "Bag TCP actor changed");
                String operation = request.get("operation").getAsString();check(java.util.Set.of("setup", "snapshot").contains(operation), "Unknown bag fixture request");
                if (reopened != null) {
                    check(operation.equals("snapshot") && reopened.get("actor").getAsString().equals(id.toString()), "Reopened player may only be observed, never arranged");
                    arranged = true;
                }
                if (operation.equals("setup")) {
                    check(!arranged, "Bag TCP fixture already arranged");
                    player.closeContainer();player.setGameMode(GameType.SURVIVAL);player.getInventory().clearContent();
                    var bag = emptyBag();var contents = new ItemStackHandler(24);contents.setStackInSlot(0, food());TransmutationLunchBagItem.setItems(bag, contents);var copy = bag.copy();
                    check((TransmutationLunchBagItem.getItems(bag) == TransmutationLunchBagItem.getItems(copy)) != marker.get("repaired").getAsBoolean(), "Native TCP copy ownership differs before input");
                    player.getInventory().setItem(9, bag);player.getInventory().setItem(10, copy);player.getInventory().setItem(20, new ItemStack(Items.DIAMOND, 7));player.inventoryMenu.broadcastFullState();arranged = true;
                }
                check(arranged, "Bag TCP fixture was not arranged");
                check(player.containerMenu == player.inventoryMenu && !player.isCreative() && !player.isSpectator(), "Native TCP menu/actor changed");
                var row = new JsonObject();row.addProperty("actor", id.toString());row.addProperty("menuId", player.containerMenu.containerId);row.addProperty("tcp", true);row.addProperty("serverPid", ProcessHandle.current().pid());
                row.addProperty("remoteAddress", player.connection.getConnection().getRemoteAddress().toString());var inventory = new JsonArray();for (int i = 0; i < player.getInventory().getContainerSize(); i++) inventory.add(stack(player.getInventory().getItem(i)));row.add("inventory", inventory);row.add("cursor", stack(player.containerMenu.getCarried()));
                row.addProperty("retainedFood", count(player.getInventory().getItem(9)));row.addProperty("copiedFood", count(player.getInventory().getItem(13)));row.addProperty("emptyBagExact", ItemStack.matches(player.getInventory().getItem(13), emptyBag()));row.addProperty("extractedExact", ItemStack.matches(player.getInventory().getItem(12), food()));latest = row.deepCopy();result.add("state", row);result.addProperty("passed", true);
                if (reopened != null) {
                    var expected = reopened.getAsJsonObject("expectedNativeState");
                    check(inventory.equals(expected.getAsJsonArray("inventory")) && row.get("cursor").equals(expected.get("cursor")), "Native login changed saved player item counts/components/cursor");
                    row.addProperty("nativeLoginReopened", true);row.addProperty("sourcePlayerStoreSHA256", reopened.getAsJsonObject("files").get("saved-player.dat").getAsString());latest = row.deepCopy();
                }
            } catch (Throwable failure) { result.addProperty("passed", false);result.addProperty("error", failure.toString()); }
            write(root.resolve("bag-response.json"), result);
        } catch (Exception failure) { throw new IllegalStateException("Owned bag TCP observation failed", failure); }
    }
    private void exportClosedPlayer() {
        if (actor == null || latest == null) return;
        try {
            var game = FMLPaths.GAMEDIR.get().toRealPath();var source = game.resolve("probe-world/playerdata").resolve(actor + ".dat").toRealPath();check(source.startsWith(game) && Files.size(source) < 2_097_152, "Foreign or oversized native player store");
            var target = root.resolve("saved-player.dat");Files.copy(source, target);var result = new JsonObject();result.addProperty("owner", "portfolio8-cookery-bag-player-store");result.addProperty("nativeServerStopped", true);result.addProperty("producerPid", ProcessHandle.current().pid());result.addProperty("actor", actor.toString());result.addProperty("nonce", marker.get("nonce").getAsString());result.addProperty("sha256", java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(target))));result.add("lastNativeState", latest);write(root.resolve("saved-player.json"), result);
        } catch (Exception failure) { throw new IllegalStateException("Owned closed player export failed", failure); }
    }
    private com.google.gson.JsonElement stack(ItemStack stack) { return ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, server.registryAccess()), stack).getOrThrow(); }
    private static ItemStack emptyBag() { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:transmutation_lunch_bag"));check(item instanceof TransmutationLunchBagItem, "Native lunch bag missing");var bag = new ItemStack(item);bag.set(DataComponents.CUSTOM_NAME, Component.literal("Native menu lunch bag"));return bag; }
    private static ItemStack food() { var food = new ItemStack(Items.APPLE, 3);food.set(DataComponents.CUSTOM_NAME, Component.literal("Menu retained fruit"));return food; }
    private static int count(ItemStack bag) { if (!(bag.getItem() instanceof TransmutationLunchBagItem)) return 0;var contents = TransmutationLunchBagItem.getItems(bag);int count = 0;for (int i = 0; i < contents.getSlots(); i++) count += contents.getStackInSlot(i).getCount();return count; }
    private static void write(Path path, JsonObject value) throws java.io.IOException {
        var pending = path.resolveSibling(path.getFileName() + ".pending");Files.writeString(pending, value.toString());
        try { Files.move(pending, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException unsupported) { Files.move(pending, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
