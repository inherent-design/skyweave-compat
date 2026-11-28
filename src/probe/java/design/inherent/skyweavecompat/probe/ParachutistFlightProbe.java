/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

/** Original movement/fall kernel on a real ServerPlayer; no authenticated connection or client acceptance. */
public final class ParachutistFlightProbe {
    private ParachutistFlightProbe() {}

    static JsonObject run(MinecraftServer server) throws Exception {
        var level = server.overworld();
        var origin = level.getSharedSpawnPos();
        int floor = Math.min(level.getMaxBuildHeight() - 60, Math.max(origin.getY() + 20, 100));
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            level.setBlock(origin.atY(floor).offset(x, 0, z), Blocks.STONE.defaultBlockState(), 3);
        var result = new JsonObject();
        boolean protection = design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.PARACHUTIST_SAFE_LANDING);
        boolean body = Boolean.getBoolean("neighbors.probe.parachutistBodyFlight");
        result.addProperty("safeLandingEnabled", protection);
        result.addProperty("equipmentSource", body ? "body" : "chest");
        result.addProperty("connection", "NeoForge GameTest embedded endpoint; no real transport or handshake proof");
        var cases = new JsonArray();
        var modes = new java.util.ArrayList<>(java.util.List.of("never-flew", "severe-flight", "exhausted-after-flight",
                "no-motion-start", "stalled-after-flight", "source-removed", "source-replaced", "native-correction", "grounded-departure"));
        if (body) modes.add("unrelated-actor-flight");
        for (var mode : modes) {
            var profile = new GameProfile(UUID.randomUUID(), "WingFallProbe");
            var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            var connection = new Connection(PacketFlow.SERVERBOUND);
            var channel = new EmbeddedChannel(connection);
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            var grace = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            grace.setAccessible(true); grace.setInt(player, 0);
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            player.setHealth(100);
            player.getAbilities().instabuild = false;
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            var suit = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance();
            if (body) BodyEquipment.prepare(player);
            source(player, suit, body);
            suit = WingsuitState.equipped(player);
            check(!suit.isEmpty(), "Original selected equipment lookup differs");
            player.setPos(origin.getX() + .5, floor + 35, origin.getZ() + .5);
            player.setXRot(90);
            player.setOnGround(false);
            player.setDeltaMovement(0, -3, 0);
            boolean started = !mode.equals("never-flew") && player.tryToStartFallFlying();
            check(started == !mode.equals("never-flew"), "Native flight admission differs");
            check(WingsuitState.flying(player) == started, "Native server flight predicate differs");
            if (mode.equals("no-motion-start")) player.stopFallFlying();
            var falls = new JsonArray();
            Consumer<LivingFallEvent> listener = event -> {
                if (event.getEntity() != player) return;
                check(falls.size() < 8, "Fall trace bound exceeded");
                var row = new JsonObject();
                row.addProperty("onGround", player.onGround());
                row.addProperty("nativeWingFlying", WingsuitState.flying(player));
                row.addProperty("fallFlyingFlag", player.isFallFlying());
                row.addProperty("distance", event.getDistance());
                row.addProperty("healthBefore", player.getHealth());
                row.addProperty("cancelled", event.isCanceled());
                row.addProperty("nativeSupport", player.mainSupportingBlockPos.isPresent());
                falls.add(row);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, listener);
            var steps = new JsonArray();
            boolean departed = false;
            try {
                for (int step = 0; step < 40 && !player.onGround(); step++) {
                    var before = player.position();
                    var row = new JsonObject();
                    row.addProperty("step", step);
                    row.addProperty("nativeWingFlyingBeforeTravel", WingsuitState.flying(player));
                    row.addProperty("yBefore", player.getY());
                    player.travel(Vec3.ZERO);
                    var moved = player.position().subtract(before);
                    if (step == 0 && mode.equals("unrelated-actor-flight")) {
                        check(WingsuitState.flying(player) && !player.onGround(), "Primary native flight was not active");
                        var position = player.position(); var velocity = player.getDeltaMovement();
                        row.add("unrelatedActor", unrelatedFall(server, origin, floor));
                        check(player.position().equals(position) && player.getDeltaMovement().equals(velocity)
                                && WingsuitState.equipped(player) == suit && WingsuitState.flying(player),
                                "Unrelated actor's native fall changed the active flyer");
                    }
                    row.addProperty("onGroundAfterMove", player.onGround());
                    row.addProperty("fallDistanceBeforeServerCheck", player.fallDistance);
                    if (mode.equals("grounded-departure") && player.onGround() && !departed) {
                        // Controlled ordering kernel: native contact was observed by the tick owner,
                        // then an airborne fall-check arrives before a grounded packet consumed it.
                        net.neoforged.neoforge.event.EventHooks.firePlayerTickPost(player);
                        player.stopFallFlying(); player.fallDistance = 0;
                        player.setOnGround(false);
                        player.setPos(origin.getX() + .5, floor + 35, origin.getZ() + .5);
                        player.setDeltaMovement(0, -3, 0);
                        player.doCheckFallDamage(0, 0, 0, false);
                        row.addProperty("arrangePostContactDeparture", true);
                        steps.add(row); departed = true; continue;
                    }
                    // ServerPlayer.checkFallDamage is empty. The accepted movement path calls this separately.
                    player.doCheckFallDamage(moved.x, moved.y, moved.z, player.onGround());
                    row.addProperty("healthAfterServerCheck", player.getHealth());
                    row.addProperty("yAfter", player.getY());
                    steps.add(row);
                    if (step == 0 && mode.equals("stalled-after-flight")) player.stopFallFlying();
                    if (step == 0 && mode.equals("source-removed")) source(player, ItemStack.EMPTY, body);
                    if (step == 0 && mode.equals("source-replaced")) source(player, suit.copy(), body);
                    if (step == 0 && mode.equals("native-correction"))
                        player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
                    if (step == 0 && mode.equals("exhausted-after-flight")) {
                        suit.setDamageValue(suit.getMaxDamage() - 2);
                        WingsuitState.wear(player, 20);
                        check(suit.getDamageValue() == suit.getMaxDamage() - 1 && !suit.isEmpty()
                                && !WingsuitState.usable(player), "Native wear exhaustion/custody differs");
                        var update = net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod("updateFallFlying");
                        update.setAccessible(true); update.invoke(player);
                        check(!player.isFallFlying(), "Native exhaustion did not withdraw flight");
                    }
                }
            } finally {
                NeoForge.EVENT_BUS.unregister(listener);
                player.getTextFilter().leave();
                channel.finishAndReleaseAll();
            }
            check(player.onGround() && Math.abs(player.getY() - (floor + 1)) < .001, "Native landing not reached");
            boolean protectedLanding = protection && java.util.Set.of("severe-flight", "exhausted-after-flight", "stalled-after-flight", "unrelated-actor-flight").contains(mode);
            check(falls.size() == 1 && falls.get(0).getAsJsonObject().get("cancelled").getAsBoolean() == protectedLanding,
                    "Native landing cancellation differs");
            check(protectedLanding ? player.getHealth() == 100 : player.getHealth() < 100,
                    "Native landing health differs from selected policy");
            var row = new JsonObject();
            row.addProperty("mode", mode);
            row.addProperty("startedNativeFlight", started);
            row.addProperty("healthAfter", player.getHealth());
            row.addProperty("suitDamage", suit.getDamageValue());
            row.addProperty("sourceStillSelected", WingsuitState.equipped(player) == suit);
            if (body) BodyEquipment.verify(player, row);
            row.add("steps", steps);
            row.add("fallEvents", falls);
            cases.add(row);
        }
        result.add("cases", cases);
        java.nio.file.Files.writeString(java.nio.file.Path.of("parachutist-flight-progress.json"), result.toString());
        result.add("nativeWall", wall(server, origin, floor, body));
        check(cases.size() == modes.size(), "Incomplete native flight modes");
        result.addProperty("scope", "Native travel and separate ServerPlayer.doCheckFallDamage on owned ServerPlayers/stone platform; explicit native start/stall, source removal/replacement and correction fixture actions; marked chest or Body source, no authenticated TCP, timed episode, or native client claim");
        result.addProperty("passed", true);
        return result;
    }

    private static JsonObject unrelatedFall(MinecraftServer server, net.minecraft.core.BlockPos origin, int floor) throws Exception {
        var profile = new GameProfile(UUID.randomUUID(), "WingOtherFall");
        var player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
        var falls = new JsonArray();
        Consumer<LivingFallEvent> listener = event -> {
            if (event.getEntity() != player) return;
            var row = new JsonObject(); row.addProperty("cancelled", event.isCanceled());
            row.addProperty("distance", event.getDistance()); falls.add(row);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, listener);
        try {
            var grace = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime"); grace.setAccessible(true); grace.setInt(player, 0);
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100); player.setHealth(100);
            player.getAbilities().instabuild = false; player.getAbilities().mayfly = false; player.getAbilities().flying = false;
            BodyEquipment.prepare(player);
            source(player, BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance(), true);
            player.setPos(origin.getX() - 2.5, floor + 35, origin.getZ() + .5);
            player.setOnGround(false); player.setDeltaMovement(0, -3, 0);
            for (int step = 0; step < 40 && !player.onGround(); step++) {
                check(!WingsuitState.flying(player), "Unrelated equipped actor unexpectedly flew");
                var before = player.position(); player.travel(Vec3.ZERO);
                var delta = player.position().subtract(before);
                player.doCheckFallDamage(delta.x, delta.y, delta.z, player.onGround());
            }
            check(player.onGround() && player.getHealth() == 69 && falls.size() == 1
                    && !falls.get(0).getAsJsonObject().get("cancelled").getAsBoolean(),
                    "Another actor's active flight protected this ordinary native fall");
            var result = new JsonObject(); result.addProperty("healthAfter", player.getHealth()); result.add("fallEvents", falls);
            BodyEquipment.verify(player, result);
            result.addProperty("scope", "Separate native Body-equipped ServerPlayer fall while the first actor remains in qualified flight; embedded endpoints, no tracked-client or authenticated multiplayer claim");
            return result;
        } finally { NeoForge.EVENT_BUS.unregister(listener); player.getTextFilter().leave(); channel.finishAndReleaseAll(); }
    }

    private static JsonObject wall(MinecraftServer server, net.minecraft.core.BlockPos origin, int floor, boolean body) throws Exception {
        var level = server.overworld();
        var profile = new GameProfile(UUID.randomUUID(), "WingWallProbe");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        new ServerGamePacketListenerImpl(server, connection, player,
                CommonListenerCookie.createInitial(profile, false));
        var grace = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        grace.setAccessible(true); grace.setInt(player, 0);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100); player.setHealth(100);
        player.getAbilities().instabuild = false; player.getAbilities().mayfly = false; player.getAbilities().flying = false;
        if (body) BodyEquipment.prepare(player);
        source(player, BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance(), body);
        for (int y = floor + 33; y <= floor + 39; y++) for (int z = -4; z <= 4; z++)
            level.setBlock(new net.minecraft.core.BlockPos(origin.getX() + 2, y, origin.getZ() + z), Blocks.STONE.defaultBlockState(), 3);
        player.setPos(origin.getX() + .5, floor + 35, origin.getZ() + .5);
        player.setYRot(-90); player.setXRot(0); player.setOnGround(false); player.setDeltaMovement(3, -.1, 0);
        check(player.tryToStartFallFlying() && WingsuitState.flying(player), "Native wall flight admission differs");
        var damages = new JsonArray();
        var incoming = new JsonArray();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent> beforeDamage = event -> {
            if (event.getEntity() != player) return;
            var row = new JsonObject(); row.addProperty("type", event.getSource().getMsgId());
            row.addProperty("amount", event.getAmount()); row.addProperty("cancelled", event.isCanceled()); incoming.add(row);
        };
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> listener = event -> {
            if (event.getEntity() != player) return;
            var row = new JsonObject(); row.addProperty("type", event.getSource().getMsgId());
            row.addProperty("amount", event.getNewDamage()); damages.add(row);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, beforeDamage);
        NeoForge.EVENT_BUS.addListener(listener);
        var before = player.position(); var velocity = player.getDeltaMovement();
        boolean local = player.isControlledByLocalInstance();
        try { player.travel(Vec3.ZERO); }
        finally { NeoForge.EVENT_BUS.unregister(listener); NeoForge.EVENT_BUS.unregister(beforeDamage);
            player.getTextFilter().leave(); channel.finishAndReleaseAll(); }
        var result = new JsonObject(); result.add("damage", damages); result.add("incomingDamage", incoming);
        result.addProperty("healthAfter", player.getHealth());
        result.addProperty("controlledByLocalInstance", local);
        result.addProperty("positionBefore", before.toString()); result.addProperty("positionAfter", player.position().toString());
        result.addProperty("velocityBefore", velocity.toString()); result.addProperty("velocityAfter", player.getDeltaMovement().toString());
        result.addProperty("horizontalCollision", player.horizontalCollision); result.addProperty("onGround", player.onGround());
        java.nio.file.Files.writeString(java.nio.file.Path.of("parachutist-wall-proof.json"), result.toString());
        check(player.horizontalCollision && !player.onGround() && damages.size() == 1
                && damages.get(0).getAsJsonObject().get("type").getAsString().equals("flyIntoWall")
                && player.getHealth() < 100, "Original native wall damage missing");
        result.addProperty("scope", "Actual original server wingsuit travel against an owned stone wall, separate actor; no direct hurt or fabricated fall event");
        return result;
    }

    private static void source(ServerPlayer player, ItemStack stack, boolean body) {
        if (body) BodyEquipment.replace(player, stack);
        else player.setItemSlot(EquipmentSlot.CHEST, stack);
    }

    /** Loaded only by the explicit Curios-equipped Body fixture; old chest kernels remain available. */
    private static final class BodyEquipment {
        static void prepare(ServerPlayer player) {
            var armor = new ItemStack(Items.IRON_CHESTPLATE); armor.setDamageValue(17);
            player.setItemSlot(EquipmentSlot.CHEST, armor);
            var back = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                    .getStacksHandler("back").orElseThrow().getStacks();
            var backpack = BuiltInRegistries.ITEM.get(ResourceLocation.parse("travelersbackpack:standard")).getDefaultInstance();
            check(!backpack.isEmpty() && back.getSlots() == 1 && back.insertItem(0, backpack, false).isEmpty(),
                    "Actual separate Back backpack admission differs");
        }
        static void replace(ServerPlayer player, ItemStack stack) {
            var slots = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                    .getStacksHandler("body").orElseThrow().getStacks();
            check(slots.getSlots() == 1, "Actual Body slot capacity differs");
            slots.extractItem(0, 1, false);
            check(stack.isEmpty() || slots.insertItem(0, stack, false).isEmpty(), "Actual Body source admission differs");
            check(ItemStack.matches(slots.getStackInSlot(0), stack), "Native Body insertion changed source components");
        }
        static void verify(ServerPlayer player, JsonObject row) {
            var armor = player.getItemBySlot(EquipmentSlot.CHEST);
            var back = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                    .getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0);
            check(armor.is(Items.IRON_CHESTPLATE) && armor.getDamageValue() == 17
                    && BuiltInRegistries.ITEM.getKey(back.getItem()).equals(ResourceLocation.parse("travelersbackpack:standard")),
                    "Flight/fall changed separate chest armor or Back backpack");
            row.addProperty("chestArmorDamage", armor.getDamageValue());
            row.addProperty("separateBackpackPreserved", true);
        }
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
