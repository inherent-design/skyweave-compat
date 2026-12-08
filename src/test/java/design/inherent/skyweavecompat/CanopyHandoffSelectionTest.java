/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CanopyHandoffSelectionTest {
    private static final Feature FEATURE = Feature.SKYBOUND_CANOPY_HANDOFF;
    private static FeatureSettings settings(boolean on) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(FEATURE, on);
        return new FeatureSettings(values);
    }
    @Test void absenceAndOffDoNotResolveOrConstrainForeignPhysics() {
        assertTrue(FEATURE.defaultEnabled);
        assertFalse(FeatureSelection.clientOnly(FEATURE));
        assertNull(FeatureSelection.prerequisite(FEATURE));
        for (boolean client : new boolean[]{true, false}) {
            assertTrue(FeatureSelection.select(settings(false), Map.of("grapplemod", "future", "parachutist", "future"), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(settings(true), Map.of(), client).mixins(client).isEmpty());
            assertFalse(FeatureSelection.select(settings(true), Map.of("grapplemod", "1.1+1.21.1.neoforge"), client).enabled(FEATURE));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings(true),
                    Map.of("grapplemod", "future", "parachutist", "1.1.0"), client));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings(true),
                    Map.of("grapplemod", "1.1+1.21.1.neoforge", "parachutist", "future"), client));
        }
    }
    @Test void exactPairKeepsClientControllerHookOffDedicatedServer() {
        var mods = Map.of("grapplemod", "1.1+1.21.1.neoforge", "parachutist", "1.1.0");
        var server = FeatureSelection.select(settings(true), mods, false);
        assertTrue(server.enabled(FEATURE));
        assertEquals(java.util.List.of("interaction.SkyboundCanopyMovementMixin"), server.mixins(false));
        var client = FeatureSelection.select(settings(true), mods, true);
        assertEquals(java.util.List.of("interaction.SkyboundCanopyMovementMixin", "client.SkyboundCanopyHandoffMixin"), client.mixins(true));
    }
}
