package design.inherent.skyweavecompat.client.fwa;

import fr.madu59.fwa.FancyWorldAnimationsClient;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** A native insertion request waits for its actual client RecordItem payload, never the server or held item. */
public final class JukeboxTransitions {
    private record Pending(ClientLevel level, BlockState before, BlockState after, boolean force) {}
    public record Source(ClientLevel level, JukeboxBlockEntity tile, ItemStack stack) {}
    @FunctionalInterface public interface Update { void run(BlockPos pos, BlockState before, BlockState after, boolean force); }
    private static final Map<BlockPos, Pending> PENDING = new HashMap<>();
    private static final ThreadLocal<Source> CONSTRUCTING = new ThreadLocal<>();
    private static ClientLevel owner;
    private JukeboxTransitions() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() != owner || PENDING.isEmpty()) return;
            var chunk = event.getChunk().getPos();
            // The native packet decoder and FWA scan run before the client cache publishes a new chunk.
            // Replay only the retained native request after its actual decoded tile becomes visible.
            for (var pos : java.util.List.copyOf(PENDING.keySet()))
                if (pos.getX() >> 4 == chunk.x && pos.getZ() >> 4 == chunk.z
                        && event.getChunk().getBlockEntity(pos) instanceof JukeboxBlockEntity tile)
                    dataReady(tile);
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() == owner) { PENDING.clear(); owner = null; }
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
            if (event.getLevel() == owner) {
                var chunk = event.getChunk().getPos();
                PENDING.keySet().removeIf(pos -> pos.getX() >> 4 == chunk.x && pos.getZ() >> 4 == chunk.z);
            }
        });
    }

    private static boolean admit(ClientLevel level) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || level == null || mc.level != level) return false;
        if (owner != level) { PENDING.clear(); owner = level; }
        return true;
    }
    private static boolean occupied(BlockState state) {
        return state.is(Blocks.JUKEBOX) && state.getValue(JukeboxBlock.HAS_RECORD);
    }
    private static boolean loaded(ClientLevel level, BlockPos pos) {
        return level != null && level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
    }

    public static Source source(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        if (!admit(level) || !loaded(level, pos) || !occupied(level.getBlockState(pos))) return null;
        if (!(level.getBlockEntity(pos) instanceof JukeboxBlockEntity tile) || tile.isRemoved()) return null;
        var stack = ((JukeboxContents) tile).skyweave$recordSource();
        return stack.isEmpty() || !ItemStack.isSameItemSameComponents(stack, tile.getTheItem()) ? null : new Source(level, tile, stack);
    }

    public static boolean blockChange(ClientLevel level, BlockPos pos, BlockState after, java.util.function.BooleanSupplier original) {
        if (!admit(level) || !loaded(level, pos)) return original.getAsBoolean();
        var before = level.getBlockState(pos);
        if (before == after || !before.is(Blocks.JUKEBOX) && !after.is(Blocks.JUKEBOX)) return original.getAsBoolean();
        PENDING.remove(pos);
        var tile = level.getBlockEntity(pos);
        var contents = tile instanceof JukeboxContents c ? c : null;
        var previous = contents == null ? ItemStack.EMPTY : contents.skyweave$recordSource();
        if (contents != null) contents.skyweave$recordSource(ItemStack.EMPTY);
        boolean changed = original.getAsBoolean();
        if (!changed && level.getBlockState(pos) == before && level.getBlockEntity(pos) == tile && contents != null)
            contents.skyweave$recordSource(previous);
        return changed;
    }

    /** Runs only after the original decoder has installed all item components. Empty packets are not readiness. */
    public static void dataReady(JukeboxBlockEntity tile) {
        var mc = Minecraft.getInstance();
        if (!admit(mc.level) || tile.getLevel() != mc.level) return;
        var pending = PENDING.get(tile.getBlockPos());
        if (pending == null) return;
        if (pending.level != mc.level || pending.after != tile.getBlockState()) {
            PENDING.remove(tile.getBlockPos());
            return;
        }
        // A rejected native payload is not a completed presentation transaction.
        // Keep this current request for a later valid full source; state/lifetime withdrawal still retires it.
        if (source(tile.getBlockPos()) == null) return;
        PENDING.remove(tile.getBlockPos());
        FancyWorldAnimationsClient.onBlockUpdate(tile.getBlockPos(), pending.before, pending.after, pending.force);
    }

    public static void update(BlockPos pos, BlockState before, BlockState after, boolean force, Update original) {
        var level = Minecraft.getInstance().level;
        if (!admit(level) || !after.is(Blocks.JUKEBOX)) {
            PENDING.remove(pos); original.run(pos, before, after, force); return;
        }
        if (!occupied(after)) { PENDING.remove(pos); original.run(pos, before, after, force); return; }
        var source = source(pos);
        if (source == null) { PENDING.put(pos.immutable(), new Pending(level, before, after, force)); return; }
        PENDING.remove(pos);
        if (before == after && FancyWorldAnimationsClient.animations.getAt(pos) instanceof JukeboxAnimation animation && animation.matches(source)) return;
        var previous = CONSTRUCTING.get();
        CONSTRUCTING.set(source);
        try { original.run(pos, before, after, force); }
        finally { if (previous == null) CONSTRUCTING.remove(); else CONSTRUCTING.set(previous); }
    }

    public static Source constructing(BlockPos pos) {
        var source = CONSTRUCTING.get();
        return source != null && source.tile.getBlockPos().equals(pos) ? source : null;
    }

    public static void chunksChanged(net.minecraft.client.multiplayer.ClientChunkCache chunks) {
        var level = Minecraft.getInstance().level;
        if (!admit(level) || level.getChunkSource() != chunks) return;
        PENDING.keySet().removeIf(pos -> !loaded(level, pos));
        for (var bucket : FancyWorldAnimationsClient.animations.values())
            for (var animation : bucket.getAnimations())
                if (animation instanceof JukeboxAnimation owned && !owned.valid())
                    FancyWorldAnimationsClient.animations.removeAt(owned.getPos());
    }
}
