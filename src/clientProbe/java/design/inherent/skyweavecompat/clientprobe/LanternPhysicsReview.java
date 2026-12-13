package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** One marked fixture: native collision queries, original attack, and original walking input. */
final class LanternPhysicsReview {
    interface Access { void check() throws Exception; }
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final Access access;
    private final java.nio.file.Path output;
    private final boolean resume82;
    private final JsonObject options;
    private final boolean expectedPhysics, writer, reader;
    private final BlockPos lantern, standing;
    private final BlockPos[] cells;
    private final BlockState[] placed;
    private final JsonArray samples = new JsonArray();
    private CompletableFuture<Void> pending;
    private int phase, ticks, age;
    private boolean done;
    private Vec3 priorPosition, walkStart;
    private float priorYaw, priorPitch;
    private CameraType priorCamera;
    private long beforeHit, beforeContact;
    private double maximumAngle;
    private boolean reloaded;
    private long beforeReloadRevision;
    private java.util.List<String> beforeReloadPacks;

    LanternPhysicsReview(Minecraft mc, int floor, Access access, java.nio.file.Path output, boolean resume82, JsonObject options) {
        this.mc = mc; this.access = access; this.output = output; this.resume82 = resume82;
        this.options = options;
        String mode = options == null ? "exercise" : options.get("mode").getAsString();
        if (!java.util.List.of("exercise", "write", "read", "inspect").contains(mode))
            throw new IllegalStateException("Unknown lantern fixture mode");
        if (options != null && !options.get("expectedPhysics").getAsJsonPrimitive().isBoolean())
            throw new IllegalStateException("Lantern physics expectation must be a boolean");
        expectedPhysics = options == null || options.get("expectedPhysics").getAsBoolean();
        writer = mode.equals("write"); reader = mode.equals("read");
        report.addProperty("mode", mode); report.addProperty("expectedPhysics", expectedPhysics);
        if (!net.neoforged.fml.ModList.get().getModContainerById("swinginglanterns")
                .map(mod -> java.util.List.of("1.21.1-2.1.2", "1.21.1-2.1.3").contains(mod.getModInfo().getVersion().toString())).orElse(false))
            throw new IllegalStateException("Lantern fixture requires reviewed Swinging Lanterns 2.1.2 or 2.1.3");
        lantern = new BlockPos(0, floor + 2, -6); standing = lantern.offset(3, -1, 0);
        cells = new BlockPos[]{lantern.above(3), lantern.above(2), lantern.above(), lantern, standing};
        placed = new BlockState[]{Blocks.STONE.defaultBlockState(),
                Blocks.CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y),
                Blocks.CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y),
                Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true),
                Blocks.SOUL_LANTERN.defaultBlockState()};
        report.addProperty("scope", "Integrated logical server/client native hanging-lantern collision, hand-hit, walking contact and fixture teardown; no dedicated/remote/moving/shader/replay claim");
        report.add("samples", samples);
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check();
        if (++ticks > 800) throw new IllegalStateException("Lantern native review exceeded bounded ticks; retain fixture");
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join(); pending = null; age = 0;
        }
        if (phase == 0) {
            if (mc.options.keyUp.isDown() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown())
                throw new IllegalStateException("Lantern fixture refuses held inputs");
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot();
            priorCamera = mc.options.getCameraType();
            pending = server(() -> {
                var actor = actor(); var world = actor.serverLevel(); requireEmptyActor(actor);
                boolean retainedInspection = options != null && options.has("inspectionReportSha256");
                if (retainedInspection) {
                    var file = mc.gameDirectory.toPath().resolve("human-lantern-inspection.json");
                    if (!java.nio.file.Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                            || java.nio.file.Files.size(file) > 128 * 1024)
                        throw new IllegalStateException("Missing bounded human inspection receipt");
                    byte[] bytes = java.nio.file.Files.readAllBytes(file);
                    String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
                    var receipt = com.google.gson.JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    if (!hash.equals(options.get("inspectionReportSha256").getAsString())
                            || !receipt.get("runId").getAsString().equals("77ab5c62-5151-47e8-bed6-505d42a0ddde")
                            || !receipt.get("status").getAsString().equals("HUMAN_INSPECTION_READY")
                            || receipt.getAsJsonObject("fixture").get("intentionallyRetainedCells").getAsInt() != 5)
                        throw new IllegalStateException("Human inspection provenance differs");
                }
                JsonArray savedFixture = null;
                if (reader) {
                    String session = options.get("writerSession").getAsString(), expectedHash = options.get("writerReportSha256").getAsString();
                    if (!session.matches("[0-9]{4}") || !expectedHash.matches("[a-f0-9]{64}"))
                        throw new IllegalStateException("Invalid saved lantern writer identity");
                    var file = mc.gameDirectory.toPath().resolve("packet-sessions/" + session + "/animation-review-result.json");
                    if (!java.nio.file.Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                            || java.nio.file.Files.size(file) > 2 * 1024 * 1024)
                        throw new IllegalStateException("Missing bounded native lantern writer report");
                    byte[] data = java.nio.file.Files.readAllBytes(file);
                    String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
                    var original = com.google.gson.JsonParser.parseString(new String(data, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    if (!hash.equals(expectedHash) || !original.get("status").getAsString().equals("PASS")
                            || !original.getAsJsonObject("lanternPhysics").get("mode").getAsString().equals("write"))
                        throw new IllegalStateException("Saved lantern writer receipt differs");
                    savedFixture = original.getAsJsonObject("lanternPhysics").getAsJsonArray("savedFixture");
                }
                if (resume82) {
                    var priorFile = mc.gameDirectory.toPath().resolve("packet-sessions/0075/animation-review-result.json");
                    if (!java.nio.file.Files.isRegularFile(priorFile, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                            || java.nio.file.Files.size(priorFile) > 2 * 1024 * 1024)
                        throw new IllegalStateException("Missing bounded original82 witness");
                    var prior = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(priorFile)).getAsJsonObject();
                    if (!prior.getAsJsonObject("marker").get("runId").getAsString().equals("c2bbae54-8591-40ac-8b54-74a151c97ab8")
                            || !prior.get("failure").getAsString().contains("Supported hanging lantern lacks native renderer: dev.rilith.swinginglanterns.neoforge.client.NeoForgeSwingingLanternRenderer@"))
                        throw new IllegalStateException("Original82 fixture provenance differs");
                }
                for (int i = 0; i < cells.length; i++) {
                    var tile = world.getBlockEntity(cells[i]);
                    boolean expected = resume82 || reader || retainedInspection ? world.getBlockState(cells[i]).equals(placed[i])
                            && (i == 3 ? tile != null && tile.getClass().getName().equals("dev.rilith.swinginglanterns.blockentity.SwingingLanternBlockEntity") : tile == null)
                            : world.getBlockState(cells[i]).isAir() && tile == null;
                    if (!expected) throw new IllegalStateException("Lantern fixture cell differs before any write: " + cells[i]);
                }
                if (reader) {
                    var actual = fixtureSnapshot(world);
                    report.add("loadedFixture", actual);
                    if (!actual.equals(savedFixture)) throw new IllegalStateException("Fresh native lantern save data differs before fixture mutation");
                    report.addProperty("freshSavedDataMatches", true);
                }
                requireNoDrops();
                var baseline = new JsonObject(); baseline.addProperty("cellsAir", !resume82 && !reader && !retainedInspection);
                baseline.addProperty("exactRetainedHumanInspection", retainedInspection);
                baseline.addProperty("exactRetained82Fixture", resume82);
                baseline.addProperty("freshSavedFixture", reader);
                baseline.addProperty("emptyInventoryAndCursor", true); baseline.addProperty("drops", 0);
                report.add("baseline", baseline);
                if (!resume82 && !reader && !retainedInspection) for (int i = 0; i < cells.length; i++) world.setBlock(cells[i], placed[i], 3);
                actor.setGameMode(GameType.SURVIVAL); approach(actor);
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON); phase = 1; return false;
        }
        if (phase == 1) {
            if (++age < 20 || !mc.level.getBlockState(lantern).equals(placed[3])
                    || mc.level.getBlockEntity(lantern) == null || mc.gameMode.getPlayerMode() != GameType.SURVIVAL) return false;
            aim();
            var tile = mc.level.getBlockEntity(lantern);
            var renderer = mc.getBlockEntityRenderDispatcher().getRenderer(tile);
            if (renderer == null || !renderer.getClass().getName().equals("dev.rilith.swinginglanterns.neoforge.client.NeoForgeSwingingLanternRenderer")
                    || !renderer.getClass().getSuperclass().getName().equals("dev.rilith.swinginglanterns.client.render.SwingingLanternRenderer"))
                throw new IllegalStateException("Supported hanging lantern lacks native renderer: " + renderer);
            var client = collisions(mc.level, mc.player);
            report.add("clientCollisions", client);
            pending = server(() -> {
                var server = collisions(actor().serverLevel(), actor()); report.add("serverCollisions", server);
                if (!server.equals(client)) throw new IllegalStateException("Client/server lantern collision policy differs");
            });
            phase = 2; return false;
        }
        if (phase == 2) {
            aim();
            if (!(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(lantern) || physicsState() == null) {
                if (++age > 100) throw new IllegalStateException("Native lantern ray/render cache not ready");
                return false;
            }
            if (options != null && options.get("mode").getAsString().equals("inspect")) {
                pending = server(() -> actor().setGameMode(GameType.CREATIVE));
                phase = 7; age = 0; return false;
            }
            if (!reloaded && options != null && options.has("reloadResources") && options.get("reloadResources").getAsBoolean()) {
                capture("before-reload");
                LanternSeamWitness.arm("before-reload"); phase = 8; age = 0; return false;
            }
            capture("before-attack");
            LanternSeamWitness.arm("before-attack");
            var state = physicsState(); beforeHit = ((Number) field(state, "lastLocalImpulseMs")).longValue();
            report.add("beforeAttack", snapshot(state));
            var method = Minecraft.class.getDeclaredMethod("startAttack"); method.setAccessible(true);
            report.addProperty("originalStartAttackResult", (Boolean) method.invoke(mc));
            report.addProperty("attackRoute", "Original Minecraft.startAttack with actual native lantern hitResult; no direct impulse or pose write");
            phase = 3; age = 0; return false;
        }
        if (phase == 8) {
            if (++age < 8) return false;
            beforeReloadRevision = design.inherent.skyweavecompat.client.ClientResourceRevision.revision();
            beforeReloadPacks = java.util.List.copyOf(mc.getResourcePackRepository().getSelectedIds());
            var reload = new JsonObject(); reload.addProperty("beforeRevision", beforeReloadRevision);
            reload.addProperty("route", "Original Minecraft.reloadResourcePacks after native lantern render; unchanged pack selection and native physics policy");
            report.add("resourceReload", reload);
            pending = mc.reloadResourcePacks(); phase = 9; return false;
        }
        if (phase == 9) {
            if (++age < 20 || mc.getOverlay() != null) return false;
            long revision = design.inherent.skyweavecompat.client.ClientResourceRevision.revision();
            if (revision <= beforeReloadRevision) throw new IllegalStateException("Lantern reload did not publish a new resource revision");
            if (!beforeReloadPacks.equals(java.util.List.copyOf(mc.getResourcePackRepository().getSelectedIds())))
                throw new IllegalStateException("Lantern reload changed selected resources");
            report.getAsJsonObject("resourceReload").addProperty("afterRevision", revision);
            report.getAsJsonObject("resourceReload").addProperty("completed", true);
            reloaded = true; phase = 2; age = 0; return false;
        }
        if (phase == 7 && options != null && options.get("mode").getAsString().equals("inspect")) {
            if (++age < 10 || mc.gameMode.getPlayerMode() != GameType.CREATIVE) return false;
            capture("human-inspection");
            report.addProperty("status", "human_inspection_ready_fixture_retained");
            report.addProperty("intentionallyRetainedCells", cells.length);
            releaseInputs(); done = true; return true;
        }
        if (phase == 3) {
            var state = physicsState();
            if (state == null) throw new IllegalStateException("Native lantern render state vanished after hit");
            if (age++ < 30) { samples.add(snapshot(state)); return false; }
            var after = snapshot(state); report.add("afterAttack", after);
            capture("after-attack");
            report.add("worldDraws", LanternSeamWitness.snapshot());
            if (options != null && options.has("expectedWorldTop")) {
                int observed = 0;
                for (var element : report.getAsJsonArray("worldDraws")) {
                    var draw = element.getAsJsonObject();
                    if (!draw.get("item").getAsString().equals("minecraft:lantern")) continue;
                    String sprite = options.has("expectedTopSprite") ? options.get("expectedTopSprite").getAsString() : "minecraft:block/lantern";
                    if (!draw.getAsJsonObject("sprites").has(sprite))
                        throw new IllegalStateException("Native lantern draw lacks expected attachment material: " + sprite);
                    var bounds = draw.getAsJsonObject("sprites").getAsJsonObject(sprite).getAsJsonArray("localBounds");
                    if (!draw.get("originalReturned").getAsBoolean() || draw.get("quads").getAsInt() <= 0
                            || Math.abs(bounds.get(4).getAsDouble() - options.get("expectedWorldTop").getAsDouble()) > 0.00001)
                        throw new IllegalStateException("Native world lantern draw has the wrong hanging-model extent");
                    observed++;
                }
                if (observed < 2) throw new IllegalStateException("Missing repeated original native lantern draws");
                report.addProperty("expectedWorldTopVerified", true);
            }
            long impulse = ((Number) field(state, "lastLocalImpulseMs")).longValue();
            if (expectedPhysics ? impulse <= beforeHit || maximumAngle < 0.001 : impulse != beforeHit)
                throw new IllegalStateException("Native lantern attack differs from the admitted physics policy");
            if (!mc.level.getBlockState(lantern).equals(placed[3]))
                throw new IllegalStateException("Native lantern attack changed fixture block");
            pending = server(() -> { requireEmptyActor(actor()); requireNoDrops(); approach(actor()); });
            phase = 4; return false;
        }
        if (phase == 4) {
            aim();
            if (++age < 8) return false;
            var state = physicsState(); beforeContact = ((Number) field(state, "lastPlayerCollisionTick")).longValue();
            walkStart = mc.player.position(); mc.options.keyUp.setDown(true); phase = 5; age = 0; return false;
        }
        if (phase == 5) {
            if (++age < 32) return false;
            mc.options.keyUp.setDown(false);
            var state = physicsState(); report.add("afterWalk", snapshot(state));
            double moved = mc.player.position().distanceTo(walkStart);
            report.addProperty("nativeWalkDistance", moved);
            boolean contact = ((Number) field(state, "lastPlayerCollisionTick")).longValue() > beforeContact;
            report.addProperty("nativePlayerContactObserved", contact);
            if (moved < 1 || contact != expectedPhysics || !mc.level.getBlockState(lantern).equals(placed[3]))
                throw new IllegalStateException("Native walking differs from the admitted physics/contact policy");
            pending = server(() -> {
                var actor = actor(); var world = actor.serverLevel(); requireEmptyActor(actor); requireNoDrops();
                for (int i = 0; i < cells.length; i++)
                    if (!world.getBlockState(cells[i]).equals(placed[i]))
                        throw new IllegalStateException("Lantern fixture drift before teardown: " + cells[i]);
                actor.setGameMode(GameType.CREATIVE);
                actor.connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch);
                if (writer) {
                    report.add("savedFixture", fixtureSnapshot(world));
                    report.addProperty("nativeSaveResult", mc.getSingleplayerServer().saveEverything(true, true, true));
                } else {
                    // Retire only these admitted unpaid fixture blocks, lantern first, without support-loss drops.
                    for (int i : new int[]{3, 4, 2, 1, 0}) world.setBlock(cells[i], Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
                }
            });
            phase = 6; return false;
        }
        if (phase == 6) {
            if (++age < 30 || mc.gameMode.getPlayerMode() != GameType.CREATIVE) return false;
            for (int i = 0; i < cells.length; i++) {
                if (writer ? !mc.level.getBlockState(cells[i]).equals(placed[i])
                        : !mc.level.getBlockState(cells[i]).isAir() || mc.level.getBlockEntity(cells[i]) != null) return false;
            }
            pending = server(() -> {
                requireEmptyActor(actor()); requireNoDrops();
                for (int i = 0; i < cells.length; i++)
                    if (writer ? !actor().serverLevel().getBlockState(cells[i]).equals(placed[i])
                            : !actor().serverLevel().getBlockState(cells[i]).isAir() || actor().serverLevel().getBlockEntity(cells[i]) != null)
                        throw new IllegalStateException("Lantern server fixture did not retire");
                var reset = new JsonObject(); reset.addProperty("cellsAir", !writer); reset.addProperty("blockEntities", writer ? 1 : 0);
                reset.addProperty("intentionallyRetainedCells", writer ? cells.length : 0);
                reset.addProperty("emptyInventoryAndCursor", true); reset.addProperty("drops", 0);
                report.add("reset", reset);
            });
            mc.options.setCameraType(priorCamera); phase = 7; return false;
        }
        report.addProperty("status", "pass");
        report.addProperty("cacheScope", "Actual renderer-created native physics observed; no global cache clearing or cache-reuse acceptance");
        done = true; return true;
    }

    void releaseInputs() { mc.options.keyUp.setDown(false); }

    private JsonArray fixtureSnapshot(net.minecraft.server.level.ServerLevel world) {
        var rows = new JsonArray();
        for (BlockPos pos : cells) {
            var row = new JsonObject(); row.addProperty("position", pos.toShortString());
            row.addProperty("state", world.getBlockState(pos).toString());
            var tile = world.getBlockEntity(pos); row.addProperty("blockEntityClass", tile == null ? "none" : tile.getClass().getName());
            row.addProperty("savedBlockEntity", tile == null ? "none" : tile.saveWithFullMetadata(world.registryAccess()).toString());
            rows.add(row);
        }
        return rows;
    }

    private void capture(String label) throws Exception {
        var target = output.resolve("lantern-physics-" + label + ".jpg");
        try (var nativeImage = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int width = nativeImage.getWidth(), height = nativeImage.getHeight();
            if (width < 1 || height < 1 || width > 4096 || height > 4096)
                throw new IllegalStateException("Lantern frame dimensions exceed bounds");
            var raw = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int abgr = nativeImage.getPixelRGBA(x, y);
                raw.setRGB(x, y, (abgr & 0xff00ff00) | ((abgr & 255) << 16) | ((abgr >>> 16) & 255));
            }
            var small = new java.awt.image.BufferedImage(640, Math.max(1, height * 640 / width), java.awt.image.BufferedImage.TYPE_INT_RGB);
            var g = small.createGraphics();
            try { g.drawImage(raw, 0, 0, small.getWidth(), small.getHeight(), null); } finally { g.dispose(); }
            var bytes = new java.io.ByteArrayOutputStream();
            if (!javax.imageio.ImageIO.write(small, "jpg", bytes) || bytes.size() > 256 * 1024)
                throw new IllegalStateException("Lantern compact capture failed or exceeded bound");
            java.nio.file.Files.write(target, bytes.toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW);
        }
        var frame = new JsonObject(); frame.addProperty("file", target.getFileName().toString());
        frame.addProperty("clientGameTime", mc.level.getGameTime()); frame.addProperty("scope", "Actual framebuffer; no exact encoded-mesh/frame join claimed");
        report.add(label + "Frame", frame);
    }

    private JsonObject collisions(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player) {
        var row = new JsonObject(); var context = CollisionContext.of(player);
        boolean hangingEmpty = level.getBlockState(lantern).getCollisionShape(level, lantern, context).isEmpty();
        boolean shapeRetained = !level.getBlockState(lantern).getCollisionShape(level, lantern, CollisionContext.empty()).isEmpty();
        boolean chainEmpty = level.getBlockState(lantern.above()).getCollisionShape(level, lantern.above(), context).isEmpty();
        boolean standingSolid = !level.getBlockState(standing).getCollisionShape(level, standing, context).isEmpty();
        boolean stoneSolid = !level.getBlockState(lantern.above(3)).getCollisionShape(level, lantern.above(3), context).isEmpty();
        row.addProperty("hangingPlayerPassThrough", hangingEmpty); row.addProperty("nonPlayerShapeRetained", shapeRetained);
        row.addProperty("attachedChainPlayerPassThrough", chainEmpty); row.addProperty("standingLanternSolid", standingSolid);
        row.addProperty("stoneControlSolid", stoneSolid);
        if (!hangingEmpty || !shapeRetained || !chainEmpty || !standingSolid || !stoneSolid)
            throw new IllegalStateException("Native lantern collision/control mismatch: " + row);
        return row;
    }

    private void approach(ServerPlayer actor) {
        actor.connection.teleport(lantern.getX() + 0.5, lantern.getY() - 1, lantern.getZ() - 2.1, 0, 0);
    }
    private void aim() {
        var delta = Vec3.atCenterOf(lantern).subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
    }
    private ServerPlayer actor() {
        var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (actor == null || !actor.isAlive()) throw new IllegalStateException("Missing living owned lantern actor");
        return actor;
    }
    private void requireEmptyActor(ServerPlayer actor) {
        if (actor.containerMenu != actor.inventoryMenu || !actor.containerMenu.getCarried().isEmpty())
            throw new IllegalStateException("Lantern fixture refuses open menu or cursor custody");
        for (int i = 0; i < actor.getInventory().getContainerSize(); i++)
            if (!actor.getInventory().getItem(i).isEmpty()) throw new IllegalStateException("Lantern fixture refuses nonempty inventory");
    }
    private void requireNoDrops() {
        if (!actor().serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(lantern).inflate(5)).isEmpty())
            throw new IllegalStateException("Lantern fixture refuses unclassified drops");
    }
    private CompletableFuture<Void> server(Access action) {
        return CompletableFuture.runAsync(() -> {
            try { access.check(); action.check(); } catch (Exception e) { throw new IllegalStateException(e); }
        }, mc.getSingleplayerServer());
    }
    private Object physicsState() throws Exception {
        var type = Class.forName("dev.rilith.swinginglanterns.client.render.SwingingLanternRenderer");
        Field f = type.getDeclaredField("EXPOSURE_CACHES"); f.setAccessible(true);
        var worldCache = ((Map<?, ?>) f.get(null)).get(mc.level);
        if (worldCache == null) return null;
        var states = (Map<?, ?>) field(worldCache, "states"); var state = states.get(lantern.asLong());
        return state == null ? null : field(state, "collisionPhysics");
    }
    private JsonObject snapshot(Object state) throws Exception {
        var row = new JsonObject(); row.addProperty("clientGameTime", mc.level.getGameTime());
        var body = field(state, "body");
        for (String name : new String[]{"hangerLength", "suspensionLength"})
            row.addProperty(name, (Number) body.getClass().getMethod(name).invoke(body));
        for (String key : new String[]{"chainAngleX", "chainAngleZ", "lanternAngleX", "lanternAngleZ", "lanternVelocityX", "lanternVelocityZ", "lastLocalImpulseMs", "lastPlayerCollisionTick"}) {
            var number = (Number) field(state, key);
            if (!Double.isFinite(number.doubleValue())) throw new IllegalStateException("Nonfinite native lantern physics: " + key);
            row.addProperty(key, number);
            if (key.contains("Angle")) maximumAngle = Math.max(maximumAngle, Math.abs(number.doubleValue()));
        }
        return row;
    }
    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(target);
    }
}
