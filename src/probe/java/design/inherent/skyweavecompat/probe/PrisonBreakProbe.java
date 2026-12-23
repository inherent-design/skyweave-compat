/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.world.GeneratedActions;
import io.github.mortuusars.chalk.world.block.MarkBlock;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Maintenance fixture only. Observe native drops, carried items and break
 * results without moving inventory stacks or writing block entity data. */
final class PrisonBreakProbe {
    private final ServerLevel level;
    private final JsonObject report;
    private final JsonArray trials=new JsonArray();
    private final JsonObject drops=new JsonObject();

    PrisonBreakProbe(ServerLevel level,JsonObject report) {
        this.level=level;
        this.report=report;
        report.add("breakTrials",trials);
        report.add("panelDrops",drops);
    }

    private void check(boolean ok,String name) {
        if (!ok) throw new IllegalStateException(name);
        report.getAsJsonArray("checks").add(name);
    }

    private static JsonObject bricks(Inventory inventory) {
        var slots=new JsonObject();
        for (int i=0;i<inventory.getContainerSize();i++) {
            var item=inventory.getItem(i);
            if (item.is(Items.CRACKED_STONE_BRICKS)) slots.addProperty(Integer.toString(i),item.getCount());
        }
        return slots;
    }

    JsonObject custody(String stage,BlockPos panel,JourneyPlayer first,JourneyPlayer second,int expected) {
        var evidence=new JsonObject();
        drops.add(stage,evidence);
        var a=first.getInventory();
        var b=second.getInventory();
        evidence.add("first",bricks(a));
        evidence.add("second",bricks(b));
        int loose=0;
        for (var entity:level.getEntitiesOfClass(ItemEntity.class,new AABB(panel).inflate(3)))
            if (entity.getItem().is(Items.CRACKED_STONE_BRICKS)) loose+=entity.getItem().getCount();
        evidence.addProperty("loose",loose);
        int total=a.countItem(Items.CRACKED_STONE_BRICKS)+b.countItem(Items.CRACKED_STONE_BRICKS)+loose;
        evidence.addProperty("total",total);
        check(total==expected,"natural-panel-drops-"+stage);
        return evidence;
    }

    // A loose drop can be picked up during login. Bricks that had already
    // reached an inventory must still be in the same actor's original slot.
    void retained(JsonObject saved,JsonObject now) {
        for (String owner:new String[]{"first","second"}) {
            var slots=now.getAsJsonObject(owner);
            for (var entry:saved.getAsJsonObject(owner).entrySet()) {
                var stack=slots.get(entry.getKey());
                check(stack!=null && stack.getAsInt()>=entry.getValue().getAsInt(),
                        "panel-pickup-retained-"+owner+"-"+entry.getKey());
            }
        }
        check(now.get("loose").getAsInt()<=saved.get("loose").getAsInt()
                && saved.get("total").getAsInt()==2 && now.get("total").getAsInt()==2,"both-drops-accounted-for");
    }

    JsonObject contents(JourneyPlayer actor) {
        var inv=actor.getInventory();
        var slots=new JsonObject();
        for (int i=0;i<inv.getContainerSize();i++) {
            var item=inv.getItem(i);
            if (!item.isEmpty()) slots.addProperty(Integer.toString(i),item.save(level.registryAccess()).toString());
        }
        return slots;
    }

    void emptyHand(JourneyPlayer actor) {
        actor.endArrangement();
        var selection=new JsonObject();
        report.add("markHand",selection);
        var before=contents(actor);
        var inv=actor.getInventory();
        selection.add("before",before);
        selection.addProperty("previous",inv.selected);
        check(actor.containerMenu==actor.inventoryMenu && actor.inventoryMenu.getCarried().isEmpty()
                && !actor.isUsingItem(),"free-to-select-mark-hand");
        int slot=0;
        while (slot<Inventory.getSelectionSize() && !inv.getItem(slot).isEmpty()) slot++;
        check(slot<Inventory.getSelectionSize(),"free-hotbar-slot-for-removal");
        selection.addProperty("requested",slot);
        actor.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(slot));
        selection.addProperty("selected",inv.selected);
        var after=contents(actor);
        selection.add("after",after);
        check(inv.selected==slot && actor.getMainHandItem().isEmpty(),"empty-hand-for-mark-removal");
        check(before.equals(after) && actor.inventoryMenu.getCarried().isEmpty(),"selection-preserves-inventory");
    }

    private JsonObject observe(BlockPos at) {
        var row=new JsonObject();
        var state=level.getBlockState(at);
        row.addProperty("state",state.toString());
        row.addProperty("floor",level.getBlockState(at.below()).toString());
        row.addProperty("recorded",GeneratedActions.recorded(level,at));
        var be=level.getBlockEntity(at);
        if (be!=null) {
            row.addProperty("entity",be.getClass().getName());
            if (state.getBlock() instanceof MarkBlock)
                row.addProperty("mark",be.saveWithoutMetadata(level.registryAccess()).toString());
        }
        return row;
    }

    enum Expected { TOO_FAR, PROTECTED, REMOVE_MARK }

    /** Only use on known fixture marks, supports and replacement panels.
     * Negative controls must see a real cancellation before mutation. */
    void attempt(String name,JourneyPlayer actor,BlockPos at,Expected expected) {
        boolean remove=expected==Expected.REMOVE_MARK;
        var row=new JsonObject();
        trials.add(row);
        row.addProperty("name",name);
        row.addProperty("actor",actor.getScoreboardName());
        row.addProperty("feet",actor.blockPosition().toShortString());
        row.addProperty("target",at.toShortString());
        row.addProperty("slot",actor.getInventory().selected);
        row.addProperty("expected",expected.name());
        row.addProperty("attempted",false);
        actor.endArrangement();
        boolean near=actor.canInteractWithBlock(at,1);
        row.addProperty("withinReach",near);
        check(actor.serverLevel()==level && actor.isAlive() && level.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4)!=null
                && near==(expected!=Expected.TOO_FAR),"break-position-"+name);
        var before=observe(at);
        var inventory=contents(actor);
        row.add("before",before);
        row.add("inventory",inventory);
        if (remove) check(before.has("mark") && actor.getMainHandItem().isEmpty(),"live-mark-"+name);
        var early=new JsonArray();
        var events=new JsonArray();
        row.add("earlyCancellations",early);
        row.add("cancellations",events);
        Consumer<BlockEvent.BreakEvent> initial=event->{
            if (event.getPlayer()==actor && event.getLevel()==level && event.getPos().equals(at))
                early.add(event.isCanceled());
        };
        Consumer<BlockEvent.BreakEvent> witness=event->{
            if (event.getPlayer()==actor && event.getLevel()==level && event.getPos().equals(at))
                events.add(event.isCanceled());
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,true,initial);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,witness);
        boolean result;
        try {
            row.addProperty("attempted",true);
            result=actor.gameMode.destroyBlock(at);
            row.addProperty("result",result);
        } finally {
            NeoForge.EVENT_BUS.unregister(witness);
            NeoForge.EVENT_BUS.unregister(initial);
            row.add("after",observe(at));
            row.add("remaining",contents(actor));
        }
        check(actor.getInventory().selected==row.get("slot").getAsInt(),"unchanged-selection-"+name);
        check(early.size()==1 && !early.get(0).getAsBoolean(),"break-initially-available-"+name);
        check(events.size()==1 && events.get(0).getAsBoolean()==!remove,"break-event-"+name);
        check(result==remove,"break-result-"+name);
        check(inventory.equals(row.get("remaining")) && actor.containerMenu==actor.inventoryMenu
                && actor.inventoryMenu.getCarried().isEmpty(),"unchanged-inventory-"+name);
        if (remove) {
            check(level.getBlockState(at).isAir() && level.getBlockEntity(at)==null,"removed-"+name);
        } else check(before.equals(row.get("after")),"unchanged-target-"+name);
    }
}
