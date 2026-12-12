/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Grouped original native-use diagnostics. No arm restoration or gameplay replacement. */
public final class NativeUseOwnerReview {
    private static NativeUseOwnerReview active;
    private static final ThreadLocal<JsonObject> ITEM_DRAW = new ThreadLocal<>();
    private static final List<String> ITEMS = List.of("minecraft:goat_horn", "illagerinvasion:horn_of_sight",
            "minecraft:shield", "kaleidoscope_cookery:stockpot_lid", "artifacts:umbrella");
    private record Fixture(String item, InteractionHand hand, HumanoidArm preference) {}
    private final List<Fixture> fixtures;
    private final boolean offhandMatrix;
    private final boolean firstPersonMatrix;
    private final JsonObject recovery;
    private final JsonObject firstPersonRecovery;
    private boolean recoveryApplied;
    private Vec3 recoveryPosition;
    private GameType recoveryMode;
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final int floor;
    private final Path output;
    private final LanternPhysicsReview.Access access;
    private final Boolean expectedActivePose, expectedUmbrellaPose;
    private final JsonArray cases = new JsonArray();
    private final IdentityHashMap<HumanoidModel<?>, Integer> models = new IdentityHashMap<>();
    private CompletableFuture<Void> pending;
    private JsonObject row;
    private JsonArray poses, itemDraws;
    private final Map<String, Integer> lastItemTick = new HashMap<>();
    private ItemStack issued;
    private volatile boolean serverUsing, serverIdle;
    private int index, phase, age, ticks, render, sequence, sampledTick = Integer.MIN_VALUE;
    private boolean sample, ownsUse, done, umbrellaShield;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, health;
    private int xp, priorUses;
    private GameType priorMode;
    private HumanoidArm priorArm;
    private CameraType priorCamera;

    NativeUseOwnerReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output, Boolean expectedActivePose, Boolean expectedUmbrellaPose, boolean offhandMatrix, JsonObject recovery, JsonObject firstPersonRecovery) {
        this.mc = mc; this.floor = floor; this.access = access; this.output = output; this.expectedActivePose = expectedActivePose; this.expectedUmbrellaPose = expectedUmbrellaPose;
        this.offhandMatrix = offhandMatrix; this.recovery = recovery;
        this.firstPersonRecovery = firstPersonRecovery;
        this.firstPersonMatrix = Boolean.getBoolean("skyweave_compat.probe.nativeUseFirstPerson");
        require(!firstPersonMatrix || !offhandMatrix && expectedActivePose == null && expectedUmbrellaPose == null,
                "First-person fitting is distinct from the body callback policy matrix");
        require(firstPersonRecovery == null || firstPersonMatrix, "First-person fixture recovery requires the declared first-person review");
        var planned = new ArrayList<Fixture>();
        if (firstPersonMatrix) {
            for (var hand : List.of(InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND))
                for (var id : List.of("kaleidoscope_cookery:stockpot_lid", "artifacts:umbrella"))
                    planned.add(new Fixture(id, hand, HumanoidArm.RIGHT));
            planned.add(new Fixture("minecraft:shield", InteractionHand.MAIN_HAND, HumanoidArm.RIGHT));
            planned.add(new Fixture("minecraft:goat_horn", InteractionHand.MAIN_HAND, HumanoidArm.RIGHT));
        } else if (offhandMatrix) {
            for (String id : ITEMS) planned.add(new Fixture(id, InteractionHand.OFF_HAND, HumanoidArm.RIGHT));
            for (String id : List.of("minecraft:goat_horn", "minecraft:shield", "artifacts:umbrella"))
                planned.add(new Fixture(id, InteractionHand.OFF_HAND, HumanoidArm.LEFT));
        } else for (String id : ITEMS) planned.add(new Fixture(id, InteractionHand.MAIN_HAND, HumanoidArm.RIGHT));
        fixtures = List.copyOf(planned);
        require(active == null && Boolean.getBoolean("skyweave_compat.probe.nativeUseOwner"), "Explicit sole native-use observer required");
        for (var entry : Map.of("punchy_moves", "1.1", "artifacts", "13.2.5", "illagerinvasion", "21.1.6",
                "kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1").entrySet())
            require(net.neoforged.fml.ModList.get().getModContainerById(entry.getKey())
                    .map(m -> m.getModInfo().getVersion().toString().equals(entry.getValue())).orElse(false), "Native-use provider differs: " + entry.getKey());
        report.addProperty("scope", "Original main-hand goat/horn-of-sight, shield/lid, umbrella passive/use/return producer-to-Moves/body observations with explicit optional callback-preservation policy. RIGHT preference, stationary local body. No shield-hit, glide, complete fitting, first-person, remote, shader or whole-item acceptance.");
        if (offhandMatrix) report.addProperty("scope", "Original offhand goat/horn-of-sight, shield/lid, umbrella with RIGHT preference, then representative goat/shield/umbrella with LEFT preference. Actual original selected LEFT/RIGHT arm callbacks through Moves/body, native uses/cooldowns/full custody/restoration. Active35/passive35/return35 client ticks, >=20 complete groups per context. Main-left preference, first-person, natural finish, shield hits/wear, glide, complete grip, moving/remote/shader/replay/cost remain unqualified.");
        if (firstPersonMatrix) report.addProperty("scope", "Six first-person original native item-use fixtures: lid and umbrella in both hands, vanilla shield/horn controls. Actual item-render returns and quad submission calls plus passive/use/return images. Original use, full typed custody, native cooldown and actor restoration. No final encoded vertices, arm/contact fit verdict, shield damage, glide, moving/remote/shader/replay/cost claim.");
        report.add("cases", cases); active = this;
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check(); require(++ticks < (offhandMatrix ? 3600 : 2200), "Grouped native-use bound exceeded; preserve fixture");
        if (pending != null) { if (!pending.isDone()) return false; pending.join(); pending = null; }
        require(!mc.options.keyAttack.isDown(), "Native-use review refuses attack input");
        if (firstPersonRecovery != null && !recoveryApplied) { recoveryApplied=true; pending=server(this::recover156); phase=-2; age=0; return false; }
        if (phase == -2) {
            require(++age < 100, "156 exact fixture recovery projection timed out");
            if (!mc.player.getInventory().isEmpty() || mc.gameMode.getPlayerMode() != recoveryMode || mc.player.position().distanceToSqr(recoveryPosition) > .0001) return false;
            phase=0; return false;
        }
        if (recovery != null && !recoveryApplied) { recoveryApplied=true; pending=server(this::recover141); phase=-1; age=0; return false; }
        if (phase==-1) {
            require(++age<120,"Exact141 recovery client projection timed out");
            if (!mc.player.getInventory().isEmpty() || mc.player.isUsingItem() || mc.gameMode.getPlayerMode()!=recoveryMode
                    || mc.player.position().distanceToSqr(recoveryPosition)>.0001) return false;
            phase=0; return false;
        }
        if (phase == 0) {
            require(mc.screen == null && !mc.options.keyUse.isDown() && !mc.player.isUsingItem()
                    && mc.player.getInventory().isEmpty() && mc.player.getInventory().selected == 0, "Native-use requires empty neutral client");
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot();
            priorArm = mc.options.mainHand().get(); priorCamera = mc.options.getCameraType(); priorMode = mc.gameMode.getPlayerMode();
            var actorBefore=new JsonObject();actorBefore.addProperty("position",priorPosition.toString());actorBefore.addProperty("yaw",priorYaw);actorBefore.addProperty("pitch",priorPitch);actorBefore.addProperty("mainArm",priorArm.name());actorBefore.addProperty("gameMode",priorMode.getName());actorBefore.addProperty("camera",priorCamera.name());report.add("actorBefore",actorBefore);
            pending = server(() -> { empty(); quiet(); health = actor().getHealth(); xp = actor().totalExperience; }); phase = 1; return false;
        }
        if (phase == 1) {
            if (index == fixtures.size()) {
                mc.options.mainHand().set(priorArm); mc.options.setCameraType(priorCamera);
                pending = server(() -> { empty(); quiet(); actor().setMainArm(priorArm); actor().setGameMode(priorMode);
                    actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch); });
                phase = 10; age = 0; return false;
            }
            row = new JsonObject(); row.addProperty("item", fixture().item()); row.addProperty("usedHand", fixture().hand().name());
            row.addProperty("mainArmPreference", fixture().preference().name()); row.addProperty("observedArm", observedArm().name()); poses = new JsonArray(); row.add("poses", poses); cases.add(row);
            itemDraws = new JsonArray(); row.add("itemDraws", itemDraws); lastItemTick.clear();
            sampledTick = Integer.MIN_VALUE; serverUsing = serverIdle = false;
            mc.options.mainHand().set(fixture().preference()); mc.options.setCameraType(firstPersonMatrix ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
            row.addProperty("camera", mc.options.getCameraType().name());
            pending = server(() -> {
                empty(); quiet(); var p = actor(); var id = ResourceLocation.parse(fixture().item()); require(BuiltInRegistries.ITEM.containsKey(id), "Native use fixture absent: " + id);
                issued = BuiltInRegistries.ITEM.get(id).getDefaultInstance(); require(!issued.isEmpty(), "Empty native default item");
                require(!p.getCooldowns().isOnCooldown(issued.getItem()), "Existing native cooldown; preserve state");
                p.setGameMode(GameType.SURVIVAL); p.setMainArm(fixture().preference()); p.getInventory().selected = 0;
                p.connection.teleport(10.5, floor + 1, -4.5, 0, 0); p.setItemInHand(fixture().hand(), issued.copy()); p.inventoryMenu.broadcastChanges();
                priorUses = p.getStats().getValue(Stats.ITEM_USED.get(issued.getItem()));
                row.addProperty("issued", issued.save(p.registryAccess()).toString()); row.addProperty("nativeUseAnimation", issued.getUseAnimation().name());
                row.addProperty("nativeUseDuration", issued.getUseDuration(p)); row.addProperty("priorNativeUseStat", priorUses);
            }); phase = 2; age = 0; return false;
        }
        if (phase == 2) {
            require(++age < 100, "Native-use fixture projection timed out");
            if (age < 30 || mc.player.getMainArm() != fixture().preference() || !ItemStack.matches(mc.player.getItemInHand(fixture().hand()), issued)) return false;
            require(mc.screen == null && !mc.options.keyUse.isDown() && !mc.player.isUsingItem(), "Unexpected native-use readiness owner");
            if (umbrella()) {
                var config = Class.forName("artifacts.Artifacts").getField("CONFIG").get(null);
                var items = config.getClass().getField("items").get(config); var umbrella = items.getClass().getField("umbrella").get(items);
                var field = umbrella.getClass().getField("isShield").get(umbrella);
                umbrellaShield = (boolean) field.getClass().getMethod("get").invoke(field);
                row.addProperty("nativeUmbrellaIsShield", umbrellaShield);
            }
            phase = 3; age = 0; return false;
        }
        if (phase == 3) {
            if (++age < 35) return false;
            trace("passive"); capture("passive");
            if (umbrella() && !umbrellaShield) { row.addProperty("activeUse", "not requested: native umbrella shield disabled"); phase = 7; age = 0; return false; }
            mc.options.keyUse.setDown(true); ownsUse = true;
            var start = Minecraft.class.getDeclaredMethod("startUseItem"); start.setAccessible(true); start.invoke(mc);
            phase = 4; age = 0; return false;
        }
        if (phase == 4) {
            require(++age < 80, "Original native item use did not become active on both sides");
            if (age % 5 == 0) { pending = server(() -> { var p = actor(); serverUsing = p.getMainArm() == fixture().preference() && p.isUsingItem() && p.getUsedItemHand() == fixture().hand()
                    && ItemStack.matches(p.getUseItem(), issued); }); return false; }
            if (!serverUsing || !mc.player.isUsingItem() || mc.player.getUsedItemHand() != fixture().hand()
                    || !ItemStack.matches(mc.player.getUseItem(), issued)) return false;
            row.addProperty("originalClientAndServerUseActive", true); phase = 5; age = 0; return false;
        }
        if (phase == 5) {
            require(mc.options.keyUse.isDown() && mc.player.isUsingItem() && ItemStack.matches(mc.player.getUseItem(), issued), "Native use retired before declared sample window");
            if (++age < (offhandMatrix ? 35 : 50)) return false;
            trace("active"); capture("active"); mc.options.keyUse.setDown(false); ownsUse = false; mc.gameMode.releaseUsingItem(mc.player);
            phase = 6; age = 0; return false;
        }
        if (phase == 6) {
            require(++age < 220, "Original use/cooldown retirement timed out");
            if (age % 5 == 0) { pending = server(() -> { var p = actor(); serverIdle = !p.isUsingItem() && p.getUseItem().isEmpty()
                    && !p.getCooldowns().isOnCooldown(issued.getItem()); }); return false; }
            if (!serverIdle || mc.player.isUsingItem() || !mc.player.getUseItem().isEmpty() || mc.player.getCooldowns().isOnCooldown(issued.getItem())) return false;
            phase = 7; age = 0; return false;
        }
        if (phase == 7) {
            if (++age < 35) return false;
            trace("return"); capture("return"); var client = mc.player.getItemInHand(fixture().hand()).save(mc.level.registryAccess());
            pending = server(() -> {
                var p = actor(); quiet(); require(!p.isUsingItem() && p.getUseItem().isEmpty() && !p.getCooldowns().isOnCooldown(issued.getItem()), "Native use still active");
                require(p.getHealth() == health && p.totalExperience == xp && p.containerMenu == p.inventoryMenu && p.containerMenu.getCarried().isEmpty(), "Native-use actor/cursor changed");
                var tag = p.getItemInHand(fixture().hand()).save(p.registryAccess()); var expected = issued.save(p.registryAccess());
                row.addProperty("actualRetired", tag.toString()); row.addProperty("expectedRetired", expected.toString()); row.addProperty("clientRetired", client.toString());
                require(tag.equals(expected) && tag.equals(client), "Native-use item components changed; preserve fixture");
                int issuedSlot = fixture().hand() == InteractionHand.OFF_HAND ? net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND : 0;
                for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (i != issuedSlot)
                    require(p.getInventory().getItem(i).isEmpty(), "Unexpected native-use custody");
                int uses = p.getStats().getValue(Stats.ITEM_USED.get(issued.getItem())); row.addProperty("nativeUseStatAfter", uses);
                if (fixture().item().equals("minecraft:goat_horn") || fixture().item().equals("illagerinvasion:horn_of_sight")) require(uses == priorUses + 1, "Native horn use count differs");
                p.setItemInHand(fixture().hand(), ItemStack.EMPTY); p.inventoryMenu.broadcastChanges(); row.addProperty("nativeUseAndCooldownRetired", true);
            }); phase = 8; return false;
        }
        if (phase == 8) { if (!mc.player.getInventory().isEmpty()) return false; index++; phase = 1; return false; }
        if (phase == 10) {
            require(++age < 100, "Native-use actor restoration timed out");
            if (!mc.player.getInventory().isEmpty() || mc.gameMode.getPlayerMode() != priorMode || mc.player.position().distanceToSqr(priorPosition) > .0001 || mc.options.mainHand().get() != priorArm || mc.player.getMainArm() != priorArm) return false;
            pending = server(() -> { empty(); quiet(); require(actor().getHealth() == health && actor().totalExperience == xp, "Native-use actor health/XP changed"); }); phase = 11; return false;
        }
        if (phase == 11) { report.addProperty("status", expectedActivePose == null && expectedUmbrellaPose == null ? "native_actions_and_reset_pass_pose_diagnostic_only" : "native_actions_and_reset_pass_explicit_pose_policy_observed"); done = true; close(); return true; }
        throw new IllegalStateException("Unknown native-use phase");
    }

    public static void beginRender(LivingEntity actor) { var s = active; if (s == null || !s.accept(actor)) return; s.render++; s.sample = actor.tickCount != s.sampledTick; if (s.sample) s.sampledTick = actor.tickCount; }
    public static void nativeArm(String stage, LivingEntity actor, HumanoidModel<?> model, boolean right) {
        var s=active; if(s!=null && s.accept(actor) && right==(s.observedArm()==HumanoidArm.RIGHT)) pose(stage, actor, model);
    }
    public static void pose(String stage, LivingEntity actor, HumanoidModel<?> model) {
        var s = active; if (s == null || !s.accept(actor) || !s.sample || !(model instanceof PlayerModel<?>)) return;
        require(s.poses.size() < 6000, "Native-use pose evidence bound"); var r = new JsonObject();
        r.addProperty("stage", stage); r.addProperty("render", s.render); r.addProperty("sequence", ++s.sequence); r.addProperty("model", s.models.computeIfAbsent(model, ignored -> s.models.size() + 1));
        r.addProperty("context", s.phase == 3 ? "passive" : s.phase == 5 ? "active" : "return"); r.addProperty("ready", s.age >= 10);
        r.addProperty("observedArm", s.observedArm().name()); r.addProperty("armPose", (s.observedArm()==HumanoidArm.RIGHT ? model.rightArmPose : model.leftArmPose).name()); r.addProperty("using", actor.isUsingItem()); r.addProperty("useTicks", actor.getUseItemRemainingTicks());
        for (var entry : Map.of("rightArm", model.rightArm, "leftArm", model.leftArm, "head", model.head).entrySet()) r.add(entry.getKey(), components(entry.getValue()));
        var playerModel = (PlayerModel<?>) model; r.add("rightSleeve", components(playerModel.rightSleeve)); r.add("leftSleeve", components(playerModel.leftSleeve));
        s.poses.add(r);
    }
    private boolean accept(LivingEntity actor) { return !done && row != null && (phase == 3 || phase == 5 || phase == 7) && actor == mc.player; }
    private static JsonArray components(ModelPart p) { var a = new JsonArray(); for (float v : new float[]{p.x,p.y,p.z,p.xRot,p.yRot,p.zRot}) { require(Float.isFinite(v), "Nonfinite native-use pose"); a.add(v); } return a; }
    private Fixture fixture() { return fixtures.get(index); }
    private HumanoidArm observedArm() { return fixture().hand()==InteractionHand.MAIN_HAND ? fixture().preference() : fixture().preference().getOpposite(); }
    private boolean umbrella() { return fixture().item().equals("artifacts:umbrella"); }
    private void trace(String context) {
        if (firstPersonMatrix) {
            int returned = 0, quads = 0, encoded = 0; var contexts = new TreeSet<String>();
            for (var value : itemDraws) {
                var r = value.getAsJsonObject();
                if (!context.equals(r.get("phase").getAsString())) continue;
                require(r.has("returned") && r.get("returned").getAsBoolean(), "Native item renderer did not return");
                returned++; quads += r.get("submittedQuads").getAsInt(); encoded += r.get("nativeEncodedVertices").getAsInt(); contexts.add(r.get("displayContext").getAsString());
            }
            require(returned >= 5, "First-person fixture lacks actual item-render returns");
            if (!fixture().item().equals("minecraft:shield")) require(quads > 0 || encoded > 0, "Fitting fixture lacks actual vanilla or Sodium item submissions");
            var result = new JsonObject(); result.addProperty("actualItemRenderReturns", returned); result.addProperty("actualSubmittedQuads", quads);
            result.addProperty("actualSodiumEncodedVertices", encoded);
            result.addProperty("visualFit", "Requires inspection; renderer return alone is not fitting acceptance");
            var names = new JsonArray(); contexts.forEach(names::add); result.add("displayContexts", names); row.add(context, result); return;
        }
        String armKey=observedArm()==HumanoidArm.RIGHT?"rightArm":"leftArm";
        String sleeveKey=observedArm()==HumanoidArm.RIGHT?"rightSleeve":"leftSleeve";
        var groups = new HashMap<String,Map<String,JsonObject>>();
        for (var value : poses) { var r = value.getAsJsonObject(); if (context.equals(r.get("context").getAsString()) && r.get("ready").getAsBoolean()) groups.computeIfAbsent(r.get("render") + ":" + r.get("model"), ignored -> new HashMap<>()).put(r.get("stage").getAsString(),r); }
        int complete = 0, changed = 0, drifted = 0, nativeLost = 0; double maxDrift = 0, maxNativeError = 0, maxSleeveError = 0; var armPoses = new TreeSet<String>();
        for (var g : groups.values()) {
            if (!g.keySet().containsAll(Set.of("native-arm-before","native-arm-after","moves-before","moves-after","body-final"))) continue;
            require(g.get("native-arm-after").get("sequence").getAsInt() < g.get("moves-before").get("sequence").getAsInt()
                    && g.get("moves-before").get("sequence").getAsInt() < g.get("moves-after").get("sequence").getAsInt()
                    && g.get("moves-after").get("sequence").getAsInt() < g.get("body-final").get("sequence").getAsInt(), "Native-use boundaries out of order");
            armPoses.add(g.get("native-arm-before").get("armPose").getAsString());
            if (context.equals("active")) require(g.get("moves-before").get("using").getAsBoolean(), "Native use not active at producer boundary");
            for (int axis = 0; axis < 6; axis++) {
                double before = g.get("native-arm-before").getAsJsonArray(armKey).get(axis).getAsDouble();
                double after = g.get("native-arm-after").getAsJsonArray(armKey).get(axis).getAsDouble(); if (Math.abs(before-after) < 1e-5) continue;
                changed++; double delta = g.get("moves-before").getAsJsonArray(armKey).get(axis).getAsDouble() - g.get("body-final").getAsJsonArray(armKey).get(axis).getAsDouble();
                double error = axis < 3 ? Math.abs(delta) : Math.abs(Math.atan2(Math.sin(delta),Math.cos(delta))); maxDrift = Math.max(maxDrift,error); if (error > .1) drifted++;
                double nativeDelta = after - g.get("body-final").getAsJsonArray(armKey).get(axis).getAsDouble();
                double nativeError = axis < 3 ? Math.abs(nativeDelta) : Math.abs(Math.atan2(Math.sin(nativeDelta), Math.cos(nativeDelta)));
                maxNativeError = Math.max(maxNativeError, nativeError); if (nativeError > 1e-5) nativeLost++;
                if (axis >= 3) { double sleeveDelta = g.get("body-final").getAsJsonArray(armKey).get(axis).getAsDouble() - g.get("body-final").getAsJsonArray(sleeveKey).get(axis).getAsDouble();
                    maxSleeveError = Math.max(maxSleeveError, Math.abs(Math.atan2(Math.sin(sleeveDelta), Math.cos(sleeveDelta)))); }
            }
            complete++;
        }
        require(complete >= 20, "Native-use producer/consumer groups unavailable"); var result = new JsonObject(); result.addProperty("completeGroups",complete); result.addProperty("nativeArmChangedChannels",changed);
        result.addProperty("movesToFinalDriftOnNativeChangedChannels",drifted); result.addProperty("maxMovesToFinalDrift",maxDrift); var enums = new JsonArray(); armPoses.forEach(enums::add); result.add("nativeArmPoses",enums); row.add(context,result);
        result.addProperty("nativeCallbackChangedChannelsNotPreserved", nativeLost); result.addProperty("maxNativeCallbackError", maxNativeError); result.addProperty("maxArmSleeveErrorOnNativeChangedRotations", maxSleeveError);
        Boolean expected = context.equals("active") ? expectedActivePose : umbrella() ? expectedUmbrellaPose : null;
        if (expected != null) require(changed > 0 && (expected ? maxNativeError <= 1e-5 && maxSleeveError <= 1e-5 : nativeLost > 0), "Native callback pose differs from explicit preservation policy");
    }
    public static JsonObject beginItemDraw(ItemStack stack, net.minecraft.world.item.ItemDisplayContext context,
            net.minecraft.client.resources.model.BakedModel model) {
        var s = active;
        if (s == null || !s.firstPersonMatrix || !s.accept(s.mc.player) || s.age < 10
                || !ItemStack.matches(stack, s.issued)) return null;
        if (context == net.minecraft.world.item.ItemDisplayContext.GUI || context == net.minecraft.world.item.ItemDisplayContext.FIXED
                || context == net.minecraft.world.item.ItemDisplayContext.GROUND) return null;
        String phase = s.phase == 3 ? "passive" : s.phase == 5 ? "active" : "return";
        String key = phase + ":" + context;
        if (Objects.equals(s.lastItemTick.put(key, s.mc.player.tickCount), s.mc.player.tickCount)) return null;
        require(s.itemDraws.size() < 600, "First-person item evidence bound");
        var r = new JsonObject(); r.addProperty("phase", phase); r.addProperty("clientTick", s.mc.player.tickCount);
        r.addProperty("displayContext", context.name()); r.addProperty("nativeModelClass", model.getClass().getName());
        r.addProperty("customRenderer", model.isCustomRenderer()); r.addProperty("submittedQuads", 0); r.addProperty("nativeEncodedVertices", 0); s.itemDraws.add(r); return r;
    }
    public static JsonObject enterItemDraw(JsonObject row) { var previous = ITEM_DRAW.get(); ITEM_DRAW.set(row); return previous; }
    public static void leaveItemDraw(JsonObject previous) { if (previous == null) ITEM_DRAW.remove(); else ITEM_DRAW.set(previous); }
    public static JsonObject currentItemDraw() { return ITEM_DRAW.get(); }
    public static void nativeItemPushReturned(int count) {
        var row = ITEM_DRAW.get(); if (row == null) return;
        require(count > 0 && count <= 1024, "Original Sodium item push vertex bound");
        row.addProperty("nativeEncodedVertices", row.get("nativeEncodedVertices").getAsInt() + count);
    }
    private void capture(String context) throws Exception {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w=image.getWidth(),h=image.getHeight(); require(w>0&&h>0&&w<=4096&&h<=4096,"Native-use image bound");
            var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}
            var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Native-use image bytes bound");
            java.nio.file.Files.write(output.resolve("native-use-"+index+"-"+context+".jpg"),bytes.toByteArray(),java.nio.file.StandardOpenOption.CREATE_NEW);
        }
    }
    private void recover141() throws Exception {
        require(offhandMatrix && recovery.get("sourceSession").getAsString().equals("0133"),"Unrecognized native-use recovery source");
        var source=net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("packet-sessions/0133/animation-review-result.json");
        require(java.nio.file.Files.isRegularFile(source,java.nio.file.LinkOption.NOFOLLOW_LINKS)&&java.nio.file.Files.size(source)<8*1024*1024,"Recovery source unavailable/bound");
        var bytes=java.nio.file.Files.readAllBytes(source);require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)).equals(recovery.get("reportSha256").getAsString()),"141 report identity changed");
        var old=JsonParser.parseString(new String(bytes,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        require(old.get("failure").getAsString().equals("java.lang.IllegalStateException: Native-use producer/consumer groups unavailable"),"141 failure differs");
        var rows=old.getAsJsonObject("nativeUseOwners").getAsJsonArray("cases");require(rows.size()==1,"141 progressed beyond first passive fixture");var issuedRow=rows.get(0).getAsJsonObject();
        require(issuedRow.get("item").getAsString().equals("minecraft:goat_horn")&&issuedRow.get("usedHand").getAsString().equals("OFF_HAND")&&issuedRow.get("mainArmPreference").getAsString().equals("RIGHT")&&!issuedRow.has("originalClientAndServerUseActive"),"141 fixture/action provenance differs");
        for(var v:issuedRow.getAsJsonArray("poses"))require(!v.getAsJsonObject().get("using").getAsBoolean(),"141 already used item");
        var prior=Path.of(recovery.get("beforeActorTag").getAsString());require(java.nio.file.Files.isRegularFile(prior,java.nio.file.LinkOption.NOFOLLOW_LINKS)&&java.nio.file.Files.size(prior)<65536,"141 prior actor source unavailable/bound");
        bytes=java.nio.file.Files.readAllBytes(prior);require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)).equals(recovery.get("beforeActorSha256").getAsString()),"141 prior actor source identity changed");
        var before=net.minecraft.nbt.TagParser.parseTag(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));var p=actor();
        require(p.getUUID().equals(before.getUUID("UUID"))&&p.getHealth()==before.getFloat("Health")&&p.totalExperience==before.getInt("XpTotal")&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.getMainArm()==HumanoidArm.RIGHT&&p.getInventory().selected==0,"141 actor provenance differs");
        require(p.position().distanceToSqr(new Vec3(10.5,floor+1,-4.5))<.0001&&!p.isUsingItem()&&p.getUseItem().isEmpty()&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"141 actor use/menu/position differs");
        var expected=net.minecraft.nbt.TagParser.parseTag(issuedRow.get("issued").getAsString());require(p.getOffhandItem().save(p.registryAccess()).equals(expected),"141 full unpaid horn components differ");
        for(int i=0;i<p.getInventory().getContainerSize();i++)if(i!=net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND)require(p.getInventory().getItem(i).isEmpty(),"141 extra custody");
        require(!p.getCooldowns().isOnCooldown(p.getOffhandItem().getItem())&&p.getStats().getValue(Stats.ITEM_USED.get(p.getOffhandItem().getItem()))==issuedRow.get("priorNativeUseStat").getAsInt(),"141 native cooldown/use count changed");quiet();
        var xyz=before.getList("Pos",net.minecraft.nbt.Tag.TAG_DOUBLE);var rotation=before.getList("Rotation",net.minecraft.nbt.Tag.TAG_FLOAT);require(xyz.size()==3&&rotation.size()==2,"141 prior position unavailable");
        recoveryPosition=new Vec3(xyz.getDouble(0),xyz.getDouble(1),xyz.getDouble(2));recoveryMode=GameType.byId(before.getInt("playerGameType"));require(recoveryMode==GameType.CREATIVE,"141 prior mode is not the declared bench mode");
        p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();p.setGameMode(recoveryMode);p.connection.teleport(recoveryPosition.x,recoveryPosition.y,recoveryPosition.z,rotation.getFloat(0),rotation.getFloat(1));
        var result=new JsonObject();result.addProperty("sourceReportSha256",recovery.get("reportSha256").getAsString());result.addProperty("fullUnpaidHornRetired",true);result.addProperty("nativeUseCountUnchanged",true);result.addProperty("noHealthXpStatsOrEffectsWrites",true);report.add("exact141FixtureRecovery",result);
    }
    private void recover156() throws Exception {
        require(firstPersonRecovery.get("sourceSession").getAsString().equals("0148"), "Unrecognized first-person recovery source");
        var source = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("packet-sessions/0148/animation-review-result.json");
        require(java.nio.file.Files.isRegularFile(source, java.nio.file.LinkOption.NOFOLLOW_LINKS) && java.nio.file.Files.size(source) < 8*1024*1024, "156 source unavailable/bound");
        byte[] bytes = java.nio.file.Files.readAllBytes(source);
        require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)).equals(firstPersonRecovery.get("reportSha256").getAsString()), "156 report identity differs");
        var original = JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        require(original.get("failure").getAsString().equals("java.lang.IllegalStateException: Fitting fixture lacks actual baked-quad submissions"), "156 refusal differs");
        var rows = original.getAsJsonObject("nativeUseOwners").getAsJsonArray("cases"); require(rows.size()==1, "156 fixture count differs"); var issuedRow=rows.get(0).getAsJsonObject();
        require(issuedRow.get("item").getAsString().equals("kaleidoscope_cookery:stockpot_lid") && issuedRow.get("usedHand").getAsString().equals("MAIN_HAND")
                && issuedRow.get("mainArmPreference").getAsString().equals("RIGHT") && !issuedRow.has("originalClientAndServerUseActive"), "156 pre-action provenance differs");
        var actorPath=Path.of(firstPersonRecovery.get("beforeActor").getAsString()); bytes=java.nio.file.Files.readAllBytes(actorPath);
        require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)).equals(firstPersonRecovery.get("beforeActorSha256").getAsString()), "156 prior actor identity differs");
        var before=net.minecraft.nbt.TagParser.parseTag(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));var p=actor();
        require(before.getList("Inventory",net.minecraft.nbt.Tag.TAG_COMPOUND).isEmpty() && p.getUUID().equals(before.getUUID("UUID")) && p.getHealth()==before.getFloat("Health")
                && p.totalExperience==before.getInt("XpTotal") && p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && p.getMainArm()==HumanoidArm.RIGHT && p.getInventory().selected==0, "156 actor/custody provenance differs");
        require(p.position().distanceToSqr(new Vec3(10.5,floor+1,-4.5))<.0001 && !p.isUsingItem() && p.getUseItem().isEmpty() && p.containerMenu==p.inventoryMenu && p.containerMenu.getCarried().isEmpty(), "156 actor/use/menu differs");
        var expected=net.minecraft.nbt.TagParser.parseTag(issuedRow.get("issued").getAsString()); require(p.getMainHandItem().save(p.registryAccess()).equals(expected), "156 full unpaid lid components differ");
        for(int i=1;i<p.getInventory().getContainerSize();i++) require(p.getInventory().getItem(i).isEmpty(), "156 extra custody");
        require(!p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem()) && p.getStats().getValue(Stats.ITEM_USED.get(p.getMainHandItem().getItem()))==issuedRow.get("priorNativeUseStat").getAsInt(), "156 use/cooldown differs"); quiet();
        var prior=original.getAsJsonObject("nativeUseOwners").getAsJsonObject("actorBefore"); require(prior.get("gameMode").getAsString().equals("creative"), "156 prior mode differs");
        var xyz=before.getList("Pos",net.minecraft.nbt.Tag.TAG_DOUBLE); var rotation=before.getList("Rotation",net.minecraft.nbt.Tag.TAG_FLOAT);
        recoveryPosition=new Vec3(xyz.getDouble(0),xyz.getDouble(1),xyz.getDouble(2)); recoveryMode=GameType.CREATIVE;
        require(prior.get("position").getAsString().equals(recoveryPosition.toString()) && prior.get("yaw").getAsFloat()==rotation.getFloat(0) && prior.get("pitch").getAsFloat()==rotation.getFloat(1), "156 prior position differs from retained155 source");
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();p.setGameMode(recoveryMode);
        p.connection.teleport(recoveryPosition.x,recoveryPosition.y,recoveryPosition.z,rotation.getFloat(0),rotation.getFloat(1));
        var result=new JsonObject();result.addProperty("sourceReportSha256",firstPersonRecovery.get("reportSha256").getAsString());result.addProperty("fullUnpaidLidRetired",true);result.addProperty("noHealthXpStatsOrEffectsWrites",true);report.add("exact156FixtureRecovery",result);
    }
    private ServerPlayer actor() { var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Native-use actor unavailable");return p; }
    private void empty() { require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Native-use requires empty custody"); }
    private void quiet() { require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(5,floor,-8,16,floor+8,22)).isEmpty(),"Native-use refuses nearby drops"); }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task) { return CompletableFuture.runAsync(()->{try{access.check();task.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer()); }
    void close() { if(ownsUse){mc.options.keyUse.setDown(false);ownsUse=false;}if(active==this)active=null; }
    private static void require(boolean value,String message) { if(!value)throw new IllegalStateException(message); }
}
