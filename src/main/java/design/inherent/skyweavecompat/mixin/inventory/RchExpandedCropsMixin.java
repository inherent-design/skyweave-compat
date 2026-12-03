/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.harvest.ExpandedHarvests;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "io.github.jamalam360.rightclickharvest.RightClickHarvest", remap = false)
abstract class RchExpandedCropsMixin {
    @WrapMethod(method = "onBlockUse")
    private static InteractionResult skyweave$batch(Player player, Level level, InteractionHand hand,
            BlockHitResult hit, boolean initial, Operation<InteractionResult> original) {
        boolean root = ExpandedHarvests.enter();
        try { return original.call(player, level, hand, hit, initial); }
        finally { ExpandedHarvests.exit(root); }
    }

    // This point follows RCH's spectator/hand/crouch, blacklist, hunger, XP, hoe and radius gates.
    @Inject(method = "onBlockUse", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/block/state/BlockState;getBlock()Lnet/minecraft/world/level/block/Block;"),
            cancellable = true, require = 1)
    private static void skyweave$extraCrop(Player player, Level level, InteractionHand hand, BlockHitResult hit,
            boolean initial, CallbackInfoReturnable<InteractionResult> result) {
        var extra = ExpandedHarvests.use(player, level, hand, hit, initial);
        if (extra != null) result.setReturnValue(extra);
    }

    // Native primary break/place events run once. Before any drops or writes, check the remainder.
    @WrapOperation(method = "completeHarvest", at = @At(value = "INVOKE",
            target = "Lio/github/jamalam360/rightclickharvest/RightClickHarvestPlatform;postPlaceEvent(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)Z"), require = 1)
    private static boolean skyweave$wholeHarvest(Level level, BlockPos pos, Player player, Operation<Boolean> original) {
        return original.call(level, pos, player) || ExpandedHarvests.refuseRemainder(level, pos, player);
    }

    @WrapOperation(method = "completeHarvest", at = @At(value = "INVOKE",
            target = "Lio/github/jamalam360/rightclickharvest/RightClickHarvest;dropStacks(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Z)V"), require = 1, allow = 1)
    private static void skyweave$nativePickingLoot(BlockState state, ServerLevel level, BlockPos pos,
            Entity actor, ItemStack tool, boolean replant, Operation<Void> original) {
        if (!(actor instanceof Player player) || !ExpandedHarvests.ownsPickingDrops(level, pos, player))
            original.call(state, level, pos, actor, tool, replant);
    }
}
