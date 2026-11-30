package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.client.fwa.JukeboxAnimation;
import design.inherent.skyweavecompat.client.fwa.JukeboxTransitions;
import fr.madu59.fwa.FancyWorldAnimationsClient;
import fr.madu59.fwa.anims.JukeBoxAnimation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import fr.madu59.fwa.Animations;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FancyWorldAnimationsClient.class, remap = false)
abstract class JukeboxUpdateMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z", ordinal = 0), require = 1, allow = 1)
    private static boolean skyweave$containingSection(Frustum frustum, AABB section, Operation<Boolean> original,
            @Local(index = 11) Map.Entry<Long, Animations.Bucket> entry) {
        var bounds = section;
        for (var animation : entry.getValue().getAnimations()) {
            if (animation instanceof JukeboxAnimation managed && managed.valid()) bounds = bounds.minmax(managed.getBoundingBox());
        }
        return original.call(frustum, bounds);
    }

    @WrapMethod(method = "onBlockUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Z)V")
    private static void skyweave$awaitActualRecord(BlockPos pos, BlockState before, BlockState after, boolean force, Operation<Void> original) {
        JukeboxTransitions.update(pos, before, after, force, (p, a, b, f) -> original.call(p, a, b, f));
    }

    @WrapOperation(method = "createAnimation", at = @At(value = "NEW", target = "fr/madu59/fwa/anims/JukeBoxAnimation"), require = 1, allow = 1)
    private static JukeBoxAnimation skyweave$oneDiscOwner(BlockPos pos, double start, boolean wasOpen, boolean isOpen,
            BlockState before, BlockState after, Operation<JukeBoxAnimation> original) {
        var source = JukeboxTransitions.constructing(pos);
        return source == null ? original.call(pos, start, wasOpen, isOpen, before, after)
                : new JukeboxAnimation(pos, start, wasOpen, isOpen, before, after, source);
    }
}
