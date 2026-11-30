package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.fwa.JukeboxTransitions;
import design.inherent.skyweavecompat.client.fwa.JukeboxAnimation;
import fr.madu59.fwa.anims.JukeBoxAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The admitted constructor gets only its decoded source; unrelated constructors retain their native behavior. */
@Mixin(value = JukeBoxAnimation.class, remap = false)
abstract class JukeboxConstructorMixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lfr/madu59/fwa/anims/JukeBoxAnimation;model:Lnet/minecraft/client/resources/model/BakedModel;"), require = 1, allow = 1)
    private BakedModel skyweave$currentResourceModel(BakedModel original) {
        return (Object) this instanceof JukeboxAnimation owned ? owned.currentModel() : original;
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lfr/madu59/fwa/anims/JukeBoxAnimation;getDefaultMusicDisc()Lnet/minecraft/world/item/ItemStack;"), require = 2, allow = 2)
    private ItemStack skyweave$noGuessedDisc(JukeBoxAnimation animation, Operation<ItemStack> original) {
        return JukeboxTransitions.constructing(animation.getPos()) == null ? original.call(animation) : ItemStack.EMPTY;
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/JukeboxBlockEntity;getTheItem()Lnet/minecraft/world/item/ItemStack;"), require = 2, allow = 2)
    private ItemStack skyweave$decodedDisc(JukeboxBlockEntity tile, Operation<ItemStack> original) {
        var source = JukeboxTransitions.constructing(tile.getBlockPos());
        return source == null ? original.call(tile) : source.stack().copy();
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSingleplayerServer()Lnet/minecraft/client/server/IntegratedServer;"), require = 1, allow = 1)
    private IntegratedServer skyweave$clientSourceOnly(Minecraft mc, Operation<IntegratedServer> original) {
        var animation = (JukeBoxAnimation) (Object) this;
        return JukeboxTransitions.constructing(animation.getPos()) == null ? original.call(mc) : null;
    }
}
