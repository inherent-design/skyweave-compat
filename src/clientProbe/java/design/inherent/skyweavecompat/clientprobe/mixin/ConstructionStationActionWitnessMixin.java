package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.ConstructionFurnitureJourney;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Observe the unchanged native action result, bounded to the owned fixture actor. */
@Mixin(targets = "com.pockyl.diegesis.impl.action.ActionHandler", remap = false)
abstract class ConstructionStationActionWitnessMixin {
    @WrapMethod(method = "apply")
    private static boolean skyweave$action(@Coerce Object context, @Coerce Object logic, Player player, @Coerce Object action, Operation<Boolean> original) {
        boolean result = original.call(context, logic, player, action);
        ConstructionFurnitureJourney.observedAction(context, player, action, result);
        return result;
    }
}
