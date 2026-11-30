package design.inherent.skyweavecompat.mixin.client.cape;

import design.inherent.skyweavecompat.client.cape.CapeTorsoOwnership;
import design.inherent.skyweavecompat.client.cape.TouchCapeSnapshot;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "strm.touchnmotion.cape.CapeAndElytra$Carried", remap = false)
abstract class TouchCapeSnapshotMixin implements TouchCapeSnapshot {
    @Unique private CapeTorsoOwnership.Snapshot skyweave$snapshot;

    @Inject(method = "<init>(Lorg/joml/Matrix4f;D)V", at = @At("RETURN"), require = 1, allow = 1, remap = false)
    private void capture(Matrix4f delta, double frame, CallbackInfo result) {
        skyweave$snapshot = CapeTorsoOwnership.recordSnapshot();
    }

    @Override public CapeTorsoOwnership.Snapshot skyweave$snapshot() { return skyweave$snapshot; }
}
