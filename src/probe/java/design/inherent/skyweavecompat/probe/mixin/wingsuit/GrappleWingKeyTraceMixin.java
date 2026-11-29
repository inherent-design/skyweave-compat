/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import com.yyon.grapplinghook.content.item.GrapplehookItem;
import com.yyon.grapplinghook.content.item.type.IGlobalKeyObserver;
import design.inherent.skyweavecompat.probe.WingsuitSessionProbe;
import design.inherent.skyweavecompat.probe.CanopySessionProbe;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=GrapplehookItem.class,remap=false)
public abstract class GrappleWingKeyTraceMixin {
    @Inject(method="onCustomKeyDown",at=@At("HEAD"),require=1)
    private void skyweave$down(ItemStack stack,Player p,IGlobalKeyObserver.Keys key,boolean main,CallbackInfo ci){if(p instanceof ServerPlayer s){WingsuitSessionProbe.grappleKey(s,stack,key.name(),true,false);CanopySessionProbe.grappleKey(s,stack,key.name(),true,false);}}
    @Inject(method="onCustomKeyDown",at=@At("RETURN"),require=1)
    private void skyweave$downReturn(ItemStack stack,Player p,IGlobalKeyObserver.Keys key,boolean main,CallbackInfo ci){if(p instanceof ServerPlayer s){WingsuitSessionProbe.grappleKey(s,stack,key.name(),true,true);CanopySessionProbe.grappleKey(s,stack,key.name(),true,true);}}
    @Inject(method="onCustomKeyUp",at=@At("HEAD"),require=1)
    private void skyweave$up(ItemStack stack,Player p,IGlobalKeyObserver.Keys key,boolean main,CallbackInfo ci){if(p instanceof ServerPlayer s){WingsuitSessionProbe.grappleKey(s,stack,key.name(),false,false);CanopySessionProbe.grappleKey(s,stack,key.name(),false,false);}}
    @Inject(method="onCustomKeyUp",at=@At("RETURN"),require=1)
    private void skyweave$upReturn(ItemStack stack,Player p,IGlobalKeyObserver.Keys key,boolean main,CallbackInfo ci){if(p instanceof ServerPlayer s){WingsuitSessionProbe.grappleKey(s,stack,key.name(),false,true);CanopySessionProbe.grappleKey(s,stack,key.name(),false,true);}}
}
