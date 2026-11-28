/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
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
        var cases = new JsonArray();
        for (var mode : java.util.List.of("never-flew", "severe-flight", "exhausted-after-flight")) {
            var profile = new GameProfile(UUID.randomUUID(), "WingFallProbe");
            var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                    CommonListenerCookie.createInitial(profile, false));
            var grace = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            grace.setAccessible(true); grace.setInt(player, 0);
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            player.setHealth(100);
            player.getAbilities().instabuild = false;
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            var suit = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance();
            player.setItemSlot(EquipmentSlot.CHEST, suit);
            player.setPos(origin.getX() + .5, floor + 35, origin.getZ() + .5);
            player.setXRot(90);
            player.setOnGround(false);
            player.setDeltaMovement(0, -3, 0);
            boolean started = !mode.equals("never-flew") && player.tryToStartFallFlying();
            check(started == !mode.equals("never-flew"), "Native flight admission differs");
            check(WingsuitState.flying(player) == started, "Native server flight predicate differs");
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
                falls.add(row);
            };
            NeoForge.EVENT_BUS.addListener(listener);
            var steps = new JsonArray();
            try {
                for (int step = 0; step < 40 && !player.onGround(); step++) {
                    var before = player.position();
                    var row = new JsonObject();
                    row.addProperty("step", step);
                    row.addProperty("nativeWingFlyingBeforeTravel", WingsuitState.flying(player));
                    row.addProperty("yBefore", player.getY());
                    player.travel(Vec3.ZERO);
                    var moved = player.position().subtract(before);
                    row.addProperty("onGroundAfterMove", player.onGround());
                    row.addProperty("fallDistanceBeforeServerCheck", player.fallDistance);
                    // ServerPlayer.checkFallDamage is empty. The accepted movement path calls this separately.
                    player.doCheckFallDamage(moved.x, moved.y, moved.z, player.onGround());
                    row.addProperty("healthAfterServerCheck", player.getHealth());
                    row.addProperty("yAfter", player.getY());
                    steps.add(row);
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
            }
            check(player.onGround() && Math.abs(player.getY() - (floor + 1)) < .001, "Native landing not reached");
            check(falls.size() == 1 && player.getHealth() < 100, "Original unsafe landing positive missing");
            var row = new JsonObject();
            row.addProperty("mode", mode);
            row.addProperty("startedNativeFlight", started);
            row.addProperty("healthAfter", player.getHealth());
            row.addProperty("suitDamage", suit.getDamageValue());
            row.add("steps", steps);
            row.add("fallEvents", falls);
            cases.add(row);
        }
        result.add("cases", cases);
        result.addProperty("scope", "Direct original native travel and separate ServerPlayer.doCheckFallDamage on owned ServerPlayers/stone platform; no authenticated TCP, timed episode, native client, or Body-slot claim");
        result.addProperty("passed", true);
        return result;
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
