package design.inherent.skyweavecompat.terrain;

import com.google.gson.*;
import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;

/** One immutable lookup for each generator. Registry attachment is observed after biome modification. */
public final class OreRoster {
    public enum Outcome { OUT_OF_RANGE, VOID, NO_BODY, NO_ROCK, INELIGIBLE, MISSED, ORIGINAL, ALTERNATIVE }

    /** Fixed-size counters are attached only by a development observer, never consulted for placement. */
    public static final class Entry {
        private final String id;
        private final OreBand band; // null explicitly keeps the native placement
        private final int attempts;
        private final boolean stone;
        private final boolean deepslate;
        private volatile java.util.concurrent.atomic.AtomicLongArray counts;
        private Entry(String id, OreBand band, JsonObject definition) {
            this(id,band,definition,0);
        }
        private Entry(String id, OreBand band, JsonObject definition, int attempts) {
            this.attempts = attempts;
            this.id = id;
            this.band = band;
            stone = definition != null && targets(definition,"minecraft:stone_ore_replaceables");
            deepslate = definition != null && targets(definition,"minecraft:deepslate_ore_replaceables");
        }
        boolean accepts(BlockState state) {
            return (stone && state.is(BlockTags.STONE_ORE_REPLACEABLES))
                    || (deepslate && state.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES));
        }
        public int attempts() { return attempts; }
        public String id() { return id; }
        public OreBand band() { return band; }
        public void observe(Outcome outcome) {
            var current = counts;
            if (current != null) current.incrementAndGet(outcome.ordinal());
        }
    }

    public void beginObservation() {
        actions.values().forEach(entry -> entry.counts = new java.util.concurrent.atomic.AtomicLongArray(Outcome.values().length));
    }

    public JsonObject observations() {
        var result = new JsonObject();
        for (var entry : actions.values()) {
            var counters = entry.counts;
            if (counters == null) continue;
            var row = new JsonObject();
            for (var outcome : Outcome.values()) row.addProperty(outcome.name(), counters.get(outcome.ordinal()));
            result.add(entry.id(), row);
        }
        return result;
    }
    public static final OreRoster LEGACY = new OreRoster(Map.of(),new JsonObject());
    private final Map<PlacedFeature,Entry> actions;
    private final JsonObject report;

    private OreRoster(Map<PlacedFeature,Entry> entries, JsonObject report) {
        this.actions = Collections.unmodifiableMap(new IdentityHashMap<>(entries));
        this.report = report;
    }

    public Entry lookup(PlacedFeature feature) { return actions.get(feature); }
    OreBand guidance(String id) {
        for (var entry : actions.values()) if (entry.id().equals(id)) return entry.band();
        return OreBand.REFERENCE;
    }
    public JsonObject report() { return report.deepCopy(); }

    static OreRoster compile(MinecraftServer server, ChunkGenerator generator, RegistryOps<JsonElement> ops, OreRules policy) {
        if (policy.mode() == OreRules.Mode.LEGACY) return LEGACY;
        var registry = server.registryAccess().registryOrThrow(Registries.PLACED_FEATURE);
        var attached = new TreeMap<String,List<String>>();
        int step = GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();
        for (var biome : generator.getBiomeSource().possibleBiomes()) {
            var steps = generator.getBiomeGenerationSettings(biome).features();
            if (steps.size() <= step) continue;
            var roots = steps.get(step);
            for (int i = 0; i < roots.size(); i++) {
                var key = roots.get(i).unwrapKey();
                if (key.isPresent()) attached.computeIfAbsent(key.get().location().toString(), k -> new ArrayList<>())
                        .add(biome.getRegisteredName() + "/" + i);
            }
        }
        var report = new JsonObject();
        report.addProperty("revision","placed_ores_v2");
        report.addProperty("mode",policy.mode().name());
        report.addProperty("stage","natural_contributor_v1");
        var rows = new JsonObject();
        report.add("roots", rows);
        var hosts = new JsonObject();
        for (var tag : List.of(net.minecraft.tags.BlockTags.STONE_ORE_REPLACEABLES,
                net.minecraft.tags.BlockTags.DEEPSLATE_ORE_REPLACEABLES)) {
            var members = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getTagOrEmpty(tag);
            var names = new TreeSet<String>();
            for (var holder : members) names.add(holder.getRegisteredName());
            hosts.add(tag.location().toString(),new Gson().toJsonTree(names));
        }
        report.add("hosts",hosts);
        var disabled = new TreeMap<String,Boolean>();
        providerSwitch(disabled,"create","disableWorldGen");
        providerSwitch(disabled,"createpropulsion","disableWorldgen");
        report.add("disabledWorldgen",new Gson().toJsonTree(disabled));
        var entries = new IdentityHashMap<PlacedFeature,Entry>();
        var selected = new TreeSet<>(attached.keySet());
        selected.addAll(policy.rules().keySet());
        var legacy = TagKey.create(Registries.PLACED_FEATURE,ResourceLocation.parse("skyweave_compat:relative_geology"));
        var ores = TagKey.create(Registries.BLOCK,ResourceLocation.parse("c:ores"));
        for (String id : selected) {
            var key = ResourceLocation.parse(id);
            var rule = policy.rules().get(id);
            var feature = registry.get(key);
            var row = new JsonObject();
            rows.add(id,row);
            if (Boolean.TRUE.equals(disabled.get(key.getNamespace()))) {
                // Leave the upstream config filter and attachment owner intact.
                row.addProperty("result","provider_disabled");
                continue;
            }
            if (feature == null || !attached.containsKey(id)) {
                String reason = feature == null ? "missing" : "unattached";
                row.addProperty("result",reason);
                if (rule != null && rule.required()) throw new IllegalStateException("Required underground ore " + id
                        + " is " + reason + ". Restore the provider and biome data or revise " + rule.source());
                continue;
            }
            var occurrences = attached.get(id);
            Collections.sort(occurrences);
            row.add("occurrences",new Gson().toJsonTree(occurrences));
            row.addProperty("provider",ModList.get().getModContainerById(key.getNamespace())
                    .map(m -> m.getModInfo().getVersion().toString()).orElse("data"));
            boolean tagged = registry.wrapAsHolder(feature).is(legacy);
            String previous = tagged ? "legacy" : "native";
            row.addProperty("previous",previous);
            if (rule != null) {
                row.addProperty("rule",rule.source());
                row.addProperty("family",rule.family());
            }
            var configured = feature.feature().value();
            if (!(configured.config() instanceof OreConfiguration config)
                    || configured.feature() != net.minecraft.world.level.levelgen.feature.Feature.ORE) {
                if (rule != null && rule.action() == OreRules.Action.ADAPT)
                    throw new IllegalStateException("Expected minecraft:ore for " + id + ", got " + configured.feature());
                row.addProperty("result",previous + "_special");
                if (rule != null && rule.action() == OreRules.Action.NATIVE) {
                    entries.put(feature,new Entry(id,null,null));
                    row.addProperty("result","excluded");
                }
                continue;
            }
            var placed = PlacedFeature.DIRECT_CODEC.encodeStart(ops,feature).getOrThrow().getAsJsonObject();
            var definition = ConfiguredFeature.DIRECT_CODEC.encodeStart(ops,configured).getOrThrow().getAsJsonObject();
            row.add("placed",placed);
            row.add("configured",definition);
            if (rule != null && rule.action() == OreRules.Action.NATIVE) {
                row.addProperty("result","excluded");
                entries.put(feature,new Entry(id,null,null));
                continue;
            }
            if (rule != null && rule.action() == OreRules.Action.LEGACY) {
                row.addProperty("result",previous);
                continue;
            }
            boolean automatic = automatic(policy.mode(), rule, tagged,
                    config.targetStates.stream().allMatch(t -> t.state.is(ores)));
            boolean supported = ordinary(placed,definition,rule != null);
            if (rule != null && !supported)
                throw new IllegalStateException("Expected ordinary count/rarity, square, height, biome and rock predicates for "
                        + id + ". Inspect " + rule.source() + " and restore its shape. Actual " + row);
            if (rule == null && !(automatic && supported)) {
                row.addProperty("result",previous + (supported ? "_retained" : "_unsupported"));
                continue;
            }
            var band = rule == null ? OreBand.REFERENCE : policy.profiles().get(rule.profile());
            int attempts = attempts(rule,placed);
            if (attempts != 0) row.addProperty("attempts",attempts);
            entries.put(feature,new Entry(id,band,definition,attempts));
            row.add("profile",new Gson().toJsonTree(band));
            row.addProperty("result",rule == null ? "automatic" : "reviewed");
        }
        LogUtils.getLogger().info("Admitted {} island ore decisions across {} roots",entries.size(),rows.size());
        return new OreRoster(entries,report);
    }

    private static void providerSwitch(Map<String,Boolean> disabled,String mod,String property) {
        if (!ModList.get().isLoaded(mod)) return;
        String file = mod + "-common.toml";
        var config = ModConfigs.getConfigSet(ModConfig.Type.COMMON).stream()
                .filter(c -> c.getModId().equals(mod) && c.getFileName().equals(file)).findFirst().orElse(null);
        if (config == null || config.getLoadedConfig() == null || !(config.getSpec() instanceof ModConfigSpec spec)
                || !(spec.getValues().get(List.of("worldgen",property)) instanceof ModConfigSpec.ConfigValue<?> value)
                || !(value.get() instanceof Boolean flag))
            throw new IllegalStateException("Review the registered worldgen switch in " + file + ": " + property);
        disabled.put(mod,flag);
    }

    static boolean automatic(OreRules.Mode mode, OreRules.Rule rule, boolean tagged, boolean oreOutputs) {
        return rule == null && !tagged && mode == OreRules.Mode.AUTOMATIC && oreOutputs;
    }

    static boolean targets(JsonObject configured, String tag) {
        for (var target : configured.getAsJsonObject("config").getAsJsonArray("targets"))
            if (target.getAsJsonObject().getAsJsonObject("target").get("tag").getAsString().equals(tag)) return true;
        return false;
    }

    static int attempts(OreRules.Rule rule, JsonObject placed) {
        if (rule == null || rule.attempts() == 0) return 0;
        var first = placed.getAsJsonArray("placement").get(0).getAsJsonObject();
        var count = first.get("count");
        if (!type(first,"count") || count == null || !count.isJsonPrimitive()
                || !count.getAsJsonPrimitive().isNumber() || count.getAsBigDecimal().intValueExact() != rule.expectedCount())
            throw new IllegalStateException("Expected fixed count " + rule.expectedCount() + " for "
                    + rule.feature() + ". Review " + rule.source() + " against " + first);
        return rule.attempts();
    }

    static boolean ordinary(JsonObject placed, JsonObject configured, boolean reviewed) {
        var chain = placed.getAsJsonArray("placement");
        if (chain.size() != 4 || !type(chain.get(1),"in_square") || !type(chain.get(2),"height_range")
                || !type(chain.get(3),"biome")) return false;
        var first = chain.get(0).getAsJsonObject();
        if (type(first,"count")) {
            var count = first.get("count");
            if (count.isJsonPrimitive()) {
                if (!count.getAsJsonPrimitive().isNumber() || count.getAsInt() <= 0) return false;
            } else if (!(reviewed && type(count,"uniform"))) return false;
        } else if (!type(first,"rarity_filter") || first.get("chance").getAsInt() < 1) return false;
        var height = chain.get(2).getAsJsonObject().getAsJsonObject("height");
        if (!type(height,"uniform") && !type(height,"trapezoid")) return false;
        for (String key : List.of("min_inclusive","max_inclusive")) {
            var anchor = height.getAsJsonObject(key);
            if (anchor.size() != 1 || Collections.disjoint(anchor.keySet(),Set.of("absolute","above_bottom","below_top"))) return false;
        }
        var targets = configured.getAsJsonObject("config").getAsJsonArray("targets");
        if (targets.isEmpty() || targets.size() > 2) return false;
        var seen = new HashSet<String>();
        String family = null;
        for (var target : targets) {
            var pair = target.getAsJsonObject();
            var test = pair.getAsJsonObject("target");
            if (!"minecraft:tag_match".equals(test.get("predicate_type").getAsString())) return false;
            String tag = test.get("tag").getAsString();
            if (!Set.of("minecraft:stone_ore_replaceables","minecraft:deepslate_ore_replaceables").contains(tag)
                    || !seen.add(tag)) return false;
            String output = pair.getAsJsonObject("state").get("Name").getAsString().replace(":deepslate_",":");
            if (family != null && !family.equals(output)) return false;
            family = output;
        }
        return true;
    }

    private static boolean type(JsonElement value,String name) {
        return value.isJsonObject() && value.getAsJsonObject().has("type")
                && ("minecraft:" + name).equals(value.getAsJsonObject().get("type").getAsString());
    }
}
