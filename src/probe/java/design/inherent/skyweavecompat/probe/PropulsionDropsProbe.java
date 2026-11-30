/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.simibubi.create.content.decoration.copycat.CopycatBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Real block drop dispatch and game-mode removal in the marked recipe fixture, not standalone loot rolls. */
final class PropulsionDropsProbe {
    static void inspect(MinecraftServer server, JsonObject report) {
        var level = server.overworld(); var player = FakePlayerFactory.getMinecraft(level);
        player.setGameMode(GameType.SURVIVAL); var pos = new BlockPos(240, 96, 240);
        var drops = new ArrayList<ItemStack>();
        Consumer<EntityJoinLevelEvent> observer = event -> {
            if (event.getLevel() == level && event.getEntity() instanceof ItemEntity item
                    && item.position().distanceToSqr(Vec3.atCenterOf(pos)) < 16) {
                drops.add(item.getItem().copy()); event.setCanceled(true);
            }
        };
        var rows = new JsonArray(); report.add("propulsionBlockDrops", rows);
        NeoForge.EVENT_BUS.addListener(observer);
        try {
            for (String name : List.of("copycat_wing", "copycat_wing_8", "copycat_wing_12",
                    "symmetric_copycat_wing", "symmetric_copycat_wing_8", "symmetric_copycat_wing_12", "platinum_casing")) {
                var id = ResourceLocation.fromNamespaceAndPath("createpropulsion", name);
                check(BuiltInRegistries.BLOCK.containsKey(id), "Missing native block " + id);
                var block = BuiltInRegistries.BLOCK.get(id); boolean wing = name.contains("wing");
                String base = name.startsWith("symmetric_") ? "symmetric_copycat_wing" : "copycat_wing";
                var returned = wing ? BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("createpropulsion", base)) : block.asItem();
                int count = name.endsWith("_12") ? 3 : name.endsWith("_8") ? 2 : 1;
                for (String operation : wing ? List.of("mining", "wrench") : List.of("mining")) {
                    for (boolean material : wing ? List.of(false, true) : List.of(false)) {
                        player.getInventory().clearContent(); player.setShiftKeyDown(operation.equals("wrench"));
                        var tool = operation.equals("wrench") ? BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")) : Items.DIAMOND_PICKAXE;
                        check(tool != Items.AIR, "Missing original removal tool");
                        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
                        player.setPos(Vec3.atCenterOf(pos.above()));
                        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                        level.setBlockAndUpdate(pos, block.defaultBlockState());
                        var consumed = new ItemStack(Items.GOLD_BLOCK);
                        consumed.set(DataComponents.CUSTOM_NAME, Component.literal("Retained wing material"));
                        if (material) {
                            check(level.getBlockEntity(pos) instanceof CopycatBlockEntity, "Native wing block entity missing");
                            var copycat = (CopycatBlockEntity) level.getBlockEntity(pos);
                            copycat.setMaterial(Blocks.GOLD_BLOCK.defaultBlockState()); copycat.setConsumedItem(consumed.copy());
                        }
                        var state = level.getBlockState(pos);
                        var direct = Block.getDrops(state, level, pos, level.getBlockEntity(pos), player, player.getMainHandItem());
                        check(direct.size() == 1 && ItemStack.matches(direct.getFirst(), new ItemStack(returned, count)), "Native getDrops differs: " + name);
                        drops.clear(); boolean accepted;
                        if (operation.equals("wrench")) {
                            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                            accepted = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit).consumesAction();
                        } else accepted = player.gameMode.destroyBlock(pos);
                        check(accepted && level.getBlockState(pos).isAir(), "Original removal refused: " + name + "/" + operation);
                        var collected = new ArrayList<>(drops);
                        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                            var stack = player.getInventory().getItem(slot);
                            if (!stack.isEmpty() && !stack.is(tool)) collected.add(stack.copy());
                        }
                        int wings = 0, materials = 0;
                        for (var stack : collected) {
                            if (stack.is(returned)) wings += stack.getCount();
                            else {
                                check(material && ItemStack.isSameItemSameComponents(stack, consumed), "Foreign/changed material drop: " + name);
                                materials += stack.getCount();
                            }
                        }
                        check(wings == count && materials == (material ? 1 : 0), "Removal lost/duplicated wing/material: " + name + "/" + operation);
                        var row = new JsonObject(); row.addProperty("block", id.toString()); row.addProperty("operation", operation);
                        row.addProperty("arrangedMaterial", material); row.addProperty("nativeMethodOwner", block.getClass().getName());
                        row.addProperty("returnedItem", BuiltInRegistries.ITEM.getKey(returned).toString());
                        row.addProperty("returnedCount", wings); row.addProperty("materialCount", materials); rows.add(row);
                    }
                }
            }
        } finally {
            NeoForge.EVENT_BUS.unregister(observer); player.setShiftKeyDown(false); player.getInventory().clearContent();
            level.removeBlock(pos, false); level.removeBlock(pos.below(), false);
        }
        report.addProperty("propulsionDropScope", "Native getDrops plus original embedded FakePlayer game-mode mining/wrench Use; arranged material via original block-entity setters. Captured/canceled spawn requests and actual player inventory, not connected TCP, published item pickup, explosion, moving-body or whole-industry acceptance.");
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
