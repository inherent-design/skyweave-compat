/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A paid-item native station journey; fixture placement/retirement is explicitly privileged. */
final class StationHandoffReview {
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final BlockPos pos;
    private final Path output;
    private final int ordinal;
    private final String persistence;
    private final JsonObject persistenceSource;
    private final JsonArray stages = new JsonArray(), frames = new JsonArray();
    private final ItemStack diamonds = new ItemStack(Items.DIAMOND, 3), token = new ItemStack(Items.STICK);
    private CompletableFuture<Void> pending;
    private Object station;
    private Vec3 priorPosition;
    private GameType priorMode;
    private CameraType priorCamera;
    private float priorYaw, priorPitch, health;
    private boolean priorGui, done;
    private int priorFov, priorSlot, phase, age, ticks;

    StationHandoffReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output, int ordinal, String persistence, JsonObject persistenceSource) {
        this.mc = mc; this.access = access; this.output = output; this.ordinal = ordinal; pos = new BlockPos(12, floor + 1, 8);
        require(List.of("normal", "writer", "reader").contains(persistence), "Unknown station persistence mode");
        this.persistence = persistence; this.persistenceSource = persistenceSource;
        for (var entry : Map.of("diegesis", "1.0.0-beta.23", "handson_furniture", "1.3.1").entrySet())
            require(net.neoforged.fml.ModList.get().getModContainerById(entry.getKey())
                    .map(m -> m.getModInfo().getVersion().toString().equals(entry.getValue())).orElse(false), "Station review requires exact selected " + entry.getKey());
        diamonds.set(DataComponents.CUSTOM_NAME, Component.literal("Station custody " + ordinal));
        token.set(DataComponents.CUSTOM_NAME, Component.literal("Station held witness " + ordinal));
        report.addProperty("scope", "Original camera ray/startUseItem -> native FocusController -> original ClientStation inventory/station actions and C2S authority -> requestExit. Exact full-component custody and native hand/focus retirement. Repeated around ordinary controls, not OS pointer/widget, remote, all stations, full anatomical fitting, shader or cost acceptance.");
        report.addProperty("fixture", "One guarded unpaid native cabinet on existing stone floor, Survival actor with exactly3nameddiamonds+1namedstick. Native inventories/cursor moves untouched; exact fixture inputs retired only after native exit and custody validation. No focus/body/clock/provider field writes.");
        report.addProperty("ordinal", ordinal); report.add("stages", stages); report.add("frames", frames);
        report.addProperty("persistenceMode", persistence);
    }

    boolean ownsScreen() throws Exception {
        if (phase < 2 || done || mc.screen == null || !mc.screen.getClass().getName().equals("com.pockyl.diegesis.impl.client.focus.FocusScreen")) return false;
        Object active = call(focus(), "station");
        return active != null && pos.equals(call(active, "pos"));
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check(); require(++ticks < 2200, "Station review tick bound; preserve exact fixture");
        report.addProperty("phase", phase); report.addProperty("phaseAge", age);
        if (pending != null) { if (!pending.isDone()) return false; pending.join(); pending = null; }
        if (phase == 0) {
            require(mc.screen == null && !bool(focus(), "isActive"), "Station refuses an existing screen/focus");
            require(!mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown() && !mc.options.keyUp.isDown()
                    && !mc.options.keyJump.isDown() && !mc.options.keyShift.isDown(), "Station refuses held inputs");
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot();
            priorMode = mc.gameMode.getPlayerMode(); priorCamera = mc.options.getCameraType(); priorGui = mc.options.hideGui;
            priorFov = mc.options.fov().get(); priorSlot = mc.player.getInventory().selected;
            pending = server(() -> {
                var p = actor(); emptyActor(); quiet(); health = p.getHealth(); var w = p.serverLevel();
                for (int x = -1; x <= 1; x++) for (int z = -3; z <= 1; z++) {
                    var base = pos.offset(x, -1, z); require(w.getBlockState(base).is(Blocks.STONE) && w.getBlockEntity(base) == null, "Station floor differs " + base);
                    for (int y = 1; y <= 3; y++) {
                        var cell = base.above(y);
                        if (persistence.equals("reader") && cell.equals(pos)) continue;
                        require(w.getBlockState(cell).isAir() && w.getBlockEntity(cell) == null, "Station refuses occupied volume " + cell);
                    }
                }
                var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refurbished_furniture:oak_storage_cabinet"));
                require(block != Blocks.AIR && block.defaultBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING), "Missing native cabinet/facing");
                if (persistence.equals("reader")) validateSavedWriter();
                else { w.setBlock(pos, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), 2); require(container().isEmpty(), "New native cabinet not empty"); }
                p.setGameMode(GameType.SURVIVAL);
                if (!persistence.equals("reader")) p.getInventory().setItem(0, diamonds.copy());
                p.getInventory().setItem(1, token.copy());
                p.getInventory().selected = 1; p.inventoryMenu.broadcastChanges(); p.connection.teleport(12.5, pos.getY(), 5.5, 0, 20);
                stages.add(snapshot("declared_fixture"));
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON); phase = 1; age = 0; return false;
        }
        if (phase == 1) {
            require(++age < 180, "Station actual ray/equip readiness timed out");
            mc.player.getInventory().selected = 1;
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(1));
            if (!ItemStack.matches(mc.player.getMainHandItem(), token) || mc.gameMode.getPlayerMode() != GameType.SURVIVAL) return false;
            var d = Vec3.atCenterOf(pos).subtract(mc.player.getEyePosition());
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)); float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
            mc.player.turn(net.minecraft.util.Mth.wrapDegrees(yaw - mc.player.getYRot()) / .15, (pitch - mc.player.getXRot()) / .15);
            if (age < 20 || !(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) return false;
            var row = new JsonObject(); row.addProperty("stage", "native_ray_use"); row.addProperty("hit", hit.toString()); stages.add(row);
            mc.options.keyUse.setDown(true); var use = Minecraft.class.getDeclaredMethod("startUseItem"); use.setAccessible(true); use.invoke(mc);
            phase = 2; age = 0; return false;
        }
        if (phase == 2) {
            mc.options.keyUse.setDown(false); require(++age < 220, "Native station focus/interactive readiness timed out");
            station = atStation(); if (station == null || !bool(station, "isFocused") || !bool(focus(), "isInteractive")) return false;
            require(call(focus(), "station") == station, "Focus points at another station");
            require(ItemStack.matches(mc.player.getMainHandItem(), token), "Native station entry changed the held stack");
            require(((ItemStack[]) call(call(station, "state"), "getItems", new Class<?>[]{String.class}, "items")).length == 160, "Native storage group differs");
            var view = body("native_station_entered"); report.add("nativeEntry", view); capture("entered");
            pending = server(() -> { var r = snapshot("native_station_entered"); stages.add(r); require(r.get("serverOwnsPlayer").getAsBoolean() && r.get("inventoryDiamonds").getAsInt() == (persistence.equals("reader") ? 0 : 3) && r.get("inventoryToken").getAsInt() == 1 && r.get("cursorDiamonds").getAsInt() == 0, "Native entry custody/user differs"); });
            phase = persistence.equals("reader") ? 7 : 3; age = 0; return false;
        }
        if (phase == 3) {
            require(bool(station, "isFocused") && bool(focus(), "isInteractive"), "Native focus lost before take");
            call(station, "takeFromInventory", new Class<?>[]{int.class}, 0); phase = 4; age = 0; return false;
        }
        if (phase == 4 || phase == 6 || phase == 8 || phase == 10) {
            require(++age < 160, "Native station item action did not settle at phase " + phase);
            int expected = phase;
            pending = server(() -> {
                var r = snapshot("native_action_phase_" + expected); boolean cursor = r.get("cursorDiamonds").getAsInt() == 3;
                report.add("latestServerObservation", r);
                boolean stored = r.get("storageDiamonds").getAsInt() == 3; boolean inv = r.get("inventoryDiamonds").getAsInt() == 3;
                boolean ready = expected == 4 || expected == 8 ? cursor && !stored && !inv
                        : expected == 6 ? stored && r.get("cursorEmpty").getAsBoolean() && !inv : inv && r.get("cursorEmpty").getAsBoolean() && !stored;
                if (ready) { stages.add(r); phase = persistence.equals("writer") && expected == 6 ? 11 : expected + 1; age = 0; }
            }); return false;
        }
        if (phase == 5 || phase == 7) {
            var state = call(station, "state"); var stacks = (ItemStack[]) call(state, "getItems", new Class<?>[]{String.class}, "items");
            if (++age < 3 || (phase == 7 && !ItemStack.matches(stacks[159], diamonds))) { require(age < 160, "Client storage projection did not settle"); return false; }
            require(clickStation(159), "Native station action prediction refused"); phase++; age = 0; return false;
        }
        if (phase == 9) { call(station, "putAwayCarried"); phase = 10; age = 0; return false; }
        if (phase == 11) {
            require(++age < 160, "Native put-away client delivery timed out");
            if (!mc.player.containerMenu.getCarried().isEmpty() || clientCount(diamonds) != (persistence.equals("writer") ? 0 : 3) || clientCount(token) != 1) return false;
            if (persistence.equals("writer") && !ItemStack.matches(((ItemStack[]) call(call(station, "state"), "getItems", new Class<?>[]{String.class}, "items"))[159], diamonds)) return false;
            require(ItemStack.matches(mc.player.getMainHandItem(), token), "Native station action changed the held stack");
            report.add("nativeBeforeExit", body("native_before_exit")); capture("before-exit"); call(focus(), "requestExit"); phase = 12; age = 0; return false;
        }
        if (phase == 12) {
            require(++age < 240, "Native focus/held/body exit did not retire");
            if (bool(focus(), "isActive") || mc.screen != null || hidesHeld() || bodyLocalStation() != null) return false;
            require(mc.options.hideGui == priorGui && mc.options.fov().get() == priorFov, "Native station exit did not restore GUI/FOV option");
            report.add("nativeExit", body("native_exit_retired"));
            pending = server(() -> {
                var r = snapshot("native_exit_retired"); stages.add(r);
                require(!r.get("serverOwnsPlayer").getAsBoolean() && r.get("inventoryDiamonds").getAsInt() == (persistence.equals("writer") ? 0 : 3) && r.get("inventoryToken").getAsInt() == 1
                        && r.get("cursorEmpty").getAsBoolean(), "Native exit custody/user differs");
                if (persistence.equals("writer")) exactStoredItems(); else require(container().isEmpty(), "Native recovered cabinet not empty");
                require(actor().getHealth() == health, "Station changed health"); quiet();
                int count = 0;
                for (int i = 0; i < actor().getInventory().getContainerSize(); i++) {
                    var stack = actor().getInventory().getItem(i);
                    if (!stack.isEmpty()) { require(same(stack, diamonds) || same(stack, token), "Unknown station input at retirement"); count += stack.getCount(); }
                }
                require(count == (persistence.equals("writer") ? 1 : 4), "Station input count differs");
                // Exact unpaid fixture retirement, after native action/exit and full custody guards.
                for (int i = 0; i < actor().getInventory().getContainerSize(); i++) if (!actor().getInventory().getItem(i).isEmpty()) actor().getInventory().setItem(i, ItemStack.EMPTY);
                actor().inventoryMenu.broadcastChanges();
                if (!persistence.equals("writer")) actor().serverLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                actor().getInventory().selected = priorSlot; actor().setGameMode(priorMode);
                actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch);
            });
            mc.options.setCameraType(priorCamera); mc.player.getInventory().selected = priorSlot;
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(priorSlot)); phase = 13; age = 0; return false;
        }
        if (phase == 13) {
            require(++age < 160, "Station reset client delivery timed out");
            if (age < (persistence.equals("writer") ? 45 : 20) || !mc.player.getInventory().isEmpty() || !mc.player.containerMenu.getCarried().isEmpty()
                    || (persistence.equals("writer") ? !mc.level.getBlockState(pos).is(BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refurbished_furniture:oak_storage_cabinet"))) : !mc.level.getBlockState(pos).isAir())
                    || mc.gameMode.getPlayerMode() != priorMode || mc.player.position().distanceToSqr(priorPosition) > .1) return false;
            pending = server(() -> {
                emptyActor(); quiet();
                if (persistence.equals("writer")) {
                    exactStoredItems(); var row = new JsonObject(); row.addProperty("mode", "writer"); row.addProperty("blockState", actor().serverLevel().getBlockState(pos).toString());
                    row.addProperty("fullBeSnbt", actor().serverLevel().getBlockEntity(pos).saveWithFullMetadata(actor().registryAccess()).toString());
                    row.addProperty("slot", 159); row.addProperty("stack", diamonds.save(actor().registryAccess()).toString());
                    row.addProperty("normalNativeSaveReturned", mc.getSingleplayerServer().saveEverything(false, true, true));
                    row.addProperty("contract", "INTENTIONAL retainednativecabinet/3nameddiamonds fordistinctfreshreader; actor/cursor/items0. Not emptybench/retiredstorage or finalreaderacceptance."); report.add("persistence", row);
                } else require(actor().serverLevel().getBlockState(pos).isAir() && actor().serverLevel().getBlockEntity(pos) == null, "Station fixture remains");
            });
            phase = 14; return false;
        }
        if (phase == 14) { report.addProperty("status", persistence.equals("writer") ? "pass_native_writer_declared_storage_retained_not_empty_bench" : "pass_native_focus_actions_custody_exit_and_typed_fixture_reset"); done = true; return true; }
        throw new IllegalStateException("Unknown station phase " + phase);
    }

    private JsonObject snapshot(String stage) throws Exception {
        var p = actor(); var row = new JsonObject(); row.addProperty("stage", stage); int inv = 0, held = 0;
        for (var stack : p.getInventory().items) { if (same(stack, diamonds)) inv += stack.getCount(); if (same(stack, token)) held += stack.getCount(); }
        int stored = 0; var c = container(); for (int i = 0; i < c.getContainerSize(); i++) if (same(c.getItem(i), diamonds)) stored += c.getItem(i).getCount();
        var manager = serverManager(); var field = manager.getClass().getDeclaredField("byPlayer"); field.setAccessible(true);
        row.addProperty("serverOwnsPlayer", ((Map<?, ?>) field.get(manager)).containsKey(p.getUUID()));
        row.addProperty("inventoryDiamonds", inv); row.addProperty("inventoryToken", held); row.addProperty("storageDiamonds", stored);
        row.addProperty("cursorDiamonds", same(p.containerMenu.getCarried(), diamonds) ? p.containerMenu.getCarried().getCount() : 0);
        row.addProperty("cursorEmpty", p.containerMenu.getCarried().isEmpty());
        row.addProperty("cursor", p.containerMenu.getCarried().isEmpty() ? "empty" : p.containerMenu.getCarried().save(p.registryAccess()).toString());
        row.addProperty("nativeContainerSize", c.getContainerSize()); row.addProperty("nativeMenu", p.containerMenu.getClass().getName());
        row.addProperty("inventory", p.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
        row.addProperty("block", p.serverLevel().getBlockState(pos).toString()); row.addProperty("gameTime", p.serverLevel().getGameTime());
        return row;
    }
    private JsonObject body(String stage) throws Exception {
        Object body = singleton("impl.client.body.BodyAnimator"); var r = new JsonObject(); r.addProperty("stage", stage);
        r.addProperty("focusActive", bool(focus(), "isActive")); r.addProperty("focusInteractive", bool(focus(), "isInteractive"));
        r.addProperty("hidesHeld", hidesHeld()); r.addProperty("localBodyStationPresent", bodyLocalStation() != null);
        r.addProperty("nativeSelfPolicy", station == null ? "none" : call(body, "self", new Class<?>[]{station.getClass()}, station).toString());
        r.addProperty("cameraType", mc.options.getCameraType().name()); r.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
        return r;
    }
    private Object bodyLocalStation() throws Exception { Object b = singleton("impl.client.body.BodyAnimator"); var f = b.getClass().getDeclaredField("localStation"); f.setAccessible(true); return f.get(b); }
    private boolean hidesHeld() throws Exception { return (Boolean) call(singleton("impl.client.body.BodyAnimator"), "hidesHeld", new Class<?>[]{Entity.class}, mc.player); }
    private boolean clickStation(int slot) throws Exception {
        Class<?> ref = Class.forName("com.pockyl.diegesis.api.state.SlotRef"), target = Class.forName("com.pockyl.diegesis.impl.action.StationAction$Target");
        Class<?> kind = Class.forName("com.pockyl.diegesis.impl.action.StationAction$ClickKind"), action = Class.forName("com.pockyl.diegesis.impl.action.StationAction");
        Object value = ref.getMethod("of", String.class, int.class).invoke(null, "items", slot);
        Object dest = Class.forName("com.pockyl.diegesis.impl.action.StationAction$Target$Station").getConstructor(ref).newInstance(value);
        Object click = Class.forName("com.pockyl.diegesis.impl.action.StationAction$Click").getConstructor(target, int.class, kind).newInstance(dest, 0, kind.getField("PICKUP").get(null));
        return (Boolean) call(station, "perform", new Class<?>[]{action}, click);
    }
    private Object atStation() throws Exception { return call(singleton("impl.client.ClientStations"), "at", new Class<?>[]{BlockPos.class}, pos); }
    private Object focus() throws Exception { return singleton("impl.client.focus.FocusController"); }
    private Object serverManager() throws Exception { return Class.forName("com.pockyl.diegesis.impl.server.StationManager").getMethod("get", net.minecraft.server.MinecraftServer.class).invoke(null, mc.getSingleplayerServer()); }
    private static Object singleton(String name) throws Exception { return Class.forName("com.pockyl.diegesis." + name).getMethod("get").invoke(null); }
    private static Object call(Object value, String method) throws Exception { return call(value, method, new Class<?>[0]); }
    private static Object call(Object value, String method, Class<?>[] types, Object... args) throws Exception { return value.getClass().getMethod(method, types).invoke(value, args); }
    private static boolean bool(Object value, String method) throws Exception { return Boolean.TRUE.equals(call(value, method)); }
    private static boolean same(ItemStack a, ItemStack b) { return !a.isEmpty() && ItemStack.isSameItemSameComponents(a, b); }
    private int clientCount(ItemStack item) { int n = 0; for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) { var s = mc.player.getInventory().getItem(i); if (same(s, item)) n += s.getCount(); } return n; }
    private Container container() { var be = actor().serverLevel().getBlockEntity(pos); require(be instanceof Container, "Native cabinet container missing"); return (Container) be; }
    private void exactStoredItems() {
        var c = container(); require(c.getContainerSize() == 160 && ItemStack.matches(c.getItem(159), diamonds), "Declared native stored item differs");
        for (int i = 0; i < c.getContainerSize(); i++) if (i != 159) require(c.getItem(i).isEmpty(), "Unknown stored item " + i);
    }
    private void validateSavedWriter() throws Exception {
        require(persistenceSource != null, "Reader needs exact writer source"); int ordinal = persistenceSource.get("sourceOrdinal").getAsInt();
        var source = output.getParent().resolve(String.format(java.util.Locale.ROOT, "%04d", ordinal));
        for (String name : List.of("animation-review-result.json", "native-result.json", "run-result.json")) {
            var p = source.resolve(name); require(java.nio.file.Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS), "Missing writer source " + name);
            var hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(p)));
            require(hash.equals(persistenceSource.getAsJsonObject("sourceHashes").get(name).getAsString()), "Writer source changed " + name);
        }
        var run = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(source.resolve("run-result.json"))).getAsJsonObject();
        require(run.get("sessionId").getAsString().equals(persistenceSource.get("sessionId").getAsString()) && run.get("passed").getAsBoolean() && run.get("retired").getAsBoolean() && run.get("exit").getAsInt() == 0, "Writer did not finish its declared contract");
        var result = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(source.resolve("animation-review-result.json"))).getAsJsonObject();
        var saved = result.getAsJsonArray("stationHandoffs").get(0).getAsJsonObject().getAsJsonObject("persistence");
        require(result.get("status").getAsString().equals("PASS") && saved.get("mode").getAsString().equals("writer") && saved.get("slot").getAsInt() == 159, "Wrong writer source contract");
        require(saved.get("blockState").getAsString().equals(actor().serverLevel().getBlockState(pos).toString()), "Fresh-reader saved block state differs");
        exactStoredItems();
        var actual = actor().serverLevel().getBlockEntity(pos).saveWithFullMetadata(actor().registryAccess());
        require(actual.equals(net.minecraft.nbt.TagParser.parseTag(saved.get("fullBeSnbt").getAsString())), "Fresh-reader full saved BE differs BEFORE any mutation");
        var row = saved.deepCopy(); row.addProperty("status", "fresh_native_reader_full_be_and_components_equal_before_mutation"); row.addProperty("sourceSession", run.get("sessionId").getAsString()); report.add("readerBeforeMutation", row);
    }
    private ServerPlayer actor() { var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); require(p != null && p.isAlive(), "Station actor unavailable"); return p; }
    private void emptyActor() { require(actor().getInventory().isEmpty() && actor().containerMenu.getCarried().isEmpty() && actor().containerMenu == actor().inventoryMenu, "Station requires empty actor/native inventory menu"); }
    private void quiet() { require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4)).isEmpty(), "Station refuses nearby item entities"); }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access job) { return CompletableFuture.runAsync(() -> { try { access.check(); job.check(); } catch (Exception e) { throw new IllegalStateException(e); } }, mc.getSingleplayerServer()); }
    private void capture(String name) throws Exception {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = image.getWidth(), h = image.getHeight(); require(w > 0 && h > 0 && w <= 4096 && h <= 4096, "Station image bound");
            var small = new java.awt.image.BufferedImage(640, Math.max(1, h * 640 / w), java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < small.getHeight(); y++) for (int x = 0; x < 640; x++) { int c = image.getPixelRGBA(x * w / 640, y * h / small.getHeight()); small.setRGB(x, y, (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255)); }
            var out = new java.io.ByteArrayOutputStream(); require(javax.imageio.ImageIO.write(small, "jpg", out) && out.size() < 128 * 1024, "Station compact image bound");
            String file = "station-" + ordinal + "-" + name + ".jpg"; java.nio.file.Files.write(output.resolve(file), out.toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW);
            var row = new JsonObject(); row.addProperty("file", file); row.addProperty("boundary", "Posttick prior framebuffer; visual discovery, not same-frame pose equality"); frames.add(row);
        }
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
