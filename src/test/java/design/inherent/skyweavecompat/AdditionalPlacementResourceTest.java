package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import static org.junit.jupiter.api.Assertions.*;

class AdditionalPlacementResourceTest {
    private FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.ADDITIONAL_PLACEMENT_RESOURCES, enabled);
        return new FeatureSettings(values);
    }

    @Test void onlyTheReviewedClientContractSelectsThisOptionalHook() {
        var feature = Feature.ADDITIONAL_PLACEMENT_RESOURCES;
        var providers = FeatureSelection.dependencies(feature);
        assertTrue(feature.defaultEnabled);
        assertEquals(List.of("client.AdditionalPlacementResourcesMixin"),
                FeatureSelection.select(only(true), providers, true).mixins(true));
        assertTrue(FeatureSelection.select(only(true), providers, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(false), providers, true).mixins(true).isEmpty());
        for (var provider : providers.keySet()) {
            var missing = new HashMap<>(providers); missing.remove(provider);
            assertTrue(FeatureSelection.select(only(true), missing, true).mixins(true).isEmpty());
            var changed = new HashMap<>(providers); changed.put(provider, "future");
            AdmissionAssertions.assertUnavailable(() -> FeatureSelection.select(only(true), changed, true));
            assertTrue(FeatureSelection.select(only(false), changed, true).mixins(true).isEmpty());
        }
    }

    @Test void actualApTargetStillOwnsOnePrivateRecursivePropertyWalkerAndBothCallers() throws Exception {
        var node = new ClassNode();
        try (var input = getClass().getResourceAsStream("/com/firemerald/additionalplacements/client/resources/APDynamicResources.class")) {
            assertNotNull(input); new ClassReader(input).accept(node, 0);
        }
        var targets = node.methods.stream().filter(method -> method.name.equals("parseBlockstates")).toList();
        assertEquals(1, targets.size()); var target = targets.getFirst();
        assertTrue((target.access & Opcodes.ACC_PRIVATE) != 0);
        assertEquals("(Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/List;ILjava/lang/String;Ljava/util/function/BiConsumer;)V", target.desc);
        int calls = 0, valueEnumerations = 0;
        for (var method : node.methods) for (var instruction : method.instructions)
            if (instruction instanceof MethodInsnNode call) {
                if (call.owner.equals(node.name) && call.name.equals("parseBlockstates")) {
                    assertTrue(method.name.startsWith("lambda$listResources$") || method.name.startsWith("lambda$parseBlockstates$")); calls++;
                }
                if (method == target && call.owner.equals("net/minecraft/world/level/block/state/properties/Property")
                        && call.name.equals("getAllValues")) valueEnumerations++;
            }
        assertEquals(2, calls); assertEquals(1, valueEnumerations);
    }
}
