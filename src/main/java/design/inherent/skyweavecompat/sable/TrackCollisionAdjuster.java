package design.inherent.skyweavecompat.sable;

import com.bawnorton.mixinsquared.MixinSquaredBootstrap;
import com.bawnorton.mixinsquared.adjuster.MixinAnnotationAdjusterRegistrar;
import com.bawnorton.mixinsquared.adjuster.tools.AdjustableAnnotationNode;
import com.bawnorton.mixinsquared.api.MixinAnnotationAdjuster;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.tree.MethodNode;

/** Sable 2.0.7 split the sweep and step-up paths. Keep both of BnT 3.1.0's original handlers. */
public final class TrackCollisionAdjuster implements MixinAnnotationAdjuster {
    static boolean applies(Map<String, String> versions) {
        return "3.1.0".equals(versions.get("bits_n_tracks")) && "2.0.7".equals(versions.get("sable"));
    }

    public static void register(Map<String, String> versions) {
        if (!applies(versions)) return;
        MixinSquaredBootstrap.init();
        MixinAnnotationAdjusterRegistrar.register(new TrackCollisionAdjuster());
    }

    @Override public AdjustableAnnotationNode adjust(List<String> targets, String mixin, MethodNode method,
                                                      AdjustableAnnotationNode annotation) {
        if (!mixin.equals("dev.qwxon.bitsntracks.mixin.SubLevelEntityCollisionMixin")
                || !targets.contains("dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision")
                || !annotation.desc.equals("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;"))
            return annotation;
        switch (method.name) {
            case "bnt$collideWithPhysicsCogwheel" -> retarget(annotation,
                    List.of("getSubLevelEntityCollisionShape", "hasCollision"),
                    List.of("getSubLevelEntityCollisionShape", "sweep", "shouldStopStepUp"));
            case "bnt$reachDisplacedCogwheels" -> retarget(annotation,
                    List.of("collide"), List.of("collide", "tryStepUp"));
        }
        return annotation;
    }

    private static void retarget(AdjustableAnnotationNode annotation, List<String> before, List<String> after) {
        if (annotation.get("method").filter(before::equals).isEmpty()
                || annotation.get("require").filter(Integer.valueOf(before.size())::equals).isEmpty())
            throw new IllegalStateException("Unexpected Bits 'n' Tracks 3.1.0 collision selectors for Sable 2.0.7");
        annotation.set("method", after);
        annotation.set("require", after.size());
    }
}
