package design.inherent.skyweavecompat.mixin.construction;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "neoforge.nl.requios.effortlessbuilding.utilities.UndoManager$UndoEntry", remap = false)
public interface EffortlessHistoryEntryAccess {
    @Accessor("dimension") ResourceKey<Level> skyweave$dimension();
    @Accessor("changes") Map<BlockPos, Object> skyweave$changes();
}
