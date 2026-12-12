/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Current native use and passive same-render owner boundaries. No pose restoration or animation write. */
public final class ShakerOwnerReview {
    private static ShakerOwnerReview active;
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final int floor;
    private final boolean recover116;
    private final Boolean expectedPosePreserved;
    private final JsonArray journeys = new JsonArray();
    private final IdentityHashMap<HumanoidModel<?>, Integer> modelIds = new IdentityHashMap<>();
    private final String[] cases;
    private final boolean extended;
    private int sampledFirstPersonTick = Integer.MIN_VALUE;
    private CompletableFuture<Void> pending;
    private int phase, age, ticks, index, render, sequence, sampledActorTick = Integer.MIN_VALUE;
    private boolean sampleRender;
    private boolean done;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, health;
    private CameraType priorCamera;
    private HumanoidArm priorArm;
    private GameType priorMode;
    private ItemStack issued;
    private JsonObject journey;
    private JsonArray poses;

    ShakerOwnerReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output, boolean recover116, Boolean expectedPosePreserved, boolean extended) throws Exception {
        this.mc = mc; this.floor = floor; this.access = access; this.output = output;
        this.recover116 = recover116;
        this.expectedPosePreserved = expectedPosePreserved;
        this.extended = extended;
        cases = extended ? new String[]{"offhand-right", "offhand-left", "firstperson-main-right", "offhand-short-return"}
                : new String[]{"full-right", "short-right", "full-left", "partial-right", "full-right-return"};
        require(active == null, "Another shaker observer is active");
        require(Boolean.getBoolean("skyweave_compat.probe.shakerOwner"), "Explicit shaker observer JVM admission required");
        require(net.neoforged.fml.ModList.get().getModContainerById("kaleidoscope_tavern")
                .map(mod -> mod.getModInfo().getVersion().toString().equals("1.2.0-neoforge+mc1.21.1")).orElse(false), "Reviewed Tavern1.2.0-neoforge+mc1.21.1 required");
        Class.forName("punchymoves.client.PlayerAnimationEngine");
        report.addProperty("scope", (extended
                ? "Original Minecraft use mapping: actual offhand under both dominant-arm preferences, native first-person main-hand transform, and early offhand interruption. "
                : "Original Minecraft use mapping in third-person front, filled right/left/right, short release and partial refusal. ")
                + "Native storage fixture is not manual filling/crafting/pouring. Passive native callback and consumer observations; no pose/root/clock changes. Interpretation requires actual rows and images, not merely batch success.");
        report.add("journeys", journeys); active = this;
        report.addProperty("extendedHandAndViewGroup", extended);
        if (expectedPosePreserved != null) report.addProperty("expectedNativePosePreserved", expectedPosePreserved);
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check(); require(++ticks < 1600, "Shaker observer bounded ticks exceeded; preserve fixture");
        if (pending != null) { if (!pending.isDone()) return false; pending.join(); pending = null; }
        if (phase == 0) {
            require(!mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown(), "Shaker observer refuses held input");
            require(mc.player.getInventory().selected == 0, "Shaker observer requires declared selected0 baseline");
            if (recover116) {
                pending = server(this::recover116); phase = 8; return false;
            }
            start(); return false;
        }
        if (phase == 8) {
            if (!mc.player.getInventory().isEmpty() || mc.gameMode.getPlayerMode() != GameType.CREATIVE
                    || mc.player.position().distanceToSqr(new Vec3(.5, floor + 1, 8.65)) > .01) return false;
            start(); return false;
        }
        if (phase == 1) {
            if (index == cases.length) {
                mc.options.mainHand().set(priorArm); mc.options.setCameraType(priorCamera);
                pending = server(() -> { empty(); quiet(); actor().setMainArm(priorArm); actor().setGameMode(priorMode); actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch); });
                phase = 6; age = 0; return false;
            }
            journey = new JsonObject(); journey.addProperty("case", cases[index]); poses = new JsonArray(); journey.add("poses", poses); journeys.add(journey);
            journey.addProperty("interactionHand", useHand().name());
            journey.addProperty("camera", firstPerson() ? "FIRST_PERSON" : "THIRD_PERSON_FRONT");
            sampledFirstPersonTick = Integer.MIN_VALUE;
            sampledActorTick = Integer.MIN_VALUE; sampleRender = false;
            var arm = cases[index].endsWith("left") ? HumanoidArm.LEFT : HumanoidArm.RIGHT; mc.options.mainHand().set(arm);
            mc.options.setCameraType(firstPerson() ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
            pending = server(() -> {
                empty(); quiet(); var p = actor();
                require(p.serverLevel().getBlockState(new net.minecraft.core.BlockPos(10, floor, -5)).is(net.minecraft.world.level.block.Blocks.STONE), "Owned standing floor changed");
                p.setGameMode(GameType.SURVIVAL); p.setMainArm(arm); p.getInventory().selected = 0;
                p.connection.teleport(10.5, floor + 1, -4.5, 0, 0);
                issued = new ItemStack(item("kaleidoscope_tavern:shaker")); var storage = new ItemStackHandler(3);
                for (int i = 0; i < (partial() ? 1 : 3); i++) storage.setStackInSlot(i, new ItemStack(item("kaleidoscope_tavern:wine")));
                shaker().getMethod("setStorage", ItemStack.class, ItemStackHandler.class).invoke(null, issued, storage);
                p.setItemInHand(useHand(), issued.copy()); p.inventoryMenu.broadcastChanges();
                journey.addProperty("issuedNativeStack", issued.save(p.registryAccess()).toString());
            }); age = 0; phase = 2; return false;
        }
        if (phase == 2) {
            if (++age < 65 || mc.player.getMainArm() != mc.options.mainHand().get() || mc.gameMode.getPlayerMode() != GameType.SURVIVAL
                    || !ItemStack.matches(mc.player.getItemInHand(useHand()), issued)) return false;
            require(mc.player.getItemInHand(useHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty(), "Ambiguous other-hand owner");
            journey.addProperty("nativeExtensions", net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.of(issued).getClass().getName());
            require(journey.get("nativeExtensions").getAsString().endsWith("ShakerAnimation$ShakerExtensions"), "Native shaker extension unavailable");
            checkTrace(false); // Prove admitted hooks on original held-item renders before issuing an action.
            mc.options.keyUse.setDown(true); var method = Minecraft.class.getDeclaredMethod("startUseItem"); method.setAccessible(true); method.invoke(mc);
            age = 0; phase = 3; return false;
        }
        if (phase == 3) {
            age++; int hold = shortUse() ? 12 : partial() ? 5 : 45;
            if (age == Math.min(hold - 2, 8)) {
                require(mc.player.isUsingItem() == !partial(), "Native shaker use/refusal branch differs");
                if (!partial()) require(mc.player.getUsedItemHand() == useHand(), "Actual client native used hand differs");
                capture("action");
                pending = server(() -> {
                    require(actor().isUsingItem() == !partial(), "Actual server use/refusal differs");
                    if (!partial()) require(actor().getUsedItemHand() == useHand(), "Actual server used hand differs");
                    journey.addProperty("serverUsedHand", actor().getUsedItemHand().name());
                });
            }
            if ((age == 25 || age == 40) && hold == 45) capture("late-" + age);
            if (age < hold) return false;
            mc.options.keyUse.setDown(false); phase = 4; age = 0; return false;
        }
        if (phase == 4) {
            if (++age < 15 || mc.player.isUsingItem()) return false;
            checkTrace(true);
            capture("released");
            pending = server(() -> {
                quiet(); var p = actor(); var stack = p.getItemInHand(useHand());
                require(!p.isUsingItem(), "Server native use did not retire");
                require(stack.is(item("kaleidoscope_tavern:shaker")) && stack.getCount() == 1, "Shaker item lost or duplicated");
                require(java.util.Objects.equals(stack.get(DataComponents.CONTAINER), issued.get(DataComponents.CONTAINER)), "Stored inputs changed before pouring");
                var result = (ItemStack) shaker().getMethod("getResult", ItemStack.class).invoke(null, stack);
                require((shortUse() || partial()) ? result.isEmpty() : result.is(item("kaleidoscope_tavern:mystery_cocktail")) && result.getCount() == 1, "Native shake result/short-release/refusal differs");
                int usedSlot = useHand() == InteractionHand.MAIN_HAND ? 0 : 40;
                for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) if (slot != usedSlot) require(p.getInventory().getItem(slot).isEmpty(), "Unexpected shaker custody");
                require(p.containerMenu == p.inventoryMenu && p.containerMenu.getCarried().isEmpty() && p.getHealth() == health, "Shaker menu/health changed");
                journey.addProperty("afterNativeStack", stack.save(p.registryAccess()).toString());
                // Retire only the fully checked unpaid fixture and its native result, never arbitrary inventory.
                p.setItemInHand(useHand(), ItemStack.EMPTY); p.inventoryMenu.broadcastChanges();
            }); phase = 5; return false;
        }
        if (phase == 5) { if (!mc.player.getInventory().isEmpty()) return false; index++; phase = 1; return false; }
        if (phase == 6) {
            if (++age < 10 || mc.gameMode.getPlayerMode() != priorMode || mc.player.position().distanceToSqr(priorPosition) > .1) return false;
            pending = server(() -> { empty(); quiet(); require(actor().getHealth() == health && actor().getMainArm() == priorArm, "Shaker actor reset differs"); });
            phase = 7; return false;
        }
        if (phase == 7) {
            report.addProperty("status", "native_action_results_custody_and_reset_checked_owner_rows_require_review");
            releaseInputs(); done = true; return true;
        }
        throw new IllegalStateException("Unknown shaker observer phase");
    }

    public static void beginRender(LivingEntity actor) {
        var s = active; if (s == null || !s.accept(actor)) return;
        s.render++; s.sampleRender = actor.tickCount != s.sampledActorTick;
        if (s.sampleRender) s.sampledActorTick = actor.tickCount;
    }
    public static void pose(String stage, LivingEntity actor, HumanoidModel<?> model) {
        var s = active; if (s == null || !s.accept(actor) || !s.sampleRender || !(model instanceof PlayerModel<?> playerModel)) return;
        require(s.poses.size() < 1200, "Shaker pose trace exceeded bound");
        var row = new JsonObject(); row.addProperty("stage", stage); row.addProperty("render", s.render); row.addProperty("sequence", ++s.sequence);
        row.addProperty("model", s.modelIds.computeIfAbsent(model, ignored -> s.modelIds.size() + 1));
        row.addProperty("phase", s.phase); row.addProperty("age", s.age); row.addProperty("using", actor.isUsingItem()); row.addProperty("remaining", actor.getUseItemRemainingTicks());
        row.addProperty("actorTick", actor.tickCount);
        row.addProperty("mainArm", actor.getMainArm().name()); row.addProperty("rightPose", model.rightArmPose.name()); row.addProperty("leftPose", model.leftArmPose.name());
        row.addProperty("interactionHand", s.useHand().name());
        row.add("rightArm", part(model.rightArm)); row.add("leftArm", part(model.leftArm)); s.poses.add(row);
        row.add("rightSleeve", part(playerModel.rightSleeve)); row.add("leftSleeve", part(playerModel.leftSleeve));
    }
    private boolean accept(LivingEntity actor) { return !done && journey != null && (phase == 2 || phase == 3 || phase == 4) && actor == mc.player; }
    private void checkTrace(boolean actionComplete) {
        if (firstPerson()) {
            int count = 0, used = 0;
            for (var value : poses) {
                var row = value.getAsJsonObject();
                if (!row.get("stage").getAsString().equals("native-firstperson-return")) continue;
                count++;
                if (row.get("using").getAsBoolean() && row.get("returned").getAsBoolean()
                        && row.get("physicalArm").getAsString().equals(usedArm().name())) used++;
            }
            require(count >= 3 && (!actionComplete || used >= 10), "Native first-person extension consumer unavailable");
            journey.addProperty("nativeFirstPersonReturns", count); journey.addProperty("activeNativeFirstPersonReturns", used);
            return;
        }
        var frames = new java.util.HashMap<String, java.util.Set<String>>(); int body = 0, usedNative = 0;
        var rows = new java.util.HashMap<String, java.util.Map<String, JsonObject>>();
        for (var value : poses) {
            var row = value.getAsJsonObject(); String stage = row.get("stage").getAsString();
            frames.computeIfAbsent(row.get("render") + ":" + row.get("model"), ignored -> new java.util.HashSet<>()).add(stage);
            rows.computeIfAbsent(row.get("render") + ":" + row.get("model"), ignored -> new java.util.HashMap<>()).put(stage, row);
            if (stage.equals("body-final")) body++;
            if (stage.equals("native-after") && row.get("using").getAsBoolean()) usedNative++;
        }
        long paired = frames.values().stream().filter(stages -> stages.containsAll(java.util.Set.of("native-after", "moves-before", "moves-after", "body-final"))).count();
        require(body >= 3 && paired >= 3 && (!actionComplete || partial() || usedNative >= 3), "Missing actual same-model/render native/Moves/body boundary observations");
        journey.addProperty("completeObservedRenderGroups", paired); journey.addProperty("bodyDraws", body); journey.addProperty("nativeUsingCallbacks", usedNative);
        if (actionComplete && expectedPosePreserved != null && !shortUse() && !partial()) {
            int late = 0, lost = 0; double maxError = 0, sleeveError = 0;
            for (var frame : rows.values()) {
                var nativePose = frame.get("native-after"); var finalPose = frame.get("body-final");
                if (nativePose == null || finalPose == null || !nativePose.get("using").getAsBoolean()
                        || !finalPose.get("using").getAsBoolean() || nativePose.get("age").getAsInt() < 15
                        || nativePose.get("age").getAsInt() > 40) continue;
                String side = usedArm() == HumanoidArm.RIGHT ? "right" : "left";
                var n = nativePose.getAsJsonArray(side + "Arm"); var b = finalPose.getAsJsonArray(side + "Arm");
                var sleeve = finalPose.getAsJsonArray(side + "Sleeve"); double error = 0;
                for (int axis : new int[]{3, 5}) {
                    double a = n.get(axis).getAsDouble(), z = b.get(axis).getAsDouble();
                    require(Double.isFinite(a) && Double.isFinite(z), "Nonfinite native pose component");
                    error = Math.max(error, Math.abs(Math.atan2(Math.sin(a - z), Math.cos(a - z))));
                    sleeveError = Math.max(sleeveError, Math.abs(sleeve.get(axis).getAsDouble() - z));
                }
                maxError = Math.max(maxError, error); if (error > .5) lost++; late++;
            }
            require(late >= 10, "Missing late native-use pose consumer groups");
            journey.addProperty("lateConsumerGroups", late); journey.addProperty("latePoseLossGroups", lost);
            journey.addProperty("lateMaxNativeXZError", maxError); journey.addProperty("lateMaxSleeveXZError", sleeveError);
            if (expectedPosePreserved) require(maxError < 2e-5 && sleeveError < 2e-5, "Native active shaker channels or sleeve not preserved at final body draw");
            else require(lost >= 10, "Original OFF native-pose loss was not reproduced");
        }
    }
    public static void firstPerson(LivingEntity actor, HumanoidArm arm, com.mojang.blaze3d.vertex.PoseStack matrix, boolean returned) {
        var s = active;
        if (s == null || !s.accept(actor) || !s.firstPerson() || actor.tickCount == s.sampledFirstPersonTick) return;
        s.sampledFirstPersonTick = actor.tickCount;
        require(s.poses.size() < 1200, "Shaker first-person trace bound");
        var row = new JsonObject(); row.addProperty("stage", "native-firstperson-return");
        row.addProperty("phase", s.phase); row.addProperty("age", s.age); row.addProperty("actorTick", actor.tickCount);
        row.addProperty("using", actor.isUsingItem()); row.addProperty("physicalArm", arm.name()); row.addProperty("returned", returned);
        var values = new float[16]; matrix.last().pose().get(values); var a = new JsonArray();
        for (float value : values) { require(Float.isFinite(value), "Nonfinite native hand transform"); a.add(value); }
        row.add("nativeReturnMatrix", a); s.poses.add(row);
    }
    private InteractionHand useHand() { return cases[index].startsWith("offhand") ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND; }
    private HumanoidArm usedArm() { return useHand() == InteractionHand.MAIN_HAND ? mc.player.getMainArm() : mc.player.getMainArm().getOpposite(); }
    private boolean firstPerson() { return cases[index].startsWith("firstperson"); }
    private boolean shortUse() { return cases[index].contains("short"); }
    private boolean partial() { return cases[index].startsWith("partial"); }
    private static JsonArray part(net.minecraft.client.model.geom.ModelPart part) { var a = new JsonArray(); for (float v : new float[]{part.x, part.y, part.z, part.xRot, part.yRot, part.zRot}) a.add(v); return a; }
    private void start() {
        priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot();
        priorArm = mc.options.mainHand().get(); priorCamera = mc.options.getCameraType(); priorMode = mc.gameMode.getPlayerMode();
        pending = server(() -> { empty(); quiet(); require(actor().getInventory().selected == 0, "Server selected0 baseline differs"); health = actor().getHealth(); });
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); phase = 1;
    }
    private void recover116() throws Exception {
        var p = actor(); quiet();
        require(p.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a") && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                && p.position().distanceToSqr(new Vec3(10.5, floor + 1, -4.5)) < .0001 && p.getHealth() == 20
                && p.experienceLevel == 4 && p.totalExperience == 41 && p.getActiveEffects().isEmpty()
                && !p.isUsingItem() && p.containerMenu == p.inventoryMenu && p.containerMenu.getCarried().isEmpty()
                && p.getInventory().selected == 0, "Interrupted116 exact actor provenance differs");
        var expected = new ItemStack(item("kaleidoscope_tavern:shaker")); var storage = new ItemStackHandler(3);
        for (int i = 0; i < 3; i++) storage.setStackInSlot(i, new ItemStack(item("kaleidoscope_tavern:wine")));
        shaker().getMethod("setStorage", ItemStack.class, ItemStackHandler.class).invoke(null, expected, storage);
        shaker().getMethod("setResult", ItemStack.class, ItemStack.class).invoke(null, expected, new ItemStack(item("kaleidoscope_tavern:mystery_cocktail")));
        var actualSaved = p.getInventory().getItem(0).save(p.registryAccess());
        var expectedSaved = expected.save(p.registryAccess());
        report.addProperty("interrupted116ActualStack", actualSaved.toString());
        report.addProperty("interrupted116ExpectedStack", expectedSaved.toString());
        // Tavern Result is a record containing ItemStack, whose record equality uses stack identity.
        // Compare every native-encoded typed tag instead; never omit unknown components or counts.
        require(actualSaved.equals(expectedSaved), "Interrupted116 full typed native stack encoding differs");
        for (int i = 1; i < p.getInventory().getContainerSize(); i++) require(p.getInventory().getItem(i).isEmpty(), "Unknown interrupted116 custody");
        report.addProperty("interrupted116RetiredStack", expected.save(p.registryAccess()).toString());
        // Exact unpaid fixture only. Restore the empty Creative actor recorded in116's pre-action level.dat_old.
        p.getInventory().setItem(0, ItemStack.EMPTY); p.inventoryMenu.broadcastChanges(); p.setGameMode(GameType.CREATIVE);
        p.connection.teleport(.5, floor + 1, 8.65, -49.077880859375f, 49.24524688720703f);
        report.addProperty("interrupted116Recovery", "Exact saved UUID/position/mode/health/XP/empty other custody and full native3wine+1result stack guard before retirement. No item refund, heal, effect/stat reset, or unknown cleanup.");
    }
    void releaseInputs() { mc.options.keyUse.setDown(false); if (active == this) active = null; }
    private static Class<?> shaker() throws Exception { return Class.forName("com.github.ysbbbbbb.kaleidoscopetavern.item.ShakerItem"); }
    private static net.minecraft.world.item.Item item(String id) { var key = ResourceLocation.parse(id); require(BuiltInRegistries.ITEM.containsKey(key), "Missing fixture item " + id); return BuiltInRegistries.ITEM.get(key); }
    private ServerPlayer actor() { var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); require(p != null && p.isAlive(), "Shaker actor unavailable"); return p; }
    private void empty() { require(actor().getInventory().isEmpty() && actor().containerMenu == actor().inventoryMenu && actor().containerMenu.getCarried().isEmpty(), "Shaker requires empty actor custody"); }
    private void quiet() { require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(5, floor, -8, 16, floor + 8, 22)).isEmpty(), "Shaker refuses nearby drops"); }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task) { return CompletableFuture.runAsync(() -> { try { access.check(); task.check(); } catch (Exception error) { throw new IllegalStateException(error); } }, mc.getSingleplayerServer()); }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private void capture(String label) throws Exception {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = image.getWidth(), h = image.getHeight(); require(w > 0 && h > 0 && w <= 4096 && h <= 4096, "Shaker frame bound");
            var small = new java.awt.image.BufferedImage(640, Math.max(1, h * 640 / w), java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < small.getHeight(); y++) for (int x = 0; x < 640; x++) { int c = image.getPixelRGBA(x * w / 640, y * h / small.getHeight()); small.setRGB(x, y, (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255)); }
            var bytes = new java.io.ByteArrayOutputStream(); require(javax.imageio.ImageIO.write(small, "jpg", bytes) && bytes.size() < 128 * 1024, "Shaker frame bytes bound");
            java.nio.file.Files.write(output.resolve("shaker-" + index + "-" + label + ".jpg"), bytes.toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW);
        }
    }
}
