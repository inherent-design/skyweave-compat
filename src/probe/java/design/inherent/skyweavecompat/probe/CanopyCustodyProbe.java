/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitRig;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.level.storage.PlayerDataStorage;
import top.theillusivec4.curios.api.CuriosApi;

/** Actual native player-data save/load on fresh constructed actors, independently from online/menu proof. */
final class CanopyCustodyProbe {
    static JsonObject run(MinecraftServer server) throws Exception {
        check(server.isSameThread(), "Canopy custody left the server thread");
        var field = PlayerList.class.getDeclaredField("playerIo"); field.setAccessible(true);
        var storage = (PlayerDataStorage)field.get(server.getPlayerList());
        var root = Path.of("").toRealPath(); var directory = storage.getPlayerDir().toPath().toRealPath();
        check(directory.startsWith(root) && directory.endsWith("probe-world/playerdata"), "Foreign canopy player-data storage");
        var profile = new GameProfile(UUID.nameUUIDFromBytes("skyweave-canopy-custody".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "CanopyDiskProbe");
        var file = directory.resolve(profile.getId() + ".dat");
        if (Boolean.getBoolean("neighbors.probe.canopyCustodyRead")) return reopen(server, storage, root, file, profile);
        check(!Files.exists(file), "Preserve existing canopy player file");
        var writer = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var reader = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var channels = new ArrayList<EmbeddedChannel>();
        try {
            for (var player : List.of(writer, reader)) {
                var connection = new Connection(PacketFlow.SERVERBOUND); channels.add(new EmbeddedChannel(connection));
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
                new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
            }
            var canopy = named("parachutist:blue_parachute", "Saved canopy payload");
            var fabricInput = net.minecraft.world.item.crafting.CraftingInput.of(3, 1,
                    List.of(canopy, new ItemStack(Items.YELLOW_DYE), new ItemStack(Items.RED_DYE)));
            canopy = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, fabricInput, server.overworld())
                    .orElseThrow().value().assemble(fabricInput, server.registryAccess());
            check(com.diggydwarff.parachutist.FabricData.painted(canopy), "Native custody pattern setup failed");
            var blank = named("travelersbackpack:blank_upgrade", "Saved blank payload");
            var module = CanopyModule.create(canopy, blank);
            var rig = named("parachutist:red_wingsuit", "Saved rig"); rig.setDamageValue(37);
            check(WingsuitRig.attach(rig, named("parachutist:yellow_parachute", "Independent rig canopy")), "Native rig setup failed");
            var backpack = named("travelersbackpack:standard", "Saved backpack");
            var wrapper = BackpackWrapper.fromStack(backpack);
            wrapper.getUpgrades().setStackInSlot(0, module.copy());
            check(wrapper.getStorage().insertItem(0, new ItemStack(Items.DIAMOND, 7), false).isEmpty(), "Native cargo setup failed");
            var inventory = CuriosApi.getCuriosInventory(writer).orElseThrow();
            inventory.getStacksHandler("body").orElseThrow().getStacks().setStackInSlot(0, rig);
            inventory.getStacksHandler("back").orElseThrow().getStacks().setStackInSlot(0, backpack);
            writer.setItemSlot(EquipmentSlot.CHEST, named("minecraft:iron_chestplate", "Saved armor"));
            writer.getInventory().setItem(3, named("parachutist:parachute", "Loose assembly"));
            var before = snapshot(writer);
            var expected = root.resolve("canopy-custody-expected.nbt");
            check(!Files.exists(expected), "Preserve existing canopy expectation");
            net.minecraft.nbt.NbtIo.writeCompressed(before, expected);
            storage.save(writer);
            check(Files.isRegularFile(file) && Files.size(file) > 0 && Files.size(file) < 1_048_576, "Native player-data write missing or unbounded");
            var hash = sha(file);
            check(storage.load(reader).isPresent(), "Native player-data load failed");
            check(hash.equals(sha(file)), "Native load rewrote saved player bytes");
            check(before.equals(snapshot(reader)), "Saved player equipment/inventory components changed");
            var loadedPack = CuriosApi.getCuriosInventory(reader).orElseThrow().getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0);
            var loaded = BackpackWrapper.fromStack(loadedPack);
            var recoveredModule = loaded.getUpgrades().getStackInSlot(0);
            check(ItemStack.matches(module, recoveredModule) && ItemStack.matches(CanopyModule.canopy(recoveredModule), canopy)
                    && ItemStack.matches(CanopyModule.blank(recoveredModule), blank), "Native disk load lost nested module payloads");
            check(loaded.getStorage().getStackInSlot(0).is(Items.DIAMOND) && loaded.getStorage().getStackInSlot(0).getCount() == 7,
                    "Native disk load lost unrelated backpack cargo");
            Files.copy(file, root.resolve("canopy-custody-player.dat"));
            var result = new JsonObject(); result.addProperty("passed", true); result.addProperty("playerFileSha256", hash);
            result.addProperty("expectedSha256", sha(expected)); result.addProperty("playerUuid", profile.getId().toString());
            result.addProperty("pid", ProcessHandle.current().pid()); result.addProperty("mode", "write-and-same-JVM-read");
            result.addProperty("scope", "Original PlayerDataStorage save/load into a fresh ServerPlayer in one JVM; exact inventory, Body rig, Back module/blank/canopy/cargo and Chest armor. Constructed actors with mock outbound endpoints; no online login, fresh-JVM reopen, menu operations, OFF migration, whole-save or Reliable Gliders conversion");
            return result;
        } finally { for (var channel : channels) channel.finishAndReleaseAll(); }
    }
    private static JsonObject reopen(MinecraftServer server, PlayerDataStorage storage, Path root, Path file, GameProfile profile) throws Exception {
        var expectedFile = root.resolve("canopy-custody-expected.nbt");
        check(Files.isRegularFile(file) && Files.isRegularFile(expectedFile) && Files.size(file) < 1_048_576
                && Files.size(expectedFile) < 1_048_576, "Missing or unbounded closed canopy input");
        var hash = sha(file); var expectedHash = sha(expectedFile);
        var expected = net.minecraft.nbt.NbtIo.readCompressed(expectedFile, net.minecraft.nbt.NbtAccounter.create(1_048_576));
        var reader = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
        try {
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, reader, CommonListenerCookie.createInitial(profile, false));
            check(storage.load(reader).isPresent(), "Fresh-JVM native player-data load failed");
            check(expected.equals(snapshot(reader)), "Fresh-JVM load changed encoded equipment or inventory");
            var inventory = CuriosApi.getCuriosInventory(reader).orElseThrow();
            var rig = inventory.getStacksHandler("body").orElseThrow().getStacks().getStackInSlot(0);
            check(WingsuitRig.loaded(rig) && rig.getDamageValue() == 37, "Fresh-JVM rig or original wear missing");
            check(ItemStack.matches(WingsuitRig.parachute(rig), com.diggydwarff.parachutist.ParachuteState.equipped(reader)), "Loaded rig source priority differs");
            var backpack = inventory.getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0);
            var loaded = BackpackWrapper.fromStack(backpack); var module = loaded.getUpgrades().getStackInSlot(0);
            boolean adapterActive=design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_BACKPACK);
            check(adapterActive!=Boolean.getBoolean("neighbors.probe.canopyCustodyInactive"), "Actual backpack adapter state differs from reader control");
            if(adapterActive)check(loaded.getUpgrade(design.inherent.skyweavecompat.parachutist.backpack.CanopyUpgrade.class).isPresent(), "Loaded native upgrade missing");
            else check(module.getItem().getClass()==net.minecraft.world.item.Item.class && !loaded.getUpgradeManager().hasUpgradeInSlot(0), "Explicit false activated native canopy upgrade");
            check(!CanopyModule.canopy(module).isEmpty() && !CanopyModule.blank(module).isEmpty(), "Loaded nested payloads missing");
            check(com.diggydwarff.parachutist.FabricData.painted(CanopyModule.canopy(module)), "Fresh-JVM native fabric pattern missing");
            check(loaded.getStorage().getStackInSlot(0).is(Items.DIAMOND) && loaded.getStorage().getStackInSlot(0).getCount() == 7, "Fresh-JVM cargo differs");
            check(expected.equals(snapshot(reader)), "Native source/manager queries changed saved components");
            check(hash.equals(sha(file)) && expectedHash.equals(sha(expectedFile)), "Native reopen rewrote source snapshot files");
            net.minecraft.nbt.NbtIo.writeCompressed(snapshot(reader), root.resolve("canopy-custody-observed.nbt"));
            Files.copy(file, root.resolve("canopy-custody-player.dat"));
            var result = new JsonObject(); result.addProperty("passed", true); result.addProperty("mode", "fresh-JVM-read");
            result.addProperty("playerFileSha256", hash); result.addProperty("expectedSha256", expectedHash);
            result.addProperty("observedSha256", sha(root.resolve("canopy-custody-observed.nbt")));
            result.addProperty("playerUuid", profile.getId().toString()); result.addProperty("pid", ProcessHandle.current().pid());
            result.addProperty("backpackAdapterActive",adapterActive);result.addProperty("upgradeSlotActive",loaded.getUpgradeManager().hasUpgradeInSlot(0));
            if(!adapterActive) {
                storage.save(reader);
                check(expected.equals(snapshot(reader)), "Disabled native save changed equipment or inventory");
                Files.copy(file,root.resolve("canopy-custody-resaved.dat"));
                result.addProperty("resavedSha256",sha(root.resolve("canopy-custody-resaved.dat")));
                result.addProperty("disabledNativeSave",true);
            }
            result.addProperty("scope", "Separate JVM original PlayerDataStorage load, exact inventory/equipment and Curios rig/module payloads, fabric/cargo/manager and rig priority. Inactive control also saves only its copied player file and exports that new artifact. Constructed actor/mock outbound only; no connected login, fresh client, chunks/whole-save migration or flight claim.");
            return result;
        } finally { channel.finishAndReleaseAll(); }
    }
    private static net.minecraft.nbt.CompoundTag snapshot(ServerPlayer player) {
        var tag = new net.minecraft.nbt.CompoundTag(); var lookup = player.registryAccess();
        for (var slot : EquipmentSlot.values()) tag.put("equipment/" + slot.getName(), player.getItemBySlot(slot).saveOptional(lookup));
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) tag.put("inventory/" + i, player.getInventory().getItem(i).saveOptional(lookup));
        var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
        for (var slot : List.of("body", "back")) tag.put("curios/" + slot, inventory.getStacksHandler(slot).orElseThrow().getStacks().getStackInSlot(0).saveOptional(lookup));
        return tag;
    }
    private static ItemStack named(String id, String name) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing custody item " + id);
        var stack = new ItemStack(item); stack.set(DataComponents.CUSTOM_NAME, Component.literal(name)); return stack;
    }
    private static String sha(Path path) throws Exception {
        return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
