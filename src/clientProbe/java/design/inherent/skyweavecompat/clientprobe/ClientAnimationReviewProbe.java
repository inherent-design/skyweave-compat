/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Marked disposable comparison scene, not an animation repair or gameplay qualification. */
final class ClientAnimationReviewProbe {
    private record Subject(String name, String block, int x, int z, String action) { }
    private static final List<Subject> SUBJECTS = List.of(
            new Subject("eye-insertion", "minecraft:end_portal_frame", 0, 0, "eye"),
            new Subject("oak-door", "minecraft:oak_door", 5, 0, "use"),
            new Subject("copycat-door", "copycats:copycat_door", 10, 0, "none"),
            new Subject("copycat-sliding-door", "copycats:copycat_sliding_door", 15, 0, "none"),
            new Subject("tavern-barrel", "kaleidoscope_tavern:barrel", 20, 0, "none"),
            new Subject("bar-cabinet", "kaleidoscope_tavern:bar_cabinet", 25, 0, "none"),
            new Subject("cellar-cabinet", "kaleidoscope_tavern:cellar_cabinet", 30, 0, "none"),
            new Subject("cookery-table", "kaleidoscope_cookery:table_oak", 0, 9, "none"),
            new Subject("cookery-chair", "kaleidoscope_cookery:chair_oak", 5, 9, "none"),
            new Subject("chopping-board", "kaleidoscope_cookery:chopping_board", 10, 9, "none"),
            new Subject("stockpot", "kaleidoscope_cookery:stockpot", 15, 9, "none"),
            new Subject("red-lantern", "kaleidoscope_cookery:red_lantern", 20, 9, "none"),
            new Subject("jukebox", "minecraft:jukebox", 25, 9, "disc"),
            new Subject("potion-cauldron", "minecraft:cauldron", 30, 9, "potion"),
            new Subject("portal-activation", "minecraft:end_portal_frame", 0, 18, "eye"));
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = mc.gameDirectory.toPath();
    private final JsonObject marker;
    private final JsonObject report = new JsonObject();
    private final JsonArray images = new JsonArray();
    private final JsonArray actions = new JsonArray();
    private final JsonArray subjects = new JsonArray();
    private CompletableFuture<Void> pending;
    private boolean opened, setup, done, positioned, acted;
    private int ticks, readyTicks, floor, index, age;
    private float yaw, pitch;

    ClientAnimationReviewProbe() {
        try {
            Path file = root.resolve("animation-review.json");
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 16384)
                throw new IllegalStateException("Missing bounded disposable animation-review marker");
            marker = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (!"skyweave-animation-review".equals(marker.get("owner").getAsString())
                    || !List.of("A", "B", "C").contains(marker.get("epoch").getAsString()))
                throw new IllegalStateException("Wrong animation-review owner or epoch");
            report.add("marker", marker.deepCopy());
            report.add("images", images); report.add("actions", actions); report.add("subjects", subjects);
            report.addProperty("scope", "Native rendered preference previews. Furniture rows without actions are static baselines, not interaction or animation acceptance. Native startUseItem with the actual camera ray is not OS mouse delivery; creative setup does not qualify item consumption. No full lifecycle, fitting, cost, shader, remote or replay claim.");
            NeoForge.EVENT_BUS.addListener(this::tick);
            NeoForge.EVENT_BUS.addListener(this::frame);
        } catch (Exception error) { throw new IllegalStateException(error); }
    }

    private void authorized() throws Exception {
        Path file = root.resolve("animation-review-lease.json");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 8192)
            throw new IllegalStateException("Missing review automation lease");
        var lease = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        if (!marker.get("runId").getAsString().equals(lease.get("runId").getAsString())
                || lease.get("expiresEpochMillis").getAsLong() < System.currentTimeMillis())
            throw new IllegalStateException("Review automation lease expired or changed");
    }

    private BlockPos position(Subject subject) { return new BlockPos(subject.x, floor + 1, subject.z); }
    private BlockPos target(Subject subject) { return subject.name.equals("portal-activation") ? position(subject).offset(0, 0, -2) : position(subject); }

    private void tick(ClientTickEvent.Post event) {
        if (done) return;
        try {
            authorized();
            if (++ticks > 3600) throw new IllegalStateException("Comparison tick bound exceeded");
            if (!opened && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                opened = true;
                mc.tell(() -> mc.createWorldOpenFlows().createFreshLevel("animation-review-flat",
                        new LevelSettings("Animation comparison", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(1527L, false, false),
                        access -> access.registryOrThrow(Registries.WORLD_PRESET)
                                .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen));
                return;
            }
            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null
                    || mc.screen != null || mc.getOverlay() != null || ++readyTicks < 60) return;
            if (!setup) {
                setup = true; floor = mc.player.blockPosition().getY() - 1;
                report.add("profile", ClientFixtureProfile.capture());
                inspectSettings();
                mc.options.hideGui = true; mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.bobView().set(false); mc.options.fov().set(70);
                pending = onServer(this::place);
                return;
            }
            if (pending != null) { if (!pending.isDone()) return; pending.join(); pending = null; age = 0; }
            if (index >= SUBJECTS.size()) { finish(null); return; }
            var subject = SUBJECTS.get(index);
            if (!positioned) {
                positioned = true; acted = false; var pos = target(subject);
                double z = pos.getZ() - 3.5;
                Vec3 eye = new Vec3(pos.getX() + 0.5, floor + 2.62, z);
                Vec3 target = Vec3.atCenterOf(pos); Vec3 delta = target.subtract(eye);
                yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
                pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
                pending = onServer(() -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    if (player == null) throw new IllegalStateException("Missing owned integrated player");
                    player.setYRot(yaw); player.setXRot(pitch); player.teleportTo(eye.x, floor + 1, z);
                    player.setItemInHand(InteractionHand.MAIN_HAND, held(subject));
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); player.inventoryMenu.broadcastChanges();
                });
                mc.player.setYRot(yaw); mc.player.setXRot(pitch); mc.getToasts().clear();
                return;
            }
            age++;
            if (age == 30 && !subject.action.equals("none")) {
                acted = true;
                var pos = target(subject);
                if (!(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos))
                    throw new IllegalStateException("Native camera ray missed review subject: " + subject.name + " / " + mc.hitResult);
                var method = Minecraft.class.getDeclaredMethod("startUseItem"); method.setAccessible(true); method.invoke(mc);
                var row = new JsonObject(); row.addProperty("subject", subject.name);
                row.addProperty("route", "native startUseItem with actual camera hitResult");
                row.addProperty("face", hit.getDirection().toString()); row.addProperty("hit", hit.getLocation().toString());
                row.addProperty("clientGameTime", mc.level.getGameTime()); actions.add(row);
            }
            if (age >= 52) { validateAction(subject); index++; positioned = false; age = 0; }
        } catch (Throwable error) { finish(error); }
    }

    private CompletableFuture<Void> onServer(ThrowingRunnable action) {
        return CompletableFuture.runAsync(() -> {
            try { authorized(); action.run(); } catch (Exception error) { throw new IllegalStateException(error); }
        }, mc.getSingleplayerServer());
    }

    private void place() {
        var world = mc.getSingleplayerServer().overworld();
        world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, mc.getSingleplayerServer());
        world.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, mc.getSingleplayerServer());
        world.setDayTime(6000); world.setWeatherParameters(6000, 0, false, false);
        for (int x = -5; x <= 35; x++) for (int z = -8; z <= 25; z++)
            world.setBlock(new BlockPos(x, floor, z), Blocks.STONE.defaultBlockState(), 3);
        for (var subject : SUBJECTS) {
            if (subject.name.equals("portal-activation")) continue;
            var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(subject.block)).orElseThrow();
            var state = block.defaultBlockState(); var pos = position(subject);
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
            world.setBlock(pos, state, 3);
            if (block instanceof DoorBlock) world.setBlock(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 3);
            recordSubject(world, subject, pos);
        }
        var center = position(SUBJECTS.get(SUBJECTS.size() - 1));
        for (int i = -1; i <= 1; i++) {
            portalFrame(world, center.offset(i, 0, -2), Direction.SOUTH, i != 0);
            portalFrame(world, center.offset(i, 0, 2), Direction.NORTH, true);
            portalFrame(world, center.offset(-2, 0, i), Direction.EAST, true);
            portalFrame(world, center.offset(2, 0, i), Direction.WEST, true);
        }
        // The final action targets the north-middle ring frame, not a decorative center frame.
        world.setBlock(center, Blocks.AIR.defaultBlockState(), 3);
        recordSubject(world, SUBJECTS.get(SUBJECTS.size() - 1), center.offset(0, 0, -2));
    }

    private void recordSubject(net.minecraft.server.level.ServerLevel world, Subject subject, BlockPos pos) {
        var state = world.getBlockState(pos); var row = new JsonObject();
        row.addProperty("subject", subject.name); row.addProperty("id", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        row.addProperty("blockClass", state.getBlock().getClass().getName()); row.addProperty("initialState", state.toString());
        var tile = world.getBlockEntity(pos); row.addProperty("blockEntityClass", tile == null ? "none" : tile.getClass().getName());
        row.addProperty("action", subject.action); subjects.add(row);
    }

    private static void portalFrame(net.minecraft.server.level.ServerLevel world, BlockPos pos, Direction facing, boolean eye) {
        world.setBlock(pos, Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing)
                .setValue(BlockStateProperties.EYE, eye), 3);
    }

    private static ItemStack held(Subject subject) {
        return switch (subject.action) {
            case "eye" -> new ItemStack(Items.ENDER_EYE);
            case "disc" -> new ItemStack(Items.MUSIC_DISC_11);
            case "potion" -> {
                var stack = new ItemStack(Items.POTION); stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.HEALING)); yield stack;
            }
            default -> ItemStack.EMPTY;
        };
    }

    private void validateAction(Subject subject) {
        var state = mc.level.getBlockState(target(subject));
        boolean accepted = switch (subject.action) {
            case "eye" -> state.hasProperty(BlockStateProperties.EYE) && state.getValue(BlockStateProperties.EYE);
            case "use" -> state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN);
            case "disc" -> state.hasProperty(BlockStateProperties.HAS_RECORD) && state.getValue(BlockStateProperties.HAS_RECORD);
            case "potion" -> !state.is(Blocks.CAULDRON);
            default -> true;
        };
        if (subject.name.equals("portal-activation")) accepted &= mc.level.getBlockState(position(subject)).is(Blocks.END_PORTAL);
        if (!accepted) throw new IllegalStateException("Native action did not reach its expected state: " + subject.name);
    }

    private void inspectSettings() throws Exception {
        var settings = new JsonObject();
        Class<?> fwa = Class.forName("fr.madu59.fwa.config.SettingsManager");
        Object toggle = fwa.getField("MOD_TOGGLE").get(null);
        boolean enabled = (boolean) toggle.getClass().getMethod("getValue").invoke(toggle);
        if (enabled != marker.get("expectedFwa").getAsBoolean()) throw new IllegalStateException("Native FWA toggle differs from epoch");
        settings.addProperty("fwaEnabled", enabled);
        boolean subtlePresent = net.neoforged.fml.ModList.get().isLoaded("subtle_effects");
        settings.addProperty("subtlePresent", subtlePresent); report.add("effectiveSettings", settings);
        if (subtlePresent != marker.get("expectedSubtlePresent").getAsBoolean())
            throw new IllegalStateException("Unexpected Subtle provider presence");
        if (subtlePresent) {
          Object subtle = Class.forName("einstein.subtle_effects.init.ModConfigs").getField("BLOCKS").get(null);
          for (String field : List.of("enderEyePlacedRings", "enderEyePlacedParticlesDisplayType", "endPortalFrameParticlesDisplayType", "endPortalParticles", "replaceEndPortalSmoke")) {
            Object value = subtle.getClass().getField(field).get(subtle);
            if (!(value instanceof Boolean)) value = value.getClass().getMethod("get").invoke(value);
            settings.addProperty(field, value.toString());
          }
          boolean fx = marker.get("expectedSubtle").getAsBoolean();
          if (!Boolean.toString(fx).equals(settings.get("enderEyePlacedRings").getAsString())
                || !(fx ? "BOTH" : "VANILLA").equals(settings.get("enderEyePlacedParticlesDisplayType").getAsString()))
            throw new IllegalStateException("Native Subtle placement settings differ from epoch: " + settings);
        }
        for (var feature : List.of(Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES, Feature.TOUCH_CAULDRONS, Feature.SUBTLE_CAULDRON_PARTICLES))
            settings.addProperty(feature.key, OptionalIntegrations.enabled(feature));
        var expected = marker.getAsJsonObject("expectedAdapters");
        for (var entry : expected.entrySet())
            if (settings.get(entry.getKey()).getAsBoolean() != entry.getValue().getAsBoolean())
                throw new IllegalStateException("Native adaptation selection differs from epoch: " + entry.getKey());
        report.add("effectiveSettings", settings);
    }

    private void frame(RenderFrameEvent.Post event) {
        if (done || !positioned || pending != null || index >= SUBJECTS.size() || mc.level == null || mc.player == null
                || mc.screen != null || mc.getOverlay() != null || !List.of(26, 32, 36, 42).contains(age)) return;
        try {
            authorized();
            if (!Float.isFinite(mc.player.getYRot()) || !Float.isFinite(mc.player.getXRot())
                    || Math.abs(mc.player.getYRot() - yaw) > 0.2 || Math.abs(mc.player.getXRot() - pitch) > 0.2)
                throw new IllegalStateException("Review camera was moved; preserve this run without matched-view acceptance");
            var camera = mc.gameRenderer.getMainCamera().getPosition();
            if (!Double.isFinite(camera.x) || !Double.isFinite(camera.y) || !Double.isFinite(camera.z))
                throw new IllegalStateException("Nonfinite native review camera");
            var subject = SUBJECTS.get(index);
            var pos = target(subject);
            Path directory = root.resolve("animation-review-images"); Files.createDirectories(directory);
            Path file = directory.resolve(subject.name + "-" + age + ".png"); if (Files.exists(file)) return;
            var row = new JsonObject(); row.addProperty("file", file.getFileName().toString()); row.addProperty("subject", subject.name);
            row.addProperty("age", age); row.addProperty("actionIssued", acted); row.addProperty("clientGameTime", mc.level.getGameTime());
            row.addProperty("state", mc.level.getBlockState(pos).toString()); row.addProperty("camera", mc.gameRenderer.getMainCamera().getPosition().toString());
            row.addProperty("yaw", mc.player.getYRot()); row.addProperty("pitch", mc.player.getXRot());
            row.addProperty("held", BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString());
            try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(file); }
            images.add(row);
        } catch (Throwable error) { finish(error); }
    }

    private void finish(Throwable error) {
        if (done) return; done = true;
        report.addProperty("completed", error == null);
        if (error != null) report.addProperty("failure", error.toString());
        try { Files.writeString(root.resolve("animation-review-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception writeError) { throw new IllegalStateException(writeError); }
        finally { mc.stop(); }
    }

    @FunctionalInterface private interface ThrowingRunnable { void run() throws Exception; }
}
