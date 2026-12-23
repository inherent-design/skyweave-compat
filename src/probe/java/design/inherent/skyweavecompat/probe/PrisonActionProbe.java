/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.probe.PrisonBreakProbe.Expected;
import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.GeneratedActions;
import design.inherent.skyweaveprison.world.StationUse;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import design.inherent.skyweaveprison.world.WorkbenchUse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import io.github.mortuusars.chalk.world.chalk.MarkDrawingContext;
import io.github.mortuusars.chalk.world.chalk.symbol.MarkSymbol;
import io.github.mortuusars.chalk.world.block.MarkBlock;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.state.BlockState;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Destructive, owned maintenance fixture only. The ordinary spatial
 * reader always retains its complete unchanged chunk-body comparison. */
final class PrisonActionProbe {
    private final ServerLevel level;
    private final CourtNetwork.Socket socket;
    private JourneyPlayer first;
    private final JourneyPlayer second;
    private final java.util.function.Consumer<JourneyPlayer> visitorReplaced;
    private final BlockPos table,panel,cache;
    private BlockPos intact;
    private CourtNetwork.Socket spare;
    private final PrisonBreakProbe breaks;
    private final String entry;
    private final JsonObject report,source;
    private int phase,changed,sequence;
    private String after,other,removed;
    private PrisonRationProbe rations;
    private final PrisonForgeProbe forge;
    private boolean beganCraft,conversionOnly;

    PrisonActionProbe(ServerLevel level,CourtNetwork.Socket socket,JourneyPlayer first,JourneyPlayer second,
                      String entry,JsonObject report,JsonObject source,JsonObject fixture,java.util.function.Consumer<JourneyPlayer> visitorReplaced) {
        this.level=level;
        this.visitorReplaced=visitorReplaced;
        breaks=new PrisonBreakProbe(level,report);
        this.socket=socket;
        this.first=first;
        this.second=second;
        this.entry=entry;
        this.report=report;
        this.source=source;
        table=room(5,-6);
        panel=room(15,0);
        cache=room(18,0);
        var providers=new JsonObject();
        net.neoforged.fml.ModList.get().getMods().forEach(mod->{
            if (mod.getModId().contains("workbench") || Set.of("lootr","chalk","pingwheel","puzzleslib","kaleidoscope_cookery").contains(mod.getModId()))
                providers.addProperty(mod.getModId(),mod.getVersion().toString());
        });
        report.add("actionProviders",providers);
        if (fixture.has("expectedChalk")) {
            String version=fixture.get("expectedChalk").getAsString();
            report.addProperty("expectedChalk",version);
            check("2.0.6".equals(version) && providers.has("chalk") && providers.get("chalk").getAsString().equals(version)
                    && fixture.has("expectedWorkbench"),"selected-mark-provider");
        }
        if (fixture.has("expectedWorkbench")) {
            String version=fixture.get("expectedWorkbench").getAsString();
            report.addProperty("expectedWorkbench",version);
            check(providers.has("visualworkbench") && providers.get("visualworkbench").getAsString().equals(version),
                    "selected-workbench-version");
        }
        if (fixture.has("expectedStorage")) report.add("expectedStorage",fixture.get("expectedStorage"));
        if (source!=null) {
            check(Objects.equals(source.get("expectedChalk"),report.get("expectedChalk")),"same-mark-selection");
            report.addProperty("loginSlot",second.getInventory().selected);
            report.addProperty("loginStack",stack(second.getMainHandItem()));
            check(Objects.equals(source.get("expectedWorkbench"),report.get("expectedWorkbench")),
                    "same-workbench-selection");
            check(Objects.equals(source.get("expectedStorage"),report.get("expectedStorage")),
                    "same-storage-selection");
        }
        if (source!=null) check(source.has("forge")==fixture.has("forge"),"same-action-scope");
        if (fixture.has("forge")) {
            check(fixture.get("forge").getAsJsonPrimitive().isBoolean() && fixture.get("forge").getAsBoolean()
                    && !fixture.has("expectedStorage")
                    && !fixture.has("expectedWorkbench") && fixture.get("expectedProfile").equals(report.get("profile"))
                    && report.get("constructionVersion").getAsInt()>=7,"isolated-forge-profile");
            forge=new PrisonForgeProbe(this,level,socket,first,second,entry,report,source);
            return;
        }
        forge=null;
        report.addProperty("table",table.toShortString());
        report.addProperty("panel",panel.toShortString());
        report.addProperty("cache",cache.toShortString());
    }

    // Independent coordinates in the maintenance wing, above the Y84 floor.
    private BlockPos room(int depth,int across) {
        return room(socket,depth,across);
    }

    private static BlockPos room(CourtNetwork.Socket socket,int depth,int across) {
        int x=socket.radius()+12+depth,z=20+socket.radius()-35+across;
        for (int turn=0;turn<socket.turns();turn++) { int old=x; x=-z; z=old; }
        return new BlockPos(socket.main().blockX()+x,85,socket.main().blockZ()+z);
    }

    void check(boolean ok,String name) {
        if (!ok) throw new IllegalStateException(name);
        report.getAsJsonArray("checks").add(name);
    }

    void impact(net.neoforged.neoforge.event.entity.ProjectileImpactEvent event) {
        if (rations!=null) rations.impact(event);
    }

    boolean step(int tick) throws Exception {
        if (forge!=null) return forge.step(tick);
        int age=tick-changed;
        if (source!=null) {
            if (tick<10) return false;
            verifyReopen();
            if(Boolean.getBoolean("neighbors.probe.prisonActions.storageReplacement")) {
                move(first,room(16,0));after=snapshot(first);
                move(first,room(12,2));move(second,room(16,0));other=snapshot(second);
                move(second,room(9,-2));move(first,room(16,0));storageReplacement();
            }
            return true;
        }
        switch (phase) {
            case 0 -> {
                if (report.has("expectedChalk")) PrisonMarkProbe.describePackets(report);
                for (var actor:List.of(first,second)) {
                    actor.setGameMode(GameType.SURVIVAL);
                    actor.setNoGravity(true);
                }
                first.arrange(entry);
            }
            case 1 -> {
                if (first.serverLevel()!=level) return false;
                move(first,room(5,-4));
                second.arrange(entry);
            }
            case 2 -> {
                if (second.serverLevel()!=level) return false;
                if (!beganCraft) {
                    move(second,room(7,-4));
                    verifyClaims();
                    beginCraft();
                    beganCraft=true;
                    return false;
                }
                craft();
                smithingTransfers();
                move(first,room(5,-4));
            }
            case 3 -> {
                first.getInventory().selected=0;
                check(first.getMainHandItem().isEmpty(),"empty-tool-slot");
                first.setItemInHand(MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
                check(owned(panel),"original-distant-panel");
                breaks.attempt("distant-panel",first,panel,Expected.TOO_FAR);
                check(owned(panel) && owned(panel.above()) && damage()==0,"remote-attempt-preserves-panel");
                move(first,room(13,0));
                var wall=room(15,1);
                breaks.attempt("ordinary-wall",first,wall,Expected.PROTECTED);
                check(!owned(wall) && !level.getBlockState(wall).isAir() && damage()==0,"ordinary-wall-protected");
                begin(panel);
            }
            case 4 -> {
                if (age<12) return false;
                finish(panel,1);
                check(owned(panel.above()),"upper-claim-independent");
                begin(panel.above());
            }
            case 5 -> {
                if (age<12) return false;
                finish(panel.above(),2);
                verifyOpening();
                first.walkTo(room(16,0));
                check(first.canInteractWithBlock(cache,1),"walk-through-to-cache");
            }
            case 6 -> {
                if (age<12) return false;
                inspectCache();
                move(first,room(12,2));
                move(second,room(16,0));
            }
            case 7 -> {
                if (age<3) return false;
                second.getInventory().selected=1;
                check(second.getMainHandItem().isEmpty(),"empty-container-control");
                second.setItemInHand(MAIN_HAND,new ItemStack(Items.BREAD));
                second.getFoodData().setFoodLevel(6);
                other=snapshot(second);
                check(!second.isUsingItem() && second.getMainHandItem().is(Items.BREAD)
                        && second.getMainHandItem().getCount()==1,"cache-before-eating");
                second.setShiftKeyDown(true);
                try {
                    check(use(second,cache)==net.minecraft.world.InteractionResult.PASS,"sneak-cache-fallback");
                }
                finally { second.setShiftKeyDown(false); }
                check(second.containerMenu==second.inventoryMenu && second.getMainHandItem().is(Items.BREAD)
                        && !second.isUsingItem(),"sneak-bypasses-cache-without-debit");
                second.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                if (converted()) check(!other.equals("empty"),"second-player-has-personal-loot");
                else check(after.equals(other),"second-player-sees-shared-edits");
                move(second,room(9,-2));
                move(first,room(16,0));
            }
            case 8 -> {
                if (age<10) return false;
                check(after.equals(snapshot(first)),"same-session-cache-stable");
                verifyOpening();
                if(Boolean.getBoolean("neighbors.probe.prisonActions.storageReplacement")) storageReplacement();
                check(damage()==2 && first.getInventory().getItem(6).is(Items.CHEST),"paid-result-and-damage-retained");
                move(second,room(13,1));
                rations=new PrisonRationProbe(second,room(15,1),report);
            }
            case 9 -> {
                if (!rations.step(tick)) return false;
                checkRemainders();
                var progress=PrisonMarkProbe.progress(level);
                drawMarks();
                check(progress.equals(PrisonMarkProbe.progress(level)),"draw-preserved-personal-progress");
                move(first,room(5,-4));
                move(second,room(16,0));
                chalkCache(other);
                move(second,room(9,-2));
                move(first,room(16,0));
                if (!report.has("expectedWorkbench")) return true;
            }
            case 10 -> beginDeposit();
            case 11 -> {
                deposit();
                return true;
            }
            default -> throw new IllegalStateException();
        }
        report.addProperty("actionPhase",++phase);
        changed=tick;
        return false;
    }

    void move(JourneyPlayer actor,BlockPos feet) {
        actor.endArrangement();
        check(actor.serverLevel()==level,"setup-inside-prison");
        level.getChunkAt(feet);
        actor.setDeltaMovement(Vec3.ZERO);
        actor.setNoGravity(false);
        actor.teleportTo(feet.getX()+.5,feet.getY(),feet.getZ()+.5);
        level.getChunkSource().move(actor);
        actor.drain();
        check(level.noCollision(actor) && level.getBlockState(feet.below()).isFaceSturdy(level,feet.below(),Direction.UP),
                "safe-fixture-position-"+feet.toShortString());
        actor.setOnGround(true);
    }

    private boolean owned(BlockPos at) {
        return GeneratedActions.owns(level,at,level.getBlockState(at));
    }

    private void verifyClaims() {
        check(level.getBlockState(table).is(Blocks.CRAFTING_TABLE) && owned(table),"generated-crafting-table");
        check(level.getBlockState(panel).is(Blocks.CRACKED_STONE_BRICKS)
                && owned(panel) && owned(panel.above()),"generated-panel");
        check(owned(cache),"generated-cache");
        breaks.custody("before",panel,first,second,0);
    }

    private JsonObject inspect(BlockPos at) {
        var out=new JsonObject();
        var state=level.getBlockState(at);
        var block=state.getBlock();
        out.addProperty("state",state.toString());
        out.addProperty("registry",BuiltInRegistries.BLOCK.getKey(block).toString());
        out.addProperty("class",block.getClass().getName());
        out.addProperty("asItem",BuiltInRegistries.ITEM.getKey(block.asItem()).toString());
        out.addProperty("craftingItemTarget",BuiltInRegistries.BLOCK.getKey(
                ((BlockItem)Items.CRAFTING_TABLE).getBlock()).toString());
        out.addProperty("declaresEntity",state.hasBlockEntity());
        // Observe without manufacturing a missing block entity.
        var chunk=Objects.requireNonNull(level.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4));
        var entity=chunk.getBlockEntity(at,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK);
        if (entity!=null) {
            out.addProperty("entity",entity.getClass().getName());
            out.addProperty("type",BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()).toString());
            out.addProperty("valid",entity.getType().isValid(state));
            if ((at.equals(table) || at.equals(intact)) && entity instanceof Container container) {
                out.addProperty("gridSize",container.getContainerSize());
                out.addProperty("gridEmpty",container.isEmpty());
                out.addProperty("liveGrid",!entity.isRemoved() && entity.getLevel()==level && at.equals(entity.getBlockPos()));
            }
        }
        out.addProperty("recorded",GeneratedActions.recorded(level,at));
        out.addProperty("conversion",WorkbenchUse.status(level,at));
        out.addProperty("converted",GeneratedActions.convertedTable(state));
        out.addProperty("owned",owned(at));
        return out;
    }

    net.minecraft.world.InteractionResult use(JourneyPlayer actor,BlockPos at) {
        return use(actor,at,MAIN_HAND);
    }

    private net.minecraft.world.InteractionResult use(JourneyPlayer actor,BlockPos at,net.minecraft.world.InteractionHand hand) {
        actor.endArrangement();
        check(actor.containerMenu==actor.inventoryMenu && actor.canInteractWithBlock(at,1),"ordinary-block-reach");
        var face=Direction.getNearest(actor.getX()-at.getX()-.5,0,actor.getZ()-at.getZ()-.5);
        var hit=new BlockHitResult(Vec3.atCenterOf(at).relative(face,.5),face,at,false);
        if (!report.has("stationUses")) report.add("stationUses",new com.google.gson.JsonArray());
        var trace=new JsonObject();
        report.getAsJsonArray("stationUses").add(trace);
        var peer=actor==first ? second : first;
        trace.addProperty("target",at.toShortString());
        trace.addProperty("actor",actor.getScoreboardName());
        trace.addProperty("block",level.getBlockState(at).toString());
        var initial=inspect(at);
        trace.add("initial",initial);
        trace.addProperty("blockEntity",initial.has("entity") ? initial.get("entity").getAsString() : "none");
        trace.addProperty("hand",hand.name());
        trace.addProperty("slot",actor.getInventory().selected);
        trace.addProperty("face",face.name());
        trace.addProperty("drawable",actor.getItemInHand(hand).getItem() instanceof
                io.github.mortuusars.chalk.world.item.MarkDrawable);
        trace.addProperty("actorPos",actor.blockPosition().toShortString());
        var adjacent=at.relative(face);
        if (at.equals(cache)) {
            trace.addProperty("adjacent",adjacent.toShortString());
            trace.addProperty("adjacentBefore",level.getBlockState(adjacent).toString());
        }
        trace.addProperty("held",stack(actor.getItemInHand(hand)));
        trace.addProperty("sneaking",actor.isShiftKeyDown());
        trace.addProperty("before",actor.containerMenu.getClass().getName());
        trace.addProperty("capturable",StationUse.capture(actor,level,at)!=null);
        trace.addProperty("peerInReach",peer.canInteractWithBlock(at,1));
        net.minecraft.world.InteractionResult result;
        java.util.function.Consumer<PlayerInteractEvent.RightClickBlock> witness=event->{
            if (event.getEntity()!=actor || !event.getPos().equals(at)) return;
            trace.addProperty("canceled",event.isCanceled());
            trace.addProperty("useBlock",event.getUseBlock().name());
            trace.addProperty("useItem",event.getUseItem().name());
            trace.addProperty("cancellationResult",event.getCancellationResult().name());
            if (at.equals(table) || at.equals(intact) || at.equals(cache)) {
                trace.add("atLowest",inspect(at));
                trace.addProperty("aliveInReach",actor.isAlive() && actor.canInteractWithBlock(at,1));
            }
        };
        var events=new com.google.gson.JsonArray();
        trace.add("timeline",events);
        var listeners=new ArrayList<java.util.function.Consumer<PlayerInteractEvent.RightClickBlock>>();
        java.util.function.Consumer<PlayerContainerEvent> menus=event->{
            if (event.getEntity()==actor)
                events.add(event.getClass().getSimpleName()+" "+event.getContainer().getClass().getName());
        };
        NeoForge.EVENT_BUS.addListener(menus);
        try {
            for (var priority:List.of(EventPriority.HIGHEST,EventPriority.HIGH,EventPriority.NORMAL,
                    EventPriority.LOW,EventPriority.LOWEST)) {
                java.util.function.Consumer<PlayerInteractEvent.RightClickBlock> stage=event->{
                    if (event.getEntity()!=actor || !event.getPos().equals(at)) return;
                    events.add(priority+" "+level.getBlockState(at)+" canceled="+event.isCanceled()
                            +" block="+event.getUseBlock()+" item="+event.getUseItem()
                            +" conversion="+WorkbenchUse.status(level,at)
                            +" recorded="+GeneratedActions.recorded(level,at));
                    if (priority==EventPriority.LOWEST) witness.accept(event);
                };
                NeoForge.EVENT_BUS.addListener(priority,true,stage);
                listeners.add(stage);
            }
            result=actor.gameMode.useItemOn(actor,level,actor.getItemInHand(hand),hand,hit);
            trace.addProperty("result",result.name());
        } finally {
            for (var listener:listeners) NeoForge.EVENT_BUS.unregister(listener);
            NeoForge.EVENT_BUS.unregister(menus);
            trace.add("final",inspect(at));
            trace.addProperty("remainingHeld",stack(actor.getItemInHand(hand)));
            trace.addProperty("remainingSlot",actor.getInventory().selected);
            if (at.equals(cache)) trace.addProperty("adjacentAfter",level.getBlockState(adjacent).toString());
        }
        var menu=actor.containerMenu;
        trace.addProperty("after",menu.getClass().getName());
        trace.addProperty("containerId",menu.containerId);
        trace.addProperty("slots",menu.slots.size());
        var station=((StationUse.BoundMenu)menu).prison$station();
        trace.addProperty("bound",station!=null);
        trace.addProperty("actorCurrent",station!=null && station.current(menu,actor));
        trace.addProperty("peerCurrent",station!=null && station.current(menu,peer));
        trace.addProperty("actorPermitted",StationUse.permits(menu,actor));
        trace.addProperty("peerPermitted",StationUse.permits(menu,peer));
        trace.addProperty("actorValid",menu.stillValid(actor));
        trace.addProperty("peerValid",menu.stillValid(peer));
        try {
            trace.addProperty("validityOwner",menu.getClass()
                    .getMethod("stillValid",net.minecraft.world.entity.player.Player.class).getDeclaringClass().getName());
        } catch (NoSuchMethodException missing) { trace.addProperty("validityOwner","unknown"); }
        try {
            trace.addProperty("transferOwner",menu.getClass()
                    .getMethod("quickMoveStack",net.minecraft.world.entity.player.Player.class,int.class)
                    .getDeclaringClass().getName());
        } catch (NoSuchMethodException missing) { trace.addProperty("transferOwner","unknown"); }
        return result;
    }

    // Observe only the native menus and player inventory. Reading an unopened
    // cache here could roll its loot and change the test.
    void transaction(String stage) {
        if (!report.has("transactions")) report.add("transactions",new com.google.gson.JsonArray());
        var entry=new JsonObject();
        report.getAsJsonArray("transactions").add(entry);
        entry.addProperty("stage",stage);
        for (var actor:List.of(first,second)) {
            var menu=actor.containerMenu;
            var inv=actor.getInventory();
            var state=new JsonObject();
            entry.add(actor.getScoreboardName(),state);
            state.addProperty("menu",menu.getClass().getName());
            state.addProperty("id",menu.containerId);
            state.addProperty("carried",stack(menu.getCarried()));
            state.addProperty("selected",inv.selected);
            state.add("inventory",breaks.contents(actor));
            state.addProperty("planks",inv.countItem(Items.OAK_PLANKS));
            state.addProperty("chests",inv.countItem(Items.CHEST));
            if (menu instanceof CraftingMenu || menu instanceof SmithingMenu || menu instanceof FurnaceMenu) {
                var slots=new JsonObject();
                state.add("slots",slots);
                for (int i=0;i<menu.slots.size();i++) {
                    var slot=menu.getSlot(i);
                    if (slot.hasItem()) slots.addProperty(String.valueOf(i),stack(slot.getItem()));
                }
            }
        }
    }

    private void pickup(AbstractContainerMenu menu,int slot) {
        pickup(first,menu,slot);
    }

    void pickup(JourneyPlayer actor,AbstractContainerMenu menu,int slot) {
        actor.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId,menu.getStateId(),
                slot,0,ClickType.PICKUP,ItemStack.EMPTY,new Int2ObjectOpenHashMap<>()));
    }

    private void beginCraft() {
        var inv=first.getInventory();
        inv.selected=0;
        check(inv.getItem(0).isEmpty() && inv.getItem(6).isEmpty() && inv.getItem(8).isEmpty(),"free-fixture-slots");
        first.setItemInHand(MAIN_HAND,new ItemStack(Items.OAK_PLANKS,8));
        var result=use(first,table);
        conversionOnly=first.containerMenu==first.inventoryMenu && result.consumesAction()
                && GeneratedActions.convertedTable(level.getBlockState(table)) && owned(table);
        report.addProperty("firstUseOpened",first.containerMenu!=first.inventoryMenu);
        report.addProperty("conversionOnly",conversionOnly);
    }

    private void craft() {
        report.add("nextTickTable",inspect(table));
        check(WorkbenchUse.status(level,table).equals("outside"),"conversion-scope-retired");
        check(GeneratedActions.recorded(level,table),"original-table-claim-preserved");
        var inv=first.getInventory();
        check(inv.getItem(0).is(Items.OAK_PLANKS) && inv.getItem(0).getCount()==8,"first-use-no-debit");
        // A completed native conversion can consume a click. Only a real,
        // still-claimed new station gets a second distinct player action.
        if (conversionOnly && first.containerMenu==first.inventoryMenu) {
            check(GeneratedActions.convertedTable(level.getBlockState(table)) && owned(table),"converted-next-tick");
            use(first,table);
        }
        var menu=first.containerMenu;
        check(menu!=first.inventoryMenu,"table-opened");
        if (report.has("expectedWorkbench"))
            check(GeneratedActions.convertedTable(level.getBlockState(table)) && owned(table),"managed-workbench-converted");
        check(menu instanceof CraftingMenu,"native-crafting-menu");
        check(((StationUse.BoundMenu)menu).prison$station()!=null,"bound-native-table");
        check(second.isAlive() && second.canInteractWithBlock(table,1),"peer-within-table-reach");
        check(StationUse.permits(menu,first),"owner-current");
        check(!StationUse.permits(menu,second),"peer-station-refused");
        check(menu.stillValid(first),"owner-native-valid");
        check(menu.slots.size()==46 && menu.getSlot(37).container==inv && menu.getSlot(37).getContainerSlot()==0
                && menu.getSlot(43).container==inv && menu.getSlot(43).getContainerSlot()==6,"native-hotbar-layout");
        menu.clicked(37,0,ClickType.PICKUP,second);
        check(inv.getItem(0).is(Items.OAK_PLANKS) && inv.getItem(0).getCount()==8 && menu.getCarried().isEmpty(),
                "foreign-direct-click-denied");
        transaction("foreign-click");
        check(!menu.stillValid(second),"peer-native-refused");
        check(menu.quickMoveStack(second,37).isEmpty() && inv.getItem(0).is(Items.OAK_PLANKS)
                && inv.getItem(0).getCount()==8 && menu.getCarried().isEmpty(),"foreign-quick-move-denied");
        // Move eight actual planks from the hotbar into the outer grid slots.
        pickup(menu,37);
        transaction("owner-pickup");
        check(inv.getItem(0).isEmpty() && menu.getCarried().is(Items.OAK_PLANKS)
                && menu.getCarried().getCount()==8,"owner-packet-debit");
        for (int slot=1;slot<=9;slot++) if (slot!=5) menu.clicked(slot,1,ClickType.PICKUP,first);
        transaction("paid-recipe");
        check(menu.getCarried().isEmpty() && menu.getSlot(0).getItem().is(Items.CHEST),"native-chest-recipe");
        if (GeneratedActions.convertedTable(level.getBlockState(table))) {
            first.closeContainer();
            var grid=(Container)level.getBlockEntity(table);
            check(grid!=null && grid.getContainerSize()==9 && inv.getItem(0).isEmpty(),"closed-native-grid");
            for (int slot=0;slot<9;slot++) {
                var stack=grid.getItem(slot);
                check(slot==4 ? stack.isEmpty() : stack.is(Items.OAK_PLANKS) && stack.getCount()==1,
                        "paid-grid-preserved-"+slot);
            }
            transaction("paid-close");
            var retired=menu;
            check(!StationUse.permits(retired,first) && !retired.stillValid(first),"closed-menu-refused");
            // Both players can use the station, each through their own menu.
            for (var actor:List.of(second,first)) {
                use(actor,table);
                menu=actor.containerMenu;
                check(menu instanceof CraftingMenu && menu.stillValid(actor)
                        && ((StationUse.BoundMenu)menu).prison$station()!=null
                        && StationUse.permits(menu,actor) && !StationUse.permits(menu,actor==first ? second : first)
                        && grid==level.getBlockEntity(table) && menu.getSlot(0).getItem().is(Items.CHEST)
                        && menu.getCarried().isEmpty(),"shared-grid-reopened-"+actor.getScoreboardName());
                check(!menu.stillValid(actor==first ? second : first),"shared-menu-refuses-peer-"+actor.getScoreboardName());
                if (actor==second) actor.closeContainer();
            }
            // Same player, table, live grid and recipe. Only the menu changed.
            check(menu!=retired && menu.containerId!=retired.containerId
                    && !StationUse.permits(retired,first) && !retired.stillValid(first),"retired-menu-stays-invalid");
            pickup(retired,0);
            retired.clicked(0,0,ClickType.PICKUP,first);
            check(retired.quickMoveStack(first,0).isEmpty() && retired.getCarried().isEmpty()
                    && menu.getCarried().isEmpty() && menu.getSlot(0).getItem().is(Items.CHEST)
                    && first.containerMenu==menu && menu.stillValid(first) && inv.countItem(Items.CHEST)==0,
                    "retired-menu-cannot-take-result");
        }
        transaction("before-payment");
        menu.clicked(0,0,ClickType.PICKUP,first);
        menu.clicked(43,0,ClickType.PICKUP,first);
        transaction("chest-received");
        for (int slot=0;slot<=9;slot++) check(!menu.getSlot(slot).hasItem(),"craft-slot-cleared-"+slot);
        check(inv.getItem(0).isEmpty() && inv.getItem(6).is(Items.CHEST) && inv.getItem(6).getCount()==1
                && inv.countItem(Items.CHEST)==1 && inv.countItem(Items.OAK_PLANKS)==0
                && second.getInventory().countItem(Items.CHEST)==0 && second.getInventory().countItem(Items.OAK_PLANKS)==0
                && menu.getCarried().isEmpty(),"one-chest-eight-planks-debited");

        if (GeneratedActions.convertedTable(level.getBlockState(table))) {
            // A provider may flush its grid on close. Verify the persisted
            // debit through both the block entity and a fresh native menu.
            var grid=(Container)level.getBlockEntity(table);
            first.closeContainer();
            check(grid!=null && grid==level.getBlockEntity(table) && grid.isEmpty()
                    && inv.countItem(Items.OAK_PLANKS)==0 && inv.countItem(Items.CHEST)==1,"closed-grid-debited");
            use(first,table);
            menu=first.containerMenu;
            check(menu instanceof CraftingMenu && menu.stillValid(first)
                    && ((StationUse.BoundMenu)menu).prison$station()!=null && StationUse.permits(menu,first)
                    && !StationUse.permits(menu,second) && menu.getCarried().isEmpty()
                    && grid==level.getBlockEntity(table) && menu.getSlot(43).container==inv
                    && menu.getSlot(43).getContainerSlot()==6,"debited-grid-reopened");
            for (int slot=0;slot<=9;slot++) check(!menu.getSlot(slot).hasItem(),"reopened-slot-empty-"+slot);
        }

        // Source swap in one server tick. Vanilla's matching-block check alone would pass.
        var old=level.getBlockState(table);
        check(level.removeBlock(table,false) && level.setBlockAndUpdate(table,old),"replace-with-identical-table");
        check(!owned(table) && !GeneratedActions.recorded(level,table),"replacement-unclaimed");
        check(!StationUse.permits(menu,first),"replacement-owner-refused");
        pickup(menu,43);
        check(menu.getCarried().isEmpty() && inv.getItem(6).is(Items.CHEST),"revoked-packet-denied");
        check(!menu.stillValid(first),"revoked-despite-matching-block");
        check(menu.quickMoveStack(first,43).isEmpty() && inv.getItem(6).is(Items.CHEST)
                && inv.countItem(Items.CHEST)==1,"revoked-quick-move-denied");
        menu.clicked(43,0,ClickType.PICKUP,first);
        check(menu.getCarried().isEmpty() && inv.getItem(6).is(Items.CHEST),"revoked-direct-click-denied");
        first.closeContainer();
        if (GeneratedActions.convertedTable(old)) {
            refuseReplacedTable(old);
            check(level.removeBlock(table,false) && level.setBlockAndUpdate(table,Blocks.CRAFTING_TABLE.defaultBlockState()),
                    "operator-vanilla-table");
        }
        verifyTable();
    }

    /** A real, still-claimed second station supplies the positive control.
     * Its native hotbar transfer must work for the owner only. */
    private void smithingTransfers() {
        var smith=room(9,-6);
        report.addProperty("smith",smith.toShortString());
        move(first,room(9,-4));
        check(level.getBlockState(smith).is(Blocks.SMITHING_TABLE) && owned(smith)
                && second.canInteractWithBlock(smith,1),"generated-smithing-in-reach");
        use(first,smith);
        var menu=first.containerMenu;
        var inv=first.getInventory();
        check(menu instanceof SmithingMenu && ((StationUse.BoundMenu)menu).prison$station()!=null
                && menu.stillValid(first) && !menu.stillValid(second) && menu.getCarried().isEmpty(),
                "bound-smithing-owner-only");
        int hotbar=inventorySlot(menu,6);
        var chest=inv.getItem(6).copy();
        check(chest.is(Items.CHEST) && chest.getCount()==1 && menu.quickMoveStack(second,hotbar).isEmpty()
                && ItemStack.matches(inv.getItem(6),chest),"smithing-foreign-quick-move-denied");
        check(ItemStack.matches(menu.quickMoveStack(first,hotbar),chest)
                && inv.getItem(6).isEmpty() && inv.countItem(Items.CHEST)==1,"smithing-owner-quick-move");
        int destination=inv.findSlotMatchingItem(chest);
        report.addProperty("smithInventorySlot",destination);
        transaction("smithing-transfer");
        check(destination>=9 && destination<36,"smithing-shifted-to-main-inventory");
        pickup(menu,inventorySlot(menu,destination));
        pickup(menu,hotbar);
        check(menu.getCarried().isEmpty() && ItemStack.matches(inv.getItem(6),chest)
                && inv.getItem(destination).isEmpty() && inv.countItem(Items.CHEST)==1,"smithing-owner-packet-return");
        transaction("smithing-return");
        first.closeContainer();
        check(!menu.stillValid(first) && menu.quickMoveStack(first,hotbar).isEmpty()
                && ItemStack.matches(inv.getItem(6),chest),"smithing-closed-quick-move-denied");
    }

    private int inventorySlot(AbstractContainerMenu menu,int index) {
        for (int i=0;i<menu.slots.size();i++) {
            var slot=menu.getSlot(i);
            if (slot.container==first.getInventory() && slot.getContainerSlot()==index) return i;
        }
        throw new IllegalStateException("Missing inventory slot "+index);
    }

    private void refuseReplacedTable(BlockState old) {
        use(first,table);
        check(level.getBlockState(table)==old && !owned(table)
                && first.containerMenu==first.inventoryMenu,"unclaimed-provider-table-stays-closed");
    }

    private void verifyTable() {
        use(first,table);
        check(level.getBlockState(table).is(Blocks.CRAFTING_TABLE) && !owned(table)
                && !GeneratedActions.recorded(level,table) && first.containerMenu==first.inventoryMenu,
                "replaced-table-stays-closed");
    }

    // Preserve the destructive test at the entry table. A different
    // generated maintenance room supplies a positive cold control.
    private void visitIntact(JourneyPlayer actor) {
        var generator=(SpatialPrisonGenerator)level.getChunkSource().getGenerator();
        for (int r=0;r<=2;r++) for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))!=r) continue;
            for (var other:generator.district(x,z).sockets()) {
                if (socket.main().key().equals(other.main().key())) continue;
                spare=other;
                intact=room(other,5,-6);
                check(!intact.equals(table) && generator.stateAt(intact.getX(),85,intact.getZ()).is(Blocks.CRAFTING_TABLE),
                        "independent-original-table-plan");
                if (source!=null) check(source.get("intactTable").getAsLong()==intact.asLong(),
                        "same-intact-table-position");
                report.addProperty("intactTable",intact.toShortString());
                level.getChunkAt(intact);
                move(actor,room(other,5,-4));
                return;
            }
        }
        throw new IllegalStateException("No second maintenance socket in bounded fixture");
    }

    private AbstractContainerMenu intactMenu(JourneyPlayer actor) {
        var menu=actor.containerMenu;
        check(menu instanceof CraftingMenu && menu.slots.size()==46 && menu.stillValid(actor)
                && ((StationUse.BoundMenu)menu).prison$station()!=null && StationUse.permits(menu,actor)
                && !StationUse.permits(menu,actor==first ? second : first)
                && !menu.stillValid(actor==first ? second : first)
                && menu.getCarried().isEmpty() && menu.getSlot(44).container==actor.getInventory()
                && menu.getSlot(44).getContainerSlot()==7,"intact-table-bound-native-menu");
        return menu;
    }

    private void beginDeposit() {
        visitIntact(first);
        check(level.getBlockState(intact).is(Blocks.CRAFTING_TABLE) && owned(intact),"intact-table-before-use");
        var inv=first.getInventory();
        check(inv.getItem(7).isEmpty() && inv.countItem(Items.OAK_PLANKS)==0,"free-deposit-slot");
        inv.selected=7;
        first.setItemInHand(MAIN_HAND,new ItemStack(Items.OAK_PLANKS));
        var original=level.getBlockState(intact);
        check(first.getOffhandItem().isEmpty()
                && use(first,intact,net.minecraft.world.InteractionHand.OFF_HAND)==net.minecraft.world.InteractionResult.PASS
                && first.containerMenu==first.inventoryMenu && level.getBlockState(intact)==original && owned(intact),
                "offhand-cannot-convert");
        first.setShiftKeyDown(true);
        try {
            check(use(first,intact)==net.minecraft.world.InteractionResult.PASS
                    && first.containerMenu==first.inventoryMenu && level.getBlockState(intact)==original && owned(intact)
                    && first.getMainHandItem().is(Items.OAK_PLANKS) && first.getMainHandItem().getCount()==1,
                    "sneak-cannot-convert-or-debit");
        } finally { first.setShiftKeyDown(false); }
        var result=use(first,intact);
        conversionOnly=first.containerMenu==first.inventoryMenu && result.consumesAction()
                && GeneratedActions.convertedTable(level.getBlockState(intact)) && owned(intact);
    }

    private void deposit() {
        var inv=first.getInventory();
        check(inv.getItem(7).is(Items.OAK_PLANKS) && inv.getItem(7).getCount()==1
                && GeneratedActions.convertedTable(level.getBlockState(intact)) && owned(intact),
                "intact-conversion-without-debit");
        if (conversionOnly && first.containerMenu==first.inventoryMenu) use(first,intact);
        var menu=intactMenu(first);
        for (int slot=1;slot<=9;slot++) check(!menu.getSlot(slot).hasItem(),"empty-deposit-slot-"+slot);
        pickup(menu,44);
        pickup(menu,5);
        check(menu.getCarried().isEmpty() && menu.getSlot(5).getItem().is(Items.OAK_PLANKS),
                "packet-deposit-to-center");
        first.closeContainer();
        transaction("deposit-closed");
        check(inv.countItem(Items.OAK_PLANKS)==0 && inv.getItem(7).isEmpty(),"no-deposit-refund");
        storedIngredient();
        inv.selected=0;
        replacedPanel();
        move(first,room(16,0));
    }

    // Replace only the lower block in the independent maintenance room.
    // The mined entrance and the natural drops in the first room stay intact.
    private void replacedPanel() {
        var lower=room(spare,15,0);
        var upper=lower.above();
        report.addProperty("replacementPanel",lower.toShortString());
        move(first,room(spare,13,0));
        var original=level.getBlockState(lower);
        check(original.is(Blocks.CRACKED_STONE_BRICKS) && level.getBlockState(upper)==original
                && owned(upper) && damage()==2 && first.getInventory().selected==0,"independent-panel-and-paid-tool");
        if (source==null) {
            check(owned(lower) && GeneratedActions.recorded(level,lower),"original-independent-panel");
            check(level.removeBlock(lower,false) && !GeneratedActions.recorded(level,lower)
                    && level.setBlockAndUpdate(lower,original),"replace-with-identical-panel");
        } else check(source.get("replacementPanel").getAsLong()==lower.asLong(),"same-replacement-panel");
        check(level.getBlockState(lower)==original && !GeneratedActions.recorded(level,lower)
                && !owned(lower) && owned(upper),"only-replaced-block-revoked");
        breaks.attempt("replacement-panel",first,lower,Expected.PROTECTED);
        check(level.getBlockState(lower)==original && !owned(lower) && owned(upper) && damage()==2,
                "matching-panel-protected-without-wear");
    }

    private void storedIngredient() {
        check(GeneratedActions.convertedTable(level.getBlockState(intact)) && owned(intact)
                && GeneratedActions.recorded(level,intact),"intact-provider-claim");
        var grid=(Container)level.getBlockEntity(intact);
        check(grid!=null && grid.getContainerSize()==9,"intact-provider-grid");
        for (int slot=0;slot<9;slot++) {
            var item=grid.getItem(slot);
            check(slot==4 ? item.is(Items.OAK_PLANKS) && item.getCount()==1 : item.isEmpty(),
                    "single-stored-ingredient-"+slot);
        }
    }

    private void withdraw() {
        visitIntact(second);
        storedIngredient();
        var inv=second.getInventory();
        check(first.getInventory().countItem(Items.OAK_PLANKS)==0 && inv.countItem(Items.OAK_PLANKS)==0
                && inv.getItem(7).isEmpty(),"no-cold-inventory-copy");
        inv.selected=7;
        use(second,intact);
        var menu=intactMenu(second);
        check(menu.getSlot(5).getItem().is(Items.OAK_PLANKS),"cold-ingredient-visible-to-peer");
        pickup(second,menu,5);
        pickup(second,menu,44);
        second.closeContainer();
        transaction("cold-withdrawal");
        check(inv.getItem(7).is(Items.OAK_PLANKS) && inv.countItem(Items.OAK_PLANKS)==1
                && owned(intact) && ((Container)level.getBlockEntity(intact)).isEmpty(),
                "cold-peer-withdrawal-without-duplicate");
    }

    private int damage() {
        var pick=first.getInventory().getItem(0);
        if (!pick.is(Items.IRON_PICKAXE)) throw new IllegalStateException("Lost tool");
        return pick.getDamageValue();
    }

    private void begin(BlockPos target) {
        check(first.canInteractWithBlock(target,1) && first.onGround() && owned(target),"mine-from-supported-floor");
        mine(target,Action.START_DESTROY_BLOCK);
        check(!level.getBlockState(target).isAir(),"survival-mine-requires-time");
    }

    private void mine(BlockPos target,Action action) {
        var face=Direction.getNearest(first.getX()-target.getX()-.5,0,first.getZ()-target.getZ()-.5);
        first.gameMode.handleBlockBreakAction(target,action,face,level.getMaxBuildHeight(),++sequence);
    }

    private void finish(BlockPos target,int cost) {
        mine(target,Action.STOP_DESTROY_BLOCK);
        check(level.getBlockState(target).isAir() && damage()==cost,"native-break-and-wear-"+cost);
        check(!GeneratedActions.recorded(level,target),"panel-claim-retired-"+cost);
        breaks.custody(Integer.toString(cost),panel,first,second,cost);
    }

    private void verifyOpening() {
        check(level.getBlockState(panel).isAir() && level.getBlockState(panel.above()).isAir()
                && !level.getBlockState(panel.below()).isAir(),"open-panel-supported");
        check(!GeneratedActions.recorded(level,panel) && !GeneratedActions.recorded(level,panel.above()),
                "open-panel-has-no-claims");
    }

    private boolean converted() { return GeneratedActions.convertedBarrel(level.getBlockState(cache)); }

    private AbstractContainerMenu open(JourneyPlayer actor) {
        check(owned(cache),"original-storage-instance");
        use(actor,cache);
        var menu=actor.containerMenu;
        report.addProperty("storageMenu",menu.getClass().getName());
        report.addProperty("storageBlock",BuiltInRegistries.BLOCK.getKey(level.getBlockState(cache).getBlock()).toString());
        check(menu!=actor.inventoryMenu && menu.stillValid(actor) && menu.getCarried().isEmpty()
                && ((StationUse.BoundMenu)menu).prison$station()!=null,"authorized-native-storage");
        if (report.has("expectedStorage")) check(report.get("storageBlock").equals(report.get("expectedStorage")),
                "selected-storage-block");
        check(StationUse.permits(menu,actor) && !StationUse.permits(menu,actor==first ? second : first),
                "personal-storage-binding");
        check(menu.slots.size()==63 && menu.getSlot(62).container==actor.getInventory(),"barrel-and-inventory-slots");
        return menu;
    }

    /** A-derived adversarial case on the receiving native menu, not a
     * matching-plan stand-in. Restore only this disposable fixture's controls. */
    private void storageReplacement() throws Exception {
        var row=new JsonObject();report.add("storageReplacement",row);
        var chunk=level.getChunkSource().getChunkNow(cache.getX()>>4,cache.getZ()>>4);
        var original=chunk.getBlockEntity(cache,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK);
        check(original!=null && GeneratedActions.recorded(level,cache),"replacement-original-custody");
        var openingControls=openingControls(chunk,original,row);
        var menu=open(first);
        row.addProperty("nativeEntity",original.getClass().getName());
        row.addProperty("nativeMenu",menu.getClass().getName());
        row.addProperty("converted",converted());
        var inventory=first.getInventory().save(new net.minecraft.nbt.ListTag());
        var contents=new java.util.ArrayList<ItemStack>();
        for(int i=0;i<27;i++)contents.add(menu.getSlot(i).getItem().copy());
        boolean positive=false,directEmpty=false,directUnchanged=false,packetUnchanged=false,permitted=true,valid=true;
        try {
            menu.getSlot(0).set(new ItemStack(Items.COBBLESTONE,8));
            int count=first.getInventory().countItem(Items.COBBLESTONE);
            var transfer=menu.quickMoveStack(first,0);
            positive=!transfer.isEmpty() && first.getInventory().countItem(Items.COBBLESTONE)==count+8
                    && menu.getSlot(0).getItem().isEmpty();
            row.addProperty("legitimateTransfer",positive);
            check(positive,"replacement-nonempty-native-transfer-control");
            first.getInventory().load(inventory);
            menu.getSlot(0).set(new ItemStack(Items.COBBLESTONE,8));
            var replacement=net.minecraft.world.level.block.entity.BlockEntity.loadStatic(cache,
                    level.getBlockState(cache),original.saveWithFullMetadata(level.registryAccess()),level.registryAccess());
            check(replacement!=null && replacement!=original,"replacement-distinct-native-entity");
            chunk.removeBlockEntity(cache);chunk.setBlockEntity(replacement);
            check(chunk.getBlockEntity(cache)==replacement && original.isRemoved()
                    && GeneratedActions.recorded(level,cache),"same-site-custody-with-new-native-entity");
            permitted=StationUse.permits(menu,first);valid=menu.stillValid(first);
            String before=first.getInventory().save(new net.minecraft.nbt.ListTag()).toString();
            var controlled=menu.getSlot(0).getItem().copy();
            directEmpty=menu.quickMoveStack(first,0).isEmpty();
            directUnchanged=before.equals(first.getInventory().save(new net.minecraft.nbt.ListTag()).toString())
                    && ItemStack.matches(controlled,menu.getSlot(0).getItem());
            first.getInventory().load(inventory);
            menu.getSlot(0).set(new ItemStack(Items.COBBLESTONE,8));
            before=first.getInventory().save(new net.minecraft.nbt.ListTag()).toString();
            first.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId,menu.getStateId(),
                    0,0,ClickType.QUICK_MOVE,ItemStack.EMPTY,new Int2ObjectOpenHashMap<>()));
            packetUnchanged=before.equals(first.getInventory().save(new net.minecraft.nbt.ListTag()).toString())
                    && menu.getSlot(0).getItem().is(Items.COBBLESTONE)
                    && menu.getSlot(0).getItem().getCount()==8;
        } finally {
            row.addProperty("stalePermitted",permitted);row.addProperty("staleNativeValid",valid);
            row.addProperty("directEmpty",directEmpty);row.addProperty("directUnchanged",directUnchanged);
            row.addProperty("packetUnchanged",packetUnchanged);
            first.closeContainer();
            chunk.removeBlockEntity(cache);original.clearRemoved();chunk.setBlockEntity(original);
            first.getInventory().load(inventory);
            var restored=open(first);
            for(int i=0;i<27;i++)restored.getSlot(i).set(contents.get(i));
            first.closeContainer();first.drain();
        }
        check(openingControls && !permitted && !valid && directEmpty && directUnchanged && packetUnchanged,
                "stale-native-storage-cannot-mutate");
        move(first,room(16,0));
        boolean firstSaved=after.equals(snapshot(first));
        move(first,room(12,2));move(second,room(16,0));
        boolean secondSaved=other.equals(snapshot(second));
        check(firstSaved && secondSaved,"replacement-reopened-personal-inventories");
        row.addProperty("passed",true);
    }

    private net.minecraft.world.InteractionResult bareStorageUse(JourneyPlayer actor) {
        var hit=new BlockHitResult(Vec3.atCenterOf(cache),Direction.UP,cache,false);
        return actor.gameMode.useItemOn(actor,level,actor.getMainHandItem(),MAIN_HAND,hit);
    }

    private boolean openingControls(net.minecraft.world.level.chunk.LevelChunk chunk,
                                    net.minecraft.world.level.block.entity.BlockEntity original,JsonObject row) {
        first.closeContainer();
        var inventory=first.getInventory().save(new net.minecraft.nbt.ListTag());
        boolean missingDenied,staleDenied;
        chunk.removeBlockEntity(cache);
        check(chunk.getBlockEntity(cache,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK)==null,
                "saved-storage-entity-is-really-absent");
        try {
            net.minecraft.world.InteractionResult result;
            PrisonStorageCreation.begin(cache);
            try { result=bareStorageUse(first); }
            finally { row.add("missingEntityCreationTrace",PrisonStorageCreation.end()); }
            var after=chunk.getBlockEntity(cache,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK);
            boolean firstMenu=first.containerMenu!=first.inventoryMenu;
            boolean firstInventory=inventory.equals(first.getInventory().save(new net.minecraft.nbt.ListTag()));
            row.addProperty("missingEntityResult",result.toString());
            row.addProperty("missingEntityRecreated",after!=null);
            row.addProperty("missingEntityMenuOpened",firstMenu);
            row.addProperty("missingEntityInventoryUnchanged",firstInventory);
            first.closeContainer();
            var repeat=bareStorageUse(first);
            var repeated=chunk.getBlockEntity(cache,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK);
            boolean secondMenu=first.containerMenu!=first.inventoryMenu;
            boolean secondInventory=inventory.equals(first.getInventory().save(new net.minecraft.nbt.ListTag()));
            row.addProperty("missingEntityRepeatResult",repeat.toString());
            row.addProperty("missingEntityRepeatRecreated",repeated!=null);
            row.addProperty("missingEntityRepeatMenuOpened",secondMenu);
            row.addProperty("missingEntityRepeatInventoryUnchanged",secondInventory);
            missingDenied=after==null && !firstMenu && firstInventory
                    && repeated==null && !secondMenu && secondInventory;
            row.addProperty("missingEntityDenied",missingDenied);
        } finally {
            first.closeContainer();chunk.removeBlockEntity(cache);original.clearRemoved();chunk.setBlockEntity(original);
            first.getInventory().load(inventory);
        }
        var old=first;var position=old.position();old.endArrangement();old.logOut();
        first=JourneyPlayer.login(level.getServer(),old.getScoreboardName(),old.getUUID());
        visitorReplaced.accept(first);first.endArrangement();first.drain();
        check(first!=old && level.getServer().getPlayerList().getPlayer(old.getUUID())==first
                && first.serverLevel()==level && first.position().distanceToSqr(position)<.001
                && inventory.equals(first.getInventory().save(new net.minecraft.nbt.ListTag())),
                "real-replacement-storage-session");
        var before=first.getInventory().save(new net.minecraft.nbt.ListTag());
        var result=bareStorageUse(old);
        staleDenied=old.containerMenu==old.inventoryMenu
                && chunk.getBlockEntity(cache,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK)==original
                && before.equals(first.getInventory().save(new net.minecraft.nbt.ListTag()));
        row.addProperty("staleActorResult",result.toString());row.addProperty("staleActorDenied",staleDenied);
        row.addProperty("staleActorMenuOpened",old.containerMenu!=old.inventoryMenu);
        old.closeContainer();
        return missingDenied && staleDenied;
    }

    private String stack(ItemStack stack) {
        return stack.isEmpty() ? "-" : stack.save(level.registryAccess()).toString();
    }

    private String contents(AbstractContainerMenu menu) throws Exception {
        var rows=new StringBuilder();
        for (int i=0;i<27;i++) {
            var item=menu.getSlot(i).getItem();
            if (!item.isEmpty()) rows.append(i).append('=').append(stack(item)).append('\n');
        }
        if (rows.isEmpty()) return "empty";
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(rows.toString().getBytes(StandardCharsets.UTF_8)));
    }

    private String snapshot(JourneyPlayer actor) throws Exception {
        var menu=open(actor);
        var digest=contents(menu);
        actor.closeContainer();
        report.addProperty(actor.getScoreboardName()+"Cache",digest);
        return digest;
    }

    // Compare the same paid tool and hit on either side of a real save.
    // Never select a slot, substitute an empty hand or retry a failed open.
    private void chalkCache(String expected) throws Exception {
        boolean cold=source!=null;
        var trial=new JsonObject();
        report.add("chalkCache",trial);
        var held=second.getMainHandItem().copy();
        int selected=second.getInventory().selected;
        trial.addProperty("cold",cold);
        trial.addProperty("selected",selected);
        trial.addProperty("held",stack(held));
        trial.addProperty("expectedDigest",expected);
        var target=room(17,0);
        trial.addProperty("target",target.toShortString());
        trial.addProperty("before",level.getBlockState(target).toString());
        String actual;
        try {
            actual=snapshot(second);
            trial.addProperty("actualDigest",actual);
        } finally {
            trial.addProperty("after",level.getBlockState(target).toString());
            trial.addProperty("remaining",stack(second.getMainHandItem()));
            trial.addProperty("selectedAfter",second.getInventory().selected);
        }
        check(expected.equals(actual),cold ? "second-cache-view-survives" : "warm-chalk-cache-view");
        check(selected==5 && held.getItem() instanceof io.github.mortuusars.chalk.world.item.MarkDrawable,
                "paid-chalk-selected");
        if (cold) check(source.get("selectedSlot").equals(report.get("loginSlot"))
                && source.get("selectedStack").equals(report.get("loginStack"))
                && selected==source.get("selectedSlot").getAsInt()
                && stack(held).equals(source.get("selectedStack").getAsString()),"same-hand-since-login");
        check(second.getInventory().selected==selected && ItemStack.matches(held,second.getMainHandItem())
                && !second.isUsingItem() && second.containerMenu==second.inventoryMenu
                && second.inventoryMenu.getCarried().isEmpty(),"storage-before-drawing-without-debit");
        check(level.getBlockState(target).isAir() && trial.get("before").equals(trial.get("after")),
                "cache-face-stays-clear");
    }

    private void inspectCache() throws Exception {
        var menu=open(first);
        var before=contents(menu);
        report.addProperty("initialCache",before);
        check(!before.equals("empty"),"service-loot-populated");
        int slot=0;
        while (slot<27 && !menu.getSlot(slot).hasItem()) slot++;
        var item=menu.getSlot(slot).getItem().copy();
        check(Set.of(Items.STICK,Items.STRING,Items.COAL,Items.IRON_NUGGET).contains(item.getItem()),
                "service-loot-type");
        removed=stack(item);
        check(!menu.getSlot(62).hasItem(),"empty-custody-slot");
        menu.clicked(slot,0,ClickType.PICKUP,first);
        menu.clicked(62,0,ClickType.PICKUP,first);
        after=contents(menu);
        check(!before.equals(after) && !menu.getSlot(slot).hasItem() && menu.getCarried().isEmpty()
                && ItemStack.matches(first.getInventory().getItem(8),item),"one-stack-transferred");
        report.addProperty("removed",removed);
        first.closeContainer();
    }

    private boolean selectDot(BlockPos at,Direction face) {
        return selectDot(at,face,MAIN_HAND);
    }

    private boolean selectDot(BlockPos at,Direction face,net.minecraft.world.InteractionHand hand) {
        var click=Vec3.atCenterOf(at).relative(face,-.5);
        var context=new MarkDrawingContext(hand,click,at,face);
        var dot=MarkSymbol.getOrThrow(level.registryAccess(),MarkSymbol.DOT);
        // Mortaar's packet supertype is runtime-only. Use the same explicit
        // handler signature as the standalone construction observer.
        try {
            var type=Class.forName("io.github.mortuusars.chalk.network.packet.serverbound.DrawMarkServerboundPacket");
            var packet=type.getConstructor(net.minecraft.core.Holder.class,MarkDrawingContext.class).newInstance(dot,context);
            return (boolean)type.getMethod("handle",PacketFlow.class,net.minecraft.world.entity.player.Player.class)
                    .invoke(packet,PacketFlow.SERVERBOUND,second);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Native Chalk packet contract unavailable",failure);
        }
    }

    private String markData() {
        return markData(room(14,1));
    }

    private String markData(BlockPos at) {
        check(level.getBlockState(at).getBlock() instanceof MarkBlock,"native-mark");
        return Objects.requireNonNull(level.getBlockEntity(at)).saveWithoutMetadata(level.registryAccess()).toString();
    }

    private void directChalkUse(ItemStack tool) {
        var at=room(13,2);
        var support=at.below();
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(at),Direction.UP,support,false);
        var admitted=new java.util.concurrent.atomic.AtomicBoolean();
        java.util.function.Consumer<PlayerInteractEvent.RightClickBlock> witness=event->{
            if (event.getEntity()==second && event.getPos().equals(support))
                admitted.set(!event.isCanceled() && event.getUseBlock()==TriState.FALSE && event.getUseItem()!=TriState.FALSE);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,witness);
        try {
            var result=second.gameMode.useItemOn(second,level,tool,MAIN_HAND,hit);
            report.addProperty("directChalkResult",result.toString());
        } finally { NeoForge.EVENT_BUS.unregister(witness); }
        check(admitted.get(),"direct-drawing-tool-admitted-without-block-use");
        boolean drew=level.getBlockState(at).getBlock() instanceof MarkBlock;
        report.addProperty("directServerMark",drew);
        if (drew) report.addProperty("directData",markData(at));
        check((drew || level.getBlockState(at).isAir()) && tool.getDamageValue()==(drew ? 3 : 2),
                "direct-use-matches-native-debit");
    }

    private void drawMarks() {
        var at=room(14,1);
        var wall=room(15,1);
        var face=Objects.requireNonNull(Direction.fromDelta(at.getX()-wall.getX(),0,at.getZ()-wall.getZ()));
        report.addProperty("mark",at.toShortString());
        var key=ResourceLocation.parse("chalk:chalk");
        check(BuiltInRegistries.ITEM.containsKey(key) && level.getBlockState(at).isAir(),"chalk-and-clear-target");
        var tool=new ItemStack(BuiltInRegistries.ITEM.get(key));
        second.getInventory().selected=5;
        check(second.getMainHandItem().isEmpty(),"free-chalk-slot");
        move(second,room(13,1));
        check(!selectDot(at,Direction.UP) && level.getBlockState(at).isAir(),"wrong-held-item-refused");
        move(second,room(5,-4));
        second.setItemInHand(MAIN_HAND,tool);
        check(!selectDot(at,Direction.UP) && level.getBlockState(at).isAir() && tool.getDamageValue()==0,
                "distant-mark-refused-without-debit");
        move(second,room(13,1));
        check(!selectDot(wall,Direction.UP) && !level.getBlockState(wall).isAir() && tool.getDamageValue()==0,
                "occupied-mark-refused-without-debit");
        check(selectDot(at,Direction.UP) && tool.getDamageValue()==1,"paid-floor-dot");
        var floor=markData();
        check(selectDot(at,face) && tool.getDamageValue()==2 && !markData().equals(floor),
                "second-face-paid-and-stored");
        report.addProperty("markData",markData());
        directChalkUse(tool);
        move(second,room(9,-2));
    }

    void record(JsonObject saved) {
        if (forge!=null) {
            forge.record(saved);
            return;
        }
        if (report.has("expectedWorkbench")) {
            saved.add("expectedWorkbench",report.get("expectedWorkbench"));
            saved.addProperty("intactTable",intact.asLong());
            saved.addProperty("replacementPanel",room(spare,15,0).asLong());
        }
        if (report.has("expectedStorage")) saved.add("expectedStorage",report.get("expectedStorage"));
        saved.addProperty("selectedSlot",second.getInventory().selected);
        saved.addProperty("selectedStack",stack(second.getMainHandItem()));
        check(second.getInventory().selected==5 && saved.get("selectedStack").equals(
                report.getAsJsonObject("chalkCache").get("held")),"save-with-same-paid-tool");
        if (report.has("expectedChalk")) saved.add("expectedChalk",report.get("expectedChalk"));
        saved.addProperty("markData",markData());
        if (report.get("directServerMark").getAsBoolean()) saved.addProperty("directData",markData(room(13,2)));
        check(saved.get("markData").equals(report.get("markData"))
                && Objects.equals(saved.get("directData"),report.get("directData")),"original-marks-before-save");
        saved.add("directServerMark",report.get("directServerMark"));
        saved.add("panelDrops",breaks.custody("saved",panel,first,second,2));
        saved.addProperty("cache",cache.asLong());
        saved.addProperty("converted",converted());
        saved.addProperty("removed",removed);
        saved.addProperty("after",after);
        saved.addProperty("other",other);
    }

    private void checkRemainders() {
        var inv=second.getInventory();
        check(inv.getItem(10).is(Items.BOWL) && inv.getItem(10).getCount()==1,"native-bowl-retained");
        for (int slot=13;slot<=16;slot++)
            check(inv.getItem(slot).is(Items.GLASS_BOTTLE) && inv.getItem(slot).getCount()==1,
                    "native-bottle-retained-"+slot);
    }

    private void verifyReopen() throws Exception {
        checkRemainders();
        first.endArrangement();
        second.endArrangement();
        check(first.serverLevel()==level && second.serverLevel()==level
                && first.blockPosition().equals(room(16,0)) && second.blockPosition().equals(room(9,-2)),
                "saved-actors-in-maintenance");
        check(cache.asLong()==source.get("cache").getAsLong() && converted()==source.get("converted").getAsBoolean(),
                "same-cache-owner");
        check(damage()==2 && first.getInventory().getItem(6).is(Items.CHEST)
                && first.getInventory().getItem(6).getCount()==1
                && stack(first.getInventory().getItem(8)).equals(source.get("removed").getAsString()),
                "saved-chest-mining-cost-and-cache-item");
        verifyOpening();
        var reopened=breaks.custody("reopened",panel,first,second,2);
        breaks.retained(source.getAsJsonObject("panelDrops"),reopened);
        check(snapshot(first).equals(source.get("after").getAsString()),"first-cache-edits-survive");
        move(first,room(5,-4));
        verifyTable();
        move(second,room(16,0));
        chalkCache(source.get("other").getAsString());
        move(second,room(13,1));
        var tool=second.getInventory().getItem(5);
        check(BuiltInRegistries.ITEM.getKey(tool.getItem()).toString().equals("chalk:chalk")
                && tool.getDamageValue()==(source.get("directServerMark").getAsBoolean() ? 3 : 2)
                && markData().equals(source.get("markData").getAsString()),"mark-and-cost-survive");
        var direct=room(13,2);
        boolean drew=source.get("directServerMark").getAsBoolean();
        check(drew ? markData(direct).equals(source.get("directData").getAsString())
                : level.getBlockState(direct).isAir(),"direct-mark-state-survives");
        var wall=level.getBlockState(room(15,1));
        var floor=level.getBlockState(room(14,1).below());
        var support=level.getBlockState(direct.below());
        var progress=PrisonMarkProbe.progress(level);
        breaks.emptyHand(second);
        breaks.attempt("distant-mark",first,room(14,1),Expected.TOO_FAR);
        breaks.attempt("marked-wall",second,room(15,1),Expected.PROTECTED);
        check(markData().equals(source.get("markData").getAsString()),"denials-preserve-both-faces");
        breaks.attempt("two-face-mark",second,room(14,1),Expected.REMOVE_MARK);
        check(!wall.isAir() && level.getBlockState(room(15,1))==wall
                && !floor.isAir() && level.getBlockState(room(14,1).below())==floor,"mark-only-removal-preserves-wall");
        if (drew) {
            check(markData(direct).equals(source.get("directData").getAsString()),"separate-mark-intact");
            breaks.attempt("direct-mark",second,direct,Expected.REMOVE_MARK);
            check(!support.isAir() && level.getBlockState(direct.below())==support,
                    "direct-mark-only-removal-preserves-floor");
        }
        breaks.retained(reopened,breaks.custody("afterRemoval",panel,first,second,2));
        check(stack(second.getInventory().getItem(5)).equals(source.get("selectedStack").getAsString()),
                "mark-removal-retains-paid-tool");
        if (report.has("expectedWorkbench")) {
            withdraw();
            verifyChalkHands();
            check(progress.equals(PrisonMarkProbe.progress(level)),"removal-and-offhand-preserved-personal-progress");
            replacedPanel();
            if (report.has("expectedChalk")) {
                move(second,room(13,1));
                new PrisonMarkProbe(level,second,breaks,report).observe(room(14,1),room(15,1),room(5,-4),
                        feet->move(second,feet),this::selectDot);
            }
        }
    }

    private void swapHands() {
        second.connection.handlePlayerAction(new ServerboundPlayerActionPacket(
                Action.SWAP_ITEM_WITH_OFFHAND,BlockPos.ZERO,Direction.DOWN));
    }

    // Only after the cold cache, mark removal and paid withdrawal. The actor
    // faces the original table from two blocks away on any socket rotation.
    private void verifyChalkHands() {
        var at=BlockPos.containing(Vec3.atCenterOf(intact).lerp(Vec3.atCenterOf(second.blockPosition()),.5));
        var floor=level.getBlockState(at.below());
        report.addProperty("offhandTarget",at.toShortString());
        check(level.getBlockState(at).isAir() && floor.isFaceSturdy(level,at.below(),Direction.UP)
                && second.getOffhandItem().isEmpty(),"empty-hand-and-drawing-surface");
        second.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(5));
        var paid=second.getMainHandItem().copy();
        check(stack(paid).equals(source.get("selectedStack").getAsString()),"reselect-paid-chalk");
        use(second,intact);
        var menu=intactMenu(second);
        for (int slot=1;slot<=9;slot++) check(!menu.getSlot(slot).hasItem(),"no-repeated-withdrawal-"+slot);
        second.closeContainer();
        check(ItemStack.matches(paid,second.getMainHandItem()) && level.getBlockState(at).isAir()
                && second.getInventory().countItem(Items.OAK_PLANKS)==1,"workbench-before-drawing");
        swapHands();
        check(second.getMainHandItem().isEmpty() && ItemStack.matches(paid,second.getOffhandItem()),
                "swap-paid-tool-to-offhand");
        check(!selectDot(at,Direction.UP) && level.getBlockState(at).isAir()
                && ItemStack.matches(paid,second.getOffhandItem()),"delayed-selection-cannot-charge-other-hand");
        check(selectDot(at,Direction.UP,OFF_HAND) && level.getBlockState(at).getBlock() instanceof MarkBlock,
                "paid-offhand-dot");
        report.addProperty("offhandMark",markData(at));
        paid.setDamageValue(paid.getDamageValue()+1);
        check(second.getMainHandItem().isEmpty() && ItemStack.matches(paid,second.getOffhandItem())
                && level.getBlockState(at.below())==floor,"only-offhand-charged-once");
        swapHands();
        check(ItemStack.matches(paid,second.getMainHandItem()) && second.getOffhandItem().isEmpty()
                && second.getInventory().countItem(paid.getItem())==1 && owned(intact)
                && ((Container)level.getBlockEntity(intact)).isEmpty(),"single-tool-and-empty-workbench");
    }
}
