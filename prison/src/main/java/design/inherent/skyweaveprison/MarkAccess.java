/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;

/** Live Prison navigation input only. A delayed selection can outlive
 * a player replacement or a dimension transition. No mark data is owned here. */
public final class MarkAccess {
    private MarkAccess() {}

    public static boolean current(Player actor, LevelAccessor level) {
        if (actor == null || actor.level() != level || !actor.level().dimension().equals(PrisonContent.DIMENSION)
                || !actor.isAlive() || actor.isRemoved() || actor.isSpectator() || actor.isSleeping()) return false;
        if (actor.level().isClientSide()) return true;
        return actor instanceof ServerPlayer player && !player.isChangingDimension()
                && player.connection != null && player.connection.getConnection().isConnected()
                && player.server.getPlayerList().getPlayer(player.getUUID()) == player
                && player.serverLevel().getEntity(player.getUUID()) == player;
    }

    public static boolean nearby(Player actor, LevelAccessor level, BlockPos pos) {
        if (!current(actor, level)) return false;
        var world = actor.level();
        return !world.isOutsideBuildHeight(pos) && world.getWorldBorder().isWithinBounds(pos)
                && actor.canInteractWithBlock(pos, 1)
                && world.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)
                && world.mayInteract(actor, pos);
    }
}
