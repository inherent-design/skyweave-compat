/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Independent discovery data; never plays a clip or changes a live hand. */
final class PotionSourceIntake {
    private static final int RESOURCE_BYTES = 512 * 1024;

    static JsonObject capture(Minecraft mc) {
        var result = new JsonObject();
        result.addProperty("expectedPunchyVersion", "3.2c");
        result.addProperty("scope", "Resource resolution and native tuning lookup for default representative item stacks in the current fixture context. Not the live hand, selected playing clip, pose retirement, or reproduction. Native lookup may populate its ordinary tuning cache; no pose, input, inventory, clock, or tuning writes.");
        try {
            if (!mc.isSameThread() || mc.player == null || mc.level == null)
                throw new IllegalStateException("Potion source intake requires the current client thread and loaded fixture");
            var version = net.neoforged.fml.ModList.get().getModContainerById("punchy")
                    .map(mod -> mod.getModInfo().getVersion().toString()).orElse("absent");
            result.addProperty("punchyVersion", version);
            if (!version.equals("3.2c")) {
                result.addProperty("status", "provider_unqualified");
                return result;
            }
            result.addProperty("clientGameTime", mc.level.getGameTime());
            var context = new JsonObject(); result.add("lookupContext", context);
            context.addProperty("dimension", mc.level.dimension().location().toString());
            context.addProperty("dayTime", mc.level.getDayTime());
            context.addProperty("raining", mc.level.isRaining()); context.addProperty("thundering", mc.level.isThundering());
            context.addProperty("actorPosition", mc.player.position().toString());
            context.addProperty("inWater", mc.player.isInWater()); context.addProperty("crouching", mc.player.isCrouching());
            context.addProperty("limit", "Current native selector context only; arbitrary registered when/unless predicates are not reconstructed");
            result.addProperty("physicalMainArm", mc.player.getMainArm().name());
            result.addProperty("resourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
            var resources = new JsonObject(); result.add("resources", resources);
            for (String name : List.of("minecraft:punchy/compat/item_tuning.json", "minecraft:punchy/animations/potion.animation.json")) {
                var id = ResourceLocation.parse(name);
                var row = new JsonObject(); resources.add(name, row);
                var winner = mc.getResourceManager().getResource(id);
                row.addProperty("winnerPresent", winner.isPresent());
                if (winner.isPresent()) {
                    byte[] bytes = boundedResource(winner.get());
                    row.addProperty("winnerPack", winner.get().sourcePackId());
                    row.addProperty("winnerBytes", bytes.length);
                    row.addProperty("winnerSha256", sha256(bytes));
                }
                var stack = mc.getResourceManager().getResourceStack(id);
                if (stack.size() > 16) throw new IllegalStateException("Potion resource stack exceeds sixteen layers");
                var layers = new JsonArray(); row.add("stack", layers);
                for (var resource : stack) {
                    byte[] bytes = boundedResource(resource);
                    var layer = new JsonObject(); layers.add(layer);
                    layer.addProperty("pack", resource.sourcePackId()); layer.addProperty("bytes", bytes.length);
                    layer.addProperty("sha256", sha256(bytes));
                    var json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                    if (json.has("animations")) {
                        var summaries = new JsonObject(); layer.add("declaredClips", summaries);
                        var animations = json.getAsJsonObject("animations");
                        if (animations.size() > 256) throw new IllegalStateException("Potion animation declaration bound exceeded");
                        for (var entry : animations.entrySet()) {
                            var summary = new JsonObject(); summaries.add(entry.getKey(), summary);
                            for (String field : List.of("loop", "animation_length", "override_previous_animation"))
                                if (entry.getValue().getAsJsonObject().has(field))
                                    summary.add(field, entry.getValue().getAsJsonObject().get(field).deepCopy());
                        }
                    }
                }
            }
            // The native selector only reads tuning and current world predicates.
            // Do not call playConfiguredClip, applyLoopSpeed, or any state machine.
            var resolver = Class.forName("punchy.client.state.CustomAnimationResolver");
            var find = resolver.getDeclaredMethod("findEntry", ItemStack.class, String.class); find.setAccessible(true);
            var selections = new JsonArray(); result.add("representativeNativeLookups", selections);
            for (var item : List.of(Items.SPLASH_POTION, Items.LINGERING_POTION, Items.EXPERIENCE_BOTTLE)) {
                var representative = new ItemStack(item);
                for (String type : List.of("hand_in", "useItem")) {
                    var row = new JsonObject(); selections.add(row);
                    row.addProperty("item", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString());
                    row.addProperty("requestedType", type);
                    row.addProperty("input", "New default ItemStack; no assigned potion contents or custom components, never placed in inventory");
                    var entry = find.invoke(null, representative, type);
                    row.addProperty("entryPresent", entry != null);
                    if (entry == null) continue;
                    row.addProperty("entryClass", entry.getClass().getName());
                    var fields = new JsonObject(); row.add("entry", fields);
                    for (String field : List.of("type", "name", "animation", "id", "trigger_on_input", "skip_hand_equip", "stop_immediate", "hold", "speed")) {
                        Object value = entry.getClass().getField(field).get(entry);
                        if (value == null) fields.add(field, com.google.gson.JsonNull.INSTANCE);
                        else if (value instanceof String text) {
                            if (text.length() > 512) throw new IllegalStateException("Native potion entry string exceeds its bound");
                            fields.addProperty(field, text);
                        } else if (value instanceof Boolean bool) fields.addProperty(field, bool);
                        else if (value instanceof JsonElement json && (json.isJsonPrimitive() || json.isJsonNull())) fields.add(field, json.deepCopy());
                        else throw new IllegalStateException("Unsupported native potion entry field type: " + field);
                    }
                    var variations = (List<?>) entry.getClass().getField("variations").get(entry);
                    row.addProperty("variationCount", variations == null ? 0 : variations.size());
                    var conditions = new JsonArray(); row.add("conditionalFieldsPresent", conditions);
                    for (String field : List.of("when", "unless", "requires_mods", "in_water", "inside_water",
                            "block_detection", "weather_detection", "time_detection", "biome_detection")) {
                        Object value = entry.getClass().getField(field).get(entry);
                        if (value != null && !(value instanceof JsonElement json && json.isJsonNull())) conditions.add(field);
                    }
                }
            }
            result.addProperty("status", "observed_resource_and_tuning_lookup");
        } catch (Exception error) {
            result.addProperty("status", "unavailable");
            result.addProperty("error", error.toString());
            result.addProperty("effect", "Requested observer stopped; no potion action or verdict. Caller must stop before case setup and preserve partial resources.");
        }
        return result;
    }

    private static byte[] boundedResource(net.minecraft.server.packs.resources.Resource resource) throws java.io.IOException {
        byte[] bytes;
        try (var stream = resource.open()) { bytes = stream.readNBytes(RESOURCE_BYTES + 1); }
        if (bytes.length > RESOURCE_BYTES) throw new IllegalStateException("Potion resource exceeds 512 KiB");
        return bytes;
    }

    private static String sha256(byte[] bytes) throws java.security.NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private PotionSourceIntake() {}
}
