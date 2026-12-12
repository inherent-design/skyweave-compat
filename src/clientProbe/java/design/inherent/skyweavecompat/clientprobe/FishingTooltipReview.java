package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.wdiscute.starcatcher.data.CaughtFishInfo;
import com.wdiscute.starcatcher.fish.Rarity;
import com.wdiscute.starcatcher.registry.SCDataComponents;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Read native tooltip output from saved fish and an isolated golden copy; never edit player items or award a catch. */
final class FishingTooltipReview {
    static JsonObject inspect() {
        var mc = Minecraft.getInstance();
        var candidates = mc.player.getInventory().items.stream()
                .filter(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("tide:bluegill")
                        && FishSpecimens.read(stack).isPresent()).toList();
        var fish = candidates.stream().filter(stack -> FishSpecimens.read(stack).orElseThrow().giantStartRank() < 1)
                .findFirst().orElseGet(() -> candidates.getFirst());
        var result = new JsonObject();
        result.addProperty("scope", "Actual ItemStack tooltip/event route on saved Tide fish and isolated golden copy. No inventory, records, reward, world, or item migration effect.");
        var golden = fish.copy(); var body = FishSpecimens.read(golden).orElseThrow();
        var ordinaryLines = lines(golden);
        result.add("ordinary", ordinaryLines);
        FishSpecimens.write(golden, body.golden(true));
        var old = SCDataComponents.get(golden, SCDataComponents.CAUGHT_FISH_INFO);
        SCDataComponents.set(golden, SCDataComponents.CAUGHT_FISH_INFO,
                new CaughtFishInfo(old.size(), old.weight(), old.percentile(), Rarity.GOLDEN));
        var goldenLines = lines(golden); result.add("goldenCopy", goldenLines);
        if (Boolean.getBoolean("skyweave_compat.probe.fishingE.tooltipRequire")) {
            for (var output : java.util.List.of(ordinaryLines, goldenLines)) {
                int length = 0, mass = 0;
                for (var line : output) {
                    if (line.getAsString().contains(" cm")) length++;
                    if (line.getAsString().contains(" lb")) mass++;
                }
                if (length != 1 || mass != 1) throw new IllegalStateException("Expected one Length/Mass pair: " + output);
                if (output.asList().stream().noneMatch(line -> line.getAsString().startsWith("Length "))
                        || output.asList().stream().noneMatch(line -> line.getAsString().startsWith("Weight ")))
                    throw new IllegalStateException("Missing labeled measurements: " + output);
            }
            if (goldenLines.asList().stream().noneMatch(line -> line.getAsString().equals("Golden")))
                throw new IllegalStateException("Known golden trait lost: " + goldenLines);
            result.addProperty("sameStackMutationAndSingleMeasurementPair", true);
        }
        result.addProperty("playerItemStillUnchanged", FishSpecimens.read(fish).orElseThrow().equals(body));
        return result;
    }
    private static JsonArray lines(ItemStack stack) {
        var mc = Minecraft.getInstance(); var result = new JsonArray();
        for (var line : stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL))
            result.add(line.getString());
        return result;
    }
    private FishingTooltipReview() {}
}
