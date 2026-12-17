package design.inherent.skyweaveprison;

import net.minecraft.server.level.ServerLevel;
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
    public static void register() {
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e)->{if(prison(e.getLevel())&&!author(e.getPlayer())&&!grave(e.getState()))e.setCanceled(true);});
        NeoForge.EVENT_BUS.addListener((BlockEvent.EntityPlaceEvent e)->{
            if(prison(e.getLevel())&&!(e.getEntity() instanceof Player p&&author(p))
                    &&!(grave(e.getPlacedBlock())&&e.getBlockSnapshot().getState().isAir()))e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.PistonEvent.Pre e)->{if(prison(e.getLevel()))e.setCanceled(true);});
        NeoForge.EVENT_BUS.addListener((BlockEvent.FluidPlaceBlockEvent e)->{if(prison(e.getLevel()))e.setCanceled(true);});
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e)->{if(prison(e.getLevel()))e.getAffectedBlocks().clear();});
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e)->{
            if(!prison(e.getLevel())||author(e.getEntity()))return;
            var state=e.getLevel().getBlockState(e.getPos());
            if(state.is(net.minecraft.world.level.block.Blocks.BARREL)&&!e.getEntity().isShiftKeyDown())e.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
            else if(!state.is(PrisonContent.NODE.get())&&!grave(state))e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e)->{
            if(prison(e.getLevel())&&!author(e.getEntity())&&(e.getItemStack().getItem() instanceof net.minecraft.world.item.BucketItem
                    ||e.getItemStack().getItem() instanceof net.minecraft.world.item.BlockItem))e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((EntityTravelToDimensionEvent e)->{
            if((e.getDimension().equals(PrisonContent.DIMENSION)||e.getEntity().level().dimension().equals(PrisonContent.DIMENSION))
                    &&!PrisonServer.crossingAuthorized(e.getEntity().getUUID()))e.setCanceled(true);
        });
    }
}
