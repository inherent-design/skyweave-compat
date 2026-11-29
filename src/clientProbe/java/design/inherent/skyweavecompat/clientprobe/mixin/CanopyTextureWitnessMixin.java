/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.diggydwarff.parachutist.client.FabricTextures;
import design.inherent.skyweavecompat.clientprobe.ClientCanopyPresentation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=FabricTextures.class,remap=false)
abstract class CanopyTextureWitnessMixin {
    @Inject(method="get",at=@At("RETURN"),require=1)
    private static void texture(ItemStack stack,boolean parachute,CallbackInfoReturnable<ResourceLocation> ci){if(parachute)ClientCanopyPresentation.texture(stack,ci.getReturnValue());}
}
