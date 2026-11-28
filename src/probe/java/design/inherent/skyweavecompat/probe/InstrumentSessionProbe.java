/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.HandheldAltimeterItem;
import com.google.gson.*;
import java.nio.file.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Marked instrument fixture; original death/automatic respawn, no HUD/protection writes. */
final class InstrumentSessionProbe {
    private final Path root;
    private final JsonObject report = new JsonObject();
    private final JsonArray events = new JsonArray();
    private MinecraftServer server;
    private ServerPlayer player, oldPlayer;
    private String phase = "await-join";
    private boolean respawnPending, finished;
    private int ticks, sequence;

    InstrumentSessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath();
            var marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session") && marker.get("instruments").getAsBoolean(), "Unowned instrument fixture");
            for (var pair : java.util.Map.of("skyweave_compat", "productSha256", "parachutist", "providerSha256").entrySet()) {
                var path = net.neoforged.fml.ModList.get().getModFileById(pair.getKey()).getFile().getFilePath();
                check(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))).equals(marker.get(pair.getValue()).getAsString()), "Loaded instrument input differs");
            }
            report.add("marker", marker); report.add("events", events);
            report.addProperty("scope", "Native immediate death/respawn and equipment publication in one owned level; no private HUD/episode writes");
        } catch (Exception e) { throw new IllegalStateException("Instrument fixture admission failed", e); }
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            check(player == null && e.getEntity() instanceof ServerPlayer, "Unexpected instrument actor");
            player = (ServerPlayer)e.getEntity(); server = player.server;
            check(player.getGameProfile().getName().equals("E0WingProbe") && server.getPlayerCount() == 1, "Wrong instrument actor");
            report.addProperty("memoryConnection", player.connection.getConnection().isMemoryConnection());
            report.addProperty("uuid",player.getUUID().toString());
            server.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true, server);
            server.getGameRules().getRule(GameRules.RULE_DO_IMMEDIATE_RESPAWN).set(true, server);
            for (int x : new int[]{0,30}) for (int dx=-3;dx<=3;dx++) for (int dz=-3;dz<=3;dz++)
                player.serverLevel().setBlock(new BlockPos(x+dx, x==0 ? 100 : 80, dz), Blocks.STONE.defaultBlockState(), 3);
            player.setGameMode(GameType.CREATIVE); player.setNoGravity(true);
            var instruments = BuiltInRegistries.ITEM.stream().filter(i -> i instanceof HandheldAltimeterItem).toList();
            check(instruments.size()==1, "Pinned handheld instrument registry changed");
            player.setItemSlot(EquipmentSlot.MAINHAND, instruments.getFirst().getDefaultInstance());
            player.setRespawnPosition(player.serverLevel().dimension(), new BlockPos(30,101,0), 0, true, false);
            player.connection.teleport(.5,101,.5,0,0); phase="baseline"; record("baseline-arranged"); write();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer next)) return;
            check(phase.equals("await-respawn") && oldPlayer != null && oldPlayer != next, "Unexpected native player replacement");
            check(next.serverLevel() == oldPlayer.serverLevel() && next.connection == oldPlayer.connection, "Native respawn changed level/connection");
            player=next; respawnPending=true; record("native-respawn-event");
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (finished || player == null || e.getServer()!=server) return;
            try {
                check(++ticks<800, "Instrument fixture deadline exceeded");
                if (respawnPending) {
                    check(player.connection.player == player, "Original respawn did not publish its new actor");
                    player.setGameMode(GameType.CREATIVE); player.setNoGravity(true);
                    player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                    player.connection.teleport(30.5,101,.5,0,0);
                    check(player.getMainHandItem().getItem() instanceof HandheldAltimeterItem, "Native keep-inventory lost instrument");
                    respawnPending=false; phase="replacement"; record("replacement-ready");
                }
                var path=root.resolve("instrument-command.json");
                if (Files.isRegularFile(path)) {
                    check(Files.size(path)<2048,"Instrument command bound exceeded");
                    var command=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                    int next=command.get("sequence").getAsInt();
                    if (next>sequence) {
                        check(next==sequence+1,"Nonsequential instrument command"); sequence=next;
                        switch(command.get("operation").getAsString()) {
                            case "replace" -> { check(phase.equals("baseline"),"Instrument baseline missing"); oldPlayer=player; phase="await-respawn"; record("native-kill-request"); player.kill(); }
                            case "finish" -> { check(phase.equals("replacement"),"Instrument replacement missing"); finished=true; phase="complete"; report.addProperty("passed",true); record("complete"); }
                            default -> throw new AssertionError("Unknown instrument fixture command");
                        }
                    }
                }
                write();
            } catch (Throwable t) { t.printStackTrace(); finished=true; phase="failed"; report.addProperty("passed",false); report.addProperty("error",t.toString()); write(); }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> { if(e.getServer()==server) { report.addProperty("nativeServerStopping",true); write(); } });
    }
    private void record(String operation) {
        var row=new JsonObject(); row.addProperty("operation",operation); row.addProperty("serverTick",server.getTickCount());
        row.addProperty("replacementActor",oldPlayer!=null && player!=oldPlayer); row.addProperty("actorTick",player.tickCount); row.addProperty("y",player.getY()); row.addProperty("alive",player.isAlive());
        row.addProperty("held",BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).toString()); events.add(row);
        row.addProperty("newColumnStone",player.serverLevel().getBlockState(new BlockPos(30,80,0)).is(Blocks.STONE));
        row.addProperty("newColumnAtOldGroundAir",player.serverLevel().getBlockState(new BlockPos(30,100,0)).isAir());
    }
    private void write() {
        try { var state=new JsonObject();state.addProperty("phase",phase);state.addProperty("sequence",sequence);if(report.has("error"))state.add("error",report.get("error"));
            Files.writeString(root.resolve("instrument-state.json.tmp"),state.toString());Files.move(root.resolve("instrument-state.json.tmp"),root.resolve("instrument-state.json"),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            Files.writeString(root.resolve("instrument-server-trace.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));
        } catch(Exception e){throw new IllegalStateException(e);}
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
