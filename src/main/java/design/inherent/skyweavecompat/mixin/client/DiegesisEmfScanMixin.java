package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.rendering.DiegesisEmfClock;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Only the unset timer operand changes; native EMF/resource checks and writes still run. */
@Pseudo
@Mixin(targets = "com.pockyl.diegesis.impl.client.body.OtherAnimations", remap = false)
public abstract class DiegesisEmfScanMixin {
    @ModifyExpressionValue(method = "emfPlayerModel", at = @At(value = "FIELD",
            target = "Lcom/pockyl/diegesis/impl/client/body/OtherAnimations;emfCheckedAt:J",
            opcode = Opcodes.GETSTATIC), require = 1, allow = 1)
    private static long skyweave$initialResourceScan(long checkedAt, @Local(ordinal = 0) long now) {
        return DiegesisEmfClock.checkedAt(checkedAt, now);
    }
}
