package design.inherent.skyweavecompat.client.cape;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.injection.selectors.*;

class PlayerAnimatorCapeSelectorTest {
    @Test void exactMergedCallbackHasNoGeneratedPrefixOrForeignOwnerDependency() {
        var selector = PlayerAnimatorCapeSelector.parse("body", null);
        var owner = new ClassNode(); owner.name = "net/minecraft/client/renderer/entity/layers/CapeLayer";
        String descriptor = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFFLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
        var method = new MethodNode(2, "arbitraryGeneratedName", descriptor, null, null);
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        var merged = new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");
        merged.visit("mixin", "dev.kosmx.playerAnim.mixin.CapeLayerMixin");
        method.visibleAnnotations = new ArrayList<>(List.of(merged));
        assertEquals(MatchResult.EXACT_MATCH, selector.match(ElementNode.of(owner, method)));
        method.name = "anotherPrefix";
        assertEquals(MatchResult.EXACT_MATCH, selector.match(ElementNode.of(owner, method)));
        owner.name = "foreign/CapeLayer";
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        owner.name = "net/minecraft/client/renderer/entity/layers/CapeLayer";
        method.desc = "()V";
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        method.desc = descriptor; merged.values.set(1, "foreign.mixin.CapeLayerMixin");
        assertEquals(MatchResult.NONE, selector.match(ElementNode.of(owner, method)));
        merged.values.set(1, "dev.kosmx.playerAnim.mixin.CapeLayerMixin");
        method.visibleAnnotations = null; method.invisibleAnnotations = new ArrayList<>(List.of(merged));
        assertEquals(MatchResult.EXACT_MATCH, selector.match(ElementNode.of(owner, method)));
        assertEquals(1, selector.getMinMatchCount()); assertEquals(1, selector.getMaxMatchCount());
        assertThrows(IllegalArgumentException.class, () -> PlayerAnimatorCapeSelector.parse("other", null));
    }
}
