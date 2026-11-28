/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import java.util.function.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "strm.touchnmotion.ModelSpace", remap = false)
abstract class WingsuitModelSpaceWitnessMixin {
    @Inject(method = "unturned", at = @At("HEAD"), require = 1)
    private static void before(LivingEntity actor, PoseStack pose, float partialTick, Consumer<AbstractClientPlayer> consumer, CallbackInfo callback) { ClientWingsuitPresentation.modelSpace("model-space-entry", actor, pose, "native input"); }
    @WrapOperation(method = "unturned", at = @At(value = "INVOKE", target = "Ljava/util/function/BiConsumer;accept(Ljava/lang/Object;Ljava/lang/Object;)V", ordinal = 0), require = 1, allow = 1)
    private static void orient(BiConsumer<Object, Object> callback, Object actor, Object pose, Operation<Void> original) {
        String source = callback.getClass().getName();
        ClientWingsuitPresentation.modelSpace("orient-before", actor, pose, source);
        original.call(callback, actor, pose);
        ClientWingsuitPresentation.modelSpace("orient-after", actor, pose, source);
    }
}
