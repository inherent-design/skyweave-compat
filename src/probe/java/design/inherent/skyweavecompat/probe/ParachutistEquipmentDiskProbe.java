/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitRig;
import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.PlayerDataStorage;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Real player-data I/O on constructed server actors; never an online or whole-save migration. */
final class ParachutistEquipmentDiskProbe {
    private static final java.util.List<String> CASES = java.util.List.of("body", "legacy-chest", "legacy-back");
    private ParachutistEquipmentDiskProbe() {}

    static JsonObject run(MinecraftServer server) throws Exception {
        String mode = System.getProperty("neighbors.probe.parachutistEquipmentDisk");
        check(java.util.Set.of("write", "read").contains(mode), "Explicit player-data disk role required");
        check(server.isSameThread(), "Player-data fixture left server owner thread");
        boolean policy = design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.PARACHUTIST_EQUIPMENT);
        var field = PlayerList.class.getDeclaredField("playerIo"); field.setAccessible(true);
        var storage = (PlayerDataStorage)field.get(server.getPlayerList());
        Path directory = storage.getPlayerDir().toPath().toRealPath();
        Path root = Path.of("").toRealPath();
        check(directory.startsWith(root) && directory.endsWith("probe-world/playerdata"), "Foreign player-data directory");
        Path expectedPath = root.resolve("parachutist-equipment-expected.nbt");
        var expected = mode.equals("write") ? new CompoundTag()
                : NbtIo.readCompressed(expectedPath, NbtAccounter.create(1_048_576));
        var report = new JsonObject(); var rows = new JsonArray(); var files = new JsonObject();
        report.addProperty("mode", mode); report.addProperty("wingsuitOnly", policy);
        report.addProperty("scope", "Original PlayerDataStorage save/load and saving/loading events across fresh JVMs; three constructed ServerPlayers with embedded outbound endpoints, actual Curios/Accessories/native item codecs. Not online login, whole-world or Reliable Gliders migration, UI recovery or conversion.");
        report.add("cases", rows); report.add("playerFiles", files);
        for (String name : CASES) {
            var id = UUID.nameUUIDFromBytes(("skyweave-e0-disk/" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var profile = new GameProfile(id, "WingDiskProbe");
            var player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
            var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
            player.setGameMode(GameType.SURVIVAL);
            int[] events = {0};
            java.util.function.Consumer<PlayerEvent.SaveToFile> saving = event -> {
                if (event.getEntity() == player) { check(server.isSameThread(), "Save event left owner thread"); events[0]++; }
            };
            java.util.function.Consumer<PlayerEvent.LoadFromFile> loading = event -> {
                if (event.getEntity() == player) { check(server.isSameThread(), "Load event left owner thread"); events[0]++; }
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, saving);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, loading);
            try {
                Path file = directory.resolve(id + ".dat");
                if (mode.equals("write")) {
                    check(!policy && !Files.exists(file), "Writer requires fresh native-policy OFF storage");
                    arrange(player, name);
                    expected.put(name, snapshot(player));
                    storage.save(player);
                    check(Files.isRegularFile(file) && Files.size(file) > 0 && Files.size(file) < 1_048_576,
                            "Native writer did not create the bounded player file");
                    check(NbtIo.readCompressed(file, NbtAccounter.create(1_048_576)).contains("Inventory"),
                            "Native player file missing inventory");
                } else {
                    check(Files.isRegularFile(file), "Missing copied player-data file");
                    String before = sha(file);
                    check(storage.load(player).isPresent(), "Native original player-data load failed");
                    check(before.equals(sha(file)), "Native read changed original player bytes");
                    var actual = snapshot(player);
                    NbtIo.writeCompressed(actual, root.resolve("parachutist-equipment-observed-" + name + ".nbt"));
                    check(expected.getCompound(name).equals(actual), "Saved equipment/components/preference differ: " + name);
                }
                check(events[0] == 1, "Native saving/loading event missing or duplicated");
                var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
                var body = inventory.getStacksHandler("body").orElseThrow().getStacks().getStackInSlot(0);
                var chest = player.getItemBySlot(EquipmentSlot.CHEST);
                var back = inventory.getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0);
                if (Boolean.getBoolean("neighbors.probe.parachutistEquipmentFilled")) {
                    var pack = name.equals("legacy-back") ? player.getInventory().getItem(3) : back;
                    var beforeQuery = pack.copy();
                    var cargo = backpackStorage(pack);
                    check(cargo.getSlots() >= 2 && cargo.getSlots() <= 256
                            && ItemStack.matches(cargo.getStackInSlot(0), cargo("minecraft:diamond", name, 7))
                            && ItemStack.matches(cargo.getStackInSlot(cargo.getSlots() - 1), cargo("minecraft:stick", name, 13)),
                            "Native loaded backpack cargo differs");
                    check(ItemStack.matches(pack, beforeQuery), "Native cargo read changed saved backpack components");
                }
                check(name.equals("legacy-chest") ? policy ? WingsuitState.equipped(player).isEmpty()
                        : WingsuitState.equipped(player) == chest : WingsuitState.equipped(player) == body,
                        "Native loaded source selection differs");
                // Current policy keeps an attached Body canopy; legacy Chest/Back items remain stored but inactive.
                var expectedCanopy = policy ? WingsuitRig.parachute(body) : name.equals("legacy-back") ? back
                        : WingsuitRig.parachute(WingsuitState.equipped(player));
                check(ItemStack.matches(ParachuteState.equipped(player), expectedCanopy),
                        "Native loaded canopy selection differs");
                var row = new JsonObject(); row.addProperty("case", name); row.addProperty("uuid", id.toString());
                row.addProperty("nativeFileEvents", events[0]);
                row.addProperty("snapshotBaselineCaptured", mode.equals("write"));
                if (mode.equals("read")) row.addProperty("componentsEqual", true);
                row.addProperty("bodyEmpty", body.isEmpty()); row.addProperty("chestItem", BuiltInRegistries.ITEM.getKey(chest.getItem()).toString());
                row.addProperty("backItem", BuiltInRegistries.ITEM.getKey(back.getItem()).toString());
                row.addProperty("filledBackpackChecked", Boolean.getBoolean("neighbors.probe.parachutistEquipmentFilled"));
                row.addProperty("nativeFlightSource", BuiltInRegistries.ITEM.getKey(WingsuitState.equipped(player).getItem()).toString());
                rows.add(row); files.addProperty(id + ".dat", sha(file));
            } finally {
                NeoForge.EVENT_BUS.unregister(saving); NeoForge.EVENT_BUS.unregister(loading);
                channel.finishAndReleaseAll();
            }
        }
        if (mode.equals("write")) {
            check(!Files.exists(expectedPath), "Preserve original equipment expectations");
            NbtIo.writeCompressed(expected, expectedPath);
        }
        report.addProperty("expectedSha256", sha(expectedPath)); report.addProperty("passed", true);
        return report;
    }

    private static void arrange(ServerPlayer player, String name) throws Exception {
        player.getInventory().clearContent();
        var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
        var body = inventory.getStacksHandler("body").orElseThrow();
        var back = inventory.getStacksHandler("back").orElseThrow();
        var head = inventory.getStacksHandler("head").orElseThrow();
        var wing = named("parachutist:blue_wingsuit", "Disk wing " + name); wing.setDamageValue(57);
        if (!name.equals("legacy-back")) wing.set(WingsuitRig.ATTACHED.get(), ItemContainerContents.fromItems(
                java.util.List.of(named("parachutist:blue_parachute", "Saved attachment " + name))));
        var backpack = named("travelersbackpack:standard", "Disk backpack " + name);
        if (Boolean.getBoolean("neighbors.probe.parachutistEquipmentFilled")) {
            var storage = backpackStorage(backpack);
            check(storage.getSlots() >= 2 && storage.getSlots() <= 256, "Native backpack storage shape differs");
            check(storage.insertItem(0, cargo("minecraft:diamond", name, 7), false).isEmpty()
                    && storage.insertItem(storage.getSlots() - 1, cargo("minecraft:stick", name, 13), false).isEmpty(),
                    "Native backpack cargo insertion failed");
        }
        var armor = named("minecraft:iron_chestplate", "Disk armor " + name); armor.setDamageValue(17);
        // Explicit fixture arrangement, not a permission/curse/GUI bypass qualification.
        body.getStacks().setStackInSlot(0, name.equals("legacy-chest") ? ItemStack.EMPTY : wing);
        body.getCosmeticStacks().setStackInSlot(0, named("parachutist:red_wingsuit", "Cosmetic only " + name));
        back.getStacks().setStackInSlot(0, name.equals("legacy-back") ? named("parachutist:red_parachute", "Legacy Back " + name) : backpack);
        head.getStacks().setStackInSlot(0, named("parachutist:parachutist_goggles", "Disk goggles " + name));
        player.setItemSlot(EquipmentSlot.CHEST, name.equals("legacy-chest") ? wing : armor);
        player.setItemSlot(EquipmentSlot.MAINHAND, named("parachutist:handheld_altimeter", "Disk altimeter " + name));
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.STONE, 3));
        player.getInventory().setItem(2, named("parachutist:red_bull", "Retained registered drink " + name));
        if (name.equals("legacy-back")) player.getInventory().setItem(3, backpack);
        if (name.equals("legacy-chest")) player.getInventory().setItem(4, armor);
    }

    private static CompoundTag snapshot(ServerPlayer player) {
        var tag = new CompoundTag(); var lookup = player.registryAccess();
        for (var slot : EquipmentSlot.values()) tag.put("equipment/" + slot.getName(), player.getItemBySlot(slot).saveOptional(lookup));
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) tag.put("inventory/" + i, player.getInventory().getItem(i).saveOptional(lookup));
        var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
        for (String name : java.util.List.of("body", "back", "head")) {
            var handler = inventory.getStacksHandler(name).orElseThrow();
            check(handler.getStacks().getSlots() == 1 && handler.getCosmeticStacks().getSlots() == 1, "Native slot shape differs");
            tag.put("curios/" + name, handler.getStacks().getStackInSlot(0).saveOptional(lookup));
            tag.put("cosmetic/" + name, handler.getCosmeticStacks().getStackInSlot(0).saveOptional(lookup));
        }
        tag.putString("nativeEquipControl", io.wispforest.accessories.api.AccessoriesCapability.get(player).getHolder().equipControl().name());
        return tag;
    }

    private static ItemStack named(String id, String name) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing native item: " + id);
        var stack = item.getDefaultInstance(); stack.set(DataComponents.CUSTOM_NAME, Component.literal(name)); return stack;
    }
    private static ItemStack cargo(String id, String name, int count) {
        var stack = named(id, "Saved cargo " + name + " " + id); stack.setCount(count); return stack;
    }
    private static net.neoforged.neoforge.items.ItemStackHandler backpackStorage(ItemStack stack) throws Exception {
        // The explicit fixture supplies the exact backpack provider; keep it out of the shipping mod's dependencies.
        var type = Class.forName("com.tiviacz.travelersbackpack.inventory.BackpackWrapper");
        var wrapper = type.getMethod("fromStack", ItemStack.class).invoke(null, stack);
        return (net.neoforged.neoforge.items.ItemStackHandler)type.getMethod("getStorage").invoke(wrapper);
    }
    private static String sha(Path path) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
