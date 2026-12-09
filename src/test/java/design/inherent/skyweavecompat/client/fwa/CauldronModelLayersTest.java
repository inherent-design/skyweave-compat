/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class CauldronModelLayersTest {
    private static JsonObject example() {
        // Independently authored contract fixture; no upstream model or texture is a test resource.
        return JsonParser.parseString("""
                {"ambientocclusion":false,"textures":{"side":"example:vessel","content":"example:fluid"},
                 "elements":[{"from":[2,3,4],"to":[12,10,14],"shade":false,
                   "faces":{"north":{"texture":"#side","uv":[2,3,8,9]},
                            "up":{"texture":"#content","tintindex":0,"uv":[1,2,13,15]}}}]}
                """).getAsJsonObject();
    }

    @Test void partitionsFacesAndChangesOnlyTheFluidTintContract() {
        var original = example(); var before = original.deepCopy();
        var result = CauldronModelLayers.split(original).orElseThrow();
        assertEquals(before, original);
        assertEquals("amendments:cauldron", result.get("loader").getAsString());
        assertTrue(result.get("translucent").getAsBoolean());
        var vessel = result.getAsJsonObject("cauldron"); var fluid = result.getAsJsonObject("fluid");
        for (var part : new JsonObject[]{vessel, fluid}) {
            assertEquals(original.get("textures"), part.get("textures"));
            assertEquals(original.get("ambientocclusion"), part.get("ambientocclusion"));
            var element = part.getAsJsonArray("elements").get(0).getAsJsonObject();
            var nativeElement = original.getAsJsonArray("elements").get(0).getAsJsonObject();
            for (var key : new String[]{"from", "to", "shade"}) assertEquals(nativeElement.get(key), element.get(key));
        }
        var faces = original.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        assertEquals(faces.get("north"), vessel.getAsJsonArray("elements").get(0).getAsJsonObject()
                .getAsJsonObject("faces").get("north"));
        assertEquals(1, vessel.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces").size());
        var top = fluid.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces").getAsJsonObject("up");
        assertEquals(1, top.get("tintindex").getAsInt());
        assertEquals(faces.getAsJsonObject("up").get("uv"), top.get("uv"));
        assertEquals(faces.getAsJsonObject("up").get("texture"), top.get("texture"));
    }

    @Test void opaqueSurfaceKeepsAllAttributesWithoutIntroducingWaterTint() {
        var original = example();
        var surface = original.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces").getAsJsonObject("up");
        surface.remove("tintindex"); surface.addProperty("cullface", "up");
        var before = original.deepCopy(); var result = CauldronModelLayers.split(original, false).orElseThrow();
        assertEquals(before, original); assertFalse(result.get("translucent").getAsBoolean());
        var fluid = result.getAsJsonObject("fluid");
        assertEquals(surface, fluid.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces").get("up"));
        assertEquals(original.get("textures"), fluid.get("textures"));
        assertEquals(original.get("ambientocclusion"), fluid.get("ambientocclusion"));
        var vesselFace = original.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces").get("north");
        assertEquals(vesselFace, result.getAsJsonObject("cauldron").getAsJsonArray("elements").get(0)
                .getAsJsonObject().getAsJsonObject("faces").get("north"));
    }

    @Test void opaqueAndWaterTintPoliciesRefuseEachOthersSurfaceContracts() {
        assertTrue(CauldronModelLayers.split(example(), false).isEmpty());
        var untinted = example(); untinted.getAsJsonArray("elements").get(0).getAsJsonObject()
                .getAsJsonObject("faces").getAsJsonObject("up").remove("tintindex");
        assertTrue(CauldronModelLayers.split(untinted, true).isEmpty());
    }

    @Test void refusesMissingMultipleOrForeignLoaderSurfaceContracts() {
        var model = example(); model.addProperty("loader", "foreign:loader");
        assertTrue(CauldronModelLayers.split(model).isEmpty());
        model = example(); model.remove("elements");
        assertTrue(CauldronModelLayers.split(model).isEmpty());
        model = example(); var faces = model.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        faces.remove("up"); assertTrue(CauldronModelLayers.split(model).isEmpty());
        model = example(); model.getAsJsonArray("elements").add(model.getAsJsonArray("elements").get(0).deepCopy());
        assertTrue(CauldronModelLayers.split(model).isEmpty());
        model = example(); faces = model.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        faces.getAsJsonObject("up").addProperty("tintindex", 2); assertTrue(CauldronModelLayers.split(model).isEmpty());
        faces.getAsJsonObject("up").remove("tintindex"); assertTrue(CauldronModelLayers.split(model).isEmpty());
    }

    @Test void unrelatedIdsDoNotReadOrCloseTheOriginalReader() throws Exception {
        var untouched = new Reader() {
            @Override public int read(char[] c, int o, int n) { throw new AssertionError("Unrelated resource was read"); }
            @Override public void close() { throw new AssertionError("Native reader owner was replaced"); }
        };
        for (var id : new String[]{"minecraft:models/block/stone.json", "other:models/block/cauldron/water_1.json",
                "minecraft:models/block/cauldron/water_4.json", "minecraft:models/block/cauldron/powder_snow_4.json",
                "other:models/block/cauldron/lava.json"})
            assertSame(untouched, CauldronModelLayers.prepare(ResourceLocation.parse(id), "example", untouched));
    }

    @Test void changedAndMalformedTargetBytesFallThroughExactlyWithoutNewJsonParsing() throws Exception {
        for (var text : new String[]{example().toString(), "not JSON\n\u00e9\r\n", ""}) {
            var original = new StringReader(text);
            var prepared = CauldronModelLayers.prepare(ResourceLocation.parse("minecraft:models/block/cauldron/water_1.json"),
                    "changed resource", original);
            assertEquals(text, read(prepared));
        }
    }

    @Test void changedOpaqueResourceBytesRemainExactlyNative() throws Exception {
        for (var model : new String[]{"lava", "powder_snow_1", "powder_snow_2", "powder_snow_3"}) {
            String bytes = "unrecognized untinted model\r\n";
            var prepared = CauldronModelLayers.prepare(ResourceLocation.parse("minecraft:models/block/cauldron/" + model + ".json"),
                    "changed opaque resource", new StringReader(bytes));
            assertEquals(bytes, read(prepared));
        }
    }

    @Test void oversizedTargetReplaysTheBoundedPrefixAndUnreadRemainder() throws Exception {
        var text = "\u00e9".repeat(CauldronModelLayers.MAX_CHARS + 200);
        var prepared = CauldronModelLayers.prepare(ResourceLocation.parse("minecraft:models/block/cauldron/water_3.json"),
                "large resource", new StringReader(text));
        assertEquals(text, read(prepared));
    }

    @Test void ioFailureRemainsTheNativeCallersFailure() {
        var failure = new IOException("source failure");
        var broken = new Reader() {
            @Override public int read(char[] c, int o, int n) throws IOException { throw failure; }
            @Override public void close() {}
        };
        assertSame(failure, assertThrows(IOException.class, () -> CauldronModelLayers.prepare(
                ResourceLocation.parse("minecraft:models/block/cauldron/water_2.json"), "broken resource", broken)));
    }
    private static String read(Reader reader) throws IOException {
        var out = new java.io.StringWriter(); reader.transferTo(out); return out.toString();
    }
}
