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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Original charge/flight/release ordering before another actor tick; no synthetic event or packet claim. */
final class CanopyChargedReleaseProbe {
    static JsonObject run(MinecraftServer server) {
        var rows = new JsonArray(); boolean passed = true;
        for (var mode : List.of("wing-before-next-tick", "deployed-rig")) {
            var profile = new GameProfile(UUID.nameUUIDFromBytes(("skyweave-charge/" + mode).getBytes(java.nio.charset.StandardCharsets.UTF_8)), "CanopyBowProbe");
            var player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
            var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
            int[] arrows = {0}, nativeTicks = {0}; var stops = new JsonArray();
            try {
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
                new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
                NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
                    if (event.getEntity() instanceof AbstractArrow arrow && arrow.getOwner() == player) arrows[0]++;
                });
                NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre event) -> {
                    if (event.getEntity() == player) nativeTicks[0]++;
                });
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, (LivingEntityUseItemEvent.Stop event) -> {
                    if (event.getEntity() != player) return;
                    var row = new JsonObject(); row.addProperty("canceled", event.isCanceled()); row.addProperty("remaining", event.getDuration()); row.addProperty("wing", WingsuitState.flying(player)); row.addProperty("canopy", ParachuteState.deployed(player)); row.addProperty("nativeActorUpdates", nativeTicks[0]); stops.add(row);
                });
                var suit = item("parachutist:wingsuit"); check(WingsuitRig.attach(suit, item("parachutist:parachute")), "Native charge rig setup refused");
                CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks().setStackInSlot(0, suit);
                player.setPos(.5, 100, .5); player.setOnGround(false); player.fallDistance = 1;
                if (mode.equals("deployed-rig")) { ParachuteState.toggle(player); check(ParachuteState.fullyOpen(player), "Charge positive lacks deployed canopy"); }
                var bow = new ItemStack(Items.BOW); player.setItemInHand(InteractionHand.MAIN_HAND, bow); player.getInventory().setItem(9, new ItemStack(Items.ARROW, 2));
                bow.use(server.overworld(), player, InteractionHand.MAIN_HAND);
                check(player.isUsingItem(), "Original native bow Use did not start");
                for (int i = 0; i < 20; i++) player.doTick();
                check(nativeTicks[0] == 20 && player.isUsingItem() && player.getTicksUsingItem() >= 20 && arrows[0] == 0, "Original actor ticks did not produce a real charge");
                if (mode.equals("wing-before-next-tick")) { player.startFallFlying(); check(WingsuitState.flying(player) && !ParachuteState.deployed(player), "Native wing entry refused"); }
                int tick = player.tickCount, updates = nativeTicks[0];
                player.releaseUsingItem();
                check(player.tickCount == tick && nativeTicks[0] == updates && !player.isUsingItem() && stops.size() == 1, "Native release/tick boundary or cleanup differs");
                boolean wing = mode.equals("wing-before-next-tick");
                boolean accepted = arrows[0] == (wing ? 0 : 1) && player.getInventory().countItem(Items.ARROW) == (wing ? 2 : 1)
                        && bow.getDamageValue() == (wing ? 0 : 1) && stops.get(0).getAsJsonObject().get("canceled").getAsBoolean() == wing;
                var row = new JsonObject(); row.addProperty("case", mode); row.addProperty("engineTickCounter", tick); row.addProperty("nativeActorUpdates", updates); row.addProperty("arrows", arrows[0]); row.addProperty("ammo", player.getInventory().countItem(Items.ARROW)); row.addProperty("bowDamage", bow.getDamageValue()); row.add("nativeStops", stops); row.addProperty("passed", accepted); rows.add(row); passed &= accepted;
                ParachuteState.reset(player);
            } finally { channel.finishAndReleaseAll(); }
        }
        var result = new JsonObject(); result.addProperty("passed", passed); result.add("cases", rows);
        result.addProperty("scope", "Original bow Use plus20full ServerPlayer.doTick charge, native wing entry and release with no intervening actor tick; actual native Stop cancellation/projectile/ammo/wear and deployed-rig positive. Constructed actors/mock outbound; no client input, real packet scheduling, backpack source, hit/damage or whole-cohort claim");
        return result;
    }
    private static ItemStack item(String id) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
