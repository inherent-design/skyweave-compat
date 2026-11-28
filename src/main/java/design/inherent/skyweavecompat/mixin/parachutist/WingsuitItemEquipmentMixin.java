/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.WingsuitState;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only this provider's item loses vanilla armor admission and its chest equip shortcut. */
@Mixin(targets = "com.diggydwarff.parachutist.WingsuitItem", remap = false)
public abstract class WingsuitItemEquipmentMixin extends Item {
    protected WingsuitItemEquipmentMixin(Properties properties) { super(properties); }

    @Override
    public boolean canEquip(ItemStack stack, EquipmentSlot slot, LivingEntity entity) { return false; }

    @Override
    public EquipmentSlot getEquipmentSlot(ItemStack stack) {
        // Ordinary inventory routing, not an alternate active flight-equipment source.
        return EquipmentSlot.MAINHAND;
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$noChestShortcut(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> callback) {
        // Native accessory Use already ran under its own preferences before Item.use.
        callback.setReturnValue(InteractionResultHolder.pass(player.getItemInHand(hand)));
    }

    @ModifyReturnValue(method = "canElytraFly", at = @At("RETURN"), require = 1, allow = 1)
    private boolean skyweave$onlyActualBodySource(boolean original, ItemStack stack, LivingEntity entity) {
        return original && entity instanceof Player player && WingsuitState.equipped(player) == stack;
    }
}
