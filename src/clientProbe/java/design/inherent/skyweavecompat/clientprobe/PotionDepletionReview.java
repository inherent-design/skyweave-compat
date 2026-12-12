/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Marked diagnostic: original select/use/depletion, followed by read-only live owner observations. */
final class PotionDepletionReview {
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final java.nio.file.Path output;
    private final int floor;
    private final int holdTicks;
    private final InteractionHand useHand;
    private final JsonArray journeys = new JsonArray();
    private final HumanoidArm[] arms = {HumanoidArm.RIGHT, HumanoidArm.LEFT, HumanoidArm.RIGHT};
    private CompletableFuture<Void> pending;
    private int phase, age, ticks, index;
    private boolean done;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, priorHealth;
    private HumanoidArm priorArm;
    private CameraType priorCamera;
    private GameType priorMode;
    private JsonObject journey;
    private JsonArray samples, projectiles;
    private final java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
    private long throwNanos, releaseNanos;
    private final AABB area;
    private final java.util.Queue<JsonObject> receivedUses = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final java.util.concurrent.atomic.AtomicInteger receivedUseCount = new java.util.concurrent.atomic.AtomicInteger();
    private volatile boolean observeNativeUses;
    private final java.util.function.Consumer<net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem> nativeUseListener;

    PotionDepletionReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, java.nio.file.Path output, int holdTicks, InteractionHand useHand) {
        this.mc = mc; this.floor = floor; this.access = access; this.output = output;
        if (holdTicks < 0 || holdTicks > 200) throw new IllegalArgumentException("Potion use-hold must be 0..200 native ticks");
        this.holdTicks = holdTicks;
        this.useHand = java.util.Objects.requireNonNull(useHand);
        if (!net.neoforged.fml.ModList.get().getModContainerById("punchy")
                .map(mod -> mod.getModInfo().getVersion().toString().equals("3.2c")).orElse(false))
            throw new IllegalStateException("Potion depletion diagnostic requires reviewed Punchy 3.2c");
        area = new AABB(5, floor, -8, 16, floor + 8, 22);
        report.addProperty("scope", "Owned Survival last splash-water potion; original Minecraft.startUseItem plus controlled native use mapping, right/left/right main-arm preferences and explicitly selected interaction hand. Native custody/projectile observations and live Punchy getters; no direct playback, pose, cache, timer or clip writes. No OS-input, arbitrary potion, third-person or remote claim.");
        report.add("journeys", journeys);
        report.addProperty("declaredUseHeldTicksAfterStart", holdTicks);
        report.addProperty("interactionHand", useHand.name());
        var actorId = mc.player.getUUID();
        nativeUseListener = event -> {
            if (!observeNativeUses || !(event.getEntity() instanceof ServerPlayer player)
                    || !player.getUUID().equals(actorId) || !event.getItemStack().is(Items.SPLASH_POTION)) return;
            if (receivedUseCount.incrementAndGet() > 4) return;
            var row = new JsonObject(); row.addProperty("hand", event.getHand().name());
            row.addProperty("actor", player.getUUID().toString()); row.addProperty("cancelled", event.isCanceled());
            row.addProperty("serverGameTime", player.serverLevel().getGameTime());
            row.addProperty("stack", event.getItemStack().save(player.registryAccess()).toString());
            receivedUses.offer(row);
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, nativeUseListener);
        report.addProperty("inputBoundary", "Original use mapping remains held for declared native ticks, then releases; observe at least12 real seconds and240 native ticks after release. This adds no direct playback/reset/clock write.");
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check();
        if (++ticks > 2400) throw new IllegalStateException("Potion diagnostic exceeded bounded ticks; preserve state");
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join(); pending = null;
        }
        if (phase == 0) {
            if (mc.options.keyUse.isDown() || mc.options.keyAttack.isDown() || mc.options.keyUp.isDown())
                throw new IllegalStateException("Potion diagnostic refuses held inputs");
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot();
            priorArm = mc.options.mainHand().get(); priorCamera = mc.options.getCameraType(); priorMode = mc.gameMode.getPlayerMode();
            pending = server(() -> { emptyActor(); quietWorld(); priorHealth = actor().getHealth(); });
            report.add("emptyBefore", snapshot());
            mc.options.setCameraType(CameraType.FIRST_PERSON); phase = 1; return false;
        }
        if (phase == 1) {
            if (index == arms.length) {
                mc.options.mainHand().set(priorArm); mc.options.setCameraType(priorCamera);
                pending = server(() -> {
                    emptyActor(); quietWorld(); actor().setGameMode(priorMode);
                    actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch);
                });
                phase = 6; age = 0; return false;
            }
            journey = new JsonObject(); journeys.add(journey); samples = new JsonArray(); projectiles = new JsonArray();
            journey.addProperty("ordinal", index); journey.addProperty("physicalMainArm", arms[index].name());
            journey.addProperty("interactionHand", useHand.name());
            journey.addProperty("physicalUsedArm", (useHand == InteractionHand.MAIN_HAND ? arms[index] : arms[index].getOpposite()).name());
            journey.add("samples", samples); journey.add("nativeProjectiles", projectiles); seen.clear();
            observeNativeUses = false; receivedUses.clear(); receivedUseCount.set(0);
            mc.options.mainHand().set(arms[index]);
            pending = server(() -> {
                emptyActor(); quietWorld(); var actor = actor();
                if (!actor.serverLevel().getBlockState(new net.minecraft.core.BlockPos(10, floor, -5)).is(net.minecraft.world.level.block.Blocks.STONE))
                    throw new IllegalStateException("Potion diagnostic requires existing owned stone floor");
                actor.setGameMode(GameType.SURVIVAL); actor.getInventory().selected = 0;
                actor.connection.teleport(10.5, floor + 1, -4.5, 0, 15);
                var potion = new ItemStack(Items.SPLASH_POTION); potion.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
                actor.setItemInHand(useHand, potion); actor.inventoryMenu.broadcastChanges();
            });
            mc.player.getInventory().selected = 0;
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0));
            phase = 2; age = 0; return false;
        }
        if (phase == 2) {
            if (++age > 160) throw new IllegalStateException("Potion native equip readiness timed out");
            if (mc.gameMode.getPlayerMode() != GameType.SURVIVAL || !mc.player.getItemInHand(useHand).is(Items.SPLASH_POTION)
                    || mc.player.getItemInHand(useHand).getCount() != 1 || mc.player.getMainArm() != arms[index]) return false;
            if (!mc.player.getItemInHand(useHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty())
                throw new IllegalStateException("Potion diagnostic refuses ambiguous other-hand item");
            if (age < 65) return false;
            journey.add("beforeUse", snapshot()); capture(index + "-ready");
            mc.player.setYRot(0); mc.player.setXRot(15); mc.options.keyUse.setDown(true);
            observeNativeUses = true;
            var use = Minecraft.class.getDeclaredMethod("startUseItem"); use.setAccessible(true); use.invoke(mc);
            journey.addProperty("action", "Original Minecraft.startUseItem; exact one splash-water potion, Survival; controlled native mapping held " + holdTicks + "ticks afterstart");
            throwNanos = System.nanoTime(); releaseNanos = 0; phase = 3; age = 0; return false;
        }
        if (phase == 3) {
            age++;
            boolean held = age <= holdTicks;
            mc.options.keyUse.setDown(held);
            if (!held && releaseNanos == 0) {
                releaseNanos = System.nanoTime(); journey.addProperty("actualReleaseClientAge", age);
                journey.add("atRelease", snapshot());
            }
            if (holdTicks > 0 && age == holdTicks) {
                journey.add("heldAtEnd", snapshot()); capture(index + "-held-empty");
            }
            if (age == 1 || age % 20 == 0) samples.add(snapshot());
            pending = server(() -> {
                for (var entity : actor().serverLevel().getEntitiesOfClass(ThrownPotion.class, area)) {
                    if (entity.getOwner() != actor()) throw new IllegalStateException("Unowned potion projectile in diagnostic corridor");
                    if (seen.add(entity.getUUID())) {
                        var expected = new ItemStack(Items.SPLASH_POTION);
                        expected.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
                        if (!ItemStack.isSameItemSameComponents(entity.getItem(), expected))
                            throw new IllegalStateException("Native potion projectile changed issued water components");
                        var row = new JsonObject(); row.addProperty("uuid", entity.getUUID().toString());
                        row.addProperty("nativeType", entity.getType().toString()); row.addProperty("owner", actor().getUUID().toString());
                        row.addProperty("issuedWaterComponentsPreserved", true);
                        projectiles.add(row);
                    }
                }
                if (seen.size() > 1) throw new IllegalStateException("Single potion use created multiple observed projectiles");
            });
            if (age > holdTicks + 600) throw new IllegalStateException("Potion wall-clock observation exceeded bounded ticks");
            if (age < holdTicks + 240 || releaseNanos == 0 || System.nanoTime() - releaseNanos < 12_000_000_000L) return false;
            phase = 4; return false;
        }
        if (phase == 4) {
            if (!mc.player.getMainHandItem().isEmpty() || !mc.player.getOffhandItem().isEmpty() || mc.player.isUsingItem() || mc.options.keyUse.isDown())
                throw new IllegalStateException("Potion did not deplete/release in native client");
            if (seen.size() != 1) throw new IllegalStateException("Native potion projectile was not observed exactly once");
            observeNativeUses = false;
            var receipts = new JsonArray();
            for (var row : receivedUses) receipts.add(row);
            journey.add("nativeServerUseReceipts", receipts);
            if (receivedUseCount.get() != 1 || receipts.size() != 1
                    || !receipts.get(0).getAsJsonObject().get("hand").getAsString().equals(useHand.name())
                    || receipts.get(0).getAsJsonObject().get("cancelled").getAsBoolean())
                throw new IllegalStateException("Original server use-hand receipt differs; no invented offhand delivery");
            journey.add("emptyAfter", snapshot());
            journey.addProperty("observedClientTicksAfterUse", age);
            journey.addProperty("elapsedSecondsAfterUse", (System.nanoTime() - throwNanos) / 1.0e9);
            journey.addProperty("elapsedSecondsAfterRelease", (System.nanoTime() - releaseNanos) / 1.0e9);
            capture(index + "-empty");
            pending = server(() -> {
                emptyActor(); quietWorld();
                if (actor().getHealth() != priorHealth) throw new IllegalStateException("Potion diagnostic changed actor health");
                var row = new JsonObject(); row.addProperty("inventoryAndCursorEmpty", true); row.addProperty("projectiles", 0);
                row.addProperty("drops", 0); row.addProperty("healthUnchanged", true); journey.add("nativeReset", row);
            });
            phase = 5; return false;
        }
        if (phase == 5) { index++; phase = 1; return false; }
        if (phase == 6) {
            if (++age < 10 || mc.gameMode.getPlayerMode() != priorMode || mc.options.mainHand().get() != priorArm) return false;
            if (!mc.player.getMainHandItem().isEmpty() || !mc.player.getOffhandItem().isEmpty())
                throw new IllegalStateException("Potion diagnostic client custody did not restore");
            report.addProperty("status", "observed_native_depletion_and_restoration");
            report.addProperty("interpretation", "Review actual clip/handler/equip samples and ready/empty frames for the reported persistent posture; transport/custody success alone is not visual acceptance or a cause.");
            done = true; return true;
        }
        throw new IllegalStateException("Unknown potion diagnostic phase");
    }

    void releaseInputs() { mc.options.keyUse.setDown(false); observeNativeUses = false; net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(nativeUseListener); }

    private JsonObject snapshot() throws Exception {
        var row = new JsonObject(); row.addProperty("clientGameTime", mc.level.getGameTime());
        row.addProperty("stack", mc.player.getItemInHand(useHand).toString()); row.addProperty("usingItem", mc.player.isUsingItem());
        row.addProperty("interactionHand", useHand.name());
        row.addProperty("mainStack", mc.player.getMainHandItem().toString()); row.addProperty("offStack", mc.player.getOffhandItem().toString());
        row.addProperty("useMapping", mc.options.keyUse.isDown()); row.addProperty("mainArm", mc.player.getMainArm().name());
        var equip = Class.forName("punchy.client.state.HandEquipStateMachine");
        row.addProperty("equipInProgress", (Boolean) equip.getMethod("isEquipInProgress").invoke(null));
        row.addProperty("equipType", String.valueOf(equip.getMethod("getActiveType").invoke(null)));
        Object instance = field(equip, null, "instance");
        if (instance != null) {
            row.addProperty("equipPhase", String.valueOf(field(equip, instance, "phase")));
            row.addProperty("renderedMain", String.valueOf(field(equip, instance, "renderedMain")));
            row.addProperty("pendingMain", String.valueOf(field(equip, instance, "pendingMain")));
            row.addProperty("renderedOff", String.valueOf(field(equip, instance, "renderedOff")));
            row.addProperty("pendingOff", String.valueOf(field(equip, instance, "pendingOff")));
            row.addProperty("pausedByUseClip", (Boolean) field(equip, instance, "pausedByUseClip"));
        }
        var manager = Class.forName("punchy.client.animation.PunchyAnimationManager");
        row.add("mainPose", handler(manager.getField("POSE_HANDLER").get(null)));
        row.addProperty("nativeActiveSourceArm", String.valueOf(field(manager, null, "activeSourceArm")));
        row.addProperty("nativeOffhandHiddenIfEmpty", (Boolean) manager.getMethod("isOffhandHiddenIfEmptyActive").invoke(null));
        var items = Class.forName("punchy.client.animation.ItemAnimationManager");
        var handlers = new JsonObject(); row.add("itemHandlers", handlers);
        for (var entry : ((Map<?, ?>) field(items, null, "HANDLERS")).entrySet())
            handlers.add(String.valueOf(entry.getKey()), handler(entry.getValue()));
        row.addProperty("itemActiveTypes", String.valueOf(field(items, null, "ACTIVE_TYPES")));
        return row;
    }

    private JsonObject handler(Object handler) throws Exception {
        var row = new JsonObject(); var type = handler.getClass();
        var clip = type.getMethod("getCurrentClip").invoke(handler);
        row.addProperty("playing", (Boolean) type.getMethod("isPlaying").invoke(handler));
        row.addProperty("time", (Float) type.getMethod("getCurrentTime").invoke(handler));
        var poseType = Class.forName("punchy.client.animation.PoseHandler");
        row.addProperty("activeArm", String.valueOf(field(poseType, handler, "activeArm")));
        row.addProperty("clipArm", String.valueOf(field(poseType, handler, "clipArm")));
        if (clip == null) { row.addProperty("clip", "none"); return row; }
        row.addProperty("clip", (String) clip.getClass().getMethod("getName").invoke(clip));
        row.addProperty("length", (Float) clip.getClass().getMethod("getLength").invoke(clip));
        row.addProperty("loop", (Boolean) clip.getClass().getMethod("isLoop").invoke(clip));
        row.addProperty("holdOnLastFrame", (Boolean) clip.getClass().getMethod("isHoldOnLastFrame").invoke(clip));
        return row;
    }

    private static Object field(Class<?> type, Object target, String key) throws Exception {
        Field f = type.getDeclaredField(key); f.setAccessible(true); return f.get(target);
    }
    private ServerPlayer actor() {
        var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (actor == null || !actor.isAlive()) throw new IllegalStateException("Missing living owned potion actor");
        return actor;
    }
    private void emptyActor() {
        var p = actor();
        if (p.containerMenu != p.inventoryMenu || !p.containerMenu.getCarried().isEmpty())
            throw new IllegalStateException("Potion diagnostic refuses menu/cursor custody");
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (!p.getInventory().getItem(i).isEmpty()) throw new IllegalStateException("Potion diagnostic requires exact empty inventory");
    }
    private void quietWorld() {
        var world = actor().serverLevel();
        if (!world.getEntitiesOfClass(ItemEntity.class, area).isEmpty()
                || !world.getEntitiesOfClass(ThrownPotion.class, area).isEmpty())
            throw new IllegalStateException("Potion diagnostic corridor contains items/projectiles");
    }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access action) {
        return CompletableFuture.runAsync(() -> {
            try { access.check(); action.check(); } catch (Exception e) { throw new IllegalStateException(e); }
        }, mc.getSingleplayerServer());
    }
    private void capture(String name) throws Exception {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = image.getWidth(), h = image.getHeight();
            if (w < 1 || h < 1 || w > 4096 || h > 4096) throw new IllegalStateException("Potion frame exceeds bound");
            var raw = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int c = image.getPixelRGBA(x, y); raw.setRGB(x, y, (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255));
            }
            var small = new java.awt.image.BufferedImage(640, Math.max(1, h * 640 / w), java.awt.image.BufferedImage.TYPE_INT_RGB);
            var g = small.createGraphics(); try { g.drawImage(raw, 0, 0, small.getWidth(), small.getHeight(), null); } finally { g.dispose(); }
            var bytes = new java.io.ByteArrayOutputStream();
            if (!javax.imageio.ImageIO.write(small, "jpg", bytes) || bytes.size() > 256 * 1024)
                throw new IllegalStateException("Potion compact capture exceeds bound");
            var path = output.resolve("potion-depletion-" + name + ".jpg");
            java.nio.file.Files.write(path, bytes.toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW);
            var frame = new JsonObject(); frame.addProperty("file", path.getFileName().toString()); frame.addProperty("clientGameTime", mc.level.getGameTime());
            journey.add(name.endsWith("ready") ? "readyFrame" : name.endsWith("held-empty") ? "heldEmptyFrame" : "emptyFrame", frame);
        }
    }
}
