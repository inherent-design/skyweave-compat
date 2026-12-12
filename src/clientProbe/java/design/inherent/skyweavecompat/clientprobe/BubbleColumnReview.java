/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Native data reload and scheduled column updates, without replacing the provider's fluid logic. */
final class BubbleColumnReview {
    private static final String REVIEW = "skyweave-bubble-review", PACK = "file/" + REVIEW;
    private static final String TAG_FILE = "data/amendments/tags/block/bubble_column_passable.json";
    private static final List<String> IDS = List.of("create:andesite_scaffolding", "create:brass_scaffolding", "create:copper_scaffolding");
    private static final TagKey<Block> PASSABLE = TagKey.create(Registries.BLOCK, ResourceLocation.parse("amendments:bubble_column_passable"));
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final int floor;
    private final List<BlockPos> columns;
    private final JsonArray observations = new JsonArray(), failures = new JsonArray(), frames = new JsonArray();
    private final Map<String, Boolean> originalTags = new LinkedHashMap<>();
    private final byte[] payload;
    private CompletableFuture<Void> pending, reload;
    private Path packRoot;
    private byte[] metadata;
    private Collection<String> originalPacks;
    private WorldDataConfiguration originalConfiguration;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, health;
    private CameraType priorCamera;
    private int phase, epoch, direction, ticks;
    private long sourceAt;
    private boolean snapshotReady, captured, done;

    BubbleColumnReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output, String payloadHash) throws Exception {
        this.mc = mc; this.floor = floor; this.access = access; this.output = output;
        columns = List.of(new BlockPos(23, floor + 1, 20), new BlockPos(26, floor + 1, 20), new BlockPos(29, floor + 1, 20), new BlockPos(32, floor + 1, 20));
        Path file = mc.gameDirectory.toPath().resolve("bubble-bridge-review.json");
        require(Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) < 8192, "Missing bounded bubble review data");
        payload = Files.readAllBytes(file); require(digest(payload).equals(payloadHash), "Bubble review data changed");
        var data = JsonParser.parseString(new String(payload, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        require(!data.get("replace").getAsBoolean() && data.getAsJsonArray("values").size() == 3, "Bubble review must be additive and exact");
        var values = new java.util.HashSet<String>();
        for (var value : data.getAsJsonArray("values")) { var entry = value.getAsJsonObject(); require(!entry.get("required").getAsBoolean(), "Foreign block entry must be optional"); values.add(entry.get("id").getAsString()); }
        require(values.equals(Set.copyOf(IDS)), "Unexpected bubble review block IDs");
        report.addProperty("scope", "One native column class with ordinary water, wet vanilla copper-grate, wet Create scaffold, and dry scaffold/air-above refusal. Original -> additive data ON -> restored OFF; native source swaps and scheduled ticks, no direct bubble-state results or clock/random writes. Not paid bucket placement, entity lift, final particle/mesh/AV, remote or cost acceptance.");
        report.addProperty("fixture", "216 guarded unpaid glass/source/fluid cells on the existing stone floor. Exact block/waterlogging identities checked; liquid centers retire before enclosure. Temporary owned datapack uses the actual authored bytes and is removed only after native deselection/reload and exact file guards.");
        report.addProperty("dataSha256", payloadHash); report.add("observations", observations); report.add("failures", failures); report.add("frames", frames);
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check(); require(++ticks < 6000, "Bubble review exceeded tick bound; preserve fixture"); report.addProperty("phase", phase);
        if (pending != null) { if (!pending.isDone()) return false; pending.join(); pending = null; }
        if (reload != null) { if (!reload.isDone()) return false; reload.join(); reload = null; }
        if (phase == 0) {
            require(mc.screen == null && !mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()
                    && !mc.options.keyUp.isDown() && !mc.options.keyJump.isDown() && !mc.options.keyShift.isDown(), "Bubble review refuses existing UI/input");
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot(); priorCamera = mc.options.getCameraType();
            pending = server(() -> {
                emptyActor(); quiet(); health = actor().getHealth(); var w = actor().serverLevel();
                require(Boolean.TRUE.equals(((Supplier<?>) Class.forName("net.mehvahdjukaar.amendments.configs.CommonConfigs").getField("BUBBLE_COLUMN_GRATES").get(null)).get()), "Native bubble-grate option is not enabled");
                for (var pos : columns) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                    require(w.getBlockState(pos.offset(x, -1, z)).is(Blocks.STONE) && w.getBlockEntity(pos.offset(x, -1, z)) == null, "Bubble review floor differs");
                    for (int y = 0; y < 6; y++) require(w.getBlockState(pos.offset(x, y, z)).isAir() && w.getBlockEntity(pos.offset(x, y, z)) == null, "Bubble review refuses occupied cell " + pos.offset(x, y, z));
                }
                var families = new JsonObject();
                for (String id : IDS) {
                    var state = block(id).defaultBlockState(); require(state.hasProperty(BlockStateProperties.WATERLOGGED), "Missing native scaffold waterlogging " + id);
                    require(state.getBlock().getClass().getName().equals("com.simibubi.create.content.decoration.MetalScaffoldingBlock"), "Unexpected native scaffold class " + id);
                    originalTags.put(id, state.is(PASSABLE)); families.addProperty(id, state.getBlock().getClass().getName());
                }
                report.add("nativeScaffoldFamilies", families); report.add("originalTagMembership", new com.google.gson.Gson().toJsonTree(originalTags));
                originalPacks = List.copyOf(mc.getSingleplayerServer().getPackRepository().getSelectedIds());
                originalConfiguration = mc.getSingleplayerServer().getWorldData().getDataConfiguration();
                report.add("originalDataConfiguration", configuration(originalConfiguration));
                require(!originalPacks.contains(PACK), "Review pack is already selected");
                Path world = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toRealPath();
                require(world.equals(mc.gameDirectory.toPath().resolve("saves/animation-packet-flat").toRealPath()), "Wrong bubble review world");
                Path packs = mc.getSingleplayerServer().getWorldPath(LevelResource.DATAPACK_DIR); Files.createDirectories(packs);
                packRoot = packs.resolve(REVIEW); require(!Files.exists(packRoot, LinkOption.NOFOLLOW_LINKS), "Unknown existing bubble review pack");
                // All actor/world/input guards complete before creating only this declared review pack and fixture.
                Files.createDirectory(packRoot); Files.createDirectories(packRoot.resolve(TAG_FILE).getParent());
                var pack = new JsonObject(); var description = new JsonObject(); description.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA));
                description.addProperty("description", "Owned Skyweave bubble-column data review"); pack.add("pack", description);
                metadata = pack.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                Files.write(packRoot.resolve("pack.mcmeta"), metadata, StandardOpenOption.CREATE_NEW);
                Files.write(packRoot.resolve(TAG_FILE), payload, StandardOpenOption.CREATE_NEW);
                for (int i = 0; i < columns.size(); i++) {
                    var pos = columns.get(i);
                    for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 6; y++)
                        w.setBlock(pos.offset(x, y, z), x == 0 && z == 0 ? Blocks.STONE.defaultBlockState() : Blocks.GLASS.defaultBlockState(), 3);
                    for (int y = 1; y < 6; y++) w.setBlock(pos.above(y), i == 3 && y > 2 ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState(), 3);
                    if (i > 0) w.setBlock(pos.above(2), middle(i), 3);
                }
                actor().connection.teleport(27.5, floor + 1, 13.5, 0, -16);
            }); mc.options.setCameraType(CameraType.FIRST_PERSON); phase = 1; return false;
        }
        if (phase == 1) {
            pending = server(() -> {
                checkIdentities();
                var tags = new JsonObject();
                for (String id : IDS) { boolean actual = block(id).defaultBlockState().is(PASSABLE); boolean expected = epoch == 1 || originalTags.get(id); tags.addProperty(id, actual); require(actual == expected, "Native tag selection differs " + id); }
                report.add("currentTagMembership", tags);
                var selected = mc.getSingleplayerServer().getPackRepository().getSelectedIds(); require(selected.contains(PACK) == (epoch == 1), "Native review pack selection differs");
                sourceAt = actor().serverLevel().getGameTime();
                for (var pos : columns) actor().serverLevel().setBlock(pos, (direction == 0 ? Blocks.SOUL_SAND : direction == 1 ? Blocks.MAGMA_BLOCK : Blocks.STONE).defaultBlockState(), 3);
                snapshotReady = false;
            }); phase = 2; return false;
        }
        if (phase == 2) {
            if (!snapshotReady) {
                pending = server(() -> {
                    if (actor().serverLevel().getGameTime() - sourceAt < 60) return;
                    checkIdentities(); var row = inspect(); observations.add(row); report.add("latestNativeObservation", row); snapshotReady = true;
                }); return false;
            }
            if (epoch == 1 && direction == 0 && !captured) { capture("bridge-on-up"); captured = true; }
            if (++direction < 3) { phase = 1; return false; }
            direction = 0;
            if (epoch == 0) {
                pending = server(() -> { var repo = mc.getSingleplayerServer().getPackRepository(); repo.reload(); var selected = new ArrayList<>(originalPacks); selected.add(PACK); reload = mc.getSingleplayerServer().reloadResources(selected); });
                epoch = 1; phase = 1; return false;
            }
            if (epoch == 1) {
                pending = server(() -> { reload = mc.getSingleplayerServer().reloadResources(originalPacks); }); epoch = 2; phase = 1; return false;
            }
            phase = 3; return false;
        }
        if (phase == 3) {
            pending = server(() -> {
                emptyActor(); quiet(); checkIdentities(); var w = actor().serverLevel();
                require(new java.util.HashSet<>(mc.getSingleplayerServer().getPackRepository().getSelectedIds()).equals(new java.util.HashSet<>(originalPacks)), "Original server pack selection not restored");
                // Validate the entire enclosure before the first cleanup write.
                for (var pos : columns) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 6; y++)
                    if (x != 0 || z != 0) { var cell = pos.offset(x, y, z); require(w.getBlockState(cell).is(Blocks.GLASS) && w.getBlockEntity(cell) == null, "Bubble enclosure changed"); }
                // Retire liquid centers first; no pending native fluid source may spill through a removed enclosure.
                for (var pos : columns) for (int y = 5; y >= 0; y--) w.setBlock(pos.above(y), Blocks.AIR.defaultBlockState(), 3);
                for (var pos : columns) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 6; y++)
                    if (x != 0 || z != 0) { var cell = pos.offset(x, y, z); require(w.getBlockState(cell).is(Blocks.GLASS) && w.getBlockEntity(cell) == null, "Bubble enclosure changed"); w.setBlock(cell, Blocks.AIR.defaultBlockState(), 3); }
                removeOwnedPack(); var repo = mc.getSingleplayerServer().getPackRepository(); repo.reload();
                reload = mc.getSingleplayerServer().reloadResources(originalPacks);
                actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch);
            }); mc.options.setCameraType(priorCamera); phase = 4; return false;
        }
        if (phase == 4) {
            pending = server(() -> {
                emptyActor(); quiet(); require(actor().getHealth() == health, "Bubble review changed health");
                var actualConfiguration = mc.getSingleplayerServer().getWorldData().getDataConfiguration();
                report.add("restoredDataConfiguration", configuration(actualConfiguration));
                require(actualConfiguration.dataPacks().getEnabled().equals(originalConfiguration.dataPacks().getEnabled())
                        && actualConfiguration.dataPacks().getDisabled().equals(originalConfiguration.dataPacks().getDisabled())
                        && actualConfiguration.enabledFeatures().equals(originalConfiguration.enabledFeatures()), "Original world datapack values differ after native cleanup reload");
                require(!Files.exists(packRoot, LinkOption.NOFOLLOW_LINKS), "Temporary pack remains"); var w = actor().serverLevel();
                for (var pos : columns) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 6; y++) {
                    var cell = pos.offset(x, y, z); require(w.getBlockState(cell).isAir() && w.getBlockEntity(cell) == null, "Bubble fixture remains " + cell);
                }
                report.addProperty("nativeReset", "216 admitted cells AIR/BE0, exact original datapack configuration, owned temporary pack removed after native deselection/reload, original actor/camera and empty inventory/cursor/items; no particle clearing.");
            }); phase = 5; return false;
        }
        if (phase == 5) {
            require(mc.player.getInventory().isEmpty() && mc.player.containerMenu.getCarried().isEmpty(), "Bubble client custody changed");
            report.addProperty("status", failures.isEmpty() ? "pass_native_tag_reload_columns_and_identity_off_on_off" : "native_column_check_failed_after_fixture_cleanup");
            require(failures.isEmpty(), "Native bubble-column check failed; measured stages and cleanup retained"); done = true; return true;
        }
        throw new IllegalStateException("Unknown bubble review phase");
    }

    private JsonObject inspect() throws Exception {
        var w = actor().serverLevel(); var row = new JsonObject(); row.addProperty("epoch", epoch); row.addProperty("source", direction == 0 ? "soul_sand_up" : direction == 1 ? "magma_down" : "stone_removal");
        row.addProperty("nativeElapsedTicks", w.getGameTime() - sourceAt); var values = new JsonArray(); row.add("columns", values);
        var predicate = BubbleColumnBlock.class.getDeclaredMethod("canExistIn", BlockState.class); predicate.setAccessible(true);
        for (int i = 0; i < columns.size(); i++) {
            var pos = columns.get(i); boolean connected = i < 2 || i == 2 && middle(i).is(PASSABLE); boolean active = direction < 2;
            var column = new JsonObject(); column.addProperty("kind", List.of("ordinary_water", "wet_copper_grate", "wet_create_scaffold", "dry_create_scaffold_air_above").get(i));
            column.addProperty("nativeMiddlePredicate", (Boolean) predicate.invoke(null, i == 0 ? Blocks.WATER.defaultBlockState() : w.getBlockState(pos.above(2))));
            var cells = new JsonArray(); column.add("cells", cells); values.add(column);
            for (int y = 1; y < 6; y++) {
                var cell = pos.above(y); var actual = w.getBlockState(cell); boolean shouldBubble = active && (y == 1 || connected);
                boolean check = !(i > 0 && y == 2); String expected = i == 3 && y > 2 ? "air" : shouldBubble ? "bubble_column" : "water";
                boolean pass;
                if (!check) pass = true;
                else if (expected.equals("air")) pass = actual.isAir();
                else if (expected.equals("bubble_column")) pass = actual.is(Blocks.BUBBLE_COLUMN) && actual.getValue(BubbleColumnBlock.DRAG_DOWN) == (direction == 1);
                else pass = actual.is(Blocks.WATER);
                var r = new JsonObject(); r.addProperty("position", cell.toShortString()); r.addProperty("actual", actual.toString()); r.addProperty("expected", check ? expected : "preserved_native_grate_identity"); r.addProperty("pass", pass); cells.add(r);
                if (!pass) { var failure = r.deepCopy(); failure.addProperty("epoch", epoch); failure.addProperty("source", row.get("source").getAsString()); failures.add(failure); }
            }
        }
        return row;
    }
    private static JsonObject configuration(WorldDataConfiguration value) {
        var result = new JsonObject(); var gson = new com.google.gson.Gson();
        result.add("enabled", gson.toJsonTree(value.dataPacks().getEnabled()));
        result.add("disabled", gson.toJsonTree(value.dataPacks().getDisabled()));
        result.addProperty("enabledFeatures", value.enabledFeatures().toString());
        return result;
    }
    private BlockState middle(int column) {
        var block = column == 1 ? Blocks.COPPER_GRATE : block(IDS.get(0)); return block.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, column != 3);
    }
    private void checkIdentities() {
        var w = actor().serverLevel();
        for (int i = 1; i < columns.size(); i++) {
            var cell = columns.get(i).above(2); var actual = w.getBlockState(cell);
            require(actual.is(middle(i).getBlock()) && actual.getValue(BlockStateProperties.WATERLOGGED) == (i != 3) && w.getBlockEntity(cell) == null, "Native grate identity/waterlogging changed " + cell + ": " + actual);
        }
    }
    private void removeOwnedPack() throws Exception {
        require(!mc.getSingleplayerServer().getPackRepository().getSelectedIds().contains(PACK), "Cannot retire selected review pack");
        var tag = packRoot.resolve(TAG_FILE); var meta = packRoot.resolve("pack.mcmeta");
        require(Files.isRegularFile(tag, LinkOption.NOFOLLOW_LINKS) && Files.isRegularFile(meta, LinkOption.NOFOLLOW_LINKS)
                && java.util.Arrays.equals(Files.readAllBytes(tag), payload) && java.util.Arrays.equals(Files.readAllBytes(meta), metadata), "Owned pack bytes changed");
        var expected = Set.of(packRoot, meta, packRoot.resolve("data"), packRoot.resolve("data/amendments"), packRoot.resolve("data/amendments/tags"), tag.getParent(), tag);
        List<Path> paths; try (var stream = Files.walk(packRoot)) { paths = stream.limit(16).toList(); }
        require(Set.copyOf(paths).equals(expected) && paths.stream().noneMatch(Files::isSymbolicLink), "Unknown entry in owned review pack");
        for (var path : paths.stream().sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
    }
    private ServerPlayer actor() { var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); require(p != null && p.isAlive(), "Bubble actor unavailable"); return p; }
    private void emptyActor() { require(actor().getInventory().isEmpty() && actor().containerMenu == actor().inventoryMenu && actor().containerMenu.getCarried().isEmpty(), "Bubble review requires empty actor"); }
    private void quiet() { require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(21, floor, 18, 35, floor + 10, 23)).isEmpty(), "Bubble review refuses nearby items"); }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task) { return CompletableFuture.runAsync(() -> { try { access.check(); task.check(); } catch (Exception error) { throw new IllegalStateException(error); } }, mc.getSingleplayerServer()); }
    private static Block block(String id) { var b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); require(b != Blocks.AIR, "Missing reviewed block " + id); return b; }
    private static String digest(byte[] data) throws Exception { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data)); }
    private void capture(String name) throws Exception {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = image.getWidth(), h = image.getHeight(); require(w > 0 && h > 0 && w <= 4096 && h <= 4096, "Bubble frame bound");
            var small = new java.awt.image.BufferedImage(640, Math.max(1, h * 640 / w), java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < small.getHeight(); y++) for (int x = 0; x < 640; x++) { int c = image.getPixelRGBA(x * w / 640, y * h / small.getHeight()); small.setRGB(x, y, (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255)); }
            var bytes = new java.io.ByteArrayOutputStream(); require(javax.imageio.ImageIO.write(small, "jpg", bytes) && bytes.size() < 128 * 1024, "Bubble compact frame bound");
            String file = "bubble-" + name + ".jpg"; Files.write(output.resolve(file), bytes.toByteArray(), StandardOpenOption.CREATE_NEW);
            var frame = new JsonObject(); frame.addProperty("file", file); frame.addProperty("boundary", "Posttick prior framebuffer; visual discovery, not same-frame mesh proof"); frames.add(frame);
        }
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
