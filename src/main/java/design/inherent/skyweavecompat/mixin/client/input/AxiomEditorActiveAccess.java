package design.inherent.skyweavecompat.mixin.client.input;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Native input-active state, rather than the remembered editor-enabled preference. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.editor.EditorUI", remap = false)
public interface AxiomEditorActiveAccess {
    @Invoker("isActive") static boolean skyweave$active() { throw new AssertionError(); }
}
