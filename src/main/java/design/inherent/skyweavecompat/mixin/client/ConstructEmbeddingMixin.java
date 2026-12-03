package design.inherent.skyweavecompat.mixin.client;

import design.inherent.skyweavecompat.client.ConstructEmbedding;
import dev.djefrey.colorwheel.engine.ClrwlEngine;
import dev.djefrey.colorwheel.engine.ClrwlInstanceVisual;
import dev.djefrey.colorwheel.engine.embed.EmbeddedEnvironment;
import dev.djefrey.colorwheel.neoforge.mod_compat.sable.SableEmbeddedEnvironment;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.lang.ref.WeakReference;
import net.minecraft.core.Vec3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EmbeddedEnvironment.class, remap = false)
abstract class ConstructEmbeddingMixin implements ConstructEmbedding {
    @Unique private ConstructEmbedding skyweave$root;
    @Unique private WeakReference<ClientSubLevel> skyweave$owner;
    // An expired body is not an ordinary root. Retain assignment after weak-reference retirement.
    @Unique private boolean skyweave$assigned;

    @Inject(method = "<init>(Ldev/djefrey/colorwheel/engine/ClrwlEngine;Ldev/djefrey/colorwheel/engine/ClrwlInstanceVisual;Lnet/minecraft/core/Vec3i;Ldev/djefrey/colorwheel/engine/embed/EmbeddedEnvironment;)V",
            at = @At("RETURN"), require = 1, allow = 1)
    private void skyweave$root(ClrwlEngine engine, ClrwlInstanceVisual visual, Vec3i origin,
            EmbeddedEnvironment parent, CallbackInfo ci) {
        skyweave$root = (Object)this instanceof SableEmbeddedEnvironment ? this
                : parent instanceof ConstructEmbedding embedding ? embedding.skyweave$root() : null;
    }

    @Override public ConstructEmbedding skyweave$root() { return skyweave$root; }

    @Override public boolean skyweave$assigned() {
        return skyweave$root == this ? skyweave$assigned
                : skyweave$root != null && skyweave$root.skyweave$assigned();
    }

    @Override public ClientSubLevel skyweave$owner() {
        if (skyweave$root == null) return null;
        if (skyweave$root != this) return skyweave$root.skyweave$owner();
        return skyweave$owner == null ? null : skyweave$owner.get();
    }

    @Override public void skyweave$owner(ClientSubLevel owner) {
        if (skyweave$root == this && owner != null) {
            skyweave$assigned = true;
            if (skyweave$owner() != owner) skyweave$owner = new WeakReference<>(owner);
        }
    }
}
