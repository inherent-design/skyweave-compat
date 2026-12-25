/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.world.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.*;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Only for isolated clones of the C11 seed 42 writer. Two independent native player menus. */
final class PrisonStoresProbe {
    private static final BlockPos CHEST=new BlockPos(159,115,743), BARREL=new BlockPos(147,85,744);
    private static final TicketType<UUID> HOLD=TicketType.create("prison_stores",UUID::compareTo,260);
    private final UUID id=UUID.randomUUID();
    private final boolean read=Boolean.getBoolean("neighbors.probe.prisonSpatialReopen");
    private final Path report=Path.of(System.getProperty("neighbors.probe.prisonSpatial"),"prison-spatial-proof.json");
    private final JsonObject result=new JsonObject();
    private ServerLevel level;
    private JourneyPlayer first,peer;
    private int tick;
    private boolean held,done;

    PrisonStoresProbe() {
        if(Files.exists(report)) throw new IllegalArgumentException("Retained report");
        result.addProperty("passed",false);
        result.addProperty("mode",read?"reopen":"write");
        result.addProperty("pid",ProcessHandle.current().pid());
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e)->level=e.getServer().getLevel(PrisonContent.DIMENSION));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e)->{
            if(level==null || done) return;
            try {
                if(++tick==1) {
                    require(level.getSeed()==42 && level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g
                            && g.profile.construction().orElseThrow().version()==11,"wrong store fixture");
                    level.getChunkSource().addRegionTicket(HOLD,new ChunkPos(CHEST),2,id);
                    held=true;
                }
                if(tick>220) throw new IllegalStateException("No converted pair at "+level.getBlockState(CHEST)+" "+level.getBlockState(BARREL));
                if(level.getChunkSource().getChunkNow(9,46)==null) return;
                if(!GeneratedActions.convertedChest(level.getBlockState(CHEST)) ||
                        !GeneratedActions.convertedBarrel(level.getBlockState(BARREL))) return;
                if(first==null) {
                    first=login("StoreOne",1);
                    if(!read) first.arrange("skyweave prison enter court 213 97 726");
                    return;
                }
                if(first.serverLevel()!=level) return;
                if(peer==null) {
                    move(first,CHEST);
                    peer=login("StoreTwo",2);
                    if(!read) peer.arrange("skyweave prison enter court 213 97 726");
                    return;
                }
                if(peer.serverLevel()!=level) return;
                result.addProperty("bothInside",true);
                for(var site:List.of(CHEST,BARREL)) verify(site);
                result.addProperty("passed",true);
            } catch(Throwable failure) {
                result.addProperty("error",failure.toString());
                failure.printStackTrace();
            }
            done=true;
            try {
                if(first!=null) first.logOut();
                if(peer!=null) peer.logOut();
            } finally {
                if(held) level.getChunkSource().removeRegionTicket(HOLD,new ChunkPos(CHEST),2,id);
                level.getServer().halt(false);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e)->{
            result.addProperty("actualServerStopped",true);
            result.addProperty("tick",tick);
            try { Files.writeString(report,result.toString(),StandardOpenOption.CREATE_NEW); }
            catch(Exception ex) { throw new IllegalStateException(ex); }
        });
    }

    private JourneyPlayer login(String name,int key) {
        var player=JourneyPlayer.login(level.getServer(),name,new UUID(42,key));
        player.endArrangement();
        player.setNoGravity(true);
        player.drain();
        return player;
    }

    private Direction move(JourneyPlayer actor,BlockPos at) {
        var feet=Arrays.stream(new Direction[]{Direction.WEST,Direction.NORTH,Direction.EAST,Direction.SOUTH})
                .map(at::relative).filter(p->level.isEmptyBlock(p)&&level.isEmptyBlock(p.above())
                        && level.getBlockState(p.below()).isFaceSturdy(level,p.below(),Direction.UP)).findFirst().orElseThrow();
        require(actor.serverLevel()==level,"expected Prison before positioning");
        actor.teleportTo(feet.getX()+.5,feet.getY(),feet.getZ()+.5);
        level.getChunkSource().move(actor);
        actor.drain();
        actor.endArrangement();
        require(actor.canInteractWithBlock(at,1),"outside reach at "+actor.position());
        require(GeneratedActions.owns(level,at,level.getBlockState(at)),"invalid claim at "+at);
        return Direction.getNearest(feet.getX()-at.getX(),0,feet.getZ()-at.getZ());
    }

    private AbstractContainerMenu open(JourneyPlayer actor,BlockPos at) {
        var face=move(actor,at);
        var hit=new BlockHitResult(Vec3.atCenterOf(at).relative(face,.5),face,at,false);
        actor.gameMode.useItemOn(actor,level,actor.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        var menu=actor.containerMenu;
        require(menu!=actor.inventoryMenu && menu.slots.size()==63 && menu.stillValid(actor)
                && ((StationUse.BoundMenu)menu).prison$station()!=null && StationUse.permits(menu,actor)
                && !StationUse.permits(menu,actor==first?peer:first),"personal menu unavailable at "+at);
        return menu;
    }

    private void verify(BlockPos pos) {
        var row=new JsonObject();
        result.add(pos==CHEST?"chest":"barrel",row);
        row.addProperty("block",level.getBlockState(pos).toString());
        for(var player:List.of(first,peer)) {
            var menu=open(player,pos);
            var marker=player==first?Items.COBBLESTONE:Items.DIRT;
            var slot=menu.getSlot(0);
            if(!read) {
                require(!slot.getItem().is(Items.COBBLESTONE),"shared inventory");
                slot.set(new ItemStack(marker,7));
                player.closeContainer();
                menu=open(player,pos);
            }
            require(menu.getSlot(0).getItem().is(marker)&&menu.getSlot(0).getItem().getCount()==7,"personal marker lost");
            player.closeContainer();
        }
        row.addProperty("personal",true);
        if(!read) return;
        var menu=open(first,pos);
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        var old=Objects.requireNonNull(chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK));
        var replacement=Objects.requireNonNull(BlockEntity.loadStatic(pos,level.getBlockState(pos),
                old.saveWithFullMetadata(level.registryAccess()),level.registryAccess()));
        try {
            chunk.removeBlockEntity(pos);
            chunk.setBlockEntity(replacement);
            var before=first.getInventory().save(new net.minecraft.nbt.ListTag());
            require(!StationUse.permits(menu,first)&&menu.quickMoveStack(first,0).isEmpty(),"stale direct transfer");
            first.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId,menu.getStateId(),
                    0,0,ClickType.QUICK_MOVE,ItemStack.EMPTY,new Int2ObjectOpenHashMap<>()));
            require(before.equals(first.getInventory().save(new net.minecraft.nbt.ListTag()))
                    && menu.getSlot(0).getItem().getCount()==7,"stale packet transfer");
            row.addProperty("revoked",true);
        } finally {
            first.closeContainer();
            chunk.removeBlockEntity(pos);
            old.clearRemoved();
            chunk.setBlockEntity(old);
        }
        var fresh=open(first,pos);
        require(!fresh.quickMoveStack(first,0).isEmpty() && fresh.getSlot(0).getItem().isEmpty(),"valid transfer refused");
        first.closeContainer();
        row.addProperty("transfer",true);
    }
    private static void require(boolean value,String message) {
        if(!value) throw new IllegalStateException(message);
    }
}
