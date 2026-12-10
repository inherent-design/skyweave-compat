package design.inherent.skyweavecompat.mixin.construction;

import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "neoforge.nl.requios.effortlessbuilding.utilities.UndoManager", remap = false)
public interface EffortlessHistoryAccess {
    @Accessor("undoStacks") static Map<UUID, Deque<Object>> skyweave$undo() { throw new AssertionError(); }
    @Accessor("redoStacks") static Map<UUID, Deque<Object>> skyweave$redo() { throw new AssertionError(); }
}
