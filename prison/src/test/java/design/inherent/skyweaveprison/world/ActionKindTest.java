/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static design.inherent.skyweaveprison.world.ActionKind.*;
import static design.inherent.skyweaveprison.world.ActionKind.Change.ANVIL_WEAR;
import static design.inherent.skyweaveprison.world.ActionKind.Change.CRAFT_USE;
import static design.inherent.skyweaveprison.world.ActionKind.Change.REPLACEMENT;
import static org.junit.jupiter.api.Assertions.*;

class ActionKindTest {
    @Test void stationAndPanelAuthorityStaySeparate() {
        for (var kind:values()) {
            assertEquals(Set.of(CRAFT,WORKBENCH,LOOM,SMITH,FURNACE,ANVIL,CHIPPED,DAMAGED,BARREL,LOOTR,CHEST,PERSONAL_CHEST,POT,PERSONAL_POT,SHULKER,PERSONAL_SHULKER).contains(kind),kind.menu());
            for (var cause:Change.values()) {
                assertFalse(kind.retains(NONE,cause));
                assertFalse(NONE.retains(kind,cause));
            }
            assertEquals(kind==PANEL,PANEL.matchesPlan(kind));
        }
    }

    @Test void onlyForwardNativeTransitionsCanSurviveReplacement() {
        for (var initial:values()) for (var next:values()) {
            if (initial==next) continue;
            var conversion=initial==BARREL && next==LOOTR || initial==CHEST && next==PERSONAL_CHEST || initial==POT && next==PERSONAL_POT || initial==SHULKER && next==PERSONAL_SHULKER;
            var wear=initial==ANVIL && next==CHIPPED || initial==CHIPPED && next==DAMAGED;
            var workbench=initial==CRAFT && next==WORKBENCH;
            assertEquals(conversion,initial.retains(next,REPLACEMENT));
            assertEquals(conversion || wear,initial.retains(next,ANVIL_WEAR));
            assertEquals(conversion || workbench,initial.retains(next,CRAFT_USE));
            assertEquals(conversion || workbench || initial==ANVIL && (next==CHIPPED || next==DAMAGED),
                    initial.matchesPlan(next));
        }
    }

    @Test void onlyAnUnbrokenNativeConversionInheritsTheTableClaim() {
        assertTrue(CRAFT.retains(WORKBENCH,CRAFT_USE));
        assertTrue(CRAFT.matchesPlan(WORKBENCH));
        for (var cause:Change.values()) {
            assertFalse(WORKBENCH.retains(CRAFT,cause));
            assertFalse(WORKBENCH.retains(WORKBENCH,cause));
            assertFalse(CRAFT.retains(NONE,cause));
            assertFalse(NONE.retains(WORKBENCH,cause));
        }
    }

    @Test void originalCanWearTwiceButCannotBeRepairedOrReplacedInPlace() {
        assertTrue(ANVIL.retains(CHIPPED,ANVIL_WEAR) && CHIPPED.retains(DAMAGED,ANVIL_WEAR));
        assertTrue(ANVIL.matchesPlan(DAMAGED));
        assertFalse(ANVIL.retains(DAMAGED,ANVIL_WEAR));
        assertFalse(DAMAGED.retains(ANVIL,ANVIL_WEAR));
        assertFalse(CHIPPED.retains(DAMAGED,REPLACEMENT));
        assertFalse(LOOTR.retains(BARREL,REPLACEMENT));
    }
}
