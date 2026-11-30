package design.inherent.skyweavecompat.mixin.flashback;

import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Typed native name after Connector maps the core's intermediary return type. */
@Pseudo
@Mixin(targets = "com.moulberry.flashback.action.Action", remap = false)
public interface RecordingActionNameAccess {
    @Invoker("name") ResourceLocation skyweave$actionName();
}
