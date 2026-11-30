/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import org.objectweb.asm.tree.AnnotationNode;
import org.spongepowered.asm.mixin.injection.selectors.*;

/** The released Subtle Effects scheduled cauldron-use producer, retaining its original mixin origin. */
@ITargetSelectorDynamic.SelectorId(namespace="skyweave",value="subtlecauldron")
public final class SubtleCauldronSelector implements ITargetSelectorDynamic {
    private static final String OWNER="net/minecraft/world/level/block/AbstractCauldronBlock";
    private static final String SOURCE="einstein.subtle_effects.mixin.client.block.AbstractCauldronBlockMixin";
    private static final String DESC="(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/cauldron/CauldronInteraction;)V";
    private SubtleCauldronSelector() {}
    public static SubtleCauldronSelector parse(String name,ISelectorContext context) {
        if(!name.equals("particles"))throw new IllegalArgumentException("Unknown pinned Subtle cauldron callback: "+name);
        return new SubtleCauldronSelector();
    }
    @Override public ITargetSelector next(){return null;}
    @Override public ITargetSelector configure(Configure request,String...args){request.checkArgs(args);return this;}
    @Override public ITargetSelector validate(){return this;}
    @Override public ITargetSelector attach(ISelectorContext context){return this;}
    @Override public int getMinMatchCount(){return 1;}
    @Override public int getMaxMatchCount(){return 1;}
    @Override public <TNode> MatchResult match(ElementNode<TNode> node) {
        var method=node.getMethod();
        if(!OWNER.equals(node.getOwner()) || method==null || !DESC.equals(method.desc)
                || !method.name.contains("$subtle_effects$lambda$spawnInteractionParticles$0$"))return MatchResult.NONE;
        return origin(method.visibleAnnotations) || origin(method.invisibleAnnotations)?MatchResult.EXACT_MATCH:MatchResult.NONE;
    }
    private static boolean origin(java.util.List<AnnotationNode> annotations) {
        if(annotations==null)return false;
        for(var annotation:annotations) {
            if(!annotation.desc.equals("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;") || annotation.values==null)continue;
            for(int i=0;i+1<annotation.values.size();i+=2)
                if(annotation.values.get(i).equals("mixin") && SOURCE.equals(annotation.values.get(i+1)))return true;
        }
        return false;
    }
}
