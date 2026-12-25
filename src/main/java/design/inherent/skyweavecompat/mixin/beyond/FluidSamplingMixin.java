package design.inherent.skyweavecompat.mixin.beyond;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.beyond.ContactSamplingScope;
import dev.ryanhcode.sable.api.physics.force.ForceGroup;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Preserve native world/force queries; capture grid invariants once per body, outside the point loop. */
@Mixin(targets="me.yassigame.sable_beyond.event.FlowingFluidSubLevelForceHandler", remap=false)
abstract class FluidSamplingMixin {
    @WrapMethod(method="applyFlowingFluidForces")
    private static void skyweave$body(ServerLevel level, ServerSubLevel body, double dt, ForceGroup group, Operation<Void> original) {
        try (var scope = ContactSamplingScope.open(
                OptionalIntegrations.enabled(Feature.BEYOND_FLUID_SAMPLING),
                OptionalIntegrations.enabled(Feature.BEYOND_FLUID_BOUNDS), level.getMinBuildHeight(), level.getMaxBuildHeight())) { original.call(level, body, dt, group); }
    }

    @WrapOperation(method="applyFlowingFluidForces", at=@At(value="INVOKE", target="Lme/yassigame/sable_beyond/event/FlowingFluidSubLevelForceHandler;sampleStride(III)I"), require=1, allow=1)
    private static int skyweave$grid(int width, int height, int depth, Operation<Integer> original,
            @Local(index=6) int minX, @Local(index=7) LocalIntRef minY, @Local(index=8) int minZ,
            @Local(index=9) int maxX, @Local(index=10) LocalIntRef maxY, @Local(index=11) int maxZ) {
        int stride = original.call(width, height, depth);
        ContactSamplingScope.prepare(minX, minY.get(), minZ, maxX, maxY.get(), maxZ, stride);
        minY.set(ContactSamplingScope.firstY()); maxY.set(ContactSamplingScope.lastY());
        return stride;
    }

    @ModifyArg(method="applyFlowingFluidForces", at=@At(value="INVOKE", target="Lme/yassigame/sable_beyond/event/FlowingFluidSubLevelForceHandler;nextSample(III)I", ordinal=0), index=2, require=1, allow=1)
    private static int skyweave$thinZ(int stride) { return ContactSamplingScope.thinZ() ? 1 : stride; }
    @ModifyArg(method="applyFlowingFluidForces", at=@At(value="INVOKE", target="Lme/yassigame/sable_beyond/event/FlowingFluidSubLevelForceHandler;nextSample(III)I", ordinal=1), index=2, require=1, allow=1)
    private static int skyweave$currentLayers(int stride) { return ContactSamplingScope.sampling() ? 1 : stride; }
    @ModifyArg(method="applyFlowingFluidForces", at=@At(value="INVOKE", target="Lme/yassigame/sable_beyond/event/FlowingFluidSubLevelForceHandler;nextSample(III)I", ordinal=2), index=2, require=1, allow=1)
    private static int skyweave$thinX(int stride) { return ContactSamplingScope.thinX() ? 1 : stride; }

    @Redirect(method="applyFlowingFluidForces", at=@At(value="INVOKE", target="Ljava/lang/Long;valueOf(J)Ljava/lang/Long;"), require=1, allow=1)
    private static Long skyweave$coordinateKey(long packed) {
        return ContactSamplingScope.unique() ? Long.valueOf(0) : Long.valueOf(packed);
    }
    @Redirect(method="applyFlowingFluidForces", at=@At(value="INVOKE", target="Ljava/util/Set;add(Ljava/lang/Object;)Z"), require=1, allow=1)
    private static boolean skyweave$uniqueCoordinate(Set<Object> visited, Object key) {
        return ContactSamplingScope.unique() || visited.add(key);
    }
}
