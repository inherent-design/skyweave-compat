package design.inherent.skyweavecompat;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

/** Runtime admission is separate from the exact artifacts used to build and test the mod. */
public final class DependencyVersions {
    private DependencyVersions() {}

    public record Contract(String developedAgainst, Set<String> exactVersions, String stableRange, String stableSuffix) {
        public Contract(String developedAgainst, Set<String> exactVersions, String stableRange) {
            this(developedAgainst, exactVersions, stableRange, "");
        }
        public Contract { exactVersions = Set.copyOf(exactVersions); }
        public boolean accepts(String installed) {
            if (installed == null) return false;
            if (exactVersions.contains(installed)) return true;
            if (stableRange == null) return false;
            // Maven places the next family's prereleases below its final release. They are
            // not part of our stable API-family admission, nor are snapshots or build aliases.
            if (!installed.endsWith(stableSuffix)) return false;
            String stable = installed.substring(0, installed.length() - stableSuffix.length());
            if (!stable.matches("[0-9]+(?:\\.[0-9]+)*")) return false;
            try {
                return VersionRange.createFromVersionSpec(stableRange).containsVersion(new DefaultArtifactVersion(stable));
            } catch (InvalidVersionSpecificationException invalid) {
                throw new IllegalStateException("Invalid Skyweave: Compatibility Patches dependency range: " + stableRange, invalid);
            }
        }
        public String accepted() {
            String exact = String.join(", ", exactVersions.stream().sorted().toList());
            return stableRange == null ? exact : (exact.isEmpty() ? "" : exact + " or ") + "stable " + stableRange
                    + (stableSuffix.isEmpty() ? "" : " with " + stableSuffix);
        }
        public String describe(String id, String installed) {
            return id + ": developed against " + developedAgainst + "; accepts " + accepted()
                    + "; installed " + (installed == null ? "missing" : installed);
        }
    }

    public static Contract exact(String baseline, String... aliases) {
        var versions = new java.util.HashSet<>(List.of(aliases));
        versions.add(baseline);
        return new Contract(baseline, versions, null);
    }

    public static Contract contract(String id, String baseline) {
        return switch (id) {
            // Reviewed consumer contracts; suffixes identify this game's artifacts exactly.
            case "parachutist" -> new Contract(baseline, exact(baseline, "1.1.0").exactVersions(), "[1.2.0,1.3.0)");
            case "colorwheel" -> new Contract(baseline, Set.of(baseline), "[1.3.2,1.4.0)", "+mc1.21.1");
            case "lambdynlights" -> new Contract(baseline, Set.of(baseline), "[4.8.11,4.9.0)", "+1.21.1");
            case "ponder" -> new Contract(baseline, Set.of(baseline), "[1.0.87,1.1.0)", "+mc1.21.1");
            case "hmioutline" -> new Contract(baseline, exact(baseline, "2.4.0+mc1.21.1").exactVersions(), "[2.3.3,2.4.0)", "+mc1.21.1");
            case "carryon" -> new Contract(baseline, Set.of(baseline), "[2.2.6,2.3.0)");
            case "ftblibrary" -> new Contract(baseline, Set.of(baseline), "[2101.1.39,2101.2)");
            case "ftbquests" -> new Contract(baseline, Set.of(baseline), "[2101.1.38,2101.2)");
            // The selected beta changes both projection and wire behavior: no beta-family guess.
            case "ssrd" -> exact(baseline, "1.8.8", "2.1.1-beta");
            // Architectury is a presence/API prerequisite, not a private injection target.
            case "distanthorizons" -> new Contract(baseline, Set.of(), "[3.4.0,3.5.0)");
            case "architectury" -> new Contract(baseline, Set.of(), "[13.0.12,14)");
            case "fwa" -> baseline.equals("1.3.10") ? exact(baseline, "1.3.10-patch.1") : exact(baseline);
            case "questlog" -> exact(baseline, "3.5.5", "3.5.4");
            case "punchy_moves" -> baseline.equals("1.0.9b") ? exact(baseline, "1.1") : exact(baseline);
            case "punchy" -> baseline.equals("3.2b") ? exact(baseline, "3.2c") : exact(baseline);
            case "surveyor" -> exact(baseline, "1.2.4+1.21");
            case "hoofprint" -> exact(baseline, "1.3.0+1.21");
            // Selected successor targets are byte-identical at our existing hooks.
            // Fluid normals retain their separately reviewed original target.
            case "veil" -> baseline.equals("4.3.2") ? exact(baseline, "4.4.0", "4.5.2")
                    : baseline.equals("4.4.0") ? exact(baseline, "4.5.2") : exact(baseline);
            case "sodium" -> baseline.equals("0.8.13+mc1.21.1")
                    ? exact(baseline, "0.8.14-beta.3+mc1.21.1", "0.8.14+mc1.21.1")
                    : baseline.equals("0.8.14-beta.3+mc1.21.1") ? exact(baseline, "0.8.14+mc1.21.1") : exact(baseline);
            default -> exact(baseline);
        };
    }

    private static final class Baseline {
        static final Map<String, Contract> CONTRACTS = load();
        private static Map<String, Contract> load() {
            var properties = new Properties();
            try (var input = DependencyVersions.class.getResourceAsStream("/META-INF/skyweave-compat-development.properties")) {
                if (input == null) throw new IOException("Development dependency metadata is missing");
                properties.load(input);
                return Map.of(
                        "minecraft", exact(required(properties, "minecraft")),
                        "javafml", new Contract(required(properties, "javafml"), Set.of(), "[4,5)"),
                        "neoforge", new Contract(required(properties, "neoforge"), Set.of(), "[" + required(properties, "neoforge") + ",21.2)"),
                        "reform", new Contract(required(properties, "reform"), developmentExceptions(properties), "[" + required(properties, "reform.minimum") + "," + required(properties, "reform.maximum") + ")"));
            } catch (IOException failure) {
                throw new IllegalStateException("Cannot read Skyweave: Compatibility Patches development dependency metadata", failure);
            }
        }
        private static Set<String> developmentExceptions(Properties properties) throws IOException {
            var exception = properties.getProperty("reform.developmentException", "");
            if (exception.isEmpty()) return Set.of();
            if (!exception.equals(required(properties, "reform")) || !exception.matches("[0-9]+\\.[0-9]+\\.[0-9]+-dev\\.[0-9]+"))
                throw new IOException("Invalid exact re:form development exception");
            return Set.of(exception);
        }
        private static String required(Properties properties, String id) throws IOException {
            var version = properties.getProperty(id);
            if (version == null || version.contains("${")) throw new IOException("Missing development version for " + id);
            return version;
        }
    }

    public static Map<String, Contract> base() { return Baseline.CONTRACTS; }

    public static void requireBase(Map<String, String> installed) {
        for (var entry : new TreeMap<>(base()).entrySet())
            if (!entry.getValue().accepts(installed.get(entry.getKey())))
                throw new IllegalStateException("Skyweave: Compatibility Patches cannot start. "
                        + entry.getValue().describe(entry.getKey(), installed.get(entry.getKey()))
                        + ". Install an accepted version for Minecraft 1.21.1.");
    }

    public static Map<String, String> describeBase(Map<String, String> installed) {
        var result = new TreeMap<String, String>();
        base().forEach((id, contract) -> result.put(id, contract.describe(id, installed.get(id))));
        return java.util.Collections.unmodifiableMap(result);
    }

    public static IllegalStateException unsupported(Feature feature, String id, Contract contract, String installed) {
        return new IllegalStateException("Skyweave: Compatibility Patches cannot enable " + feature.key + ". "
                + contract.describe(id, installed) + ". Disable " + feature.key + " in " + FeatureSettings.FILE
                + " or install an accepted version. This adapter has not been qualified for the installed version.");
    }
}
