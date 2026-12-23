/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Passive measurements from the loaded room. Only the first stall has a
 * player crosshair check. The second approach is a block collision query. */
final class PrisonRestroomSurvey {
    private PrisonRestroomSurvey() {}

    static JsonObject observe(Player player) {
        var level = player.level();
        var result = new JsonObject();
        // Include the collision iterator's margin. Do not request absent terrain.
        for (int x : new int[]{248, 259}) {
            if (!level.hasChunkAt(new BlockPos(x, 55, 740))) {
                result.addProperty("missingChunkAtX", x);
                return result;
            }
        }
        var approaches = new JsonArray();
        result.add("approaches", approaches);
        sweep(player, approaches, 252, 742, 4, 0);
        var stalls = new JsonArray();
        result.add("stalls", stalls);
        for (int x : new int[]{252, 256}) {
            sweep(player, approaches, x, 742, 0, -2);
            stalls.add(stall(player, new BlockPos(x, 55, 739)));
        }
        var partitions = new JsonArray();
        result.add("partitions", partitions);
        for (int x : new int[]{251, 255, 258}) {
            for (int y = 55; y <= 57; y++) for (int z = 739; z <= 741; z++) {
                var pos = new BlockPos(x, y, z);
                var state = level.getBlockState(pos);
                if (state.is(Blocks.SMOOTH_QUARTZ) && state.isCollisionShapeFullBlock(level, pos))
                    partitions.add(pos.toShortString());
            }
        }
        return result;
    }

    private static void sweep(Player player, JsonArray rows, int x, int z, int dx, int dz) {
        var level = player.level();
        var row = new JsonObject();
        rows.add(row);
        var start = new BlockPos(x, 55, z);
        row.addProperty("from", start.toShortString());
        row.addProperty("to", start.offset(dx, 0, dz).toShortString());
        var body = new AABB(x+.2, 55, z+.2, x+.8, 56.8, z+.8).expandTowards(dx, 0, dz);
        row.addProperty("clear", !level.getBlockCollisions(player, body).iterator().hasNext());
        var floor = new JsonArray();
        row.add("drySupport", floor);
        for (int i = 0; i <= Math.abs(dx)+Math.abs(dz); i++) {
            var feet = start.offset(i*Integer.signum(dx), 0, i*Integer.signum(dz));
            var below = feet.below();
            if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                    && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty())
                floor.add(below.toShortString());
        }
    }

    static Direction facing(BlockState state) {
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? state.getValue(BlockStateProperties.HORIZONTAL_FACING)
                : state.hasProperty(BlockStateProperties.FACING) ? state.getValue(BlockStateProperties.FACING) : null;
    }

    private static JsonObject stall(Player player, BlockPos pos) {
        var level = player.level();
        var state = level.getBlockState(pos);
        var row = new JsonObject();
        row.addProperty("at", pos.toShortString());
        row.addProperty("block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        var facing = facing(state);
        row.addProperty("facing", facing == null ? "absent" : facing.getName());

        // Record the actual outline at three depths from the wall, without
        // assuming that the outline and the rendered model are identical.
        row.add("outline", outline(player, pos, state));
        // Compare the opposite state in memory. No block, neighbor or
        // block entity in the room is changed by this control.
        if (facing == Direction.SOUTH || facing == Direction.NORTH) {
            var property = state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                    ? BlockStateProperties.HORIZONTAL_FACING : BlockStateProperties.FACING;
            var opposite = facing.getOpposite();
            row.add(opposite.getName()+"Outline", outline(player, pos, state.setValue(property, opposite)));
            row.addProperty("unchanged", state == level.getBlockState(pos));
        }
        var eye = new Vec3(pos.getX()+.5, 56.62, 742.5);
        var end = eye.add(0, -4*Math.tan(Math.toRadians(22)), -4);
        var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.BLOCK) {
            row.addProperty("firstHit", hit.getBlockPos().toShortString());
            row.addProperty("face", hit.getDirection().getName());
            row.addProperty("depth", hit.getLocation().z-pos.getZ());
            row.addProperty("height", hit.getLocation().y-pos.getY());
        }
        return row;
    }

    private static JsonArray outline(Player player, BlockPos pos, BlockState state) {
        var shape = state.getShape(player.level(), pos, CollisionContext.of(player));
        var profile = new JsonArray();
        for (double depth : new double[]{.125, .5, .875}) {
            var from = new Vec3(pos.getX()+.5, pos.getY()+2, pos.getZ()+depth);
            var hit = shape.clip(from, from.add(0, -2, 0), pos);
            profile.add(hit == null ? -1 : hit.getLocation().y-pos.getY());
        }
        return profile;
    }
}
