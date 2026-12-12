/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.CampfireCookingReview;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(value=ClientPacketListener.class,remap=false)
abstract class CampfireCookingPacketWitnessMixin {
    @WrapMethod(method="handleSoundEvent")
    private void packet(ClientboundSoundPacket packet,Operation<Void> original){var token=CampfireCookingReview.packet(packet);try{original.call(packet);}finally{CampfireCookingReview.end(token);}}
}
