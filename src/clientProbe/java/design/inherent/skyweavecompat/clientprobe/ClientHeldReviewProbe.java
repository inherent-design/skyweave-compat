/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

/** Startup-epoch holding comparison; witnesses never change a provider pose or draw. */
public final class ClientHeldReviewProbe {
    private record Case(String item, InteractionHand hand, CameraType view) {
        String key() { return item.substring(item.indexOf(':') + 1) + "-" + hand.name() + "-" + view.name(); }
    }
    private static ClientHeldReviewProbe instance;
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = mc.gameDirectory.toPath();
    private final JsonObject marker, report = new JsonObject();
    private final JsonArray cases = new JsonArray(), images = new JsonArray(), samples = new JsonArray();
    private final List<Case> plan = new ArrayList<>();
    private final Map<String, Integer> counts = new TreeMap<>(), sampled = new HashMap<>();
    private CompletableFuture<Void> pending;
    private boolean opened, setup, positioned, done;
    private int ticks, ready, index, age, frame, floor;
    private double mouseX, mouseY;

    ClientHeldReviewProbe() {
        try {
            var file = root.resolve("animation-review.json");
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 16384)
                throw new IllegalStateException("Expected bounded held-item review marker");
            marker = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (!"skyweave-animation-review".equals(marker.get("owner").getAsString())
                    || !"held-items".equals(marker.get("scene").getAsString()))
                throw new IllegalStateException("Wrong held-item review owner/scene");
            for (String id : List.of("minecraft:lantern", "minecraft:soul_lantern", "minecraft:torch"))
                for (var hand : InteractionHand.values())
                    for (var view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_FRONT))
                        plan.add(new Case(id, hand, view));
            report.add("marker", marker.deepCopy()); report.add("cases", cases);
            report.add("images", images); report.add("callbackSamples", samples);
            report.addProperty("scope", "Creative stationary holding preference preview. Server supplies items/position; no use/placement, OS-input, paid custody, exact handle fit, continuous motion, lifecycle, shaders, remote, replay or cost acceptance. Callback counts name their actual Java boundaries, not GPU draws or pixels. Physical main arm RIGHT only; logical main/offhand both sampled. Native chat hidden/toasts cleared for framing only.");
            instance = this;
            NeoForge.EVENT_BUS.addListener(this::tick);
            NeoForge.EVENT_BUS.addListener(this::beforeFrame);
            NeoForge.EVENT_BUS.addListener(this::afterFrame);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private void authorized() throws Exception {
        var file = root.resolve("animation-review-lease.json");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 8192)
            throw new IllegalStateException("Missing bounded held-item automation lease");
        var value = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        if (!marker.get("runId").getAsString().equals(value.get("runId").getAsString())
                || value.get("expiresEpochMillis").getAsLong() <= System.currentTimeMillis())
            throw new IllegalStateException("Held-item automation lease expired or changed");
    }

    private void tick(ClientTickEvent.Post event) {
        if (done) return;
        try {
            authorized();
            if (++ticks > 4000) throw new IllegalStateException("Held-item review tick bound exceeded");
            if (!opened && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                opened = true;
                mc.tell(() -> mc.createWorldOpenFlows().createFreshLevel("animation-held-flat",
                        new LevelSettings("Held-item comparison", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(1527L, false, false),
                        access -> access.registryOrThrow(Registries.WORLD_PRESET)
                                .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen));
                return;
            }
            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null
                    || mc.screen != null || mc.getOverlay() != null || ++ready < 60) return;
            if (pending != null) { if (!pending.isDone()) return; pending.join(); pending = null; }
            if (!setup) {
                setup = true; floor = mc.player.blockPosition().getY() - 1;
                var profile = ClientFixtureProfile.capture(); report.add("profile", profile);
                if (profile.get("shaderActive").getAsBoolean()) throw new IllegalStateException("Holding review requires shader OFF");
                if (mc.player.getMainArm() != HumanoidArm.RIGHT) throw new IllegalStateException("Review expects native RIGHT main arm");
                boolean grip = OptionalIntegrations.enabled(Feature.LANTERN_GRIP);
                report.addProperty("managedGripActive", grip);
                if (grip != marker.get("expectedGrip").getAsBoolean()) throw new IllegalStateException("Managed grip differs from epoch");
                for (var f : List.of(Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES, Feature.SUBTLE_CAULDRON_PARTICLES, Feature.TOUCH_CAULDRONS))
                    if (OptionalIntegrations.enabled(f)) throw new IllegalStateException("Unrelated experimental adapter active");
                var options = new JsonObject();
                var config = Class.forName("net.mehvahdjukaar.amendments.configs.ClientConfigs");
                for (String name : List.of("LANTERN_HOLDING", "TORCH_HOLDING", "CANDLE_HOLDER_HOLDING")) {
                    boolean enabled = (Boolean) ((java.util.function.Supplier<?>) config.getField(name).get(null)).get();
                    options.addProperty(name, enabled);
                    if (enabled != marker.get("expectedHolding").getAsBoolean()) throw new IllegalStateException("Holding option differs: " + name);
                }
                report.add("nativeHoldingOptions", options);
                var resources = new JsonObject();
                for (String id : List.of("minecraft:items/lantern.json", "minecraft:items/soul_lantern.json",
                        "skyweave_compat:animation/lantern_grip.json", "minecraft:punchy/compat/skyweave_lantern_grip.json"))
                    resources.addProperty(id, mc.getResourceManager().getResource(ResourceLocation.parse(id))
                            .map(net.minecraft.server.packs.resources.Resource::sourcePackId).orElse("absent"));
                report.add("winningResources", resources);
                mc.options.hideGui = false; mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
                mc.options.bobView().set(false); mc.options.fov().set(70);
                pending = server(() -> {
                    var world = mc.getSingleplayerServer().overworld();
                    world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, mc.getSingleplayerServer());
                    world.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, mc.getSingleplayerServer());
                    world.setDayTime(6000); world.setWeatherParameters(6000, 0, false, false);
                    actor().getInventory().clearContent(); actor().teleportTo(0.5, floor + 1, 0.5);
                });
                return;
            }
            mc.getToasts().clear();
            if (index == plan.size()) { finish(null); return; }
            var current = plan.get(index);
            if (!positioned) {
                positioned = true; age = 0; counts.clear(); sampled.clear();
                mc.options.setCameraType(current.view); mc.player.setYRot(0); mc.player.setXRot(10);
                mouseX = mc.mouseHandler.xpos(); mouseY = mc.mouseHandler.ypos();
                pending = server(() -> {
                    var actor = actor(); actor.setYRot(0); actor.setXRot(10);
                    actor.setItemInHand(current.hand, new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(current.item)).orElseThrow()));
                    actor.setItemInHand(current.hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    actor.inventoryMenu.broadcastChanges();
                });
                return;
            }
            if (++age == 20) {
                requireCase(current);
                var row = new JsonObject(); row.addProperty("case", current.key()); row.addProperty("item", current.item);
                row.addProperty("hand", current.hand.name()); row.addProperty("view", current.view.name());
                var interfaces = new JsonObject();
                var item = mc.player.getItemInHand(current.hand).getItem();
                for (String name : List.of("IThirdPersonAnimationProvider", "IThirdPersonSpecialItemRenderer", "IFirstPersonSpecialItemRenderer")) {
                    Object extension = Class.forName("net.mehvahdjukaar.moonlight.api.item." + name).getMethod("get", Item.class).invoke(null, item);
                    interfaces.addProperty(name, extension == null ? "none" : extension.getClass().getName() + "@" + System.identityHashCode(extension));
                    boolean exists = extension != null;
                    if (exists != marker.get("expectedHolding").getAsBoolean()) throw new IllegalStateException("Actual extension differs: " + interfaces);
                }
                row.add("extensions", interfaces); cases.add(row);
            }
            if (age >= 72) {
                if (cases.size() != index + 1) throw new IllegalStateException("Case observation absent");
                cases.get(index).getAsJsonObject().add("callbackCounts", new Gson().toJsonTree(counts));
                index++; positioned = false;
            }
        } catch (Throwable e) { finish(e); }
    }

    private net.minecraft.server.level.ServerPlayer actor() {
        var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (actor == null) throw new IllegalStateException("Owned held-item actor absent");
        return actor;
    }
    private CompletableFuture<Void> server(Checked action) {
        return CompletableFuture.runAsync(() -> { try { authorized(); action.run(); } catch (Exception e) { throw new IllegalStateException(e); } }, mc.getSingleplayerServer());
    }
    private void requireCase(Case current) {
        var actual = mc.player.getItemInHand(current.hand);
        if (!BuiltInRegistries.ITEM.getKey(actual.getItem()).toString().equals(current.item)
                || !mc.player.getItemInHand(current.hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty()
                || mc.options.getCameraType() != current.view || mc.player.getMainArm() != HumanoidArm.RIGHT)
            throw new IllegalStateException("Native item/hand/view differs from case " + current.key());
    }
    private void beforeFrame(RenderFrameEvent.Pre event) { frame++; }
    private void afterFrame(RenderFrameEvent.Post event) {
        if (done || !positioned || pending != null || index >= plan.size() || mc.level == null || mc.player == null
                || mc.screen != null || mc.getOverlay() != null || !List.of(50, 64).contains(age)) return;
        try {
            authorized(); var current = plan.get(index); requireCase(current);
            if (Math.abs(mc.mouseHandler.xpos() - mouseX) > 0.1 || Math.abs(mc.mouseHandler.ypos() - mouseY) > 0.1
                    || mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()
                    || mc.options.keyJump.isDown() || mc.options.keyShift.isDown() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown())
                throw new IllegalStateException("Held-item review physical input observations changed");
            var directory = root.resolve("animation-review-images"); Files.createDirectories(directory);
            var file = directory.resolve(current.key() + "-" + age + ".png"); if (Files.exists(file)) return;
            var row = new JsonObject(); row.addProperty("file", file.getFileName().toString()); row.addProperty("case", current.key());
            row.addProperty("age", age); row.addProperty("frameOrdinal", frame); row.addProperty("clientGameTime", mc.level.getGameTime());
            row.addProperty("camera", mc.gameRenderer.getMainCamera().getPosition().toString());
            row.addProperty("cameraRotation", mc.gameRenderer.getMainCamera().rotation().toString());
            row.addProperty("actorYaw", mc.player.getYRot()); row.addProperty("actorPitch", mc.player.getXRot());
            row.addProperty("physicalMainArm", mc.player.getMainArm().name());
            try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(file); } images.add(row);
        } catch (Throwable e) { finish(e); }
    }

    public static void trace(String route, LivingEntity actor, ItemStack stack, PoseStack pose, Object model) {
        var self = instance;
        if (self == null || self.done || !self.positioned || self.pending != null || self.index >= self.plan.size()
                || self.age < 20 || self.age > 70 || (actor != null && actor != self.mc.player)) return;
        var current = self.plan.get(self.index);
        if (stack != null && !BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(current.item)) return;
        self.counts.merge(route, 1, Integer::sum);
        int sample = self.sampled.merge(route, 1, Integer::sum);
        if (sample > 2 || self.samples.size() >= 500) return;
        var row = new JsonObject(); row.addProperty("case", current.key()); row.addProperty("route", route);
        row.addProperty("age", self.age); row.addProperty("frameOrdinal", self.frame);
        row.addProperty("clientGameTime", self.mc.level.getGameTime());
        if (stack != null) row.addProperty("deliveredStack", stack.toString());
        if (pose != null) row.add("matrix", new Gson().toJsonTree(pose.last().pose().get(new float[16])));
        if (model instanceof HumanoidModel<?> humanoid) {
            var arm = current.hand == InteractionHand.MAIN_HAND ? humanoid.rightArm : humanoid.leftArm;
            row.addProperty("modelIdentity", System.identityHashCode(model));
            row.add("actualArmXYZRotation", new Gson().toJsonTree(new float[]{arm.x, arm.y, arm.z, arm.xRot, arm.yRot, arm.zRot}));
        }
        self.samples.add(row);
    }
    private void finish(Throwable error) {
        if (done) return; done = true; report.addProperty("completed", error == null);
        if (error != null) { report.addProperty("failure", error.toString()); if (error.getCause() != null) report.addProperty("cause", error.getCause().toString()); }
        try { Files.writeString(root.resolve("animation-review-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception e) { throw new IllegalStateException(e); }
        finally { mc.stop(); }
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }
}
