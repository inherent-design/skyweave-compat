package design.inherent.skyweavecompat.sable;

import com.bawnorton.mixinsquared.adjuster.tools.AdjustableAnnotationNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import static org.junit.jupiter.api.Assertions.*;

class TrackCollisionAdjusterTest {
    @Test void exactPairOnly() {
        assertTrue(TrackCollisionAdjuster.applies(Map.of("bits_n_tracks", "3.1.0", "sable", "2.0.7")));
        assertFalse(TrackCollisionAdjuster.applies(Map.of("bits_n_tracks", "3.1.0", "sable", "2.0.6")));
        assertFalse(TrackCollisionAdjuster.applies(Map.of("bits_n_tracks", "3.2.0-alpha.73", "sable", "2.0.7")));
        assertFalse(TrackCollisionAdjuster.applies(Map.of("sable", "2.0.7")));
    }

    @Test void requireAllSplitPaths() {
        check("bnt$collideWithPhysicsCogwheel", List.of("getSubLevelEntityCollisionShape", "hasCollision"),
                List.of("getSubLevelEntityCollisionShape", "sweep", "shouldStopStepUp"));
        check("bnt$reachDisplacedCogwheels", List.of("collide"), List.of("collide", "tryStepUp"));
    }

    private void check(String handler, List<String> old, List<String> expected) {
        var targets = List.of("dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision");
        String mixin = "dev.qwxon.bitsntracks.mixin.SubLevelEntityCollisionMixin";
        var method = new MethodNode();
        method.name = handler;
        var raw = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
        raw.visit("method", old);
        raw.visit("require", old.size());
        var annotation = AdjustableAnnotationNode.fromNode(raw);
        var adjuster = new TrackCollisionAdjuster();
        adjuster.adjust(targets, "unrelated.Mixin", method, annotation);
        assertEquals(old, annotation.get("method").orElseThrow());
        adjuster.adjust(targets, mixin, method, annotation);
        assertEquals(expected, annotation.get("method").orElseThrow());
        assertEquals((Object) expected.size(), annotation.get("require").orElseThrow());
        assertThrows(IllegalStateException.class, () -> adjuster.adjust(targets, mixin, method, annotation));
    }
}
