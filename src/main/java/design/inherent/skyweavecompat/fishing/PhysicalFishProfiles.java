package design.inherent.skyweavecompat.fishing;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Pack-owned physical estimates. This data never supplies handling weights, rarity, or rewards. */
public record PhysicalFishProfiles(Map<String, Entry> fish) {
    public static final PhysicalFishProfiles EMPTY = new PhysicalFishProfiles(Map.of());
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
    }

    public PhysicalFishProfiles { fish = Map.copyOf(fish); }

    public static PhysicalFishProfiles parse(JsonObject root) {
        keys(root, Set.of("schema", "units", "bodyTypes", "fish"));
        if (!root.get("schema").isJsonPrimitive() || !root.get("schema").getAsJsonPrimitive().isNumber()
                || root.get("schema").getAsBigDecimal().intValueExact() != 1)
            throw new IllegalArgumentException("Expected physical profile schema 1");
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
        return new PhysicalFishProfiles(result);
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
