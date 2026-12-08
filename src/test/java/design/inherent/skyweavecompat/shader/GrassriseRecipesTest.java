package design.inherent.skyweavecompat.shader;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class GrassriseRecipesTest {
    @TempDir Path root;
    @Test void filenameAndSelfAuthoredReceiptCannotAuthorizeDifferentContent() throws Exception {
        var recipe=JsonParser.parseString("""
            {"schema":1,"id":"bsl-colorwheel","version":"test","output":"BSL generated.zip","base":"bsl",
             "inputs":{"bsl":{"path":"shader-inputs/base.zip","sha256":"0bea021966f5762306285c41234e1edb6e096ec0423a4ec5b99307df77a31d16"}},
             "steps":[],"expected":"99d892614c81665c145a36d2ab4311cf031970388c5eebc3473c32d50a001398"}
            """).getAsJsonObject();
        Files.createDirectories(root.resolve("config/skyweave/shaders/recipes"));
        Files.writeString(root.resolve("config/skyweave/shaders/recipes/bsl.json"),recipe.toString());
        assertNull(GrassriseRecipes.resolve(root,"BSL generated.zip"));
        Files.createDirectories(root.resolve(".cache/skyweave-shaders"));
        Files.createDirectories(root.resolve("shaderpacks"));
        var receipt=JsonParser.parseString("""
            {"schema":1,"key":"stale","output":"BSL generated.zip","sha256":"81ef7b11b9998c5ba01f6019e97abf7f08f66cc3c2c2bd6b3c04fd38ddf002b5"}
            """).getAsJsonObject();
        receipt.addProperty("key",ShaderEngine.recipeKey(ShaderRecipe.parse(recipe.toString())));
        Files.writeString(root.resolve(".cache/skyweave-shaders/bsl-colorwheel.json"),receipt.toString());
        Files.writeString(root.resolve("shaderpacks/BSL generated.zip"),"not the qualified shader");
        assertNull(GrassriseRecipes.resolve(root,"BSL generated.zip"));
        recipe.addProperty("enabled",false);
        Files.writeString(root.resolve("config/skyweave/shaders/recipes/bsl.json"),recipe.toString());
        assertNull(GrassriseRecipes.resolve(root,"BSL generated.zip"));
        assertThrows(java.io.IOException.class,()->GrassriseRecipes.resolve(root,"../shader.zip"));
    }
    @Test void reloadRefusalAndDisableClearRetainedIdentity() {
        GrassriseRecipes.load(root,"unknown.zip");assertNull(GrassriseRecipes.family("unknown.zip"));
        GrassriseRecipes.load(root,"");assertNull(GrassriseRecipes.family("unknown.zip"));
        GrassriseRecipes.clear();assertNull(GrassriseRecipes.family(null));
    }
}
