package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Suppress only the duplicate direct/bucket length lines; retain Tide bait and living/bucketable information. */
@Mixin(targets = "com.li64.tide.events.TideClientEventHandler", remap = false)
abstract class TidePhysicalTooltipMixin {
    @WrapOperation(method = "onTooltipRender", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 1), require = 1, allow = 1)
    private static boolean skyweave$directLength(List<Object> lines, Object line, Operation<Boolean> original,
            @Local(argsOnly = true) ItemStack stack) {
        return FishSpecimens.read(stack).isEmpty() && original.call(lines, line);
    }
    @WrapOperation(method = "onTooltipRender", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 2), require = 1, allow = 1)
    private static boolean skyweave$bucketLength(List<Object> lines, Object line, Operation<Boolean> original,
            @Local(argsOnly = true) ItemStack stack) {
        return FishSpecimens.read(stack).isEmpty() && original.call(lines, line);
    }
}
