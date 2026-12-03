package design.inherent.skyweavecompat.mixin.client;

import design.inherent.skyweavecompat.client.ConstructProgram;
import design.inherent.skyweavecompat.client.ConstructUniforms;
import dev.djefrey.colorwheel.compile.ClrwlProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Colorwheel programs have their own lifetime, independent of Iris ShaderInstance objects. */
@Mixin(value = ClrwlProgram.class, remap = false)
abstract class ConstructColorwheelProgramMixin implements ConstructProgram {
    @Unique private ConstructUniforms skyweave$uniforms;

    @Override public ConstructUniforms skyweave$constructUniforms() {
        if (skyweave$uniforms == null)
            skyweave$uniforms = new ConstructUniforms(((ClrwlProgram)(Object)this).handle(), false);
        return skyweave$uniforms;
    }
}
