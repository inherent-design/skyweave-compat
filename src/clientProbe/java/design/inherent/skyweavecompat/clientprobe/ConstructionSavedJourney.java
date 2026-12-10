package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/** Native saved writer and distinct-process reader. Persistent writer state is intentional. */
final class ConstructionSavedJourney {
    private static final BlockPos KILN = new BlockPos(5, 83, 0);
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final Path output;
    private final boolean reader;
    private final JsonObject expected;
    private final long start;
    private final String writerDigest;

    ConstructionSavedJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access, Path output, JsonObject plan, boolean reader) throws Exception {
        this.mc = mc; this.access = access; this.output = output; this.reader = reader;
        access.check();
        Path root = mc.gameDirectory.toPath().toRealPath();
        if (!mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toRealPath()
                .equals(root.resolve("saves/construction-review").toRealPath())) throw new IllegalStateException("Wrong saved world");
        if (reader) {
            var record = plan.getAsJsonObject("writer"); Path source = root.resolve(record.get("path").getAsString()).normalize().toRealPath();
            if (!source.startsWith(root.resolve("packet-sessions")) || !source.getFileName().toString().equals("writer-snapshot.json")
                    || !Files.isRegularFile(source, java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.size(source) > 65536)
                throw new IllegalStateException("Unexpected saved writer witness");
            writerDigest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
            if (!writerDigest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Saved writer witness changed");
            var writer = com.google.gson.JsonParser.parseString(Files.readString(source)).getAsJsonObject();
            if (writer.get("pid").getAsLong() == ProcessHandle.current().pid() || !writer.get("nativeSaveReturned").getAsBoolean())
                throw new IllegalStateException("A distinct saved-writer process is required");
            expected = writer.getAsJsonObject("snapshot");
            server(() -> { requireSnapshot(); return null; });
        } else {
            writerDigest = "none";
            server(() -> {
                for (var p : List.of(KILN, KILN.below())) {
                    var cell = dev.tazer.offgrid.world.Cells.get(world(), p);
                    if (!world().getBlockState(p).isAir() || world().getBlockEntity(p) != null || cell != null && !cell.isEmpty())
                        throw new IllegalStateException("Saved kiln fixture occupied");
                }
                ConstructionMovingJourney.seedFixture(world(), actor(), true);
                world().setBlockAndUpdate(KILN.below(), Blocks.STONE.defaultBlockState());
                world().setBlockAndUpdate(KILN, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ultramarine:brick_kiln")).defaultBlockState());
                var input = handler(Direction.NORTH); var fuel = handler(Direction.UP); var result = handler(Direction.DOWN);
                var primary = item("ultramarine:unfired_roof_tile"); var secondary = item("ultramarine:black_dye_powder");
                var coal = named(new ItemStack(Items.COAL, 2), "construction-saved-fuel");
                var product = named(item("ultramarine:black_roof_tile").copyWithCount(63), "construction-saved-output");
                if (!input.insertItem(0, primary, false).isEmpty() || !input.insertItem(1, secondary, false).isEmpty()
                        || !fuel.insertItem(0, coal, false).isEmpty()) throw new IllegalStateException("Native saved kiln inputs refused");
                ((IItemHandlerModifiable) result).setStackInSlot(0, product);
                return null;
            });
            expected = server(this::snapshot);
        }
        start = server(() -> world().getGameTime());
    }

    JsonObject tick(JsonObject row) throws Exception {
        var elapsed = server(() -> { requireSnapshot(); return world().getGameTime() - start; });
        row.addProperty("stableNativeTicks", elapsed); row.addProperty("freshProcessReader", reader); row.add("expectedSavedData", expected);
        if (elapsed < 45) return null;
        var view = ConstructionSurfaceProbe.state(mc);
        if (view.get("clientStationBlocks").getAsInt() != 7 || view.get("clientStationBlockEntities").getAsInt() != 3
                || view.get("clientStationOverlays").getAsInt() != 1) return null;
        var checks = new JsonObject(); checks.addProperty("unchanged_native_components_and_cells", true);
        checks.addProperty("incompatible_kiln_output_preserves_inputs_across_ticks", true);
        if (!reader) {
            boolean saved = server(() -> mc.getSingleplayerServer().saveEverything(false, true, true));
            if (!saved) throw new IllegalStateException("Native world save did not report success");
            var witness = new JsonObject(); witness.addProperty("pid", ProcessHandle.current().pid());
            witness.addProperty("nativeSaveReturned", true); witness.add("snapshot", server(this::snapshot));
            witness.addProperty("world", "construction-review"); witness.addProperty("persistentFixtureIntentional", true);
            ProbeStateFiles.write(output.resolve("writer-snapshot.json"), witness.toString());
            checks.addProperty("native_save_returned", true); row.addProperty("writerWitness", "writer-snapshot.json");
            row.addProperty("benchState", "Prepared persistent fixture for fresh reader; not empty station");
        } else {
            row.addProperty("writerWitnessSha256", writerDigest);
            var recovered = server(() -> {
                requireSnapshot(); var stacks = new JsonArray();
                for (var side : List.of(Direction.NORTH, Direction.UP, Direction.DOWN)) {
                    var h = handler(side);
                    for (int slot = 0; slot < h.getSlots(); slot++) {
                        var expected = h.getStackInSlot(slot).copy(); var actual = h.extractItem(slot, expected.getCount(), false);
                        if (!ItemStack.matches(expected, actual) || !actor().getInventory().add(actual.copy()))
                            throw new IllegalStateException("Saved kiln recovery changed custody");
                        stacks.add(expected.save(world().registryAccess()).toString());
                    }
                }
                ConstructionMovingJourney.retireSavedFixture(world(), actor());
                world().removeBlock(KILN, false); world().removeBlock(KILN.below(), false); return stacks;
            }); row.add("nativeExtractedKilnStacks", recovered);
            checks.addProperty("distinct_process_fresh_read", true); checks.addProperty("typed_native_item_recovery_before_retirement", true);
            row.addProperty("benchState", "Exact verified fixture retired; empty station reset required");
        }
        return checks;
    }

    private JsonObject snapshot() {
        var o = new JsonObject(); o.add("mixed", ConstructionMovingJourney.savedSnapshot(world()));
        o.addProperty("kilnState", world().getBlockState(KILN).toString()); o.addProperty("supportState", world().getBlockState(KILN.below()).toString());
        var be = world().getBlockEntity(KILN); if (be == null) throw new IllegalStateException("Saved native kiln absent");
        var tag = be.saveWithFullMetadata(world().registryAccess()).copy(); tag.remove("x"); tag.remove("y"); tag.remove("z");
        o.addProperty("kilnBlockEntity", tag.toString()); return o;
    }
    private void requireSnapshot() { var actual = snapshot(); if (!expected.equals(actual)) throw new IllegalStateException("Saved/native fixture changed: " + actual); }
    private net.neoforged.neoforge.items.IItemHandler handler(Direction side) {
        var h = world().getCapability(Capabilities.ItemHandler.BLOCK, KILN, side);
        if (h == null) throw new IllegalStateException("Native saved kiln handler absent: " + side); return h;
    }
    private static ItemStack item(String id) { var s = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))); if (s.isEmpty()) throw new IllegalStateException(id); return s; }
    private static ItemStack named(ItemStack s, String name) { s.set(DataComponents.CUSTOM_NAME, Component.literal(name)); return s; }
    private ServerLevel world() { return mc.getSingleplayerServer().overworld(); }
    private net.minecraft.server.level.ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T server(Supplier<T> action) throws Exception {
        access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return action.get(); }).get(10, TimeUnit.SECONDS);
    }
}
