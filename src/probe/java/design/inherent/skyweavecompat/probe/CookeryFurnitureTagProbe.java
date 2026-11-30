/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.util.List;
import java.util.zip.ZipFile;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.neoforged.fml.ModList;

/** Original merged native tags, including an independently supplied foreign-pack sentinel. */
final class CookeryFurnitureTagProbe {
    static void inspect(JsonObject report) throws Exception {
        check(!ModList.get().isLoaded("quark"), "This native control requires absent Quark");
        check(ModList.get().isLoaded("portfolio8_tag_control"), "Independent tag-contribution fixture required");
        boolean repaired = System.getProperty("neighbors.probe.cookeryFurnitureTags").equals("repaired");
        check(OptionalIntegrations.enabled(Feature.COOKERY_OPTIONAL_FURNITURE_TAGS) == repaired, "Native tag feature state differs");
        var result = new JsonObject(); report.add("cookeryFurnitureTags", result); result.addProperty("repaired", repaired);
        try (var zip = new ZipFile(ModList.get().getModFileById("kaleidoscope_cookery").getFile().getFilePath().toFile())) {
            inspectTag(zip, result, "data/kaleidoscope_cookery/tags/item/cookery_mod_items.json",
                    "kaleidoscope_cookery:cookery_mod_items", BuiltInRegistries.ITEM, Registries.ITEM,
                    ResourceLocation.parse("minecraft:stone"), repaired);
            inspectTag(zip, result, "data/carryon/tags/block/block_blacklist.json",
                    "carryon:block_blacklist", BuiltInRegistries.BLOCK, Registries.BLOCK,
                    ResourceLocation.parse("minecraft:spawner"), repaired);
        }
        result.addProperty("passed", true);
    }

    private static <T> void inspectTag(ZipFile zip, JsonObject report, String file, String id,
            Registry<T> registry, ResourceKey<? extends Registry<T>> registryKey,
            ResourceLocation foreignSentinel, boolean repaired) throws Exception {
        JsonObject source;
        try (var input = zip.getInputStream(zip.getEntry(file))) {
            source = JsonParser.parseString(new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
        var key = TagKey.create(registryKey, ResourceLocation.parse(id));
        var tag = registry.getTag(key);
        var values = tag.map(v -> v.stream().map(h -> registry.getKey(h.value())).toList()).orElse(List.of());
        int ordinary = 0, quark = 0;
        for (var entry : source.getAsJsonArray("values")) {
            String value = entry.getAsString();
            var location = ResourceLocation.parse(value);
            if (value.startsWith("kaleidoscope_cookery:kalc/quark/")) {
                quark++; check(!registry.containsKey(location), "Quark fixture unexpectedly registered furniture");
                check(!values.contains(location), "Missing furniture gained synthetic registry membership");
            } else {
                ordinary++; check(registry.containsKey(location), "Another original tag input is absent: " + value);
                check(values.contains(location) == repaired, "Original ordinary tag membership differs: " + value);
            }
        }
        check(quark == 9, "Original furniture reference census changed");
        check(values.contains(foreignSentinel) == repaired, "Foreign tag contribution was erased or original failure was not reproduced");
        if (!repaired) check(values.isEmpty(), "Original invalid tag unexpectedly resolved");
        var row = new JsonObject(); row.addProperty("nativeCount", values.size()); row.addProperty("originalOrdinaryCount", ordinary);
        row.addProperty("originalQuarkMissingCount", quark); row.addProperty("foreignSentinel", foreignSentinel.toString());
        row.addProperty("foreignSentinelPresent", values.contains(foreignSentinel)); report.add(id, row);
    }

    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private CookeryFurnitureTagProbe() { }
}
