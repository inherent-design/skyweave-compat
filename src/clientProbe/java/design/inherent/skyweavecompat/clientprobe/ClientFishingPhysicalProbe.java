package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.li64.tide.Tide;
import com.li64.tide.config.TideServerConfig.Items.SizeMode;
import com.li64.tide.data.item.TideItemData;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.compat.tide.TideBridge;
import com.wdiscute.starcatcher.data.CaughtFishInfo;
import com.wdiscute.starcatcher.data.attachments.FishingGuideAttachment;
import com.wdiscute.starcatcher.fish.FishApi;
import com.wdiscute.starcatcher.fish.FishProperties;
import com.wdiscute.starcatcher.registry.SCDataComponents;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Native bridge controls with arranged specimens, not simulated catches or replacement landing writers. */
final class ClientFishingPhysicalProbe {
    static void tooltips(net.minecraft.client.Minecraft client, JsonObject proof) {
        var unit = com.wdiscute.starcatcher.SCConfig.UNIT.get();
        var result = new JsonArray();proof.add("physicalTooltips", result);
        try {
            com.wdiscute.starcatcher.SCConfig.UNIT.set(com.wdiscute.starcatcher.fish.SizeAndWeight.Units.METRIC);
            for (var value : proof.getAsJsonArray("physicalMeasurements")) {
                var specimen = value.getAsJsonObject();
                var fish = ItemStack.parse(client.level.registryAccess(), net.minecraft.nbt.TagParser.parseTag(
                        specimen.get("specimen").getAsString())).orElseThrow();
                var before = fish.copy();
                var lines = fish.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(client.level),
                        client.player, net.minecraft.world.item.TooltipFlag.Default.NORMAL).stream().map(Component::getString).toList();
                boolean enabled = proof.get("physicalEnabled").getAsBoolean();
                require(lines.stream().anyMatch(s -> s.contains("Size and mass are estimates")) == enabled,
                        "Estimate disclosure does not match specimen provenance " + lines);
                if (enabled && specimen.get("weighed").getAsBoolean())
                    require(lines.stream().anyMatch(s -> s.contains("Handling weight:")), "Handling weight hidden " + lines);
                if (enabled && specimen.get("item").getAsString().equals("tide:bedrock_bug")
                        && !specimen.get("giant").getAsBoolean())
                    require(lines.stream().anyMatch(s -> s.contains("3.75 cm") && s.contains("0.5 g")),
                            "Native small measurement lost precision " + lines);
                require(ItemStack.matches(before, fish), "Tooltip rewrote the specimen");
                var row = new JsonObject();row.addProperty("item", specimen.get("item").getAsString());
                row.add("lines", new com.google.gson.Gson().toJsonTree(lines));row.addProperty("status", "PASS");result.add(row);
            }
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException failure) {
            throw new IllegalStateException("Invalid retained native specimen", failure);
        } finally { com.wdiscute.starcatcher.SCConfig.UNIT.set(unit); }
    }

    static void sample(ServerPlayer player, ItemStack rod, JsonObject proof) {
        boolean enabled = OptionalIntegrations.enabled(Feature.FISHING_MEASUREMENTS);
        var rows = new JsonArray();proof.add("physicalMeasurements", rows);
        proof.addProperty("physicalEnabled", enabled);
        proof.addProperty("physicalScope", "Actual native Tide then Starcatcher landing bridges with arranged native weights/factory lengths; native components, journal count, grade, scale, provenance and unchanged handling. No cast, natural size distribution, TCP or balance claim.");
        var oldMode = Tide.SERVER_CONFIG.items.fishItemSizes;
        try {
            Tide.SERVER_CONFIG.items.fishItemSizes = SizeMode.ALWAYS;
            landing(player, rod, "tide:bluegill", 22.5, 225, false, true, enabled, rows);
            landing(player, rod, "tide:bedrock_bug", 3.75, .5, false, true, enabled, rows);
            landing(player, rod, "tide:manta_ray", 525, 750000, false, true, enabled, rows);
            landing(player, rod, "tide:bedrock_bug", 3.75, .5, true, true, enabled, rows);
            landing(player, rod, "starcatcher:cloudfin", 920, 0, false, true, enabled, rows);
            Tide.SERVER_CONFIG.items.fishItemSizes = SizeMode.IN_JOURNAL;
            landing(player, rod, "tide:bluegill", 22.5, 225, false, true, enabled, rows);
            // Native zero-mass species has no positive imported handling range.
            // Its ordinary native ledger still accepts an unweighed landing.
            landing(player, rod, "starcatcher:cloudfin", 920, 0, false, false, enabled, rows);
        } finally { Tide.SERVER_CONFIG.items.fishItemSizes = oldMode; }
    }

    private static void landing(ServerPlayer player, ItemStack rod, String id, double factorySize, double baseMass,
            boolean giant, boolean weighed, boolean enabled, JsonArray rows) {
        var fish = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        require(!fish.isEmpty(), "Missing native item " + id);
        if (weighed) {
            double minimum = Catches.minWeight(fish.getItem()), maximum = Catches.maxWeight(fish.getItem());
            double weight = maximum > 0 ? (minimum + maximum) / 2 : 1;
            if (giant) weight = Catches.weightAt(fish.getItem(), Catches.GIANT_SCALE_MAX);
            Catches.write(fish, weight, .5, giant);
        }
        fish.set(DataComponents.CUSTOM_NAME, Component.literal("Physical measurement witness"));
        CustomData.update(DataComponents.CUSTOM_DATA, fish, tag -> tag.putInt("fixture_keep", 47));
        boolean tide = id.startsWith("tide:");
        if (tide) TideItemData.FISH_LENGTH.set(fish, factorySize);
        double handling = Catches.weight(fish), scale = Catches.scale(fish);
        float grade = 50;
        FishProperties nativeProfile = null;
        for (var candidate : FishApi.getAllFPs(player.level()))
            if (candidate.catchInfo().fish().toItem() == fish.getItem() && candidate.hasGuideEntry()) { nativeProfile = candidate;break; }
        require(nativeProfile != null, "Missing native guide profile " + id);
        if (handling > 0 && nativeProfile.sizeWeight().weightDeviation() > 0)
            grade = net.minecraft.util.Mth.clamp(50F * (1F - ((float) (handling * 453.59237)
                    - nativeProfile.sizeWeight().weightAverage()) / nativeProfile.sizeWeight().weightDeviation()), 0F, 100F);
        int before = total(player), beforeTide = tideCount(player, fish);
        TideBridge.landed(player, fish);
        var landed = StarcatcherBridge.landed(player, rod, fish, player.position(), 120, false, false);
        require(landed.counted() && !landed.gone() && landed.instead() == null, "Native secondary landing changed " + id);
        require(total(player) == before + 1, "Native Starcatcher ledger did not advance once " + id);
        if (tide) require(tideCount(player, fish) == beforeTide + 1, "Native Tide ledger did not advance once " + id);
        require(Catches.weight(fish) == handling && Catches.scale(fish) == scale, "Handling/model scale changed " + id);
        require(fish.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("fixture_keep") == 47,
                "Foreign specimen metadata lost " + id);
        var row = new JsonObject();rows.add(row);row.addProperty("item", id);row.addProperty("weighed", weighed);
        row.addProperty("giant", giant);row.addProperty("tideMode", Tide.SERVER_CONFIG.items.fishItemSizes.name());
        row.addProperty("handlingPounds", handling);row.addProperty("nativeScale", scale);row.addProperty("nativeGrade", grade);
        var info = SCDataComponents.get(fish, SCDataComponents.CAUGHT_FISH_INFO);
        row.addProperty("caughtInfo", info == null ? "absent" : info.toString());
        if (enabled) {
            require(info != null, "Physical metadata omitted " + id + "; weighed=" + weighed);
            double factor = Math.max(1, scale / Catches.LARGEST);
            double expectedSize = factorySize * factor, expectedMass = baseMass * Math.pow(factor, 3);
            close(info.size(), expectedSize, id + " physical size");close(info.weight(), expectedMass, id + " physical mass");
            require(fish.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                    .getCompound("skyweave_compat").contains("physical_measurements"), "Missing measurement provenance " + id);
            require(design.inherent.skyweavecompat.fishing.PhysicalMeasurements.pending(fish) == null, "Landing scope leaked " + id);
        } else {
            require(info != null == weighed, "Native component-storage guard changed " + id);
            if (info != null) close(info.weight(), handling * 453.59237, id + " original handling-derived mass");
            require(!fish.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                    .getCompound("skyweave_compat").contains("physical_measurements"), "Disabled policy wrote provenance " + id);
        }
        if (info != null) {
            require(info.percentile() == grade && info.rarity() == nativeProfile.rarity(), "Native grade/rarity changed " + id);
            require(info.getScale() == new CaughtFishInfo(0, 0, grade, nativeProfile.rarity()).getScale(), "Native Starcatcher model scale changed " + id);
        }
        if (tide && Tide.SERVER_CONFIG.items.fishItemSizes == SizeMode.IN_JOURNAL)
            require(!TideItemData.FISH_LENGTH.isPresent(fish), "Native journal-only policy changed " + id);
        else if (tide) close(TideBridge.lengthOn(fish), enabled ? factorySize * Math.max(1, scale / Catches.LARGEST)
                : TideBridge.length(handling), id + " Tide saved length");
        row.addProperty("specimen", fish.save(player.registryAccess()).toString());row.addProperty("status", "PASS");
    }

    private static int total(ServerPlayer player) {
        return FishingGuideAttachment.getFishesCaught(player).values().stream().mapToInt(value -> value.count()).sum();
    }
    private static int tideCount(ServerPlayer player, ItemStack fish) {
        return com.li64.tide.data.player.TidePlayerData.getOrCreate(player).getDataFor(fish.getItem())
                .flatMap(entry -> entry.stats).map(com.li64.tide.data.player.FishStats::getAmountCaught).orElse(0);
    }
    private static void close(double actual, double expected, String message) {
        require(Math.abs(actual - expected) <= Math.max(1e-5, Math.abs(expected) * 1e-6), message + ": " + actual + " != " + expected);
    }
    private static void require(boolean valid, String message) { if (!valid) throw new IllegalStateException(message); }
}
