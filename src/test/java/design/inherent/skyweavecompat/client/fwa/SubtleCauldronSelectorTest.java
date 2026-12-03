package design.inherent.skyweavecompat.client.fwa;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.injection.selectors.*;

class SubtleCauldronSelectorTest {
    private static final String DESC="(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/cauldron/CauldronInteraction;)V";
    @Test void dripCallbackRequiresItsExactClassDescriptorAndMergedOrigin() {
        var selector = SubtleCauldronSelector.parse("drip", null);
        var owner = new ClassNode(); owner.name = "net/minecraft/client/particle/DripParticle";
        var method = new MethodNode(2, "handler$generated$subtle_effects$tick",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        var annotation = new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");
        annotation.visit("mixin", "einstein.subtle_effects.mixin.client.particle.DripParticleMixin");
        method.visibleAnnotations = new java.util.ArrayList<>(java.util.List.of(annotation));
        assertEquals(MatchResult.EXACT_MATCH, selector.match(ElementNode.of(owner, method)));
        owner.name = "foreign/DripParticle";
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        owner.name = "net/minecraft/client/particle/DripParticle";
        method.desc = "()V";
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        method.desc = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
        method.name = "handler$generated$subtle_effects$other";
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        method.name = "handler$generated$subtle_effects$tick";
        annotation.values.set(1, "foreign.mixin.DripParticleMixin");
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        assertEquals(1, selector.getMinMatchCount()); assertEquals(1, selector.getMaxMatchCount());
    }
    @Test void acceptsOnlyTheReleasedMergedParticleProducer() {
        var selector=SubtleCauldronSelector.parse("particles",null);
        var owner=new ClassNode();owner.name="net/minecraft/world/level/block/AbstractCauldronBlock";
        var method=new MethodNode(10,"md2eea09$subtle_effects$lambda$spawnInteractionParticles$0$0",DESC,null,null);
        assertEquals(MatchResult.NONE,selector.match(ElementNode.of(owner,method)));
        var annotation=new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");
        annotation.visit("mixin","einstein.subtle_effects.mixin.client.block.AbstractCauldronBlockMixin");
        method.invisibleAnnotations=new java.util.ArrayList<>(java.util.List.of(annotation));
        assertEquals(MatchResult.EXACT_MATCH,selector.match(ElementNode.of(owner,method)));
        method.invisibleAnnotations=null;method.visibleAnnotations=new java.util.ArrayList<>(java.util.List.of(annotation));
        assertEquals(MatchResult.EXACT_MATCH,selector.match(ElementNode.of(owner,method)));
        owner.name="foreign/Cauldron";assertEquals(MatchResult.NONE,selector.match(ElementNode.of(owner,method)));
        owner.name="net/minecraft/world/level/block/AbstractCauldronBlock";
        method.desc="()V";assertEquals(MatchResult.NONE,selector.match(ElementNode.of(owner,method)));method.desc=DESC;
        method.name="md2eea09$subtle_effects$lambda$ambientParticles$0$0";
        assertEquals(MatchResult.NONE,selector.match(ElementNode.of(owner,method)));
        method.name="md2eea09$subtle_effects$lambda$spawnInteractionParticles$0$0";
        annotation.values.set(1,"foreign.mixin.Cauldron");assertEquals(MatchResult.NONE,selector.match(ElementNode.of(owner,method)));
        assertEquals(1,selector.getMinMatchCount());assertEquals(1,selector.getMaxMatchCount());
        assertThrows(IllegalArgumentException.class,()->SubtleCauldronSelector.parse("all",null));
    }
}
