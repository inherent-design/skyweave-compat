/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.ParachuteItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ParachuteItem.class, remap = false)
public abstract class ParachuteItemMixin extends Item {
    protected ParachuteItemMixin(Properties properties) { super(properties); }

    @Override public boolean canEquip(ItemStack stack, EquipmentSlot slot, LivingEntity entity) { return false; }

    @Override public EquipmentSlot getEquipmentSlot(ItemStack stack) { return EquipmentSlot.MAINHAND; }

    @Inject(method = "getName", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$assemblyName(ItemStack stack, CallbackInfoReturnable<net.minecraft.network.chat.Component> callback) {
        if (!design.inherent.skyweavecompat.parachutist.CanopyModule.isAssembly(stack)) return;
        var nativeId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        String color = nativeId.getPath().equals("parachute") ? "" : nativeId.getPath().substring(0, nativeId.getPath().length() - "parachute".length());
        callback.setReturnValue(net.minecraft.network.chat.Component.translatable("item.skyweave_compat." + color + "canopy_assembly"));
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$craftingAssembly(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> callback) {
        // No direct equip or attachment. PASS still permits another admitted hand's ordinary Use.
        callback.setReturnValue(InteractionResultHolder.pass(player.getItemInHand(hand)));
    }
}
