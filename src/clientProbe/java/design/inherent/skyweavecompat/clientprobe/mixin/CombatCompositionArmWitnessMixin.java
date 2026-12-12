package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.CombatCompositionReview;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.impl.AnimationProcessor;
import dev.kosmx.playerAnim.core.util.Vec3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="design.inherent.skyweavecompat.client.CombatPitch",remap=false)
abstract class CombatCompositionArmWitnessMixin {
    @Inject(method="arm",at=@At("RETURN"),require=1,remap=false)
    private static void arm(AnimationProcessor processor,String part,TransformType type,Vec3f input,Vec3f nativeArm,CallbackInfoReturnable<Vec3f> ci){CombatCompositionReview.arm(processor,part,type,input,nativeArm,ci.getReturnValue());}
}
