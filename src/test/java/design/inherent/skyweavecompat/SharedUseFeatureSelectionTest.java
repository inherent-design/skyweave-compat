package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SharedUseFeatureSelectionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.SKYBOUND_SHARED_USE, enabled);
        return new FeatureSettings(values);
    }

    @Test void disabledAndMissingProvidersSelectNoHooksOrVersionContract() {
        assertFalse(Feature.SKYBOUND_SHARED_USE.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(Feature.SKYBOUND_SHARED_USE));
        for (boolean client : new boolean[]{false, true}) {
            assertTrue(FeatureSelection.select(only(true), Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(false), Map.of(
                    "grapplemod", "future", "reliable_gliders", "future"), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(
                    only(true), Map.of("grapplemod", "future"), client));
        }
    }

    @Test void nativeInteractionIsCommonButGliderHookIsOptionalAndClientOnly() {
        var mods = new HashMap<>(Map.of("grapplemod", "1.1+1.21.1.neoforge"));
        for (boolean client : new boolean[]{false, true}) {
            var selection = FeatureSelection.select(only(true), mods, client);
            assertTrue(selection.enabled(Feature.SKYBOUND_SHARED_USE));
            var hooks = selection.mixins(client);
            assertTrue(hooks.contains("interaction.SkyboundUsePacketScopeMixin"));
            assertTrue(hooks.contains("interaction.SkyboundUseGameModeMixin"));
            assertTrue(hooks.contains("interaction.SkyboundUseEntityResultMixin"));
            assertEquals(client, hooks.contains("client.SkyboundSharedUseMixin"));
            assertEquals(client, hooks.contains("client.SkyboundGlobalUseMixin"));
            assertEquals(client, hooks.contains("client.SkyboundUseCarriedSlotAccess"));
            assertFalse(hooks.contains("client.SkyboundGliderUseMixin"));
            assertEquals(client ? 6 : 3, hooks.size());
        }
        mods.put("reliable_gliders", "2.1.0+1.21.1");
        assertTrue(FeatureSelection.select(only(true), mods, true).mixins(true).contains("client.SkyboundGliderUseMixin"));
        assertFalse(FeatureSelection.select(only(true), mods, false).mixins(false).stream().anyMatch(s -> s.startsWith("client.")));
        mods.put("reliable_gliders", "future");
        for (boolean client : new boolean[]{false, true})
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(true), mods, client));
    }
}
