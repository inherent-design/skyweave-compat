/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

/** Server-thread lifetime of one vanilla table interaction. Only the original
 * chunk can retain its existing claim. Nothing here creates or repairs one. */
public final class WorkbenchUse {
    private static final ThreadLocal<WorkbenchUse> ACTIVE=new ThreadLocal<>();
    private final ServerPlayer actor;
    private final ServerLevel level;
    private final BlockPos pos;
    private final LevelChunk chunk;
    private RightClickBlock event;
    private WorkbenchUse parent;
    private boolean suspended;
    private BlockState firstWrite;
    private TableConversion stage=TableConversion.ORIGINAL;
    private BlockEntity installed;

    private WorkbenchUse(ServerPlayer actor, ServerLevel level, BlockPos pos, LevelChunk chunk) {
        this.actor=actor;
        this.level=level;
        this.pos=pos;
        this.chunk=chunk;
    }

    static WorkbenchUse start(ServerPlayer actor, ServerLevel level, BlockPos pos) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (!GeneratedActions.claimed(chunk,pos) || chunk.getBlockState(pos).getBlock()!=Blocks.CRAFTING_TABLE)
            return null;
        return new WorkbenchUse(actor,level,pos,chunk);
    }

    /** Called at the protection gate, after admission of this hand and original. */
    public static void admit(RightClickBlock event) {
        var use=ACTIVE.get();
        if (use!=null && !use.suspended && use.event==null && use.actor==event.getEntity() && use.level==event.getLevel()
                && use.pos.equals(event.getPos()) && event.getHand()==InteractionHand.MAIN_HAND
                && !event.isCanceled()) use.event=event;
    }

    private boolean here(ServerLevel level, BlockPos pos) {
        return this.level==level && this.pos.equals(pos);
    }

    static boolean pending(ServerLevel level, BlockPos pos) {
        for (var use=ACTIVE.get(); use!=null; use=use.parent)
            if (use.here(level,pos) && use.stage.pending()) return true;
        return false;
    }

    /** Read-only observation for an event listener. No world or actor retained after use. */
    public static String status(ServerLevel level, BlockPos pos) {
        var use=ACTIVE.get();
        if (use==null || !use.here(level,pos)) return "outside";
        return (use.event==null ? "unadmitted-" : "admitted-")+use.stage.name()
                +(use.firstWrite==null ? "" : "-first-"+use.firstWrite)
                +(use.installed==null ? "" : "-grid");
    }

    static boolean changing(LevelChunk chunk, BlockPos pos, BlockState before, BlockState after) {
        var use=ACTIVE.get();
        if (use==null || use.chunk!=chunk || !use.pos.equals(pos)) return false;
        var next=WorkbenchTable.block(after);
        if (use.firstWrite==null) use.firstWrite=after;
        use.stage=use.stage.write(WorkbenchTable.block(before),next,
                !use.suspended && use.event!=null && WorkbenchTable.providerWrite());
        if (!use.stage.pending()) return false;
        if (use.stage!=TableConversion.REMOVED) use.installed=WorkbenchTable.grid(chunk,pos,after);
        return true;
    }

    // Never read an unloaded chunk back into existence. A provider may
    // finish attaching its entity after the chunk's block setter returns.
    private boolean commit(InteractionResult result) {
        boolean success=result==InteractionResult.SUCCESS && event!=null && event.isCanceled()
                && event.getCancellationResult()==result && actor.level()==level && actor.isAlive()
                && !actor.isSpectator() && !actor.isShiftKeyDown() && actor.canInteractWithBlock(pos,1);
        var loaded=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        boolean claimed=loaded==chunk && GeneratedActions.claimed(chunk,pos);
        var state=claimed ? chunk.getBlockState(pos) : null;
        var grid=state!=null && ActionKind.CRAFT.retains(GeneratedActions.kind(state),ActionKind.Change.CRAFT_USE)
                ? WorkbenchTable.grid(chunk,pos,state) : null;
        if (!stage.complete(success,claimed,grid instanceof Container inventory
                && (installed==null || installed==grid) && inventory.isEmpty())) return false;
        installed=grid;
        return true;
    }

    BlockEntity grid() { return installed; }

    static InteractionResult run(WorkbenchUse use, Supplier<InteractionResult> action) {
        var previous=ACTIVE.get();
        if (previous==null && use==null) return action.get();
        // Reentrant clicks cannot inherit the outer writer or expose a
        // provisional table for a second actor.
        boolean suspended=previous!=null && previous.suspended;
        if (previous!=null) previous.suspended=true;
        if (use!=null) {
            use.parent=previous;
            ACTIVE.set(use);
        }
        boolean retained=false;
        try {
            var result=action.get();
            if (use!=null && use.stage.pending()) retained=use.commit(result);
            return result;
        } finally {
            if (previous==null) ACTIVE.remove();
            else {
                ACTIVE.set(previous);
                previous.suspended=suspended;
            }
            if (use!=null && !retained && use.stage!=TableConversion.ORIGINAL) {
                use.installed=null;
                GeneratedActions.revoke(use.chunk,use.pos);
            }
        }
    }
}
