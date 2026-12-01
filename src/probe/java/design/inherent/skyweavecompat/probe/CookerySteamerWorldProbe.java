/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.SteamerBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.SteamerBlockEntity;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Normal-stop world state and before-first-tick fresh-JVM readback; no clock or saver replacement. */
final class CookerySteamerWorldProbe {
    private static final String OWNER = "skyweave-steamer-world";
    private static final String EXPECTED = "steamer-world-expected.nbt";
    private static final List<BlockPos> POSITIONS = List.of(new BlockPos(384, 100, 384), new BlockPos(384, 101, 384),
            new BlockPos(387, 99, 386), new BlockPos(391, 99, 386), new BlockPos(389, 100, 384), new BlockPos(394, 100, 384));
    private CookerySteamerWorldProbe() { }

    static void armWriter(MinecraftServer server, int originalProgress, JsonObject report) {
        var level = server.overworld();
        for (int index = 2; index < 4; index++) {
            check(level.getBlockEntity(POSITIONS.get(index)) instanceof SteamerBlockEntity, "Completed placed native half missing");
            var entity = (SteamerBlockEntity) level.getBlockEntity(POSITIONS.get(index));
            check(entity.getBlockState().getValue(SteamerBlock.HALF), "Completed portable half shape changed");
            for (int slot = 0; slot < 8; slot++) {
                check(entity.getCookingTime()[slot] == (slot < 4 ? -1 : 0), "Native placed timer array changed");
                check(entity.getCookingProgress()[slot] == (slot < 4 ? originalProgress : 0), "Native placed progress array changed");
            }
        }
        report.addProperty("writerPlacedTimerArraysVerified", true);
        report.addProperty("writerCompletionWorldState", rows(level).toString());
        Consumer<ServerStoppingEvent> observer = new Consumer<>() {
            @Override public void accept(ServerStoppingEvent event) {
                if (event.getServer() != server) return;
                var stopped = new JsonObject();
                try {
                    var root = new CompoundTag(); root.putString("Owner", OWNER); root.putLong("WriterPid", ProcessHandle.current().pid());
                    root.putInt("StopTick", server.getTickCount()); root.putString("WorldGenerator", level.getChunkSource().getGenerator().getClass().getName());
                    check(root.getString("WorldGenerator").equals("net.minecraft.world.level.levelgen.FlatLevelSource"), "Owned flat writer required");
                    root.put("Blocks", rows(level)); NbtIo.writeCompressed(root, FMLPaths.GAMEDIR.get().resolve(EXPECTED));
                    stopped.addProperty("expectedSha256", digest(Files.readAllBytes(FMLPaths.GAMEDIR.get().resolve(EXPECTED))));
                    stopped.addProperty("writerPid", ProcessHandle.current().pid()); stopped.addProperty("stopTick", server.getTickCount());
                    stopped.addProperty("worldGenerator", root.getString("WorldGenerator")); stopped.addProperty("blocks", 6); stopped.addProperty("passed", true);
                } catch (Throwable failure) { stopped.addProperty("passed", false); stopped.addProperty("error", failure.toString()); failure.printStackTrace(); }
                finally { NeoForge.EVENT_BUS.unregister(this); stopped.addProperty("stopObserverRetired", true); }
                try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("steamer-world-stop.json"), stopped.toString()); }
                catch (Exception failure) { throw new IllegalStateException("Cannot retain owned normal-stop receipt", failure); }
            }
        };
        NeoForge.EVENT_BUS.addListener(observer); report.addProperty("normalStopWriterArmed", true);
    }

    static void read(MinecraftServer server) {
        var report = new JsonObject(); var level = server.overworld(); boolean ticket = false;
        try {
            check(server.getTickCount() == 0, "Fresh native world must be read before its first ordinary tick");
            var path = FMLPaths.GAMEDIR.get().resolve(EXPECTED); var expected = NbtIo.readCompressed(path, NbtAccounter.create(1_048_576));
            check(expected.getString("Owner").equals(OWNER) && expected.getLong("WriterPid") > 0 && expected.getLong("WriterPid") != ProcessHandle.current().pid(), "Distinct closed native world writer required");
            check(expected.getString("WorldGenerator").equals(level.getChunkSource().getGenerator().getClass().getName()), "Native world generator changed");
            var expectedRows = expected.getList("Blocks", Tag.TAG_COMPOUND); check(expectedRows.size() == 6, "Exact native world position inventory required");
            ticket = !level.getForcedChunks().contains(new net.minecraft.world.level.ChunkPos(24, 24).toLong());
            if (ticket) level.setChunkForced(24, 24, true);
            level.getChunk(24, 24);
            var actual = rows(level); check(expectedRows.equals(actual), "Native saved block state/components/timer arrays differ before first tick");
            report.addProperty("pid", ProcessHandle.current().pid()); report.addProperty("writerPid", expected.getLong("WriterPid"));
            report.addProperty("nativeReadTick", server.getTickCount()); report.addProperty("writerStopTick", expected.getInt("StopTick"));
            report.addProperty("worldGenerator", expected.getString("WorldGenerator")); report.addProperty("exactPositions", 6);
            report.addProperty("nativeEntityPayloadsExact", 4); report.addProperty("retiredOldPositionsStillAir", 2);
            report.addProperty("expectedSha256", digest(Files.readAllBytes(path))); report.addProperty("observedNativeRows", actual.toString()); report.addProperty("passed", true);
        } catch (Throwable failure) { report.addProperty("passed", false); report.addProperty("error", failure.toString()); failure.printStackTrace(); }
        finally {
            if (ticket) level.setChunkForced(24, 24, false);
            report.addProperty("ownedTicketRetired", !ticket || !level.getForcedChunks().contains(new net.minecraft.world.level.ChunkPos(24, 24).toLong()));
        }
        report.addProperty("scope", "Fresh native JVM reads exact saved block states, native entity payloads/components/timer arrays before first ordinary tick. Closed task-owned flat chunk only; no constructor-player inventory persistence, TCP, personal save, migration, full-cohort or particle rendering claim.");
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("cookery-proof.json"), report.toString()); }
        catch (Exception failure) { throw new IllegalStateException("Cannot retain native world readback", failure); }
    }

    private static ListTag rows(ServerLevel level) {
        var rows = new ListTag();
        for (int index = 0; index < POSITIONS.size(); index++) {
            var pos = POSITIONS.get(index); var row = new CompoundTag(); rows.add(row); row.putLong("Pos", pos.asLong());
            var state = level.getBlockState(pos); row.put("State", NbtUtils.writeBlockState(state));
            if (index < 2) check(state.isAir() && level.getBlockEntity(pos) == null, "Retired native steamer owner reappeared");
            else { check(level.getBlockEntity(pos) instanceof SteamerBlockEntity, "Saved native steamer owner missing"); row.put("Entity", level.getBlockEntity(pos).saveWithoutMetadata(level.registryAccess())); }
        }
        return rows;
    }
    private static String digest(byte[] bytes) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
