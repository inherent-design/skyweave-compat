/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.LadderBlock;

/** Controlled original ServerPlayer.doTick kernel; no authenticated input or real-time clock claim. */
final class ParachutistClimbingProbe {
    private ParachutistClimbingProbe() {}

    static JsonObject run(MinecraftServer server) throws Exception {
        var level = server.overworld();
        var origin = level.getSharedSpawnPos().atY(100);
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++)
            level.setBlock(origin.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 3);
        for (int y = 101; y <= 200; y++) {
            level.setBlock(origin.atY(y).north(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(origin.atY(y), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), 3);
        }
        var result = new JsonObject(); var cases = new JsonArray();
        String expectation = System.getProperty("neighbors.probe.parachutistClimbing");
        check(java.util.Set.of("original", "repaired").contains(expectation), "Explicit climbing expectation required");
        boolean repaired = expectation.equals("repaired"); result.addProperty("expectation", expectation);
        for (String mode : java.util.List.of("direct-start-on-ladder", "flight-into-ladder", "equipped-climbing", "clear-air-flight")) {
            var profile = new GameProfile(UUID.randomUUID(), "WingClimbKernel");
            var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                    CommonListenerCookie.createInitial(profile, false));
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000); player.setHealth(1000);
            player.getAbilities().flying = false; player.getAbilities().instabuild = false;
            var suit = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance();
            player.setItemSlot(EquipmentSlot.CHEST, suit);
            boolean clearAir = mode.equals("clear-air-flight");
            boolean startsOnLadder = !clearAir && !mode.equals("flight-into-ladder");
            player.setPos(origin.getX() + (clearAir ? 3.5 : .5), startsOnLadder ? 190 : 210, origin.getZ() + .5);
            player.setYRot(0); player.setXRot(90); player.setOnGround(false); player.setDeltaMovement(0, -.2, 0);
            var row = new JsonObject(); row.addProperty("mode", mode);
            row.addProperty("climbingAtStart", player.onClimbable());
            check(player.onClimbable() == startsOnLadder, "Native initial climbability differs");
            boolean started = !mode.equals("equipped-climbing") && player.tryToStartFallFlying();
            row.addProperty("nativeStartAccepted", started);
            check(started == (!mode.equals("equipped-climbing") && !(startsOnLadder && repaired)), "Native start result differs");
            var steps = new JsonArray(); int climbTicks = 0, flyingClimbTicks = 0, climbingWear = 0;
            try {
                for (int step = 0; step < 100 && !player.onGround(); step++) {
                    var sample = new JsonObject(); sample.addProperty("step", step);
                    boolean beforeClimb = player.onClimbable(); int damageBefore = suit.getDamageValue();
                    sample.addProperty("climbBefore", beforeClimb); sample.addProperty("flyingBefore", WingsuitState.flying(player));
                    sample.addProperty("flightTicksBefore", player.getFallFlyingTicks());
                    sample.addProperty("yBefore", player.getY()); sample.addProperty("damageBefore", damageBefore);
                    // This is the original entire server-player entity tick. No direct wear/motion call,
                    // synthetic flight counter, climbability override, or per-step position assignment.
                    player.doTick();
                    boolean afterClimb = player.onClimbable();
                    if (beforeClimb || afterClimb) climbTicks++;
                    if (afterClimb && WingsuitState.flying(player)) flyingClimbTicks++;
                    if (beforeClimb) climbingWear += suit.getDamageValue() - damageBefore;
                    sample.addProperty("climbAfter", afterClimb); sample.addProperty("flyingAfter", WingsuitState.flying(player));
                    sample.addProperty("flightTicksAfter", player.getFallFlyingTicks());
                    sample.addProperty("yAfter", player.getY()); sample.addProperty("damageAfter", suit.getDamageValue());
                    sample.addProperty("onGround", player.onGround()); steps.add(sample);
                }
            } finally { player.getTextFilter().leave(); }
            check(clearAir ? climbTicks == 0 : climbTicks > 0, "Original motion encountered a different climbability frame");
            if (repaired || mode.equals("equipped-climbing"))
                check(flyingClimbTicks == 0 && climbingWear == 0, "Native climbing retained flight or wear");
            else if (!clearAir)
                check(flyingClimbTicks >= 20 && climbingWear > 0, "Original climbing flight/wear defect not reproduced");
            if (clearAir) check(suit.getDamageValue() > 0, "Unrelated native clear-air timed wear missing");
            row.addProperty("climbTicks", climbTicks); row.addProperty("flyingClimbTicks", flyingClimbTicks);
            row.addProperty("wearDuringClimb", climbingWear); row.addProperty("totalSuitWear", suit.getDamageValue());
            row.add("steps", steps); cases.add(row);
        }
        result.add("cases", cases); result.addProperty("passed", true);
        result.addProperty("scope", "Original tryToStartFallFlying and whole ServerPlayer.doTick on separate owned chest-suit actors and real ladder blocks; controlled synchronous tick kernel, no connected input/Body/timed-client/rope claim. Direct-start case bypasses vanilla client admission deliberately; flight-into-ladder uses native movement after clear-air start.");
        return result;
    }

    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
