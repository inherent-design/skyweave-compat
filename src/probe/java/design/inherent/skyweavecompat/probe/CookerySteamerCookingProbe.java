/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.SteamerBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.SteamerBlockEntity;
import com.github.ysbbbbbb.kaleidoscopecookery.init.ModParticles;
import com.github.ysbbbbbb.kaleidoscopecookery.init.ModRecipes;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native world ticking and original particle packets; no manual steamer ticks or replacement emitter. */
final class CookerySteamerCookingProbe {
    private record Case(String name, SteamerBlockEntity entity, int occupied, boolean cooks, List<ItemStack> inputs) { }
    private final MinecraftServer server;
    private final ServerLevel level;
    private final ChunkPos chunk = new ChunkPos(24, 24);
    private final List<Case> cases = new ArrayList<>();
    private final JsonObject report = new JsonObject();
    private final JsonArray particles = new JsonArray();
    private final Consumer<ServerTickEvent.Post> ticker = this::tick;
    private final Consumer<ServerStoppingEvent> stopping = this::stopping;
    private CookerySteamerLifecycleProbe lifecycle;
    private EmbeddedChannel channel;
    private ServerPlayer player;
    private ItemStack result;
    private boolean ownedTicket, started, finished;
    private int startTick, deadlineTicks, readyTick = -1;
    private int lowerRipe, upperRipe;

    private CookerySteamerCookingProbe(MinecraftServer server) { this.server = server; level = server.overworld(); }

    static void start(MinecraftServer server) {
        var probe = new CookerySteamerCookingProbe(server);
        try {
            check(ModList.get().getModContainerById("kaleidoscope_cookery").orElseThrow().getModInfo().getVersion().toString().equals("1.7.0-neoforge+mc1.21.1"), "Exact reviewed Cookery17 required");
            probe.ownedTicket = !probe.level.getForcedChunks().contains(probe.chunk.toLong());
            if (probe.ownedTicket) probe.level.setChunkForced(24, 24, true);
            probe.level.getChunk(24, 24);
            NeoForge.EVENT_BUS.addListener(probe.ticker); NeoForge.EVENT_BUS.addListener(probe.stopping);
        } catch (Throwable failure) { probe.finish(failure); }
    }

    private void stopping(ServerStoppingEvent event) { if (event.getServer() == server) finish(new IllegalStateException("Cooking fixture stopped before completion")); }

    private void setup() {
        for (int x = 384; x <= 397; x++) for (int z = 384; z <= 390; z++) level.setBlockAndUpdate(new BlockPos(x, 98, z), Blocks.STONE.defaultBlockState());
        var profile = new GameProfile(UUID.nameUUIDFromBytes("steamer-cooking-packets".getBytes(StandardCharsets.UTF_8)), "SteamerCook");
        player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND); channel = new EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
        player.setGameMode(GameType.SURVIVAL); player.setPos(385.5, 99, 389.5); level.addNewPlayer(player);
        check(level.getEntity(player.getUUID()) == player && level.players().contains(player) && !server.getPlayerList().getPlayers().contains(player), "Constructed native level actor membership differs");
        player.getInventory().setItem(8, cargo());
        var raw = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:raw_dough")));
        var recipe = server.getRecipeManager().getRecipeFor(ModRecipes.STEAMER_RECIPE, new SingleRecipeInput(raw), level).orElseThrow();
        deadlineTicks = recipe.value().getCookTick() + 150;
        check(recipe.value().getCookTick() > 0 && recipe.value().getCookTick() <= 1800, "Selected recipe exceeds bounded native fixture");
        result = recipe.value().assemble(new SingleRecipeInput(raw), level.registryAccess()); check(!result.isEmpty(), "Native dough result missing");
        report.addProperty("nativeRecipe", recipe.id().toString()); report.addProperty("declaredCookTicks", recipe.value().getCookTick());
        report.addProperty("expectedResult", BuiltInRegistries.ITEM.getKey(result.getItem()).toString()); report.addProperty("expectedResultCount", result.getCount());
        level.setBlockAndUpdate(new BlockPos(384, 99, 384), Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
        level.setBlockAndUpdate(new BlockPos(389, 99, 384), Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
        level.setBlockAndUpdate(new BlockPos(394, 99, 384), Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
        // Prepare both tiers before inserting; no overhead solid block replaces the native stacking rule.
        var lower = create(new BlockPos(384, 100, 384), false, false);
        var upper = create(new BlockPos(384, 101, 384), true, true);
        fill("heated-lower-full", lower, 8, true, raw);
        fill("heated-upper-half", upper, 4, true, raw);
        fill("cold-full", create(new BlockPos(389, 100, 384), false, true), 8, false, raw);
        fill("heated-open-full", create(new BlockPos(394, 100, 384), false, false), 8, false, raw);
        startTick = server.getTickCount(); started = true;
        drain(false);
    }

    private SteamerBlockEntity create(BlockPos pos, boolean half, boolean lid) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("kaleidoscope_cookery:steamer")); check(block instanceof SteamerBlock, "Native steamer missing");
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(SteamerBlock.HALF, half).setValue(SteamerBlock.HAS_LID, lid));
        check(level.getBlockEntity(pos) instanceof SteamerBlockEntity, "Native placed steamer absent");
        return (SteamerBlockEntity) level.getBlockEntity(pos);
    }

    private void fill(String name, SteamerBlockEntity entity, int occupied, boolean cooks, ItemStack raw) {
        for (int i = 0; i < occupied; i++) {
            var offered = raw.copy(); offered.set(DataComponents.CUSTOM_NAME, Component.literal(name + " ingredient " + i));
            check(entity.placeFood(level, player, offered) && offered.isEmpty(), "Native insertion/debit differs: " + name);
        }
        cases.add(new Case(name, entity, occupied, cooks, entity.getItems().stream().map(ItemStack::copy).toList()));
    }

    private void tick(ServerTickEvent.Post event) {
        if (finished || event.getServer() != server) return;
        try {
            if (!started) {
                if (level.areEntitiesLoaded(chunk.toLong()) && level.isPositionEntityTicking(new BlockPos(384, 100, 384))) setup();
                return;
            }
            int elapsed = server.getTickCount() - startTick;
            check(elapsed <= deadlineTicks, "Native steamer cooking exceeded recipe time plus150 ordinary ticks");
            check(level.getEntity(player.getUUID()) == player && ItemStack.matches(player.getInventory().getItem(8), cargo()), "Native actor or unrelated cargo changed");
            if (lifecycle != null) {
                for (var value : cases) if (!value.cooks()) {
                    check(level.getBlockEntity(value.entity().getBlockPos()) == value.entity(), "Cold/open native owner changed during lifecycle");
                    for (int slot = 0; slot < 8; slot++) check(ItemStack.matches(value.entity().getItems().get(slot), value.inputs().get(slot)), "Cold/open contents changed during lifecycle");
                }
                drain(false);
                if (lifecycle.tick()) {
                    check(ItemStack.matches(player.getInventory().getItem(8), cargo()), "Lifecycle completion changed unrelated named cargo");
                    for (var value : cases) if (!value.cooks()) for (int slot = 0; slot < 8; slot++) check(ItemStack.matches(value.entity().getItems().get(slot), value.inputs().get(slot)), "Lifecycle completion changed cold/open inputs");
                    report.addProperty("writerFinalCargoVerified", true);
                    if (System.getProperty("neighbors.probe.cookery", "").equals("steamer-world-write")) CookerySteamerWorldProbe.armWriter(server, cases.getFirst().entity().getCookingProgress()[0], report);
                    finish(null);
                }
                return;
            }
            for (var value : cases) {
                check(level.getBlockEntity(value.entity().getBlockPos()) == value.entity(), "Original placed steamer owner changed");
                if (!value.cooks()) for (int slot = 0; slot < 8; slot++) check(ItemStack.matches(value.entity().getItems().get(slot), value.inputs().get(slot)), "Cold/open steamer changed inputs");
            }
            boolean ready = cases.stream().filter(Case::cooks).allMatch(this::ready);
            drain(readyTick >= 0);
            if (!ready) return;
            if (readyTick < 0) {
                readyTick = server.getTickCount(); lowerRipe = upperRipe = 0;
                report.addProperty("ordinaryTicksUntilBothReady", elapsed); return;
            }
            if (server.getTickCount() - readyTick < 20) return;
            check(lowerRipe == 4 && upperRipe == 4, "Native ripe packet cadence differs in exact20tick window: " + lowerRipe + "/" + upperRipe);
            var rows = new JsonArray(); report.add("stations", rows);
            for (var value : cases) {
                var saved = value.entity().saveWithoutMetadata(level.registryAccess());
                var loaded = new SteamerBlockEntity(value.entity().getBlockPos(), value.entity().getBlockState()); loaded.setLevel(level); loaded.loadWithComponents(saved, level.registryAccess());
                check(saved.equals(loaded.saveWithoutMetadata(level.registryAccess())), "Native in-memory NBT roundtrip differs");
                var row = new JsonObject(); row.addProperty("name", value.name()); row.addProperty("occupiedSlots", value.occupied()); row.addProperty("cooked", value.cooks()); row.addProperty("nativeNbtRoundtrip", true); rows.add(row);
            }
            report.add("ripePackets", particles); report.addProperty("ripePacketWindowTicks", 20); report.addProperty("nativeServerTicks", elapsed);
            report.addProperty("lowerRipePackets", lowerRipe); report.addProperty("upperRipePackets", upperRipe);
            String mode = System.getProperty("neighbors.probe.cookery", "");
            if (mode.startsWith("steamer-lifecycle-") || mode.equals("steamer-world-write")) {
                boolean repaired = mode.endsWith("-repaired") || mode.equals("steamer-world-write");
                check(design.inherent.skyweavecompat.OptionalIntegrations.selection().enabled(design.inherent.skyweavecompat.Feature.COOKERY_STEAMER_CONTENTS) == repaired, "Lifecycle mode/adapter selection mismatch");
                report.add("cookedStateBeforeLifecycle", state()); var outcome = new JsonObject(); report.add("lifecycle", outcome);
                lifecycle = new CookerySteamerLifecycleProbe(level, player, cases.getFirst().entity(), cases.get(1).entity(), result, repaired, outcome); lifecycle.begin(); return;
            }
            finish(null);
        } catch (Throwable failure) { finish(failure); }
    }

    private boolean ready(Case value) {
        var times = value.entity().getCookingTime();
        check(times.length == 8, "Native steamer timer slot cardinality differs");
        for (int slot = 0; slot < value.occupied(); slot++) if (times[slot] != -1 || !ItemStack.matches(value.entity().getItems().get(slot), result)) return false;
        return true;
    }

    private void drain(boolean capture) {
        channel.runPendingTasks(); Object packet;
        while ((packet = channel.readOutbound()) != null) {
            try {
                if (!capture || !(packet instanceof ClientboundLevelParticlesPacket p) || p.getParticle().getType() != ModParticles.COOKING.get() || p.getCount() != 2) continue;
                check(p.getX() >= 383.7 && p.getX() <= 385.3 && p.getZ() >= 383.7 && p.getZ() <= 385.3, "Ripe particle escaped selected native volume");
                check(p.getY() >= 100.75 && p.getY() < 101.75 && p.getMaxSpeed() == .05f, "Native ripe particle height/speed differs");
                String owner = p.getY() < 101.25 ? "lower-full" : "upper-half";
                if (owner.equals("lower-full")) lowerRipe++; else upperRipe++;
                var row = new JsonObject(); row.addProperty("tick", server.getTickCount()); row.addProperty("owner", owner); row.addProperty("count", p.getCount());
                row.addProperty("x", p.getX()); row.addProperty("y", p.getY()); row.addProperty("z", p.getZ()); row.addProperty("speed", p.getMaxSpeed()); particles.add(row);
            } finally { io.netty.util.ReferenceCountUtil.release(packet); }
        }
    }

    private JsonArray state() {
        var rows = new JsonArray();
        for (var value : cases) {
            var row = new JsonObject(); rows.add(row); row.addProperty("name", value.name()); row.addProperty("blockState", value.entity().getBlockState().toString());
            row.addProperty("nativeOwnerCurrent", level.getBlockEntity(value.entity().getBlockPos()) == value.entity()); row.addProperty("nativeDirectHeatSource", value.entity().hasHeatSource(level));
            var times = new JsonArray(); for (int time : value.entity().getCookingTime()) times.add(time); row.add("nativeCookingTime", times);
            var progress = new JsonArray(); for (int n : value.entity().getCookingProgress()) progress.add(n); row.add("nativeCookingProgress", progress);
            var items = new JsonArray(); for (var stack : value.entity().getItems()) { var item = new JsonObject(); item.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()); item.addProperty("count", stack.getCount()); items.add(item); } row.add("nativeItems", items);
            row.addProperty("nativeSavedState", value.entity().saveWithoutMetadata(level.registryAccess()).toString());
        }
        return rows;
    }

    private static ItemStack cargo() { var s = new ItemStack(Items.DIAMOND, 7); s.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated native steamer cargo")); return s; }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private void finish(Throwable failure) {
        if (finished) return; finished = true;
        try { report.add("finalNativeState", state()); }
        catch (Throwable diagnosticFailure) { report.addProperty("finalNativeStateError", diagnosticFailure.toString()); if (failure == null) failure = diagnosticFailure; }
        NeoForge.EVENT_BUS.unregister(ticker); NeoForge.EVENT_BUS.unregister(stopping);
        if (lifecycle != null) lifecycle.close();
        if (player != null) level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        if (channel != null) channel.finishAndReleaseAll();
        if (ownedTicket) level.setChunkForced(24, 24, false);
        report.addProperty("passed", failure == null); report.addProperty("actorRetired", player == null || player.isRemoved() && level.getEntity(player.getUUID()) == null);
        report.addProperty("channelRetired", channel == null || !channel.isOpen()); report.addProperty("ownedTicketRetired", !ownedTicket || !level.getForcedChunks().contains(chunk.toLong()));
        report.addProperty("scope", "Placed native full/half stacked steamers, native food insertion and ordinary world ticks, native ServerLevel particle packets to a constructed real level player/mock outbound endpoint. Cold/open controls, ingredient/cargo and in-memory NBT custody. No manually invoked steamer tick/particle method or reflection, no physical input/TCP/client particle draw/disk reopen/fullplaying claim.");
        if (failure != null) { report.addProperty("error", failure.toString()); failure.printStackTrace(); }
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("cookery-proof.json"), report.toString()); }
        catch (Exception e) { throw new IllegalStateException("Cannot retain native steamer cooking result", e); }
    }
}
