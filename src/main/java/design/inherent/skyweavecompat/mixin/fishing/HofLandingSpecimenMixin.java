package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.fishing.FishRecords;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import design.inherent.skyweavecompat.fishing.PhysicalMeasurements;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** Native inventory/drop/stat/XP execution stays intact; the supplemental ledger observes successful delivery only. */
@Mixin(targets = "com.pockyl.handson_fishing.tackle.Landing", remap = false)
abstract class HofLandingSpecimenMixin {
    @WrapMethod(method = "give")
    private static void skyweave$recordDelivery(Player player, List<ItemStack> caught, List<ItemStack> counted,
            RandomSource random, Operation<Void> original) {
        if (player instanceof ServerPlayer server) for (var fish : caught) PhysicalMeasurements.secondary(server, fish);
        original.call(player, caught, counted, random);
        if (player instanceof ServerPlayer server) {
            var landing = UUID.randomUUID();
            var seen = new java.util.HashSet<UUID>();
            for (var fish : caught) FishSpecimens.read(fish).filter(value -> seen.add(value.id()))
                    .ifPresent(value -> FishRecords.landed(server, fish,
                            UUID.nameUUIDFromBytes((landing + ":" + value.id()).getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        }
    }
}
