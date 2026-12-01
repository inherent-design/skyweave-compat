package design.inherent.skyweavecompat.client.cape;

import java.util.List;
import org.objectweb.asm.tree.AnnotationNode;
import org.spongepowered.asm.mixin.injection.selectors.*;

/** Select the exact original PAL callback by merged provenance, never its generated prefix. */
@ITargetSelectorDynamic.SelectorId(namespace = "skyweave", value = "palcapebody")
public final class PlayerAnimatorCapeSelector implements ITargetSelectorDynamic {
    private static final String OWNER = "net/minecraft/client/renderer/entity/layers/CapeLayer";
    private static final String SOURCE = "dev.kosmx.playerAnim.mixin.CapeLayerMixin";
    private static final String DESC = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFFLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
    private PlayerAnimatorCapeSelector() {}
    public static PlayerAnimatorCapeSelector parse(String name, ISelectorContext context) {
        if (!name.equals("body")) throw new IllegalArgumentException("Unknown pinned Player Animator cape callback: " + name);
        return new PlayerAnimatorCapeSelector();
    }
    @Override public ITargetSelector next() { return null; }
    @Override public ITargetSelector configure(Configure request, String... args) { request.checkArgs(args); return this; }
    @Override public ITargetSelector validate() { return this; }
    @Override public ITargetSelector attach(ISelectorContext context) { return this; }
    @Override public int getMinMatchCount() { return 1; }
    @Override public int getMaxMatchCount() { return 1; }
    @Override public <TNode> MatchResult match(ElementNode<TNode> node) {
        var method = node.getMethod();
        if (!OWNER.equals(node.getOwner()) || method == null || !DESC.equals(method.desc)) return MatchResult.NONE;
        return origin(method.visibleAnnotations) || origin(method.invisibleAnnotations) ? MatchResult.EXACT_MATCH : MatchResult.NONE;
    }
    private static boolean origin(List<AnnotationNode> annotations) {
        if (annotations == null) return false;
        for (var annotation : annotations) {
            if (!annotation.desc.equals("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;") || annotation.values == null) continue;
            for (int i = 0; i + 1 < annotation.values.size(); i += 2)
                if (annotation.values.get(i).equals("mixin") && SOURCE.equals(annotation.values.get(i + 1))) return true;
        }
        return false;
    }
}
