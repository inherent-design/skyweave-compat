/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** One explicit integrated-world handler control; no TCP or elevator-motion claim. */
final class ClientVehiclePacketProbe {
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = mc.gameDirectory.toPath();
    private boolean submitted;

    ClientVehiclePacketProbe() { NeoForge.EVENT_BUS.addListener(this::tick); }

    private void tick(ClientTickEvent.Post event) {
        if (submitted || mc.player == null || mc.getSingleplayerServer() == null) return;
        Path request = root.resolve("vehicle-admission-request.json");
        if (!Files.isRegularFile(request)) return;
        submitted = true;
        try {
            if (Files.size(request) > 4096) throw new IllegalStateException("Oversized vehicle request");
            var declaration = JsonParser.parseString(Files.readString(request)).getAsJsonObject();
            var server = mc.getSingleplayerServer();
            if (!"vehicle-admission".equals(declaration.get("owner").getAsString())
                    || !"Debug World".equals(declaration.get("world").getAsString())
                    || !server.getWorldPath(LevelResource.ROOT).toRealPath().equals(root.resolve("saves/Debug World").toRealPath()))
                throw new IllegalStateException("Vehicle request is not for the original DEV Debug World");
            long expiry = declaration.get("expiresEpochMillis").getAsLong();
            if (expiry <= System.currentTimeMillis() || expiry > System.currentTimeMillis() + 15000)
                throw new IllegalStateException("Vehicle request is expired or not immediate");
            if (Files.exists(root.resolve("vehicle-admission-result.json"))) throw new IllegalStateException("Vehicle result already exists");
            var playerId = mc.player.getUUID();
            server.execute(() -> {
                var result = new JsonObject();
                result.addProperty("runId", declaration.get("runId").getAsString());
                try {
                    if (System.currentTimeMillis() >= expiry) throw new IllegalStateException("Vehicle request expired before execution");
                    var player = server.getPlayerList().getPlayer(playerId);
                    if (player == null) throw new IllegalStateException("Original integrated player disconnected");
                    var level = player.serverLevel();
                    var packet = Class.forName("com.charliewk.subelevators.network.SelectFloorPacket");
                    var constructor = packet.getConstructor(BlockPos.class, int.class);
                    var handle = packet.getMethod("handle", packet, IPayloadContext.class);
                    var context = (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(), new Class<?>[]{IPayloadContext.class},
                            (proxy, method, args) -> {
                                if (method.getName().equals("player")) return player;
                                throw new IllegalStateException("Unexpected native payload-context access: " + method.getName());
                            });
                    BlockPos spectatorTarget = new BlockPos(320032, 128, 320032);
                    BlockPos target = new BlockPos(320000, 128, 320000);
                    if (level.hasChunkAt(spectatorTarget) || level.hasChunkAt(target)) throw new IllegalStateException("Negative targets are already loaded; choose a new declared control");
                    var originalMode = player.gameMode.getGameModeForPlayer();
                    try {
                        player.setGameMode(GameType.SPECTATOR);
                        handle.invoke(null, constructor.newInstance(spectatorTarget, 128), context);
                        result.addProperty("spectatorLoadedTarget", level.hasChunkAt(spectatorTarget));
                        if (level.hasChunkAt(spectatorTarget)) throw new IllegalStateException("Native spectator refusal loaded a chunk");
                        player.setGameMode(GameType.CREATIVE);
                        result.addProperty("targetLoadedBefore", level.hasChunkAt(target));
                        handle.invoke(null, constructor.newInstance(target, 128), context);
                        boolean loaded = level.hasChunkAt(target);
                        result.addProperty("targetLoadedAfter", loaded);
                        boolean expected = declaration.get("expectNativeChunkLoad").getAsBoolean();
                        if (loaded != expected) throw new IllegalStateException("Native chunk-load outcome differs from declared control");
                        if (declaration.has("control")) {
                            player.setGameMode(originalMode);
                            var control = declaration.getAsJsonObject("control");
                            var pos = new BlockPos(control.get("x").getAsInt(), control.get("y").getAsInt(), control.get("z").getAsInt());
                            if (!level.hasChunkAt(pos)) throw new IllegalStateException("Positive Sable control is not loaded");
                            var cabinType = Class.forName("com.charliewk.subelevators.SubElevator");
                            var cabin = cabinType.getMethod("byBlock", net.minecraft.world.level.Level.class, BlockPos.class).invoke(null, level, pos);
                            if (cabin == null || !cabinType.getMethod("cabinId").invoke(cabin).toString().equals(control.get("body").getAsString()))
                                throw new IllegalStateException("Positive control is not on the declared owned cabin");
                            var targetY = cabinType.getMethod("getCurrentTargetY", net.minecraft.world.level.Level.class);
                            Object before = targetY.invoke(cabin, level);
                            int requested = control.get("floorY").getAsInt();
                            if (Integer.valueOf(requested).equals(before)) throw new IllegalStateException("Positive floor is already selected");
                            result.addProperty("loadedPlotControl", true);
                            result.addProperty("targetBefore", before == null ? null : ((Integer) before));
                            handle.invoke(null, constructor.newInstance(pos, requested), context);
                            Object after = targetY.invoke(cabin, level);
                            result.addProperty("targetAfter", after == null ? null : ((Integer) after));
                            if (!Integer.valueOf(requested).equals(after)) throw new IllegalStateException("Loaded in-reach native floor request was not accepted");
                            result.addProperty("positiveFloorPassed", true);
                        }
                        result.addProperty("passed", true);
                    } finally { player.setGameMode(originalMode); }
                } catch (Exception failure) {
                    result.addProperty("passed", false);
                    result.addProperty("failure", failure.toString());
                }
                try {
                    Files.writeString(root.resolve("vehicle-admission-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(result) + "\n", StandardOpenOption.CREATE_NEW);
                } catch (Exception failure) { throw new IllegalStateException("Cannot retain native vehicle result", failure); }
            });
        } catch (Exception failure) {
            com.mojang.logging.LogUtils.getLogger().error("Native vehicle control refused before submission", failure);
            var result = new JsonObject(); result.addProperty("passed", false); result.addProperty("submitted", false);
            result.addProperty("failure", failure.toString());
            try {
                Files.writeString(root.resolve("vehicle-admission-result.json"), result + "\n", StandardOpenOption.CREATE_NEW);
            } catch (Exception retentionFailure) {
                com.mojang.logging.LogUtils.getLogger().error("Cannot retain vehicle refusal", retentionFailure);
            }
        }
    }
}
