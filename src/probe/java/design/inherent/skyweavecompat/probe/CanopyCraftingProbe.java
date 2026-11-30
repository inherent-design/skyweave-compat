/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.FabricData;
import com.diggydwarff.parachutist.WingsuitRig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;

/** Native menu/result-slot debit and remainders; constructed actor, not screen/network input. */
final class CanopyCraftingProbe {
    private final ServerPlayer player;
    private final MinecraftServer server;
    private final BlockPos table = new BlockPos(0, 80, 0);
    private final JsonArray cases = new JsonArray();
    private int menuId = 700;

    private CanopyCraftingProbe(MinecraftServer server, ServerPlayer player) { this.server = server; this.player = player; }

    static JsonObject run(MinecraftServer server) throws Exception {
        return run(server, false, null);
    }
    static JsonObject runModules(MinecraftServer server, JsonObject parent) throws Exception {
        return run(server, true, parent);
    }
    private static JsonObject run(MinecraftServer server, boolean modulesOnly, JsonObject parent) throws Exception {
        check(server.isSameThread() && OptionalIntegrations.enabled(Feature.PARACHUTIST_BACKPACK), "Crafting kernel needs actual server/module admission");
        var profile = new GameProfile(UUID.nameUUIDFromBytes("skyweave-canopy-crafting".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "CanopyCraftProbe");
        var player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        try {
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
            var probe = new CanopyCraftingProbe(server, player);
            var result = new JsonObject(); result.addProperty("passed", false); result.add("cases", probe.cases);
            if (parent != null) parent.add("nativeMenus", result);
            server.overworld().setBlockAndUpdate(probe.table, Blocks.CRAFTING_TABLE.defaultBlockState());
            player.setPos(.5, 81, .5);
            player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 7));
            if (modulesOnly) probe.modules(); else probe.run();
            check(player.getInventory().getItem(3).is(Items.DIAMOND) && player.getInventory().getItem(3).getCount() == 7, "Crafting changed unrelated cargo");
            result.addProperty("passed", true);
            result.addProperty("scope", "Original CraftingMenu/result-slot PICKUP, actual ingredient debit and exact remainders. Constructed ServerPlayer with mock outbound endpoint and arranged inputs; no real screen, inbound click packet, gathering, fresh JVM or saved migration");
            return result;
        } finally { channel.finishAndReleaseAll(); }
    }

    private void modules() throws Exception {
        for (String name : java.util.stream.Stream.concat(java.util.stream.Stream.of("parachute"),
                java.util.Arrays.stream(net.minecraft.world.item.DyeColor.values()).map(color -> color.getName() + "_parachute")).toList()) {
            var canopy = item("parachutist:" + name); canopy.setCount(3);
            canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained menu " + name));
            canopy.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(net.minecraft.nbt.TagParser.parseTag("{custody:12}")));
            var blank = item("travelersbackpack:blank_upgrade"); blank.setCount(5);
            blank.set(DataComponents.CUSTOM_NAME, Component.literal("Retained menu blank"));
            var expected = CanopyModule.create(canopy, blank);
            var module = craft("combine-" + name, List.of(canopy, blank), expected,
                    List.of(canopy.copyWithCount(2), blank.copyWithCount(4)));
            craft("recover-" + name, List.of(module), blank.copyWithCount(1), List.of(canopy.copyWithCount(1)));
        }
        var canopy = item("parachutist:parachute"); var blank = item("travelersbackpack:blank_upgrade");
        canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Patterned menu canopy"));
        var dyeInput = CraftingInput.of(3, 1, List.of(canopy, new ItemStack(Items.RED_DYE), new ItemStack(Items.YELLOW_DYE)));
        var painted = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, dyeInput, server.overworld()).orElseThrow()
                .value().assemble(dyeInput, server.registryAccess());
        check(FabricData.painted(painted), "Native pattern recipe did not produce patterned canopy");
        var paintedModule = craft("combine-native-pattern", List.of(painted, blank), CanopyModule.create(painted, blank), List.of());
        craft("recover-native-pattern", List.of(paintedModule), blank, List.of(painted));
        var module = CanopyModule.create(canopy, blank);
        for (var contents : List.of(List.of(canopy), List.of(blank, canopy), List.of(canopy.copyWithCount(2), blank),
                List.of(canopy, blank.copyWithCount(2)), List.of(canopy, blank, new ItemStack(Items.DIAMOND)))) {
            var invalid = new ItemStack(CanopyModule.item());
            invalid.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(contents));
            craft("invalid-module-payload-" + cases.size(), List.of(invalid), ItemStack.EMPTY, List.of(invalid));
        }
        for (var invalid : List.of(List.of(new ItemStack(CanopyModule.item())), List.of(module.copyWithCount(2)), List.of(module, module.copy()),
                List.of(module, blank), List.of(canopy, canopy.copy(), blank), List.of(canopy, blank, new ItemStack(Items.STONE))))
            craft("invalid-" + cases.size(), invalid, ItemStack.EMPTY, invalid);
    }

    private void run() {
        var assembly = item("parachutist:parachute");
        var grid = new ArrayList<>(List.of(new ItemStack(Items.WHITE_WOOL, 2), new ItemStack(Items.RED_WOOL, 2), new ItemStack(Items.BLUE_WOOL, 2),
                new ItemStack(Items.CHAIN, 2), new ItemStack(Items.LEATHER, 2), new ItemStack(Items.CHAIN, 2),
                item("simulated:rope_coupling"), ItemStack.EMPTY, item("simulated:rope_coupling")));
        grid.get(6).setCount(2); grid.get(8).setCount(2);
        var remaining = grid.stream().map(stack -> { var copy = stack.copy(); if (!copy.isEmpty()) copy.shrink(1); return copy; }).toList();
        assembly = craft("neutral-assembly", grid, assembly, remaining);
        check(!FabricData.painted(assembly), "Shaped assembly is not native neutral output");
        assembly.set(DataComponents.CUSTOM_NAME, Component.literal("Menu canopy"));
        var dyeInput = CraftingInput.of(3, 1, List.of(assembly, new ItemStack(Items.RED_DYE), new ItemStack(Items.YELLOW_DYE)));
        var nativeDyed = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, dyeInput, server.overworld()).orElseThrow().value().assemble(dyeInput, server.registryAccess());
        var dyed = craft("native-fabric-dye", List.of(assembly, new ItemStack(Items.RED_DYE), new ItemStack(Items.YELLOW_DYE)), nativeDyed, List.of());
        check(FabricData.painted(dyed), "Native fabric recipe did not retain pattern");
        var suit = item("parachutist:blue_wingsuit"); suit.setDamageValue(37); suit.set(DataComponents.CUSTOM_NAME, Component.literal("Menu suit"));
        var expectedRig = suit.copy(); check(WingsuitRig.attach(expectedRig, dyed.copy()), "Native reference rig attachment refused");
        var rig = craft("combine-rig", List.of(suit, dyed), expectedRig, List.of());
        var recovered = craft("recover-rig", List.of(rig), suit, List.of(dyed));
        check(ItemStack.matches(recovered, suit), "Menu rig recovery changed suit");
        var blank = item("travelersbackpack:blank_upgrade"); blank.set(DataComponents.CUSTOM_NAME, Component.literal("Menu blank"));
        var module = craft("combine-module", List.of(dyed, blank), CanopyModule.create(dyed, blank), List.of());
        craft("recover-module", List.of(module), blank, List.of(dyed));
    }

    private ItemStack craft(String name, List<ItemStack> input, ItemStack expected, List<ItemStack> remaining) {
        check(input.size() <= 9 && remaining.size() <= 9, "Crafting fixture grid exceeds native table");
        var menu = new CraftingMenu(++menuId, player.getInventory(), ContainerLevelAccess.create(server.overworld(), table));
        player.containerMenu = menu;
        check(menu.stillValid(player) && menu.getCarried().isEmpty(), "Native table/cursor admission failed");
        for (int i = 0; i < input.size(); i++) menu.getSlot(i + 1).set(input.get(i).copy());
        check(ItemStack.matches(menu.getSlot(0).getItem(), expected), "Native menu result differs: " + name);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        check(ItemStack.matches(menu.getCarried(), expected), "Native result pickup differs: " + name);
        for (int i = 0; i < 9; i++) check(ItemStack.matches(menu.getSlot(i + 1).getItem(), i < remaining.size() ? remaining.get(i) : ItemStack.EMPTY), "Native debit/remainder differs: " + name + " slot" + i);
        var output = menu.getCarried().copy(); menu.setCarried(ItemStack.EMPTY);
        // The fixture retains checked remainders for the next arranged input, rather than dropping them on close.
        for (int i = 1; i <= 9; i++) menu.getSlot(i).set(ItemStack.EMPTY);
        menu.removed(player); player.containerMenu = player.inventoryMenu;
        var row = new JsonObject(); row.addProperty("case", name); row.addProperty("menuId", menuId); row.addProperty("passed", true); cases.add(row);
        return output;
    }

    private static ItemStack item(String id) { var value = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(value != Items.AIR, "Missing native crafting input: " + id); return new ItemStack(value); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
