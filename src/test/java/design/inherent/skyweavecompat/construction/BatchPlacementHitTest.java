package design.inherent.skyweavecompat.construction;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class BatchPlacementHitTest {
    @Test void translationKeepsTheSameLocalHitAcrossPlanesAndVolumes() {
        for (var first : new BlockPos[] {new BlockPos(0, 64, 0), new BlockPos(-16, -1, -16), new BlockPos(16, 64, -1)}) {
            var hit = new Vec3(first.getX() + .25, first.getY() + 1, first.getZ() + .75);
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                var target = first.offset(x, y, z);
                assertEquals(new Vec3(.25, 1, .75), BatchPlacementHit.translate(hit, first, target).subtract(Vec3.atLowerCornerOf(target)));
            }
        }
    }

    @Test void exactOppositeFaceBoundariesAreNotFoldedOntoEachOther() {
        var first = new BlockPos(-1, 63, -1);
        var target = new BlockPos(2, 80, 2);
        assertEquals(new Vec3(2, 80, 2), BatchPlacementHit.translate(new Vec3(-1, 63, -1), first, target));
        assertEquals(new Vec3(3, 81, 3), BatchPlacementHit.translate(new Vec3(0, 64, 0), first, target));
    }

    @Test void translationDoesNotRoundOrClampAnIntentionalEdgeHit() {
        var first = new BlockPos(-8, 20, 3);
        var hit = new Vec3(-8.125, 20.5, 4);
        assertEquals(hit, BatchPlacementHit.translate(hit, first, first));
        assertEquals(new Vec3(91.875, 21.5, -5), BatchPlacementHit.translate(hit, first, new BlockPos(92, 21, -6)));
    }

    @Test void targetDeltaDoesNotOverflowAnInteger() {
        var translated = BatchPlacementHit.translate(Vec3.ZERO,
                new BlockPos(Integer.MIN_VALUE, 0, 0), new BlockPos(Integer.MAX_VALUE, 0, 0));
        assertEquals(4294967295d, translated.x);
    }
}
