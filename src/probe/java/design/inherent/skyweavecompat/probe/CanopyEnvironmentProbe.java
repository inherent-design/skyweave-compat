/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitRig;
import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import top.theillusivec4.curios.api.CuriosApi;

/** Original native toggle/retirement on a constructed actor; no input, elapsed travel, or tracking claim. */
final class CanopyEnvironmentProbe {
    static JsonObject run(MinecraftServer server) {
        var profile = new GameProfile(UUID.nameUUIDFromBytes("skyweave-canopy-environment".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "CanopyEnvProbe");
        var player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
        var rows = new JsonArray(); boolean passed = true;
        try {
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
            var suit = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")));
            var canopy = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachute")));
            check(WingsuitRig.attach(suit, canopy), "Native environment rig fixture refused");
            CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks().setStackInSlot(0, suit);
            for (var mode : List.of("clear-air", "ladder", "passenger")) {
                player.stopRiding(); ParachuteState.reset(player); player.stopFallFlying();
                var pos = new BlockPos(0, 80, 0); server.overworld().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                // Cross a native block boundary so the entity's cached feet state follows the setup change.
                player.setPos(2.5, 80, .5); player.setPos(.5, 80, .5); player.setOnGround(false); player.fallDistance = 1;
                check(!WingsuitState.flying(player) && !player.onClimbable() && !ParachuteState.invalidEnvironment(player), "Wrong clear-air native admission");
                ParachuteState.toggle(player); check(ParachuteState.deployed(player) && ParachuteState.fullyOpen(player), "Original canopy toggle did not open instantly");
                Boat boat = null;
                if (mode.equals("ladder")) {
                    server.overworld().setBlockAndUpdate(pos.south(), Blocks.STONE.defaultBlockState());
                    server.overworld().setBlockAndUpdate(pos, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
                    player.setPos(2.5, 80, .5); player.setPos(.5, 80, .5);
                    check(player.onClimbable(), "Actual native ladder did not own climbability");
                } else if (mode.equals("passenger")) {
                    boat = new Boat(server.overworld(), .5, 80, .5);
                    check(player.startRiding(boat, true) && player.isPassenger(), "Native passenger admission failed");
                }
                boolean climbing = player.onClimbable(), passenger = player.isPassenger(), invalid = ParachuteState.invalidEnvironment(player);
                player.doTick();
                var row = new JsonObject(); row.addProperty("case", mode); row.addProperty("nativeClimbing", climbing); row.addProperty("nativePassenger", passenger); row.addProperty("nativeInvalidEnvironment", invalid);
                row.addProperty("openAfterNativeTick", ParachuteState.deployed(player));
                boolean accepted = ParachuteState.deployed(player) == mode.equals("clear-air"); row.addProperty("expectedStowPolicyPassed", accepted); rows.add(row); passed &= accepted;
                player.stopRiding(); if (boat != null) boat.discard(); ParachuteState.reset(player);
            }
        } finally { channel.finishAndReleaseAll(); }
        var result = new JsonObject(); result.addProperty("passed", passed); result.add("cases", rows);
        result.addProperty("scope", "Native toggle in clear air then one original ServerPlayer.doTick after actual ladder block or native Boat passenger entry; exact rig Body source. Constructed actor/mock outbound, fixture position/mount/setup; no client input, elapsed world travel, custom ropes, backpack source or whole-E0 acceptance");
        return result;
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
