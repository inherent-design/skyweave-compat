/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Passive current-provider carry callback and same-render consumers. No use, pose, or clock write. */
public final class CookeryCarryReview {
    private static CookeryCarryReview active;
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final int floor;
    private final Path output;
    private final Boolean expectedPreserved;
    private final boolean includeOffhand;
    private boolean recover125;
    private final JsonArray cases = new JsonArray();
    private final IdentityHashMap<HumanoidModel<?>, Integer> models = new IdentityHashMap<>();
    private CompletableFuture<Void> pending;
    private int phase, age, index, ticks, render, sequence, sampledTick = Integer.MIN_VALUE;
    private boolean sample, done;
    private JsonObject row;
    private JsonArray poses;
    private ItemStack issued;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, health;
    private HumanoidArm priorArm;
    private CameraType priorCamera;
    private GameType priorMode;

    CookeryCarryReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output, Boolean expectedPreserved, boolean includeOffhand, boolean recover125) {
        this.mc = mc; this.floor = floor; this.access = access; this.output = output; this.expectedPreserved = expectedPreserved;
        this.includeOffhand = includeOffhand;
        this.recover125 = recover125;
        require(active == null && Boolean.getBoolean("skyweave_compat.probe.carryOwner"), "Explicit sole carry observer admission required");
        require(net.neoforged.fml.ModList.get().getModContainerById("kaleidoscope_cookery")
                .map(m -> m.getModInfo().getVersion().toString().equals("1.7.0-neoforge+mc1.21.1")).orElse(false), "Exact native Cookery loader version required, not artifact filename");
        report.addProperty("scope", "Current cold_cut_ham_slices passive carry under both dominant-arm preferences in third-person front. Declared hand and actual callback arm recorded per case. Original native callback, Moves/body/sleeve consumers only; no use, first-person, whole-rig/grip or remote/shader claim.");
        report.addProperty("includeOffhand", includeOffhand);
        report.add("cases", cases); if (expectedPreserved != null) report.addProperty("expectedNativePosePreserved", expectedPreserved);
        active = this;
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check(); require(++ticks < 800, "Passive carry bound exceeded; preserve fixture");
        if (pending != null) { if (!pending.isDone()) return false; pending.join(); pending = null; }
        require(!mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown() && !mc.player.isUsingItem(), "Carry review refuses input or active use");
        if (phase == 0) {
            if (recover125) { recover125 = false; pending = server(this::recover125); phase = 7; return false; }
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot();
            priorArm = mc.options.mainHand().get(); priorCamera = mc.options.getCameraType(); priorMode = mc.gameMode.getPlayerMode();
            require(mc.player.getInventory().selected == 0, "Carry review requires selected0 baseline");
            pending = server(() -> { empty(); quiet(); health = actor().getHealth(); }); phase = 1; return false;
        }
        if (phase == 1) {
            if (index == (includeOffhand ? 4 : 2)) {
                mc.options.mainHand().set(priorArm); mc.options.setCameraType(priorCamera);
                pending = server(() -> { empty(); quiet(); actor().setMainArm(priorArm); actor().setGameMode(priorMode); actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch); });
                phase = 5; age = 0; return false;
            }
            row = new JsonObject(); row.addProperty("dominantArm", preference().name()); row.addProperty("hand", hand().name()); row.addProperty("physicalArm", arm().name()); poses = new JsonArray(); row.add("poses", poses); cases.add(row);
            sampledTick = Integer.MIN_VALUE; sample = false; mc.options.mainHand().set(preference()); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            pending = server(() -> {
                empty(); quiet(); var p = actor();
                require(p.serverLevel().getBlockState(new net.minecraft.core.BlockPos(10, floor, -5)).is(net.minecraft.world.level.block.Blocks.STONE), "Owned standing floor changed");
                var id = ResourceLocation.parse("kaleidoscope_cookery:cold_cut_ham_slices"); require(BuiltInRegistries.ITEM.containsKey(id), "Native ham fixture item absent");
                issued = new ItemStack(BuiltInRegistries.ITEM.get(id)); p.setGameMode(GameType.SURVIVAL); p.setMainArm(preference());
                p.connection.teleport(10.5, floor + 1, -4.5, 0, 0); p.getInventory().selected = 0; p.setItemInHand(hand(), issued.copy()); p.inventoryMenu.broadcastChanges();
                row.addProperty("issuedNativeStack", issued.save(p.registryAccess()).toString());
            }); phase = 2; age = 0; return false;
        }
        if (phase == 2) {
            require(++age < 140, "Carry native held-item readiness timed out");
            if (age < 45 || mc.player.getMainArm() != preference() || !ItemStack.matches(mc.player.getItemInHand(hand()), issued)
                    || mc.gameMode.getPlayerMode() != GameType.SURVIVAL) return false;
            require(mc.player.getItemInHand(hand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty(), "Unexpected other-hand carry owner");
            row.addProperty("nativeExtension", net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.of(issued).getClass().getName());
            phase = 3; age = 0; return false;
        }
        if (phase == 3) {
            if (++age < 35) return false;
            checkTrace(); capture();
            pending = server(() -> {
                var p = actor(); quiet(); require(!p.isUsingItem() && p.getHealth() == health, "Passive carry actor changed");
                require(p.getItemInHand(hand()).save(p.registryAccess()).equals(issued.save(p.registryAccess())), "Native carry fixture components changed; preserve item");
                int usedSlot = hand() == InteractionHand.MAIN_HAND ? 0 : 40;
                for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) if (slot != usedSlot) require(p.getInventory().getItem(slot).isEmpty(), "Unexpected carry custody");
                require(p.containerMenu == p.inventoryMenu && p.containerMenu.getCarried().isEmpty(), "Carry menu/cursor changed");
                row.addProperty("retiredNativeStack", p.getItemInHand(hand()).save(p.registryAccess()).toString()); p.setItemInHand(hand(), ItemStack.EMPTY); p.inventoryMenu.broadcastChanges();
            }); phase = 4; return false;
        }
        if (phase == 4) { if (!mc.player.getInventory().isEmpty()) return false; index++; phase = 1; return false; }
        if (phase == 5) {
            if (++age < 10 || mc.gameMode.getPlayerMode() != priorMode || mc.player.position().distanceToSqr(priorPosition) > .1) return false;
            pending = server(() -> { empty(); quiet(); require(actor().getHealth() == health && actor().getMainArm() == priorArm, "Carry actor reset differs"); }); phase = 6; return false;
        }
        if (phase == 6) { report.addProperty("status", "pass_native_fixture_reset_owner_channels_require_review"); close(); done = true; return true; }
        if (phase == 7) {
            require(++age < 100, "Interrupted125 actor projection timed out");
            if (!mc.player.getInventory().isEmpty() || mc.gameMode.getPlayerMode() != GameType.CREATIVE
                    || mc.player.position().distanceToSqr(new Vec3(.5, floor + 1, 8.65)) > .0001) return false;
            phase = 0; return false;
        }
        throw new IllegalStateException("Unknown carry review phase");
    }

    public static void beginRender(LivingEntity actor) {
        var s = active; if (s == null || !s.accept(actor)) return;
        s.render++; s.sample = actor.tickCount != s.sampledTick; if (s.sample) s.sampledTick = actor.tickCount;
    }
    public static void pose(String stage, LivingEntity actor, HumanoidModel<?> model) {
        var s = active; if (s == null || !s.accept(actor) || !s.sample || !(model instanceof PlayerModel<?> playerModel)) return;
        require(s.poses.size() < 800, "Carry pose trace bound"); var r = new JsonObject();
        r.addProperty("stage", stage); r.addProperty("render", s.render); r.addProperty("model", s.models.computeIfAbsent(model, ignored -> s.models.size() + 1));
        r.addProperty("sequence", ++s.sequence);
        r.addProperty("ready", s.phase == 3);
        r.addProperty("actorTick", actor.tickCount); r.addProperty("using", actor.isUsingItem()); r.addProperty("age", s.age);
        var part = s.arm() == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        r.add("carryingArm", components(part));
        r.add("carryingSleeve", components(s.arm() == HumanoidArm.RIGHT ? playerModel.rightSleeve : playerModel.leftSleeve)); s.poses.add(r);
    }
    public static void nativePose(String stage, LivingEntity actor, HumanoidModel<?> model, HumanoidArm arm) {
        var s = active; if (s == null || !s.accept(actor)) return;
        int before = s.poses.size(); pose(stage, actor, model);
        if (s.poses.size() != before) s.poses.get(s.poses.size() - 1).getAsJsonObject().addProperty("nativeCallbackArm", arm.name());
    }
    private boolean accept(LivingEntity actor) { return !done && row != null && (phase == 2 || phase == 3) && actor == mc.player; }
    private void checkTrace() {
        Map<String, Map<String, JsonObject>> groups = new HashMap<>();
        for (var value : poses) { var r = value.getAsJsonObject(); groups.computeIfAbsent(r.get("render") + ":" + r.get("model"), ignored -> new HashMap<>()).put(r.get("stage").getAsString(), r); }
        int complete = 0, lost = 0; double error = 0, sleeveError = 0;
        for (var g : groups.values()) {
            if (!g.keySet().containsAll(java.util.Set.of("native-after", "moves-before", "moves-after", "body-final"))) continue;
            // Keep transition rows as evidence, but measure only after native held-hand readiness.
            if (!g.get("native-after").get("ready").getAsBoolean()) continue;
            require(g.get("native-after").get("sequence").getAsInt() < g.get("moves-before").get("sequence").getAsInt()
                    && g.get("moves-before").get("sequence").getAsInt() < g.get("moves-after").get("sequence").getAsInt()
                    && g.get("moves-after").get("sequence").getAsInt() < g.get("body-final").get("sequence").getAsInt(), "Carry observation boundaries are out of order");
            var n = g.get("native-after").getAsJsonArray("carryingArm"); var b = g.get("body-final").getAsJsonArray("carryingArm");
            require(g.get("native-after").get("nativeCallbackArm").getAsString().equals(arm().name()), "Native carry callback arm differs from declared held hand");
            require(Math.abs(n.get(3).getAsDouble() - (arm() == HumanoidArm.RIGHT ? -Math.PI : -Math.PI / 2)) < 1e-5, "Original Cookery lift callback math differs");
            double e = 0; for (int axis : new int[]{3, 5}) { double d = n.get(axis).getAsDouble() - b.get(axis).getAsDouble(); e = Math.max(e, Math.abs(Math.atan2(Math.sin(d), Math.cos(d)))); }
            var sleeve = g.get("body-final").getAsJsonArray("carryingSleeve");
            for (int axis : new int[]{3, 5}) { double d = b.get(axis).getAsDouble() - sleeve.get(axis).getAsDouble(); sleeveError = Math.max(sleeveError, Math.abs(Math.atan2(Math.sin(d), Math.cos(d)))); }
            error = Math.max(error, e); if (e > .1) lost++; complete++;
        }
        require(complete >= 20, "Native carry callback/Moves/final consumer groups unavailable");
        row.addProperty("completeConsumerGroups", complete); row.addProperty("nativeXZLossGroups", lost); row.addProperty("maxNativeXZError", error);
        row.addProperty("maxArmSleeveXZError", sleeveError);
        if (expectedPreserved != null) require(expectedPreserved ? error < 2e-5 && sleeveError < 2e-5 : lost >= 10, "Carry pose or sleeve policy differs at actual body consumer");
    }
    private static JsonArray components(net.minecraft.client.model.geom.ModelPart part) { var a = new JsonArray(); for (float value : new float[]{part.x, part.y, part.z, part.xRot, part.yRot, part.zRot}) { require(Float.isFinite(value), "Nonfinite native carry component"); a.add(value); } return a; }
    void close() { if (active == this) active = null; }
    private HumanoidArm preference() { return index % 2 == 0 ? HumanoidArm.RIGHT : HumanoidArm.LEFT; }
    private InteractionHand hand() { return index < 2 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND; }
    private HumanoidArm arm() { return hand() == InteractionHand.MAIN_HAND ? preference() : preference().getOpposite(); }
    private ServerPlayer actor() { var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); require(p != null && p.isAlive(), "Carry actor unavailable"); return p; }
    private void recover125() {
        var p = actor(); quiet();
        require(p.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a")
                && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && p.getHealth() == 20
                && p.totalExperience == 63 && p.experienceLevel == 5 && p.getFoodData().getFoodLevel() == 20
                && p.position().distanceToSqr(new Vec3(10.5, floor + 1, -4.5)) < .0001
                && p.getYRot() == 0 && p.getXRot() == 0 && p.getActiveEffects().isEmpty()
                && p.getInventory().selected == 0 && !p.isUsingItem() && p.containerMenu == p.inventoryMenu
                && p.containerMenu.getCarried().isEmpty(), "Interrupted125 actor provenance differs");
        var expected = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:cold_cut_ham_slices")));
        var saved = p.getOffhandItem().save(p.registryAccess());
        require(saved.equals(expected.save(p.registryAccess())), "Interrupted125 full native offhand stack differs");
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (i != 40) require(p.getInventory().getItem(i).isEmpty(), "Unknown interrupted125 custody");
        report.addProperty("interrupted125RetiredStack", saved.toString());
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); p.inventoryMenu.broadcastChanges();
        p.setGameMode(GameType.CREATIVE);
        p.connection.teleport(.5, floor + 1, 8.65, -37.89277267456055f, 48.303611755371094f);
        report.addProperty("interrupted125Recovery", "Exact saved actor/typed unpaid offhand fixture/other empty custody guarded before retirement; original empty Creative position restored. No health, XP, effects, or progression writes.");
    }
    private void empty() { require(actor().getInventory().isEmpty() && actor().containerMenu == actor().inventoryMenu && actor().containerMenu.getCarried().isEmpty(), "Carry requires empty custody"); }
    private void quiet() { require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(5, floor, -8, 16, floor + 8, 22)).isEmpty(), "Carry refuses nearby drops"); }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task) { return CompletableFuture.runAsync(() -> { try { access.check(); task.check(); } catch (Exception error) { throw new IllegalStateException(error); } }, mc.getSingleplayerServer()); }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private void capture() throws Exception {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = image.getWidth(), h = image.getHeight(); require(w > 0 && h > 0 && w <= 4096 && h <= 4096, "Carry frame bound");
            var small = new java.awt.image.BufferedImage(640, Math.max(1, h * 640 / w), java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < small.getHeight(); y++) for (int x = 0; x < 640; x++) { int c = image.getPixelRGBA(x * w / 640, y * h / small.getHeight()); small.setRGB(x, y, (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255)); }
            var bytes = new java.io.ByteArrayOutputStream(); require(javax.imageio.ImageIO.write(small, "jpg", bytes) && bytes.size() < 128 * 1024, "Carry image bytes bound");
            java.nio.file.Files.write(output.resolve("carry-" + index + ".jpg"), bytes.toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW);
        }
    }
}
