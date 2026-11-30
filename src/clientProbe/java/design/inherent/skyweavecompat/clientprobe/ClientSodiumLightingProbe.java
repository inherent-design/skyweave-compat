package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.Files;
import net.caffeinemc.mods.sodium.client.model.light.data.HashLightDataCache;
import net.caffeinemc.mods.sodium.client.model.light.data.LightDataAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;

/** Native item producer, upstream SDL resolver, and actual transformed Sodium cache. No replaced lookup. */
final class ClientSodiumLightingProbe {
    private static final BlockPos A = new BlockPos(3, 82, 3), B = new BlockPos(18, 82, 3), FAR = new BlockPos(30, 82, 22);
    private static final java.util.List<BlockPos> POINTS = java.util.List.of(A, B, FAR, A.below(), B.below(), FAR.below());
    private static int sourceId = -1;
    private static String phase = "unseeded";

    private static void guard() {
        var mc = Minecraft.getInstance();
        if (!Boolean.getBoolean("skyweave_compat.probe.sodiumLighting")
                || !Files.isRegularFile(mc.gameDirectory.toPath().resolve("sodium-qualification.json"))
                || mc.getSingleplayerServer() == null || mc.player == null)
            throw new IllegalStateException("Expected a connected owned Sodium light fixture");
    }
    static void action(String action) throws Exception {
        guard();
        var mc = Minecraft.getInstance(); var server = mc.getSingleplayerServer(); var uuid = mc.player.getUUID();
        switch (action) {
            case "spawn" -> {
                if (!phase.equals("unseeded")) throw new IllegalStateException("Fresh producer required");
                server.submit(() -> {
                    var level = server.overworld(); var player = server.getPlayerList().getPlayer(uuid);
                    level.setDayTime(18000);
                    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                    level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
                    for (int x = 4; x <= 8; x++) for (int z = 6; z <= 10; z++)
                        level.setBlockAndUpdate(new BlockPos(x, 80, z), Blocks.STONE.defaultBlockState());
                    for (var point : java.util.List.of(A, B, FAR))
                        { level.setBlockAndUpdate(point.below(2), Blocks.STONE.defaultBlockState());
                          level.setBlockAndUpdate(point.below(), Blocks.MAGMA_BLOCK.defaultBlockState()); }
                    player.connection.teleport(6.5, 81, 8.5, 180, 0);
                    var item = new ItemEntity(level, A.getX() + .5, A.getY(), A.getZ() + .5, new ItemStack(Items.GLOWSTONE));
                    item.setDeltaMovement(Vec3.ZERO); item.setNoGravity(true); item.setPickUpDelay(32767); item.setUnlimitedLifetime();
                    if (!level.addFreshEntity(item)) throw new AssertionError("Native producer spawn refused");
                    sourceId = item.getId();
                }).get();
                phase = "A"; mc.options.pauseOnLostFocus = false; mc.setScreen(null);
            }
            case "move" -> {
                if (!phase.equals("A")) throw new IllegalStateException("Expected producer at A");
                server.submit(() -> {
                    var item = server.overworld().getEntity(sourceId);
                    if (!(item instanceof ItemEntity)) throw new AssertionError("Native producer missing");
                    item.teleportTo(B.getX() + .5, B.getY(), B.getZ() + .5);
                    item.setDeltaMovement(Vec3.ZERO);
                }).get();
                phase = "B";
            }
            case "remove" -> {
                if (!phase.equals("B")) throw new IllegalStateException("Expected moved producer");
                server.submit(() -> {
                    var item = server.overworld().getEntity(sourceId);
                    if (!(item instanceof ItemEntity)) throw new AssertionError("Native producer missing");
                    item.discard();
                }).get();
                phase = "removed";
            }
            default -> throw new IllegalArgumentException("Unknown producer action");
        }
    }

    static JsonObject snapshot() throws Exception {
        guard();
        var mc = Minecraft.getInstance(); var out = new JsonObject(); out.addProperty("phase", phase);
        out.addProperty("sodiumAdapter", OptionalIntegrations.enabled(Feature.SODIUM_LIGHTING));
        out.addProperty("lifecycleAdapter", OptionalIntegrations.enabled(Feature.LIGHTING_LIFECYCLE));
        var entity = mc.level.getEntity(sourceId); out.addProperty("nativeClientEntityPresent", entity instanceof ItemEntity);
        if (entity != null) { out.addProperty("sourceUUID", entity.getUUID().toString()); out.addProperty("sourcePosition", entity.position().toString()); }
        var resolver = Class.forName("fr0nick.sabledynlights.util.WorldPosResolver").getMethod("getCombinedWorldLight",
                net.minecraft.world.level.BlockAndTintGetter.class, BlockPos.class, int.class);
        var cache = new HashLightDataCache(mc.level);
        var sliceType = Class.forName("net.caffeinemc.mods.sodium.client.world.LevelSlice");
        var cloneType = Class.forName("net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSectionCache");
        var contextType = Class.forName("net.caffeinemc.mods.sodium.client.world.cloned.ChunkRenderContext");
        var clonedSections = cloneType.getConstructor(net.minecraft.world.level.Level.class).newInstance(mc.level);
        var rows = new JsonArray(); out.add("points", rows);
        boolean complete = !phase.equals("unseeded");
        for (var position : POINTS) {
            var row = new JsonObject(); row.addProperty("position", position.toShortString());
            boolean loaded = mc.level.hasChunkAt(position); row.addProperty("chunkLoaded", loaded); complete &= loaded;
            int packed = cache.get(position); int clientLight = mc.level.getBrightness(LightLayer.BLOCK, position);
            int resolved = (int) resolver.invoke(null, mc.level, position, clientLight);
            var context = sliceType.getMethod("prepare", net.minecraft.world.level.Level.class, SectionPos.class, cloneType)
                    .invoke(null, mc.level, SectionPos.of(position), clonedSections);
            row.addProperty("nativeSlicePrepared", context != null); complete &= context != null;
            if (context != null) {
                var slice = (net.minecraft.world.level.BlockAndTintGetter) sliceType
                        .getConstructor(net.minecraft.client.multiplayer.ClientLevel.class).newInstance(mc.level);
                try {
                    sliceType.getMethod("copyData", contextType).invoke(slice, context);
                    int sliceLight = slice.getBrightness(LightLayer.BLOCK, position);
                    // Native SDL may also populate client light-engine data at the item position.
                    // Magma retains its original emission and distinguishes the direct emissive branch.
                    complete &= position.getY() == A.getY() ? sliceLight >= 2 : sliceLight == 3;
                    int slicePacked = new HashLightDataCache(slice).get(position);
                    int sliceResolved = (int) resolver.invoke(null, slice, position, sliceLight);
                    row.addProperty("sliceViewClass", slice.getClass().getName());
                    row.addProperty("nativeEmissiveRendering", slice.getBlockState(position).emissiveRendering(slice, position));
                    row.addProperty("nativeEmission", slice.getBlockState(position).getLightEmission(slice, position));
                    row.addProperty("sliceBlockLight", sliceLight);
                    row.addProperty("slicePacked", slicePacked);
                    row.addProperty("sliceCachedBlockLight", LightDataAccess.unpackBL(slicePacked));
                    row.addProperty("sliceCachedSkyLight", LightDataAccess.unpackSL(slicePacked));
                    row.addProperty("sliceOtherPackedBits", slicePacked & ~LightDataAccess.packBL(15));
                    row.addProperty("sliceSDLResolved", sliceResolved);
                } finally { sliceType.getMethod("reset").invoke(slice); }
            }
            row.addProperty("packed", packed); row.addProperty("cachedBlockLight", LightDataAccess.unpackBL(packed));
            row.addProperty("cachedSkyLight", LightDataAccess.unpackSL(packed));
            row.addProperty("otherPackedBits", packed & ~LightDataAccess.packBL(15));
            row.addProperty("clientBlockLight", clientLight); row.addProperty("nativeSDLResolved", resolved);
            row.addProperty("nativeState", mc.level.getBlockState(position).toString()); rows.add(row);
            int nativeBase = position.getY() == A.getY() ? 2 : 3;
            boolean active = phase.equals("A") && (position.equals(A) || position.equals(A.below()))
                    || phase.equals("B") && (position.equals(B) || position.equals(B.below()));
            complete &= active ? resolved > nativeBase : resolved == nativeBase;
        }
        complete &= phase.equals("removed") ? entity == null : entity instanceof ItemEntity;
        var serverValues = mc.getSingleplayerServer().submit(() -> {
            var values = new JsonArray(); var level = mc.getSingleplayerServer().overworld();
            for (var position : POINTS) {
                int nativeLight = level.getBrightness(LightLayer.BLOCK, position);
                int resolved;
                try { resolved = (int) resolver.invoke(null, level, position, nativeLight); }
                catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
                var row = new JsonObject(); row.addProperty("baked", nativeLight); row.addProperty("resolved", resolved);
                values.add(row);
            }
            return values;
        }).get();
        out.add("serverPoints", serverValues);
        for (int i = 0; i < POINTS.size(); i++) {
            int nativeBase = POINTS.get(i).getY() == A.getY() ? 2 : 3;
            var value = serverValues.get(i).getAsJsonObject();
            complete &= value.get("baked").getAsInt() == nativeBase && value.get("resolved").getAsInt() == nativeBase;
        }
        out.addProperty("producerSettled", complete);
        out.addProperty("scope", "Actual stationary native dropped glowstone producer, native SDL resolver and Sodium prepare/copyData LevelSlice plus HashLightDataCache.compute on client thread; ordinary ClientLevel and native magma emissive-rendering branch baselines; no chunk-worker execution, moving-frame, GPU brightness or full-cohort claim");
        return out;
    }
    private ClientSodiumLightingProbe() {}
}
