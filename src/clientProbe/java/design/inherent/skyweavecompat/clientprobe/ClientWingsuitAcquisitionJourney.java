/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Native menu/craft/quest/reward loop in a fresh owned world; no direct output/progress grants. */
final class ClientWingsuitAcquisitionJourney {
    private static final long TASK = 0x38ED03F29127A33FL, QUEST = 0x1FC99B6CCF4C5F0AL, REWARD = 0x0BEEC050F3AC9AC9L;
    private static final int[] GRID = {1,3,4,5,6,7,8,9};
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root;
    private final JsonObject report;
    private final boolean reopen;
    private JsonObject savedBaseline;
    private final JsonArray journal = new JsonArray(), clicks = new JsonArray();
    private final AtomicInteger craftEvents = new AtomicInteger();
    private CompletableFuture<JsonObject> pending;
    private UUID actor;
    private String phase = "setup";
    private int ticks, step, screenDraws, claimTick, lastActionDraw;
    private Screen book;
    private boolean captureRequested, capturePending, captureDone, claimBeforeCaptured;

    ClientWingsuitAcquisitionJourney(Path root, JsonObject report, boolean reopen) {
        this.root = root; this.report = report; this.reopen = reopen;
        if (reopen) phase = "reopen";
        report.add("acquisitionJournal", journal); report.add("acquisitionClicks", clicks);
        report.addProperty("acquisitionScope", "Fresh integrated SURVIVAL actor; fixture supplies ingredients/table and opens the original menu. Original screen slot callbacks take the crafted result; original FTB reward control plus one explicit stale duplicate packet. No direct suit/progress/reward grants. Not hardware/block-Use, team multiplayer, Questlog reward claim, saved migration or other recipes.");
        if (reopen) report.addProperty("acquisitionScope", "Original WorldOpenFlows opens a copied closed acquisition save in a fresh JVM. Native inventory/components, completed quests and prior FTB claim must survive; one stale native claim packet must add no reward. No setup grants, crafting, progress writes, source-save writes, Questlog redemption, team multiplayer or provider migration.");
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Post event) -> {
            if (mc.getOverlay() == null && (event.getScreen() instanceof CraftingScreen || event.getScreen() == book)) screenDraws++;
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.ItemCraftedEvent event) -> {
            if (actor != null && event.getEntity() instanceof ServerPlayer && event.getEntity().getUUID().equals(actor)
                    && event.getCrafting().getItem() instanceof com.diggydwarff.parachutist.WingsuitItem) craftEvents.incrementAndGet();
        });
    }

    boolean tick() throws Exception {
        check(mc.isSameThread() && !mc.isPaused(), "Acquisition lost its live client owner");
        check(++ticks < 600, "Native acquisition deadline exceeded in " + phase);
        if (actor == null && (ClientQuestFile.INSTANCE == null || ClientQuestFile.INSTANCE.selfTeamData == null
                || ClientQuestFile.INSTANCE.getTask(TASK) == null)) return false;
        if (capturePending) return false;
        if (pending == null) { pending = server(phase.equals("setup")); return false; }
        if (!pending.isDone()) return false;
        var state = pending.join(); pending = null;
        if (reopen) return reopened(state);
        if (phase.equals("setup")) {
            check(state.get("progress").getAsLong() == 0 && !state.get("questComplete").getAsBoolean()
                    && !state.get("claimed").getAsBoolean() && !state.get("journalComplete").getAsBoolean(), "Fresh actor already has wingsuit progression");
            report.add("acquisitionBaseline", state.deepCopy()); phase = "craft"; return false;
        }
        if (phase.equals("craft")) {
            if (!(mc.screen instanceof CraftingScreen screen) || screenDraws < 4) return false;
            var menu = screen.getMenu();
            if (!state.get("menuSlots").equals(slots(menu, mc.player.registryAccess()))
                    || !state.get("carried").equals(stack(menu.getCarried(), mc.player.registryAccess()))) return false;
            if (step == 16 && !captureDone) { if (screenDraws < lastActionDraw + 3) return false; capture("wingsuit-crafting.png"); return false; }
            if (step < 18) {
                Slot selected;
                if (step < 16) {
                    int input = 9 + step / 2;
                    selected = step % 2 == 0 ? menu.slots.stream().filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() == input).findFirst().orElseThrow()
                            : menu.getSlot(GRID[step / 2]);
                } else if (step == 16) {
                    selected = menu.getSlot(0);
                    check(selected.getItem().getItem() instanceof com.diggydwarff.parachutist.WingsuitItem && selected.getItem().getCount() == 1, "Native craft result differs");
                } else selected = menu.slots.stream().filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() == 17).findFirst().orElseThrow();
                clickSlot(screen, selected); step++; return false;
            }
            check(count(state, "parachutist:wingsuit") == 1 && count(state, "minecraft:bread") == 0
                    && count(state, "minecraft:leather") == 0 && count(state, "minecraft:string") == 0 && count(state, "minecraft:iron_ingot") == 0,
                    "Original result take did not consume exactly the seeded ingredients");
            for (int i = 1; i <= 9; i++) check(menu.getSlot(i).getItem().isEmpty(), "Crafting grid retained an ingredient");
            check(menu.getCarried().isEmpty() && craftEvents.get() == 1, "Native crafting output/callback count differs");
            report.add("acquisitionCrafted", state.deepCopy()); report.addProperty("nativeWingsuitCraftEvents", craftEvents.get());
            mc.player.closeContainer(); phase = "progress"; return false;
        }
        if (phase.equals("progress")) {
            var file = ClientQuestFile.INSTANCE;
            if (!state.get("questComplete").getAsBoolean() || !state.get("journalComplete").getAsBoolean()
                    || file.selfTeamData.getProgress(TASK) != 1 || !file.selfTeamData.isCompleted(file.getQuest(QUEST))) return false;
            check(state.get("progress").getAsLong() == 1 && !state.get("claimed").getAsBoolean() && count(state,"minecraft:bread") == 0, "Progress/reward changed before native claim");
            report.add("acquisitionCompletedUnclaimed", state.deepCopy());
            ClientQuestFile.openBookToQuestObject(QUEST); book = mc.screen;
            var gui = questGui();
            check(((dev.ftb.mods.ftbquests.quest.Quest)gui.getClass().getMethod("getViewedQuest").invoke(gui)).getId() == QUEST, "Wrong native claim quest");
            phase = "book"; screenDraws = 0; return false;
        }
        if (phase.equals("book")) {
            check(mc.screen == book, "Reward page lost its owner"); if (screenDraws < 6) return false;
            if (!claimBeforeCaptured) { claimBeforeCaptured = true; captureDone = false; capture("wingsuit-reward-ready.png"); return false; }
            check(ClientQuestFile.INSTANCE.selfTeamData.isRewardReadyToClaim(actor, ClientQuestFile.INSTANCE.getReward(REWARD)), "Native reward is not ready");
            clickReward(); phase = "claim"; return false;
        }
        if (phase.equals("claim")) {
            if (!state.get("claimed").getAsBoolean() || count(state,"minecraft:bread") != 2
                    || !ClientQuestFile.INSTANCE.selfTeamData.isRewardClaimed(actor, ClientQuestFile.INSTANCE.getReward(REWARD))
                    || mc.player.getInventory().countItem(Items.BREAD) != 2) return false;
            report.add("acquisitionClaimed", state.deepCopy());
            // Exact original reward packet, deliberately repeated after confirmed server claim.
            dev.architectury.networking.NetworkManager.sendToServer(new dev.ftb.mods.ftbquests.net.ClaimRewardMessage(REWARD, true));
            report.addProperty("explicitStaleDuplicateClaimPackets", 1); claimTick = state.get("actorTick").getAsInt(); phase = "duplicate"; return false;
        }
        if (phase.equals("duplicate")) {
            check(count(state,"minecraft:bread") == 2 && count(state,"parachutist:wingsuit") == 1 && state.get("claimed").getAsBoolean(), "Duplicate claim changed the native inventory/reward state");
            if (state.get("actorTick").getAsInt() < claimTick + 20) return false;
            if (!captureRequested) { captureDone = false; capture("wingsuit-reward-claimed.png"); return false; }
            if (!captureDone) return false;
            state.addProperty("passed", true); state.addProperty("scope", "Native crafted-item acquisition, ingredient debit, FTB/Questlog completion, FTB first reward and one stale duplicate refusal only");
            Files.writeString(root.resolve("wingsuit-acquisition-server.json"), state.toString());
            report.add("acquisitionFinal", state); report.addProperty("acquisitionPassed", true); return true;
        }
        throw new IllegalStateException("Unknown acquisition phase " + phase);
    }

    private boolean reopened(JsonObject state) throws Exception {
        if (savedBaseline == null) {
            var path=root.resolve("acquisition-reopen-baseline.json");check(Files.size(path)<65536,"Saved baseline bound exceeded");
            savedBaseline=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            check(savedBaseline.get("passed").getAsBoolean() && savedBaseline.get("actorUuid").getAsString().equals(actor.toString()),"Wrong saved acquisition baseline/actor");
        }
        check(state.get("progress").getAsLong()==1 && state.get("questComplete").getAsBoolean()
                && state.get("claimed").getAsBoolean() && state.get("journalComplete").getAsBoolean()
                && !state.get("journalRewarded").getAsBoolean(),"Saved progression/claim state differs");
        check(state.get("inventoryCounts").equals(savedBaseline.get("inventoryCounts"))
                && state.get("menuSlots").equals(savedBaseline.get("menuSlots"))
                && state.get("carried").equals(savedBaseline.get("carried")),"Saved inventory or stack components differ");
        var file=ClientQuestFile.INSTANCE;
        if (phase.equals("reopen")) {
            if(mc.player.getInventory().countItem(Items.BREAD)!=2 || mc.player.getInventory().countItem(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")))!=1
                    || file.selfTeamData.getProgress(TASK)!=1 || !file.selfTeamData.isRewardClaimed(actor,file.getReward(REWARD)))return false;
            report.add("acquisitionReopened",state.deepCopy());
            ClientQuestFile.openBookToQuestObject(QUEST);book=mc.screen;screenDraws=0;
            check(((dev.ftb.mods.ftbquests.quest.Quest)questGui().getClass().getMethod("getViewedQuest").invoke(questGui())).getId()==QUEST,"Wrong reopened quest page");
            phase="reopen-book";return false;
        }
        if(phase.equals("reopen-book")) {
            check(mc.screen==book,"Reopened quest page lost its owner");if(screenDraws<6)return false;
            check(!file.selfTeamData.isRewardReadyToClaim(actor,file.getReward(REWARD)),"Saved reward became claimable again");
            dev.architectury.networking.NetworkManager.sendToServer(new dev.ftb.mods.ftbquests.net.ClaimRewardMessage(REWARD,true));
            report.addProperty("explicitPostReopenStaleClaimPackets",1);claimTick=state.get("actorTick").getAsInt();phase="reopen-duplicate";return false;
        }
        check(phase.equals("reopen-duplicate"),"Unknown saved acquisition phase");
        check(craftEvents.get()==0,"Reopened journey unexpectedly crafted a suit");
        if(state.get("actorTick").getAsInt()<claimTick+25)return false;
        if(!captureRequested){captureRequested=true;capture("wingsuit-reward-reopened.png");return false;}
        check(captureDone,"Reopened reward capture missing");
        state.addProperty("passed",true);state.addProperty("scope","Original native world reopen preserves inventory/components/progression and rejects one post-reopen duplicate FTB claim");
        Files.writeString(root.resolve("wingsuit-acquisition-server.json"),state.toString());
        report.add("acquisitionReopenFinal",state);report.addProperty("acquisitionReopenPassed",true);return true;
    }

    private CompletableFuture<JsonObject> server(boolean setup) {
        var server = mc.getSingleplayerServer(); check(server != null, "Expected marked integrated server");
        if (actor == null) actor = mc.player.getUUID();
        var result = new CompletableFuture<JsonObject>();
        server.execute(() -> {
            try {
                check(server.isSameThread() && server.getPlayerCount() == 1, "Acquisition changed its server owner");
                var p = server.getPlayerList().getPlayer(actor);
                check(p != null && p.getGameProfile().getName().equals("E0WingProbe") && !p.isCreative() && !p.isSpectator(), "Wrong acquisition actor");
                if (setup) {
                    // Fixture inputs only. The result suit, progress, and rewards are never assigned.
                    p.getInventory().clearContent();
                    Item[] inputs = {Items.LEATHER,Items.LEATHER,Items.STRING,Items.LEATHER,Items.STRING,Items.LEATHER,Items.IRON_INGOT,Items.LEATHER};
                    for (int i=0;i<inputs.length;i++) p.getInventory().setItem(9+i,inputs[i].getDefaultInstance());
                    var pos = new BlockPos(0,100,0); var level=p.serverLevel();
                    for (int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) level.setBlock(new BlockPos(x,99,z),Blocks.STONE.defaultBlockState(),3);
                    level.setBlock(pos,Blocks.CRAFTING_TABLE.defaultBlockState(),3); p.connection.teleport(.5,100,2.5,180,0);
                    p.openMenu(new SimpleMenuProvider((id, inv, who)->new CraftingMenu(id,inv,ContainerLevelAccess.create(level,pos)),Component.translatable("container.crafting")));
                }
                var file=ServerQuestFile.INSTANCE; var team=file.getTeamData(p).orElseThrow();
                var out=new JsonObject(); out.addProperty("actorTick",p.tickCount); out.addProperty("phase",phase);
                out.addProperty("progress",team.getProgress(TASK));out.addProperty("questComplete",team.isCompleted(file.getQuest(QUEST)));
                out.addProperty("claimed",team.isRewardClaimed(actor,file.getReward(REWARD)));
                var manager=org.infernalstudios.questlog.core.ServerPlayerManager.INSTANCE.getManagerIfPresent(p);
                check(manager!=null && manager.isLoaded(),"Native connected Questlog manager unavailable");
                var quest=manager.getQuest(ResourceLocation.parse("questlog:travel/glider"));check(quest!=null,"Native connected journal quest unavailable");
                out.addProperty("journalComplete",quest.isCompleted());out.addProperty("journalRewarded",quest.isRewarded());
                var counts=new JsonObject();for(var stack:p.getInventory().items) if(!stack.isEmpty()) {String key=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();counts.addProperty(key,(counts.has(key)?counts.get(key).getAsInt():0)+stack.getCount());}
                out.add("inventoryCounts",counts);out.add("menuSlots",slots(p.containerMenu,p.registryAccess()));out.add("carried",stack(p.containerMenu.getCarried(),p.registryAccess()));
                check(journal.size()<300,"Acquisition journal bound exceeded");journal.add(out.deepCopy());result.complete(out);
            } catch(Throwable failure) {result.completeExceptionally(failure);}
        });return result;
    }

    private void clickSlot(CraftingScreen screen, Slot slot) throws Exception {
        var base=AbstractContainerScreen.class;var left=base.getDeclaredField("leftPos");var top=base.getDeclaredField("topPos");left.setAccessible(true);top.setAccessible(true);
        double x=left.getInt(screen)+slot.x+8,y=top.getInt(screen)+slot.y+8;
        check(x>=0 && y>=0 && x<screen.width && y<screen.height,"Craft slot outside original screen");
        var row=new JsonObject();row.addProperty("step",step);row.addProperty("slot",slot.index);row.addProperty("container",screen.getMenu().containerId);row.addProperty("x",x);row.addProperty("y",y);
        check(screen.mouseClicked(x,y,0),"Original crafting screen refused click");screen.mouseReleased(x,y,0);clicks.add(row);lastActionDraw=screenDraws;
    }
    private Object questGui() throws Exception {
        var wrapper=Class.forName("dev.ftb.mods.ftblibrary.ui.IScreenWrapper");check(book!=null && wrapper.isInstance(book),"Missing native FTB screen wrapper");
        var gui=wrapper.getMethod("getGui").invoke(book);check(Class.forName("dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen").isInstance(gui),"Wrong wrapped reward GUI");return gui;
    }
    private void clickReward() throws Exception {
        Object gui=questGui();var panel=Class.forName("dev.ftb.mods.ftblibrary.ui.Panel");var widget=Class.forName("dev.ftb.mods.ftblibrary.ui.Widget");var rewardType=Class.forName("dev.ftb.mods.ftbquests.client.gui.quests.RewardButton");
        var field=rewardType.getDeclaredField("reward");field.setAccessible(true);Object target=null;var queue=new ArrayDeque<Object>();
        // The native quest view is a modal; it is not in BaseScreen.getWidgets().
        Object view=gui.getClass().getField("viewQuestPanel").get(gui);
        check(panel.isInstance(view),"Missing original quest modal owner");queue.add(view);int seen=0;
        while(!queue.isEmpty()) {Object v=queue.removeFirst();check(++seen<512,"Native reward widget bound exceeded");
            if(rewardType.isInstance(v) && ((dev.ftb.mods.ftbquests.quest.reward.Reward)field.get(v)).getId()==REWARD) {check(target==null,"Duplicate native reward button");target=v;}
            if(panel.isInstance(v)) queue.addAll((Collection<?>)panel.getMethod("getWidgets").invoke(v));
        }
        var search=new JsonObject();search.addProperty("root",view.getClass().getName());search.addProperty("widgets",seen);search.addProperty("found",target!=null);report.add("nativeRewardWidgetSearch",search);
        check(target!=null && (Boolean)widget.getMethod("isEnabled").invoke(target) && (Boolean)widget.getMethod("shouldDraw").invoke(target),"Native reward button unavailable");
        double x=(Integer)widget.getMethod("getX").invoke(target)+(Integer)widget.getMethod("getWidth").invoke(target)/2.0;
        double y=(Integer)widget.getMethod("getY").invoke(target)+(Integer)widget.getMethod("getHeight").invoke(target)/2.0;
        check(x>=0 && y>=0 && x<book.width && y<book.height,"Reward button outside original screen");
        check(book.mouseClicked(x,y,0),"Native reward control refused click");book.mouseReleased(x,y,0);
        var row=new JsonObject();row.addProperty("operation","original FTB reward screen click");row.addProperty("reward",Long.toHexString(REWARD));row.addProperty("x",x);row.addProperty("y",y);clicks.add(row);
    }
    private void capture(String name) {
        if(name.equals("wingsuit-reward-claimed.png"))captureRequested=true;
        capturePending=true;Screenshot.grab(root.toFile(),name,mc.getMainRenderTarget(),message->mc.execute(()->{captureDone=Files.isRegularFile(root.resolve("screenshots").resolve(name));capturePending=false;}));
    }
    private static JsonElement stack(ItemStack stack,net.minecraft.core.HolderLookup.Provider registry) {return ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,registry),stack).getOrThrow();}
    private static JsonArray slots(AbstractContainerMenu menu,net.minecraft.core.HolderLookup.Provider registry) {var a=new JsonArray();for(var slot:menu.slots)a.add(stack(slot.getItem(),registry));return a;}
    private static int count(JsonObject state,String id) {var counts=state.getAsJsonObject("inventoryCounts");return counts.has(id)?counts.get(id).getAsInt():0;}
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
