package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.wdiscute.starcatcher.fish.SizeAndWeight.Units;
import design.inherent.skyweavecompat.client.PhysicalFishTooltips;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import design.inherent.skyweavecompat.fishing.FishMeasurementFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native units, grade, rarity, and styling remain; small metric values no longer truncate to zero. */
@Mixin(targets = "com.wdiscute.starcatcher.event.SCTooltipEvents", remap = false)
abstract class StarcatcherPhysicalTooltipMixin {
    @Shadow private static int cachedTimer;
    @Inject(method = "tooltipEvent", at = @At("HEAD"), require = 1)
    private static void skyweave$refreshKnownBody(ItemTooltipEvent event, CallbackInfo ci) {
        // Native cache keys only item-reference and Shift. A component change on the same
        // stack must not reuse a previous ordinary/golden measurement block.
        if (FishSpecimens.read(event.getItemStack()).isPresent()) cachedTimer = 0;
    }
    @WrapOperation(method = "tooltipEvent", at = @At(value = "INVOKE",
            target = "Lcom/wdiscute/starcatcher/registry/SCDataComponents;has(Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Supplier;)Z"), require = 1)
    private static boolean skyweave$singleMeasurementOwner(net.minecraft.world.item.ItemStack stack,
            java.util.function.Supplier<?> component, Operation<Boolean> original) {
        return component == com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO
                && FishSpecimens.read(stack).isPresent() ? false : original.call(stack, component);
    }
    @WrapOperation(method = "tooltipEvent", at = @At(value = "INVOKE",
            target = "Lcom/wdiscute/starcatcher/fish/SizeAndWeight$Units;getSizeAsString(F)Ljava/lang/String;"), require = 1, allow = 1)
    private static String skyweave$smallSize(Units units, float size, Operation<String> original,
            @Local(argsOnly = true) ItemTooltipEvent event) {
        String nativeValue = original.call(units, size);
        var specimen = FishSpecimens.read(event.getItemStack());
        if (specimen.isPresent()) return I18n.get("skyweave_compat.fishing.size_cm", FishMeasurementFormat.number(specimen.get().lengthCm()));
        return units == Units.METRIC && size > 0 && size < 10 && PhysicalFishTooltips.measured(event.getItemStack())
                ? I18n.get("skyweave_compat.fishing.size_cm", PhysicalFishTooltips.precise(size)) : nativeValue;
    }
    @WrapOperation(method = "tooltipEvent", at = @At(value = "INVOKE",
            target = "Lcom/wdiscute/starcatcher/fish/SizeAndWeight$Units;getWeightAsString(F)Ljava/lang/String;"), require = 1, allow = 1)
    private static String skyweave$smallMass(Units units, float mass, Operation<String> original,
            @Local(argsOnly = true) ItemTooltipEvent event) {
        String nativeValue = original.call(units, mass);
        var specimen = FishSpecimens.read(event.getItemStack());
        if (specimen.isPresent()) return I18n.get("skyweave_compat.fishing.mass_lb", FishMeasurementFormat.number(specimen.get().pounds()));
        return units == Units.METRIC && mass > 0 && mass < 1 && PhysicalFishTooltips.measured(event.getItemStack())
                ? I18n.get("skyweave_compat.fishing.mass_g", PhysicalFishTooltips.precise(mass)) : nativeValue;
    }
    @Inject(method = "tooltipEvent", at = @At("RETURN"), require = 1)
    private static void skyweave$estimateDisclosure(ItemTooltipEvent event, CallbackInfo callback) {
        var specimen = FishSpecimens.read(event.getItemStack());
        if (specimen.isPresent()) {
            var fish = specimen.get();
            event.getToolTip().add(Component.translatable("skyweave_compat.fishing.length_detail",
                    Component.translatable("skyweave_compat.fishing.size_cm", FishMeasurementFormat.number(fish.lengthCm()))
                            .withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable("skyweave_compat.fishing.mass_detail",
                    Component.translatable("skyweave_compat.fishing.mass_lb", FishMeasurementFormat.number(fish.pounds()))
                            .withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
            if (fish.golden()) event.getToolTip().add(Component.translatable("skyweave_compat.fishing.trait_golden").withStyle(ChatFormatting.GOLD));
            if (fish.origin().equals("processed-remainder"))
                event.getToolTip().add(Component.translatable("skyweave_compat.fishing.portion").withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable(fish.giantStartRank() < 1
                            ? "skyweave_compat.fishing.size_rank" : "skyweave_compat.fishing.original_size_rank",
                    FishMeasurementFormat.number(fish.referenceRank() * 100)).withStyle(ChatFormatting.GRAY));
            if (fish.massGrams() == 0) event.getToolTip().add(Component.translatable("skyweave_compat.fishing.massless").withStyle(ChatFormatting.GRAY));
            if (event.getFlags().isAdvanced()) {
                event.getToolTip().add(Component.translatable(fish.origin().equals("hof-secondary-unfought")
                        ? "skyweave_compat.fishing.unfought" : "skyweave_compat.fishing.challenge", fish.challengePower()).withStyle(ChatFormatting.DARK_GRAY));
                event.getToolTip().add(Component.translatable("skyweave_compat.fishing.model", fish.model(), fish.id().toString()).withStyle(ChatFormatting.DARK_GRAY));
            }
        } else if (FishSpecimens.hasData(event.getItemStack())) {
            event.getToolTip().add(Component.translatable("skyweave_compat.fishing.unknown_snapshot").withStyle(ChatFormatting.GRAY));
        } else if (PhysicalFishTooltips.measured(event.getItemStack())) {
            event.getToolTip().add(Component.translatable("skyweave_compat.fishing.legacy_measurement").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
