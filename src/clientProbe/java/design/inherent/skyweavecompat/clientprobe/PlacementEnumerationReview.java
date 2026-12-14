package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** Compare AP's emitted order with a streaming native-state walk, without keeping a model catalogue. */
final class PlacementEnumerationReview {
    private PlacementEnumerationReview() {}

    static JsonObject compare() throws Exception {
        var resourceClass = Class.forName("com.firemerald.additionalplacements.client.resources.APDynamicResources");
        var entries = Class.forName("com.firemerald.additionalplacements.generation.CreatedBlockEntry");
        var type = Class.forName("com.firemerald.additionalplacements.generation.GenerationType");
        var registration = Class.forName("com.firemerald.additionalplacements.generation.Registration");
        var newId = entries.getMethod("newId"); var newBlock = entries.getMethod("newBlock");
        var created = type.getMethod("created"); var types = registration.getMethod("types");
        var supplier = java.util.Arrays.stream(resourceClass.getDeclaredMethods())
                .filter(method -> method.getName().equals("getBlockModelSupplier")).findFirst().orElseThrow();
        supplier.setAccessible(true);
        var originalWalker = resourceClass.getDeclaredMethod("parseBlockstates", BlockState.class,
                java.util.List.class, int.class, String.class, java.util.function.BiConsumer.class);
        originalWalker.setAccessible(true);
        var result = new JsonObject(); var rounds = new JsonArray(); result.add("rounds", rounds);
        result.addProperty("streamingAdapterPresent", java.util.Arrays.stream(resourceClass.getDeclaredMethods())
                .anyMatch(method -> method.getName().contains("skyweave$reuseNativeStates")));
        long expectedKeys = 0;
        try (var allTypes = (Stream<?>) types.invoke(null)) {
            for (var kind : allTypes.toList()) try (var allEntries = (Stream<?>) created.invoke(kind)) {
                for (var entry : allEntries.toList()) expectedKeys += ((Block)newBlock.invoke(entry)).getStateDefinition().getPossibleStates().size();
            }
        }
        int limit = (int)Math.min(expectedKeys + 1, 4000000L);
        result.addProperty("expectedKeysFromNativeStates", expectedKeys);
        result.addProperty("diagnosticKeyLimit", limit);
        for (int round = 0; round < 3; round++) {
            try (var pack = (PackResources) resourceClass.getConstructor().newInstance()) {
                var nativeKeys = new Fingerprint(limit); long begin = System.nanoTime();
                try {
                    pack.listResources(PackType.CLIENT_RESOURCES, "additionalplacements", "models",
                            (id, input) -> nativeKeys.add(id.toString(), input));
                } catch (EnumerationLimit boundReached) { nativeKeys.limited = true; }
                long nativeNanos = System.nanoTime() - begin;
                var alternativeKeys = new Fingerprint(limit); begin = System.nanoTime();
                try (var allTypes = (Stream<?>) types.invoke(null)) {
                    for (var kind : allTypes.toList()) try (var allEntries = (Stream<?>) created.invoke(kind)) {
                        for (var entry : allEntries.toList()) {
                            var id = (ResourceLocation) newId.invoke(entry); var block = (Block) newBlock.invoke(entry);
                            for (var state : block.getStateDefinition().getPossibleStates()) {
                                var path = new StringBuilder("models/block/").append(id.getPath()).append('/');
                                for (var property : state.getProperties()) path.append(name(state, property)).append('/');
                                path.append("model.json");
                                var input = supplier.invoke(pack, block, state);
                                alternativeKeys.add(ResourceLocation.fromNamespaceAndPath("additionalplacements", path.toString()).toString(), input);
                            }
                        }
                    }
                } catch (EnumerationLimit boundReached) { alternativeKeys.limited = true; }
                long alternativeNanos = System.nanoTime() - begin;
                var referenceKeys = new Fingerprint(limit); begin = System.nanoTime();
                try (var allTypes = (Stream<?>) types.invoke(null)) {
                    for (var kind : allTypes.toList()) try (var allEntries = (Stream<?>) created.invoke(kind)) {
                        for (var entry : allEntries.toList()) {
                            var id = (ResourceLocation)newId.invoke(entry); var block = (Block)newBlock.invoke(entry);
                            var state = block.defaultBlockState();
                            var properties = new java.util.ArrayList<>(state.getProperties());
                            String prefix = "models/block/" + id.getPath() + "/";
                            java.util.function.BiConsumer<String, BlockState> output = (path, generated) -> {
                                try { referenceKeys.add(ResourceLocation.fromNamespaceAndPath("additionalplacements", path + ".json").toString(), supplier.invoke(pack, block, generated)); }
                                catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
                            };
                            if (properties.isEmpty()) originalWalker.invoke(pack, state, properties, 1, prefix, output);
                            else originalBody(originalWalker, pack, state, properties, properties.getFirst(), prefix, output);
                        }
                    }
                } catch (EnumerationLimit boundReached) { referenceKeys.limited = true; }
                long referenceNanos = System.nanoTime() - begin;
                var row = new JsonObject(); row.addProperty("nativeKeys", nativeKeys.count);
                row.addProperty("alternativeKeys", alternativeKeys.count);
                row.addProperty("nativePrefixOnly", nativeKeys.limited);
                row.addProperty("alternativePrefixOnly", alternativeKeys.limited);
                row.addProperty("nativeAdapterObservedInCallback", nativeKeys.adapterObserved);
                row.addProperty("referenceKeys", referenceKeys.count);
                row.addProperty("referencePrefixOnly", referenceKeys.limited);
                row.addProperty("referenceAdapterObservedInCallback", referenceKeys.adapterObserved);
                row.addProperty("referenceSha256", referenceKeys.finish());
                row.addProperty("referenceSampledJsonSha256", referenceKeys.finishJson());
                row.addProperty("nativeSha256", nativeKeys.finish()); row.addProperty("alternativeSha256", alternativeKeys.finish());
                row.addProperty("nativeSampledJsonSha256", nativeKeys.finishJson());
                row.addProperty("alternativeSampledJsonSha256", alternativeKeys.finishJson());
                row.addProperty("nativeNanos", nativeNanos); row.addProperty("alternativeNanos", alternativeNanos);
                row.addProperty("referenceNanos", referenceNanos);
                rounds.add(row);
            }
        }
        result.addProperty("scope", "Bound derived from actual native state counts, capped at 4000000 keys; partial prefixes explicit. Ordered keys/supplier classes and every 50000th JSON sampled; reflection/digest overhead included, not launch throughput");
        return result;
    }

    /** Enter AP's unchanged recursive body below index zero, where the adapter deliberately yields. */
    private static <T extends Comparable<T>> void originalBody(java.lang.reflect.Method walker, Object pack,
            BlockState state, java.util.List<Property<?>> properties, Property<T> first, String prefix,
            java.util.function.BiConsumer<String, BlockState> output) throws ReflectiveOperationException {
        for (var value : first.getAllValues().toList())
            walker.invoke(pack, state.setValue(first, value.value()), properties, 1,
                    prefix + first.getName(value.value()) + "/", output);
    }

    private static <T extends Comparable<T>> String name(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static final class Fingerprint {
        private final MessageDigest digest;
        private final MessageDigest jsonDigest;
        private final int limit;
        private int count;
        private boolean limited;
        private boolean adapterObserved;
        Fingerprint(int limit) throws Exception { this.limit = limit; digest = MessageDigest.getInstance("SHA-256"); jsonDigest = MessageDigest.getInstance("SHA-256"); }
        void add(String path, Object supplier) {
            if (count == limit) throw new EnumerationLimit();
            count++;
            if (count == 1) adapterObserved = StackWalker.getInstance().walk(frames -> frames
                    .anyMatch(frame -> frame.getMethodName().contains("skyweave$reuseNativeStates")));
            digest.update((path + "\0" + supplier.getClass().getName() + "\n").getBytes(StandardCharsets.UTF_8));
            if (count == 1 || count % 50000 == 0) {
                try (var input = (java.io.InputStream)((net.minecraft.server.packs.resources.IoSupplier<?>)supplier).get()) {
                    byte[] bytes = input.readNBytes(65537);
                    if (bytes.length > 65536) throw new IllegalStateException("AP diagnostic JSON exceeds 64 KiB: " + path);
                    jsonDigest.update((path + "\0").getBytes(StandardCharsets.UTF_8)); jsonDigest.update(bytes);
                } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
            }
        }
        String finish() { return HexFormat.of().formatHex(digest.digest()); }
        String finishJson() { return HexFormat.of().formatHex(jsonDigest.digest()); }
    }
    private static final class EnumerationLimit extends RuntimeException {}
}
