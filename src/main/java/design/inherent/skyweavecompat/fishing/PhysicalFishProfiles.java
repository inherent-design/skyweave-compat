package design.inherent.skyweavecompat.fishing;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Pack-owned physical estimates. This data never supplies handling weights, rarity, or rewards. */
public record PhysicalFishProfiles(Map<String, Entry> fish, String model, Map<String, FishLengthModel> lengths, double giantStartRank) {
    public static final PhysicalFishProfiles EMPTY = new PhysicalFishProfiles(Map.of());
    public PhysicalFishProfiles(Map<String, Entry> fish) { this(fish, "legacy", Map.of()); }
    public PhysicalFishProfiles(Map<String, Entry> fish, String model, Map<String, FishLengthModel> lengths) {
        this(fish, model, lengths, 1);
    }
    private static final Set<String> NUMBERS = Set.of("referenceSizeCm", "referenceMassGrams",
            "sizeDeviationCm", "massDeviationGrams", "exponent");
    public record Entry(String bodyType, String sizeBasis, String massBasis, PhysicalFishProfile profile,
            double fallbackLowCm, double fallbackHighCm) {
        public Entry {
            if (!Double.isFinite(fallbackLowCm) || !Double.isFinite(fallbackHighCm)
                    || fallbackLowCm <= 0 || fallbackHighCm < fallbackLowCm)
                throw new IllegalArgumentException("Fallback size bounds must be positive, finite, and ordered");
        }
        /** Keep an actual Tide factory roll; otherwise map the existing native grade without new RNG. */
        public PhysicalFishProfile.Estimate estimate(double nativeSizeCm, double nativeGrade, double giantFactor) {
            double size = nativeSizeCm > 0 ? nativeSizeCm
                    : fallbackLowCm + (fallbackHighCm - fallbackLowCm) * (1 - nativeGrade / 100);
            return profile.estimate(size, nativeGrade, giantFactor);
        }
        public PhysicalFishProfile.Estimate prospective(FishLengthModel lengths, double rank, double giantFactor) {
            double size = lengths.length(rank);
            if (profile.mode() == PhysicalFishProfile.Mode.MASSLESS)
                return new PhysicalFishProfile.Estimate(size * giantFactor, 0);
            return profile.estimate(size, (1 - rank) * 100, giantFactor);
        }
    }

    public PhysicalFishProfiles {
        fish = Map.copyOf(fish); lengths = Map.copyOf(lengths);
        if (!Double.isFinite(giantStartRank) || giantStartRank <= 0 || giantStartRank > 1)
            throw new IllegalArgumentException("Giant size-rank boundary must be greater than zero and at most one");
    }

    public static PhysicalFishProfiles parse(JsonObject root) {
        keys(root, Set.of("schema", "units", "bodyTypes", "fish", "model", "lengths", "giantStartRank"));
        if (!root.get("schema").isJsonPrimitive() || !root.get("schema").getAsJsonPrimitive().isNumber()
                || root.get("schema").getAsBigDecimal().intValueExact() < 1
                || root.get("schema").getAsBigDecimal().intValueExact() > 2)
            throw new IllegalArgumentException("Expected physical profile schema 1 or 2");
        int schema = root.get("schema").getAsInt();
        if (schema == 1 && (root.has("model") || root.has("lengths") || root.has("giantStartRank")))
            throw new IllegalArgumentException("Model and bounded lengths require schema 2");
        var units = root.getAsJsonObject("units");keys(units, Set.of("size", "mass"));
        if (!text(units, "size").equals("cm") || !text(units, "mass").equals("g"))
            throw new IllegalArgumentException("Physical profiles use centimetres (cm) and grams (g)");
        var bodies = root.getAsJsonObject("bodyTypes");
        var entries = root.getAsJsonObject("fish");
        if (bodies.size() > 64 || entries.size() > 1024)
            throw new IllegalArgumentException("Physical profile count exceeds bounds");
        var definitions = new HashMap<String, PhysicalFishProfile>();
        for (var body : bodies.entrySet()) {
            if (!body.getKey().matches("[a-z0-9_-]{1,64}")) throw new IllegalArgumentException("Invalid body type: " + body.getKey());
            try {
                var value = body.getValue().getAsJsonObject();
                var allowed = new java.util.HashSet<>(NUMBERS);allowed.addAll(Set.of("mode", "basis"));keys(value, allowed);
                text(value, "basis");
                definitions.put(body.getKey(), profile(PhysicalFishProfile.Mode.valueOf(text(value, "mode")), value, null));
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException("bodyTypes." + body.getKey() + ": " + failure.getMessage(), failure);
            }
        }
        var result = new HashMap<String, Entry>();
        for (var fish : entries.entrySet()) {
            if (!fish.getKey().matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || fish.getKey().length() > 256)
                throw new IllegalArgumentException("Invalid fish identity: " + fish.getKey());
            try {
                var value = fish.getValue().getAsJsonObject();
                var allowed = new java.util.HashSet<>(NUMBERS);
                allowed.addAll(Set.of("bodyType", "sizeBasis", "massBasis", "fallbackLowCm", "fallbackHighCm"));keys(value, allowed);
                String body = text(value, "bodyType");var definition = definitions.get(body);
                if (definition == null) throw new IllegalArgumentException("Unknown body type for " + fish.getKey() + ": " + body);
                var calibrated = profile(definition.mode(), value, definition);
                result.put(fish.getKey(), new Entry(body, text(value, "sizeBasis"), text(value, "massBasis"), calibrated,
                        number(value, "fallbackLowCm", calibrated.referenceSizeCm()),
                        number(value, "fallbackHighCm", calibrated.referenceSizeCm())));
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException("fish." + fish.getKey() + ": " + failure.getMessage(), failure);
            }
        }
        if (schema == 1) return new PhysicalFishProfiles(result);
        String model = text(root, "model");
        if (!model.matches("[a-z0-9_.-]{1,64}")) throw new IllegalArgumentException("Invalid measurement model identity");
        if (!root.has("lengths") || !root.get("lengths").isJsonObject())
            throw new IllegalArgumentException("Schema 2 requires an object of bounded lengths");
        var lengthRows = root.getAsJsonObject("lengths");
        if (!lengthRows.keySet().equals(result.keySet()))
            throw new IllegalArgumentException("Schema 2 lengths must cover exactly the configured fish identities");
        var lengths = new HashMap<String, FishLengthModel>();
        for (var row : lengthRows.entrySet()) {
            try {
                var value = row.getValue().getAsJsonObject();
                keys(value, Set.of("typicalLowCm", "typicalHighCm", "minimumCm", "maximumCm", "basis"));
                text(value, "basis");
                lengths.put(row.getKey(), new FishLengthModel(number(value, "typicalLowCm", Double.NaN),
                        number(value, "typicalHighCm", Double.NaN), number(value, "minimumCm", Double.NaN),
                        number(value, "maximumCm", Double.NaN)));
                if (result.get(row.getKey()).profile().mode() == PhysicalFishProfile.Mode.PAIRED)
                    throw new IllegalArgumentException("Schema 2 requires length-first POWER or explicit MASSLESS calibration");
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException("lengths." + row.getKey() + ": " + failure.getMessage(), failure);
            }
        }
        double boundary = number(root, "giantStartRank", 1);
        if (root.has("giantStartRank") && (boundary <= 0 || boundary >= 1))
            throw new IllegalArgumentException("An explicit giant band must start strictly between zero and one");
        return new PhysicalFishProfiles(result, model, lengths, boundary);
    }

    private static PhysicalFishProfile profile(PhysicalFishProfile.Mode mode, JsonObject value, PhysicalFishProfile fallback) {
        return new PhysicalFishProfile(mode,
                number(value, "referenceSizeCm", fallback == null ? Double.NaN : fallback.referenceSizeCm()),
                number(value, "referenceMassGrams", fallback == null ? Double.NaN : fallback.referenceMassGrams()),
                number(value, "sizeDeviationCm", fallback == null ? Double.NaN : fallback.sizeDeviationCm()),
                number(value, "massDeviationGrams", fallback == null ? Double.NaN : fallback.massDeviationGrams()),
                number(value, "exponent", fallback == null ? Double.NaN : fallback.exponent()));
    }
    private static double number(JsonObject value, String key, double fallback) {
        if (!value.has(key)) return fallback;
        if (!value.get(key).isJsonPrimitive() || !value.get(key).getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Expected a number: " + key);
        double number = value.get(key).getAsDouble();
        if (!Double.isFinite(number)) throw new IllegalArgumentException("Expected a finite number: " + key);
        return number;
    }
    private static String text(JsonObject value, String key) {
        if (!value.has(key) || !value.get(key).isJsonPrimitive() || !value.get(key).getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Expected text: " + key);
        String text = value.get(key).getAsString();
        if (text.isBlank() || text.length() > 1600) throw new IllegalArgumentException("Missing or oversized text: " + key);
        return text;
    }
    private static void keys(JsonObject value, Set<String> allowed) {
        for (String key : value.keySet()) if (!allowed.contains(key)) throw new IllegalArgumentException("Unknown physical profile field: " + key);
    }
}
