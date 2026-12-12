/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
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

/** Current original camera activation/selfie/exit and passive producer/consumer observations. */
public final class ExposureCameraReview {
    private static ExposureCameraReview active;
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final int floor;
    private final java.nio.file.Path output;
    private boolean recoverSetup;
    private final String recoverySource;
    private final Boolean expectedPosePreserved;
    private final JsonArray cases = new JsonArray();
    private final JsonArray nativeUses = new JsonArray();
    private final JsonArray nativeActions = new JsonArray();
    private volatile ItemStack serverUseReturned;
    private volatile long serverActionTime = -1;
    private volatile boolean serverStateMatched;
    private final IdentityHashMap<HumanoidModel<?>, Integer> models = new IdentityHashMap<>();
    private CompletableFuture<Void> pending;
    private int phase, age, index, ticks, render, sequence, sampledTick = Integer.MIN_VALUE;
    private boolean sample, done;
    private JsonObject row;
    private JsonArray poses;
    private ItemStack issued, activated;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, health;
    private int xp;
    private HumanoidArm priorArm;
    private CameraType priorCamera;
    private GameType priorMode;

    ExposureCameraReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, java.nio.file.Path output, String recoverySource, Boolean expectedPosePreserved) {
        this.mc = mc; this.floor = floor; this.access = access;
        this.output = output; this.expectedPosePreserved = expectedPosePreserved;
        this.recoverySource = recoverySource; this.recoverSetup = recoverySource != null;
        require(recoverySource == null || java.util.Set.of("0120", "0121", "0122", "0123").contains(recoverySource), "Only recorded exact camera setup sources are admitted");
        require(active == null && Boolean.getBoolean("skyweave_compat.probe.exposureOwner"), "Explicit sole Exposure observer admission required");
        require(net.neoforged.fml.ModList.get().getModContainerById("exposure").map(m -> m.getModInfo().getVersion().toString().equals("1.9.21")).orElse(false), "Exact Exposure1.9.21 required");
        report.addProperty("scope", "Original front-selfie to normal first-person to front-selfie and native Escape exit, both held hands with RIGHT preference. Actual local body consumers where native camera permits them. No shutter/photo, film, stand, first-person grip/mesh, remote, shader, or repair acceptance.");
        report.add("cases", cases); report.add("nativeUseCalls", nativeUses); report.add("nativeActionCalls", nativeActions); active = this;
    }
    boolean tick() throws Exception {
        if (done) return true;
        access.check(); require(++ticks < 1100, "Exposure review bound exceeded; preserve fixture");
        if (pending != null) { if (!pending.isDone()) return false; pending.join(); pending = null; }
        require(!mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown() && !mc.player.isUsingItem(), "Exposure review refuses held input/use");
        if (java.util.Set.of(3, 5, 7, 8, 15, 17).contains(phase) && age % 20 == 0) lifecycle();
        if (phase == 0) {
            if (recoverSetup) {
                require(mc.screen == null && !cameraActive(), "Recorded setup recovery refuses an active client camera or screen");
                recoverSetup = false; pending = server(this::recoverSetup); phase = 14; age = 0; return false;
            }
            require(mc.screen == null && mc.player.getInventory().selected == 0 && !cameraActive(), "Exposure requires neutral native camera baseline");
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot(); priorArm = mc.options.mainHand().get(); priorCamera = mc.options.getCameraType(); priorMode = mc.gameMode.getPlayerMode();
            pending = server(() -> { empty(); quiet(); health = actor().getHealth(); xp = actor().totalExperience; }); phase = 1; return false;
        }
        if (phase == 1) {
            if (index == 2) {
                mc.options.mainHand().set(priorArm); mc.options.setCameraType(priorCamera);
                pending = server(() -> { empty(); quiet(); actor().setMainArm(priorArm); actor().setGameMode(priorMode); actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch); }); phase = 12; age = 0; return false;
            }
            row = new JsonObject(); row.addProperty("hand", hand().name()); poses = new JsonArray(); row.add("poses", poses); cases.add(row);
            mc.options.mainHand().set(HumanoidArm.RIGHT); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); sampledTick = Integer.MIN_VALUE; sample = false; serverUseReturned = null; serverActionTime = -1; serverStateMatched = false; activated = null;
            pending = server(() -> {
                empty(); quiet(); var p = actor(); var id = ResourceLocation.parse("exposure:camera"); require(BuiltInRegistries.ITEM.containsKey(id), "Native camera fixture absent");
                issued = new ItemStack(BuiltInRegistries.ITEM.get(id)); p.setGameMode(GameType.SURVIVAL); p.setMainArm(HumanoidArm.RIGHT); p.connection.teleport(10.5, floor + 1, -4.5, 0, 0); p.getInventory().selected = 0; p.setItemInHand(hand(), issued.copy()); p.inventoryMenu.broadcastChanges();
                row.addProperty("issuedNativeStack", issued.save(p.registryAccess()).toString());
            }); phase = 2; age = 0; return false;
        }
        if (phase == 2) {
            if (age % 20 == 0 || age == 118) readiness();
            require(++age < 120, "Exposure fixture projection timed out");
            if (age < 35 || !readyStack() || mc.player.getMainArm() != HumanoidArm.RIGHT) return false;
            var use = Minecraft.class.getDeclaredMethod("startUseItem"); use.setAccessible(true); use.invoke(mc); phase = 3; age = 0; return false;
        }
        if (phase == 3) {
            require(++age < 120, "Original front-view selfie activation timed out");
            if (!cameraActive() || !flag("isActive", mc.player.getItemInHand(hand())) || !flag("isInSelfieMode", mc.player.getItemInHand(hand()))) return false;
            pending = server(() -> snapshotState(true, true)); phase = 15; age = 0; return false;
        }
        if (phase == 4) {
            if (++age < 35) return false;
            trace("selfie"); capture("selfie"); perspective(); phase = 5; age = 0; return false;
        }
        if (phase == 5) {
            require(++age < 100, "Native normal perspective transition timed out");
            if (!cameraActive() || flag("isInSelfieMode", mc.player.getItemInHand(hand())) || mc.options.getCameraType() != CameraType.FIRST_PERSON) return false;
            phase = 6; age = 0; return false;
        }
        if (phase == 6) { if (++age < 35) return false; trace("holding"); capture("holding"); perspective(); phase = 7; age = 0; return false; }
        if (phase == 7) {
            require(++age < 100, "Native selfie perspective return timed out");
            // Outside the viewfinder the original vanilla cycle includes BACK between FIRST and FRONT.
            if (age == 12 && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) perspective();
            if (!flag("isInSelfieMode", mc.player.getItemInHand(hand())) || mc.options.getCameraType() != CameraType.THIRD_PERSON_FRONT) return false;
            phase = 16; age = 0; return false;
        }
        if (phase == 16) { if (++age < 35) return false; trace("selfie-return"); capture("selfie-return"); escape(); phase = 8; age = 0; return false; }
        if (phase == 8) {
            require(++age < 100, "Original camera exit timed out");
            if (cameraActive() || flag("isActive", mc.player.getItemInHand(hand())) || mc.screen != null) return false;
            require(mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT, "Native camera exit did not restore view");
            pending = server(() -> snapshotState(false, false)); phase = 17; age = 0; return false;
        }
        if (phase == 17) {
            require(++age < 100, "Native exited camera components did not converge");
            if (age % 5 == 0) { pending = server(() -> snapshotState(false, false)); return false; }
            if (!serverStateMatched || activated == null || !mc.player.getItemInHand(hand()).save(mc.level.registryAccess()).equals(activated.save(mc.level.registryAccess()))) return false;
            var clientRetired = mc.player.getItemInHand(hand()).save(mc.level.registryAccess());
            pending = server(() -> {
                var p = actor(); quiet(); var stack = p.getItemInHand(hand());
                require(p.getHealth() == health && p.totalExperience == xp && p.containerMenu == p.inventoryMenu && p.containerMenu.getCarried().isEmpty(), "Camera actor or cursor changed");
                var expected = expectedStack(false, false);
                row.addProperty("expectedRetiredStack", expected.save(p.registryAccess()).toString()); row.addProperty("actualRetiredStack", stack.save(p.registryAccess()).toString());
                require(stack.save(p.registryAccess()).equals(expected.save(p.registryAccess())) && clientRetired.equals(stack.save(p.registryAccess())), "Full camera client/server/expected components differ after native close; preserve fixture");
                row.addProperty("clientRetiredStack", clientRetired.toString());
                int used = hand() == InteractionHand.MAIN_HAND ? 0 : 40;
                for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (i != used) require(p.getInventory().getItem(i).isEmpty(), "Unexpected camera custody");
                p.setItemInHand(hand(), ItemStack.EMPTY); p.inventoryMenu.broadcastChanges();
            }); phase = 9; return false;
        }
        if (phase == 9) { if (!mc.player.getInventory().isEmpty()) return false; index++; phase = 1; return false; }
        if (phase == 12) {
            require(++age < 100, "Exposure actor restore timed out");
            if (!mc.player.getInventory().isEmpty() || mc.gameMode.getPlayerMode() != priorMode || mc.player.position().distanceToSqr(priorPosition) > .0001) return false;
            pending = server(() -> { empty(); quiet(); require(actor().getHealth() == health && actor().totalExperience == xp, "Exposure actor health/XP changed"); }); phase = 13; return false;
        }
        if (phase == 13) { report.addProperty("status", "native_actions_reset_pass_pose_observations_require_review"); close(); done = true; return true; }
        if (phase == 14) {
            require(++age < 100, "Recorded camera setup recovery projection timed out");
            if (!mc.player.getInventory().isEmpty() || mc.gameMode.getPlayerMode() != GameType.CREATIVE
                    || mc.player.position().distanceToSqr(new Vec3(.5, floor + 1, 8.65)) > .0001) return false;
            phase = 0; return false;
        }
        if (phase == 15) {
            require(++age < 100, "Native activated camera ID/components did not converge client/server");
            if (age % 5 == 0) { pending = server(() -> snapshotState(true, true)); return false; }
            if (!serverStateMatched || activated == null || mc.player.getItemInHand(hand()).isEmpty()
                    || !mc.player.getItemInHand(hand()).save(mc.level.registryAccess()).equals(activated.save(mc.level.registryAccess()))) return false;
            row.addProperty("clientActivatedNativeStack", mc.player.getItemInHand(hand()).save(mc.level.registryAccess()).toString());
            phase = 4; age = 0; return false;
        }
        throw new IllegalStateException("Unknown Exposure review phase");
    }
    public static void beginRender(LivingEntity actor) {
        var s = active; if (s == null || !s.accept(actor)) return;
        s.render++; s.sample = actor.tickCount != s.sampledTick; if (s.sample) s.sampledTick = actor.tickCount;
    }
    public static void pose(String stage, LivingEntity actor, HumanoidModel<?> model) {
        var s = active; if (s == null || !s.accept(actor) || !s.sample || !(model instanceof PlayerModel<?>)) return;
        require(s.poses.size() < 1200, "Exposure pose evidence bound"); var r = new JsonObject();
        r.addProperty("stage", stage); r.addProperty("render", s.render); r.addProperty("sequence", ++s.sequence); r.addProperty("model", s.models.computeIfAbsent(model, ignored -> s.models.size() + 1)); r.addProperty("context", s.phase == 4 ? "selfie" : s.phase == 6 ? "holding" : "selfie-return");
        r.addProperty("ready", s.age >= 10);
        for (var entry : Map.of("rightArm", model.rightArm, "leftArm", model.leftArm, "head", model.head, "hat", model.hat).entrySet()) r.add(entry.getKey(), components(entry.getValue()));
        s.poses.add(r);
    }
    public static void nativePose(String stage, String kind, LivingEntity actor, HumanoidModel<?> model) {
        var s = active; if (s == null) return; int before = s.poses == null ? 0 : s.poses.size();
        pose(stage, actor, model);
        if (s.poses != null && s.poses.size() != before) s.poses.get(s.poses.size() - 1).getAsJsonObject().addProperty("nativeKind", kind);
    }
    public static void nativeUse(String stage, net.minecraft.world.entity.player.Player actor, InteractionHand hand, String result) {
        var s = active; if (s == null || s.done || s.mc.player == null || !actor.getUUID().equals(s.mc.player.getUUID())) return;
        synchronized (s.nativeUses) {
            require(s.nativeUses.size() < 32, "Native camera use evidence bound"); var r = new JsonObject();
            if (stage.equals("return") && !actor.level().isClientSide && result.equals("CONSUME")) s.serverUseReturned = actor.getItemInHand(hand).copy();
            r.addProperty("stage", stage); r.addProperty("side", actor.level().isClientSide ? "client" : "server"); r.addProperty("hand", hand.name()); r.addProperty("result", result);
            var stack = actor.getItemInHand(hand); r.addProperty("stack", stack.isEmpty() ? "empty" : stack.save(actor.registryAccess()).toString()); s.nativeUses.add(r);
        }
    }
    public static void nativeAction(String stage, Object holder, ItemStack stack, long time) {
        var s = active;
        if (s == null || s.done || s.row == null || !(holder instanceof net.minecraft.world.entity.player.Player actor)
                || !actor.getUUID().equals(s.mc.player.getUUID())) return;
        synchronized (s.nativeActions) {
            require(s.nativeActions.size() < 64, "Native camera action evidence bound");
            long tick = actor.level().getGameTime();
            if (stage.equals("return")) {
                require(time == tick, "Original camera action time differs from its native callback world clock");
                if (!actor.level().isClientSide) s.serverActionTime = time;
            }
            var r = new JsonObject(); r.addProperty("stage", stage); r.addProperty("side", actor.level().isClientSide ? "client" : "server");
            r.addProperty("nativeWorldTime", tick); r.addProperty("nativeActionTime", time);
            r.addProperty("stack", stack.save(actor.registryAccess()).toString()); s.nativeActions.add(r);
        }
    }
    private ItemStack expectedStack(boolean activeExpected, boolean selfieExpected) throws Exception {
        var original = serverUseReturned;
        require(original != null && ExposureCameraReadiness.matchesActivation(original.save(actor().registryAccess()), issued.save(actor().registryAccess())), "Original server camera activation changed undeclared components");
        var expected = original.copy();
        cameraItem().getMethod("setActive", ItemStack.class, boolean.class).invoke(expected.getItem(), expected, activeExpected);
        var setting = Class.forName("io.github.mortuusars.exposure.world.item.camera.CameraSettings").getField("SELFIE_MODE").get(null);
        setting.getClass().getMethod("set", ItemStack.class, Object.class).invoke(setting, expected, selfieExpected);
        if (serverActionTime >= 0) cameraItem().getMethod("setLastActionTime", ItemStack.class, long.class).invoke(expected.getItem(), expected, serverActionTime);
        return expected;
    }
    private void snapshotState(boolean activeExpected, boolean selfieExpected) throws Exception {
        serverStateMatched = false;
        if (!row.has("serverStateChecks")) row.add("serverStateChecks", new JsonArray());
        var checks = row.getAsJsonArray("serverStateChecks"); require(checks.size() < 48, "Camera server comparison evidence bound");
        var r = new JsonObject(); checks.add(r);
        if (serverUseReturned == null) { r.addProperty("status", "await_original_server_use_return"); return; }
        var p = actor(); var stack = p.getItemInHand(hand()); var expected = expectedStack(activeExpected, selfieExpected);
        var camera = p.getClass().getMethod("getActiveExposureCamera").invoke(p);
        r.addProperty("actual", stack.save(p.registryAccess()).toString()); r.addProperty("expected", expected.save(p.registryAccess()).toString());
        r.addProperty("activeExpected", activeExpected); r.addProperty("selfieExpected", selfieExpected);
        r.addProperty("nativeCameraClass", camera == null ? "none" : camera.getClass().getName());
        serverStateMatched = stack.save(p.registryAccess()).equals(expected.save(p.registryAccess()))
                && (activeExpected ? camera != null && camera.getClass().getName().equals("io.github.mortuusars.exposure.world.camera.CameraInHand") : camera == null);
        r.addProperty("matches", serverStateMatched); activated = serverStateMatched ? stack.copy() : null;
    }
    private void trace(String context) {
        Map<String, Map<String, JsonObject>> groups = new HashMap<>();
        for (var value : poses) { var r = value.getAsJsonObject(); if (!context.equals(r.get("context").getAsString())) continue; groups.computeIfAbsent(r.get("render") + ":" + r.get("model"), ignored -> new HashMap<>()).put(r.get("stage").getAsString(), r); }
        int complete = 0, changed = 0, lost = 0; double maxError = 0;
        for (var g : groups.values()) {
            if (!g.keySet().containsAll(java.util.Set.of("native-before", "native-after", "moves-before", "moves-after", "body-final"))) continue;
            if (!g.get("native-after").get("ready").getAsBoolean()) continue;
            require((context.equals("selfie-return") ? "selfie" : context).equals(g.get("native-after").get("nativeKind").getAsString()), "Actual camera pose method differs after readiness");
            require(g.get("native-after").get("sequence").getAsInt() < g.get("moves-before").get("sequence").getAsInt() && g.get("moves-before").get("sequence").getAsInt() < g.get("moves-after").get("sequence").getAsInt() && g.get("moves-after").get("sequence").getAsInt() < g.get("body-final").get("sequence").getAsInt(), "Camera observation boundaries out of order");
            for (String part : java.util.List.of("rightArm", "leftArm", "head", "hat")) for (int axis = 0; axis < 6; axis++) {
                double before = g.get("native-before").getAsJsonArray(part).get(axis).getAsDouble(), after = g.get("native-after").getAsJsonArray(part).get(axis).getAsDouble();
                if (Math.abs(before - after) < 1e-5) continue;
                changed++; double delta = after - g.get("body-final").getAsJsonArray(part).get(axis).getAsDouble(); double error = axis < 3 ? Math.abs(delta) : Math.abs(Math.atan2(Math.sin(delta), Math.cos(delta))); maxError = Math.max(maxError, error); if (error > .1) lost++;
            }
            complete++;
        }
        if (complete < 20 && context.equals("holding") && mc.options.getCameraType() == CameraType.FIRST_PERSON && !mc.gameRenderer.getMainCamera().isDetached()) {
            var hidden = new JsonObject(); hidden.addProperty("status", "native_first_person_local_body_unobservable_no_pose_acceptance"); hidden.addProperty("completeGroups", complete); row.add(context, hidden); return;
        }
        require(complete >= 20 && changed > 0, "Camera producer/final consumer groups unavailable");
        var result = new JsonObject(); result.addProperty("completeGroups", complete); result.addProperty("nativeChangedChannels", changed); result.addProperty("changedChannelsWithLargeFinalDrift", lost); result.addProperty("maxFinalDrift", maxError); row.add(context, result);
        if (expectedPosePreserved != null && !context.equals("holding")) require(expectedPosePreserved ? maxError <= 1e-5 : lost > 0, "Selfie native producer/final consumer differs from explicit pose preservation policy");
    }
    private boolean accept(LivingEntity actor) { return !done && row != null && (phase == 4 || phase == 6 || phase == 16) && actor == mc.player; }
    private static JsonArray components(ModelPart p) { var a = new JsonArray(); for (float n : new float[]{p.x, p.y, p.z, p.xRot, p.yRot, p.zRot}) { require(Float.isFinite(n), "Nonfinite camera pose"); a.add(n); } return a; }
    private InteractionHand hand() { return index == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND; }
    private void lifecycle() throws Exception {
        if (!row.has("lifecycle")) row.add("lifecycle", new JsonArray()); var values = row.getAsJsonArray("lifecycle");
        require(values.size() < 40, "Camera lifecycle evidence bound"); var r = new JsonObject();
        r.addProperty("phase", phase); r.addProperty("age", age); r.addProperty("cameraClientActive", cameraActive());
        var stack = mc.player.getItemInHand(hand()); r.addProperty("clientStack", encoded(stack));
        if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("exposure:camera")) {
            r.addProperty("itemActive", flag("isActive", stack)); r.addProperty("selfie", flag("isInSelfieMode", stack));
        }
        if (activated != null) r.addProperty("serverActivatedStack", encoded(activated));
        r.addProperty("view", mc.options.getCameraType().name()); r.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName()); values.add(r);
    }
    private void readiness() {
        if (!row.has("readiness")) row.add("readiness", new JsonArray());
        var samples = row.getAsJsonArray("readiness"); require(samples.size() < 8, "Camera readiness evidence bound");
        var item = mc.player.getItemInHand(hand()); var r = new JsonObject(); r.addProperty("age", age);
        r.addProperty("clientArm", mc.player.getMainArm().name()); r.addProperty("preferredArm", mc.options.mainHand().get().name());
        r.addProperty("selected", mc.player.getInventory().selected); r.addProperty("clientMode", mc.gameMode.getPlayerMode().getName());
        r.addProperty("matchesIssued", ItemStack.matches(item, issued));
        r.addProperty("matchesWithOnlyNativePreviewId", readyStack());
        r.addProperty("clientStack", encoded(item)); r.addProperty("issuedStack", encoded(issued));
        r.addProperty("clientSlot0", encoded(mc.player.getInventory().getItem(0))); r.addProperty("clientSlot40", encoded(mc.player.getInventory().getItem(40)));
        r.addProperty("encodedEqualsIssued", !item.isEmpty() && item.save(mc.level.registryAccess()).equals(issued.save(mc.level.registryAccess())));
        r.addProperty("clientComponents", item.getComponents().toString()); r.addProperty("issuedComponents", issued.getComponents().toString()); samples.add(r);
        pending = server(() -> { r.addProperty("serverArm", actor().getMainArm().name()); r.addProperty("serverStack", actor().getItemInHand(hand()).isEmpty() ? "empty" : actor().getItemInHand(hand()).save(actor().registryAccess()).toString()); });
    }
    private String encoded(ItemStack item) { return item.isEmpty() ? "empty" : item.save(mc.level.registryAccess()).toString(); }
    private boolean readyStack() { var item = mc.player.getItemInHand(hand()); return !item.isEmpty()
            && ExposureCameraReadiness.matches(item.save(mc.level.registryAccess()), issued.save(mc.level.registryAccess())); }
    private void recoverSetup() throws Exception {
        var p = actor(); quiet();
        require(p.getClass().getMethod("getActiveExposureCamera").invoke(p) == null, "Recorded setup recovery refuses active server camera");
        require(p.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a")
                && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && p.getHealth() == 20
                && p.totalExperience == 63 && p.experienceLevel == 5 && p.getFoodData().getFoodLevel() == 20
                && p.position().distanceToSqr(new Vec3(10.5, floor + 1, -4.5)) < .0001
                && p.getYRot() == 0 && p.getXRot() == 0 && p.getActiveEffects().isEmpty()
                && p.getInventory().selected == 0 && !p.isUsingItem() && p.containerMenu == p.inventoryMenu
                && p.containerMenu.getCarried().isEmpty(), "Recorded camera setup actor provenance differs");
        var expected = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("exposure:camera")));
        if (recoverySource.equals("0122")) {
            var recorded = net.minecraft.nbt.TagParser.parseTag("{components:{\"exposure:camera_active\":1b,\"exposure:camera_id\":[I;-539454045,-887733716,-1540748183,1753581345],\"exposure:camera_last_action_time\":73564L,\"exposure:camera_selfie_mode\":1b},count:1,id:\"exposure:camera\"}");
            expected = ItemStack.parse(p.registryAccess(), recorded).orElseThrow();
            // Native inventoryTick clears the saved ACTIVE bit when the fresh player has no active camera.
            cameraItem().getMethod("setActive", ItemStack.class, boolean.class).invoke(expected.getItem(), expected, false);
        }
        if (recoverySource.equals("0123")) {
            var recorded = net.minecraft.nbt.TagParser.parseTag("{components:{\"!exposure:camera_active\":{},\"exposure:camera_id\":[I;-260560328,1307395880,-1144159096,1960267615],\"exposure:camera_last_action_time\":73870L},count:1,id:\"exposure:camera\"}");
            expected = ItemStack.parse(p.registryAccess(), recorded).orElseThrow();
        }
        var saved = p.getMainHandItem().save(p.registryAccess()); require(saved.equals(expected.save(p.registryAccess())), "Recorded camera setup full native stack differs");
        for (int i = 1; i < p.getInventory().getContainerSize(); i++) require(p.getInventory().getItem(i).isEmpty(), "Unknown recorded camera setup custody");
        report.addProperty("interruptedSetupSourceSession", recoverySource); report.addProperty("interruptedSetupRetiredStack", saved.toString()); p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); p.inventoryMenu.broadcastChanges();
        p.setGameMode(GameType.CREATIVE); p.connection.teleport(.5, floor + 1, 8.65, -37.384063720703125f, 48.364280700683594f);
        report.addProperty("interruptedSetupRecovery", "Exact saved UUID/typed unpaid plain camera/actor mode, position, health, XP and other empty custody guard before retirement. Recorded empty actor position/mode restored; no health/XP/effects/progression write.");
    }
    private static Class<?> cameraItem() throws Exception { return Class.forName("io.github.mortuusars.exposure.world.item.camera.CameraItem"); }
    private static boolean flag(String name, ItemStack stack) throws Exception { return (boolean) cameraItem().getMethod(name, ItemStack.class).invoke(stack.getItem(), stack); }
    private static boolean cameraActive() throws Exception { return (boolean) Class.forName("io.github.mortuusars.exposure.client.camera.CameraClient").getMethod("isActive").invoke(null); }
    private void perspective() throws Exception {
        var key = mc.options.keyTogglePerspective.getKey();
        require(key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM, "Perspective requires existing keyboard binding");
        inputKey(key.getValue());
    }
    private void escape() throws Exception { inputKey(256); }
    private void inputKey(int key) throws Exception { access.check(); var method = net.minecraft.client.KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, int.class, int.class, int.class); method.setAccessible(true); long window = mc.getWindow().getWindow(); method.invoke(mc.keyboardHandler, window, key, 0, 1, 0); method.invoke(mc.keyboardHandler, window, key, 0, 0, 0); }
    private void capture(String context) throws Exception {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = image.getWidth(), h = image.getHeight(); require(w > 0 && h > 0 && w <= 4096 && h <= 4096, "Exposure image bound");
            var small = new java.awt.image.BufferedImage(640, Math.max(1, h * 640 / w), java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < small.getHeight(); y++) for (int x = 0; x < 640; x++) { int c = image.getPixelRGBA(x * w / 640, y * h / small.getHeight()); small.setRGB(x, y, (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255)); }
            var bytes = new java.io.ByteArrayOutputStream(); require(javax.imageio.ImageIO.write(small, "jpg", bytes) && bytes.size() < 128 * 1024, "Exposure image bytes bound");
            java.nio.file.Files.write(output.resolve("exposure-" + index + "-" + context + ".jpg"), bytes.toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW);
        }
    }
    private ServerPlayer actor() { var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); require(p != null && p.isAlive(), "Exposure actor unavailable"); return p; }
    private void empty() { require(actor().getInventory().isEmpty() && actor().containerMenu == actor().inventoryMenu && actor().containerMenu.getCarried().isEmpty(), "Exposure requires empty custody"); }
    private void quiet() { require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(5, floor, -8, 16, floor + 8, 22)).isEmpty(), "Exposure refuses nearby drops"); }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task) { return CompletableFuture.runAsync(() -> { try { access.check(); task.check(); } catch (Exception e) { throw new IllegalStateException(e); } }, mc.getSingleplayerServer()); }
    void close() { if (active == this) active = null; }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
