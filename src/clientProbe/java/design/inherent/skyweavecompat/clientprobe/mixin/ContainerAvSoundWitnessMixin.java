/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.ContainerAvReview;
import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=SoundEngine.class,remap=false)
abstract class ContainerAvSoundWitnessMixin {
    @Shadow @Final private Map<SoundInstance,ChannelAccess.ChannelHandle> instanceToChannel;
    @Inject(method="play",at=@At("RETURN"),require=1)
    private void played(SoundInstance sound,CallbackInfo ci){ContainerAvReview.sound(sound,instanceToChannel);}
    @Inject(method="tick",at=@At("RETURN"),require=1)
    private void ticked(boolean paused,CallbackInfo ci){ContainerAvReview.soundTick(instanceToChannel);}
}
