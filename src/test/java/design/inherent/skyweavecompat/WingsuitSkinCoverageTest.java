package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.WingsuitSkinCoverage;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WingsuitSkinCoverageTest {
    @Test void suitCoversOnlyItsFiveOuterClothingPartsAndUnequipReturnsNative() {
        var covered = java.util.EnumSet.of(PlayerModelPart.JACKET, PlayerModelPart.LEFT_SLEEVE,
                PlayerModelPart.RIGHT_SLEEVE, PlayerModelPart.LEFT_PANTS_LEG, PlayerModelPart.RIGHT_PANTS_LEG);
        for (var part : PlayerModelPart.values()) {
            assertEquals(!covered.contains(part), WingsuitSkinCoverage.visible(true, part, true), part.name());
            assertTrue(WingsuitSkinCoverage.visible(true, part, false), part.name());
            assertFalse(WingsuitSkinCoverage.visible(false, part, true), part.name());
            assertFalse(WingsuitSkinCoverage.visible(false, part, false), part.name());
        }
    }
}
