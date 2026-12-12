package design.inherent.skyweavecompat.client;

import com.wdiscute.starcatcher.data.CaughtFishInfo;
import com.wdiscute.starcatcher.fish.Rarity;
import com.wdiscute.starcatcher.guide.FishCaughtLayer;
import com.wdiscute.starcatcher.guide.FishCaughtToast;
import com.wdiscute.starcatcher.fish.FishApi;
import com.wdiscute.starcatcher.registry.SCDataComponents;
import design.inherent.skyweavecompat.fishing.FishCollectionNetwork;
import design.inherent.skyweavecompat.fishing.FishMeasurementFormat;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Keep SC's two-line overlay, timing, hiding, and preference; supply actual HOF delivery facts. */
final class FishCatchFeedback {
    private FishCatchFeedback() {}
    static void register() {
        FishCollectionNetwork.catchClient = (notice, source) -> {
            var mc = Minecraft.getInstance();
            if (mc.player == null || mc.getConnection() == null || mc.getConnection().getConnection() != source) return;
            var specimen = notice.specimen();
            var profile = FishApi.getFP(mc.level, notice.profile());
            if (profile == null) return;
            // Retain first-discovery toast and golden sound. Its temporary reconstructed layer
            // is replaced below in this same callback, before a frame can draw it.
            FishCaughtToast.newFish(profile, notice.discovery(), specimen.rewardGrade(), notice.goldenEvent());
            var key = ResourceLocation.parse(specimen.species());
            if (!BuiltInRegistries.ITEM.containsKey(key)) return;
            var icon = new ItemStack(BuiltInRegistries.ITEM.get(key));
            FishSpecimens.write(icon, specimen);
            Rarity rarity;
            try { rarity = specimen.golden() ? Rarity.GOLDEN : Rarity.valueOf(specimen.baseRarity()); }
            catch (IllegalArgumentException unknown) { rarity = Rarity.NONE; }
            SCDataComponents.set(icon, SCDataComponents.CAUGHT_FISH_INFO,
                    new CaughtFishInfo((float) specimen.lengthCm(), (float) specimen.massGrams(), specimen.rewardGrade(), rarity));
            Component name = notice.name();
            if (specimen.giant()) name = Component.translatable("skyweave_compat.fishing.catch_giant", name);
            if (specimen.golden()) name = Component.translatable("skyweave_compat.fishing.catch_golden", name).withStyle(ChatFormatting.GOLD);
            FishCaughtLayer.fish = icon;
            FishCaughtLayer.name = name;
            FishCaughtLayer.sizeAndWeight = Component.translatable("skyweave_compat.fishing.catch_measurements",
                    Component.translatable("skyweave_compat.fishing.catch_length",
                            Component.translatable("skyweave_compat.fishing.size_cm", FishMeasurementFormat.number(specimen.lengthCm()))
                                    .withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY),
                    Component.translatable("skyweave_compat.fishing.catch_weight",
                            Component.translatable("skyweave_compat.fishing.mass_lb", FishMeasurementFormat.number(specimen.pounds()))
                                    .withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
            FishCaughtLayer.caughtMS = System.currentTimeMillis();
        };
    }
}
