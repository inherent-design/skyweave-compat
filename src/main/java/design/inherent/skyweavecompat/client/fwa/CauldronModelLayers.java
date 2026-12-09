/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.PushbackReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Reuses the winning model in memory; no foreign model or texture is bundled or written. */
public final class CauldronModelLayers {
    private CauldronModelLayers() {}
    static final int MAX_CHARS = 16 * 1024;
    private static final Map<String, String> MODELS = Map.of(
            "models/block/cauldron/lava.json", "dbb91bcc2e0ed46a60ae2c8972cd5ba8f014094dab2e239f97e1436d658da7ad",
            "models/block/cauldron/powder_snow_1.json", "4444ed055e2c288a0af8d88b13d3fc20bca30b9df01b0570f0b5a42383ea310d",
            "models/block/cauldron/powder_snow_2.json", "145ab7e38b4ed04eea4b57b671644b3e4b5fa9fe79fcc81a1d7fa20387d6f9a1",
            "models/block/cauldron/powder_snow_3.json", "c70fa9ae31705f94ad9ee92877016da097015b62d8329060352dd1f362663437",
            "models/block/cauldron/water_1.json", "e51faa863b03bbe37c747660eea03ae576f12bb9a92eb8856e8d95f3de0a6464",
            "models/block/cauldron/water_2.json", "14e20245afbf758730b52013072b22d07284d02d8dd71b7cfdc0cd26ece1d424",
            "models/block/cauldron/water_3.json", "13fdb2b910c85f9084797ca4aa0760d144155b14349b5f81de0092047d858295");

    /** The native caller retains ownership of, and closes, its original resource reader. */
    public static Reader prepare(ResourceLocation file, String pack, Reader original) throws IOException {
        String expected = file.getNamespace().equals("minecraft") ? MODELS.get(file.getPath()) : null;
        if (expected == null) return original;
        char[] prefix = new char[MAX_CHARS + 1];
        int count = 0;
        while (count < prefix.length) {
            int n = original.read(prefix, count, prefix.length - count);
            if (n < 0) break;
            if (n == 0) {
                int next = original.read();
                if (next < 0) break;
                prefix[count++] = (char) next;
            } else count += n;
        }
        if (count > MAX_CHARS) {
            var replay = new PushbackReader(original, prefix.length);
            replay.unread(prefix, 0, count);
            LogUtils.getLogger().warn("CAULDRON_MODEL_UNSUPPORTED: {} from {} exceeds the supported model bound; native model retained", file, pack);
            return replay;
        }
        String source = new String(prefix, 0, count);
        if (!expected.equals(sha256(source))) {
            LogUtils.getLogger().warn("CAULDRON_MODEL_UNSUPPORTED: {} from {} differs from the supported Redstone Tweaks 2.4.5 model; native model retained", file, pack);
            return new StringReader(source);
        }
        boolean water = file.getPath().startsWith("models/block/cauldron/water_");
        var patched = split(JsonParser.parseString(source).getAsJsonObject(), water);
        if (patched.isEmpty()) {
            LogUtils.getLogger().error("CAULDRON_MODEL_CONTRACT: supported input {} from {} has no admitted vessel/surface split; native model retained", file, pack);
            return new StringReader(source);
        }
        LogUtils.getLogger().info("CAULDRON_MODEL_ADAPTED: {} from {} uses native Amendments vessel/surface loading with {}", file, pack,
                water ? "water tint 1 and translucent content" : "untinted opaque content");
        return new StringReader(patched.get().toString());
    }

    static String sha256(String source) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    /** The original admitted water contract retains its tint correction. */
    static Optional<JsonObject> split(JsonObject original) { return split(original, true); }

    /** Partition the declared surface; lava and snow retain their untinted, opaque face attributes. */
    static Optional<JsonObject> split(JsonObject original, boolean water) {
        if (original.has("loader") || !original.has("elements") || !original.get("elements").isJsonArray()) return Optional.empty();
        var vessel = original.deepCopy(); var fluid = original.deepCopy();
        var vesselElements = new JsonArray(); var fluidElements = new JsonArray();
        int surfaces = 0;
        for (var entry : original.getAsJsonArray("elements")) {
            if (!entry.isJsonObject()) return Optional.empty();
            var element = entry.getAsJsonObject();
            if (!element.has("faces") || !element.get("faces").isJsonObject()) return Optional.empty();
            var vesselFaces = new JsonObject(); var fluidFaces = new JsonObject();
            for (var face : element.getAsJsonObject("faces").entrySet()) {
                if (!face.getValue().isJsonObject()) return Optional.empty();
                var value = face.getValue().getAsJsonObject();
                if (!value.has("texture") || !value.get("texture").isJsonPrimitive()
                        || !value.getAsJsonPrimitive("texture").isString()) return Optional.empty();
                if (value.get("texture").getAsString().equals("#content")) {
                    if (!face.getKey().equals("up")) return Optional.empty();
                    if (water ? !value.has("tintindex") || !value.get("tintindex").isJsonPrimitive()
                            || !value.getAsJsonPrimitive("tintindex").isNumber() || value.get("tintindex").getAsInt() != 0
                            : value.has("tintindex")) return Optional.empty();
                    var top = value.deepCopy(); if (water) top.addProperty("tintindex", 1);
                    fluidFaces.add(face.getKey(), top); surfaces++;
                } else vesselFaces.add(face.getKey(), value.deepCopy());
            }
            if (!vesselFaces.isEmpty()) {
                var copy = element.deepCopy(); copy.add("faces", vesselFaces); vesselElements.add(copy);
            }
            if (!fluidFaces.isEmpty()) {
                var copy = element.deepCopy(); copy.add("faces", fluidFaces); fluidElements.add(copy);
            }
        }
        if (surfaces != 1 || vesselElements.isEmpty()) return Optional.empty();
        vessel.add("elements", vesselElements); fluid.add("elements", fluidElements);
        var result = new JsonObject(); result.addProperty("loader", "amendments:cauldron");
        result.add("cauldron", vessel); result.add("fluid", fluid); result.addProperty("translucent", water);
        return Optional.of(result);
    }
}
