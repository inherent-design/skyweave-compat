/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.SteamerBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.SteamerBlockEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

/** Real crosshair Use and native integrated packets, with setup and observations on the server. */
final class ClientCookerySteamerProbe {
    private record Case(String name, int count, boolean creative, boolean empty, boolean cancel) { }
    private static final List<Case> CASES = List.of(new Case("single", 1, false, false, false),
            new Case("stacked", 2, false, false, false), new Case("full-stack", 64, false, false, false),
            new Case("creative", 2, true, false, false), new Case("empty", 2, false, true, false),
            new Case("late-canceled", 2, false, false, true));
    private static final Minecraft MC = Minecraft.getInstance();
    private static final BlockPos BASE = new BlockPos(0, 81, 0);
    private static volatile boolean active;
    private static boolean repaired, used, waitingForCapture, captured;
    private static int index, ticks, frames, useFrame, nativeUses, canceledPlacements;
    private static ServerPlayer player;
    private static java.util.UUID actor;
    private static ItemStack held, expectedHeld;
    private static JsonElement beforeNbt;
    private static JsonObject proof, before;
    private static CompletableFuture<JsonObject> pending;

    static {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,
                (net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) -> {
                    if (owns(event.getEntity()) && event.getPos().equals(hitTarget())
                            && event.getHand() == InteractionHand.MAIN_HAND) nativeUses++;
                });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,
                (net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event) -> {
                    if (active && player != null && event.getEntity() == player && CASES.get(index).cancel
                            && event.getPos().equals(hitTarget().above())) {
                        event.setCanceled(true);canceledPlacements++;
                    }
                });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            if (active && MC.screen == null) frames++;
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> {
            if (!active) return;
            try { tick(); }
            catch (Throwable failure) {
                active = false;proof.addProperty("status", "FAIL");proof.addProperty("error", failure.toString());
                var trace = new JsonArray();for (var frame : failure.getStackTrace()) { if (trace.size() == 16) break;trace.add(frame.toString()); }
                proof.add("errorFrames", trace);write();
            }
        });
    }

    static void start(String mode) throws Exception {
        check(!active && List.of("original", "repaired").contains(mode), "Explicit nonoverlapping steamer expectation required");
        var marker = MC.gameDirectory.toPath().resolve("misc-review-fixture.json");
        check(JsonParser.parseString(Files.readString(marker)).getAsJsonObject().get("owner").getAsString()
                .equals("portfolio8-steamer-player"), "Wrong steamer fixture owner");
        check(MC.getSingleplayerServer() != null && MC.player != null && MC.level != null && MC.screen == null,
                "Owned integrated steamer player required");
        repaired = mode.equals("repaired");
        check(OptionalIntegrations.enabled(Feature.COOKERY_STEAMER_CONTENTS) == repaired, "Loaded steamer choice differs");
        proof = new JsonObject();proof.addProperty("status", "RUNNING");proof.addProperty("mode", mode);
        proof.addProperty("scope", "Actual integrated player and crosshair game-mode Use, native placement packets, filled items from native drop queries and Inventory.add, server/client slot and held-component observations. Arranged inputs, no OS input/TCP/natural cooking/actual block break or pickup/disk/full playing claim.");
        proof.add("cases", new JsonArray());actor = MC.player.getUUID();active = true;index = ticks = frames = 0;
        used = waitingForCapture = captured = false;pending = setup();write();
    }

    private static CompletableFuture<JsonObject> setup() {
        return onServer(() -> {
            var server = MC.getSingleplayerServer();check(server != null && server.getPlayerCount() == 1, "Wrong steamer server");
            player = server.getPlayerList().getPlayer(actor);
            check(player != null && player.getGameProfile().getName().equals("ViewerWitness"), "Wrong steamer actor");
            var level = player.serverLevel();var scenario = CASES.get(index);
            nativeUses = canceledPlacements = 0;
            player.closeContainer();player.setGameMode(scenario.creative ? GameType.CREATIVE : GameType.SURVIVAL);
            player.getInventory().clearContent();player.getInventory().selected = 0;
            for (var p : BlockPos.betweenClosed(BASE.offset(-3, -1, -3), BASE.offset(6, 3, 4)))
                level.setBlockAndUpdate(p, p.getY() == BASE.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            var resident = filled(BASE, "Resident steamer food");
            var source = filled(BASE.east(3), "Incoming steamer food");
            var single = source.dropAsItem(level).getFirst();
            if (scenario.empty) single.remove(DataComponents.BLOCK_ENTITY_DATA);
            check(single.getMaxStackSize() == 64 && single.getCount() == 1, "Native filled stack limit changed");
            for (int i = 0; i < scenario.count; i++) {
                var offer = single.copy();check(player.getInventory().add(offer) && offer.isEmpty(), "Native inventory merge refused");
            }
            held = player.getMainHandItem();expectedHeld = single.copyWithCount(scenario.count);
            check(ItemStack.matches(held, expectedHeld), "Native merge changed held components");
            var cargo = new ItemStack(Items.DIAMOND, 7);cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated steamer cargo"));
            player.getInventory().setItem(20, cargo);
            beforeNbt = nbt(resident.saveWithoutMetadata(level.registryAccess()));
            // Combining native tiers calls SteamerItem.place directly from the block interaction,
            // bypassing ItemStack.useOn and its NeoForge placement event. Exercise late cancellation
            // on ordinary new placement, where native CommonHooks actually publishes that event.
            if (scenario.cancel) level.setBlockAndUpdate(hitTarget(), Blocks.STONE.defaultBlockState());
            // A raised support lets the native ray hit the steamer's top within ordinary reach.
            level.setBlockAndUpdate(hitTarget().offset(0, 1, 2), Blocks.STONE.defaultBlockState());
            player.connection.teleport(hitTarget().getX() + .5, 83, 2.5, 180, 60);level.setDayTime(6000);
            player.inventoryMenu.broadcastFullState();before = observe();return before;
        });
    }

    private static void tick() throws Exception {
        check(MC.isSameThread() && MC.player != null && MC.level != null && !MC.isPaused() && ++ticks < 1200,
                "Steamer actor/deadline changed");
        var lease = JsonParser.parseString(Files.readString(MC.gameDirectory.toPath().resolve("config-review-lease.json"))).getAsJsonObject();
        check(!lease.get("paused").getAsBoolean() && lease.get("validUntilEpochMillis").getAsLong() > System.currentTimeMillis()
                && MC.isWindowActive(), "Steamer desktop access lost");
        if (!pending.isDone()) return;
        var state = pending.join();var scenario = CASES.get(index);
        if (!used) {
            if (frames < 3 || MC.player.isCreative() != scenario.creative || MC.screen != null
                    || !state.get("held").equals(stack(MC.player.getMainHandItem(), MC.player.registryAccess()))
                    || !(MC.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(hitTarget())
                    || !(MC.level.getBlockEntity(BASE) instanceof SteamerBlockEntity readySteamer)
                    || !state.get("slots").equals(slots(readySteamer))) return;
            var row = new JsonObject();row.addProperty("case", scenario.name);row.add("before", state);
            row.addProperty("placementRoute", scenario.cancel ? "Native ItemStack.useOn/CommonHooks new placement" : "Native SteamerBlock.useItemOn direct tier merge; no CommonHooks placement event");
            row.addProperty("actualCrosshair", hit.toString());proof.getAsJsonArray("cases").add(row);
            row.addProperty("clientUseResult", MC.gameMode.useItemOn(MC.player, InteractionHand.MAIN_HAND, hit).toString());
            used = true;useFrame = frames;pending = onServer(ClientCookerySteamerProbe::observe);write();return;
        }
        if (state.get("nativeUses").getAsInt() == 0 || frames < useFrame + 5) { pending = onServer(ClientCookerySteamerProbe::observe);return; }
        var row = proof.getAsJsonArray("cases").get(index).getAsJsonObject();
        row.add("serverAfter", state);write();
        check(state.get("nativeUses").getAsInt() == 1 && state.get("cargoExact").getAsBoolean(), "Native Use/cargo changed");
        check(state.get("remainingExact").getAsBoolean(), "Native remaining-container count/components changed");
        if (scenario.cancel) {
            check(state.get("canceledPlacements").getAsInt() == 1 && state.get("nbt").equals(beforeNbt)
                    && state.get("half").getAsBoolean() && state.get("cancellationDestinationAir").getAsBoolean(),
                    "Late native cancellation changed resident contents/state or left a placed block");
        } else {
            int expectedResident = !repaired && (scenario.count > 1 || scenario.creative) && !scenario.empty ? 0 : 4;
            check(!state.get("half").getAsBoolean() && state.get("residentFood").getAsInt() == expectedResident
                    && state.get("incomingFood").getAsInt() == (scenario.empty ? 0 : 4), "Native steamer content expectation differs");
            check(state.get("sameHeldIdentity").getAsBoolean() || scenario.count == 1, "Native placement replaced remaining held stack");
        }
        var clientObservation = new JsonObject();row.add("clientObservation", clientObservation);
        clientObservation.add("held", stack(MC.player.getMainHandItem(), MC.player.registryAccess()));
        clientObservation.addProperty("destinationAir", MC.level.getBlockState(hitTarget().above()).isAir());
        boolean synced = false;
        if (MC.level.getBlockEntity(BASE) instanceof SteamerBlockEntity clientSteamer) {
            clientObservation.add("slots", slots(clientSteamer));clientObservation.addProperty("half", clientSteamer.getBlockState().getValue(SteamerBlock.HALF));
            synced = state.get("slots").equals(clientObservation.get("slots"))
                    && state.get("half").equals(clientObservation.get("half"))
                    && (!scenario.cancel || clientObservation.get("destinationAir").getAsBoolean())
                    && state.get("held").equals(clientObservation.get("held"));
        }
        write();
        if (!synced) {
            pending = onServer(ClientCookerySteamerProbe::observe);return;
        }
        row.addProperty("clientServerComponentsSynchronized", true);row.add("clientSlots", clientObservation.get("slots"));
        if (!captured) { waitingForCapture = true;proof.addProperty("awaitingCapture", true);write();return; }
        row.addProperty("status", "PASS");index++;used = captured = waitingForCapture = false;proof.addProperty("awaitingCapture", false);
        if (index == CASES.size()) { active = false;proof.addProperty("status", "PASS");proof.addProperty("nativeUses", CASES.size());write();return; }
        pending = setup();write();
    }

    static void continueAfterCapture() {
        check(active && waitingForCapture && !captured, "No steamer capture barrier");captured = true;waitingForCapture = false;
    }

    private static JsonObject observe() {
        check(player.server.isSameThread(), "Steamer observation off server thread");
        var steamer = (SteamerBlockEntity) player.level().getBlockEntity(BASE);check(steamer != null, "Resident steamer missing");
        var scenario = CASES.get(index);var row = new JsonObject();row.add("slots", slots(steamer));
        row.add("nbt", nbt(steamer.saveWithoutMetadata(player.registryAccess())));row.add("held", stack(player.getMainHandItem(), player.registryAccess()));
        row.addProperty("half", steamer.getBlockState().getValue(SteamerBlock.HALF));row.addProperty("nativeUses", nativeUses);
        row.addProperty("cancellationDestinationAir", !scenario.cancel || player.level().getBlockState(hitTarget().above()).isAir()
                && player.level().getBlockEntity(hitTarget().above()) == null);
        row.addProperty("canceledPlacements", canceledPlacements);row.addProperty("sameHeldIdentity", player.getMainHandItem() == held);
        row.addProperty("remainingExact", ItemStack.matches(player.getMainHandItem(), expectedHeld.copyWithCount(
                nativeUses == 0 || scenario.cancel || scenario.creative ? scenario.count : scenario.count - 1)));
        var cargo = new ItemStack(Items.DIAMOND, 7);cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated steamer cargo"));
        row.addProperty("cargoExact", ItemStack.matches(player.getInventory().getItem(20), cargo));
        int resident = 0, incoming = 0;
        for (var item : steamer.getItems()) {
            var name = item.get(DataComponents.CUSTOM_NAME);
            if (name != null && name.getString().equals("Resident steamer food")) resident += item.getCount();
            if (name != null && name.getString().equals("Incoming steamer food")) incoming += item.getCount();
        }
        row.addProperty("residentFood", resident);row.addProperty("incomingFood", incoming);return row;
    }

    private static SteamerBlockEntity filled(BlockPos pos, String name) {
        var level = player.serverLevel();var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("kaleidoscope_cookery:steamer"));
        check(block instanceof SteamerBlock, "Native steamer absent");level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(SteamerBlock.HALF, true));
        var entity = (SteamerBlockEntity) level.getBlockEntity(pos);check(entity != null, "Native steamer entity absent");
        var food = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:raw_dough")), 5);
        food.set(DataComponents.CUSTOM_NAME, Component.literal(name));check(entity.placeFood(level, player, food) && food.getCount() == 1, "Native steamer food insertion differs");
        return entity;
    }
    private static JsonArray slots(SteamerBlockEntity entity) {
        var result = new JsonArray();for (var item : entity.getItems()) result.add(stack(item, entity.getLevel().registryAccess()));return result;
    }
    private static CompletableFuture<JsonObject> onServer(java.util.function.Supplier<JsonObject> action) {
        var future = new CompletableFuture<JsonObject>();MC.getSingleplayerServer().execute(() -> {
            try { future.complete(action.get()); } catch (Throwable failure) { future.completeExceptionally(failure); }
        });return future;
    }
    private static boolean owns(net.minecraft.world.entity.player.Player value) { return active && player != null && value == player && !value.level().isClientSide(); }
    private static BlockPos hitTarget() { return CASES.get(index).cancel ? BASE.east() : BASE; }
    private static JsonElement stack(ItemStack value, net.minecraft.core.HolderLookup.Provider registry) {
        return ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registry), value).getOrThrow();
    }
    private static JsonElement nbt(net.minecraft.nbt.CompoundTag value) { return net.minecraft.nbt.NbtOps.INSTANCE.convertTo(com.mojang.serialization.JsonOps.INSTANCE, value); }
    private static void write() {
        proof.addProperty("nativeWorldFrames", frames);proof.addProperty("caseIndex", index);
        try { ProbeStateFiles.write(MC.gameDirectory.toPath().resolve("cookery-steamer-player-proof.json"), proof.toString()); }
        catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
