package design.inherent.skyweavecompat.mixin.startup;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** The plugin protects queueing and the injected flush together, irrespective of injector order. */
@Pseudo
@Mixin(targets = "com.tterrag.registrate.util.OneTimeEventReceiver", remap = false)
public abstract class RegistrateListenerMixin {}
