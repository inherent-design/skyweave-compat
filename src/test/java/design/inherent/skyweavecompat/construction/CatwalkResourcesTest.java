package design.inherent.skyweavecompat.construction;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The bridge references the pinned providers' geometry/artwork instead of bundling their templates or PNGs. */
class CatwalkResourcesTest {
    private static final Path PACK = Path.of("src/main/resources/packs/deco_catwalks");

    @Test void eachRegisteredFormHasConditionalNativeGeometryLootAndAcquisition() throws Exception {
        for (String id : CatwalkSaveIdentity.BLOCKS) {
            String key = id.substring(id.indexOf(':') + 1);
            for (String path : new String[]{"assets/skyweave_compat/blockstates/", "assets/skyweave_compat/models/item/",
                    "data/skyweave_compat/loot_table/blocks/", "data/skyweave_compat/recipe/", "data/skyweave_compat/advancement/recipes/building_blocks/"})
                assertTrue(Files.isRegularFile(PACK.resolve(path + key + ".json")), path + key);
        }
        try (var files = Files.walk(PACK.resolve("assets/skyweave_compat/models/block"))) {
            for (var path : files.filter(Files::isRegularFile).toList()) {
                var model = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                assertFalse(model.has("elements"), "Do not copy provider model templates");
                String parent = model.get("parent").getAsString();
                assertTrue(parent.startsWith("createdeco:block/"));
                assertNotNull(resource("assets/createdeco/models/" + parent.substring(parent.indexOf(':') + 1) + ".json"));
                for (var texture : model.getAsJsonObject("textures").entrySet()) {
                    String name = texture.getValue().getAsString();
                    assertTrue(name.startsWith("dndecor:"));
                    assertNotNull(resource("assets/dndecor/textures/" + name.substring(name.indexOf(':') + 1) + ".png"));
                }
            }
        }
    }

    @Test void nativeStateRotationsRemainExactWhileBlockIdsBelongToCompat() throws Exception {
        for (String material : CatwalkSaveIdentity.MATERIALS) for (String form : CatwalkSaveIdentity.FORMS) {
            String nativePath = "assets/createdeco/blockstates/brass_" + form + ".json";
            String original = new String(resource(nativePath), StandardCharsets.UTF_8);
            var expected = JsonParser.parseString(original.replace("createdeco:block/brass_", "skyweave_compat:block/" + material + "_"));
            var actual = JsonParser.parseString(Files.readString(PACK.resolve("assets/skyweave_compat/blockstates/" + material + "_" + form + ".json")));
            assertEquals(expected, actual, "Preserve native multipart/state transforms");
        }
    }

    @Test void platformYieldRetainsDnDAndNoRecipeInventsMissingBars() throws Exception {
        for (String material : CatwalkSaveIdentity.MATERIALS) {
            var platform = JsonParser.parseString(Files.readString(PACK.resolve("data/skyweave_compat/recipe/" + material + "_catwalk.json"))).getAsJsonObject();
            assertEquals("minecraft:" + material + "_ingot", platform.getAsJsonObject("ingredient").get("item").getAsString());
            assertEquals(4, platform.getAsJsonObject("result").get("count").getAsInt());
        }
        try (var paths = Files.walk(PACK.resolve("data/skyweave_compat/recipe"))) {
            for (var path : paths.filter(Files::isRegularFile).toList()) {
                String json = Files.readString(path);
                assertFalse(json.contains("gold_bars") || json.contains("netherite_bars") || json.contains("createdeco:"));
            }
        }
        try (var paths = Files.walk(PACK)) { assertTrue(paths.noneMatch(path -> path.toString().endsWith(".png"))); }
    }

    @Test void retirementSelectsOnlyEightLegacyPlatformsAndTheirNativeAcquisition() throws Exception {
        var expected = java.util.stream.Stream.of("andesite", "brass", "copper", "industrial", "iron", "zinc", "gold", "netherite")
                .map(material -> "dndecor:" + material + "_catwalk").collect(java.util.stream.Collectors.toSet());
        for (String kind : new String[]{"item", "block"}) {
            var tag = JsonParser.parseString(Files.readString(PACK.resolve("data/skyweave_compat/tags/" + kind + "/retired_dnd_catwalk_" + kind + "s.json"))).getAsJsonObject();
            var actual = tag.getAsJsonArray("values").asList().stream().map(JsonElement::getAsString).collect(java.util.stream.Collectors.toSet());
            assertEquals(expected, actual);
        }
        for (String root : new String[]{"data/dndecor/recipe", "data/dndecor/advancement/recipes/building_blocks"}) {
            try (var files = Files.list(PACK.resolve(root))) {
                var paths = files.toList(); assertEquals(8, paths.size());
                for (var path : paths) {
                    assertNotNull(resource(root + "/" + path.getFileName()), "Only override native acquisition identities");
                    var conditions = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonArray("neoforge:conditions");
                    assertEquals("neoforge:false", conditions.get(0).getAsJsonObject().get("type").getAsString());
                }
            }
        }
    }

    private byte[] resource(String path) throws IOException {
        try (var input = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(input, "Missing pinned provider resource: " + path);
            return input.readAllBytes();
        }
    }
}
