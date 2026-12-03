/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.harvest;

import design.inherent.skyweavecompat.OptionalIntegrations;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Explicit native picking families, without loading optional Cookery classes. */
final class NativeHarvests {
    private NativeHarvests() {}
    private static String cookery(BlockState state) {
        if (!"1.7.0-neoforge+mc1.21.1".equals(OptionalIntegrations.selection().installed().get("kaleidoscope_cookery"))) return "";
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("kaleidoscope_cookery") ? id.getPath() : "";
    }
    static boolean rice(BlockState state) { return cookery(state).equals("rice_crop"); }
    static int riceLocation(BlockState state) {
        var property = state.getBlock().getStateDefinition().getProperty("location");
        if (!(property instanceof IntegerProperty location)) throw new IllegalStateException("Unsupported rice location schema");
        return state.getValue(location);
    }
    static boolean picking(BlockState state) {
        return state.is(Blocks.SWEET_BERRY_BUSH) || glow(state)
                || switch (cookery(state)) { case "tomato_crop", "chili_crop", "tea_tree" -> true; default -> false; };
    }
    private static boolean glow(BlockState state) { return state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT); }
    static boolean allowedTool(BlockState state, ItemStack tool) {
        // Cookery deliberately refuses its own sickle in the native picking callback.
        return cookery(state).isEmpty() || !BuiltInRegistries.ITEM.getKey(tool.getItem()).toString().equals("kaleidoscope_cookery:sickle");
    }
    static boolean ripe(BlockState state) {
        if (state.is(Blocks.SWEET_BERRY_BUSH)) return state.getValue(SweetBerryBushBlock.AGE) >= 2;
        if (glow(state)) return CaveVines.hasGlowBerries(state);
        return cookery(state).equals("tea_tree") ? state.getValue((IntegerProperty) state.getBlock().getStateDefinition().getProperty("age")) == 5
                : state.getValue(BlockStateProperties.AGE_7) == 7;
    }
    static boolean pick(BlockState state, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        return state.is(Blocks.SWEET_BERRY_BUSH) || glow(state)
                ? state.useWithoutItem(level, player, hit).consumesAction()
                : state.useItemOn(player.getItemInHand(hand), level, player, hand, hit).consumesAction();
    }
}
