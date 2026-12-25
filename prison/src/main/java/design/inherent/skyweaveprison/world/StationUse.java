/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import design.inherent.skyweaveprison.PrisonContent;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Ephemeral authority for exactly one open native menu. No extra inventory,
 * generation, persistent ticket or synthetic station is created here. */
public final class StationUse {
    private final ServerLevel level;
    private final ServerPlayer actor;
    private final BlockPos pos;
    private final ActionKind original;
    private BlockEntity grid;
    private FurnaceBlockEntity furnace;
    private BlockEntity storage;
    private boolean dispatchDenied;
    private final SpatialPrisonGenerator generator;

    private StationUse(ServerLevel level,ServerPlayer actor,BlockPos pos,ActionKind original) {
        this.level=level;
        this.actor=actor;
        this.pos=pos.immutable();
        this.original=original;
        this.generator=original==ActionKind.NONE ? null : (SpatialPrisonGenerator)level.getChunkSource().getGenerator();
    }

    public interface BoundMenu {
        void prison$bind(StationUse use);
        StationUse prison$station();
    }

    public static StationUse capture(ServerPlayer actor,Level world,BlockPos target) {
        if (!PrisonContent.active() || !(world instanceof ServerLevel level)
                || !level.dimension().equals(PrisonContent.DIMENSION)
                || actor.isCreative() && actor.hasPermissions(2)) return null;
        // Null is ordinary native use. A rejected protected attempt remains
        // bound to a refusing context if another provider still opens a menu.
        var denied=new StationUse(level,actor,target,ActionKind.NONE);
        if(!actor.server.isSameThread() || actor.server.getPlayerList().getPlayer(actor.getUUID())!=actor
                || actor.level()!=world || !actor.isAlive()) {
            denied.dispatchDenied=true;
            return denied;
        }
        if(!(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g) || !g.furnished())
            return null;
        var state=loaded(level,target);
        if(state==null || !GeneratedActions.menu(state))return null;
        if(GeneratedActions.awaitingConversion(g,state)) {
            denied.dispatchDenied=true;
            return denied;
        }
        var chunk=level.getChunkSource().getChunkNow(target.getX()>>4,target.getZ()>>4);
        var original=GeneratedActions.authorized(level,target,state);
        if(!original.menu()) {
            // Event listeners can eagerly create a missing native entity.
            // Refuse that broken station before dispatch, not after a menu opens.
            // An intact unclaimed surface still follows normal Chalk/item routing.
            denied.dispatchDenied=!GeneratedActions.backed(chunk,target,state);
            return denied;
        }
        var use=new StationUse(level,actor,target,original);
        if(original==ActionKind.FURNACE) {
            if(chunk==null || (use.furnace=GeneratedActions.furnace(chunk,target))==null)return denied;
        } else if(original.storage()) {
            if(chunk==null || (use.storage=GeneratedActions.storage(chunk,target,state))==null)return denied;
        } else if(GeneratedActions.convertedTable(state)) {
            if(chunk==null || (use.grid=WorkbenchTable.grid(chunk,target,state))==null)return denied;
        }
        return use;
    }

    /** The actual block-use call owns a possible native conversion. Never
     * retry a canceled use, manufacture a menu or restore a missing claim. */
    public static InteractionResult open(StationUse use,ServerPlayer actor,InteractionHand hand,
                                         Supplier<InteractionResult> nativeUse) {
        if(use!=null && use.dispatchDenied)return InteractionResult.PASS;
        var before=actor.containerMenu;
        boolean allow=use!=null && use.actor==actor && use.original==ActionKind.CRAFT && use.grid==null
                && hand==InteractionHand.MAIN_HAND && before==actor.inventoryMenu && use.inReach()
                && !actor.isShiftKeyDown() && !actor.isSpectator();
        var conversion=allow ? WorkbenchUse.start(actor,use.level,use.pos) : null;
        var result=WorkbenchUse.run(conversion,nativeUse);
        if (conversion!=null) use.grid=conversion.grid();
        var opened=actor.containerMenu;
        if (use!=null && opened!=before && opened!=actor.inventoryMenu) {
            ((BoundMenu)opened).prison$bind(use);
            if (!use.current(opened,actor)) actor.closeContainer();
        }
        return result;
    }

    private boolean inReach() {
        return actor.level()==level && actor.isAlive() && actor.canInteractWithBlock(pos,1);
    }

    private static BlockState loaded(ServerLevel level,BlockPos pos) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk==null ? null : chunk.getBlockState(pos);
    }

    /** A provider can override stillValid without calling a vanilla superclass.
     * Callers must also retain the provider's native validity decision. */
    public static boolean permits(AbstractContainerMenu menu,Player player) {
        var station=((BoundMenu)menu).prison$station();
        return station==null || station.current(menu,player);
    }

    /** Direct menu calls can bypass both the packet listener and clicked.
     * Leave ordinary menus alone. A bound action needs both decisions. */
    public static boolean mayAct(AbstractContainerMenu menu,Player player) {
        var station=((BoundMenu)menu).prison$station();
        return station==null || !player.isSpectator() && station.current(menu,player) && menu.stillValid(player);
    }

    public boolean current(AbstractContainerMenu menu,Player player) {
        if(original==ActionKind.NONE || player!=actor || !actor.server.isSameThread()
                || actor.server.getPlayerList().getPlayer(actor.getUUID())!=actor
                || !PrisonContent.active() || player.containerMenu!=menu || !inReach()
                || level.getChunkSource().getGenerator()!=generator)return false;
        // The level's plan is immutable. Never replan a district during a
        // menu tick. Recheck the live claim and native state on every action.
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (!GeneratedActions.claimed(chunk,pos) || WorkbenchUse.pending(level,pos)) return false;
        var state=chunk.getBlockState(pos);
        var kind=GeneratedActions.kind(state);
        if (!original.matchesPlan(kind)) return false;
        if(kind.storage())
            return storage!=null && chunk.getBlockEntities().get(pos)==storage
                    && !storage.isRemoved() && storage.getLevel()==level;
        if (kind==ActionKind.WORKBENCH) return grid!=null && grid==WorkbenchTable.grid(chunk,pos,state);
        // Lighting changes the state, never the inventory. A provider opening a
        // different menu or redirecting even just the result slot must fail closed.
        if (kind==ActionKind.FURNACE) {
            if (furnace==null || furnace!=GeneratedActions.furnace(chunk,pos)
                    || !(menu instanceof FurnaceMenu) || menu.slots.size()<3) return false;
            for (int i=0;i<3;i++) {
                var slot=menu.getSlot(i);
                if (slot.container!=furnace || slot.getContainerSlot()!=i) return false;
            }
        }
        return grid==null;
    }

    private static final ThreadLocal<StationUse> WEAR=new ThreadLocal<>();

    public <T> T anvilClick(Supplier<T> click) {
        var previous=WEAR.get();
        WEAR.set(this);
        try { return click.get(); }
        finally {
            if (previous==null) WEAR.remove();
            else WEAR.set(previous);
        }
    }

    static boolean wearing(ServerLevel level,BlockPos pos) {
        var use=WEAR.get();
        return use!=null && use.level==level && use.pos.equals(pos);
    }
}
