package design.inherent.skyweavecompat.rendering;

import com.bawnorton.mixinsquared.MixinSquaredBootstrap;
import com.bawnorton.mixinsquared.adjuster.MixinAnnotationAdjusterRegistrar;
import com.bawnorton.mixinsquared.adjuster.tools.AdjustableAnnotationNode;
import com.bawnorton.mixinsquared.api.MixinAnnotationAdjuster;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Port only released Veil's native fluid-normal injection to Sodium's prefixed API. */
public final class VeilFluidNormalsAdjuster implements MixinAnnotationAdjuster {
    private static final String QUAD = "net/caffeinemc/mods/sodium/client/model/quad/ModelQuadView";

    public static void register() {
        MixinSquaredBootstrap.init();
        MixinAnnotationAdjusterRegistrar.register(new VeilFluidNormalsAdjuster());
    }

    @Override public AdjustableAnnotationNode adjust(List<String> targets, String mixin, MethodNode method, AdjustableAnnotationNode annotation) {
        if (!mixin.equals("foundry.veil.forge.mixin.compat.sodium.DefaultFluidRendererMixin")
                || !targets.contains("net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer")
                || !method.name.equals("bufferNormal")
                || !method.desc.equals("(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/model/quad/ModelQuadView;Lnet/caffeinemc/mods/sodium/client/model/quad/properties/ModelQuadFacing;ZLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;I)V")
                || !annotation.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")) return annotation;
        if (!annotation.get("method").filter(List.of("writeQuad")::equals).isPresent()) throw changed("native renderer selector changed");
        var sites = annotation.<List<AnnotationNode>>get("at").orElseThrow();
        if (sites.size() != 1) throw changed("expected one injection site");
        var site = AdjustableAnnotationNode.fromNode(sites.getFirst());
        if (!site.get("value").filter("INVOKE"::equals).isPresent()
                || !site.get("target").filter(("L" + QUAD + ";getTexV(I)F")::equals).isPresent())
            throw changed("native texture-coordinate injection site changed");
        var calls = new java.util.ArrayList<MethodInsnNode>();
        for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.equals(QUAD)
                    && call.name.equals("getFaceNormal") && call.desc.equals("()I")) {
                if (call.getOpcode() != Opcodes.INVOKEINTERFACE || !call.itf) throw changed("native normal invocation changed");
                calls.add(call);
            }
        }
        if (calls.size() != 1) throw changed("expected one native normal lookup");
        // Validate both boundaries first. Keep Veil's vertex selection, normal and writer intact.
        site.set("target", "L" + QUAD + ";sodium$getTexV(I)F");
        annotation.set("at", List.of(site));
        calls.getFirst().name = "sodium$getFaceNormal";
        return annotation;
    }

    private static IllegalStateException changed(String detail) {
        return new IllegalStateException("Veil 4.4.0 / Sodium 0.8.14-beta.3 fluid normal boundary changed: " + detail
                + ". Review the adapter or disable veil.sodium_fluid_normals in config/skyweave/skyweave_compat-features.properties.");
    }
}
