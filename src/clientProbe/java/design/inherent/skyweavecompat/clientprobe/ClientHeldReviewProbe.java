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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

/** Startup-epoch holding comparison; witnesses never change a provider pose or draw. */
public final class ClientHeldReviewProbe {
    private record Case(String item, InteractionHand hand, CameraType view, boolean afterReload) {
        Case(String item, InteractionHand hand, CameraType view) { this(item, hand, view, false); }
        String key() { return (afterReload ? "reload-" : "") + item.substring(item.indexOf(':') + 1) + "-" + hand.name() + "-" + view.name(); }
    }
    private static ClientHeldReviewProbe instance;
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = mc.gameDirectory.toPath();
    private final JsonObject marker, report = new JsonObject();
    private final JsonArray cases = new JsonArray(), images = new JsonArray(), samples = new JsonArray();
    private final JsonArray lifecycle = new JsonArray(), attachmentDraws = new JsonArray();
    private final JsonArray placements = new JsonArray(), placementImages = new JsonArray();
    private final List<Case> plan = new ArrayList<>();
    private final List<Case> placementPlan = new ArrayList<>();
    private final boolean qualification, placement;
    private final HumanoidArm mainArm;
    private final Map<String, Integer> counts = new TreeMap<>(), sampled = new HashMap<>();
    private CompletableFuture<Void> pending;
    private boolean opened, setup, positioned, done, reloaded, crouchRequested;
    private int ticks, ready, index, age, frame, floor;
    private int placementIndex, placementAge;
    private boolean placementPositioned;
    private JsonObject placementRow;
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
            qualification = marker.has("lifecycle") && marker.get("lifecycle").getAsBoolean();
            placement = marker.has("placement") && marker.get("placement").getAsBoolean();
            if (placement && !qualification) throw new IllegalStateException("Placement requires the selected B component");
            mainArm = marker.has("physicalMainArm") ? HumanoidArm.valueOf(marker.get("physicalMainArm").getAsString()) : HumanoidArm.RIGHT;
            if (qualification && (!marker.get("expectedHolding").getAsBoolean() || !marker.get("expectedGrip").getAsBoolean()))
                throw new IllegalStateException("Selected B qualification requires native holding and managed grip");
            for (String id : List.of("minecraft:lantern", "minecraft:soul_lantern", "minecraft:torch"))
                for (var hand : InteractionHand.values())
                    for (var view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_FRONT))
                        plan.add(new Case(id, hand, view));
            if (qualification) for (String id : List.of("minecraft:lantern", "minecraft:soul_lantern", "minecraft:torch"))
                for (var hand : InteractionHand.values())
                    for (var view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_FRONT))
                        plan.add(new Case(id, hand, view, true));
            if (placement) for (String id : List.of("minecraft:lantern", "minecraft:soul_lantern", "minecraft:torch"))
                for (var hand : InteractionHand.values()) placementPlan.add(new Case(id, hand, CameraType.FIRST_PERSON));
            report.add("marker", marker.deepCopy()); report.add("cases", cases);
            report.add("images", images); report.add("callbackSamples", samples);
            report.add("lifecycle", lifecycle); report.add("attachmentDraws", attachmentDraws);
            report.add("placements", placements); report.add("placementImages", placementImages);
            if (placement) report.addProperty("placementScope", "Six original Survival placements and Adventure refusals using native startUseItem and unmodified actual hitResult; owned integrated server, floor support only. Native gamemode/item/station setup and removal of each fixture block between positive and refusal are explicit controls, not mining, wall/hanging placement, OS input, TCP or complete gameplay acceptance.");
            report.addProperty("scope", "Creative stationary holding preference preview. Server supplies items/position; no use/placement, OS-input, paid custody, exact handle fit, continuous motion, lifecycle, shaders, remote, replay or cost acceptance. Callback counts name their actual Java boundaries, not GPU draws or pixels. Physical main arm RIGHT only; logical main/offhand both sampled. Native chat hidden/toasts cleared for framing only.");
            if (qualification) report.addProperty("scope", "Selected B native component collection: configured physical main arm " + mainArm + ", logical both hands/views, creative withdrawal/re-equip, native key-mapping crouch and resource reload. Attachment records observe actual hand-translation and quad-emitter inputs, not a reconstructed ModelPart rotation or proof of exact visible palm contact/GPU pixels. " + (placement ? "Optional original floor-placement/refusal component; no arbitrary component custody, " : "No use/placement/paid custody, ") + "full equip timeline, disconnect/rejoin, shaderON, remote, replay or cost acceptance. Native chat hidden/toasts cleared only for framing.");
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
            if (++ticks > (placement ? 5000 : 4000)) throw new IllegalStateException("Held-item review tick bound exceeded");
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
            if (reloaded && !report.has("afterReloadProfile")) {
                report.add("afterReloadProfile", ClientFixtureProfile.capture());
                report.add("afterReloadResources", resourceWinners());
                var row = new JsonObject(); row.addProperty("boundary", "native reload future completed");
                row.addProperty("clientGameTime", mc.level.getGameTime()); lifecycle.add(row);
            }
            if (!setup) {
                setup = true; floor = mc.player.blockPosition().getY() - 1;
                var profile = ClientFixtureProfile.capture(); report.add("profile", profile);
                if (profile.get("shaderActive").getAsBoolean()) throw new IllegalStateException("Holding review requires shader OFF");
                if (mc.player.getMainArm() != mainArm) throw new IllegalStateException("Native main arm differs from configured " + mainArm);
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
                report.add("winningResources", resourceWinners());
                Object fwaOption = Class.forName("fr.madu59.fwa.config.SettingsManager").getField("MOD_TOGGLE").get(null);
                boolean fwaEnabled = (boolean) fwaOption.getClass().getMethod("getValue").invoke(fwaOption);
                report.addProperty("nativeFwaEnabled", fwaEnabled);
                if (fwaEnabled) throw new IllegalStateException("Held-only component requires native FWA toggle OFF");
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
            if (index == plan.size()) {
                if (placement && placementIndex < placementPlan.size()) { placementTick(); return; }
                finish(null); return;
            }
            var current = plan.get(index);
            if (qualification && current.afterReload && !reloaded) {
                reloaded = true; pending = mc.reloadResourcePacks();
                var row = new JsonObject(); row.addProperty("boundary", "native reload requested");
                row.addProperty("clientGameTime", mc.level.getGameTime()); lifecycle.add(row); return;
            }
            if (!positioned) {
                positioned = true; age = 0; counts.clear(); sampled.clear();
                mc.options.setCameraType(current.view); mc.player.setYRot(0); mc.player.setXRot(10);
                crouchRequested = false; mc.options.keyShift.setDown(false);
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
            if (qualification && !current.afterReload) {
                if (age == 55 || age == 90) {
                    boolean remove = age == 55;
                    pending = server(() -> {
                        actor().setItemInHand(current.hand, remove ? ItemStack.EMPTY : new ItemStack(
                                BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(current.item)).orElseThrow()));
                        actor().inventoryMenu.broadcastChanges();
                    });
                }
                if (age == 80) {
                    if (!mc.player.getMainHandItem().isEmpty() || !mc.player.getOffhandItem().isEmpty())
                        throw new IllegalStateException("Native withdrawal not synchronized");
                    var row = state("withdrawn"); lifecycle.add(row);
                }
                if (age == 120) { requireCase(current); lifecycle.add(state("re-equipped")); }
                if (age == 145 || age == 178) {
                    crouchRequested = age == 145; mc.options.keyShift.setDown(crouchRequested);
                }
                if (age == 165 || age == 195) {
                    if (mc.player.isCrouching() != crouchRequested) throw new IllegalStateException("Native crouch state not reached");
                    lifecycle.add(state(crouchRequested ? "native crouched" : "native standing"));
                }
            }
            int end = qualification ? (current.afterReload ? 52 : 200) : 72;
            if (age >= end) {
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
    private BlockPos placementGround() { return new BlockPos(0, floor, 2); }
    private void placementTick() throws Exception {
        var current = placementPlan.get(placementIndex); var ground = placementGround();
        if (!placementPositioned) {
            placementPositioned = true; placementAge = 0;
            mc.options.setCameraType(CameraType.FIRST_PERSON); mc.options.keyShift.setDown(false); crouchRequested = false;
            mc.player.setYRot(0); mc.player.setXRot((float) Math.toDegrees(Math.atan2(1.62, 2.0)));
            mouseX = mc.mouseHandler.xpos(); mouseY = mc.mouseHandler.ypos();
            placementRow = new JsonObject(); placementRow.addProperty("item", current.item);
            placementRow.addProperty("hand", current.hand.name()); placementRow.addProperty("physicalMainArm", mainArm.name());
            placementRow.addProperty("ground", ground.toShortString());
            pending = server(() -> {
                var actor = actor(); var world = actor.serverLevel();
                world.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
                world.setBlockAndUpdate(ground.above(), Blocks.AIR.defaultBlockState());
                world.setBlockAndUpdate(ground.above(2), Blocks.AIR.defaultBlockState());
                actor.setGameMode(GameType.SURVIVAL); actor.teleportTo(0.5, floor + 1, 0.5);
                actor.getInventory().clearContent(); actor.setYRot(0); actor.setXRot((float) Math.toDegrees(Math.atan2(1.62, 2.0)));
                actor.setItemInHand(current.hand, new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(current.item)).orElseThrow(), 2));
                actor.inventoryMenu.broadcastChanges();
            });
            return;
        }
        placementAge++;
        if (placementAge == 20 || placementAge == 60) {
            requirePlacementInput(current, placementAge == 20 ? GameType.SURVIVAL : GameType.ADVENTURE,
                    placementAge == 20 ? 2 : 1);
            if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                    || !hit.getBlockPos().equals(ground) || hit.getDirection() != Direction.UP)
                throw new IllegalStateException("Original placement ray missed floor support: " + mc.hitResult);
            var row = new JsonObject(); row.addProperty("nativeHitBlock", hit.getBlockPos().toShortString());
            row.addProperty("nativeHitFace", hit.getDirection().name()); row.addProperty("nativeHitPoint", hit.getLocation().toString());
            row.addProperty("clientGameTime", mc.level.getGameTime()); row.addProperty("route", "native startUseItem; actual hitResult unchanged");
            row.addProperty("clientGameMode", mc.gameMode.getPlayerMode().name());
            var method = Minecraft.class.getDeclaredMethod("startUseItem"); method.setAccessible(true); method.invoke(mc);
            placementRow.add(placementAge == 20 ? "survivalUse" : "adventureUse", row);
        }
        if (placementAge == 40 || placementAge == 80) {
            boolean accepted = placementAge == 40; var row = placementRow;
            pending = server(() -> {
                var actor = actor(); var world = actor.serverLevel(); var actual = world.getBlockState(ground.above());
                var observation = new JsonObject();
                observation.addProperty("serverGameTime", world.getGameTime());
                observation.addProperty("serverGameMode", actor.gameMode.getGameModeForPlayer().name());
                observation.addProperty("serverMayBuild", actor.getAbilities().mayBuild);
                observation.addProperty("hasCanPlaceOnComponent", actor.getItemInHand(current.hand)
                        .has(net.minecraft.core.component.DataComponents.CAN_PLACE_ON));
                observation.addProperty("placedBlock", BuiltInRegistries.BLOCK.getKey(actual.getBlock()).toString());
                observation.addProperty("heldStack", actor.getItemInHand(current.hand).toString());
                observation.addProperty("heldCount", actor.getItemInHand(current.hand).getCount());
                observation.addProperty("otherHandEmpty", actor.getItemInHand(current.hand == InteractionHand.MAIN_HAND
                        ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty());
                row.add(accepted ? "survivalServer" : "adventureServer", observation);
                boolean correctBlock = accepted ? BuiltInRegistries.BLOCK.getKey(actual.getBlock()).toString().equals(current.item) : actual.isAir();
                if (!correctBlock || actor.getItemInHand(current.hand).getCount() != 1
                        || !BuiltInRegistries.ITEM.getKey(actor.getItemInHand(current.hand).getItem()).toString().equals(current.item)
                        || !observation.get("otherHandEmpty").getAsBoolean()
                        || actor.gameMode.getGameModeForPlayer() != (accepted ? GameType.SURVIVAL : GameType.ADVENTURE)
                        || !accepted && (actor.getAbilities().mayBuild || observation.get("hasCanPlaceOnComponent").getAsBoolean()))
                    throw new IllegalStateException("Native placement/custody outcome differs: " + observation);
                if (accepted) {
                    row.addProperty("fixtureResetBeforeRefusal", "Remove only this fixture's placed block; original mining not tested");
                    world.setBlockAndUpdate(ground.above(), Blocks.AIR.defaultBlockState());
                    actor.setGameMode(GameType.ADVENTURE); actor.inventoryMenu.broadcastChanges();
                } else placements.add(row);
            });
            if (!accepted) { placementIndex++; placementPositioned = false; }
        }
    }
    private void requirePlacementInput(Case current, GameType mode, int count) {
        requireCase(current);
        if (mc.gameMode.getPlayerMode() != mode || mc.player.getItemInHand(current.hand).getCount() != count)
            throw new IllegalStateException("Native placement gamemode/stack not synchronized");
        requirePhysicalInputs(false, "placement " + current.key(), placementAge);
    }
    private void requirePhysicalInputs(boolean expectedShift, String boundary, int actualAge) {
        var row = new JsonObject();
        row.addProperty("boundary", boundary); row.addProperty("age", actualAge); row.addProperty("frameOrdinal", frame);
        row.addProperty("expectedMouseX", mouseX); row.addProperty("expectedMouseY", mouseY);
        row.addProperty("actualMouseX", mc.mouseHandler.xpos()); row.addProperty("actualMouseY", mc.mouseHandler.ypos());
        row.addProperty("expectedShift", expectedShift);
        row.addProperty("up", mc.options.keyUp.isDown()); row.addProperty("down", mc.options.keyDown.isDown());
        row.addProperty("left", mc.options.keyLeft.isDown()); row.addProperty("right", mc.options.keyRight.isDown());
        row.addProperty("jump", mc.options.keyJump.isDown()); row.addProperty("shift", mc.options.keyShift.isDown());
        row.addProperty("attack", mc.options.keyAttack.isDown()); row.addProperty("use", mc.options.keyUse.isDown());
        row.addProperty("actorYaw", mc.player.getYRot()); row.addProperty("actorPitch", mc.player.getXRot());
        var changed = new JsonArray();
        if (Math.abs(row.get("actualMouseX").getAsDouble() - mouseX) > 0.1) changed.add("mouseX");
        if (Math.abs(row.get("actualMouseY").getAsDouble() - mouseY) > 0.1) changed.add("mouseY");
        for (String key : List.of("up", "down", "left", "right", "jump", "attack", "use"))
            if (row.get(key).getAsBoolean()) changed.add(key);
        if (row.get("shift").getAsBoolean() != expectedShift) changed.add("shift");
        if (!changed.isEmpty()) {
            row.add("changedFields", changed);
            row.addProperty("nativeWindowFocused", org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),
                    org.lwjgl.glfw.GLFW.GLFW_FOCUSED) == org.lwjgl.glfw.GLFW.GLFW_TRUE);
            row.addProperty("framebufferWidth", mc.getWindow().getWidth());
            row.addProperty("framebufferHeight", mc.getWindow().getHeight());
            report.add("inputGuardFailure", row);
            throw new IllegalStateException("Held-item review physical input observations changed: " + row);
        }
    }
    private void placementFrame() throws Exception {
        if (!placementPositioned || pending != null || placementIndex >= placementPlan.size()
                || placementAge < 35 || placementAge > 38) return;
        var current = placementPlan.get(placementIndex);
        var directory = root.resolve("animation-review-images"); Files.createDirectories(directory);
        var file = directory.resolve("placement-" + current.item.substring(current.item.indexOf(':') + 1) + "-" + current.hand.name() + ".png");
        if (Files.exists(file)) return;
        authorized(); requirePlacementInput(current, GameType.SURVIVAL, 1);
        var row = new JsonObject(); row.addProperty("file", file.getFileName().toString()); row.addProperty("item", current.item);
        row.addProperty("hand", current.hand.name()); row.addProperty("actualAge", placementAge);
        row.addProperty("frameOrdinal", frame); row.addProperty("clientGameTime", mc.level.getGameTime());
        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(file); }
        placementImages.add(row);
    }
    private CompletableFuture<Void> server(Checked action) {
        return CompletableFuture.runAsync(() -> { try { authorized(); action.run(); } catch (Exception e) { throw new IllegalStateException(e); } }, mc.getSingleplayerServer());
    }
    private void requireCase(Case current) {
        var actual = mc.player.getItemInHand(current.hand);
        if (!BuiltInRegistries.ITEM.getKey(actual.getItem()).toString().equals(current.item)
                || !mc.player.getItemInHand(current.hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty()
                || mc.options.getCameraType() != current.view || mc.player.getMainArm() != mainArm)
            throw new IllegalStateException("Native item/hand/view differs from case " + current.key());
    }
    private void beforeFrame(RenderFrameEvent.Pre event) { frame++; }
    private void afterFrame(RenderFrameEvent.Post event) {
        if (!done && placement && index == plan.size() && mc.level != null && mc.player != null
                && mc.screen == null && mc.getOverlay() == null) {
            try { placementFrame(); } catch (Throwable error) { finish(error); }
            return;
        }
        if (done || !positioned || pending != null || index >= plan.size() || mc.level == null || mc.player == null
                || mc.screen != null || mc.getOverlay() != null) return;
        try {
            authorized(); var current = plan.get(index);
            var targets = qualification ? (current.afterReload ? List.of(40) : List.of(45, 80, 125, 165, 195)) : List.of(50, 64);
            var directory = root.resolve("animation-review-images");
            int captureAge = -1;
            for (int target : targets) {
                if (age >= target && age <= target + (qualification ? 3 : 0)
                        && !Files.exists(directory.resolve(current.key() + "-" + target + ".png"))) {
                    captureAge = target; break;
                }
            }
            if (captureAge < 0) return;
            if (!qualification || captureAge != 80) requireCase(current);
            requirePhysicalInputs(crouchRequested, current.key(), age);
            Files.createDirectories(directory);
            var file = directory.resolve(current.key() + "-" + captureAge + ".png");
            var row = new JsonObject(); row.addProperty("file", file.getFileName().toString()); row.addProperty("case", current.key());
            row.addProperty("scheduledAge", captureAge);
            row.addProperty("age", age); row.addProperty("frameOrdinal", frame); row.addProperty("clientGameTime", mc.level.getGameTime());
            row.addProperty("camera", mc.gameRenderer.getMainCamera().getPosition().toString());
            row.addProperty("cameraRotation", mc.gameRenderer.getMainCamera().rotation().toString());
            row.addProperty("actorYaw", mc.player.getYRot()); row.addProperty("actorPitch", mc.player.getXRot());
            row.addProperty("physicalMainArm", mc.player.getMainArm().name());
            row.addProperty("phase", phase()); row.addProperty("crouching", mc.player.isCrouching());
            try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(file); } images.add(row);
        } catch (Throwable e) { finish(e); }
    }

    public static void trace(String route, LivingEntity actor, ItemStack stack, PoseStack pose, Object model) {
        var self = instance;
        if (self == null || self.done || !self.positioned || self.pending != null || self.index >= self.plan.size()
                || self.age < 20 || (!self.qualification && self.age > 70) || (actor != null && actor != self.mc.player)) return;
        var current = self.plan.get(self.index);
        if (stack != null && !BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(current.item)) return;
        if (self.qualification) route = self.phase() + " | " + route;
        self.counts.merge(route, 1, Integer::sum);
        int sample = self.sampled.merge(route, 1, Integer::sum);
        if (self.samples.size() >= 500) { self.report.addProperty("callbackSamplesTruncated", true); return; }
        if (sample > 2) return;
        var row = new JsonObject(); row.addProperty("case", current.key()); row.addProperty("route", route);
        row.addProperty("age", self.age); row.addProperty("frameOrdinal", self.frame);
        row.addProperty("clientGameTime", self.mc.level.getGameTime());
        if (stack != null) row.addProperty("deliveredStack", stack.toString());
        if (pose != null) row.add("matrix", new Gson().toJsonTree(pose.last().pose().get(new float[16])));
        if (model instanceof HumanoidModel<?> humanoid) {
            var physical = current.hand == InteractionHand.MAIN_HAND ? self.mainArm : self.mainArm.getOpposite();
            var arm = physical == HumanoidArm.RIGHT ? humanoid.rightArm : humanoid.leftArm;
            row.addProperty("modelIdentity", System.identityHashCode(model));
            row.add("actualArmXYZRotation", new Gson().toJsonTree(new float[]{arm.x, arm.y, arm.z, arm.xRot, arm.yRot, arm.zRot}));
        }
        self.samples.add(row);
    }
    private String phase() {
        if (!qualification) return "preview";
        if (plan.get(index).afterReload) return "post-reload";
        if (age < 55) return "initial-held";
        if (age < 75) return "withdrawal-blend";
        if (age < 90) return "withdrawn";
        if (age < 145) return "re-equipped";
        return age < 178 ? "crouching" : "standing-again";
    }
    private JsonObject resourceWinners() {
        var resources = new JsonObject();
        for (String id : List.of("minecraft:items/lantern.json", "minecraft:items/soul_lantern.json",
                "skyweave_compat:animation/lantern_grip.json", "minecraft:punchy/compat/skyweave_lantern_grip.json",
                "minecraft:models/block/lantern.json", "minecraft:models/block/soul_lantern.json"))
            resources.addProperty(id, mc.getResourceManager().getResource(ResourceLocation.parse(id))
                    .map(net.minecraft.server.packs.resources.Resource::sourcePackId).orElse("absent"));
        return resources;
    }
    private JsonObject state(String boundary) {
        var row = new JsonObject(); row.addProperty("case", plan.get(index).key()); row.addProperty("boundary", boundary);
        row.addProperty("age", age); row.addProperty("clientGameTime", mc.level.getGameTime());
        row.addProperty("main", mc.player.getMainHandItem().toString()); row.addProperty("off", mc.player.getOffhandItem().toString());
        row.addProperty("physicalMainArm", mc.player.getMainArm().name()); row.addProperty("crouching", mc.player.isCrouching());
        return row;
    }
    static JsonObject attachmentHeader(LivingEntity actor, ItemStack stack, HumanoidArm arm) {
        var s = instance;
        if (s == null || !s.qualification || s.done || !s.positioned || s.pending != null || s.index >= s.plan.size()
                || s.mc.player != actor || s.plan.get(s.index).view != CameraType.THIRD_PERSON_FRONT
                || !BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(s.plan.get(s.index).item)) return null;
        if (!(s.plan.get(s.index).afterReload ? s.age >= 38 && s.age <= 44
                : s.age >= 40 && s.age <= 46 || s.age >= 120 && s.age <= 126 || s.age >= 162 && s.age <= 168)) return null;
        String key = "attachment:" + s.phase();
        if (s.sampled.merge(key, 1, Integer::sum) > 2) return null;
        var row = s.state("actual native attachment"); row.addProperty("phase", s.phase()); row.addProperty("frameOrdinal", s.frame);
        row.addProperty("nativeArmArgument", arm.name());
        var expected = s.plan.get(s.index).hand == InteractionHand.MAIN_HAND ? s.mainArm : s.mainArm.getOpposite();
        row.addProperty("nativeArmMatchesDeliveredHand", arm == expected); return row;
    }
    static int meshFrame(LivingEntity actor) {
        var s = instance;
        if (s == null || !s.qualification || s.done || !s.positioned || s.pending != null || s.index >= s.plan.size()
                || s.mc.player != actor || s.plan.get(s.index).view != CameraType.THIRD_PERSON_FRONT) return -1;
        if (!(s.plan.get(s.index).afterReload ? s.age >= 38 && s.age <= 44
                : s.age >= 40 && s.age <= 46 || s.age >= 120 && s.age <= 126 || s.age >= 162 && s.age <= 168)) return -1;
        if (s.sampled.getOrDefault("attachment:" + s.phase(), 0) >= 2) return -1;
        return s.frame;
    }
    static void attachmentCompleted(JsonObject row) {
        if (instance != null && !instance.done && instance.attachmentDraws.size() < 1000) instance.attachmentDraws.add(row);
    }
    private void finish(Throwable error) {
        if (done) return; done = true; report.addProperty("completed", error == null);
        if (qualification) {
            report.addProperty("expectedImageCount", 72);
            report.addProperty("allScheduledImagesCaptured", images.size() == 72);
        }
        if (placement) {
            report.addProperty("placementExpectedCount", placementPlan.size());
            report.addProperty("allPlacementImagesCaptured", placementImages.size() == placementPlan.size());
        }
        if (error != null) { report.addProperty("failure", error.toString()); if (error.getCause() != null) report.addProperty("cause", error.getCause().toString()); }
        try { Files.writeString(root.resolve("animation-review-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception e) { throw new IllegalStateException(e); }
        finally { if (qualification) mc.options.keyShift.setDown(false); mc.stop(); }
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }
}
