/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.GeneratedActions;
import design.inherent.skyweaveprison.world.RoomDirectory;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import design.inherent.skyweaveprison.world.StationUse;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** Fresh, owned action worlds only. Never set contents or cook time on the furnace. */
final class PrisonForgeProbe {
    private static final BlockPos AT=new BlockPos(-173,115,-188);
    private static final BlockPos VISITOR=AT.north(2), PEER=VISITOR.east();
    private final PrisonActionProbe actions;
    private final ServerLevel level;
    private final JourneyPlayer first,second;
    private final String entry;
    private final boolean reader;
    private final JsonObject trace=new JsonObject();
    private final JsonArray ledger=new JsonArray();
    private FurnaceBlockEntity furnace;
    private FurnaceMenu menu;
    private int phase,lit;

    PrisonForgeProbe(PrisonActionProbe actions,ServerLevel level,CourtNetwork.Socket socket,
                     JourneyPlayer first,JourneyPlayer second,String entry,JsonObject report,JsonObject source) {
        this.actions=actions;
        this.level=level;
        this.first=first;
        this.second=second;
        this.entry=entry;
        reader=source!=null;
        report.add("forge",trace);
        trace.add("ledger",ledger);
        var generator=(SpatialPrisonGenerator)level.getChunkSource().getGenerator();
        var door=generator.roomDoors(socket,RoomDirectory.Level.UPPER).get(1);
        var point=door.entrance();
        var start=new BlockPos(point.x(),point.y()+generator.profile.verticalOffset(),point.z());
        trace.addProperty("door",start.toShortString());
        trace.addProperty("target",AT.toShortString());
        actions.check(socket.turns()==2 && socket.radius()==16 && door.family().equals("forge")
                && door.side()==1 && start.west(5).south(8).equals(AT)
                && generator.stateAt(AT.getX(),AT.getY(),AT.getZ()).is(Blocks.FURNACE),"upper-two-forge");
        if (reader) actions.check(source.get("forge").getAsLong()==AT.asLong()
                && source.get("stone").getAsInt()==1,"same-forge-receipt");
    }

    boolean step(int tick) throws Exception {
        if (reader) {
            if (tick<10) return false;
            locate();
            reopen();
            return true;
        }
        switch (phase) {
            case 0 -> {
                for (var actor:List.of(first,second)) {
                    actor.setGameMode(GameType.SURVIVAL);
                    actor.setNoGravity(true);
                }
                first.arrange(entry);
            }
            case 1 -> {
                if (first.serverLevel()!=level) return false;
                actions.move(first,VISITOR);
                second.arrange(entry);
            }
            case 2 -> {
                if (second.serverLevel()!=level) return false;
                actions.move(second,PEER);
                locate();
                deposit();
                trace.addProperty("paidTick",tick);
            }
            default -> {
                if (!level.getBlockState(AT).getValue(AbstractFurnaceBlock.LIT)) {
                    actions.check(lit==0,"continuous-burn");
                    return false;
                }
                if (lit==0) {
                    lit=tick;
                    trace.addProperty("litTick",tick);
                    actions.check(StationUse.mayAct(menu,first) && furnace.getItem(1).isEmpty(),"lit-same-menu");
                }
                if (furnace.getItem(2).isEmpty()) return false;
                trace.addProperty("cookedTick",tick);
                actions.check(tick>lit && StationUse.mayAct(menu,first) && ready(),"native-stone");
                observe("cooked");
                deny(menu,second,"peer");
                var shared=open(second);
                actions.check(shared!=menu && StationUse.mayAct(menu,first) && ready(),"two-views-one-result");
                second.closeContainer();
                first.closeContainer();
                deny(menu,first,"closed");
                observe("save-stone");
                return true;
            }
        }
        phase++;
        return false;
    }

    private void locate() {
        first.endArrangement();
        second.endArrangement();
        trace.addProperty("visitor",first.blockPosition().toShortString());
        trace.addProperty("peer",second.blockPosition().toShortString());
        actions.check(first.serverLevel()==level && second.serverLevel()==level && first.blockPosition().equals(VISITOR)
                && second.blockPosition().equals(PEER) && first.canInteractWithBlock(AT,1)
                && second.canInteractWithBlock(AT,1) && paid(0),"ordinary-forge-positions");
        var chunk=level.getChunkSource().getChunkNow(AT.getX()>>4,AT.getZ()>>4);
        actions.check(chunk!=null && GeneratedActions.owns(level,AT,chunk.getBlockState(AT)),"claimed-furnace");
        furnace=(FurnaceBlockEntity)chunk.getBlockEntity(AT,LevelChunk.EntityCreationType.CHECK);
    }

    private FurnaceMenu open(JourneyPlayer actor) {
        actions.use(actor,AT);
        actions.check(actor.containerMenu instanceof FurnaceMenu view && view.slots.size()==39
                && ((StationUse.BoundMenu)view).prison$station()!=null && StationUse.mayAct(view,actor)
                && view.getSlot(0).container==furnace && view.getSlot(1).container==furnace
                && view.getSlot(2).container==furnace && view.getCarried().isEmpty(),"bound-forge-view");
        return (FurnaceMenu)actor.containerMenu;
    }

    private void transfer(JourneyPlayer actor,FurnaceMenu view,int slot,int target) {
        actions.pickup(actor,view,slot);
        actions.pickup(actor,view,target);
        actions.check(actor.containerMenu==view && view.getCarried().isEmpty() && !view.getSlot(slot).hasItem()
                && view.getSlot(target).hasItem(),"paid-forge-transfer");
    }

    private void deposit() {
        var inv=first.getInventory();
        actions.check(furnace.isEmpty() && !level.getBlockState(AT).getValue(AbstractFurnaceBlock.LIT)
                && inv.getItem(6).isEmpty() && inv.getItem(7).isEmpty(),"fresh-forge");
        inv.setItem(6,new ItemStack(Items.COBBLESTONE));
        inv.setItem(7,new ItemStack(Items.COAL));
        menu=open(first);
        observe("materials");
        transfer(first,menu,36,0);
        transfer(first,menu,37,1);
        actions.check(furnace.getItem(0).is(Items.COBBLESTONE) && furnace.getItem(0).getCount()==1
                && furnace.getItem(1).is(Items.COAL) && furnace.getItem(1).getCount()==1
                && furnace.getItem(2).isEmpty() && paid(0),"one-input-one-fuel");
        observe("deposit");
    }

    private void observe(String stage) {
        actions.transaction(stage);
        var snapshot=new JsonObject();
        ledger.add(snapshot);
        snapshot.addProperty("stage",stage);
        snapshot.addProperty("lit",level.getBlockState(AT).getValue(AbstractFurnaceBlock.LIT));
        var slots=new JsonObject();
        snapshot.add("slots",slots);
        for (int i=0;i<3;i++) {
            var item=furnace.getItem(i);
            if (!item.isEmpty()) slots.addProperty(Integer.toString(i),
                    BuiltInRegistries.ITEM.getKey(item.getItem())+"*"+item.getCount());
        }
        for (var actor:List.of(first,second)) {
            var inv=actor.getInventory();
            var counts=new JsonObject();
            snapshot.add(actor.getScoreboardName(),counts);
            counts.addProperty("input",inv.countItem(Items.COBBLESTONE));
            counts.addProperty("fuel",inv.countItem(Items.COAL));
            counts.addProperty("stone",inv.countItem(Items.STONE));
        }
    }

    private boolean paid(int taken) {
        for (var actor:List.of(first,second)) {
            var inv=actor.getInventory();
            if (inv.countItem(Items.COAL)!=0 || inv.countItem(Items.COBBLESTONE)!=0
                    || inv.countItem(Items.STONE)!=(actor==first ? 0 : taken)
                    || !actor.containerMenu.getCarried().isEmpty()) return false;
        }
        return true;
    }

    private boolean ready() {
        return furnace.getItem(0).isEmpty() && furnace.getItem(1).isEmpty()
                && furnace.getItem(2).is(Items.STONE) && furnace.getItem(2).getCount()==1 && paid(0);
    }

    private void deny(FurnaceMenu view,JourneyPlayer actor,String reason) {
        actions.check(actor.canInteractWithBlock(AT,1) && !StationUse.permits(view,actor)
                && !view.stillValid(actor),"invalid-"+reason);
        view.clicked(2,0,ClickType.PICKUP,actor);
        actions.check(view.getCarried().isEmpty() && view.quickMoveStack(actor,2).isEmpty() && ready(),
                "untouched-"+reason);
    }

    void record(JsonObject saved) {
        actions.check(ready() && GeneratedActions.owns(level,AT,level.getBlockState(AT)),"paid-before-save");
        saved.addProperty("forge",AT.asLong());
        saved.addProperty("stone",furnace.getItem(2).getCount());
    }

    private void reopen() {
        actions.check(ready() && second.getInventory().getItem(6).isEmpty(),"reopened-paid-result");
        var view=open(second);
        observe("cold-result");
        transfer(second,view,2,36);
        actions.check(paid(1) && furnace.isEmpty(),"one-peer-withdrawal");
        observe("withdrawn");
        second.closeContainer();
        var empty=open(first);
        actions.check(empty.quickMoveStack(first,2).isEmpty() && paid(1) && furnace.isEmpty(),"no-second-result");

        // Only after collecting the result, exercise missing inventory and
        // identical replacement separately on this disposable cold reader.
        var chunk=level.getChunkSource().getChunkNow(AT.getX()>>4,AT.getZ()>>4);
        level.removeBlockEntity(AT);
        actions.check(chunk!=null && chunk.getBlockEntity(AT,LevelChunk.EntityCreationType.CHECK)==null
                && GeneratedActions.recorded(level,AT) && level.getBlockState(AT).is(Blocks.FURNACE),"missing-forge-claim");
        actions.check(!GeneratedActions.owns(level,AT,level.getBlockState(AT))
                && !StationUse.permits(empty,first) && !empty.stillValid(first),"missing-inventory-denied");
        // Leave the revoked view in place while the peer tries an ordinary use.
        actions.check(second.containerMenu==second.inventoryMenu && second.canInteractWithBlock(AT,1)
                && StationUse.capture(second,level,AT)!=null,"missing-forge-protected");
        var inventory=second.getInventory().save(new net.minecraft.nbt.ListTag());
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(AT),
                net.minecraft.core.Direction.UP,AT,false);
        var result=second.gameMode.useItemOn(second,level,second.getMainHandItem(),
                net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        actions.check(result==net.minecraft.world.InteractionResult.PASS && second.containerMenu==second.inventoryMenu
                && chunk.getBlockEntity(AT,LevelChunk.EntityCreationType.CHECK)==null
                && inventory.equals(second.getInventory().save(new net.minecraft.nbt.ListTag()))
                && GeneratedActions.recorded(level,AT) && paid(1),"missing-forge-no-recreation");
        level.setBlockAndUpdate(AT,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(AT,Blocks.FURNACE.defaultBlockState());
        actions.check(!GeneratedActions.recorded(level,AT) && level.getBlockState(AT).is(Blocks.FURNACE)
                && !StationUse.permits(empty,first) && !empty.stillValid(first),"replacement-revoked");
        first.closeContainer();
        actions.use(first,AT);
        actions.check(first.containerMenu==first.inventoryMenu && paid(1),"replacement-refused");
        actions.transaction("retired");
    }
}
