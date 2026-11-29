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
        if (com.diggydwarff.parachutist.FabricData.painted(stack)) {
            callback.setReturnValue(net.minecraft.network.chat.Component.translatable("item.skyweave_compat.patterned_canopy_assembly"));
            return;
        }
        var nativeId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        String color = nativeId.getPath().equals("parachute") ? "" : nativeId.getPath().substring(0, nativeId.getPath().length() - "parachute".length());
        callback.setReturnValue(net.minecraft.network.chat.Component.translatable("item.skyweave_compat." + color + "canopy_assembly"));
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "appendHoverText", at = @At(value = "INVOKE",
            target = "Ljava/util/List;add(Ljava/lang/Object;)Z"), require = 2, allow = 2)
    private boolean skyweave$componentActions(java.util.List<net.minecraft.network.chat.Component> lines, Object line,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) ItemStack stack) {
        return !design.inherent.skyweavecompat.parachutist.CanopyModule.isAssembly(stack) && original.call(lines, line);
    }

    @Inject(method = "appendHoverText", at = @At("RETURN"), require = 1, allow = 1)
    private void skyweave$craftingHint(ItemStack stack, Item.TooltipContext context, java.util.List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.TooltipFlag flag, org.spongepowered.asm.mixin.injection.callback.CallbackInfo callback) {
        if (!design.inherent.skyweavecompat.parachutist.CanopyModule.isAssembly(stack)) return;
        boolean backpack = design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_BACKPACK);
        lines.add(net.minecraft.network.chat.Component.translatable(backpack
                ? "skyweave_compat.parachutist.assembly_routes" : "skyweave_compat.parachutist.assembly_rig").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$craftingAssembly(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> callback) {
        // No direct equip or attachment. PASS still permits another admitted hand's ordinary Use.
        callback.setReturnValue(InteractionResultHolder.pass(player.getItemInHand(hand)));
    }
}
