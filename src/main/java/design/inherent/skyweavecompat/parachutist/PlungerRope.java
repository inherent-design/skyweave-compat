/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.simulated_team.simulated.content.entities.launched_plunger.LaunchedPlungerEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Snapshot of two real, reciprocally linked and anchored native projectile sources. */
final class PlungerRope {
    private final Anchor first, second;

    private PlungerRope(Anchor first, Anchor second) { this.first=first; this.second=second; }

    static PlungerRope capture(ServerLevel level, UUID id) {
        if (!(level.getEntity(id) instanceof LaunchedPlungerEntity a)) return null;
        var b=a.getOther();
        if (b==null || a==b || !linked(a,b)) return null;
        var first=Anchor.capture(level,a);var second=Anchor.capture(level,b);
        return first==null || second==null ? null : new PlungerRope(first,second);
    }

    boolean contains(UUID id) { return first.source.getUUID().equals(id) || second.source.getUUID().equals(id); }

    boolean valid(ServerLevel level) {
        return first.valid(level) && second.valid(level) && linked(first.source,second.source);
    }

    boolean near(Vec3 eye, double range) {
        var a=first.worldPoint();var b=second.worldPoint();
        return RopeReach.near(List.of(new Vector3d(a.x,a.y,a.z),new Vector3d(b.x,b.y,b.z)),eye.x,eye.y,eye.z,range);
    }

    private static boolean linked(LaunchedPlungerEntity a, LaunchedPlungerEntity b) {
        return b.getUUID().equals(a.getData(LaunchedPlungerEntity.OTHER_PLUNGER).orElse(null))
                && a.getUUID().equals(b.getData(LaunchedPlungerEntity.OTHER_PLUNGER).orElse(null))
                && a.getOther()==b && b.getOther()==a;
    }

    private record Anchor(LaunchedPlungerEntity source, Entity owner, BlockPos block, Direction direction, SubLevel body) {
        static Anchor capture(ServerLevel level, LaunchedPlungerEntity source) {
            if(!live(level,source))return null;
            var owner=source.getOwner();var block=source.getData(LaunchedPlungerEntity.PLUNGED_BLOCK_POS);
            var direction=source.getData(LaunchedPlungerEntity.PLUNGED_DIRECTION);
            if(owner==null || block==null || direction==null)return null;
            var body=Sable.HELPER.getContaining(level,block);
            var anchor=new Anchor(source,owner,block,direction,body);
            return anchor.valid(level)?anchor:null;
        }

        boolean valid(ServerLevel level) {
            if(!live(level,source) || source.getOwner()!=owner || owner.isRemoved() || !owner.isAlive() || owner.level()!=level
                    || source.getData(LaunchedPlungerEntity.PLUNGED_BLOCK_POS)!=block
                    || source.getData(LaunchedPlungerEntity.PLUNGED_DIRECTION)!=direction
                    || Sable.HELPER.getContaining(source)!=body || Sable.HELPER.getContaining(level,block)!=body)return false;
            var container=SubLevelContainer.getContainer(level);
            if(body==null ? container.inBounds(block) : body.isRemoved() || container.getSubLevel(body.getUniqueId())!=body)return false;
            // Match the original anchor's non-air test, through existing chunks
            // only. A stale cached peer or a missing plot cannot authorize stow.
            var chunk=level.getChunkSource().getChunkNow(block.getX()>>4,block.getZ()>>4);
            return chunk!=null && !chunk.getBlockState(block).isAir();
        }

        Vec3 worldPoint() {
            var local=source.getAttachmentPos();
            return body==null?local:body.logicalPose().transformPosition(local);
        }

        private static boolean live(ServerLevel level, LaunchedPlungerEntity source) {
            var pos=source.position();
            return source.level()==level && !source.isRemoved() && source.isPlunged()
                    && Double.isFinite(pos.x) && Double.isFinite(pos.y) && Double.isFinite(pos.z)
                    && level.getEntity(source.getUUID())==source;
        }
    }
}
