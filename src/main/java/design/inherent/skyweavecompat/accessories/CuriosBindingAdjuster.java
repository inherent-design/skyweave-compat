package design.inherent.skyweavecompat.accessories;

import com.bawnorton.mixinsquared.MixinSquaredBootstrap;
import com.bawnorton.mixinsquared.adjuster.MixinAnnotationAdjusterRegistrar;
import com.bawnorton.mixinsquared.adjuster.tools.AdjustableAnnotationNode;
import com.bawnorton.mixinsquared.api.MixinAnnotationAdjuster;
import java.util.List;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;

/** Captures Curios 9.6.1's resolved entity builders after entity tags become available. */
public final class CuriosBindingAdjuster implements MixinAnnotationAdjuster {
    public static void register() {
        MixinSquaredBootstrap.init();
        MixinAnnotationAdjusterRegistrar.register(new CuriosBindingAdjuster());
    }

    @Override
    public AdjustableAnnotationNode adjust(List<String> targets, String mixin, MethodNode method, AdjustableAnnotationNode annotation) {
        if (!mixin.equals("io.wispforest.accessories_compat.curios.mixin.CuriosEntityManagerMixin")
                || !targets.contains("top.theillusivec4.curios.common.data.CuriosEntityManager")
                || !method.name.equals("test")
                || !method.desc.equals("(Ljava/util/Map;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)Ljava/util/Set;")
                || !annotation.desc.equals("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;"))
            return annotation;
        var previous = List.of("apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V");
        if (!annotation.get("method").filter(previous::equals).isPresent())
            throw new IllegalStateException("Changed Accessories Curios capture selector");
        var sites = annotation.<List<AnnotationNode>>get("at").orElseThrow();
        if (sites.size() != 1) throw new IllegalStateException("Changed Accessories Curios capture sites");
        var site = AdjustableAnnotationNode.fromNode(sites.getFirst());
        if (!site.get("value").filter("INVOKE"::equals).isPresent()
                || !site.get("target").filter("Ljava/util/Map;entrySet()Ljava/util/Set;"::equals).isPresent()
                || !site.get("ordinal").filter(Integer.valueOf(2)::equals).isPresent())
            throw new IllegalStateException("Changed Accessories Curios capture operation");
        // The new method visits tagged builders first, then the resolved entity builders.
        site.set("ordinal", 1);
        annotation.set("at", List.of(site));
        annotation.set("method", List.of("buildEntitySlotsWithTags(Lnet/minecraft/core/Registry;)V"));
        return annotation;
    }
}
