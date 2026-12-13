/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native server authority/custody controls; constructed actors are not two rendered clients. */
final class CarryOnStackProbe {
    private MinecraftServer pending;
    CarryOnStackProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending == null) return;
            var server = pending; pending = null; run(server);
        });
    }
    private void run(MinecraftServer server) {
        var report = new JsonObject(); var cases = new JsonArray(); report.add("cases", cases);
        boolean repaired = System.getProperty("neighbors.probe.carryonStack").equals("repaired");
        report.addProperty("expectedRepair", repaired);
        report.addProperty("compatLoaded", net.neoforged.fml.ModList.get().isLoaded("skyweave_compat"));
        report.addProperty("reformLoaded", net.neoforged.fml.ModList.get().isLoaded("reform"));
        var mods = new JsonArray(); net.neoforged.fml.ModList.get().getMods().stream().map(info -> info.getModId()).sorted().forEach(mods::add);
        report.add("actualLoadedMods", mods);
        report.addProperty("scope", "Original CarryOn PlacementHandler and native mount event. Constructed server actors with mock outbound connections, arranged carried NBT and deliberate native mount/spawn denials. No client attachment, natural permission, or multiplayer render claim.");
        try {
            check(server.isSameThread(), "CarryOn control left server thread");
            var version = net.neoforged.fml.ModList.get().getModContainerById("carryon").orElseThrow().getModInfo().getVersion().toString();
            check(version.equals("2.2.6"), "Unreviewed CarryOn provider: " + version); report.addProperty("provider", version);
            for (var kind : java.util.List.of("bee", "chicken")) for (boolean far : java.util.List.of(false, true)) for (var refusal : java.util.List.of("none", "mount", "spawn")) {
                boolean deny = refusal.equals("mount"), denySpawn = refusal.equals("spawn");
                var row = new JsonObject(); cases.add(row); row.addProperty("entity", kind); row.addProperty("refusal", refusal); row.addProperty("farPlacementBranch", far);
                var actor = actor(server, kind + refusal + far + "-carrier"); var target = actor(server, kind + refusal + far + "-target");
                var actorChannel = connection(actor); var targetChannel = connection(target);
                Entity template = kind.equals("bee") ? EntityType.BEE.create(server.overworld()) : EntityType.CHICKEN.create(server.overworld());
                check(template != null, "Native entity missing");
                template.setCustomName(Component.literal("Retained " + kind)); template.setPos(1.5, 65, .5);
                actor.setPos(.5, 65, .5); target.setPos(far ? 3.5 : 1.5, 65, .5);
                var manager = Class.forName("tschipp.carryon.common.carry.CarryOnDataManager");
                var data = manager.getMethod("getCarryData", Player.class).invoke(null, actor);
                var dataType = data.getClass(); dataType.getMethod("setEntity", Entity.class).invoke(data, template);
                var before = ((net.minecraft.nbt.CompoundTag)dataType.getMethod("getNbt").invoke(data)).copy();
                UUID carriedId = template.getUUID(); int[] attempts = {0};
                java.util.function.Consumer<EntityMountEvent> listener = event -> {
                    if (event.getEntityMounting().getUUID().equals(carriedId) && event.isMounting()) {
                        attempts[0]++; if (deny) event.setCanceled(true);
                    }
                };
                int[] spawnAttempts = {0};
                java.util.function.Consumer<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> spawnListener = event -> {
                    if (event.getEntity().getUUID().equals(carriedId)) { spawnAttempts[0]++; if (denySpawn) event.setCanceled(true); }
                };
                NeoForge.EVENT_BUS.addListener(listener); NeoForge.EVENT_BUS.addListener(spawnListener);
                try {
                    Class.forName("tschipp.carryon.common.carry.PlacementHandler").getMethod("tryStackEntity", ServerPlayer.class, Entity.class).invoke(null, actor, target);
                    boolean carrying = (boolean)dataType.getMethod("isCarrying").invoke(data);
                    Entity placed = server.overworld().getEntity(carriedId);
                    row.addProperty("mountAttempts", attempts[0]); row.addProperty("carryingAfter", carrying);
                    row.addProperty("placedAfter", placed != null); row.addProperty("mounted", placed != null && placed.getVehicle() == target);
                    row.addProperty("savedNbtEqual", before.equals(dataType.getMethod("getNbt").invoke(data)));
                    row.addProperty("spawnAttempts", spawnAttempts[0]);
                    check(spawnAttempts[0] == 1, "Native placement did not reach one spawn attempt");
                    check(attempts[0] == (repaired && denySpawn ? 0 : 1), "Native placement did not reach exactly one mount attempt: " + row);
                    if (!deny && !denySpawn) check(!carrying && placed != null && placed.getVehicle() == target, "Ordinary native stack differs");
                    else if (repaired) check(carrying && placed == null && before.equals(dataType.getMethod("getNbt").invoke(data)), "Refused stack lost custody or left a spawned duplicate");
                    else if (denySpawn) check(!carrying && placed == null, "Original spawn-refusal custody failure not reproduced");
                    else check(!carrying && placed != null && placed.getVehicle() == null, "Original refused-stack failure not reproduced");
                    if (!deny && !denySpawn) {
                        var broadcast = new java.util.ArrayList<net.minecraft.network.protocol.Packet<?>>();
                        var tracker = new net.minecraft.server.level.ServerEntity(server.overworld(), target, 3, false, broadcast::add);
                        tracker.sendChanges(); targetChannel.runPendingTasks();
                        var own = passengerPackets(targetChannel); var others = broadcast.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.game.ClientboundSetPassengersPacket).toList();
                        row.addProperty("trackingPassengerPackets", others.size()); row.addProperty("ownPassengerPackets", own.size());
                        check(others.size() == 1, "Tracking recipient missed the native mount packet");
                        check(own.size() == (repaired ? 1 : 0), "Native owner passenger route differs: " + row);
                        if (repaired) check(own.getFirst() == others.getFirst(), "Owner and tracking recipients received different facts");
                        tracker.sendChanges(); targetChannel.runPendingTasks();
                        check(passengerPackets(targetChannel).isEmpty(), "Unchanged relationship was published again");
                        placed.stopRiding(); tracker.sendChanges(); targetChannel.runPendingTasks();
                        var ownRemoval = passengerPackets(targetChannel);
                        check(ownRemoval.size() == (repaired ? 1 : 0), "Owner removal route differs");
                        if (repaired) check(ownRemoval.getFirst().getPassengers().length == 0, "Owner retained a retired passenger");
                        row.addProperty("ownRemovalPackets", ownRemoval.size());
                    }
                    row.addProperty("passed", true);
                } finally {
                    NeoForge.EVENT_BUS.unregister(listener); NeoForge.EVENT_BUS.unregister(spawnListener);
                    for (var passenger : java.util.List.copyOf(target.getPassengers())) if (passenger.getUUID().equals(carriedId)) { passenger.stopRiding(); passenger.discard(); }
                    Entity placed = server.overworld().getEntity(carriedId); if (placed != null) placed.discard();
                    dataType.getMethod("clear").invoke(data); actorChannel.finishAndReleaseAll(); targetChannel.finishAndReleaseAll();
                    check(server.overworld().getEntity(carriedId) == null, "Owned stack entity not retired");
                    row.addProperty("resetClean", true);
                }
            }
            report.addProperty("passed", true);
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); }
        try { Files.writeString(java.nio.file.Path.of("carryon-stack-proof.json"), report.toString()); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
        server.halt(false);
    }
    private static ServerPlayer actor(MinecraftServer server, String label) {
        return new ServerPlayer(server, server.overworld(), new GameProfile(UUID.nameUUIDFromBytes(label.getBytes(java.nio.charset.StandardCharsets.UTF_8)), "CarryProbe"), ClientInformation.createDefault());
    }
    private static EmbeddedChannel connection(ServerPlayer player) {
        var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        new ServerGamePacketListenerImpl(player.server, connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        return channel;
    }
    private static java.util.List<net.minecraft.network.protocol.game.ClientboundSetPassengersPacket> passengerPackets(EmbeddedChannel channel) {
        var result = new java.util.ArrayList<net.minecraft.network.protocol.game.ClientboundSetPassengersPacket>(); Object packet;
        while ((packet = channel.readOutbound()) != null)
            if (packet instanceof net.minecraft.network.protocol.game.ClientboundSetPassengersPacket passengers) result.add(passengers);
        return result;
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
