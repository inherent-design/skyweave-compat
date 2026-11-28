package design.inherent.skyweavecompat.mixin.flashback;

import design.inherent.skyweavecompat.client.FlashbackDhLevels;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.playback.ReplayServer", remap = false)
public class ReplayLevelRetirementMixin {
    @Inject(method = "closeLevel", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$retireDhLevel(ServerLevel level, CallbackInfo ci) {
        FlashbackDhLevels.retiring(level);
    }
}
