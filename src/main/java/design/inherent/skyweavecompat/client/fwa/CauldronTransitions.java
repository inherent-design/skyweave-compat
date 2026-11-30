package design.inherent.skyweavecompat.client.fwa;

import design.inherent.skyweavecompat.client.ClientResourceRevision;
import fr.madu59.fwa.FancyWorldAnimationsClient;
import fr.madu59.fwa.api.animations.AnimationAdditions;
import java.util.HashMap;
import java.util.Map;
import net.mehvahdjukaar.amendments.common.block.LiquidCauldronBlock;
import net.mehvahdjukaar.amendments.common.block.ModCauldronBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Presentation-only transaction around the original block change and native BE data delivery. */
public final class CauldronTransitions {
    public record Change(ClientLevel level, BlockPos pos, BlockState before, BlockState after, CauldronSnapshot beforeFrame) {}
    public record Ready(Change change, CauldronSnapshot afterFrame, Double fromVisibleHeight) {}
    @FunctionalInterface public interface Update { void run(BlockPos pos, BlockState before, BlockState after, boolean force); }
    private record Callback(BlockPos pos, BlockState before, BlockState after, boolean force) {}
    private record Deferred(Change change, boolean force) {}
    private static final class Packet { final BlockPos pos; Callback callback; Packet(BlockPos pos) { this.pos = pos; } }
    private static final ThreadLocal<Change> BEFORE = new ThreadLocal<>();
    private static final ThreadLocal<Ready> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Packet> PACKET = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> FROM_PACKET = ThreadLocal.withInitial(() -> false);
    private static final Map<BlockPos, Deferred> PENDING = new HashMap<>();
    private static ClientLevel owner;
    private static long resourceRevision;
    private CauldronTransitions() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            for (var block : BuiltInRegistries.BLOCK) {
                var id = BuiltInRegistries.BLOCK.getKey(block);
                if (id.getNamespace().equals("amendments") && block instanceof ModCauldronBlock && !AnimationAdditions.hasAnimation(id))
                    AnimationAdditions.registerAnimationForBlock(id, FancyWorldAnimationsClient.Type.LAYERED_CAULDRON);
            }
        }));
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() == owner) { PENDING.clear(); owner = null; }
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
            if (event.getLevel() == owner) {
                var chunk = event.getChunk().getPos();
                PENDING.keySet().removeIf(pos -> pos.getX() >> 4 == chunk.x && pos.getZ() >> 4 == chunk.z);
            }
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) resources -> {
                    PENDING.clear();
                    retire(animation -> true);
                }));
    }

    /** Use the original collection/removal API, retaining all unrelated FWA animations. */
    private static void retire(java.util.function.Predicate<CauldronAnimation> selected) {
        for (var bucket : FancyWorldAnimationsClient.animations.values())
            for (var animation : bucket.getAnimations())
                if (animation instanceof CauldronAnimation owned && selected.test(owned))
                    FancyWorldAnimationsClient.animations.removeAt(owned.getPos());
    }

    /** The client cache can make a chunk unavailable without issuing a ChunkEvent.Unload. */
    public static void chunksChanged(net.minecraft.client.multiplayer.ClientChunkCache chunks) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.level == null || owner != mc.level || mc.level.getChunkSource() != chunks) return;
        PENDING.keySet().removeIf(pos -> !CauldronSnapshot.loaded(mc.level, pos));
        retire(animation -> !CauldronSnapshot.loaded(mc.level, animation.getPos()));
    }

    private static boolean admit(ClientLevel level) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || level == null || mc.level != level) return false;
        long revision = ClientResourceRevision.revision();
        if (owner != level || resourceRevision != revision) { PENDING.clear(); owner = level; resourceRevision = revision; }
        return true;
    }
    private static boolean empty(BlockState state) { return state.is(Blocks.CAULDRON); }

    public static boolean blockChange(ClientLevel level, BlockPos pos, BlockState after, java.util.function.BooleanSupplier original) {
        if (!admit(level) || !CauldronSnapshot.loaded(level, pos)) return original.getAsBoolean();
        BlockState before = level.getBlockState(pos);
        PENDING.remove(pos);
        if (!CauldronSnapshot.supports(before) || !CauldronSnapshot.supports(after)) return original.getAsBoolean();
        var captured = empty(before) ? null : CauldronSnapshot.capture(level, pos, before).snapshot();
        if (!empty(before) && captured == null) return original.getAsBoolean();
        Change previous = BEFORE.get();
        BEFORE.set(new Change(level, pos.immutable(), before, after, captured));
        try { return original.getAsBoolean(); }
        finally { if (previous == null) BEFORE.remove(); else BEFORE.set(previous); }
    }

    public static void packet(ClientLevel level, BlockPos pos, Runnable original) {
        if (!admit(level) || !CauldronSnapshot.loaded(level, pos) || !CauldronSnapshot.supports(level.getBlockState(pos))) { original.run(); return; }
        Packet previous = PACKET.get(), packet = new Packet(pos.immutable());
        PACKET.set(packet);
        try { original.run(); }
        finally { if (previous == null) PACKET.remove(); else PACKET.set(previous); }
        Deferred pending = PENDING.get(pos);
        Callback callback = pending != null
                ? new Callback(pos, pending.change.before, pending.change.after, pending.force) : packet.callback;
        if (callback == null) return;
        boolean wasPacket = FROM_PACKET.get();
        FROM_PACKET.set(true);
        try { FancyWorldAnimationsClient.onBlockUpdate(callback.pos, callback.before, callback.after, callback.force); }
        finally { FROM_PACKET.set(wasPacket); }
    }

    public static void update(BlockPos pos, BlockState before, BlockState after, boolean force, Update original) {
        var mc = Minecraft.getInstance();
        if (!admit(mc.level) || !CauldronSnapshot.loaded(mc.level, pos) || after == null || !CauldronSnapshot.supports(after)) {
            original.run(pos, before, after, force); return;
        }
        Packet packet = PACKET.get();
        if (packet != null && packet.pos.equals(pos)) { packet.callback = new Callback(pos, before, after, force); return; }
        Change change = BEFORE.get();
        if (change == null || !change.pos.equals(pos) || change.before != before || change.after != after) {
            var deferred = PENDING.get(pos);
            change = deferred == null ? null : deferred.change;
        }
        if (change != null && (change.level != mc.level || change.after != mc.level.getBlockState(pos))) { PENDING.remove(pos); change = null; }
        CauldronSnapshot current = empty(after) ? null : CauldronSnapshot.capture(mc.level, pos, after).snapshot();
        if (change == null) {
            if (before == after && FancyWorldAnimationsClient.animations.getAt(pos) instanceof CauldronAnimation animation
                    && animation.matches(current)) return;
            original.run(pos, before, after, force); return;
        }
        if (after.getBlock() instanceof LiquidCauldronBlock && !FROM_PACKET.get()) {
            PENDING.put(pos.immutable(), new Deferred(change, force)); return;
        }
        PENDING.remove(pos);
        if (!empty(after) && current == null) { original.run(pos, before, after, force); return; }
        if (change.beforeFrame == null && current == null) { original.run(pos, before, after, force); return; }
        // Native binary reversal can finish a partial-level replacement immediately.
        // Sample the presentation before the original owner removes/replaces that animation.
        Double fromVisibleHeight = null;
        if (FancyWorldAnimationsClient.animations.getAt(pos) instanceof CauldronAnimation active && active.valid()) {
            double height = active.visibleHeight(FancyWorldAnimationsClient.getPartialTick());
            if (Double.isFinite(height)) fromVisibleHeight = height;
        }
        Ready previous = CURRENT.get();
        CURRENT.set(new Ready(change, current, fromVisibleHeight));
        try { original.run(pos, change.before, change.after, force); }
        finally { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
    }

    public static Ready current(BlockPos pos) {
        var ready = CURRENT.get();
        return ready != null && ready.change.pos.equals(pos) ? ready : null;
    }
    public static boolean changesHeight(BlockPos pos) {
        var ready = current(pos);
        if (ready == null) return false;
        double before = ready.change.beforeFrame == null ? .25 : ready.change.beforeFrame.contentHeight();
        double after = ready.afterFrame == null ? .25 : ready.afterFrame.contentHeight();
        return before != after;
    }
}
