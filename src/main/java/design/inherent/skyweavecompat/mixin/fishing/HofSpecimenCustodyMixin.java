package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Carry the immutable specimen onto the real released entity before native spawning and native recatch marking. */
@Mixin(targets = "com.pockyl.handson_fishing.angler.Release", remap = false)
abstract class HofSpecimenCustodyMixin {
    @Inject(method = "onUse", at = @At("HEAD"), cancellable = true, require = 1)
    private static void skyweave$portionIsNotLivingFish(PlayerInteractEvent.RightClickItem event, CallbackInfo ci) {
        var specimen = FishSpecimens.read(event.getItemStack());
        boolean unknown = FishSpecimens.hasData(event.getItemStack()) && specimen.isEmpty();
        boolean portion = specimen.filter(value -> value.origin().equals("processed-remainder")).isPresent();
        var player = event.getEntity();
        if (!player.isSecondaryUseActive() || !unknown && !portion) return;
        var eye = player.getEyePosition();
        var hit = event.getLevel().clip(new net.minecraft.world.level.ClipContext(eye,
                eye.add(player.getLookAngle().scale(4)), net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY, player));
        if (player.isSecondaryUseActive() && (unknown || portion)
                && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                && event.getLevel().getFluidState(hit.getBlockPos()).is(net.minecraft.tags.FluidTags.WATER)) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
            if (!event.getLevel().isClientSide()) event.getEntity().displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(unknown
                            ? "skyweave_compat.fishing.cannot_release_unknown" : "skyweave_compat.fishing.cannot_release_portion"), true);
            ci.cancel();
        }
    }
    @WrapOperation(method = "onUse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1, allow = 1)
    private static boolean skyweave$release(ServerLevel level, Entity fish, Operation<Boolean> original,
            @Local(argsOnly = true) PlayerInteractEvent.RightClickItem event) {
        FishSpecimens.read(event.getItemStack()).ifPresent(value -> fish.getPersistentData().put(FishSpecimens.ENTITY_KEY, FishSpecimens.encode(value)));
        if (com.pockyl.handson_fishing.compat.Starcatcher.isStandIn(fish)
                && fish instanceof net.minecraft.world.entity.LivingEntity living
                && living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY).is(event.getItemStack().getItem()))
            living.setItemSlot(net.minecraft.world.entity.EquipmentSlot.BODY, event.getItemStack().copyWithCount(1));
        return original.call(level, fish);
    }
}
