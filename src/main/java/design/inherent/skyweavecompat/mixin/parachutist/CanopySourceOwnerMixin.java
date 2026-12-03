/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import design.inherent.skyweavecompat.parachutist.CanopySources;
import design.inherent.skyweavecompat.parachutist.ResponsiveDeployment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** State follows the actual player entity lifetime; no static player cache survives reconnect/world replacement. */
@Mixin(Player.class)
abstract class CanopySourceOwnerMixin implements CanopySources.Owner {
    @Unique private CanopySources.Binding skyweave$binding;
    @Unique private ResponsiveDeployment.Request skyweave$request;
    public ResponsiveDeployment.Request skyweave$deploymentRequest() { return skyweave$request; }
    public void skyweave$deploymentRequest(ResponsiveDeployment.Request value) { skyweave$request = value; }
    @Unique private ItemStack skyweave$canopy = ItemStack.EMPTY;
    public CanopySources.Binding skyweave$canopyBinding() { return skyweave$binding; }
    public void skyweave$canopyBinding(CanopySources.Binding value) { skyweave$binding = value; }
    public ItemStack skyweave$trackedCanopy() { return skyweave$canopy; }
    public void skyweave$trackedCanopy(ItemStack value) { skyweave$canopy = value.copy(); }
}
