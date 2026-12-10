package design.inherent.skyweavecompat.mixin.construction;

import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "neoforge.nl.requios.effortlessbuilding.utilities.UndoManager$BlockChange", remap = false)
public interface EffortlessHistoryChangeAccess {
    @Accessor("oldState") BlockState skyweave$old();
    @Accessor("newState") BlockState skyweave$new();
}
