package design.inherent.skyweavecompat.mixin.fishing;

import com.pockyl.handson_fishing.tackle.FishFight;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import design.inherent.skyweavecompat.fishing.PhysicalMeasurements;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import com.pockyl.handson_fishing.angler.Catches;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native fit, gear, challenge and effects finish first. The prospective body never calls an award service. */
@Mixin(targets = "com.pockyl.handson_fishing.tackle.Catch", remap = false)
abstract class HofProspectiveSpecimenMixin {
    @Shadow @Final private TackleEntity tackle;
    @Shadow private double weight;
    @Shadow private double share;
    @Shadow private FishFight fight;
    @Shadow private boolean again;
    @Shadow private com.pockyl.handson_fishing.tackle.LiveFish fish;

    @ModifyVariable(method = "hook", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1, allow = 1)
    private List<ItemStack> skyweave$keepExistingBody(List<ItemStack> caught) {
        if (fish == null || caught.isEmpty()) return caught;
        var existing = com.pockyl.handson_fishing.tackle.LiveFish.itemOf(fish.entity());
        if (existing.isEmpty() || !existing.is(caught.getFirst().getItem())) return caught;
        if (!FishSpecimens.hasData(existing) && !com.wdiscute.starcatcher.registry.SCDataComponents.has(existing,
                com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO)
                && !com.li64.tide.data.item.TideItemData.FISH_LENGTH.isPresent(existing)) return caught;
        // Native seek has already chosen this actual entity. Preserve its body instead of the
        // unrelated factory roll used to ask for that species; leave bonus outputs and fit rules alone.
        var retained = new java.util.ArrayList<>(caught); retained.set(0, existing.copyWithCount(1)); return retained;
    }

    @Inject(method = "hook", at = @At(value = "NEW", target = "com/pockyl/handson_fishing/tackle/FishFight"), require = 1, allow = 1)
    private void skyweave$recaptureChallenge(List<ItemStack> caught, ItemStack rod, CallbackInfo ci) {
        if (caught.isEmpty()) return;
        FishSpecimens.read(caught.getFirst()).ifPresent(value -> {
            again |= Catches.again(caught.getFirst());
            weight = value.challengeWeight();
            double maximum = Catches.maxWeight(caught.getFirst().getItem());
            share = maximum > 0 ? weight / maximum : 0;
        });
    }

    @Inject(method = "hook", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;"), require = 1, allow = 1)
    private void skyweave$bind(List<ItemStack> caught, ItemStack rod, CallbackInfo ci) {
        if (tackle.angler() instanceof ServerPlayer player && !caught.isEmpty()) {
            var first = caught.getFirst();
            if (again && !FishSpecimens.hasData(first)) return;
            PhysicalMeasurements.bind(player, first, weight, share, fight.power());
            if (fish != null) FishSpecimens.read(first).ifPresent(value -> {
                var entity = fish.entity();
                var previous = entity.getPersistentData().getCompound(FishSpecimens.ENTITY_KEY);
                if (!previous.isEmpty() && FishSpecimens.read(previous).isEmpty()) return;
                entity.getPersistentData().put(FishSpecimens.ENTITY_KEY, FishSpecimens.encode(value));
                if (com.pockyl.handson_fishing.compat.Starcatcher.isStandIn(entity)
                        && entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY).is(first.getItem()))
                    entity.setItemSlot(net.minecraft.world.entity.EquipmentSlot.BODY, first.copyWithCount(1));
            });
            // The following original copy and concealment branch carry the snapshot without changing native visibility.
        }
    }
}
