/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.prison;

import design.inherent.skyweavecompat.construction.ChalkSymbolCommit;
import design.inherent.skyweaveprison.MarkAccess;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonHooks;
import io.github.mortuusars.chalk.network.packet.serverbound.DestroyMarkServerboundPacket;
import io.github.mortuusars.chalk.world.block.MarkBlock;
import io.github.mortuusars.chalk.world.chalk.MarkDrawingContext;
import io.github.mortuusars.chalk.world.item.MarkDrawable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Only the selected provider draws or stores face data. This adapter never
 * places a block, spends a tool or fabricates a symbol selection. */
public final class PrisonChalk implements PrisonHooks.Marks {
    private PrisonChalk() {}

    public static void register() {
        var bridge=new PrisonChalk();
        PrisonHooks.marks=bridge;
        ChalkSymbolCommit.targetAllowed=(actor,context)->!actor.level().dimension().equals(PrisonContent.DIMENSION)
                || MarkAccess.current(actor,actor.level()) && bridge.target(actor,context);
    }

    @Override public boolean mark(BlockState state) { return state.getBlock() instanceof MarkBlock; }

    /** Only authorize a current local mark. Chalk still chooses and removes the face. */
    public static boolean allowErasure(Object packet, PacketFlow flow, Player actor) {
        if (actor==null) return false;
        if (!actor.level().dimension().equals(PrisonContent.DIMENSION)) return true;
        if (flow != PacketFlow.SERVERBOUND || !(actor instanceof ServerPlayer player)
                || !player.server.isSameThread()
                || !(packet instanceof DestroyMarkServerboundPacket(BlockPos at, Direction face))
                || at==null || face==null) return false;
        var level=player.serverLevel();
        if (!MarkAccess.nearby(player,level,at)) return false;
        var chunk=level.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
        if (chunk==null || !(chunk.getBlockState(at).getBlock() instanceof MarkBlock)) return false;
        return MarkAccess.nearby(player,level,at.relative(face.getOpposite()));
    }

    private static boolean tool(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof MarkDrawable && !(stack.getItem() instanceof BlockItem);
    }

    private boolean target(Player actor,MarkDrawingContext context) {
        var level=actor.level();
        var pos=context.markPos();
        return tool(actor.getItemInHand(context.hand()))
                && pos.equals(context.surfacePos().relative(context.markFacing()))
                && (level.getBlockState(pos).isAir() || mark(level.getBlockState(pos)));
    }

    @Override public boolean draw(PlayerInteractEvent.RightClickBlock event) {
        var actor=event.getEntity();
        if (!tool(event.getItemStack()) || actor.level()!=event.getLevel()) return false;
        var hit=event.getHitVec();
        var surface=hit.getBlockPos();
        var face=hit.getDirection();
        var pos=surface.relative(face);
        if (!MarkAccess.nearby(actor,event.getLevel(),surface) || !MarkAccess.nearby(actor,event.getLevel(),pos)
                || !actor.mayUseItemAt(surface,face,event.getItemStack())) return false;
        var context=new MarkDrawingContext(event.getHand(),hit.getLocation(),pos,face);
        return target(actor,context) && ((MarkDrawable)event.getItemStack().getItem()).canDrawMark(actor,context);
    }

    @Override public boolean place(BlockEvent.EntityPlaceEvent event) {
        if (event instanceof BlockEvent.EntityMultiPlaceEvent || !(event.getEntity() instanceof Player actor)
                || !mark(event.getPlacedBlock()) || !MarkAccess.nearby(actor,event.getLevel(),event.getPos()))
            return false;
        var old=event.getBlockSnapshot().getState();
        return (old.isAir() || mark(old)) && (tool(actor.getMainHandItem()) || tool(actor.getOffhandItem()));
    }
}
