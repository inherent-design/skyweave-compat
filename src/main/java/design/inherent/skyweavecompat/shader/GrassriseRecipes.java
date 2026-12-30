/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.shader;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Verified generated identities for one shader-load lifetime; never called from quad encoding. */
public final class GrassriseRecipes {
    private record Release(String family, String base, String payload, String output) {}
    private static final Map<String, java.util.List<Release>> RELEASES = Map.of(
        "bsl-colorwheel", java.util.List.of(new Release("bsl", "0bea021966f5762306285c41234e1edb6e096ec0423a4ec5b99307df77a31d16", "99d892614c81665c145a36d2ab4311cf031970388c5eebc3473c32d50a001398", "81ef7b11b9998c5ba01f6019e97abf7f08f66cc3c2c2bd6b3c04fd38ddf002b5")),
        "complementary-euphoria-skyweave", java.util.List.of(
            new Release("complementary-unbound", "1e0f191d15966f70f5369217a61230b2d6b13975921503ff6dd1cd9f7d2759c4", "8324bef01375d96510faf0e0dbe5b18c9f390efcf2affbf99d41f8af5bd47793", "36e81ffeaf67876777a7a0dcb3fbbfc12450a9da0798c52bc9c0aa67d33b4375"),
            new Release("complementary-unbound", "1e0f191d15966f70f5369217a61230b2d6b13975921503ff6dd1cd9f7d2759c4", "3cde6d4d7296516f6ce0d1714a241f65cd669a952935a74beb2b73991a8dbbe1", "078eae11caedb84eb474e7c843272b7b9824761d4883e568ef176893ad56f485")),
        "photon-skyweave", java.util.List.of(
            new Release("photon", "da0929b38f5fd99befaaa8cd141cbf60e1fad05b92d916d0eeeee7c79f86c0fd", "c582385a20b84b7018cee33bad18ce56331053fdf32b0ac8372581f5d128bef6", "89a23e660c8e40348359f4a02441afb47f969641184f4bac651455861b6c943e"),
            new Release("photon", "da0929b38f5fd99befaaa8cd141cbf60e1fad05b92d916d0eeeee7c79f86c0fd", "c4fc5bd49683eb7f0fbc7aeda5afa7bf3279c377ee2d0669783763ea32a0009a", "c9eddeb38501dbf87e2882a175a3bb7647a92cf86d74f23fd7e5266d4caad1d1")));
    private record Admission(String name, String family) {}
    private static volatile Admission current;
    private GrassriseRecipes() {}

    public static void clear() { current = null; }
    public static String family(String name) {
        var admitted = current;
        return admitted != null && admitted.name.equals(name) ? admitted.family : null;
    }
    public static void load(Path root, String selected) {
        clear();
        try {
            String family = resolve(root, selected);
            if (family != null) current = new Admission(selected, family);
        } catch (IOException | RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().warn("Grassrise generated shader admission unavailable: {}", failure.getMessage());
        }
    }

    static String resolve(Path root, String selected) throws IOException {
        if (selected == null || selected.isBlank()) return null;
        ShaderRecipe.filename(selected);
        for (var recipe : ShaderWorkspace.recipes(root)) {
            var releases = RELEASES.get(recipe.id());
            if (!recipe.enabled() || releases == null || !recipe.output().equals(selected)) continue;
            var definition = recipe.json().getAsJsonObject("inputs").getAsJsonObject(ShaderRecipe.string(recipe.json(), "base"));
            if (definition == null) return null;
            String base = ShaderRecipe.string(definition, "sha256");
            String payload = ShaderRecipe.string(recipe.json(), "expected");
            var release = releases.stream().filter(value ->
                    value.base.equals(base) && value.payload.equals(payload)).findFirst().orElse(null);
            if (release == null) return null;
            Path record = ShaderEngine.safe(root, ".cache/skyweave-shaders/" + recipe.id() + ".json");
            if (!Files.isRegularFile(record)) return null;
            var receipt = JsonParser.parseString(new String(ShaderEngine.bounded(record, 8192), StandardCharsets.UTF_8)).getAsJsonObject();
            if (receipt.get("schema").getAsInt() != 1 || !selected.equals(ShaderRecipe.string(receipt, "output"))
                    || !ShaderEngine.recipeKey(recipe).equals(ShaderRecipe.string(receipt, "key"))
                    || !release.output.equals(ShaderRecipe.string(receipt, "sha256"))) return null;
            if (!release.output.equals(ShaderArchives.sha256(ShaderEngine.bounded(
                    ShaderEngine.safe(root, "shaderpacks/" + selected), ShaderArchives.TOTAL_LIMIT)))) return null;
            return release.family;
        }
        return null;
    }
}
