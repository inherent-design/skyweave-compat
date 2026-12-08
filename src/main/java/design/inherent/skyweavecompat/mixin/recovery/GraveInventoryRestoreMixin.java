package design.inherent.skyweavecompat.mixin.recovery;

import com.b1n_ry.yigd.components.GraveComponent;
import design.inherent.skyweavecompat.recovery.GraveInventorySync;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GraveComponent.class, remap = false)
public abstract class GraveInventoryRestoreMixin {
    @Inject(method = "applyToPlayer(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;ZLjava/util/function/Predicate;)V",
            at = @At("RETURN"))
    private void skyweave$publishRestoredInventory(ServerPlayer player,
            net.minecraft.server.level.ServerLevel level, net.minecraft.world.phys.Vec3 position,
            boolean owner, java.util.function.Predicate<?> rules, CallbackInfo ci) {
        GraveInventorySync.restored(player);
    }
}
