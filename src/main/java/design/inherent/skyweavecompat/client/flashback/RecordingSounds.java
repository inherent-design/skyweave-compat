package design.inherent.skyweavecompat.client.flashback;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;

/** Synthetic recording values; gameplay registries and sounds retain their native owners. */
public final class RecordingSounds {
    public static Holder<SoundEvent> recordable(RegistryAccess recordingRegistries, Holder<SoundEvent> sound) {
        java.util.Objects.requireNonNull(recordingRegistries);
        java.util.Objects.requireNonNull(sound);
        if (sound.kind() == Holder.Kind.DIRECT || recordingRegistries.registry(Registries.SOUND_EVENT)
                .map(registry -> registry.asHolderIdMap().getId(sound) >= 0).orElse(false)) return sound;
        // Match the native holder codec's exact value-ID lookup. A matching key
        // alone cannot justify substituting a different registered sound value.
        return Holder.direct(sound.value());
    }
    private RecordingSounds() { }
}
