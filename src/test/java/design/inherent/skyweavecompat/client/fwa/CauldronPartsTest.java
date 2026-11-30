package design.inherent.skyweavecompat.client.fwa;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class CauldronPartsTest {
    private static BakedQuad quad(int marker) {
        int[] vertices = new int[32];
        vertices[0] = marker;
        return new BakedQuad(vertices, -1, Direction.UP, null, true);
    }

    @Test void retainsExactNativeQuadsAndDoesNotMutateVertices() {
        var vessel = quad(17);
        var surface = quad(23);
        int[] before = surface.getVertices().clone();
        var parts = CauldronParts.split(List.of(vessel, surface), List.of(vessel)).orElseThrow();
        assertSame(vessel, parts.vessel().getFirst());
        assertSame(surface, parts.surface().getFirst());
        assertArrayEquals(before, surface.getVertices());
    }

    @Test void snapshotsListMembershipAndRejectsCallerMutation() {
        var vessel = quad(1);
        var surface = quad(2);
        var resolved = new ArrayList<>(List.of(vessel, surface));
        var prefix = new ArrayList<>(List.of(vessel));
        var parts = CauldronParts.split(resolved, prefix).orElseThrow();
        resolved.clear();
        prefix.clear();
        assertEquals(List.of(vessel), parts.vessel());
        assertEquals(List.of(surface), parts.surface());
        assertThrows(UnsupportedOperationException.class, () -> parts.surface().clear());
    }

    @Test void refusesEqualLookingForeignVesselIdentity() {
        var nativeVessel = quad(7);
        var differentVessel = quad(7);
        assertTrue(CauldronParts.split(List.of(nativeVessel, quad(9)), List.of(differentVessel)).isEmpty());
    }

    @Test void refusesReorderedOrNonprefixVesselInsteadOfSetSubtraction() {
        var first = quad(1);
        var second = quad(2);
        var surface = quad(3);
        assertTrue(CauldronParts.split(List.of(second, first, surface), List.of(first, second)).isEmpty());
        assertTrue(CauldronParts.split(List.of(surface, first), List.of(first)).isEmpty());
    }

    @Test void refusesIncompleteOrNullQueryResults() {
        var vessel = quad(1);
        assertTrue(CauldronParts.split(List.of(), List.of(vessel)).isEmpty());
        assertTrue(CauldronParts.split(null, List.of(vessel)).isEmpty());
        assertTrue(CauldronParts.split(List.of(vessel), null).isEmpty());
        assertTrue(CauldronParts.split(Arrays.asList(vessel, null), List.of(vessel)).isEmpty());
        assertTrue(CauldronParts.split(List.of(vessel), Arrays.asList((BakedQuad) null)).isEmpty());
    }

    @Test void retainsSurfaceOnlyRenderLayer() {
        var surface = quad(3);
        var parts = CauldronParts.split(List.of(surface), List.of()).orElseThrow();
        assertTrue(parts.vessel().isEmpty());
        assertSame(surface, parts.surface().getFirst());
    }

    @Test void preservesEmptyFluidAndEmptyLayer() {
        var vessel = quad(4);
        var solid = CauldronParts.split(List.of(vessel), List.of(vessel)).orElseThrow();
        assertTrue(solid.surface().isEmpty());
        var empty = CauldronParts.split(List.of(), List.of()).orElseThrow();
        assertTrue(empty.vessel().isEmpty());
        assertTrue(empty.surface().isEmpty());
    }
}
