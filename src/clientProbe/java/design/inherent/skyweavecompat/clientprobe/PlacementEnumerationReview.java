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
        var result = new JsonObject(); var rounds = new JsonArray(); result.add("rounds", rounds);
        for (int round = 0; round < 3; round++) {
            try (var pack = (PackResources) resourceClass.getConstructor().newInstance()) {
                var nativeKeys = new Fingerprint(); long begin = System.nanoTime();
                try {
                    pack.listResources(PackType.CLIENT_RESOURCES, "additionalplacements", "models",
                            (id, input) -> nativeKeys.add(id.toString(), input.getClass().getName()));
                } catch (EnumerationLimit limit) { nativeKeys.limited = true; }
                long nativeNanos = System.nanoTime() - begin;
                var alternativeKeys = new Fingerprint(); begin = System.nanoTime();
                try (var allTypes = (Stream<?>) types.invoke(null)) {
                    for (var kind : allTypes.toList()) try (var allEntries = (Stream<?>) created.invoke(kind)) {
                        for (var entry : allEntries.toList()) {
                            var id = (ResourceLocation) newId.invoke(entry); var block = (Block) newBlock.invoke(entry);
                            for (var state : block.getStateDefinition().getPossibleStates()) {
                                var path = new StringBuilder("additionalplacements:models/block/").append(id.getPath()).append('/');
                                for (var property : state.getProperties()) path.append(name(state, property)).append('/');
                                path.append("model.json");
                                var input = supplier.invoke(pack, block, state);
                                alternativeKeys.add(path.toString(), input.getClass().getName());
                            }
                        }
                    }
                } catch (EnumerationLimit limit) { alternativeKeys.limited = true; }
                long alternativeNanos = System.nanoTime() - begin;
                var row = new JsonObject(); row.addProperty("nativeKeys", nativeKeys.count);
                row.addProperty("alternativeKeys", alternativeKeys.count);
                row.addProperty("nativePrefixOnly", nativeKeys.limited);
                row.addProperty("alternativePrefixOnly", alternativeKeys.limited);
                row.addProperty("nativeSha256", nativeKeys.finish()); row.addProperty("alternativeSha256", alternativeKeys.finish());
                row.addProperty("nativeNanos", nativeNanos); row.addProperty("alternativeNanos", alternativeNanos);
                rounds.add(row);
            }
        }
        result.addProperty("scope", "At most 250000 keys per diagnostic walk; partial prefixes are explicit. Reflection and digest overhead included, not launch throughput or full JSON equivalence");
        return result;
    }

    private static <T extends Comparable<T>> String name(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static final class Fingerprint {
        private final MessageDigest digest;
        private int count;
        private boolean limited;
        Fingerprint() throws Exception { digest = MessageDigest.getInstance("SHA-256"); }
        void add(String path, String supplier) {
            if (count == 250000) throw new EnumerationLimit();
            count++;
            digest.update((path + "\0" + supplier + "\n").getBytes(StandardCharsets.UTF_8));
        }
        String finish() { return HexFormat.of().formatHex(digest.digest()); }
    }
    private static final class EnumerationLimit extends RuntimeException {}
}
