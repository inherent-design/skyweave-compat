package design.inherent.skyweavecompat.construction;

import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.mixin.construction.EffortlessHistoryAccess;
import design.inherent.skyweavecompat.mixin.construction.EffortlessHistoryChangeAccess;
import design.inherent.skyweavecompat.mixin.construction.EffortlessHistoryEntryAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Native history stores only states. It cannot reconstruct block entities or Offgrid cells. */
public final class EffortlessHistoryCustody {
    private EffortlessHistoryCustody() {}

    public static boolean admit(ServerPlayer player, boolean redo) {
        var history = (redo ? EffortlessHistoryAccess.skyweave$redo() : EffortlessHistoryAccess.skyweave$undo()).get(player.getUUID());
        if (history == null || history.isEmpty()) return true;
        var entry = (EffortlessHistoryEntryAccess) history.peek();
        var level = player.server.getLevel(entry.skyweave$dimension());
        if (level == null) return refuse(player, "unavailable");
        if (player.isSpectator() || !player.mayBuild()) return refuse(player, "permission");
        for (var change : entry.skyweave$changes().entrySet()) {
            var pos = change.getKey();
            // No chunk loads or mutation during admission. Retain the complete history entry on refusal.
            if (!level.hasChunkAt(pos)) return refuse(player, "unavailable");
            var states = (EffortlessHistoryChangeAccess) change.getValue();
            var oldState = states.skyweave$old(); var newState = states.skyweave$new();
            var current = level.getBlockState(pos);
            if (skipsChangedTarget(oldState, newState, current, redo, player.isCreative())) continue;
            if (!level.mayInteract(player, pos)) return refuse(player, "permission");
            if (oldState.hasBlockEntity() || newState.hasBlockEntity() || current.hasBlockEntity()
                    || level.getBlockEntity(pos) != null
                    || OptionalIntegrations.loaded("offgrid") && OffgridCells.present(level, pos))
                return refuse(player, "custody");
        }
        return true;
    }

    /** Match native changed-target skips; do not prevent discarding an already removed unsafe target. */
    static boolean skipsChangedTarget(BlockState oldState, BlockState newState, BlockState current, boolean redo, boolean creative) {
        if (creative) return false;
        if (!newState.isAir() && oldState.canBeReplaced()) return !current.equals(redo ? oldState : newState);
        if (!oldState.isAir() && newState.isAir()) return redo ? !current.equals(oldState) : !current.isAir();
        return false;
    }

    private static boolean refuse(ServerPlayer player, String reason) {
        // Chat retains the explanation; do not replace it with native "nothing to undo" feedback.
        player.displayClientMessage(Component.translatable("skyweave_compat.construction.history." + reason), false);
        return false;
    }

    /** Kept separate so an Effortless-only installation never links optional Offgrid classes. */
    private static final class OffgridCells {
        static boolean present(BlockGetter level, BlockPos pos) {
            var cell = dev.tazer.offgrid.world.Cells.get(level, pos);
            return cell != null && !cell.isEmpty();
        }
    }
}
