/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Marked, bounded native surface-float journey in an exactly guarded disposable pool. */
final class SurfaceFloatReview {
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final int floor;
    private final LanternPhysicsReview.Access access;
    private final JsonArray samples = new JsonArray();
    private final Class<?> swimming;
    private CompletableFuture<Void> pending;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, health;
    private GameType priorMode;
    private int phase, age, ticks, stable;
    private double floatY, minimumY, stableMin = Double.POSITIVE_INFINITY, stableMax = Double.NEGATIVE_INFINITY;
    private boolean done;
    private final SwimOwnerTrace poseTrace;

    SurfaceFloatReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, java.nio.file.Path output) throws Exception {
        this.mc = mc; this.floor = floor; this.access = access;
        if (!net.neoforged.fml.ModList.get().getModContainerById("amendments")
                .map(m -> m.getModInfo().getVersion().toString().equals("1.21-2.3.6")).orElse(false))
            throw new IllegalStateException("Surface diagnostic requires reviewed Amendments 2.3.6");
        swimming = Class.forName("net.mehvahdjukaar.amendments.common.SurfaceSwimming");
        var configs = Class.forName("net.mehvahdjukaar.amendments.configs.CommonConfigs");
        for (String key : new String[]{"SURFACE_SWIMMING", "SURFACE_AUTO_FLOAT"})
            if (!Boolean.TRUE.equals(((java.util.function.Supplier<?>) configs.getField(key).get(null)).get()))
                throw new IllegalStateException("Surface diagnostic requires selected native " + key);
        report.addProperty("scope", "Native Survival float without Jump -> Sneak dive -> Jump resurface -> float without Jump. Guarded temporary 7x7 pool in existing owned pad. Original movement and clocks; no velocity, pose, swimming-state, health or provider-field writes during action. Not remote, ocean, fishing or pose-fitting qualification.");
        report.add("samples", samples);
        poseTrace = Boolean.getBoolean("skyweave_compat.probe.swimOwner") ? new SwimOwnerTrace(mc, output) : null;
        if(poseTrace!=null) report.add("poseOwners",poseTrace.report);
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check();
        if (++ticks > 900) throw new IllegalStateException("Surface journey exceeded 900 bounded client ticks; preserve fixture");
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join(); pending = null;
        }
        age++;
        if(poseTrace!=null) poseTrace.context(phase,age);
        if (phase == 0) {
            if (anyInput()) throw new IllegalStateException("Surface diagnostic refuses held movement/action inputs");
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot();
            priorMode = mc.gameMode.getPlayerMode();
            pending = server(() -> {
                emptyActor(); quietItems(); var world = actor().serverLevel(); health = actor().getHealth();
                // Verify the complete footprint before the first fixture write.
                for (int x = 8; x <= 14; x++) for (int z = -7; z <= -1; z++) {
                    var base = new BlockPos(x, floor, z);
                    if (!world.getBlockState(base).is(Blocks.STONE) || world.getBlockEntity(base) != null)
                        throw new IllegalStateException("Surface pool requires existing owned stone floor " + base);
                    for (int y = 1; y <= 5; y++)
                        if (!world.getBlockState(base.above(y)).isAir() || world.getBlockEntity(base.above(y)) != null)
                            throw new IllegalStateException("Surface pool refuses occupied cell " + base.above(y));
                }
                for (int x = 8; x <= 14; x++) for (int z = -7; z <= -1; z++)
                    for (int y = 1; y <= 3; y++) world.setBlock(new BlockPos(x, floor + y, z), expected(x, z), 2);
                actor().setGameMode(GameType.SURVIVAL);
                actor().connection.teleport(11.5, floor + 2.6, -3.5, 0, 0);
            });
            phase = 1; age = 0; return false;
        }
        if (phase == 1) {
            if (age > 160) throw new IllegalStateException("Surface native pool/player readiness timed out");
            if (mc.gameMode.getPlayerMode() != GameType.SURVIVAL || !mc.player.isInWater()
                    || mc.player.position().distanceToSqr(new Vec3(11.5, floor + 2.6, -3.5)) > 2) return false;
            phase = 2; age = 0; return false;
        }
        if (phase >= 2 && phase <= 5 && age % 5 == 0) { observe(); return false; }
        if (phase == 2 || phase == 5) {
            if (mc.options.keyJump.isDown() || mc.options.keyShift.isDown())
                throw new IllegalStateException("Auto-float observation requires Jump and Sneak released");
            if (age > 20 && floating() && canFloat()) {
                stable++; stableMin = Math.min(stableMin, mc.player.getY()); stableMax = Math.max(stableMax, mc.player.getY());
            } else stable = 0;
            if (age > 160) throw new IllegalStateException("Native auto-float failed to settle");
            if (stable < 60) return false;
            if(poseTrace!=null) poseTrace.capture(phase==2 ? "first-float" : "returned-float");
            if (stableMax - stableMin > 0.2) throw new IllegalStateException("Native surface height oscillated beyond 0.2 blocks");
            var row = new JsonObject(); row.addProperty("ticksWithoutJump", stable); row.addProperty("minY", stableMin);
            row.addProperty("maxY", stableMax); row.addProperty("status", "pass");
            report.add(phase == 2 ? "firstFloat" : "returnedFloat", row);
            if (phase == 2) {
                floatY = mc.player.getY(); minimumY = floatY;
                mc.options.keyShift.setDown(true); phase = 3; age = 0;
            } else {
                releaseInputs();
                pending = server(() -> {
                    emptyActor(); quietItems(); verifyPool();
                    if (actor().getHealth() != health) throw new IllegalStateException("Surface journey changed health");
                    actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch);
                    actor().setGameMode(priorMode);
                });
                phase = 6; age = 0;
            }
            return false;
        }
        if (phase == 3) {
            minimumY = Math.min(minimumY, mc.player.getY());
            if (age < 30) return false;
            if(poseTrace!=null) poseTrace.capture("dive");
            report.addProperty("nativeDiveDistance", floatY - minimumY);
            if (floatY - minimumY < 0.5 || canFloat()) throw new IllegalStateException("Native Sneak did not allow diving");
            mc.options.keyShift.setDown(false); mc.options.keyJump.setDown(true); phase = 4; age = 0; return false;
        }
        if (phase == 4) {
            if (age > 120) throw new IllegalStateException("Native Jump failed to resurface");
            if (!floating() || mc.player.getY() < floatY - 0.2) return false;
            releaseInputs(); phase = 5; age = 0; stable = 0;
            stableMin = Double.POSITIVE_INFINITY; stableMax = Double.NEGATIVE_INFINITY; return false;
        }
        if (phase == 6) {
            if (age < 10 || mc.gameMode.getPlayerMode() != priorMode
                    || mc.player.position().distanceToSqr(priorPosition) > 0.1) return false;
            pending = server(() -> {
                verifyPool();
                var world = actor().serverLevel();
                // Retire only admitted unpaid fixture cells, water first, without new drops.
                for (int x = 9; x <= 13; x++) for (int z = -6; z <= -2; z++) for (int y = 1; y <= 3; y++)
                    world.setBlock(new BlockPos(x, floor + y, z), Blocks.AIR.defaultBlockState(), 2);
                for (int x = 8; x <= 14; x++) for (int z = -7; z <= -1; z++) for (int y = 1; y <= 3; y++)
                    world.setBlock(new BlockPos(x, floor + y, z), Blocks.AIR.defaultBlockState(), 2);
            });
            phase = 7; age = 0; return false;
        }
        if (phase == 7) {
            if (age < (poseTrace!=null?35:20)) return false;
            if(poseTrace!=null) {poseTrace.capture("dry");poseTrace.finish();}
            pending = server(() -> {
                emptyActor(); quietItems(); var world = actor().serverLevel();
                for (int x = 8; x <= 14; x++) for (int z = -7; z <= -1; z++) for (int y = 1; y <= 5; y++) {
                    var pos = new BlockPos(x, floor + y, z);
                    if (!world.getBlockState(pos).isAir() || world.getBlockEntity(pos) != null)
                        throw new IllegalStateException("Surface fixture did not retire " + pos);
                }
                if (actor().getHealth() != health) throw new IllegalStateException("Surface reset changed health");
                report.addProperty("nativeReset", "245 cells AIR, no BEs/items, empty inventory/cursor, health unchanged, original mode/position, inputs released");
            });
            phase = 8; return false;
        }
        if (phase == 8) { if(poseTrace!=null) poseTrace.close(); report.addProperty("status", "pass_native_auto_float_dive_resurface"); done = true; return true; }
        throw new IllegalStateException("Unknown surface journey phase");
    }

    void closeObserver() { releaseInputs(); if(poseTrace!=null) poseTrace.close(); }
    void releaseInputs() { mc.options.keyJump.setDown(false); mc.options.keyShift.setDown(false); }
    private boolean anyInput() {
        return mc.options.keyJump.isDown() || mc.options.keyShift.isDown() || mc.options.keyUp.isDown()
                || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()
                || mc.options.keySprint.isDown() || mc.options.keyUse.isDown() || mc.options.keyAttack.isDown();
    }
    private boolean floating() throws Exception { return (Boolean) swimming.getMethod("isFloatingAtSurface", Entity.class).invoke(null, mc.player); }
    private boolean canFloat() throws Exception { return (Boolean) swimming.getMethod("canFloat", Player.class).invoke(null, mc.player); }
    private void observe() throws Exception {
        var row = new JsonObject(); row.addProperty("phase", phase); row.addProperty("age", age);
        row.addProperty("gameTime", mc.level.getGameTime()); row.addProperty("clientY", mc.player.getY());
        row.addProperty("clientVy", mc.player.getDeltaMovement().y); row.addProperty("inWater", mc.player.isInWater());
        row.addProperty("nativeFloating", floating()); row.addProperty("nativeCanFloat", canFloat());
        row.addProperty("jump", mc.options.keyJump.isDown()); row.addProperty("sneak", mc.options.keyShift.isDown());
        samples.add(row);
        pending = server(() -> {
            row.addProperty("serverY", actor().getY()); row.addProperty("serverInWater", actor().isInWater());
            row.addProperty("serverGameTime", actor().serverLevel().getGameTime());
            if (Math.abs(actor().getY() - row.get("clientY").getAsDouble()) > 0.5)
                throw new IllegalStateException("Surface client/server Y differs by more than 0.5");
        });
    }
    private BlockState expected(int x, int z) {
        return (x == 8 || x == 14 || z == -7 || z == -1 ? Blocks.STONE : Blocks.WATER).defaultBlockState();
    }
    private void verifyPool() {
        var world = actor().serverLevel();
        for (int x = 8; x <= 14; x++) for (int z = -7; z <= -1; z++) for (int y = 1; y <= 3; y++) {
            var pos = new BlockPos(x, floor + y, z);
            if (!world.getBlockState(pos).equals(expected(x, z)) || world.getBlockEntity(pos) != null)
                throw new IllegalStateException("Surface pool changed before retirement " + pos);
        }
    }
    private ServerPlayer actor() {
        var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (p == null || !p.isAlive()) throw new IllegalStateException("Missing living owned surface actor");
        return p;
    }
    private void emptyActor() {
        var p = actor();
        if (p.containerMenu != p.inventoryMenu || !p.containerMenu.getCarried().isEmpty()) throw new IllegalStateException("Surface cursor/menu custody");
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (!p.getInventory().getItem(i).isEmpty()) throw new IllegalStateException("Surface requires empty inventory");
    }
    private void quietItems() {
        if (!actor().serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(7, floor, -8, 16, floor + 7, 1)).isEmpty())
            throw new IllegalStateException("Surface corridor contains item entities");
    }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access action) {
        return CompletableFuture.runAsync(() -> { try { access.check(); action.check(); }
            catch (Exception e) { throw new IllegalStateException(e); } }, mc.getSingleplayerServer());
    }
}
