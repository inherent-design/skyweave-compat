package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.fishing.FishMeasurementFormat;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep earned native progression/unlock messages, replacing only the displayed mass of the actual caught fish. */
@Mixin(targets = "com.pockyl.handson_fishing.tackle.CatchWeights", remap = false)
abstract class HofMeasurementFeedbackMixin {
    @WrapOperation(method = "landed", at = @At(value = "INVOKE",
            target = "Ljava/lang/String;format(Ljava/util/Locale;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;"), require = 1, allow = 1)
    private static String skyweave$physicalPounds(java.util.Locale locale, String format, Object[] args, Operation<String> original,
            @Local(argsOnly = true) ItemStack fish) {
        return FishSpecimens.read(fish).map(value -> FishMeasurementFormat.number(value.pounds()))
                .orElseGet(() -> original.call(locale, format, args));
    }

    @WrapOperation(method = "landed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"), require = 1)
    private static net.minecraft.network.chat.MutableComponent skyweave$recordMeaning(String key, Object[] args,
            Operation<net.minecraft.network.chat.MutableComponent> original, @Local(argsOnly = true) ItemStack fish) {
        if (key.equals("message.handson_fishing.record") && FishSpecimens.read(fish).isPresent())
            return original.call("skyweave_compat.fishing.native_challenge_record", args);
        return original.call(key, args);
    }
}
