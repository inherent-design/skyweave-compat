package design.inherent.skyweavecompat.mixin.client.fwa;

import fr.madu59.fwa.anims.JukeBoxAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = JukeBoxAnimation.class, remap = false)
public interface JukeboxAnimationAccess {
    @Invoker("getDeltaY") float skyweave$deltaY(double now);
}
