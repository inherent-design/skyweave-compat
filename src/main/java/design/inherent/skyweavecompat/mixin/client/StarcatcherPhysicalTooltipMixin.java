package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.wdiscute.starcatcher.fish.SizeAndWeight.Units;
import design.inherent.skyweavecompat.client.PhysicalFishTooltips;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native units, grade, rarity, and styling remain; small metric values no longer truncate to zero. */
@Mixin(targets = "com.wdiscute.starcatcher.event.SCTooltipEvents", remap = false)
abstract class StarcatcherPhysicalTooltipMixin {
    @WrapOperation(method = "tooltipEvent", at = @At(value = "INVOKE",
            target = "Lcom/wdiscute/starcatcher/fish/SizeAndWeight$Units;getSizeAsString(F)Ljava/lang/String;"), require = 1, allow = 1)
    private static String skyweave$smallSize(Units units, float size, Operation<String> original,
            @Local(argsOnly = true) ItemTooltipEvent event) {
        String nativeValue = original.call(units, size);
        return units == Units.METRIC && size > 0 && size < 10 && PhysicalFishTooltips.measured(event.getItemStack())
                ? I18n.get("skyweave_compat.fishing.size_cm", PhysicalFishTooltips.precise(size)) : nativeValue;
    }
    @WrapOperation(method = "tooltipEvent", at = @At(value = "INVOKE",
            target = "Lcom/wdiscute/starcatcher/fish/SizeAndWeight$Units;getWeightAsString(F)Ljava/lang/String;"), require = 1, allow = 1)
    private static String skyweave$smallMass(Units units, float mass, Operation<String> original,
            @Local(argsOnly = true) ItemTooltipEvent event) {
        String nativeValue = original.call(units, mass);
        return units == Units.METRIC && mass > 0 && mass < 1 && PhysicalFishTooltips.measured(event.getItemStack())
                ? I18n.get("skyweave_compat.fishing.mass_g", PhysicalFishTooltips.precise(mass)) : nativeValue;
    }
    @Inject(method = "tooltipEvent", at = @At("RETURN"), require = 1)
    private static void skyweave$estimateDisclosure(ItemTooltipEvent event, CallbackInfo callback) {
        if (PhysicalFishTooltips.measured(event.getItemStack())) event.getToolTip().add(
                Component.translatable("skyweave_compat.fishing.estimate").withStyle(ChatFormatting.DARK_GRAY));
    }
}
