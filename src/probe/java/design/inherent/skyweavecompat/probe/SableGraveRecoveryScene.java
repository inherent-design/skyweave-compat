/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.b1n_ry.yigd.components.GraveComponent;
import design.inherent.skyweavecompat.recovery.ShipGraves;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintConfiguration;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Actual pinned Sable deck; the native collision engine must establish support itself. */
final class SableGraveRecoveryScene implements GraveRecoverySessionProbe.GraveRecoveryScene {
    private ServerSubLevel ship;

    @Override public void arrange(ServerPlayer actor) {
        var level = actor.serverLevel();
        level.setChunkForced(0, 0, true);
        var blocks = new ArrayList<BlockPos>();
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) blocks.add(new BlockPos(x, 100, z));
        ship = SubLevelAssemblyHelper.assembleBlocks(level, new BlockPos(0, 100, 0), blocks, BoundingBox3i.from(blocks));
        var center = ship.getPlot().getCenterBlock();
        var world = ship.logicalPose().transformPosition(center.getCenter());
        SubLevelContainer.getContainer(level).physicsSystem().getPipeline().addConstraint(ship, null,
                new FixedConstraintConfiguration(new Vector3d(center.getX() + .5, center.getY() + .5, center.getZ() + .5),
                        new Vector3d(world.x, world.y, world.z), new Quaterniond(ship.logicalPose().orientation()).conjugate()));
        var feet = ship.logicalPose().transformPosition(Vec3.atBottomCenterOf(center.above()));
        actor.connection.teleport(feet.x, feet.y + .5, feet.z, 0, 0);
    }

    @Override public boolean supported(ServerPlayer actor) {
        return actor.onGround() && Sable.HELPER.getTrackingSubLevel(actor) == ship
                && actor.getPersistentData().contains("skyweave_compat:deck_support");
    }

    @Override public Vec3 claimPoint(GraveComponent grave) {
        var anchor = ShipGraves.anchor(grave);
        if (anchor == null || !ship.getUniqueId().equals(anchor.construct()))
            throw new AssertionError("Selected construct grave did not retain its actual native support identity");
        return ShipGraves.worldCenter(grave);
    }
}
