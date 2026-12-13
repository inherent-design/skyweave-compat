/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Refused placement keeps its original carried NBT and cannot run success scripts or clear custody. */
@Mixin(targets = "tschipp.carryon.common.carry.PlacementHandler", remap = false)
abstract class CarryOnStackCustodyMixin {
    @WrapOperation(method = "tryStackEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 2, allow = 2)
    private static boolean skyweave$observeSpawn(Level level, Entity entity, Operation<Boolean> original,
            @Share("stackRefused") LocalBooleanRef refused, @Share("stackSpawned") LocalRef<Entity> spawned) {
        boolean added = original.call(level, entity);
        if (added) spawned.set(entity); else refused.set(true);
        return added;
    }
    @WrapOperation(method = "tryStackEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;startRiding(Lnet/minecraft/world/entity/Entity;Z)Z"), require = 2, allow = 2)
    private static boolean skyweave$observeMount(Entity passenger, Entity vehicle, boolean force, Operation<Boolean> original,
            @Share("stackRefused") LocalBooleanRef refused) {
        boolean mounted = !refused.get() && original.call(passenger, vehicle, force);
        if (!mounted) refused.set(true);
        return mounted;
    }
    @Inject(method = "tryStackEntity", at = @At(value = "INVOKE", target = "Ltschipp/carryon/common/carry/CarryOnData;getActiveScript()Ljava/util/Optional;", ordinal = 0), cancellable = true, require = 1, allow = 1)
    private static void skyweave$keepRefusedCarry(ServerPlayer actor, Entity target, CallbackInfo callback,
            @Share("stackRefused") LocalBooleanRef refused, @Share("stackSpawned") LocalRef<Entity> spawned) {
        if (!refused.get()) return;
        // Only this attempt's freshly spawned copy is retired. Existing players/passengers stay native.
        if (spawned.get() != null) spawned.get().discard();
        actor.displayClientMessage(Component.translatable("skyweave_compat.carryon.stack_refused"), true);
        callback.cancel();
    }
}
