package design.inherent.skyweavecompat.client.fwa;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class CauldronSnapshotTest {
    private static CauldronSnapshot frame(int tint, int vertex, long revision) {
        int[] vertices = new int[32]; vertices[0] = vertex;
        var quad = new BakedQuad(vertices, 1, Direction.UP, null, true);
        return new CauldronSnapshot(null, .5625, revision, List.of(
                new CauldronSnapshot.Layer(null, List.of(), List.of(new CauldronSnapshot.Quad(quad, tint)))));
    }
    @Test void repeatedNativeNotificationsWithRegeneratedEqualQuadsMatch() {
        var first = frame(0x123456, 7, 2);
        var repeated = frame(0x123456, 7, 2);
        assertTrue(first.samePresentation(repeated));
    }
    @Test void changedFluidTintGeometryAndResourceEpochCannotBeDeduplicated() {
        var original = frame(0x123456, 7, 2);
        assertFalse(original.samePresentation(frame(0x123457, 7, 2)));
        assertFalse(original.samePresentation(frame(0x123456, 8, 2)));
        assertFalse(original.samePresentation(frame(0x123456, 7, 3)));
        assertFalse(original.samePresentation(null));
    }
}
