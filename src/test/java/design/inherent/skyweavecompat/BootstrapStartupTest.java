package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.bootstrap.GrassriseBackend;
import design.inherent.skyweavecompat.bootstrap.StartupSnapshot;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BootstrapStartupTest {
    @TempDir Path directory;
    private static final String CATALOG = FeatureSettings.defaults();

    @Test void generatedEarlyCatalogIsExactlyTheOrdinaryFeatureCatalog() throws Exception {
        try (var input = design.inherent.skyweavecompat.bootstrap.BootstrapStartup.class.getResourceAsStream("startup-defaults.properties")) {
            assertNotNull(input);
            assertEquals(CATALOG, new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    @Test void captureIsReadOnlyAndOnlyOrdinaryStartupPublishesMissingDefaults() throws Exception {
        Path root = directory.resolve("missing-config");
        var captured = StartupSnapshot.capture(root, CATALOG);
        assertFalse(Files.exists(root));
        assertTrue(captured.enabled(GrassriseBackend.KEY));
        var values = captured.materialize(root, CATALOG);
        var file = root.resolve("skyweave").resolve(StartupSnapshot.FILE);
        assertEquals(CATALOG, Files.readString(file));
        assertEquals(Feature.values().length, values.size());
        assertEquals(values, captured.materialize(root, CATALOG));
        assertEquals(FeatureSettings.read(new java.io.StringReader(CATALOG)), FeatureSettings.load(file.getParent()));
    }

    @Test void authoredSparseValuesCommentsAndExplicitFalseSurviveUnchanged() throws Exception {
        Path root = directory.resolve("authored");Path owned = root.resolve("skyweave");Files.createDirectories(owned);
        String source = "# original comments\r\ngrassrise.sodium_backend=false\r\nnavigation.wayfinder=true\r\n";
        var file = owned.resolve(StartupSnapshot.FILE);Files.writeString(file, source);
        var captured = StartupSnapshot.capture(root, CATALOG);
        assertFalse(captured.enabled(GrassriseBackend.KEY));
        assertEquals(Map.of(GrassriseBackend.KEY, false, "navigation.wayfinder", true), captured.materialize(root, CATALOG));
        assertEquals(source, Files.readString(file));
    }

    @Test void editsAfterCaptureRefuseMixedStartupWithoutReplacingTheEditedFile() throws Exception {
        Path root = directory.resolve("edited");Path owned = root.resolve("skyweave");Files.createDirectories(owned);
        Path file = owned.resolve(StartupSnapshot.FILE);Files.writeString(file, "grassrise.sodium_backend=false\n");
        var captured = StartupSnapshot.capture(root, CATALOG);
        String edited = "# later authored selection\ngrassrise.sodium_backend=true\n";Files.writeString(file, edited);
        assertThrows(IOException.class, () -> captured.materialize(root, CATALOG));
        assertFalse(captured.enabled(GrassriseBackend.KEY));
        assertEquals(edited, Files.readString(file));
    }

    @Test void firstRunRetainsVillageSeedAndRefusesAChangedSeedOrNewAuthoredFile() throws Exception {
        Path root = directory.resolve("seed");Path owned = root.resolve("skyweave");Files.createDirectories(owned);
        var common = owned.resolve("skyweave_compat-common.toml");Files.writeString(common, "enabled=false # existing opt-out\n");
        var captured = StartupSnapshot.capture(root, CATALOG);
        assertFalse(captured.enabled("villages.clearance"));
        Files.writeString(common, "enabled=true\n");
        assertThrows(IOException.class, () -> captured.materialize(root, CATALOG));
        assertFalse(Files.exists(owned.resolve(StartupSnapshot.FILE)));
        Files.writeString(common, "enabled=false # existing opt-out\n");
        assertFalse(captured.materialize(root, CATALOG).get("villages.clearance"));
        Path other = directory.resolve("new-author");var pending = StartupSnapshot.capture(other, CATALOG);
        Files.createDirectories(other.resolve("skyweave"));Path file = other.resolve("skyweave").resolve(StartupSnapshot.FILE);
        String source = "grassrise.sodium_backend=false\n";Files.writeString(file, source);
        assertThrows(IOException.class, () -> pending.materialize(other, CATALOG));
        assertEquals(source, Files.readString(file));
    }

    @Test void differentPathsCatalogsAndAmbiguousLegacyFilesCannotSupplyFreshDefaults() throws Exception {
        Path root = directory.resolve("location");var captured = StartupSnapshot.capture(root, CATALOG);
        assertThrows(IOException.class, () -> captured.materialize(directory.resolve("other"), CATALOG));
        assertThrows(IOException.class, () -> captured.materialize(root, CATALOG.replace("grassrise.sodium_backend=true", "grassrise.sodium_backend=false")));
        assertFalse(Files.exists(root));
        Files.createDirectories(root);Files.writeString(root.resolve(StartupSnapshot.FILE), "grassrise.sodium_backend=false\n");
        assertThrows(IOException.class, () -> StartupSnapshot.capture(root, CATALOG));
        assertFalse(Files.exists(root.resolve("skyweave")));
    }

    @Test void metadataSideOptOutAndIrisOnlyControlTheirOwnBackendTargets() {
        var exact = new HashMap<>(GrassriseBackend.DEPENDENCIES);
        assertEquals(GrassriseBackend.Mode.BETA, GrassriseBackend.select(true, true, exact));
        assertEquals(4, GrassriseBackend.targets(GrassriseBackend.Mode.BETA, GrassriseBackend.IRIS).size());
        for (String iris : new String[]{null, "future"})
            assertEquals(java.util.Set.of(GrassriseBackend.INTEGRATION), GrassriseBackend.targets(GrassriseBackend.Mode.BETA, iris));
        for (String provider : exact.keySet()) {
            var missing = new HashMap<>(exact);missing.remove(provider);
            assertEquals(GrassriseBackend.Mode.NONE, GrassriseBackend.select(true, true, missing));
            var future = new HashMap<>(exact);future.put(provider, "future");
            assertThrows(IllegalStateException.class, () -> GrassriseBackend.select(true, true, future));
            assertEquals(GrassriseBackend.Mode.NONE, GrassriseBackend.select(false, true, future));
            assertEquals(GrassriseBackend.Mode.NONE, GrassriseBackend.select(true, false, future));
        }
        exact.put("sodium", GrassriseBackend.STABLE);
        assertEquals(GrassriseBackend.Mode.NATIVE, GrassriseBackend.select(true, true, exact));
        assertTrue(GrassriseBackend.targets(GrassriseBackend.Mode.NATIVE, GrassriseBackend.IRIS).isEmpty());
    }

    @Test void releaseBackendRetainsShaderPrerequisiteAndExplicitOptOut() {
        var mods = new HashMap<>(GrassriseBackend.DEPENDENCIES);
        mods.put("sodium", GrassriseBackend.RELEASE);mods.put("iris", GrassriseBackend.IRIS);
        assertEquals(GrassriseBackend.Mode.BETA, GrassriseBackend.select(true, true, mods));
        assertEquals(GrassriseBackend.Mode.NONE, GrassriseBackend.select(true, false, mods));
        assertEquals(GrassriseBackend.Mode.NONE, GrassriseBackend.select(false, true, mods));
        var off = new java.util.EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) off.put(feature, false);
        off.put(Feature.GRASSRISE_SHADERS, true);
        assertEquals(Feature.GRASSRISE_SODIUM_BACKEND.key, FeatureSelection.select(new FeatureSettings(off), mods, true)
                .reasons().get(Feature.GRASSRISE_SHADERS).details().getFirst());
        off.put(Feature.GRASSRISE_SODIUM_BACKEND, true);
        assertTrue(FeatureSelection.select(new FeatureSettings(off), mods, true).enabled(Feature.GRASSRISE_SHADERS));
        mods.put("sodium", "0.8.15+mc1.21.1");
        assertThrows(IllegalStateException.class, () -> GrassriseBackend.select(true, true, mods));
    }

    @Test void ordinaryReportingRetainsIndependentRecipeAndBackendOptOuts() {
        var mods = new HashMap<>(GrassriseBackend.DEPENDENCIES);mods.put("iris", GrassriseBackend.IRIS);
        var off = new java.util.EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) off.put(feature, false);
        off.put(Feature.GRASSRISE_SHADERS, true);
        var blocked = FeatureSelection.select(new FeatureSettings(off), mods, true);
        assertFalse(blocked.enabled(Feature.GRASSRISE_SHADERS));
        assertEquals(Feature.GRASSRISE_SODIUM_BACKEND.key, blocked.reasons().get(Feature.GRASSRISE_SHADERS).details().getFirst());
        off.put(Feature.GRASSRISE_SODIUM_BACKEND, true);
        assertTrue(FeatureSelection.select(new FeatureSettings(off), mods, true).enabled(Feature.GRASSRISE_SHADERS));
        off.put(Feature.GRASSRISE_SHADERS, false);mods.put("iris", "future");
        assertTrue(FeatureSelection.select(new FeatureSettings(off), mods, true).enabled(Feature.GRASSRISE_SODIUM_BACKEND));
        mods.put("sodium", GrassriseBackend.STABLE);
        assertEquals(FeatureSelection.InactiveKind.EXTERNAL, FeatureSelection.select(new FeatureSettings(off), mods, true)
                .reasons().get(Feature.GRASSRISE_SODIUM_BACKEND).kind());
    }
}
