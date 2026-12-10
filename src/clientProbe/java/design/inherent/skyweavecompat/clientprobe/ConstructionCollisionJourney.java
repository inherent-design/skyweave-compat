package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.collider.SableCollisionContext;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Actual native collision callback and geometry; never calls a callback or writes a body pose. */
final class ConstructionCollisionJourney {
    private static final BlockPos AT = new BlockPos(6, 83, 0), FLOOR = new BlockPos(7, 78, 0);
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final JsonArray before, shapes;
    private final ServerSubLevel ship;
    private final BlockPos center;
    private final double mass;
    private final boolean guiBefore;
    private FixedConstraintHandle pin;
    private int phase;
    private long since;
    private double heldY;
    private boolean captured;

    ConstructionCollisionJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access) throws Exception {
        this.mc = mc; this.access = access; guiBefore = mc.options.hideGui;
        before = server(() -> {
            for (var p : List.of(FLOOR, FLOOR.below())) if (!empty(p)) throw new IllegalStateException("Collision fixture floor occupied");
            var data = ConstructionMovingJourney.seedFixture(world(), actor(), true);
            world().setBlockAndUpdate(FLOOR.below(), Blocks.STONE.defaultBlockState());
            world().setBlockAndUpdate(FLOOR, Blocks.BELL.defaultBlockState());
            if (!world().getBlockState(FLOOR).canSurvive(world(), FLOOR)) throw new IllegalStateException("Native bell support invalid");
            return data;
        });
        shapes = server(() -> shapes(AT));
        mass = server(() -> ConstructionMovingJourney.fixturePositions(true).stream().mapToDouble(p -> PhysicsBlockPropertyHelper.getMass(world(), p, world().getBlockState(p))).sum());
        ship = server(() -> SubLevelAssemblyHelper.assembleBlocks(world(), AT, ConstructionMovingJourney.fixturePositions(true), BoundingBox3i.from(ConstructionMovingJourney.fixturePositions(true))));
        center = ship.getPlot().getCenterBlock();
        server(() -> {
            pin(); ConstructionCollisionWitness.begin(world(), FLOOR, ship.getUniqueId());
            actor().setGameMode(net.minecraft.world.level.GameType.CREATIVE); actor().getAbilities().flying = true; actor().onUpdateAbilities();
            actor().teleportTo(world(), 12.5, 86, 6.5, 135, 30); return null;
        });
    }

    int phase() { return phase; }
    boolean needsCapture() { return phase == 5 && !captured; }
    void captured() { captured = true; }
    void prepareCaptureCamera() {
        var body = SubLevelContainer.getContainer(mc.level).getAllSubLevels().stream().filter(s -> s.getUniqueId().equals(ship.getUniqueId())).findFirst().orElseThrow();
        mc.options.hideGui = true;
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, body.logicalPose().transformPosition(center.getCenter()).add(0, .5, 0));
    }

    JsonObject tick(JsonObject row) throws Exception {
        row.addProperty("collisionPhase", phase); row.addProperty("fixtureBody", ship.getUniqueId().toString());
        row.add("originalData", before); row.add("originalNativeGeometry", shapes); row.addProperty("nativeBlockMass", mass);
        row.add("originalNativeContacts", ConstructionCollisionWitness.snapshot());
        if (phase < 5) server(() -> { validateBody(); return null; });
        if (phase == 0) {
            if (SubLevelContainer.getContainer(mc.level).getAllSubLevels().stream().noneMatch(s -> s.getUniqueId().equals(ship.getUniqueId()))) return null;
            server(() -> { pin.remove(); pipeline().wakeUp(ship); since = world().getGameTime(); return null; });
            phase = 1; return null;
        }
        if (phase == 1) {
            var contacts = ConstructionCollisionWitness.snapshot(); if (contacts.isEmpty()) return null;
            if (contacts.asList().stream().noneMatch(e -> e.getAsJsonObject().get("nativeSteppingWorldMatches").getAsBoolean()
                    && e.getAsJsonObject().get("callback").getAsString().equals("dev.ryanhcode.sable.physics.callback.BellBlockCallback")))
                throw new IllegalStateException("Original native bell contact context did not match");
            row.add("impactResponse", server(() -> {
                var o = new JsonObject(); o.addProperty("ticksSinceGravityRelease", world().getGameTime() - since);
                o.addProperty("linearVelocity", pipeline().getLinearVelocity(ship, new Vector3d()).toString());
                o.addProperty("worldCenter", ship.logicalPose().transformPosition(center.getCenter()).toString());
                pin(); since = world().getGameTime(); return o;
            })); phase = 2; return null;
        }
        if (phase == 2) {
            if (server(() -> world().getGameTime()) - since < 5) return null;
            server(() -> {
                if (!world().getBlockState(FLOOR).is(Blocks.BELL) || !world().getBlockState(FLOOR.below()).is(Blocks.STONE)) throw new IllegalStateException("Collision floor changed");
                world().removeBlock(FLOOR, false); world().removeBlock(FLOOR.below(), false); since = world().getGameTime(); return null;
            }); phase = 3; return null;
        }
        if (phase == 3) {
            if (server(() -> world().getGameTime()) - since < 5 || !mc.level.getBlockState(FLOOR).isAir()) return null;
            server(() -> {
                if (!empty(FLOOR) || !empty(FLOOR.below())) throw new IllegalStateException("Native floor retirement incomplete");
                heldY = ship.logicalPose().transformPosition(center.getCenter()).y;
                pin.remove(); pipeline().wakeUp(ship); since = world().getGameTime(); return null;
            }); phase = 4; return null;
        }
        if (phase == 4) {
            var fall = server(() -> {
                var o = new JsonObject(); o.addProperty("ticksAfterFloorRemovalRelease", world().getGameTime() - since);
                o.addProperty("drop", heldY - ship.logicalPose().transformPosition(center.getCenter()).y); return o;
            }); row.add("removedFloorGravity", fall);
            if (fall.get("ticksAfterFloorRemovalRelease").getAsLong() < 5 || fall.get("drop").getAsDouble() < .1) return null;
            server(() -> { pin(); return null; }); phase = 5; return null;
        }
        if (phase == 5) {
            var sounds = bellSounds(); row.add("activeNativeBellSounds", sounds);
            if (!captured || !sounds.isEmpty()) return null;
            server(() -> {
                validateBody(); pin.remove();
                try {
                    Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper")
                            .getMethod("disassembleSubLevel", net.minecraft.world.level.Level.class, SubLevel.class, BlockPos.class, BlockPos.class, Rotation.class, boolean.class)
                            .invoke(null, world(), ship, center, AT, Rotation.NONE, false);
                } catch (ReflectiveOperationException e) { throw new IllegalStateException("Native collision fixture landing", e); }
                return null;
            }); phase = 6; return null;
        }
        if (phase == 6) {
            if (SubLevelContainer.getContainer(mc.level).getAllSubLevels().stream().anyMatch(s -> s.getUniqueId().equals(ship.getUniqueId()))) return null;
            row.add("landedNativeGeometry", server(() -> {
                if (!SubLevelContainer.getContainer(world()).getAllSubLevels().isEmpty() || !before.equals(ConstructionMovingJourney.savedSnapshot(world()))
                        || !shapes.equals(shapes(AT)) || !empty(FLOOR) || !empty(FLOOR.below())) throw new IllegalStateException("Collision fixture landing/custody changed");
                var result = shapes(AT); ConstructionMovingJourney.retireSavedFixture(world(), actor()); return result;
            }));
            ConstructionCollisionWitness.finish(); mc.options.hideGui = guiBefore;
            var checks = new JsonObject();
            for (var key : List.of("native_geometry_and_volume_preserved", "native_block_mass_preserved", "original_physics_contact_observed", "removed_floor_gravity_observed", "native_landing_custody", "typed_floor_and_fixture_retired", "native_bell_sound_handles_retired")) checks.addProperty(key, true);
            return checks;
        }
        throw new IllegalStateException("Unexpected collision fixture phase");
    }

    private void validateBody() {
        var all = SubLevelContainer.getContainer(world()).getAllSubLevels();
        if (all.size() != 1 || all.stream().noneMatch(s -> s.getUniqueId().equals(ship.getUniqueId())) || ship.isRemoved()
                || Math.abs(ship.getSelfMassTracker().getMass() - mass) > 1e-6 || !before.equals(ConstructionMovingJourney.savedSnapshotAt(world(), center))
                || !shapes.equals(shapes(center))) throw new IllegalStateException("Native collision body data/geometry/mass changed");
    }
    private JsonArray shapes(BlockPos anchor) {
        var result = new JsonArray();
        for (var original : ConstructionMovingJourney.fixturePositions(true)) {
            var p = anchor.offset(original.subtract(AT)); var state = world().getBlockState(p); var boxes = state.getCollisionShape(world(), p, SableCollisionContext.get()).toAabbs();
            if (boxes.size() > 64) throw new IllegalStateException("Native collision geometry exceeded64 boxes per cell");
            var o = new JsonObject(); o.addProperty("relative", original.subtract(AT).toShortString());
            o.addProperty("statePrototypeVolume", PhysicsBlockPropertyHelper.getVolume(state));
            var data = new JsonArray(); double volume = 0;
            for (var b : boxes) { var a = new JsonArray(); for (double v : new double[]{b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ}) a.add(v); data.add(a); volume += b.getXsize()*b.getYsize()*b.getZsize(); }
            o.add("nativeCollisionBoxes", data); o.addProperty("collisionUnionVolume", volume); result.add(o);
        }
        return result;
    }
    private JsonArray bellSounds() throws Exception {
        var manager = mc.getSoundManager(); var field = manager.getClass().getDeclaredField("soundEngine"); field.setAccessible(true); var engine = field.get(manager);
        var channels = engine.getClass().getDeclaredField("instanceToChannel"); channels.setAccessible(true); var map = (Map<?, ?>) channels.get(engine); var active = new JsonArray();
        for (Object key : new ArrayList<>(map.keySet())) if (key instanceof SoundInstance s && List.of("minecraft:block.bell.use", "minecraft:block.bell.resonate").contains(s.getLocation().toString())
                && new net.minecraft.world.phys.AABB(FLOOR).inflate(2).contains(s.getX(),s.getY(),s.getZ()) && manager.isActive(s)) active.add(s.getLocation().toString());
        return active;
    }
    private void pin() {
        var at = ship.logicalPose().transformPosition(center.getCenter());
        pin = pipeline().addConstraint(ship, null, new FixedConstraintConfiguration(new Vector3d(center.getX()+.5,center.getY()+.5,center.getZ()+.5),
                new Vector3d(at.x,at.y,at.z), new Quaterniond(ship.logicalPose().orientation()).conjugate()));
    }
    private boolean empty(BlockPos p) { var c = dev.tazer.offgrid.world.Cells.get(world(), p); return world().getBlockState(p).isAir() && world().getBlockEntity(p) == null && (c == null || c.isEmpty()); }
    private dev.ryanhcode.sable.api.physics.PhysicsPipeline pipeline() { return SubLevelContainer.getContainer(world()).physicsSystem().getPipeline(); }
    private ServerLevel world() { return mc.getSingleplayerServer().overworld(); }
    private net.minecraft.server.level.ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T server(Supplier<T> action) throws Exception {
        access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return action.get(); }).get(10, TimeUnit.SECONDS);
    }
}
