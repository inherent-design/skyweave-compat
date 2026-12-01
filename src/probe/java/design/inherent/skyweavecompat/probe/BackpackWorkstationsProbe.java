/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import com.tiviacz.travelersbackpack.inventory.OpenContext;
import com.tiviacz.travelersbackpack.inventory.menu.BackpackItemMenu;
import com.tiviacz.travelersbackpack.inventory.upgrades.anvil.AnvilUpgrade;
import com.tiviacz.travelersbackpack.inventory.upgrades.stonecutter.StonecutterUpgrade;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** Original portable menus on constructed actors; no connected screen or personal gear. */
final class BackpackWorkstationsProbe {
    static void run(MinecraftServer server, JsonObject parent) {
        check(server.isSameThread(), "Portable workstation left native server thread");
        check(net.neoforged.fml.ModList.get().getModContainerById("travelersbackpack").orElseThrow()
                .getModInfo().getVersion().toString().equals("10.1.42"), "Unreviewed portable workstation provider");
        var out = new JsonObject(); parent.add("backpackWorkstations", out); out.addProperty("passed", false); var rows = new JsonArray(); out.add("cases", rows);
        for (String mode : new String[]{"rename", "material-repair", "invalid-addition", "too-expensive", "stonecutting"}) {
            var row = new JsonObject(); row.addProperty("case", mode); rows.add(row);
            try (var fixture = new Fixture(server, mode)) {
                if (mode.equals("stonecutting")) stonecutting(fixture, row);
                else anvil(fixture, mode, row);
                fixture.custody();
                var serialized = fixture.pack.save(server.registryAccess());
                var loaded = ItemStack.parse(server.registryAccess(), serialized).orElseThrow();
                check(ItemStack.matches(loaded, fixture.pack), "Portable native component codec changed stack");
                row.addProperty("nativeCodecExact", true);
                row.addProperty("cargoAndPackNameExact", true);
            }
            row.addProperty("nativeUserRetired", true); row.addProperty("passed", true);
        }
        out.addProperty("passed", true);
        out.addProperty("scope", "Native BackpackItemMenu.clicked/quickMoveStack and upgrade actions on constructed survival ServerPlayers with mock outbound connections. Actual loaded recipes, XP/material/cursor/cargo/components and in-memory native stack codec; no TCP/client input, disk reopen, arbitrary enchantment/permission or whole-pack acceptance.");
    }

    private static void anvil(Fixture f, String mode, JsonObject row) {
        var upgrade = f.wrapper.getUpgrade(AnvilUpgrade.class).orElseThrow();
        var input = new ItemStack(Items.IRON_PICKAXE); input.setDamageValue(mode.equals("material-repair") ? 200 : 37);
        var payload = new CompoundTag(); payload.putString("custody", "Portable input " + mode);
        input.set(DataComponents.CUSTOM_DATA, CustomData.of(payload));
        if (mode.equals("too-expensive")) input.set(DataComponents.REPAIR_COST, 63);
        upgrade.setStack(0, input.copy());
        if (mode.equals("material-repair") || mode.equals("too-expensive")) upgrade.setStack(1, new ItemStack(Items.IRON_INGOT, 3));
        if (mode.equals("invalid-addition")) upgrade.setStack(1, new ItemStack(Items.DIRT, 3));
        if (mode.equals("rename")) check(upgrade.setItemName("Portable exact name"), "Original name action refused");
        upgrade.createResult();
        int resultSlot = f.menu.mappedSlots.get(Optional.of(upgrade)).getLast();
        var before = f.pack.save(f.player.registryAccess()).copy();
        int cost = upgrade.getCost(); row.addProperty("cost", cost); row.addProperty("inputBefore", input.save(f.player.registryAccess()).toString());
        if (mode.equals("invalid-addition") || mode.equals("too-expensive")) {
            check(upgrade.getResult().isEmpty(), "Native invalid/expensive input produced output");
            f.menu.clicked(resultSlot, 0, ClickType.PICKUP, f.player);
            check(f.menu.getCarried().isEmpty() && f.player.experienceLevel == 20 && before.equals(f.pack.save(f.player.registryAccess())), "Refused portable operation changed custody/XP");
            row.addProperty("originalRefusalExact", true); return;
        }
        check(cost == (mode.equals("rename") ? 1 : 3), "Unexpected native portable XP cost");
        var expected = upgrade.getResult().copy();
        check(expected.is(Items.IRON_PICKAXE) && expected.get(DataComponents.CUSTOM_DATA).equals(input.get(DataComponents.CUSTOM_DATA)), "Native result lost custom components");
        check(expected.getDamageValue() == (mode.equals("rename") ? 37 : 14), "Native result repair damage differs");
        if (mode.equals("rename")) check(expected.getHoverName().getString().equals("Portable exact name"), "Native rename differs");
        f.player.experienceLevel = 0;
        f.menu.clicked(resultSlot, 0, ClickType.PICKUP, f.player);
        check(f.menu.getCarried().isEmpty() && before.equals(f.pack.save(f.player.registryAccess())) && f.player.experienceLevel == 0, "Insufficient-XP pickup changed custody");
        f.player.experienceLevel = 20;
        f.menu.clicked(resultSlot, 0, ClickType.PICKUP, f.player);
        check(ItemStack.matches(expected, f.menu.getCarried()), "Native menu pickup differs from original result");
        check(f.player.experienceLevel == 20 - cost, "Native portable XP debit differs");
        check(upgrade.getInputStack().isEmpty() && upgrade.getAdditionStack().isEmpty(), "Native anvil input/material debit differs");
        row.addProperty("result", expected.save(f.player.registryAccess()).toString());
        row.addProperty("insufficientXpRefused", true); row.addProperty("remainingLevels", f.player.experienceLevel);
        row.addProperty("actualResultPickup", true);
    }

    private static void stonecutting(Fixture f, JsonObject row) {
        var upgrade = f.wrapper.getUpgrade(StonecutterUpgrade.class).orElseThrow();
        var slots = f.menu.mappedSlots.get(Optional.of(upgrade));
        var inputSlot = f.menu.getSlot(slots.getFirst()); var outputSlot = f.menu.getSlot(slots.getLast());
        var input = new ItemStack(Items.STONE, 2); input.set(DataComponents.CUSTOM_NAME, Component.literal("Native stone input"));
        inputSlot.set(input.copy());
        int selected = -1;
        for (int i = 0; i < upgrade.getNumRecipes(); i++) if (upgrade.getRecipes().get(i).value().getResultItem(f.player.registryAccess()).is(Items.STONE_SLAB)) { selected = i; break; }
        check(selected >= 0 && upgrade.clickMenuButton(f.player, selected), "Native slab recipe not selectable");
        String selectedRecipe = upgrade.getRecipes().get(selected).id().toString();
        var expected = new ItemStack(Items.STONE_SLAB, 2);
        check(ItemStack.matches(expected, outputSlot.getItem()), "Native stonecutting yield differs");
        var before = f.pack.save(f.player.registryAccess()).copy(); int index = upgrade.getSelectedRecipeIndex(); var output = outputSlot.getItem().copy();
        check(!upgrade.clickMenuButton(f.player, -1) && !upgrade.clickMenuButton(f.player, upgrade.getNumRecipes()), "Native invalid recipe index accepted");
        check(index == upgrade.getSelectedRecipeIndex() && before.equals(f.pack.save(f.player.registryAccess())) && ItemStack.matches(output, outputSlot.getItem()), "Invalid recipe selection changed native state");
        f.menu.clicked(slots.getLast(), 0, ClickType.PICKUP, f.player);
        check(ItemStack.matches(expected, f.menu.getCarried()) && inputSlot.getItem().getCount() == 1 && inputSlot.getItem().getHoverName().equals(input.getHoverName()), "Native stonecutting pickup/input debit differs");
        int destination = -1;
        for (var slot : f.menu.slots) if (slot.container == f.player.getInventory() && slot.getContainerSlot() == 8) destination = slot.index;
        check(destination >= 0, "Original native player destination absent");
        f.menu.clicked(destination, 0, ClickType.PICKUP, f.player);
        check(f.menu.getCarried().isEmpty(), "Native result deposit left cursor");
        f.menu.quickMoveStack(f.player, slots.getLast());
        int slabs = 0;
        for (var stack : f.player.getInventory().items) if (stack.is(Items.STONE_SLAB)) slabs += stack.getCount();
        for (int i = 0; i < f.wrapper.getStorage().getSlots(); i++) if (f.wrapper.getStorage().getStackInSlot(i).is(Items.STONE_SLAB)) slabs += f.wrapper.getStorage().getStackInSlot(i).getCount();
        check(slabs == 4 && inputSlot.getItem().isEmpty() && outputSlot.getItem().isEmpty() && f.menu.getCarried().isEmpty(), "Native quick transfer did not conserve two stone to four slabs");
        check(f.player.experienceLevel == 20, "Stonecutting changed XP");
        row.addProperty("recipe", selectedRecipe);
        row.addProperty("nativePickupAndQuickTransfer", true); row.addProperty("totalSlabs", slabs); row.addProperty("invalidIndicesRefused", true);
    }

    private static final class Fixture implements AutoCloseable {
        final ServerPlayer player;
        final EmbeddedChannel channel;
        final ItemStack pack;
        final BackpackWrapper wrapper;
        final BackpackItemMenu menu;
        Fixture(MinecraftServer server, String mode) {
            var profile = new GameProfile(UUID.nameUUIDFromBytes(("portable-" + mode).getBytes(java.nio.charset.StandardCharsets.UTF_8)), "PortableActor");
            player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
            var connection = new Connection(PacketFlow.SERVERBOUND); channel = new EmbeddedChannel(connection);
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
            player.setPos(0.5, 81, 0.5); player.getAbilities().instabuild = false; player.experienceLevel = 20;
            pack = item("travelersbackpack:standard"); pack.set(DataComponents.CUSTOM_NAME, Component.literal("Native portable backpack"));
            var seed = BackpackWrapper.fromStack(pack); seed.getStorage().setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));
            var installed = item("travelersbackpack:" + (mode.equals("stonecutting") ? "stonecutter" : "anvil") + "_upgrade");
            installed.set(com.tiviacz.travelersbackpack.init.ModDataComponents.TAB_OPEN.get(), true);
            seed.getUpgrades().setStackInSlot(0, installed);
            player.getInventory().setItem(0, pack);
            wrapper = new BackpackWrapper(pack, OpenContext.ITEM, player, 0);
            menu = new BackpackItemMenu(1, player.getInventory(), wrapper); player.containerMenu = menu;
            check(wrapper.getPlayersUsing().contains(player), "Native portable menu did not retain user");
        }
        void custody() {
            check(pack.getHoverName().getString().equals("Native portable backpack"), "Native workstation changed pack name");
            check(wrapper.getStorage().getStackInSlot(0).is(Items.DIAMOND) && wrapper.getStorage().getStackInSlot(0).getCount() == 7, "Native workstation changed unrelated cargo");
        }
        @Override public void close() {
            player.closeContainer();
            check(!wrapper.getPlayersUsing().contains(player), "Native portable menu retained closed user");
            channel.finishAndReleaseAll();
        }
    }
    private static ItemStack item(String id) { var i = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(i != Items.AIR, "Missing portable input " + id); return new ItemStack(i); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
