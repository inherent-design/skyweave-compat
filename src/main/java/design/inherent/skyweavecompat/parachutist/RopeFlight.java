/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import com.simibubi.create.content.kinetics.chainConveyor.ServerChainConveyorHandler;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBehavior;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.RopeAttachment;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.RopeAttachmentPoint;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.ServerLevelRopeManager;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.ServerRopeStrand;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.chunk.LevelChunk;

/** Actor-owned, validated native rope stow request; never authorizes riding or grants immunity. */
public final class RopeFlight {
    private RopeFlight() {}

    public interface Owner {
        State skyweave$ropeFlight();
        void skyweave$ropeFlight(State state);
    }

    public static final class State {
        private final ServerLevel level;
        private final ServerGamePacketListenerImpl connection;
        private final ServerRopeStrand rope;
        private final PlungerRope plungers;
        private final Endpoint start, end;
        private int refreshedAt, lifetime;
        private boolean active;

        private State(ServerPlayer player, ServerRopeStrand rope, Endpoint start, Endpoint end, int lifetime) {
            level = player.serverLevel(); connection = player.connection; this.rope = rope;
            plungers = null;
            this.start = start; this.end = end;
            refresh(lifetime);
        }

        private State(ServerPlayer player, PlungerRope plungers, int lifetime) {
            level=player.serverLevel(); connection=player.connection; this.plungers=plungers;
            rope=null; start=null; end=null;
            refresh(lifetime);
        }

        private void refresh(int ticks) {
            refreshedAt = ServerChainConveyorHandler.ticks;
            lifetime = ticks;
        }
    }

    /** After the original receiver returns, on its owning server thread. */
    public static void received(ServerPlayer player, UUID id, boolean stop) {
        if (!player.server.isSameThread() || !(player instanceof Owner)) return;
        if (stop) { retire(player); return; }
        if (id == null || !connected(player)) return;
        var manager = ServerLevelRopeManager.getOrCreate(player.serverLevel());
        var rope = manager == null ? null : manager.getStrand(id);
        if(rope!=null && player.serverLevel().getEntity(id)!=null)return;
        int lifetime = ServerChainConveyorHandler.hangingPlayers.getInt(player.getUUID());
        // The pinned native receiver sets twenty ticks. Another producer's larger
        // timeout must not become authority for our rope request.
        if (lifetime <= 0 || lifetime > 20 || rope != null && !rope.isActive()) return;
        var previous = current(player);
        if (previous != null && (rope != null && previous.rope == rope
                || previous.plungers != null && previous.plungers.contains(id))) {
            previous.refresh(lifetime);
        } else {
            State next;
            if(rope!=null){
                var start = endpoint(player.serverLevel(), rope, RopeAttachmentPoint.START);
                var end = endpoint(player.serverLevel(), rope, RopeAttachmentPoint.END);
                if (start == null || end == null) return;
                next = new State(player, rope, start, end, lifetime);
            } else {
                var plungers=PlungerRope.capture(player.serverLevel(),id);
                if(plungers==null)return;
                next=new State(player,plungers,lifetime);
            }
            // A different, distant request cannot replace a live admitted owner.
            if (previous != null && previous.active && !near(player, next)) return;
            ((Owner)player).skyweave$ropeFlight(next);
        }
        blocked(player);
    }

    public static boolean blocked(ServerPlayer player) {
        if (!player.server.isSameThread()) return false;
        var state = current(player);
        if (state == null) return false;
        // A request may precede the native accepted snap/movement packet. Keep it
        // pending, without changing flight, until the actual actor is near the rope.
        if (!state.active && near(player, state)) {
            state.active = true;
            if (OptionalIntegrations.enabled(Feature.PARACHUTIST_SAFE_LANDING)) WingsuitLanding.retire(player);
        }
        return state.active;
    }

    public static void retire(ServerPlayer player) {
        if (player instanceof Owner owner) owner.skyweave$ropeFlight(null);
    }

    private static State current(ServerPlayer player) {
        if (!(player instanceof Owner owner)) return null;
        var state = owner.skyweave$ropeFlight();
        if (state == null) return null;
        int elapsed = ServerChainConveyorHandler.ticks - state.refreshedAt;
        if (!connected(player) || state.level != player.serverLevel() || state.connection != player.connection
                || elapsed < 0 || elapsed >= state.lifetime
                || ServerChainConveyorHandler.hangingPlayers.getInt(player.getUUID()) <= 0
                || !currentSource(state)) {
            retire(player); return null;
        }
        return state;
    }

    private static boolean currentSource(State state) {
        if(state.plungers!=null)return state.plungers.valid(state.level);
        var manager=ServerLevelRopeManager.getOrCreate(state.level);
        return manager!=null && manager.getStrand(state.rope.getUUID())==state.rope && state.rope.isActive()
                && matches(state.level,state.rope,RopeAttachmentPoint.START,state.start)
                && matches(state.level,state.rope,RopeAttachmentPoint.END,state.end);
    }

    private static boolean connected(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && player.connection != null
                && player.connection.player == player && player.connection.getConnection().isConnected();
    }

    private record Endpoint(RopeAttachment attachment, SmartBlockEntity blockEntity, Object body) {}

    private static Endpoint endpoint(ServerLevel level, ServerRopeStrand rope, RopeAttachmentPoint point) {
        var attachment = rope.getAttachment(point);
        if (attachment == null) return null;
        var body = attachment.subLevelID() == null ? null
                : SubLevelContainer.getContainer(level).getSubLevel(attachment.subLevelID());
        if (attachment.subLevelID() != null && body == null) return null;
        var owner = connector(level, attachment, rope);
        return owner == null ? null : new Endpoint(attachment, owner, body);
    }

    private static boolean matches(ServerLevel level, ServerRopeStrand rope, RopeAttachmentPoint point, Endpoint expected) {
        var attachment = rope.getAttachment(point);
        if (attachment != expected.attachment) return false;
        if (attachment.subLevelID() != null
                && SubLevelContainer.getContainer(level).getSubLevel(attachment.subLevelID()) != expected.body) return false;
        return connector(level, attachment, rope) == expected.blockEntity;
    }

    private static SmartBlockEntity connector(ServerLevel level, RopeAttachment attachment, ServerRopeStrand rope) {
        var pos = attachment.blockAttachment();
        // Native getBlockEntity may request a chunk. Inspect only existing chunks
        // and block entities; Sable delegates getChunkNow to its loaded plot view.
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !(chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK) instanceof SmartBlockEntity owner)
                || owner.isRemoved()) return null;
        var holder = owner.getBehaviour(RopeStrandHolderBehavior.TYPE);
        return holder != null && holder.getAttachedStrand() == rope ? owner : null;
    }

    private static boolean near(ServerPlayer player, State state) {
        var eye = player.getEyePosition();
        // Pinned hover uses block reach +1 and accepts a radius up to two.
        // Farther producer requests remain pending until native movement arrives.
        double range = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) + 3;
        return state.plungers!=null ? state.plungers.near(eye,range)
                : RopeReach.near(state.rope.getPoints(), eye.x, eye.y, eye.z, range);
    }
}
