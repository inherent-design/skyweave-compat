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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Original furniture actions in one owned scene, not furniture repair or full qualification. */
final class ClientFurnitureReviewProbe {
    private record Subject(String name, String id, int x) { }
    private record Step(String name, int subject, String item, String expected, CameraType view) {
        Step(String name, int subject, String item, String expected) {
            this(name, subject, item, expected, CameraType.FIRST_PERSON);
        }
    }
    private static final List<Subject> SUBJECTS = List.of(
            new Subject("table", "kaleidoscope_cookery:table_oak", 0),
            new Subject("chair", "kaleidoscope_cookery:chair_oak", 8),
            new Subject("chopping", "kaleidoscope_cookery:chopping_board", 16),
            new Subject("stockpot", "kaleidoscope_cookery:stockpot", 24),
            new Subject("bar-cabinet", "kaleidoscope_tavern:bar_cabinet", 32),
            new Subject("cellar", "kaleidoscope_tavern:cellar_cabinet", 40),
            new Subject("barrel", "kaleidoscope_tavern:barrel", 48));
    private static final List<Step> STEPS = List.of(
            new Step("table-add", 0, "minecraft:apple", "items:1"),
            new Step("table-remove", 0, "minecraft:air", "items:0"),
            new Step("chair-seat", 1, "minecraft:air", "seated", CameraType.THIRD_PERSON_BACK),
            new Step("chair-carpet", 1, "minecraft:red_carpet", "carpet"),
            new Step("chopping-put", 2, "minecraft:cod", "cut:0"),
            new Step("chopping-cut1", 2, "kaleidoscope_cookery:iron_kitchen_knife", "cut:1"),
            new Step("chopping-cut2", 2, "keep", "cut:2"),
            new Step("chopping-cut3", 2, "keep", "cut:3"),
            new Step("chopping-cut4", 2, "keep", "cut:4"),
            new Step("chopping-collect", 2, "minecraft:air", "collected"),
            new Step("stockpot-lid", 3, "kaleidoscope_cookery:stockpot_lid", "lid:true"),
            new Step("stockpot-unlid", 3, "minecraft:air", "lid:false"),
            new Step("bar-cabinet-add", 4, "kaleidoscope_tavern:empty_bottle", "bottles:1"),
            new Step("bar-cabinet-remove", 4, "minecraft:air", "bottles:0"),
            new Step("cellar-add", 5, "kaleidoscope_tavern:empty_bottle", "items:1"),
            new Step("cellar-remove", 5, "minecraft:air", "items:0"),
            new Step("barrel-place", 6, "kaleidoscope_tavern:barrel", "structure"),
            new Step("barrel-open", 6, "minecraft:air", "open:true"),
            new Step("barrel-close", 6, "minecraft:air", "open:false"));
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = mc.gameDirectory.toPath();
    private final JsonObject marker, report = new JsonObject();
    private final JsonArray subjects = new JsonArray(), actions = new JsonArray(), images = new JsonArray(),
            serverStates = new JsonArray(), aim = new JsonArray();
    private CompletableFuture<Void> pending;
    private boolean opened, setup, positioned, aimed, done;
    private int ticks, ready, floor, index, age, aimTicks;
    private double mouseX, mouseY;

    ClientFurnitureReviewProbe() {
        try {
            Path file = root.resolve("animation-review.json");
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 16384)
                throw new IllegalStateException("Expected bounded furniture review marker");
            marker = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (!"skyweave-animation-review".equals(marker.get("owner").getAsString())
                    || !"furniture".equals(marker.get("scene").getAsString()))
                throw new IllegalStateException("Wrong furniture review owner/scene");
            report.add("marker", marker.deepCopy()); report.add("subjects", subjects); report.add("actions", actions);
            report.add("images", images); report.add("serverStates", serverStates); report.add("aim", aim);
            report.addProperty("scope", "Creative native action review: privileged station/held-item/actor setup, actual camera hitResult and startUseItem, integrated server observations. Not OS input, paid custody/wear, continuous motion, physical fitting, lifecycle, shader, remote, replay or performance acceptance. Chair dismount between steps is a fixture reset, not a tested input action. Stockpot processing and barrel transfer remain separate from these lid journeys.");
            NeoForge.EVENT_BUS.addListener(this::tick); NeoForge.EVENT_BUS.addListener(this::frame);
        } catch (Exception error) { throw new IllegalStateException(error); }
    }

    private void authorized() throws Exception {
        Path file = root.resolve("animation-review-lease.json");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 8192)
            throw new IllegalStateException("Missing bounded furniture automation lease");
        var lease = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        if (!marker.get("runId").getAsString().equals(lease.get("runId").getAsString())
                || lease.get("expiresEpochMillis").getAsLong() <= System.currentTimeMillis())
            throw new IllegalStateException("Furniture automation lease expired or changed");
    }

    private BlockPos base(Step step) { return new BlockPos(SUBJECTS.get(step.subject).x, floor + 1, 0); }
    private BlockPos target(Step step) {
        var pos = base(step);
        if (step.name.equals("barrel-place")) return pos.below();
        if (step.name.equals("barrel-open")) return pos.above(2);
        if (step.name.equals("barrel-close")) return pos.offset(0, 2, -1);
        return pos;
    }
    private Vec3 aimPoint(Step step) {
        var pos = target(step);
        if (step.subject == 2) {
            var shape = mc.level.getBlockState(pos).getShape(mc.level, pos,
                    net.minecraft.world.phys.shapes.CollisionContext.of(mc.player));
            if (shape.isEmpty()) throw new IllegalStateException("Native chopping outline is unavailable");
            return shape.bounds().getCenter().add(pos.getX(), pos.getY(), pos.getZ());
        }
        return new Vec3(pos.getX() + 0.5, pos.getY() + (step.subject == 6 ? 0.99 : 0.5), pos.getZ() + 0.5);
    }

    private void tick(ClientTickEvent.Post event) {
        if (done) return;
        try {
            authorized();
            if (++ticks > 4400) throw new IllegalStateException("Furniture review tick bound exceeded");
            if (!opened && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                opened = true;
                mc.tell(() -> mc.createWorldOpenFlows().createFreshLevel("animation-furniture-flat",
                        new LevelSettings("Furniture action review", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(1527L, false, false),
                        access -> access.registryOrThrow(Registries.WORLD_PRESET)
                                .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen));
                return;
            }
            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || mc.screen != null
                    || mc.getOverlay() != null || ++ready < 60) return;
            if (!setup) {
                setup = true; floor = mc.player.blockPosition().getY() - 1;
                var profile = ClientFixtureProfile.capture(); report.add("profile", profile);
                if (profile.has("shaderActive") && profile.get("shaderActive").getAsBoolean())
                    throw new IllegalStateException("Original furniture review requires shader OFF");
                report.addProperty("reformClassOrigin", design.inherent.reform.minecraft.client.ClientEditingWorkflow.class
                        .getProtectionDomain().getCodeSource().getLocation().toExternalForm());
                for (var feature : List.of(Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES, Feature.SUBTLE_CAULDRON_PARTICLES, Feature.TOUCH_CAULDRONS))
                    if (OptionalIntegrations.enabled(feature)) throw new IllegalStateException("Original furniture baseline requires experimental adapters OFF");
                Object option = Class.forName("fr.madu59.fwa.config.SettingsManager").getField("MOD_TOGGLE").get(null);
                if ((boolean) option.getClass().getMethod("getValue").invoke(option))
                    throw new IllegalStateException("Original furniture baseline requires native FWA toggle OFF");
                mc.options.hideGui = false; mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
                mc.options.bobView().set(false); mc.options.fov().set(70);
                pending = server(this::place); return;
            }
            mc.getToasts().clear();
            if (pending != null) { if (!pending.isDone()) return; pending.join(); pending = null; }
            if (index >= STEPS.size()) { finish(null); return; }
            var step = STEPS.get(index);
            if (!positioned) {
                positioned = true; aimed = false; age = 0; aimTicks = 0; mc.options.setCameraType(step.view);
                var point = aimPoint(step);
                double z = step.subject == 6 ? (step.name.equals("barrel-place") ? 0.5 : -3.0) : -1.5;
                double y = floor + (step.subject == 6 && !step.name.equals("barrel-place") ? 3 : 1);
                double x = base(step).getX() + (step.name.equals("barrel-place") ? 3.5 : 0.5);
                var delta = point.subtract(x, y + 1.62, z);
                float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
                float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
                pending = server(() -> {
                    var actor = actor();
                    boolean reset = actor.isPassenger();
                    if (reset) actor.stopRiding();
                    actor.setYRot(yaw); actor.setXRot(pitch); actor.teleportTo(x, y, z);
                    if (!step.item.equals("keep")) actor.setItemInHand(InteractionHand.MAIN_HAND, item(step.item));
                    actor.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); actor.inventoryMenu.broadcastChanges();
                    var row = snapshot(step); row.addProperty("boundary", "fixture setup");
                    row.addProperty("fixtureResetDismount", reset); serverStates.add(row);
                });
                mc.player.setYRot(yaw); mc.player.setXRot(pitch); return;
            }
            if (!aimed) {
                if (++aimTicks <= 24 && aimTicks % 3 == 0) {
                    var delta = aimPoint(step).subtract(mc.gameRenderer.getMainCamera().getPosition());
                    float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
                    float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
                    double dx = net.minecraft.util.Mth.wrapDegrees(yaw - mc.gameRenderer.getMainCamera().getYRot()) / 0.15;
                    double dy = (pitch - mc.gameRenderer.getMainCamera().getXRot()) / 0.15;
                    if (!Double.isFinite(dx) || !Double.isFinite(dy)) throw new IllegalStateException("Nonfinite furniture aim");
                    boolean free = (boolean) Class.forName("punchymoves.client.camera.ShoulderCameraController")
                            .getMethod("turnFreeCamera", double.class, double.class).invoke(null, dx, dy);
                    if (!free) mc.player.turn(dx, dy);
                    var row = new JsonObject(); row.addProperty("step", step.name); row.addProperty("tick", aimTicks);
                    row.addProperty("route", free ? "native Moves turnFreeCamera" : "native player.turn"); aim.add(row);
                }
                if (aimTicks >= 30) { requireHit(step); aimed = true; mouseX = mc.mouseHandler.xpos(); mouseY = mc.mouseHandler.ypos(); }
                return;
            }
            if (++age == 30) {
                var hit = requireHit(step);
                var method = Minecraft.class.getDeclaredMethod("startUseItem"); method.setAccessible(true); method.invoke(mc);
                var row = new JsonObject(); row.addProperty("step", step.name); row.addProperty("clientGameTime", mc.level.getGameTime());
                row.addProperty("target", hit.getBlockPos().toShortString()); row.addProperty("face", hit.getDirection().name());
                row.addProperty("hit", hit.getLocation().toString()); row.addProperty("route", "native startUseItem with actual hitResult"); actions.add(row);
            }
            if (age >= 52) {
                pending = server(() -> { var row = snapshot(step); row.addProperty("boundary", "after native use"); serverStates.add(row); validate(step, row); });
                index++; positioned = false;
            }
        } catch (Throwable failure) { finish(failure); }
    }

    private BlockHitResult requireHit(Step step) {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(target(step))) {
            var detail = new JsonObject(); detail.addProperty("step", step.name);
            detail.addProperty("target", target(step).toShortString());
            detail.addProperty("camera", mc.gameRenderer.getMainCamera().getPosition().toString());
            detail.addProperty("aimPoint", aimPoint(step).toString());
            if (mc.hitResult != null) { detail.addProperty("type", mc.hitResult.getType().name()); detail.addProperty("point", mc.hitResult.getLocation().toString()); }
            if (mc.hitResult instanceof BlockHitResult actual) { detail.addProperty("block", actual.getBlockPos().toShortString()); detail.addProperty("face", actual.getDirection().name()); }
            report.add("missedHit", detail);
            throw new IllegalStateException("Actual camera ray missed " + step.name + ": " + detail);
        }
        return hit;
    }
    private ServerPlayer actor() {
        var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (player == null) throw new IllegalStateException("Owned fixture actor absent");
        return player;
    }
    private CompletableFuture<Void> server(Checked action) {
        return CompletableFuture.runAsync(() -> { try { authorized(); action.run(); } catch (Exception e) { throw new IllegalStateException(e); } }, mc.getSingleplayerServer());
    }
    private static ItemStack item(String id) {
        if (id.equals("minecraft:air")) return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
    }
    private void place() throws Exception {
        var world = mc.getSingleplayerServer().overworld();
        world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, mc.getSingleplayerServer());
        world.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, mc.getSingleplayerServer());
        world.setDayTime(6000); world.setWeatherParameters(6000, 0, false, false); actor().getInventory().clearContent();
        recordRecipe(world);
        for (int x = -5; x <= 55; x++) for (int z = -7; z <= 7; z++) world.setBlock(new BlockPos(x, floor, z), Blocks.STONE.defaultBlockState(), 3);
        for (int i = 0; i < SUBJECTS.size(); i++) {
            var subject = SUBJECTS.get(i); var pos = new BlockPos(subject.x, floor + 1, 0);
            var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(subject.id)).orElseThrow();
            var state = block.defaultBlockState();
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
            if (i != 6) {
                world.setBlock(pos, state, 3);
                if (i == 4) world.setBlock(pos.east(), state, 3); // Native neighbor updates form the paired cabinet.
            }
            var row = new JsonObject(); row.addProperty("subject", subject.name); row.addProperty("id", subject.id);
            row.addProperty("class", block.getClass().getName()); row.addProperty("state", world.getBlockState(pos).toString()); subjects.add(row);
        }
        // Adjacent standing platform exposes the real barrel top without intersecting its footprint.
        for (int x = 46; x <= 50; x++) for (int z = -4; z <= -2; z++) world.setBlock(new BlockPos(x, floor + 2, z), Blocks.STONE.defaultBlockState(), 3);
    }

    private void recordRecipe(ServerLevel world) throws Exception {
        @SuppressWarnings("unchecked")
        var type = (net.minecraft.world.item.crafting.RecipeType<net.minecraft.world.item.crafting.Recipe<net.minecraft.world.item.crafting.SingleRecipeInput>>)
                Class.forName("com.github.ysbbbbbb.kaleidoscopecookery.init.ModRecipes").getField("CHOPPING_BOARD_RECIPE").get(null);
        var winner = world.getRecipeManager().getRecipeFor(type,
                new net.minecraft.world.item.crafting.SingleRecipeInput(item("minecraft:cod")), world).orElseThrow();
        var row = new JsonObject(); row.addProperty("id", winner.id().toString());
        row.addProperty("class", winner.value().getClass().getName());
        int cuts = (int) winner.value().getClass().getMethod("getCutCount").invoke(winner.value());
        row.addProperty("cutCount", cuts);
        var results = new JsonArray();
        for (var result : (java.util.List<?>) winner.value().getClass().getMethod("getResults").invoke(winner.value()))
            results.add(((ItemStack) result).toString());
        row.add("results", results);
        var resource = mc.getSingleplayerServer().getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(
                winner.id().getNamespace(), "recipe/" + winner.id().getPath() + ".json"));
        row.addProperty("sourcePack", resource.map(net.minecraft.server.packs.resources.Resource::sourcePackId).orElse("no JSON resource found"));
        report.add("nativeChoppingRecipe", row);
        if (cuts != 4) throw new IllegalStateException("Native winning cod recipe differs from this bounded four-cut review: " + row);
    }

    private JsonObject snapshot(Step step) throws Exception {
        var world = mc.getSingleplayerServer().overworld(); var pos = base(step); var tile = world.getBlockEntity(pos); var player = actor();
        var row = new JsonObject(); row.addProperty("step", step.name); row.addProperty("serverGameTime", world.getGameTime());
        row.addProperty("state", world.getBlockState(pos).toString()); row.addProperty("blockEntityClass", tile == null ? "none" : tile.getClass().getName());
        row.addProperty("held", player.getMainHandItem().toString()); row.addProperty("heldDamage", player.getMainHandItem().getDamageValue());
        row.addProperty("vehicle", player.getVehicle() == null ? "none" : player.getVehicle().getClass().getName());
        if (tile != null) {
            row.addProperty("nativeData", tile.saveWithFullMetadata(world.registryAccess()).toString());
            if (step.subject == 0 || step.subject == 5) {
                var items = (net.neoforged.neoforge.items.IItemHandler) tile.getClass().getMethod("getItems").invoke(tile); int count = 0;
                for (int i = 0; i < items.getSlots(); i++) count += items.getStackInSlot(i).getCount(); row.addProperty("items", count);
            }
            if (step.subject == 4) {
                var left = (ItemStack) tile.getClass().getMethod("getLeftItem").invoke(tile);
                var right = (ItemStack) tile.getClass().getMethod("getRightItem").invoke(tile);
                row.addProperty("bottles", left.getCount() + right.getCount()); row.addProperty("left", left.toString()); row.addProperty("right", right.toString());
            }
            if (step.subject == 2) for (String name : List.of("currentCutCount", "maxCutCount")) {
                var field = tile.getClass().getDeclaredField(name); field.setAccessible(true); row.addProperty(name, field.getInt(tile));
            }
            if (step.subject == 2) {
                var output = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("kaleidoscope_cookery:sashimi")).orElseThrow();
                int count = player.getInventory().countItem(output);
                for (var dropped : world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(pos).inflate(4)))
                    if (dropped.getItem().is(output)) count += dropped.getItem().getCount();
                row.addProperty("observedSashimi", count);
            }
            if (step.subject == 3) row.addProperty("lid", (boolean) tile.getClass().getMethod("hasLid").invoke(tile));
            if (step.subject == 6) row.addProperty("open", (boolean) tile.getClass().getMethod("isOpen").invoke(tile));
        }
        if (step.subject == 6) {
            int blocks = 0;
            var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(SUBJECTS.get(6).id)).orElseThrow();
            for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) for (int z = -1; z <= 1; z++) if (world.getBlockState(pos.offset(x, y, z)).is(block)) blocks++;
            row.addProperty("structureBlocks", blocks);
        }
        return row;
    }
    private void validate(Step step, JsonObject row) {
        String expected = step.expected; boolean accepted;
        if (expected.startsWith("items:") || expected.startsWith("bottles:")) {
            var parts = expected.split(":"); accepted = row.has(parts[0]) && row.get(parts[0]).getAsInt() == Integer.parseInt(parts[1]);
        } else if (expected.startsWith("cut:")) {
            accepted = row.has("currentCutCount") && row.get("currentCutCount").getAsInt() == Integer.parseInt(expected.substring(4)) && row.get("maxCutCount").getAsInt() == 4;
        } else if (expected.startsWith("lid:") || expected.startsWith("open:")) {
            var parts = expected.split(":"); accepted = row.has(parts[0]) && row.get(parts[0]).getAsBoolean() == Boolean.parseBoolean(parts[1]);
        } else if (expected.equals("seated")) accepted = row.get("vehicle").getAsString().equals("com.github.ysbbbbbb.kaleidoscopecookery.entity.SitEntity");
        else if (expected.equals("carpet")) accepted = row.get("state").getAsString().contains("has_carpet=true") && !row.get("blockEntityClass").getAsString().equals("none");
        else if (expected.equals("collected")) accepted = row.has("currentCutCount") && row.get("currentCutCount").getAsInt() == 0 && row.get("observedSashimi").getAsInt() == 3;
        else accepted = expected.equals("structure") && row.get("structureBlocks").getAsInt() == 27;
        row.addProperty("expected", expected); row.addProperty("accepted", accepted);
        if (!accepted) throw new IllegalStateException("Original native action outcome differs for " + step.name + ": " + row);
    }

    private void frame(RenderFrameEvent.Post event) {
        if (done || !aimed || pending != null || index >= STEPS.size() || mc.level == null || mc.player == null || mc.screen != null
                || mc.getOverlay() != null || !List.of(26, 32, 36, 42).contains(age)) return;
        try {
            authorized();
            if (Math.abs(mc.mouseHandler.xpos() - mouseX) > 0.1 || Math.abs(mc.mouseHandler.ypos() - mouseY) > 0.1
                    || mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()
                    || mc.options.keyJump.isDown() || mc.options.keyShift.isDown() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown())
                throw new IllegalStateException("Furniture review physical input observations changed");
            var step = STEPS.get(index); if (mc.options.getCameraType() != step.view) throw new IllegalStateException("Native review view changed");
            Path directory = root.resolve("animation-review-images"); Files.createDirectories(directory);
            Path file = directory.resolve(step.name + "-" + age + ".png"); if (Files.exists(file)) return;
            var row = new JsonObject(); row.addProperty("file", file.getFileName().toString()); row.addProperty("step", step.name); row.addProperty("age", age);
            row.addProperty("clientGameTime", mc.level.getGameTime()); row.addProperty("state", mc.level.getBlockState(base(step)).toString());
            row.addProperty("view", step.view.name()); row.addProperty("camera", mc.gameRenderer.getMainCamera().getPosition().toString());
            row.addProperty("physicalMainArm", mc.player.getMainArm().name());
            row.addProperty("cameraRotation", mc.gameRenderer.getMainCamera().rotation().toString()); row.addProperty("actorPosition", mc.player.position().toString());
            row.addProperty("vehicle", mc.player.getVehicle() == null ? "none" : mc.player.getVehicle().getClass().getName());
            row.addProperty("mouseX", mouseX); row.addProperty("mouseY", mouseY); row.addProperty("held", mc.player.getMainHandItem().toString());
            try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(file); } images.add(row);
        } catch (Throwable failure) { finish(failure); }
    }
    private void finish(Throwable error) {
        if (done) return; done = true; report.addProperty("completed", error == null);
        if (error != null) { report.addProperty("failure", error.toString()); if (error.getCause() != null) report.addProperty("cause", error.getCause().toString()); }
        try { Files.writeString(root.resolve("animation-review-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
        finally { mc.stop(); }
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }
}
