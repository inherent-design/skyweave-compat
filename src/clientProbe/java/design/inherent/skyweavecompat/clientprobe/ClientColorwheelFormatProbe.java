package design.inherent.skyweavecompat.clientprobe;

import com.google.common.collect.ImmutableList;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.djefrey.colorwheel.engine.ClrwlOitAccumulateOverride;
import dev.djefrey.colorwheel.shaderpack.ClrwlProgramGroup;
import dev.djefrey.colorwheel.shaderpack.ClrwlShaderProperties;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipFile;
import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/** Original public Colorwheel parser in a real loader; no world or shader pipeline is created. */
final class ClientColorwheelFormatProbe {
    private final Path root = FMLPaths.GAMEDIR.get();
    private boolean finished;

    ClientColorwheelFormatProbe() { NeoForge.EVENT_BUS.addListener(this::tick); }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (finished || client.getOverlay() != null || !(client.screen instanceof TitleScreen)) return;
        finished = true;
        var report = new JsonObject();
        try {
            var marker = JsonParser.parseString(Files.readString(root.resolve("colorwheel-format-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("colorwheel-format-review"), "Wrong fixture owner");
            String original = properties(marker.getAsJsonObject("original"));
            String candidate = properties(marker.getAsJsonObject("candidate"));
            String invalid = "oit.gbuffers.colortex8.format = RGBA86";
            check(original.indexOf(invalid) >= 0 && original.indexOf(invalid) == original.lastIndexOf(invalid), "Expected one invalid format");
            check(candidate.equals(original.replace(invalid, "oit.gbuffers.colortex8.format = RGBA8")), "Unexpected property changes");
            check(java.util.Arrays.stream(InternalTextureFormat.values()).noneMatch(value -> value.name().equals("RGBA86")), "Invalid format became supported");
            // No shader options are declared by this properties-only parser control.
            var options = new ShaderPackOptions(new IncludeGraph(root, ImmutableList.of(), false), Map.of());
            var before = parse("original", original, options);
            var after = parse("candidate", candidate, options);
            report.add("original", before); report.add("candidate", after);
            check(before.equals(after), "Correction changed native OIT configuration");
            check(new ClrwlOitAccumulateOverride(8, Optional.empty()).format() == InternalTextureFormat.RGBA8, "Native frontmost default changed");
            var mods = new JsonObject();
            ModList.get().getMods().forEach(mod -> mods.addProperty(mod.getModId(), mod.getVersion().toString()));
            report.add("mods", mods);
            report.addProperty("worldAbsent", client.level == null && client.getSingleplayerServer() == null);
            check(report.get("worldAbsent").getAsBoolean(), "Unexpected world");
            report.addProperty("scope", "Native properties parser only; shader compilation, framebuffer allocation, and rendering are not exercised");
            report.addProperty("complete", true);
        } catch (Throwable failure) {
            report.addProperty("complete", false); report.addProperty("failure", failure.toString());
        }
        try { ProbeStateFiles.write(root.resolve("colorwheel-format-results.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
        client.stop();
    }

    private String properties(JsonObject input) throws Exception {
        String name = input.get("file").getAsString();
        check(Path.of(name).getNameCount() == 1 && !Path.of(name).isAbsolute() && name.endsWith(".zip"), "Invalid fixture archive name");
        var path = root.resolve(name);
        check(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Files.size(path) <= 4 * 1024 * 1024, "Invalid fixture archive");
        check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))).equals(input.get("sha256").getAsString()), "Fixture hash changed");
        try (var archive = new ZipFile(path.toFile())) {
            var entry = archive.getEntry("shaders/colorwheel.properties");
            check(entry != null && entry.getSize() >= 0 && entry.getSize() <= 16384, "Invalid property member");
            try (var stream = archive.getInputStream(entry)) {
                byte[] bytes = stream.readNBytes(16385);
                check(bytes.length <= 16384, "Property member exceeds bound");
                return new String(bytes, StandardCharsets.UTF_8);
            }
        }
    }

    private static JsonObject parse(String label, String text, ShaderPackOptions options) {
        var logger = LoggerFactory.getLogger("ColorwheelFormatProbe");
        logger.info("COLORWHEEL_FORMAT_BEGIN {}", label);
        var properties = new ClrwlShaderProperties(text, options, List.of());
        logger.info("COLORWHEEL_FORMAT_END {}", label);
        var state = new JsonObject();
        state.addProperty("oit", properties.isOitEnabled(ClrwlProgramGroup.GBUFFERS));
        var ranks = new JsonArray();
        for (int rank : properties.getOitCoeffRanks(ClrwlProgramGroup.GBUFFERS)) ranks.add(rank);
        state.add("ranks", ranks);
        var overrides = new JsonObject();
        for (var override : properties.getOitAccumulateOverrides(ClrwlProgramGroup.GBUFFERS)) {
            var row = new JsonObject(); row.addProperty("format", override.format().name());
            row.addProperty("coefficient", override.coefficientId().orElse(-1));
            check(!overrides.has(Integer.toString(override.drawBuffer())), "Duplicate draw buffer");
            overrides.add(Integer.toString(override.drawBuffer()), row);
        }
        state.add("overrides", overrides);
        check(state.get("oit").getAsBoolean() && ranks.toString().equals("[3]"), "Unexpected native OIT setup");
        check(overrides.size() == 4 && overrides.getAsJsonObject("8").get("format").getAsString().equals("RGBA8"), "Unexpected frontmost format");
        return state;
    }

    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
