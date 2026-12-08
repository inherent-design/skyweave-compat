package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.TackleTable;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Original catch draws on arranged native lava and cloud tackles; no forced pool results or landings. */
final class ClientFishingMediaProbe {
    private ClientFishingMediaProbe() {}

    static void sample(ServerPlayer player, TackleEntity water, ItemStack originalRod, JsonObject proof) {
        var rows = new JsonArray();
        proof.add("otherMedia", rows);
        var level = player.serverLevel();
        int x = 32, z = 8;
        water.discard();
        player.teleportTo(x + .5, 104, z - 2.5);
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, 99, z + dz), Blocks.STONE.defaultBlockState());
            for (int y = 100; y <= 102; y++)
                level.setBlockAndUpdate(new BlockPos(x + dx, y, z + dz), Blocks.LAVA.defaultBlockState());
        }
        require(level.getFluidState(new BlockPos(x, 102, z)).is(net.minecraft.tags.FluidTags.LAVA),
                "Arranged lava pool is not actually lava");
        var lavaRod = originalRod.copy();
        RodTackle.slots(lavaRod).setStackInSlot(RodTackle.HOOK, item("tide:lavaproof_hook"));
        player.setItemInHand(InteractionHand.MAIN_HAND, lavaRod);
        var lava = TackleEntity.placed(player, lavaRod, new Vec3(x + .5, 102.85, z + .5), TackleState.WAIT);
        try {
            require(lava.stats().features().contains(TackleTable.LAVA), "Native lava feature missing on selected hook");
            rows.add(draws("lava", lava, lavaRod));
        } finally { lava.discard(); }

        // Native Ground.tick checks the fluid and hook before entering Settle.
        // Placing directly into Settle would bypass the very admission under test.
        player.setItemInHand(InteractionHand.MAIN_HAND, originalRod);
        var refused = TackleEntity.placed(player, originalRod, new Vec3(x + .5, 102.85, z + .5), TackleState.GROUND);
        try {
            proof.addProperty("ordinaryHookRefusalEntry", refused.state().name());
            proof.addProperty("ordinaryHookRefusalFluid", BuiltInRegistries.FLUID.getKey(level.getFluidState(refused.blockPosition()).getType()).toString());
            for (int tick = 0; tick < 20 && !refused.isRemoved(); tick++) refused.tick();
            proof.addProperty("ordinaryHookLavaRefused", refused.isRemoved());
            proof.addProperty("ordinaryHookBaitAfterRefusal", RodTackle.bait(originalRod).getCount());
            require(refused.isRemoved() && RodTackle.bait(originalRod).getCount() == 32,
                    "Native ordinary-hook refusal or bait retention failed");
        } finally { refused.discard(); }

        for (int height : new int[] {200, level.getMinBuildHeight() - 16}) {
            var cloudRod = originalRod.copy();
            RodTackle.slots(cloudRod).setStackInSlot(RodTackle.HOOK, item("tide:void_hook"));
            player.setItemInHand(InteractionHand.MAIN_HAND, cloudRod);
            player.teleportTo(x + .5, height + 2, z - 2.5);
            var cloud = TackleEntity.placed(player, cloudRod, new Vec3(x + .5, height, z + .5), TackleState.WAIT);
            try {
                require(cloud.cloud() && cloud.stats().features().contains(TackleTable.AIR), "Native cloud feature missing");
                cloud.hover();
                require(cloud.aloft(), "Native hover did not establish air-fishing state");
                rows.add(draws(height < level.getMinBuildHeight() ? "below-world-air" : "high-air", cloud, cloudRod));
            } finally { cloud.discard(); }
        }
        if (Boolean.getBoolean("skyweave_compat.probe.fishingVoidBounds")) {
            int surface = com.li64.tide.data.fishing.mediums.FishingMedium.VOID.getVoidSurface(level);
            for (double height : new double[] {surface - .01, surface, surface + .01}) {
                var rod = originalRod.copy();
                RodTackle.slots(rod).setStackInSlot(RodTackle.HOOK, item("tide:void_hook"));
                player.setItemInHand(InteractionHand.MAIN_HAND, rod);
                player.teleportTo(x + .5, height + 2, z - 2.5);
                var trial = TackleEntity.placed(player, rod, new Vec3(x + .5, height, z + .5), TackleState.WAIT);
                try {
                    trial.hover();
                    require(trial.aloft(), "Boundary fixture did not establish native air state");
                    rows.add(draws("void-boundary", trial, rod));
                } finally { trial.discard(); }
            }
            var end = player.server.getLevel(net.minecraft.world.level.Level.END);
            require(end != null, "Native End fixture unavailable");
            // Owned fixture preparation only; production selection never loads a chunk.
            end.getChunk(new BlockPos(x, 200, z));
            player.teleportTo(end, x + .5, 202, z - 2.5, 0, 0);
            var rod = originalRod.copy();
            RodTackle.slots(rod).setStackInSlot(RodTackle.HOOK, item("tide:void_hook"));
            player.setItemInHand(InteractionHand.MAIN_HAND, rod);
            var sky = TackleEntity.placed(player, rod, new Vec3(x + .5, 200, z + .5), TackleState.WAIT);
            try {
                sky.hover();
                require(sky.aloft(), "End sky fixture did not establish native air state");
                rows.add(draws("end-sky", sky, rod));
            } finally {
                sky.discard();
                player.teleportTo(level, x + .5, 104, z - 2.5, 0, 0);
            }
        }
        proof.addProperty("mediaScope", "512 original CatchRoll draws per arranged lava/high-air/below-world-air tackle, with native equipment and hover state. Invalid ordinary lava hook enters Ground in actual lava and gets at most 20 direct original ticks. No rod-input, natural casting, landing, balance, End, packet, persistence or cost claim.");
    }

    private static JsonObject draws(String medium, TackleEntity tackle, ItemStack rod) {
        var row = new JsonObject();
        row.addProperty("medium", medium);
        row.addProperty("position", tackle.position().toString());
        row.addProperty("nativeAloft", tackle.aloft());
        row.addProperty("height", tackle.getY());
        row.addProperty("dimension", tackle.level().dimension().location().toString());
        row.addProperty("nativeVoidSurface", com.li64.tide.data.fishing.mediums.FishingMedium.VOID.getVoidSurface(tackle.level()));
        row.addProperty("nativeFluid", BuiltInRegistries.FLUID.getKey(tackle.level().getFluidState(tackle.blockPosition()).getType()).toString());
        row.add("nativeFeatures", new com.google.gson.Gson().toJsonTree(tackle.stats().features()));
        var counts = new TreeMap<String, Integer>();
        int empty = 0, fish = 0;
        for (int draw = 0; draw < 512; draw++) {
            var caught = CatchRoll.roll(tackle);
            if (caught.isEmpty()) empty++;
            for (var stack : caught) {
                counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
                if (Catches.isFish(stack.getItem())) fish += stack.getCount();
            }
        }
        row.addProperty("empty", empty);
        row.addProperty("fish", fish);
        row.add("counts", new com.google.gson.Gson().toJsonTree(counts));
        row.addProperty("baitAfterUnlandedDraws", RodTackle.bait(rod).getCount());
        require(RodTackle.bait(rod).getCount() == 32, "Unlanded media sampling consumed bait");
        row.addProperty("status", "OBSERVED");
        return row;
    }

    private static ItemStack item(String id) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        require(!stack.isEmpty(), "Missing native hook: " + id);
        return stack;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
