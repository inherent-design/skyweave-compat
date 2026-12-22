package design.inherent.skyweavecompat.terrain;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.configuration.ProfileJson;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;

/** Server data is resolved before workers see the generator. No inheritance or chained rules. */
public record OreRules(Mode mode, Map<String, Rule> rules, Map<String, OreBand> profiles) {
    public enum Mode { LEGACY, REVIEWED, AUTOMATIC }
    public enum Action { NATIVE, LEGACY, ADAPT }
    public record Rule(String source, String feature, String family, boolean required, Action action, String profile, int expectedCount, int attempts) {}
    public static final OreRules LEGACY = new OreRules(Mode.LEGACY, Map.of(), Map.of());

    public OreRules {
        rules = Map.copyOf(rules);
        profiles = Map.copyOf(profiles);
    }

    public static OreRules parse(Map<String,String> policies, Map<String,String> bands, Map<String,String> entries) {
        if (policies.size() > 1) throw new IllegalArgumentException("Select only one ore policy");
        Mode mode = Mode.LEGACY;
        for (var text : policies.values()) {
            var data = object(text, 1, "mode");
            mode = Mode.valueOf(string(data,"mode"));
        }
        var profiles = new TreeMap<String,OreBand>();
        for (var entry : bands.entrySet()) {
            var data = object(entry.getValue(),2,"expansionPercent","maxExpansion","thickness","above","below","alternatives","radius");
            profiles.put(id(entry.getKey()), new OreBand(number(data,"expansionPercent"), number(data,"maxExpansion"),
                    number(data,"thickness"), number(data,"above"), number(data,"below"),
                    number(data,"alternatives"), number(data,"radius")));
        }
        var rules = new TreeMap<String,Rule>();
        for (var entry : entries.entrySet()) {
            var data = ProfileJson.object(entry.getValue());
            boolean tuned = number(data,"schema") == 2;
            if (tuned) validate(data,2,"feature","family","required","action","profile","expectedCount","attempts");
            else validate(data,1,"feature","family","required","action","profile");
            String feature = id(string(data,"feature"));
            String family = id(string(data,"family"));
            String profile = string(data,"profile");
            Action action = Action.valueOf(string(data,"action"));
            if (action == Action.ADAPT ? !profiles.containsKey(id(profile)) : !profile.isEmpty())
                throw new IllegalArgumentException("Invalid ore profile for " + feature + ": " + profile);
            var required = data.get("required");
            if (!required.isJsonPrimitive() || !required.getAsJsonPrimitive().isBoolean())
                throw new IllegalArgumentException("Expected boolean required for " + feature);
            int expected = tuned ? number(data,"expectedCount") : 0;
            int attempts = tuned ? number(data,"attempts") : 0;
            if (tuned && (action != Action.ADAPT || expected < 1 || attempts <= expected || attempts > 256))
                throw new IllegalArgumentException("Expected a fixed ore count increase up to 256 for " + feature);
            var rule = new Rule(entry.getKey(),feature,family,required.getAsBoolean(),action,profile,expected,attempts);
            if (rules.putIfAbsent(feature,rule) != null)
                throw new IllegalArgumentException("Conflicting ore rules for " + feature);
        }
        return new OreRules(mode,rules,profiles);
    }

    private static String id(String value) {
        if (!value.contains(":") || ResourceLocation.tryParse(value) == null || value.endsWith(":"))
            throw new IllegalArgumentException("Expected namespaced ore ID: " + value);
        return value;
    }

    private static JsonObject object(String text, int schema, String... fields) {
        var data = ProfileJson.object(text);
        validate(data,schema,fields);
        return data;
    }

    private static void validate(JsonObject data, int schema, String... fields) {
        if (number(data,"schema") != schema) throw new IllegalArgumentException("Expected ore schema " + schema);
        data.remove("schema");
        if (!data.keySet().equals(Set.of(fields))) throw new IllegalArgumentException("Expected ore fields " + Set.of(fields));
    }

    private static int number(JsonObject data, String key) {
        var value = data.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Expected integer " + key);
        return value.getAsBigDecimal().intValueExact();
    }

    private static String string(JsonObject data, String key) {
        var value = data.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Expected string " + key);
        return value.getAsString();
    }
}
