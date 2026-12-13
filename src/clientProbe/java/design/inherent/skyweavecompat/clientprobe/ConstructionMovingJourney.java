package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintHandle;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintConfiguration;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.tazer.offgrid.world.Cells;
import dev.tazer.offgrid.world.Offsets;
import dev.tazer.offgrid.world.Overlays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Explicit unpaid fixture; original assembly, native impulse, and original Sim landing only. */
final class ConstructionMovingJourney {
    private static final BlockPos AT = new BlockPos(6, 83, 0);
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final boolean mixed;
    private final boolean guiBefore;
    private final List<BlockPos> positions;
    private final JsonArray before;
    private ServerSubLevel ship;
    private FixedConstraintHandle pin;
    private BlockPos center;
    private final double expectedMass;
    private Vec3 initial;
    private int phase = -1;
    private long released;
    private boolean capture;
    private JsonArray fixtureTransfers = new JsonArray();
    private static boolean recovery66Landed;
    private static boolean recovery67Landed;
    private static JsonObject recovery67Drop;

    ConstructionMovingJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access, boolean mixed) throws Exception {
        this.mc = mc; this.access = access; this.mixed = mixed; this.guiBefore = mc.options.hideGui;
        positions = fixturePositions(mixed);
        before = server(() -> seedFixture(world(), actor(), mixed));
        expectedMass = server(() -> positions.stream().mapToDouble(p -> PhysicsBlockPropertyHelper.getMass(world(), p, world().getBlockState(p))).sum());
        released = server(() -> world().getGameTime());
    }

    static List<BlockPos> fixturePositions(boolean mixed) {
        return mixed ? List.of(AT, AT.above(), AT.east(), AT.south(), AT.south().below()) : List.of(AT, AT.above());
    }

    static JsonArray seedFixture(ServerLevel level, net.minecraft.server.level.ServerPlayer actor, boolean mixed) {
        return seedFixture(level, actor, mixed, Blocks.STONE.defaultBlockState());
    }

    static JsonArray seedFixture(ServerLevel level, net.minecraft.server.level.ServerPlayer actor, boolean mixed, BlockState root) {
        var positions = fixturePositions(mixed);
        if (!SubLevelContainer.getContainer(level).getAllSubLevels().isEmpty()
                || !actor.getInventory().isEmpty() || !actor.containerMenu.getCarried().isEmpty()
                || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(4)).isEmpty())
            throw new IllegalStateException("Moving fixture foreign body/inventory/drop baseline");
        for (var p : positions) if (!level.getBlockState(p).isAir() || level.getBlockEntity(p) != null || !emptyCell(level, p))
            throw new IllegalStateException("Moving station occupied: " + p);
        level.setBlockAndUpdate(AT, root);
        if(BuiltInRegistries.BLOCK.getKey(root.getBlock()).toString().equals("linearbearing:slippery_copycat")){
            if(!(level.getBlockEntity(AT) instanceof com.simibubi.create.content.decoration.copycat.CopycatBlockEntity copycat))throw new IllegalStateException("Native Linear Copycat entity missing");
            var material=new ItemStack(Items.GLASS);material.set(DataComponents.CUSTOM_NAME,Component.literal("construction-moving-linear-material"));
            copycat.setMaterial(Blocks.GLASS.defaultBlockState());copycat.setConsumedItem(material);copycat.notifyUpdate();
        }
        if (!mixed) level.setBlockAndUpdate(AT.above(), Blocks.OAK_PLANKS.defaultBlockState());
        else {
            var slab = block("copycats:copycat_slab").setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
            level.setBlockAndUpdate(AT.above(), slab);
            var be = level.getBlockEntity(AT.above());
            try {
                var storage = be.getClass().getMethod("getMaterialItemStorage").invoke(be);
                var parts = (java.util.Collection<?>) storage.getClass().getMethod("getAllProperties").invoke(storage);
                if (parts.size() != 2) throw new IllegalStateException("Expected two native slab parts");
                for (var part : parts) {
                    var consumed = new ItemStack(Items.GLASS);
                    consumed.set(DataComponents.CUSTOM_NAME, Component.literal("construction-moving-material-" + part));
                    be.getClass().getMethod("setMaterial", String.class, BlockState.class).invoke(be, part.toString(), Blocks.GLASS.defaultBlockState());
                    be.getClass().getMethod("setConsumedItem", String.class, ItemStack.class).invoke(be, part.toString(), consumed);
                }
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Native Copycat material setup", failure); }
            be.setChanged(); level.sendBlockUpdated(AT.above(), slab, slab, 3);
            level.setBlockAndUpdate(AT.east(), block("refurbished_furniture:oak_storage_cabinet"));
            if (!(level.getBlockEntity(AT.east()) instanceof Container cabinet) || !cabinet.isEmpty())
                throw new IllegalStateException("Native cabinet owner changed");
            var gem = new ItemStack(Items.DIAMOND);
            gem.set(DataComponents.CUSTOM_NAME, Component.literal("construction-moving-stored-item")); cabinet.setItem(0, gem);
            var support = AT.south().below();
            level.setBlockAndUpdate(support, Blocks.OAK_SLAB.defaultBlockState());
            level.setBlockAndUpdate(AT.south(), Blocks.OAK_SLAB.defaultBlockState());
            var surface = dev.tazer.offgrid.world.Surfaces.surfaceAt(level, support, null, false);
            var candidates = dev.tazer.offgrid.world.Surfaces.candidatesFor(level, support, net.minecraft.core.Direction.UP,
                    Vec3.atBottomCenterOf(support).add(0, .5, 0), level.getBlockState(AT.south()), surface);
            var nativeOffset = candidates.stream().filter(v -> v.lengthSqr() > 1e-8 && v.lengthSqr() <= 1)
                    .filter(v -> Overlays.offsetHolds(level, AT.south(), level.getBlockState(AT.south()), v))
                    .filter(v -> !Overlays.obstructed(level, AT.south(), level.getBlockState(AT.south()), v, null)).findFirst()
                    .orElseThrow(() -> new IllegalStateException("Native half-slab support produced no bounded nonzero placement offset: " + candidates));
            Offsets.set(level, AT.south(), nativeOffset);
            if (Overlays.add(level, AT.south(), Blocks.GLASS_PANE.defaultBlockState(), Vec3.ZERO, null) == null)
                throw new IllegalStateException("Native overlay fixture refused");
            if (!Overlays.offsetHolds(level, AT.south(), level.getBlockState(AT.south()), Cells.get(level, AT.south()).offset()))
                throw new IllegalStateException("Native support refuses offset fixture before assembly");
        }
        return snapshot(level, AT, positions);
    }

    static JsonArray savedSnapshot(ServerLevel level) { return snapshot(level, AT, fixturePositions(true)); }
    static JsonArray savedSnapshotAt(ServerLevel level, BlockPos anchor) { return snapshot(level, anchor, fixturePositions(true)); }
    static JsonArray clientSnapshotAt(net.minecraft.client.multiplayer.ClientLevel level, BlockPos anchor) { return snapshot(level, anchor, fixturePositions(true)); }
    static JsonArray fixtureSnapshot(ServerLevel level, boolean mixed) { return snapshot(level, AT, fixturePositions(mixed)); }

    static void retireSavedFixture(ServerLevel level, net.minecraft.server.level.ServerPlayer actor) {
        retireFixture(level, actor, true);
    }

    static JsonArray retireFixture(ServerLevel level, net.minecraft.server.level.ServerPlayer actor, boolean mixed) {
        var recovered = new JsonArray();
        if(BuiltInRegistries.BLOCK.getKey(level.getBlockState(AT).getBlock()).toString().equals("linearbearing:slippery_copycat")){
            if(!(level.getBlockEntity(AT) instanceof com.simibubi.create.content.decoration.copycat.CopycatBlockEntity copycat))throw new IllegalStateException("Moving Linear entity changed");
            var expected=new ItemStack(Items.GLASS);expected.set(DataComponents.CUSTOM_NAME,Component.literal("construction-moving-linear-material"));
            if(!ItemStack.matches(copycat.getConsumedItem(),expected)||!copycat.getMaterial().is(Blocks.GLASS))throw new IllegalStateException("Moving Linear material custody changed");
            var material=copycat.getConsumedItem().copy();recovered.add(material.save(level.registryAccess()).toString());
            if(!actor.getInventory().add(material))throw new IllegalStateException("Moving Linear material did not fit fixture inventory");
            copycat.setConsumedItem(ItemStack.EMPTY);
        }
        if (mixed) {
            var cabinet = (Container) level.getBlockEntity(AT.east());
            var gem = cabinet.removeItem(0, 1);
            if (!gem.is(Items.DIAMOND) || !"construction-moving-stored-item".equals(gem.getHoverName().getString()) || !cabinet.isEmpty())
                throw new IllegalStateException("Saved specimen recovery changed custody");
            recovered.add(gem.save(level.registryAccess()).toString());
            if (!actor.getInventory().add(gem)) throw new IllegalStateException("Saved specimen did not fit owned inventory");
            // Removing a Copycat normally returns its consumed materials. Account for the exact
            // unpaid seeds before removal so a late item packet cannot escape the station barrier.
            var be = level.getBlockEntity(AT.above());
            try {
                var storage = be.getClass().getMethod("getMaterialItemStorage").invoke(be);
                var parts = (java.util.Set<?>) storage.getClass().getMethod("getAllProperties").invoke(storage);
                if (!parts.equals(java.util.Set.of("top", "bottom"))) throw new IllegalStateException("Unexpected fixture Copycat parts");
                for (String part : List.of("top", "bottom")) {
                    var entry = storage.getClass().getMethod("getMaterialItem", String.class).invoke(storage, part);
                    var consumed = ((ItemStack) entry.getClass().getMethod("consumedItem").invoke(entry)).copy();
                    var expected = new ItemStack(Items.GLASS); expected.set(DataComponents.CUSTOM_NAME, Component.literal("construction-moving-material-" + part));
                    if (!ItemStack.matches(consumed, expected)) throw new IllegalStateException("Fixture consumed material changed: " + part);
                    recovered.add(consumed.save(level.registryAccess()).toString());
                    if (!actor.getInventory().add(consumed)) throw new IllegalStateException("Fixture material did not fit owned inventory");
                    be.getClass().getMethod("setConsumedItem", String.class, ItemStack.class).invoke(be, part, ItemStack.EMPTY);
                }
                be.setChanged();
            } catch (ReflectiveOperationException e) { throw new IllegalStateException("Native fixture material retirement", e); }
        }
        for (var p : fixturePositions(mixed).reversed()) {
            var cell = Cells.get(level, p);
            if (cell != null) for (var overlay : List.copyOf(cell.overlays())) Overlays.remove(level, p, overlay, false);
            Offsets.set(level, p, Vec3.ZERO); level.removeBlock(p, false);
        }
        for (var p : fixturePositions(mixed)) if (!level.getBlockState(p).isAir() || level.getBlockEntity(p) != null || !emptyCell(level, p))
            throw new IllegalStateException("Saved fixture retirement incomplete");
        return recovered;
    }

    static List<ItemEntity> fixtureMaterialDrops(net.minecraft.world.level.Level level) {
        Iterable<net.minecraft.world.entity.Entity> entities = level instanceof ServerLevel server ? server.getAllEntities()
                : ((net.minecraft.client.multiplayer.ClientLevel) level).entitiesForRendering();
        var found = new java.util.ArrayList<ItemEntity>(); int count = 0;
        for (var e : entities) {
            if (++count > 4096) throw new IllegalStateException("Fixture item observation exceeded4096 entities");
            if (!(e instanceof ItemEntity item) || !item.isAlive()) continue;
            var name = item.getItem().get(DataComponents.CUSTOM_NAME);
            if (name == null || !List.of("construction-moving-material-top", "construction-moving-material-bottom").contains(name.getString())) continue;
            var expected = new ItemStack(Items.GLASS); expected.set(DataComponents.CUSTOM_NAME, Component.literal(name.getString()));
            if (!ItemStack.isSameItemSameComponents(item.getItem(), expected) || item.getItem().getCount() > 64 || found.size() >= 32)
                throw new IllegalStateException("Owned fixture material identity/bound changed");
            found.add(item);
        }
        return found;
    }

    static JsonObject recoverFixtureMaterials72(Minecraft mc, ConstructionChiselJourney.AccessCheck access, JsonObject expected) throws Exception {
        if (expected.size() != 2 || expected.get("construction-moving-material-top").getAsInt() != 4
                || expected.get("construction-moving-material-bottom").getAsInt() != 4) throw new IllegalStateException("Unexpected saved72 fixture accounting selection");
        access.check(); return mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); }
            var level = mc.getSingleplayerServer().overworld(); var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            if (!actor.getInventory().isEmpty() || !actor.containerMenu.getCarried().isEmpty() || !SubLevelContainer.getContainer(level).getAllSubLevels().isEmpty())
                throw new IllegalStateException("Foreign state before saved72 fixture item recovery");
            var items = fixtureMaterialDrops(level); var observed = new JsonObject();
            for (String name : List.of("construction-moving-material-top", "construction-moving-material-bottom"))
                observed.addProperty(name, items.stream().filter(i -> i.getItem().get(DataComponents.CUSTOM_NAME).getString().equals(name)).mapToInt(i -> i.getItem().getCount()).sum());
            if (!expected.equals(observed)) {
                for (var entry : observed.entrySet()) if (entry.getValue().getAsInt() > expected.get(entry.getKey()).getAsInt())
                    throw new IllegalStateException("Saved72 aggregate material identities/counts increased: " + observed);
                var waiting = new JsonObject(); waiting.addProperty("ready", false); waiting.addProperty("status", "WAITING_SELECTED_SAVED_ENTITIES");
                waiting.add("expected", expected); waiting.add("observedLoaded", observed); return waiting;
            }
            var rows = new JsonArray();
            for (var item : items) {
                var o = new JsonObject(); o.addProperty("entity", item.getUUID().toString()); o.addProperty("nativeStack", item.getItem().save(level.registryAccess()).toString());
                o.addProperty("position", item.position().toString()); rows.add(o);
                if (!actor.getInventory().add(item.getItem().copy())) throw new IllegalStateException("Saved72 fixture item transfer did not fit"); item.discard();
            }
            if (!fixtureMaterialDrops(level).isEmpty()) throw new IllegalStateException("Saved72 fixture items remain active");
            var out = new JsonObject(); out.add("savedCounts", expected); out.add("actualTypedFixtureTransfers", rows);
            out.addProperty("ready", true);
            out.addProperty("scope", "Exact two names created by unpaid task fixtures; explicit fixture transfer, not player pickup acceptance"); return out;
        }).get(10, TimeUnit.SECONDS);
    }

    private void assemble() throws Exception {
        ship = server(() -> SubLevelAssemblyHelper.assembleBlocks(world(), AT, positions, BoundingBox3i.from(positions)));
        if (ship == null) throw new IllegalStateException("Native assembly refused");
        center = ship.getPlot().getCenterBlock();
        initial = server(() -> ship.logicalPose().transformPosition(center.getCenter()));
        pin = server(() -> SubLevelContainer.getContainer(world()).physicsSystem().getPipeline().addConstraint(ship, null,
                new FixedConstraintConfiguration(new Vector3d(center.getX() + .5, center.getY() + .5, center.getZ() + .5),
                        new Vector3d(initial.x, initial.y, initial.z), new Quaterniond(ship.logicalPose().orientation()).conjugate())));
        server(() -> {
            actor().setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            actor().getAbilities().flying = true; actor().onUpdateAbilities();
            actor().teleportTo(world(), initial.x + 4, initial.y + 3, initial.z + 6, 145, 20); return null;
        });
    }

    int phase() { return phase; }
    boolean needsCapture() { return (phase == 1 || phase == 3) && !capture; }
    String captureName() { return phase == 1 ? "assembled" : "moving"; }
    void captured() { capture = true; }
    void prepareCaptureCamera() {
        // Scene presentation only: follow the actual client-tracked body, never write its pose.
        var body = SubLevelContainer.getContainer(mc.level).getAllSubLevels().stream()
                .filter(s -> s.getUniqueId().equals(ship.getUniqueId())).findFirst().orElseThrow();
        mc.options.hideGui = true;
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                body.logicalPose().transformPosition(center.getCenter()).add(0, .5, 0));
    }

    JsonObject tick(JsonObject row) throws Exception {
        access.check();
        if (phase == -1) {
            var stable = server(() -> {
                var data = snapshot(world(), AT);
                if (!before.equals(data) || !world().getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(4)).isEmpty())
                    throw new IllegalStateException("Fixture changed BEFORE assembly: " + data);
                if (mixed && !Overlays.offsetHolds(world(), AT.south(), world().getBlockState(AT.south()), Cells.get(world(), AT.south()).offset()))
                    throw new IllegalStateException("Native support refuses offset fixture during baseline");
                return world().getGameTime() - released;
            }); row.addProperty("stableInputTicks", stable);
            if (stable < 10) return null;
            assemble(); phase = 0; return null;
        }
        row.addProperty("movingPhase", phase); row.addProperty("nativeBody", ship.getUniqueId().toString());
        row.addProperty("unpaidFixtureSetup", true); row.add("original", before);
        row.addProperty("plotCenter", center.toShortString()); row.addProperty("expectedNativeBlockMass", expectedMass);
        var client = SubLevelContainer.getContainer(mc.level).getAllSubLevels().stream().filter(s -> s.getUniqueId().equals(ship.getUniqueId())).findFirst().orElse(null);
        if (phase == 0) {
            if (client == null) return null;
            var current = server(() -> snapshot(world(), center)); row.add("assembled", current);
            if (!before.equals(current)) throw new IllegalStateException("Assembly changed native material/item/cell data: " + current);
            server(() -> { checkMass(); return null; });
            phase = 1; capture = false; return null;
        }
        if (phase == 1) {
            if (!capture) return null;
            server(() -> {
                pin.remove();
                var pipeline = SubLevelContainer.getContainer(world()).physicsSystem().getPipeline();
                pipeline.addLinearAndAngularVelocity(ship, new Vector3d(.8, 1.5, 0), new Vector3d(.6, .1, .3));
                pipeline.wakeUp(ship); released = world().getGameTime(); return null;
            });
            phase = 2; return null;
        }
        if (phase == 2) {
            var state = server(() -> {
                var o = new JsonObject();
                o.addProperty("ticks", world().getGameTime() - released);
                var now = ship.logicalPose().transformPosition(center.getCenter());
                o.addProperty("distance", now.distanceTo(initial));
                o.addProperty("upY", ship.logicalPose().orientation().transform(new Vector3d(0, 1, 0)).y);
                o.addProperty("worldPosition", now.toString());
                checkMass();
                if (!before.equals(snapshot(world(), center))) throw new IllegalStateException("Moving assembly data changed");
                return o;
            }); row.add("nativeMotion", state);
            if (state.get("ticks").getAsLong() < 20) return null;
            if (state.get("distance").getAsDouble() < .1 || state.get("upY").getAsDouble() > .995)
                throw new IllegalStateException("Native translation/tilt not observed: " + state);
            if (client == null || client.logicalPose().orientation().transform(new Vector3d(0, 1, 0)).y > .998) return null;
            row.addProperty("clientUpY", client.logicalPose().orientation().transform(new Vector3d(0, 1, 0)).y);
            phase = 3; capture = false; return null;
        }
        if (phase == 3) {
            if (!capture) return null;
            server(() -> {
                try {
                    Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper")
                            .getMethod("disassembleSubLevel", net.minecraft.world.level.Level.class, SubLevel.class, BlockPos.class, BlockPos.class, Rotation.class, boolean.class)
                            .invoke(null, world(), ship, center, AT, Rotation.NONE, false);
                } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Native Sim landing", failure); }
                return null;
            }); phase = 4; return null;
        }
        if (phase == 4) {
            if (client != null) return null;
            var restored = server(() -> {
                if (!SubLevelContainer.getContainer(world()).getAllSubLevels().isEmpty()) throw new IllegalStateException("Native body not retired");
                var data = snapshot(world(), AT);
                if (!before.equals(data)) throw new IllegalStateException("Native landing changed material/item/cell data: " + data);
                fixtureTransfers = retireFixture(world(), actor(), mixed);
                return data;
            }); row.add("landed", restored); row.add("explicitFixtureItemTransfers", fixtureTransfers); mc.options.hideGui = guiBefore;
            var checks = new JsonObject();
            for (var key : List.of("native_assembly_data", "native_block_mass", "real_translation_and_tilt", "client_tracked_tilt", "native_landing_data", "typed_fixture_retirement")) checks.addProperty(key, true);
            if (mixed) checks.addProperty("stored_specimen_recovered", true);
            return checks;
        }
        throw new IllegalStateException("Unexpected moving phase");
    }

    private void checkMass() {
        double mass = ship.getSelfMassTracker().getMass();
        if (!Double.isFinite(mass) || Math.abs(mass - expectedMass) > 1e-6)
            throw new IllegalStateException("Native block mass mismatch: " + mass + " expected " + expectedMass);
    }
    private JsonArray snapshot(ServerLevel level, BlockPos anchor) { return snapshot(level, anchor, positions); }
    private static JsonArray snapshot(net.minecraft.world.level.Level level, BlockPos anchor, List<BlockPos> positions) {
        var result = new JsonArray();
        for (var original : positions) {
            var p = anchor.offset(original.subtract(AT)); var o = new JsonObject();
            o.addProperty("relative", original.subtract(AT).toShortString()); o.addProperty("state", level.getBlockState(p).toString());
            var be = level.getBlockEntity(p);
            if (be != null) {
                var tag = be.saveWithFullMetadata(level.registryAccess()).copy();
                tag.remove("x"); tag.remove("y"); tag.remove("z"); o.addProperty("blockEntity", tag.toString());
            }
            var cell = Cells.get(level, p); var overlays = new JsonArray();
            o.addProperty("offset", cell == null ? Vec3.ZERO.toString() : cell.offset().toString());
            if (cell != null) for (var overlay : cell.overlays()) {
                var v = new JsonObject(); v.addProperty("state", overlay.getState().toString());
                v.addProperty("offset", overlay.getOffset().toString());
                var tag = overlay.saveBlockEntity(); if (tag != null) v.addProperty("blockEntity", tag.toString()); overlays.add(v);
            }
            o.add("overlays", overlays); result.add(o);
        }
        return result;
    }
    private static boolean emptyCell(ServerLevel l, BlockPos p) { var c = Cells.get(l, p); return c == null || c.isEmpty(); }
    private static BlockState block(String id) {
        var b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        if (b == Blocks.AIR) throw new IllegalStateException("Missing moving fixture block: " + id); return b.defaultBlockState();
    }
    static JsonObject recoverPlain66(Minecraft mc, ConstructionChiselJourney.AccessCheck access, JsonObject failed) throws Exception {
        if (!failed.get("id").getAsString().equals("sable_moving_plain") || failed.get("movingPhase").getAsInt() != 3
                || !failed.get("error").getAsString().equals("java.lang.IllegalStateException: Native center crop exceeded its bound"))
            throw new IllegalStateException("Recovery is restricted to the exact66 plain capture collision");
        var id = java.util.UUID.fromString(failed.get("nativeBody").getAsString()); access.check();
        return mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); }
            var level = mc.getSingleplayerServer().overworld();
            var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            var bodies = SubLevelContainer.getContainer(level).getAllSubLevels();
            if (recovery66Landed) {
                if (bodies.stream().anyMatch(s -> !s.getUniqueId().equals(id))) throw new IllegalStateException("Foreign body during66 retirement");
                if (!bodies.isEmpty()) return null;
                for (int y = 0; y < 2; y++) {
                    var p = AT.above(y);
                    if (!level.getBlockState(p).is(y == 0 ? Blocks.STONE : Blocks.OAK_PLANKS) || level.getBlockEntity(p) != null || !emptyCell(level, p))
                        throw new IllegalStateException("Native66 recovery landing changed data");
                }
                level.removeBlock(AT.above(), false); level.removeBlock(AT, false);
                var o = new JsonObject(); o.addProperty("body", id.toString()); o.addProperty("nativeLandingBeforeVerifiedSeedRetirement", true); return o;
            }
            if (bodies.size() != 1 || !actor.getInventory().isEmpty() || !actor.containerMenu.getCarried().isEmpty()) throw new IllegalStateException("Foreign moving recovery custody");
            var body = bodies.stream().filter(s -> s.getUniqueId().equals(id)).findFirst().orElseThrow();
            var plot = body.getPlot().getCenterBlock();
            if (!(body instanceof ServerSubLevel serverBody) || Math.abs(serverBody.getSelfMassTracker().getMass() - 2.5) > 1e-6)
                throw new IllegalStateException("Retained66 mass/owner changed");
            for (var p : List.of(AT, AT.above())) if (!level.getBlockState(p).isAir() || level.getBlockEntity(p) != null || !emptyCell(level, p))
                throw new IllegalStateException("66 landing target changed");
            for (int y = 0; y < 2; y++) {
                var p = plot.above(y);
                if (!level.getBlockState(p).is(y == 0 ? Blocks.STONE : Blocks.OAK_PLANKS) || level.getBlockEntity(p) != null || !emptyCell(level, p))
                    throw new IllegalStateException("Retained66 plain storage changed");
            }
            try {
                Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper")
                        .getMethod("disassembleSubLevel", net.minecraft.world.level.Level.class, SubLevel.class, BlockPos.class, BlockPos.class, Rotation.class, boolean.class)
                        .invoke(null, level, body, plot, AT, Rotation.NONE, false);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException("Native66 recovery landing", e); }
            recovery66Landed = true;
            return null;
        }).get(15, TimeUnit.SECONDS);
    }
    static JsonObject recoverMixed67(Minecraft mc, ConstructionChiselJourney.AccessCheck access, JsonObject failed) throws Exception {
        if (!failed.get("id").getAsString().equals("sable_moving_mixed") || failed.get("movingPhase").getAsInt() != 0
                || !failed.get("error").getAsString().startsWith("java.lang.IllegalStateException: Assembly changed native material/item/cell data:"))
            throw new IllegalStateException("Recovery is restricted to the exact67 mixed observation");
        var id = java.util.UUID.fromString(failed.get("nativeBody").getAsString());
        if (!id.toString().equals("5c8e37a1-d2f7-4d33-81ba-45c132057dd1")) throw new IllegalStateException("Wrong67 body");
        var expected = failed.getAsJsonArray("assembled");
        var positions = List.of(AT, AT.above(), AT.east(), AT.south()); access.check();
        return mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); }
            var level = mc.getSingleplayerServer().overworld(); var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            var bodies = SubLevelContainer.getContainer(level).getAllSubLevels();
            if (bodies.stream().anyMatch(s -> !s.getUniqueId().equals(id)) || !actor.containerMenu.getCarried().isEmpty())
                throw new IllegalStateException("Foreign mixed67 recovery context");
            if (!recovery67Landed) {
                if (bodies.size() != 1 || !actor.getInventory().isEmpty()) throw new IllegalStateException("Changed mixed67 recovery custody");
                var body = bodies.stream().findFirst().orElseThrow(); var center = body.getPlot().getCenterBlock();
                if (!expected.equals(snapshot(level, center, positions))) throw new IllegalStateException("Retained67 body data changed");
                for (var p : positions) if (!level.getBlockState(p).isAir() || level.getBlockEntity(p) != null || !emptyCell(level, p))
                    throw new IllegalStateException("Mixed67 landing target changed");
                var drops = level.getEntitiesOfClass(ItemEntity.class,
                        new AABB(AT.getX() - 4, level.getMinBuildHeight(), AT.getZ() - 4, AT.getX() + 5, AT.getY() + 5, AT.getZ() + 5));
                // Bound to the read-only saved-entity witness; native shape loot is one full material unit.
                if (drops.size() != 1 || !drops.getFirst().getUUID().toString().equals("f67f3944-cfd9-4cfb-91fd-c20facebbbca")
                        || !ItemStack.matches(drops.getFirst().getItem(), new ItemStack(Items.OAK_PLANKS)))
                    throw new IllegalStateException("Mixed67 exact native dropped-unit witness changed");
                var drop = drops.getFirst(); var slab = drop.getItem().copy();
                recovery67Drop = new JsonObject(); recovery67Drop.addProperty("entity", drop.getUUID().toString());
                recovery67Drop.addProperty("stack", slab.save(level.registryAccess()).toString());
                // Explicit typed fixture transfer, not a claimed player-pickup event.
                if (!actor.getInventory().add(slab)) throw new IllegalStateException("Fixture slab recovery did not fit"); drop.discard();
                try {
                    Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper")
                            .getMethod("disassembleSubLevel", net.minecraft.world.level.Level.class, SubLevel.class, BlockPos.class, BlockPos.class, Rotation.class, boolean.class)
                            .invoke(null, level, body, center, AT, Rotation.NONE, false);
                } catch (ReflectiveOperationException e) { throw new IllegalStateException("Native67 recovery landing", e); }
                recovery67Landed = true; return null;
            }
            if (!bodies.isEmpty()) return null;
            var actual = snapshot(level, AT, positions);
            if (!expected.equals(actual)) throw new IllegalStateException("Mixed67 native landing changed retained data");
            if (actor.getInventory().countItem(Items.OAK_PLANKS) != 1 || actor.getInventory().items.stream().mapToInt(ItemStack::getCount).sum() != 1)
                throw new IllegalStateException("Recovered67 native dropped-unit custody changed");
            var cabinet = (Container) level.getBlockEntity(AT.east()); var gem = cabinet.removeItem(0, 1);
            if (!gem.is(Items.DIAMOND) || !"construction-moving-stored-item".equals(gem.getHoverName().getString()) || !cabinet.isEmpty()
                    || !actor.getInventory().add(gem)) throw new IllegalStateException("Mixed67 stored specimen recovery changed custody");
            for (var p : positions.reversed()) level.removeBlock(p, false);
            var out = new JsonObject(); out.addProperty("body", id.toString()); out.add("sourceDropFixtureTransfer", recovery67Drop);
            out.add("retainedBodyLanded", actual); out.addProperty("nativeLandingBeforeExactSeedRetirement", true);
            out.addProperty("nativeDroppedUnitAndStoredSpecimenAccounted", true); return out;
        }).get(15, TimeUnit.SECONDS);
    }
    private ServerLevel world() { return mc.getSingleplayerServer().overworld(); }
    private net.minecraft.server.level.ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T server(Supplier<T> task) throws Exception {
        access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return task.get(); }).get(10, TimeUnit.SECONDS);
    }
}
