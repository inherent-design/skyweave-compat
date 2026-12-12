/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Modifier;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Read-only bulk source/precedence intake; it neither fires effects nor qualifies visible output. */
final class WorldAvSourceCensus {
    private WorldAvSourceCensus() {}

    static JsonObject capture(Minecraft mc) throws Exception {
        var out = new JsonObject();
        var settings = new JsonObject();
        if (net.neoforged.fml.ModList.get().isLoaded("fwa")) {
            var type = Class.forName("fr.madu59.fwa.config.SettingsManager");
            var rows = new JsonObject();
            for (var field : type.getFields()) {
                if (!Modifier.isStatic(field.getModifiers()) || !field.getType().getName().equals("fr.madu59.fwa.config.Option")) continue;
                var option = field.get(null);
                rows.addProperty(field.getName(), String.valueOf(option.getClass().getMethod("getValue").invoke(option)));
            }
            if (rows.size() == 0 || rows.size() > 512) throw new IllegalStateException("Unexpected FWA option inventory");
            settings.add("fwa", rows);
        }
        if (net.neoforged.fml.ModList.get().isLoaded("subtle_effects")) {
            var config = Class.forName("einstein.subtle_effects.init.ModConfigs");
            for (var section : List.of("GENERAL", "BLOCKS", "ENVIRONMENT", "ENTITIES", "ITEMS")) {
                var owner = config.getField(section).get(null);
                var rows = new JsonObject();
                var unread = new JsonObject();
                readSubtleSection(owner, "", 0, rows, unread);
                settings.add("subtle_effects." + section, rows);
                settings.add("subtle_effects." + section + ".unreadFieldTypes", unread);
            }
        }
        out.add("actualNativeOptions", settings);
        var resources = new JsonObject();
        for (var name : List.of(
                "models/block/lantern.json", "models/block/soul_lantern.json", "models/block/chain.json",
                "textures/block/lantern.png", "textures/block/soul_lantern.png", "textures/block/chain.png",
                "models/block/cauldron.json", "models/block/water_cauldron_level1.json", "models/block/water_cauldron_full.json",
                "models/block/jukebox.json", "models/block/bell.json", "models/block/lectern.json",
                "models/block/chiseled_bookshelf.json", "models/block/campfire.json", "models/block/composter.json",
                "models/block/repeater.json", "models/block/lever.json", "models/block/tripwire_hook.json",
                "blockstates/oak_door.json", "blockstates/oak_trapdoor.json", "blockstates/oak_fence_gate.json",
                "blockstates/oak_button.json", "blockstates/end_portal_frame.json", "blockstates/vault.json",
                "blockstates/big_dripleaf.json", "blockstates/redstone_wire.json",
                "emf/cem/chest.jem", "emf/cem/trapped_chest.jem", "optifine/cem/shulker_box.jem",
                "optifine/cem/bell.jem", "optifine/cem/book.jem", "optifine/cem/sign.jem",
                "optifine/cem/hanging_sign.jem", "textures/entity/signs/oak.png")) {
            var id = ResourceLocation.withDefaultNamespace(name);
            var row = new JsonObject();
            var stack = new JsonArray();
            for (var resource : mc.getResourceManager().getResourceStack(id)) {
                var entry = new JsonObject(); entry.addProperty("sourcePackId", resource.sourcePackId());
                try (var stream = resource.open()) {
                    var bytes = stream.readNBytes(1024 * 1024 + 1);
                    if (bytes.length > 1024 * 1024) throw new IllegalStateException("Oversized source intake resource " + id);
                    entry.addProperty("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
                }
                stack.add(entry);
            }
            row.add("stack", stack);
            var selected = mc.getResourceManager().getResource(id);
            row.addProperty("selectedSourcePackId", selected.map(resource -> resource.sourcePackId()).orElse("ABSENT"));
            resources.add(id.toString(), row);
        }
        out.add("resourcePrecedence", resources);
        out.addProperty("scope", "Actual parsed FWA/Subtle options and selected resource stacks only. No particle, sound, animation, GPU, gameplay, or all-variant acceptance.");
        return out;
    }

    private static void readSubtleSection(Object owner, String prefix, int depth, JsonObject rows, JsonObject unread) throws Exception {
        if (depth > 5) throw new IllegalStateException("Unexpected nested Subtle config depth");
        for (var field : owner.getClass().getFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            var value = field.get(owner);
            if (value == null) continue;
            var path = prefix + field.getName();
            if (value.getClass().getName().startsWith("einstein.subtle_effects.configs.")) {
                readSubtleSection(value, path + ".", depth + 1, rows, unread);
                continue;
            }
            try { value = value.getClass().getMethod("get").invoke(value); }
            catch (NoSuchMethodException directValue) {
                if (!(value instanceof Boolean || value instanceof Number || value instanceof String || value instanceof Enum<?>)) {
                    unread.addProperty(path, value.getClass().getName());
                    continue;
                }
            }
            var text = String.valueOf(value);
            if (text.length() > 4096 || rows.size() >= 512) throw new IllegalStateException("Oversized native Subtle option inventory");
            rows.addProperty(path, text);
        }
    }
}
