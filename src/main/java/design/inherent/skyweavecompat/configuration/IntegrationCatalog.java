package design.inherent.skyweavecompat.configuration;

import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.Feature;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/** Navigation over existing switches; declarations never register a feature or admit a provider. */
public final class IntegrationCatalog {
    public enum Host {
        CLIENT, SERVER, WORLD;
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }
    public record Entry(Feature feature, Host host, String primary, Set<String> mods, boolean conditionalPrimary) {
        public Entry {
            Objects.requireNonNull(feature); Objects.requireNonNull(host); Objects.requireNonNull(primary);
            mods = Collections.unmodifiableSet(new TreeSet<>(mods));
            if (!mods.contains(primary)) throw new IllegalArgumentException("Primary mod must participate in its integration");
        }
    }
    private record Definition(Host host, String primary, Set<String> mods, boolean conditionalPrimary) {}
    private static final int MAXIMUM_BYTES = 131072;
    private final List<Entry> entries;
    private final Map<String, Entry> byKey;
    private final Map<String, String> names;
    private final List<String> priority;

    public static IntegrationCatalog load() {
        try (var input = IntegrationCatalog.class.getResourceAsStream("/design/inherent/skyweavecompat/integrations.json")) {
            if (input == null) throw new IllegalStateException("Integration catalog is missing");
            var bytes = input.readNBytes(MAXIMUM_BYTES + 1);
            if (bytes.length > MAXIMUM_BYTES) throw new IllegalStateException("Integration catalog exceeds its bound");
            return new IntegrationCatalog(new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException failure) { throw new IllegalStateException("Cannot read integration catalog", failure); }
    }

    /** Immutable product metadata, not a user document, configuration source, or resource-pack override. */
    public IntegrationCatalog(String json) {
        var root = JsonParser.parseString(json).getAsJsonObject();
        var declared = new LinkedHashMap<String, Definition>();
        var modNames = new TreeMap<String, String>();
        root.getAsJsonObject("mods").entrySet().forEach(e -> {
            provider(e.getKey());
            var title = e.getValue().getAsString();
            if (title.isBlank() || title.length() > 256) throw new IllegalArgumentException("Invalid mod caption");
            modNames.put(e.getKey(), title);
        });
        names = Map.copyOf(modNames);
        var order = new ArrayList<String>();
        for (var value : root.getAsJsonArray("priority")) {
            String id = value.getAsString(); provider(id);
            if (!names.containsKey(id) || order.contains(id)) throw new IllegalArgumentException("Invalid mod priority");
            order.add(id);
        }
        priority = List.copyOf(order);
        for (var value : root.getAsJsonArray("integrations")) {
            var row = value.getAsJsonObject();
            String key = row.get("feature").getAsString(), primary = row.get("primary").getAsString();
            if (key.isBlank() || key.length() > 256) throw new IllegalArgumentException("Invalid feature identity");
            provider(primary);
            var mods = new TreeSet<String>();
            for (var mod : row.getAsJsonArray("mods")) {
                var id = mod.getAsString(); provider(id);
                if (!names.containsKey(id) || !mods.add(id)) throw new IllegalArgumentException("Invalid integration participant");
            }
            if (!mods.contains(primary)) throw new IllegalArgumentException("Unrelated primary mod");
            var item = new Definition(Host.valueOf(row.get("host").getAsString().toUpperCase(Locale.ROOT)), primary,
                    Set.copyOf(mods), row.get("conditionalPrimary").getAsBoolean());
            if (declared.putIfAbsent(key, item) != null) throw new IllegalArgumentException("Duplicate feature identity");
        }
        if (declared.size() > 512) throw new IllegalArgumentException("Integration catalog exceeds its feature bound");
        var actual = new LinkedHashMap<String, Entry>();
        // Only the actual compiled registry participates. Historical/private declarations add no entries.
        for (var feature : Feature.values()) {
            var item = declared.get(feature.key);
            if (item == null) throw new IllegalArgumentException("Missing integration metadata: " + feature.key);
            actual.put(feature.key, new Entry(feature, item.host(), item.primary(), item.mods(), item.conditionalPrimary()));
        }
        byKey = Map.copyOf(actual);
        entries = List.copyOf(actual.values());
    }

    public List<Entry> entries() { return entries; }
    public Entry entry(String key) {
        var item = byKey.get(key);
        if (item == null) throw new IllegalArgumentException("Unknown integration: " + key);
        return item;
    }
    public String modName(String id) { return names.getOrDefault(id, id); }
    public List<Entry> search(String query, Function<Feature, String> label, Function<String, String> modLabel) {
        var words = Arrays.stream(query.strip().toLowerCase(Locale.ROOT).split("\\s+")).filter(s -> !s.isEmpty()).toList();
        return entries.stream().filter(item -> {
            var text = new StringBuilder(item.feature().key).append(' ').append(label.apply(item.feature()));
            for (var id : item.mods()) text.append(' ').append(id).append(' ').append(modLabel.apply(id));
            var haystack = text.toString().toLowerCase(Locale.ROOT);
            return words.stream().allMatch(haystack::contains);
        }).toList();
    }
    public List<String> mods() {
        return entries.stream().map(Entry::primary).distinct()
                .sorted(Comparator.comparingInt(this::rank).thenComparing(this::modName, String.CASE_INSENSITIVE_ORDER)).toList();
    }
    public List<String> mods(Host host, List<Entry> matching) {
        return matching.stream().filter(e -> e.host() == host).map(Entry::primary).distinct()
                .sorted(Comparator.comparingInt(this::rank).thenComparing(this::modName, String.CASE_INSENSITIVE_ORDER)).toList();
    }
    public List<Entry> features(Host host, String mod, List<Entry> matching) {
        return matching.stream().filter(e -> e.host() == host && e.primary().equals(mod)).toList();
    }
    private int rank(String id) { int at = priority.indexOf(id); return at < 0 ? priority.size() : at; }
    private static void provider(String id) {
        if (!id.matches("[a-z][a-z0-9_]{0,127}")) throw new IllegalArgumentException("Invalid provider identity");
    }
}
