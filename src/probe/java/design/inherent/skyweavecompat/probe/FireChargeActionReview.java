/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.mehvahdjukaar.amendments.common.entity.MediumFireball;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.phys.AABB;

/** Original item use, redstone/scheduled dispenser dispatch, and naturally ticking projectiles. */
final class FireChargeActionReview {
    private final MinecraftServer server;
    private final JsonObject result = new JsonObject();
    private final JsonArray frames = new JsonArray();
    private final BlockPos dispenser = new BlockPos(12, 80, 12);
    private final AABB arena = new AABB(0, 78, 0, 24, 110, 24);
    private ServerPlayer actor;
    private MediumFireball thrown, dispensed;
    private int ticks;
    private boolean started, done, ownDispenser, ownPower;
    private final java.util.Set<BlockPos> ownedFloor = new java.util.LinkedHashSet<>();
    private double initialThrownY, initialDispenserY;

    FireChargeActionReview(MinecraftServer server) { this.server = server; result.add("frames", frames); }
    JsonObject tick() {
        if (done) return result;
        try {
            if (!started) { start(); started = true; return null; }
            require(++ticks < 40, "Native fire-charge tick budget expired");
            var world = server.overworld(); var row = new JsonObject(); row.addProperty("tick", ticks);
            require(thrown != null && thrown.isAlive() && thrown.getOwner() == actor, "Original thrown projectile retired or changed owner early");
            row.addProperty("thrownYVelocity", thrown.getDeltaMovement().y); row.addProperty("thrownTickCount", thrown.tickCount);
            var projectiles = world.getEntitiesOfClass(MediumFireball.class, arena);
            require(projectiles.size() <= 2, "Unexpected additional native fire charge");
            for (var projectile : projectiles) if (projectile != thrown && dispensed == null) {
                require(projectile.getOwner() == null && !projectile.isNoGravity(), "Dispenser projectile owner/gravity differs");
                dispensed = projectile; initialDispenserY = projectile.getDeltaMovement().y;
                result.addProperty("dispenserProjectileUuid", projectile.getUUID().toString());
            }
            if (dispensed != null) { row.addProperty("dispenserYVelocity", dispensed.getDeltaMovement().y); row.addProperty("dispenserTickCount", dispensed.tickCount); }
            frames.add(row);
            if (ticks < 10) return null;
            require(dispensed != null && thrown.tickCount >= 6 && dispensed.tickCount >= 3, "Native world did not tick both original projectiles");
            require(thrown.getDeltaMovement().y < initialThrownY && dispensed.getDeltaMovement().y < initialDispenserY, "Selected native gravity did not lower upward velocity");
            var inventory = (DispenserBlockEntity)world.getBlockEntity(dispenser);
            require(inventory != null && inventory.getItem(0).is(Items.FIRE_CHARGE) && inventory.getItem(0).getCount() == 1, "Original dispenser did not consume exactly one charge");
            require(actor.getMainHandItem().is(Items.FIRE_CHARGE) && actor.getMainHandItem().getCount() == 1, "Player charge custody changed after the native action");
            result.addProperty("nativeThrowAndDispenserCost", true); result.addProperty("naturalGravityTicks", true); result.addProperty("passed", true);
            cleanup(); result.addProperty("resetClean", true); done = true; return result;
        } catch (Throwable failure) {
            failure.printStackTrace(); result.addProperty("passed", false); result.addProperty("error", failure.toString());
            try { cleanup(); result.addProperty("resetClean", true); } catch (Throwable reset) { result.addProperty("resetClean", false); result.addProperty("resetError", reset.toString()); }
            done = true; return result;
        }
    }
    private void start() {
        var world = server.overworld(); require(world.getEntitiesOfClass(MediumFireball.class, arena).isEmpty(), "Fire-charge arena already occupied");
        require(world.getBlockState(dispenser).isAir() && world.getBlockState(dispenser.east()).isAir(), "Dispenser arena is not empty");
        for (int x = 7; x <= 9; x++) for (int z = 9; z <= 11; z++) { var p = new BlockPos(x,79,z); require(world.getBlockState(p).isAir(), "Fire actor floor is not empty"); ownedFloor.add(p); world.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState()); }
        actor = ProbePlayers.stationary(server, "FireAction", new BlockPos(8,80,10)); actor.setGameMode(GameType.SURVIVAL);
        actor.getAbilities().flying = false; actor.getInventory().clearContent(); actor.setXRot(-45); actor.setYRot(0);
        actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FIRE_CHARGE, 2));
        var outcome = actor.gameMode.useItem(actor, world, actor.getMainHandItem(), InteractionHand.MAIN_HAND);
        var projectiles = world.getEntitiesOfClass(MediumFireball.class, arena);
        require(outcome.consumesAction() && projectiles.size() == 1 && actor.getMainHandItem().getCount() == 1, "Native thrown charge dispatch/cost differs");
        thrown = projectiles.getFirst(); require(thrown.getOwner() == actor && !thrown.isNoGravity(), "Native thrown owner/gravity differs"); initialThrownY = thrown.getDeltaMovement().y;
        var before = actor.getMainHandItem().copy(); actor.gameMode.useItem(actor, world, actor.getMainHandItem(), InteractionHand.MAIN_HAND);
        require(ItemStack.matches(before, actor.getMainHandItem()) && world.getEntitiesOfClass(MediumFireball.class, arena).size() == 1, "Native cooldown allowed another throw/cost");
        actor.setGameMode(GameType.SPECTATOR); actor.gameMode.useItem(actor, world, actor.getMainHandItem(), InteractionHand.MAIN_HAND);
        require(ItemStack.matches(before, actor.getMainHandItem()) && world.getEntitiesOfClass(MediumFireball.class, arena).size() == 1, "Spectator refusal changed projectile or custody"); actor.setGameMode(GameType.SURVIVAL);
        ownDispenser = true; world.setBlockAndUpdate(dispenser, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.UP));
        var inventory = (DispenserBlockEntity)world.getBlockEntity(dispenser); require(inventory != null, "Native dispenser tile missing"); inventory.setItem(0, new ItemStack(Items.FIRE_CHARGE, 2));
        ownPower = true; world.setBlockAndUpdate(dispenser.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        result.addProperty("thrownProjectileUuid", thrown.getUUID().toString()); result.addProperty("cooldownAndSpectatorRefusals", true);
        result.addProperty("scope", "Original native useItem and real redstone-triggered scheduled dispenser, paid Survival charge counts, native world projectile ticks/gravity and scoped teardown. Registered mock endpoint; no remote, client effects, collision/explosion/deflection or full projectile-family claim.");
    }
    private void cleanup() {
        var world = server.overworld();
        if (thrown != null) thrown.discard(); if (dispensed != null) dispensed.discard();
        if (ownDispenser) {
            require(world.getBlockState(dispenser).is(Blocks.DISPENSER) || world.getBlockState(dispenser).isAir(), "Owned dispenser changed before cleanup");
            var tile = world.getBlockEntity(dispenser); if (tile instanceof DispenserBlockEntity inventory) inventory.clearContent();
            world.setBlockAndUpdate(dispenser, Blocks.AIR.defaultBlockState());
        }
        if (ownPower) { require(world.getBlockState(dispenser.east()).is(Blocks.REDSTONE_BLOCK), "Owned power changed before cleanup"); world.setBlockAndUpdate(dispenser.east(), Blocks.AIR.defaultBlockState()); }
        if (actor != null) { actor.getInventory().clearContent(); server.getPlayerList().remove(actor); ((io.netty.channel.embedded.EmbeddedChannel)actor.connection.getConnection().channel()).finishAndReleaseAll(); }
        for (var pos : ownedFloor) { require(world.getBlockState(pos).is(Blocks.STONE), "Owned fire floor changed before cleanup"); world.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()); }
        require(world.getEntitiesOfClass(MediumFireball.class, arena).isEmpty() && world.getBlockEntity(dispenser) == null, "Owned fire-charge objects did not retire");
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
