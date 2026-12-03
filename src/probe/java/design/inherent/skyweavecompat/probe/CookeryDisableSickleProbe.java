/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.api.event.SickleHarvestEvent;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Native use action under default disable and explicit opt-out; no RCH or recipe ownership. */
final class CookeryDisableSickleProbe {
    static void run(MinecraftServer server, JsonObject report) {
        boolean disabled = System.getProperty("neighbors.probe.cookery").equals("sickle-disabled");
        check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.COOKERY_DISABLE_SICKLE) == disabled, "Wrong startup selection");
        var level = server.overworld();
        var player = FakePlayerFactory.getMinecraft(level);
        var origin = new BlockPos(100, 80, 100);
        player.setPos(Vec3.atCenterOf(origin));
        var sickle = BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:sickle"));
        check(sickle != Items.AIR, "Missing original sickle");
        var tool = new ItemStack(sickle); tool.setDamageValue(5);
        tool.set(DataComponents.CUSTOM_NAME, Component.literal("Retained sickle"));
        var original = tool.copy();
        var offhand = new ItemStack(Items.DIAMOND, 3);
        player.setItemInHand(InteractionHand.OFF_HAND, offhand.copy());
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var wheat = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
        var berries = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3);
        level.setBlockAndUpdate(origin.below(), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(origin.offset(2, -1, 0), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(origin, wheat); level.setBlockAndUpdate(origin.offset(2, 0, 0), berries);
        var clicked = origin.offset(1, 0, 0); level.setBlockAndUpdate(clicked, Blocks.STONE.defaultBlockState());
        int[] events = {0};
        java.util.function.Consumer<SickleHarvestEvent> observe = event -> { if (event.getEntity() == player) events[0]++; };
        var drops = new ArrayList<ItemStack>();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> capture = event -> {
            if (event.getLevel() == level && event.getEntity() instanceof ItemEntity item
                    && item.getX() > 95 && item.getX() < 110 && item.getY() > 75 && item.getY() < 85) {
                drops.add(item.getItem().copy()); event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, observe);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, capture);
        try {
            var hit = new BlockHitResult(Vec3.atCenterOf(clicked), Direction.UP, clicked, false);
            var result = sickle.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            if (disabled) {
                check(result == InteractionResult.PASS, "Disabled sickle consumed the action");
                check(level.getBlockState(origin).equals(wheat)
                        && level.getBlockState(origin.offset(2, 0, 0)).equals(berries), "Disabled sickle changed plants");
                check(events[0] == 0 && drops.isEmpty(), "Disabled sickle dispatched harvest work");
                check(ItemStack.isSameItemSameComponents(original, tool), "Disabled sickle changed existing item data");
                check(!player.getCooldowns().isOnCooldown(sickle), "Disabled sickle charged cooldown");
            } else {
                check(result.consumesAction(), "Opt-out did not restore native use");
                check(level.getBlockState(origin).is(Blocks.WHEAT)
                        && level.getBlockState(origin).getValue(CropBlock.AGE) == 0, "Native annual harvest not restored");
                check(level.getBlockState(origin.offset(2, 0, 0)).isAir(), "Retired berry repair remains active");
                check(events[0] > 0 && !drops.isEmpty(), "Native harvest was not dispatched");
                check(tool.getDamageValue() > original.getDamageValue()
                        && player.getCooldowns().isOnCooldown(sickle), "Native cost/cooldown not restored");
            }
            check(player.getMainHandItem() == tool && tool.get(DataComponents.CUSTOM_NAME).equals(original.get(DataComponents.CUSTOM_NAME)), "Existing sickle identity changed");
            check(player.getOffhandItem().getCount() == offhand.getCount()
                    && ItemStack.isSameItemSameComponents(player.getOffhandItem(), offhand), "Unrelated offhand changed");
            check(sickle.canAttackBlock(wheat, level, origin, player), "Left-click eligibility changed");
            var soil = origin.offset(10, 0, 0); level.setBlockAndUpdate(soil, Blocks.DIRT.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_HOE));
            Items.WOODEN_HOE.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(soil), Direction.UP, soil, false)));
            check(level.getBlockState(soil).is(Blocks.FARMLAND), "Unrelated hoe use was disabled");
            report.addProperty("disabled", disabled); report.addProperty("harvestEvents", events[0]);
            report.addProperty("dropStacks", drops.size()); report.addProperty("sickleDamage", tool.getDamageValue());
            report.addProperty("existingItemAndOffhandRetained", true); report.addProperty("ordinaryHoeUseRetained", true);
            report.addProperty("scope", "Native dedicated FakePlayer item-use action; no client packet, RCH, recipe, or left-click mining claim");
        } finally { NeoForge.EVENT_BUS.unregister(observe); NeoForge.EVENT_BUS.unregister(capture); }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
