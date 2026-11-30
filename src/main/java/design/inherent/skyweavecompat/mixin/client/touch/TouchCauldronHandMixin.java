package design.inherent.skyweavecompat.mixin.client.touch;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.touch.EnhancedCauldronContacts;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Select the cauldron action hand without writing a pose, inventory, or interaction result. */
@Mixin(targets = "strm.touchnmotion.blockuse.BlockUse", priority = 1500, remap = false)
abstract class TouchCauldronHandMixin {
    @WrapMethod(method = "hand")
    private static boolean skyweave$cauldronHand(AbstractClientPlayer player, @Coerce Object frame,
            @Coerce Object state, @Coerce Object space, Vec3 target, Vector3f grip, float weight,
            Object owner, Operation<Boolean> original) {
        boolean right = original.call(player, frame, state, space, target, grip, weight, owner);
        return EnhancedCauldronContacts.presentationRight(player, state, right);
    }
}
