/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Observes native join-installed temptation and movement under ordinary world ticks. */
final class CookerySkewerAttractionProbe {
    private static final List<String> ITEMS = List.of("candied_glow_berry_skewer", "candied_apple_skewer", "candied_sweet_berry_skewer", "candied_caterpillar_skewer", "candied_chorus_fruit_skewer");
    private static final List<EntityType<? extends PathfinderMob>> MOBS = List.of(EntityType.BEE, EntityType.BEE, EntityType.FOX, EntityType.CHICKEN, EntityType.ENDERMAN);
    private final MinecraftServer server;
    private final ServerLevel level;
    private final JsonObject report = new JsonObject();
    private final JsonArray cases = new JsonArray();
    private final JsonArray stages = new JsonArray();
    private final Set<ChunkPos> required = new HashSet<>();
    private final Set<ChunkPos> tickets = new HashSet<>();
    private final List<PathfinderMob> ownedMobs = new ArrayList<>();
    private final Consumer<ServerTickEvent.Post> ticker = this::tick;
    private final Consumer<ServerStoppingEvent> stopping = this::stopping;
    private ServerPlayer player;
    private EmbeddedChannel channel;
    private PathfinderMob mob;
    private WrappedGoal addedGoal;
    private JsonObject current;
    private ItemStack retained;
    private ItemStack mainBefore;
    private ItemStack offBefore;
    private int index;
    private int phase;
    private int phaseTicks;
    private int warmTicks;
    private int firstRunning;
    private int runningTicks;
    private int firstStopped;
    private int mobTickStart;
    private long gameTimeStart;
    private double initialDistance;
    private double bestDistance;
    private boolean started;
    private boolean finished;

    private CookerySkewerAttractionProbe(MinecraftServer server) { this.server = server; level = server.overworld(); }

    private void stopping(ServerStoppingEvent event) {
        if (event.getServer() == server) finish(new IllegalStateException("Attraction fixture stopped before completion"));
    }

    static void start(MinecraftServer server) {
        var probe = new CookerySkewerAttractionProbe(server);
        probe.report.add("attractionCases", probe.cases); probe.report.add("attractionStages", probe.stages);
        probe.report.addProperty("scope", "Five native skewer/mob mappings; join-installed vanilla TemptGoal observed without manual goal calls or removing competitors. Constructed real ServerPlayer committed to native level with mock EmbeddedChannel, not global PlayerList/TCP. Ordinary server world ticks on an arranged stone platform at night, mob spawning disabled and player pumpkin prevents Enderman anger. Matching MAIN then same stack OFF with actor relocation; wrong-item and withdrawal controls. Not physical input, TCP, full playing cohort, arbitrary terrain/AI, rendering or saved-world lifecycle.");
        try {
            for (int x = 41; x <= 44; x++) for (int z = 41; z <= 44; z++) {
                var chunk = new ChunkPos(x, z); probe.required.add(chunk);
                if (!probe.level.getForcedChunks().contains(chunk.toLong())) { probe.level.setChunkForced(x, z, true); probe.tickets.add(chunk); }
                probe.level.getChunk(x, z);
            }
            NeoForge.EVENT_BUS.addListener(probe.ticker); NeoForge.EVENT_BUS.addListener(probe.stopping);
        } catch (Throwable failure) { probe.finish(failure); }
    }

    private void tick(ServerTickEvent.Post event) {
        if (event.getServer() != server || finished) return;
        try {
            if (!started) {
                warmTicks++;
                if (!required.stream().allMatch(chunk -> level.areEntitiesLoaded(chunk.toLong())
                        && level.isPositionEntityTicking(new BlockPos(chunk.getMiddleBlockX(), 90, chunk.getMiddleBlockZ())))) return;
                setup(); started = true; nextCase(); return;
            }
            check(level.getEntity(player.getUUID()) == player && level.players().contains(player), "Native level actor membership lost");
            check(level.getEntity(mob.getUUID()) == mob && mob.isAlive() && !mob.isNoAi(), "Native temptation actor retired or AI disabled");
            check(ItemStack.matches(player.getMainHandItem(), mainBefore) && ItemStack.matches(player.getOffhandItem(), offBefore), "Attraction changed held count/components");
            cargo(); phaseTicks++;
            boolean running = addedGoal.isRunning();
            if (running) { runningTicks++; if (firstRunning == 0) firstRunning = phaseTicks; }
            else if (firstStopped == 0) firstStopped = phaseTicks;
            bestDistance = Math.min(bestDistance, mob.distanceTo(player));
            if (phase == 0) check(!running, "Wrong item selected native Cookery temptation");
            if (phase == 3 && phaseTicks > 10) check(!running, "Native temptation survived withdrawal");
            if (phaseTicks < (phase == 1 || phase == 2 ? 80 : 20)) return;
            finishPhase();
            if (++phase < 4) beginPhase();
            else {
                mob.discard(); check(level.getEntity(mob.getUUID()) == null, "Tempted mob did not retire");
                current.addProperty("status", "PASS");
                if (++index == ITEMS.size()) { report.addProperty("nativeControlsCompleted", true); finish(null); }
                else nextCase();
            }
        } catch (Throwable failure) { finish(failure); }
    }

    private void setup() {
        report.addProperty("waitedEntityReadyServerTicks", warmTicks);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server); level.setDayTime(18000);
        check(level.getDifficulty() != Difficulty.PEACEFUL, "Enderman control requires non-peaceful native fixture");
        for (int x = 664; x <= 712; x++) for (int z = 664; z <= 712; z++)
            level.setBlockAndUpdate(new BlockPos(x, 89, z), Blocks.STONE.defaultBlockState());
        var profile = new GameProfile(UUID.nameUUIDFromBytes("cookery-skewer-attraction".getBytes(StandardCharsets.UTF_8)), "SkewerAttract");
        player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND); channel = new EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
        player.setGameMode(GameType.SURVIVAL); player.setPos(688.5, 90, 688.5);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        var cargo = new ItemStack(Items.STONE, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated attraction cargo")); player.getInventory().setItem(8, cargo);
        check(!server.getPlayerList().getPlayers().contains(player), "Mock actor unexpectedly logged in");
        level.addNewPlayer(player);
        check(level.getEntity(player.getUUID()) == player && level.players().contains(player), "Native level player did not commit");
    }

    private void nextCase() {
        current = new JsonObject(); cases.add(current); current.addProperty("item", ITEMS.get(index)); current.addProperty("mob", BuiltInRegistries.ENTITY_TYPE.getKey(MOBS.get(index)).toString()); current.addProperty("status", "RUNNING");
        player.setPos(688.5, 90, 688.5); player.setYRot(180); player.setXRot(0);
        mob = MOBS.get(index).create(level); check(mob != null, "Native attraction mob construction failed"); ownedMobs.add(mob);
        mob.setPersistenceRequired(); mob.setPos(688.5, 90, 695.5);
        Set<Goal> originalGoals = new HashSet<>(); mob.goalSelector.getAvailableGoals().forEach(goal -> originalGoals.add(goal.getGoal()));
        check(level.addFreshEntity(mob) && level.getEntity(mob.getUUID()) == mob, "Native attraction mob did not commit");
        var added = mob.goalSelector.getAvailableGoals().stream().filter(goal -> !originalGoals.contains(goal.getGoal()) && goal.getPriority() == 3 && goal.getGoal().getClass() == TemptGoal.class).toList();
        check(added.size() == 1 && mob.goalSelector.getAvailableGoals().stream().map(WrappedGoal::getGoal).toList().containsAll(originalGoals), "Expected native join-installed temptation/competitor retention differs");
        addedGoal = added.getFirst(); current.addProperty("originalGoalsRetained", originalGoals.size()); current.addProperty("nativeJoinAddedTemptPriority", addedGoal.getPriority()); current.addProperty("mobUUID", mob.getUUID().toString());
        retained = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery", ITEMS.get(index))), 2);
        check(!retained.is(Items.AIR), "Native attraction item missing"); retained.set(DataComponents.CUSTOM_NAME, Component.literal("Native attraction skewer"));
        phase = 0; beginPhase();
    }

    private void beginPhase() {
        phaseTicks = 0; runningTicks = 0; firstRunning = 0; firstStopped = 0;
        if (phase == 1 || phase == 2) {
            // Relocate only the stationary actor; the mob must move through its ordinary AI/navigation.
            player.setPos(mob.getX() + 7, 90, mob.getZ());
            player.setItemInHand(InteractionHand.MAIN_HAND, phase == 1 ? retained : ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, phase == 2 ? retained : ItemStack.EMPTY);
        } else { player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK)); player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); }
        mainBefore = player.getMainHandItem().copy(); offBefore = player.getOffhandItem().copy();
        initialDistance = mob.distanceTo(player); bestDistance = initialDistance; mobTickStart = mob.tickCount; gameTimeStart = level.getGameTime();
    }

    private void finishPhase() {
        var row = new JsonObject(); stages.add(row); row.addProperty("item", ITEMS.get(index)); row.addProperty("phase", List.of("wrong-item", "main", "off", "withdrawn").get(phase));
        row.addProperty("worldTicks", level.getGameTime() - gameTimeStart); row.addProperty("mobTicks", mob.tickCount - mobTickStart);
        row.addProperty("goalRunningTicks", runningTicks); row.addProperty("firstRunningTick", firstRunning); row.addProperty("firstStoppedTick", firstStopped);
        row.addProperty("initialDistance", initialDistance); row.addProperty("bestDistance", bestDistance); row.addProperty("finalDistance", mob.distanceTo(player));
        row.addProperty("navigationDone", mob.getNavigation().isDone()); row.addProperty("goalRunningAtEnd", addedGoal.isRunning());
        check(level.getGameTime() - gameTimeStart == phaseTicks && mob.tickCount - mobTickStart == phaseTicks, "Native world/entity tick cadence differs");
        if (phase == 1 || phase == 2) {
            check(runningTicks > 0 && initialDistance - bestDistance >= 0.5, "Native matching temptation did not select and approach");
            check((phase == 1 ? player.getMainHandItem() : player.getOffhandItem()) == retained, "Same native held object lost across handoff");
        } else check(!addedGoal.isRunning(), "Native unrelated/withdrawn item still selected temptation");
        row.addProperty("heldAndCargoExact", true); row.addProperty("status", "PASS");
    }

    private void cargo() {
        var cargo = new ItemStack(Items.STONE, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated attraction cargo"));
        check(ItemStack.matches(player.getInventory().getItem(8), cargo) && player.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN), "Native attraction changed cargo/anger control");
    }

    private void finish(Throwable failure) {
        if (finished) return; finished = true;
        NeoForge.EVENT_BUS.unregister(ticker); NeoForge.EVENT_BUS.unregister(stopping);
        for (var owned : ownedMobs) owned.discard();
        if (player != null) { player.getInventory().clearContent(); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
        if (channel != null) channel.finishAndReleaseAll();
        for (var chunk : tickets) level.setChunkForced(chunk.x, chunk.z, false);
        boolean retired = ownedMobs.stream().allMatch(owned -> owned.isRemoved() && level.getEntity(owned.getUUID()) == null)
                && (player == null || player.isRemoved() && level.getEntity(player.getUUID()) == null && !level.players().contains(player))
                && (channel == null || !channel.isOpen()) && tickets.stream().noneMatch(chunk -> level.getForcedChunks().contains(chunk.toLong()));
        report.addProperty("actorsChannelAndTicketsRetired", retired);
        if (failure == null && !retired) failure = new AssertionError("Attraction resources did not retire");
        report.addProperty("passed", failure == null);
        if (failure != null) { report.addProperty("error", failure.toString()); failure.printStackTrace(); }
        try {
            var output = FMLPaths.GAMEDIR.get().resolve("cookery-proof.json"); var pending = output.resolveSibling("cookery-proof.pending");
            Files.writeString(pending, report.toString()); Files.move(pending, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception writeFailure) { throw new IllegalStateException("Could not publish native attraction result", writeFailure); }
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
