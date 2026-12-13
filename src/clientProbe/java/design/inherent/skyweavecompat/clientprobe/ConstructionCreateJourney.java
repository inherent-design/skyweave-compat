package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import dev.tazer.offgrid.compat.create.CarriedCells;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Native motor/bearing ticks and native disassembly; no angle, pose, or clock writes. */
final class ConstructionCreateJourney {
    private static final BlockPos AT = new BlockPos(6, 83, 0), BEARING = AT.west(), MOTOR = AT.west(2);
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final boolean mixed, guiBefore;
    private final JsonArray before;
    private final AABB glueBox;
    private final long started;
    private ControlledContraptionEntity entity;
    private int phase;
    private boolean captured, speedSet;
    private long assembledAt;
    private long retiredAt, quietSince = -1;
    private JsonArray fixtureTransfers;

    ConstructionCreateJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access, boolean mixed) throws Exception {
        this(mc,access,mixed,false);
    }

    ConstructionCreateJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access, boolean mixed,boolean linearMaterial) throws Exception {
        this.mc = mc; this.access = access; this.mixed = mixed; guiBefore = mc.options.hideGui;
        glueBox = mixed ? new AABB(6, 82, 0, 8, 85, 2) : new AABB(6, 83, 0, 7, 85, 1);
        before = server(() -> {
            if (!world().getEntitiesOfClass(ControlledContraptionEntity.class, new AABB(AT).inflate(8)).isEmpty()
                    || !world().getEntitiesOfClass(SuperGlueEntity.class, glueBox.inflate(.1)).isEmpty()) throw new IllegalStateException("Foreign Create station entity");
            for (var p : List.of(BEARING, MOTOR)) if (!world().getBlockState(p).isAir() || world().getBlockEntity(p) != null)
                throw new IllegalStateException("Create fixture drive occupied");
            var root=linearMaterial?BuiltInRegistries.BLOCK.get(ResourceLocation.parse("linearbearing:slippery_copycat")).defaultBlockState():Blocks.SLIME_BLOCK.defaultBlockState();
            var snapshot = ConstructionMovingJourney.seedFixture(world(), actor(), mixed, root);
            if (!world().addFreshEntity(new SuperGlueEntity(world(), glueBox))) throw new IllegalStateException("Native fixture glue refused");
            world().setBlockAndUpdate(BEARING, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:mechanical_bearing")).defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.EAST));
            world().setBlockAndUpdate(MOTOR, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor")).defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.EAST));
            actor().setGameMode(net.minecraft.world.level.GameType.CREATIVE); actor().getAbilities().flying = true; actor().onUpdateAbilities();
            actor().teleportTo(world(), 12.5, 87, 6.5, 135, 25); return snapshot;
        });
        started = server(() -> world().getGameTime());
    }

    int phase() { return phase; }
    boolean needsCapture() { return phase == 2 && !captured; }
    void captured() { captured = true; }
    void prepareCaptureCamera() {
        var client = mc.level.getEntity(entity.getId());
        if (!(client instanceof ControlledContraptionEntity) || !client.getUUID().equals(entity.getUUID())) throw new IllegalStateException("Native Create client identity changed");
        mc.options.hideGui = true;
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, client.position().add(.5, .5, .5));
    }

    JsonObject tick(JsonObject row) throws Exception {
        row.addProperty("createPhase", phase); row.add("original", before); row.addProperty("unpaidFixtureSetup", true);
        if (phase == 0) {
            boolean ready = server(() -> {
                var motor = motor();
                if (motor.generatedSpeed == null) return false;
                if (!speedSet) { motor.generatedSpeed.setValue(16); speedSet = true; }
                var bearing = bearing();
                if (!bearing.isRunning() || bearing.getMovedContraption() == null) return false;
                entity = bearing.getMovedContraption(); assembledAt = world().getGameTime();
                if (entity.getRotationAxis() != Direction.Axis.X) throw new IllegalStateException("Native Create axis changed");
                if (entity.getContraption().getBlocks().size() != ConstructionMovingJourney.fixturePositions(mixed).size())
                    throw new IllegalStateException("Native Create assembly captured unexpected block count");
                return true;
            });
            if (!ready) return null;
            phase = 1; return null;
        }
        row.addProperty("entity", entity.getUUID().toString());
        if (phase == 1 || phase == 2) {
            var motion = server(() -> {
                if (!bearing().isRunning() || bearing().getMovedContraption() != entity || entity.isRemoved()) throw new IllegalStateException("Native Create owner disappeared");
                var o = new JsonObject(); o.addProperty("ticks", world().getGameTime() - assembledAt);
                o.addProperty("speed", bearing().getSpeed()); o.addProperty("angle", entity.getAngle(1));
                if (mixed) {
                    if (!(entity.getContraption() instanceof CarriedCells carried)) throw new IllegalStateException("Native Offgrid contraption owner absent");
                    var cells = carried.offgrid$getCarriedCells();
                    if (cells.size() != 1) throw new IllegalStateException("Unexpected native carried cell count: " + cells.size());
                    var c = cells.values().iterator().next();
                    if (!new Vec3(0, -.5, 0).equals(c.offset()) || c.overlays().size() != 1 || !c.overlays().getFirst().state().is(Blocks.GLASS_PANE))
                        throw new IllegalStateException("Native Create carried cell data changed");
                    o.addProperty("nativeCarriedCells", dev.tazer.offgrid.world.AssembledCell.writeAll(cells).toString());
                }
                return o;
            }); row.add("nativeCreateMotion", motion);
            var client = mc.level.getEntity(entity.getId());
            if (!(client instanceof ControlledContraptionEntity visible) || !client.getUUID().equals(entity.getUUID())) return null;
            row.addProperty("clientAngle", visible.getAngle(1));
            if (phase == 1) {
                if (motion.get("ticks").getAsLong() < 20 || Math.abs(motion.get("angle").getAsFloat()) < 10 || Math.abs(visible.getAngle(1)) < 10) return null;
                phase = 2; return null;
            }
            if (!captured) return null;
            // Observe a real return to the original orientation; never force the native angle.
            float angle = motion.get("angle").getAsFloat(); float normalized = ((angle % 360) + 360) % 360;
            if (motion.get("ticks").getAsLong() < 30 || Math.min(normalized, 360 - normalized) > 2) return null;
            server(() -> { motor().generatedSpeed.setValue(0); bearing().disassemble(); return null; });
            phase = 3; return null;
        }
        if (phase == 3) {
            if (mc.level.getEntity(entity.getId()) != null) return null;
            var after = server(() -> {
                if (!entity.isRemoved() || bearing().isRunning() || bearing().getMovedContraption() != null) throw new IllegalStateException("Native Create entity not retired");
                var actual = ConstructionMovingJourney.fixtureSnapshot(world(), mixed);
                if (!before.equals(actual)) throw new IllegalStateException("Native Create landing changed components/cells: " + actual);
                var glue = world().getEntitiesOfClass(SuperGlueEntity.class, glueBox.inflate(.1));
                if (glue.size() != 1 || !glue.getFirst().getBoundingBox().equals(glueBox)) throw new IllegalStateException("Native Create glue recovery changed");
                fixtureTransfers = ConstructionMovingJourney.retireFixture(world(), actor(), mixed); glue.getFirst().discard();
                world().removeBlock(MOTOR, false); world().removeBlock(BEARING, false); retiredAt = world().getGameTime(); return actual;
            }); row.add("landed", after); row.addProperty("elapsedTicks", server(() -> world().getGameTime()) - started);
            row.add("explicitFixtureItemTransfers", fixtureTransfers); phase = 4; return null;
        }
        if (phase == 4) {
            var effects = ConstructionSurfaceProbe.effects(mc); row.add("teardownEffects", effects);
            var sounds = createSounds(); row.add("activeNativeCreateSounds", sounds);
            boolean empty = server(() -> {
                for (var p : ConstructionMovingJourney.fixturePositions(mixed)) if (!world().getBlockState(p).isAir() || world().getBlockEntity(p) != null) return false;
                return world().getBlockState(MOTOR).isAir() && world().getBlockState(BEARING).isAir() && ConstructionMovingJourney.fixtureMaterialDrops(world()).isEmpty();
            });
            boolean clientEmpty = ConstructionMovingJourney.fixtureMaterialDrops(mc.level).isEmpty()
                    && mc.level.getEntitiesOfClass(SuperGlueEntity.class, glueBox.inflate(.1)).isEmpty();
            long now = server(() -> world().getGameTime());
            boolean quiet = empty && clientEmpty && ConstructionSurfaceProbe.effectsQuiet(effects) && sounds.isEmpty();
            if (!quiet) quietSince = -1; else if (quietSince < 0) quietSince = now;
            row.addProperty("nativeTicksAfterTeardown", now - retiredAt);
            row.addProperty("observedQuietSpanTicks", quietSince < 0 ? 0 : now - quietSince);
            if (now - retiredAt < 20 || quietSince < 0 || now - quietSince < 12) return null;
            mc.options.hideGui = guiBefore;
            var checks = new JsonObject();
            for (var key : List.of("native_motor_and_bearing_authority", "real_server_and_client_rotation", "native_return_without_angle_write", "native_landing_component_and_cell_identity", "typed_fixture_retirement")) checks.addProperty(key, true);
            checks.addProperty("stable_teardown_effect_barrier", true);
            if (mixed) checks.addProperty("native_offgrid_carried_cell", true); return checks;
        }
        throw new IllegalStateException("Unexpected Create fixture phase");
    }

    private MechanicalBearingBlockEntity bearing() { return (MechanicalBearingBlockEntity) world().getBlockEntity(BEARING); }
    private JsonArray createSounds() throws Exception {
        var manager = mc.getSoundManager(); var f = manager.getClass().getDeclaredField("soundEngine"); f.setAccessible(true); var engine = f.get(manager);
        var c = engine.getClass().getDeclaredField("instanceToChannel"); c.setAccessible(true); var channels = (java.util.Map<?, ?>) c.get(engine);
        if (channels.size() > 4096) throw new IllegalStateException("Native sound observation exceeded4096 channels");
        var result = new JsonArray();
        for (var key : new java.util.ArrayList<>(channels.keySet())) if (key instanceof net.minecraft.client.resources.sounds.SoundInstance s
                && s.getLocation().getNamespace().equals("create") && s.getLocation().getPath().contains("contraption")
                && new AABB(AT).inflate(8).contains(s.getX(),s.getY(),s.getZ()) && manager.isActive(s)) result.add(s.getLocation().toString());
        return result;
    }
    private CreativeMotorBlockEntity motor() { return (CreativeMotorBlockEntity) world().getBlockEntity(MOTOR); }
    private ServerLevel world() { return mc.getSingleplayerServer().overworld(); }
    private net.minecraft.server.level.ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T server(Supplier<T> action) throws Exception {
        access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return action.get(); }).get(10, TimeUnit.SECONDS);
    }
}
