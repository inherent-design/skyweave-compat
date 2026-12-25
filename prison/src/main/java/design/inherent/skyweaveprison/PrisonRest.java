/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.mixin.BedChecks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;

/** Rest in the labyrinth never votes for dawn or writes a return address. */
public final class PrisonRest {
    private PrisonRest() {}
    private static final ResourceLocation BAG=ResourceLocation.parse("travelersbackpack:gray_sleeping_bag");

    public static boolean active(Level level) {
        return PrisonContent.active() && level.dimension().equals(PrisonContent.DIMENSION)
                && level.dimensionType().bedWorks();
    }

    static boolean allowed(BlockState state) {
        return state.getBlock().getClass()==BedBlock.class ||
                state.getBlock() instanceof BedBlock && BAG.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    static void spawn(PlayerSetSpawnEvent event) {
        if(!event.getSpawnLevel().equals(PrisonContent.DIMENSION) || event.getNewSpawn()==null
                || !(event.getEntity().level() instanceof ServerLevel level) || !active(level)) return;
        // Backpack can pass forced=true before startSleepInBed, even when rest fails.
        var pos=event.getNewSpawn();
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if(chunk!=null && chunk.getBlockState(pos).getBlock() instanceof BedBlock) event.setCanceled(true);
    }

    static boolean retryDimensionCheck(BedSleepingProblem vanilla, BedSleepingProblem current) {
        return vanilla==BedSleepingProblem.NOT_POSSIBLE_HERE && current==vanilla;
    }

    static void sleep(CanPlayerSleepEvent event) {
        var actor=event.getEntity();
        var level=actor.serverLevel();
        if(!active(level) || !retryDimensionCheck(event.getVanillaProblem(),event.getProblem())
                 || !allowed(event.getState())) return;
        // The non-natural dimension check returns before the vanilla safety checks.
        // Run those skipped checks only. Preserve the original event and other denials.
        BlockPos head=event.getPos();
        var state=event.getState();
        var facing=state.getValue(BedBlock.FACING);
        var foot=head.relative(facing.getOpposite());
        var checks=(BedChecks)actor;
        if(!actor.isAlive() || actor.isSleeping() || actor.isSpectator()
                || state.getValue(BedBlock.PART)!=BedPart.HEAD || state.getValue(BedBlock.OCCUPIED)) return;
        if(!checks.prison$inRange(head,facing)) {
            event.setProblem(BedSleepingProblem.TOO_FAR_AWAY);
            return;
        }
        var chunk=level.getChunkSource().getChunkNow(foot.getX()>>4,foot.getZ()>>4);
        if(chunk==null || chunk.getBlockState(foot)!=state.setValue(BedBlock.PART,BedPart.FOOT)
                || checks.prison$blocked(head,facing)) {
            event.setProblem(BedSleepingProblem.OBSTRUCTED);
            return;
        }
        var center=Vec3.atBottomCenterOf(head);
        if(!actor.isCreative() && !level.getEntitiesOfClass(Monster.class,
                new AABB(center,center).inflate(8,5,8),monster->monster.isPreventingPlayerRest(actor)).isEmpty()) {
            event.setProblem(BedSleepingProblem.NOT_SAFE);
            return;
        }
        event.setProblem(null);
    }
}
