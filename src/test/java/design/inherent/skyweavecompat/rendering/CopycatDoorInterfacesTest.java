package design.inherent.skyweavecompat.rendering;

import design.inherent.skyweavecompat.client.CopycatDoorInterfaces;
import design.inherent.skyweavecompat.client.GlassMesh;
import design.inherent.skyweavecompat.client.GlassSurfaceContacts;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CopycatDoorInterfacesTest {
    private static GlassMesh.Face face(Direction side, float y, float width) {
        int[] vertices = new int[32]; float[][] points = {{0, 0}, {width, 0}, {width, .1875f}, {0, .1875f}};
        for (int i = 0; i < 4; i++) {
            vertices[i * 8] = Float.floatToIntBits(points[i][0]);
            vertices[i * 8 + 1] = Float.floatToIntBits(y);
            vertices[i * 8 + 2] = Float.floatToIntBits(points[i][1]);
        }
        return new GlassMesh.Face(new BakedQuad(vertices, -1, side, null, true), null,
                new GlassMesh.Owner("copycats", "material", null, null), true);
    }
    private static GlassSurfaceContacts contacts(GlassMesh.Face opposite, long generation, String provider) {
        return new GlassSurfaceContacts(java.util.stream.IntStream.range(0, 6).mapToObj(i -> List.<SurfaceRegions.Rect>of()).toList(),
                List.of(new GlassSurfaceContacts.Contact(GlassSurfaceContacts.polygon(opposite.quad()),
                        new GlassMesh.Owner(provider, "material", null, null))), generation);
    }
    @Test void removesOnlyFullyCoveredOriginalBoundaryCapsOnBothHalves() {
        for (var side : List.of(Direction.UP, Direction.DOWN)) {
            float y = side == Direction.UP ? 1 : 0;
            var cap = face(side, y, 1); var edge = face(side, .5f, 1);
            var out = CopycatDoorInterfaces.removeCoveredCaps(List.of(cap, edge),
                    new CopycatDoorInterfaces.Snapshot(side, null, 3), contacts(face(side.getOpposite(), y, 1), 3, "copycats"));
            assertEquals(List.of(edge), out);
        }
    }
    @Test void preservesIntentionalSeamMissingPairStaleContactAndPartialCoverage() {
        var cap = face(Direction.UP, 1, 1); var input = List.of(cap);
        var pair = new CopycatDoorInterfaces.Snapshot(Direction.UP, null, 3);
        var full = contacts(face(Direction.DOWN, 1, 1), 3, "copycats");
        assertSame(input, CopycatDoorInterfaces.removeCoveredCaps(input, null, full));
        assertSame(input, CopycatDoorInterfaces.removeCoveredCaps(input, pair, null));
        assertSame(input, CopycatDoorInterfaces.removeCoveredCaps(input, pair, contacts(face(Direction.DOWN, 1, 1), 2, "copycats")));
        assertSame(input, CopycatDoorInterfaces.removeCoveredCaps(input, pair, contacts(face(Direction.DOWN, 1, .5f), 3, "copycats")));
        assertSame(input, CopycatDoorInterfaces.removeCoveredCaps(input, pair, contacts(face(Direction.DOWN, 1, 1), 3, "foreign")));
    }
    @Test void preservesOppositeDirectionAndNonboundaryGeometry() {
        var cap = face(Direction.DOWN, 1, 1); var input = List.of(cap);
        assertSame(input, CopycatDoorInterfaces.removeCoveredCaps(input,
                new CopycatDoorInterfaces.Snapshot(Direction.UP, null, 3), contacts(face(Direction.UP, 1, 1), 3, "copycats")));
    }
    @Test void nativeDerivedModelDataCanClearAFormerPairAdmission() {
        var old = net.neoforged.neoforge.client.model.data.ModelData.builder()
                .with(CopycatDoorInterfaces.PROPERTY, new CopycatDoorInterfaces.Snapshot(Direction.UP, null, 3)).build();
        var current = old.derive().with(CopycatDoorInterfaces.PROPERTY, null).build();
        assertNull(current.get(CopycatDoorInterfaces.PROPERTY));
        assertNotNull(old.get(CopycatDoorInterfaces.PROPERTY));
    }
}
