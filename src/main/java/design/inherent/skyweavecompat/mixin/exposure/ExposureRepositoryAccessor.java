package design.inherent.skyweavecompat.mixin.exposure;

import io.github.mortuusars.exposure.world.level.storage.ExposureRepository;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ExposureRepository.class, remap = false)
public interface ExposureRepositoryAccessor {
    @Accessor("server")
    MinecraftServer skyweave$server();
}
