/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.probe.PrisonLandingCosts;
import design.inherent.skyweaveprison.world.MainIslands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Observes the exact authoritative metadata call on its actual worker. */
@Mixin(targets="design.inherent.skyweaveprison.LandingOwnership",remap=false)
abstract class JourneyOwnershipWitness {
    @WrapOperation(method="evaluate",at=@At(value="INVOKE",target="Ldesign/inherent/skyweaveprison/world/MainIslands$Surface;belongs(Ldesign/inherent/skyweaveprison/world/MainIslands$Main;II)Z"),require=1,allow=1)
    private static boolean prison$belongs(MainIslands.Surface surface,MainIslands.Main main,int x,int z,Operation<Boolean> original) {
        long began=System.nanoTime();
        try{return original.call(surface,main,x,z);}
        finally{PrisonLandingCosts.record("belongs",began,x,z);}
    }
    @WrapOperation(method="poll",at=@At(value="INVOKE",target="Ljava/util/concurrent/Executor;execute(Ljava/lang/Runnable;)V"),require=1,allow=1)
    private void prison$enqueued(java.util.concurrent.Executor executor,Runnable task,Operation<Void> original,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly=true) design.inherent.skyweaveprison.world.LandingColumns.Column column) {
        long began=System.nanoTime();
        try{original.call(executor,task);}
        finally{PrisonLandingCosts.record("ownership-enqueue",began,column.x(),column.z());}
    }
}
