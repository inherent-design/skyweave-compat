package design.inherent.skyweavecompat.mixin.flashback;

import design.inherent.skyweavecompat.client.flashback.RecordingSounds;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only locally synthesized recording events are adapted; incoming packets retain their owner. */
@Pseudo
@Mixin(targets = "com.moulberry.flashback.record.Recorder", remap = false)
public abstract class RecorderSoundMixin {
    @Unique private RegistryAccess skyweave$soundRegistries;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void skyweave$initialSoundRegistries(RegistryAccess registries, CallbackInfo callback) {
        skyweave$soundRegistries = registries;
    }

    @Inject(method = "setRegistryAccess", at = @At("RETURN"), require = 1)
    private void skyweave$updatedSoundRegistries(RegistryAccess registries, CallbackInfo callback) {
        skyweave$soundRegistries = registries;
    }

    @ModifyVariable(method = {"writeSound", "writeEntitySound"}, at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private Holder<SoundEvent> skyweave$recordableSound(Holder<SoundEvent> sound) {
        return RecordingSounds.recordable(skyweave$soundRegistries, sound);
    }
}
