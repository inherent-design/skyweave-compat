/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.construction;

import io.github.mortuusars.chalk.world.chalk.MarkDrawingContext;
import io.github.mortuusars.chalk.world.item.MarkDrawable;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Revalidate the delayed symbol choice before native drawing can replace a block or spend chalk. */
public final class ChalkSymbolCommit {
    public static java.util.function.BiPredicate<ServerPlayer,MarkDrawingContext> targetAllowed=(actor,context)->true;

    public static boolean admit(PacketFlow flow, Player player, MarkDrawingContext context) {
        if (flow != PacketFlow.SERVERBOUND || !(player instanceof ServerPlayer actor) || actor.isSpectator()) return false;
        var level = actor.serverLevel(); var mark = context.markPos(); var surface = context.surfacePos();
        var click = context.clickLocation();
        if (!Double.isFinite(click.x) || !Double.isFinite(click.y) || !Double.isFinite(click.z)
                || level.isOutsideBuildHeight(mark) || level.isOutsideBuildHeight(surface)
                || !level.getWorldBorder().isWithinBounds(mark) || !level.getWorldBorder().isWithinBounds(surface)
                || !level.hasChunkAt(mark) || !level.hasChunkAt(surface)) return false;
        var held = actor.getItemInHand(context.hand());
        return !held.isEmpty() && held.getItem() instanceof MarkDrawable drawable
                && actor.canInteractWithBlock(mark, 1) && actor.canInteractWithBlock(surface, 1)
                && level.mayInteract(actor, surface) && level.mayInteract(actor, mark)
                && actor.mayUseItemAt(surface, context.markFacing(), held)
                && targetAllowed.test(actor, context) && drawable.canDrawMark(actor, context);
    }

    private ChalkSymbolCommit() {}
}
