package design.inherent.skyweaveprison;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.TriState;
import net.minecraft.world.level.block.Blocks;
import design.inherent.skyweaveprison.world.GeneratedActions;
import design.inherent.skyweaveprison.world.WorkbenchUse;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.core.registries.BuiltInRegistries;

/** Dimension-scoped event boundaries. Foreign assembly/teleport bypasses need their own adapters. */
public final class PrisonProtection {
    private PrisonProtection() {}
    private static boolean prison(net.minecraft.world.level.LevelAccessor level) {
        return level instanceof Level l && l.dimension().equals(PrisonContent.DIMENSION);
    }
    private static boolean author(Player player) { return player!=null&&player.hasPermissions(2)&&player.isCreative(); }
    private static boolean grave(net.minecraft.world.level.block.state.BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("yigd","grave"));
    }
    private static boolean consumable(ItemStack stack) {
        return ProtectedUse.consumable(stack.getItem() instanceof BucketItem,stack.has(DataComponents.FOOD),
                stack.is(Items.POTION),stack.is(Items.SPLASH_POTION));
    }
    private static boolean workstation(PlayerInteractEvent.RightClickBlock event) {
        if(event.getLevel() instanceof ServerLevel level) {
            var actor=event.getEntity();
            if(!(actor instanceof net.minecraft.server.level.ServerPlayer player)
                    || !player.server.isSameThread() || player.server.getPlayerList().getPlayer(player.getUUID())!=player
                    || !player.isAlive() || player.level()!=level)return false;
            var chunk=level.getChunkSource().getChunkNow(event.getPos().getX()>>4,event.getPos().getZ()>>4);
            if(chunk==null)return false;
            var state=chunk.getBlockState(event.getPos());
            // Only Lootr's converted pot pays out on use. Never admit vanilla insertion.
            if(state.is(Blocks.DECORATED_POT) || !GeneratedActions.menu(state))return false;
            if(!(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g) || !g.furnished())
                return state.is(Blocks.BARREL);
            return !GeneratedActions.awaitingConversion(g,state) && player.canInteractWithBlock(event.getPos(),1) && GeneratedActions.owns(level,event.getPos(),state);
        }
        return GeneratedActions.menu(event.getLevel().getBlockState(event.getPos()));
    }
    // Direct destroyBlock calls fire the same break event without necessarily
    // passing through the packet's target checks. Never load a chunk for this.
    private static boolean removable(BlockEvent.BreakEvent event) {
        var actor=event.getPlayer();
        var pos=event.getPos();
        if (!(event.getLevel() instanceof ServerLevel level) || actor==null || actor.level()!=level
                || !actor.isAlive() || actor.isSpectator() || level.isOutsideBuildHeight(pos)
                || !actor.canInteractWithBlock(pos,1) || !level.mayInteract(actor,pos)) return false;
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk==null || chunk.getBlockState(pos)!=event.getState()) return false;
        var marks=PrisonHooks.marks;
        if (marks!=null && marks.mark(event.getState()))
            return MarkAccess.current(actor,level) && level.getWorldBorder().isWithinBounds(pos);
        return event.getState().is(Blocks.CRACKED_STONE_BRICKS)
                && GeneratedActions.owns(level,pos,event.getState());
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(PrisonRest::spawn);
        NeoForge.EVENT_BUS.addListener(PrisonRest::sleep);
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e)->{
            if(!prison(e.getLevel()) || author(e.getPlayer()) || grave(e.getState())) return;
            if (!removable(e)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.EntityPlaceEvent e)->{
            if (!prison(e.getLevel()) || e.getEntity() instanceof Player p && author(p)) return;
            if (grave(e.getPlacedBlock()) && e.getBlockSnapshot().getState().isAir()) return;
            if (PrisonHooks.marks==null || !PrisonHooks.marks.place(e)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.PistonEvent.Pre e)->{if(prison(e.getLevel()))e.setCanceled(true);});
        NeoForge.EVENT_BUS.addListener((BlockEvent.FluidPlaceBlockEvent e)->{if(prison(e.getLevel()))e.setCanceled(true);});
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e)->{if(prison(e.getLevel()))e.getAffectedBlocks().clear();});
        // A provider can consume the event and replace a vanilla table
        // before ordinary block use. Refuse unclaimed conversion up front.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                (PlayerInteractEvent.RightClickBlock e)->{
            if (!prison(e.getLevel()) || author(e.getEntity()) || !(e.getLevel() instanceof ServerLevel)) return;
            var state=e.getLevel().getBlockState(e.getPos());
            if (!state.is(Blocks.CRAFTING_TABLE) && !GeneratedActions.convertedTable(state)) return;
            // Admit the same standing table use that wins the regular
            // block-use decision, even with a drawing tool selected.
            if (!e.getEntity().isShiftKeyDown() && !e.getEntity().isSpectator()
                    && e.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND && workstation(e)) {
                if (state.getBlock()==Blocks.CRAFTING_TABLE) WorkbenchUse.admit(e);
                return;
            }
            if (PrisonHooks.marks!=null && PrisonHooks.marks.draw(e)) {
                e.setUseBlock(TriState.FALSE);
                return;
            }
            // A denied conversion must still let the client try ordinary air use.
            e.setCancellationResult(net.minecraft.world.InteractionResult.PASS);
            e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e)->{
            if(!prison(e.getLevel())||author(e.getEntity()))return;
            var state=e.getLevel().getBlockState(e.getPos());
            var marks=PrisonHooks.marks;
            if (marks!=null && marks.mark(state) && e.getItemStack().isEmpty()) {
                if (!MarkAccess.nearby(e.getEntity(),e.getLevel(),e.getPos())) {
                    e.setCanceled(true);
                    return;
                }
                e.setUseItem(TriState.FALSE);
                return;
            }
            boolean sneaking=e.getEntity().isShiftKeyDown();
            switch (ProtectedUse.route(grave(state),
                    !sneaking && (PrisonRest.active(e.getLevel()) && PrisonRest.allowed(state) || workstation(e)),sneaking,consumable(e.getItemStack()),
                    ()->marks!=null && marks.draw(e))) {
                case NATIVE -> { }
                case STATION -> e.setUseItem(TriState.FALSE);
                case DRAW -> e.setUseBlock(TriState.FALSE);
                case FALL_THROUGH -> {
                    // NeoForge returns PASS on both sides without onItemUseFirst,
                    // block activation or useOn. Never invoke use or debit here.
                    e.setUseBlock(TriState.FALSE);
                    e.setUseItem(TriState.FALSE);
                }
                case DENY -> e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e)->{
            if (!prison(e.getLevel()) || author(e.getEntity())) return;
            var stack=e.getItemStack();
            if (ProtectedUse.denyAirUse(stack.getItem() instanceof BucketItem,
                    stack.getItem() instanceof BlockItem,consumable(stack))) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((EntityTravelToDimensionEvent e)->{
            if((e.getDimension().equals(PrisonContent.DIMENSION)||e.getEntity().level().dimension().equals(PrisonContent.DIMENSION))
                    && (!(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)
                    || !PrisonServer.admitTravel(player,e.getDimension()))) e.setCanceled(true);
        });
    }
}
