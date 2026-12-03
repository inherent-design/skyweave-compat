/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.api.event.SickleHarvestEvent;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Actual upstream SickleItem.useOn, event bus, plant interactions, loot and cooldown. */
final class SickleHarvestProbe {
    static void run(MinecraftServer server, JsonObject report) {
        var spawns = new java.util.ArrayList<ItemStack>();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> capture = event -> {
            if (event.getLevel() == server.overworld() && event.getEntity() instanceof ItemEntity item
                    && item.getX() >= 95 && item.getX() <= 200 && item.getY() > 75 && item.getY() < 85) {
                spawns.add(item.getItem().copy()); event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, capture);
        try { runCases(server, report, spawns); }
        finally { NeoForge.EVENT_BUS.unregister(capture); }
    }
    private static void runCases(MinecraftServer server, JsonObject report, java.util.List<ItemStack> spawns) {
        boolean repaired = System.getProperty("neighbors.probe.cookery").equals("sickle-repaired");
        var level = server.overworld();
        var player = FakePlayerFactory.getMinecraft(level);
        var rows = new JsonArray(); report.add("cases", rows);
        var pos = new BlockPos(100, 80, 100);
        player.setPos(Vec3.atCenterOf(pos));
        var sickleItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:sickle"));
        check(sickleItem != Items.AIR, "Missing original sickle");
        int index = 0;
        for (String id : java.util.List.of("minecraft:sweet_berry_bush", "kaleidoscope_cookery:chili_crop", "kaleidoscope_cookery:tea_tree", "minecraft:wheat")) {
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
            check(block != Blocks.AIR, "Missing original plant " + id);
            var age = (IntegerProperty) block.getStateDefinition().getProperty("age");
            int maximum = age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElseThrow();
            for (boolean mature : new boolean[]{true, false}) {
                var target = pos.offset(index++ * 10, 0, 0);
                var state = block.defaultBlockState().setValue(age, mature ? maximum : 1);
                level.setBlockAndUpdate(target.below(), id.equals("minecraft:sweet_berry_bush") || id.contains("tea") ? Blocks.DIRT.defaultBlockState() : Blocks.FARMLAND.defaultBlockState());
                var hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
                var reference = new TreeMap<String, Integer>();
                if (mature && !id.equals("minecraft:wheat")) {
                    level.setBlockAndUpdate(target, state);
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    level.random.setSeed(1234);
                    if (id.equals("minecraft:sweet_berry_bush")) state.useWithoutItem(level, player, hit);
                    else state.useItemOn(ItemStack.EMPTY, level, player, InteractionHand.MAIN_HAND, hit);
                    reference.putAll(drops(spawns));
                    check(!reference.isEmpty(), "Native hand harvest produced no observable item-spawn requests " + id);
                }
                level.setBlockAndUpdate(target, state);
                var tool = new ItemStack(sickleItem);
                player.setItemInHand(InteractionHand.MAIN_HAND, tool);
                level.random.setSeed(1234);
                sickleItem.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
                var actual = level.getBlockState(target);
                var loot = drops(spawns);
                int expected = !mature ? 1 : id.equals("minecraft:wheat") ? 0 : id.contains("chili") ? repaired ? 5 : 0 : id.contains("tea") ? repaired ? 3 : 0 : repaired ? 1 : -1;
                if (!mature && id.equals("minecraft:sweet_berry_bush") && !repaired) expected = -1;
                check(expected == -1 ? actual.isAir() : actual.is(block) && actual.getValue(age) == expected, "Wrong harvest stage " + id + " mature=" + mature + " actual=" + actual);
                if (mature && repaired && !id.equals("minecraft:wheat")) check(reference.equals(loot), "Native hand-harvest loot changed " + id + ": " + reference + " vs " + loot);
                if (!mature && repaired) check(loot.isEmpty(), "Immature plant dropped items");
                check(tool.getDamageValue() == 1 && player.getCooldowns().isOnCooldown(sickleItem), "Original durability/cooldown changed");
                var row = new JsonObject(); row.addProperty("block", id); row.addProperty("mature", mature); row.addProperty("state", actual.toString()); row.addProperty("drops", loot.toString()); rows.add(row);
            }
        }
        annualSubclasses(level, player, sickleItem, spawns, rows);
        if (repaired) vanillaBerries(level, player, sickleItem, spawns, rows);
        var target = pos.offset(index * 10, 0, 0);
        var state = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3);
        level.setBlockAndUpdate(target.below(), Blocks.DIRT.defaultBlockState()); level.setBlockAndUpdate(target, state);
        java.util.function.Consumer<SickleHarvestEvent> deny = event -> { if (event.getHarvestPos().equals(target)) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, deny);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(sickleItem));
            sickleItem.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false)));
            check(level.getBlockState(target).equals(state), "Canceled harvest was overridden");
        } finally { NeoForge.EVENT_BUS.unregister(deny); }
        report.addProperty("foreignCancellationPreserved", true);
        var blacklisted = pos.offset((index + 1) * 10, 0, 0);
        var stem = Blocks.MELON_STEM.defaultBlockState().setValue(net.minecraft.world.level.block.StemBlock.AGE, 7);
        check(stem.is(com.github.ysbbbbbb.kaleidoscopecookery.init.tag.TagMod.SICKLE_HARVEST_BLACKLIST),
                "Native Cookery blacklist was not loaded");
        level.setBlockAndUpdate(blacklisted.below(), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(blacklisted, stem);
        int[] blacklistedEvents = {0};
        java.util.function.Consumer<SickleHarvestEvent> blacklistObserver = event -> {
            if (event.getHarvestPos().equals(blacklisted)) blacklistedEvents[0]++;
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, blacklistObserver);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(sickleItem));
            sickleItem.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(blacklisted), Direction.UP, blacklisted, false)));
            check(level.getBlockState(blacklisted).equals(stem) && blacklistedEvents[0] == 0,
                    "Native blacklist did not refuse before the harvest event");
            check(drops(spawns).isEmpty(), "Blacklisted plant produced drops");
        } finally { NeoForge.EVENT_BUS.unregister(blacklistObserver); }
        report.addProperty("nativeBlacklistPreservedBeforeEvent", true);

        var deniedPos = level.getSharedSpawnPos().above(3);
        var deniedState = Blocks.SWEET_BERRY_BUSH.defaultBlockState()
                .setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3);
        level.setBlockAndUpdate(deniedPos.below(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(deniedPos, deniedState);
        var operators = server.getPlayerList().getOps();
        var anchor = new com.mojang.authlib.GameProfile(java.util.UUID.fromString("00000000-0000-0000-0000-000000000081"), "SkyweaveAnchor");
        var previousOperator = operators.get(anchor);
        int[] deniedEvents = {0};
        java.util.function.Consumer<SickleHarvestEvent> permissionObserver = event -> {
            if (event.getHarvestPos().equals(deniedPos)) deniedEvents[0]++;
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, permissionObserver);
        try {
            // Vanilla spawn protection requires a nonempty operator list. This is an owned
            // dedicated fixture; restore the prior entry before returning to the caller.
            operators.add(new net.minecraft.server.players.ServerOpListEntry(anchor, 4, false));
            check(!level.mayInteract(player, deniedPos), "Native permission-refusal fixture was not established");
            player.setPos(Vec3.atCenterOf(deniedPos).add(0, 0, 2));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(sickleItem));
            sickleItem.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(deniedPos), Direction.UP, deniedPos, false)));
            check(level.getBlockState(deniedPos).equals(deniedState) && deniedEvents[0] == 0,
                    "Native permission refusal was bypassed");
        } finally {
            NeoForge.EVENT_BUS.unregister(permissionObserver);
            if (previousOperator == null) operators.remove(anchor); else operators.add(previousOperator);
            player.setPos(Vec3.atCenterOf(pos));
        }
        report.addProperty("nativePermissionRefusalPreservedBeforeEvent", true);
        if (repaired) scopeLifetime(level, player, sickleItem, pos, spawns, report);
        report.addProperty("scope", "Original native area-use/event dispatch and real item-spawn requests intercepted before entity publication; arranged plants/FakePlayer on owned server. No player input, full pack or permission-plugin claim.");
    }
    /** Pick fruit through the actual vanilla callback, retaining every other block property. */
    private static void vanillaBerries(net.minecraft.server.level.ServerLevel level,
            net.minecraft.server.level.ServerPlayer player, net.minecraft.world.item.Item sickle,
            java.util.List<ItemStack> spawns, JsonArray rows) {
        var origin = new BlockPos(100, 80, 230);
        for (int age = 0; age <= 3; age++) {
            var target = origin.offset(age * 10, 0, 0);
            level.setBlockAndUpdate(target.below(), Blocks.DIRT.defaultBlockState());
            var state = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, age);
            berryCase(level, player, sickle, target, state, age > 1, spawns, rows);
        }
        int index = 0;
        for (var block : java.util.List.of(Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT)) {
            for (boolean fruit : new boolean[]{true, false}) {
                var target = origin.offset(index++ * 10, 0, 10);
                level.setBlockAndUpdate(target.above(), Blocks.STONE.defaultBlockState());
                var state = block.defaultBlockState().setValue(CaveVines.BERRIES, fruit);
                if (block == Blocks.CAVE_VINES) state = state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_25, 17);
                berryCase(level, player, sickle, target, state, fruit, spawns, rows);
            }
        }
        var target = origin.offset(0, 0, 20);
        level.setBlockAndUpdate(target.above(2), Blocks.STONE.defaultBlockState());
        var tip = Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true);
        var body = Blocks.CAVE_VINES_PLANT.defaultBlockState().setValue(CaveVines.BERRIES, true);
        level.setBlock(target.above(), body, 2); level.setBlock(target, tip, 2);
        spawns.clear(); var tool = new ItemStack(sickle); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        sickle.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false)));
        check(level.getBlockState(target).equals(tip.setValue(CaveVines.BERRIES, false))
                && level.getBlockState(target.above()).equals(body.setValue(CaveVines.BERRIES, false)), "Mixed vine sweep damaged the vine or left fruit");
        check(drops(spawns).equals(new TreeMap<>(java.util.Map.of("minecraft:glow_berries", 2))), "Mixed vine sweep did not pick exactly two berries");
        check(tool.getDamageValue() == 1 && player.getCooldowns().isOnCooldown(sickle), "Mixed vine sweep changed cost/cooldown");
        var row = new JsonObject(); row.addProperty("block", "mixed_cave_vines"); row.addProperty("picked", 2); rows.add(row);
        var denied = origin.offset(20, 0, 20);
        level.setBlockAndUpdate(denied.above(), Blocks.STONE.defaultBlockState());
        level.setBlock(denied, tip, 2); spawns.clear();
        java.util.function.Consumer<SickleHarvestEvent> cancel = event -> {
            if (event.getHarvestPos().equals(denied)) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, cancel);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(sickle));
            sickle.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(denied), Direction.UP, denied, false)));
            check(level.getBlockState(denied).equals(tip) && drops(spawns).isEmpty(), "Canceled glow berry harvest was overridden");
        } finally { NeoForge.EVENT_BUS.unregister(cancel); }
    }
    private static void berryCase(net.minecraft.server.level.ServerLevel level,
            net.minecraft.server.level.ServerPlayer player, net.minecraft.world.item.Item sickle,
            BlockPos target, BlockState state, boolean fruit, java.util.List<ItemStack> spawns, JsonArray rows) {
        var hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
        spawns.clear(); level.setBlock(target, state, 2); level.random.setSeed(1234);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        state.useWithoutItem(level, player, hit);
        var referenceState = level.getBlockState(target); var referenceLoot = drops(spawns);
        level.setBlock(target, state, 2); level.random.setSeed(1234);
        var tool = new ItemStack(sickle); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        sickle.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var actual = level.getBlockState(target); var loot = drops(spawns);
        check(actual.equals(referenceState) && loot.equals(referenceLoot), "Vanilla berry picking differs from hand harvest: " + state + " -> " + actual + " " + loot);
        check(fruit != loot.isEmpty(), "Wrong fruit presence: " + state + " " + loot);
        check(tool.getDamageValue() == 1 && player.getCooldowns().isOnCooldown(sickle), "Vanilla berry cost/cooldown changed");
        var row = new JsonObject(); row.addProperty("block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        row.addProperty("before", state.toString()); row.addProperty("after", actual.toString()); row.addProperty("drops", loot.toString()); rows.add(row);
    }
    /** BaseCropBlock also has annual subclasses; inheritance is not a regrowth contract. */
    private static void annualSubclasses(net.minecraft.server.level.ServerLevel level,
            net.minecraft.server.level.ServerPlayer player, net.minecraft.world.item.Item sickle,
            java.util.List<ItemStack> spawns, JsonArray rows) {
        var failures = new java.util.ArrayList<String>();
        int index = 0;
        for (String id : java.util.List.of("lettuce", "rice")) {
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("kaleidoscope_cookery:" + id + "_crop"));
            check(block != Blocks.AIR, "Missing annual crop " + id);
            var age = (IntegerProperty) block.getStateDefinition().getProperty("age");
            var location = (IntegerProperty) block.getStateDefinition().getProperty("location");
            int height = id.equals("rice") ? 3 : 1;
            for (boolean mature : new boolean[]{true, false}) {
                for (int clicked = 0; clicked < height; clicked++) {
                    var root = new BlockPos(100, 80, 130 + index++ * 10);
                    int initialAge = mature ? 7 : 1;
                    level.setBlockAndUpdate(root.below(), Blocks.FARMLAND.defaultBlockState());
                    for (int part = 0; part < height; part++) {
                        var state = block.defaultBlockState().setValue(age, initialAge);
                        if (height == 3) state = state.setValue(location, part)
                                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, part == 0);
                        level.setBlock(root.above(part), state, 2);
                    }
                    spawns.clear(); level.random.setSeed(1234);
                    var tool = new ItemStack(sickle); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
                    var hit = new BlockHitResult(Vec3.atCenterOf(root.above(clicked)), Direction.UP, root.above(clicked), false);
                    sickle.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
                    var loot = drops(spawns);
                    var states = new JsonArray();
                    for (int part = 0; part < height; part++) {
                        var actual = level.getBlockState(root.above(part)); states.add(actual.toString());
                        boolean valid = actual.is(block) && actual.getValue(age) == (mature ? 0 : initialAge);
                        if (valid && height == 3) valid = actual.getValue(location) == part
                                && actual.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED) == (part == 0);
                        if (!valid) failures.add(id + " mature=" + mature + " clicked=" + clicked + " part=" + part + ": " + actual);
                    }
                    if (mature == loot.isEmpty()) failures.add(id + " mature=" + mature + " wrong loot: " + loot);
                    check(tool.getDamageValue() == 1 && player.getCooldowns().isOnCooldown(sickle), "Annual crop cost/cooldown changed");
                    var row = new JsonObject(); row.addProperty("block", id); row.addProperty("mature", mature);
                    row.addProperty("clickedPart", clicked); row.add("states", states); row.addProperty("drops", loot.toString()); rows.add(row);
                }
            }
        }
        check(failures.isEmpty(), "Annual subclass harvest failed: " + failures);
    }
    /** Deliberate first-party callback faults, separate from the native Use/event controls above. */
    private static void scopeLifetime(net.minecraft.server.level.ServerLevel level,
            net.minecraft.server.level.ServerPlayer player, net.minecraft.world.item.Item sickle,
            BlockPos origin, java.util.List<ItemStack> spawns, JsonObject report) {
        var outer = origin.offset(20, 0, 0); var inner = origin.offset(40, 0, 0);
        var outerState = mature(level.getBlockState(outer)); var innerState = mature(level.getBlockState(inner));
        level.setBlockAndUpdate(outer, outerState); level.setBlockAndUpdate(inner, innerState);
        var tool = new ItemStack(sickle); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var fault = new IllegalStateException("Owned harvest callback fault");
        var failing = new SickleHarvestEvent(player, tool, inner, innerState) {
            @Override public ItemStack getSickle() {
                check(design.inherent.skyweavecompat.cookery.SickleHarvests.nativeHarvest(player, level, inner), "Missing inner callback scope");
                check(!design.inherent.skyweavecompat.cookery.SickleHarvests.nativeHarvest(player, level, outer), "Outer callback leaked into inner scope");
                throw fault;
            }
        };
        expectFault(failing, fault);
        check(!design.inherent.skyweavecompat.cookery.SickleHarvests.nativeHarvest(player, level, inner), "Failed callback retained its scope");
        var nested = new SickleHarvestEvent(player, tool, outer, outerState) {
            @Override public ItemStack getSickle() {
                check(design.inherent.skyweavecompat.cookery.SickleHarvests.nativeHarvest(player, level, outer), "Missing outer callback scope");
                expectFault(failing, fault);
                check(design.inherent.skyweavecompat.cookery.SickleHarvests.nativeHarvest(player, level, outer), "Nested failure did not restore outer scope");
                return tool;
            }
        };
        spawns.clear(); level.random.setSeed(1234); invokeHarvest(nested);
        check(!drops(spawns).isEmpty(), "Outer native harvest did not resume after nested failure");
        check(!design.inherent.skyweavecompat.cookery.SickleHarvests.nativeHarvest(player, level, outer)
                && !design.inherent.skyweavecompat.cookery.SickleHarvests.nativeHarvest(player, level, inner), "Completed callback retained scope");
        report.addProperty("directCallbackExceptionAndNestedScopeRestoration", true);
    }
    private static BlockState mature(BlockState state) {
        var age = (IntegerProperty) state.getBlock().getStateDefinition().getProperty("age");
        return state.setValue(age, age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElseThrow());
    }
    private static void expectFault(SickleHarvestEvent event, RuntimeException expected) {
        try { invokeHarvest(event); }
        catch (RuntimeException actual) { check(actual == expected, "Unexpected callback failure: " + actual); return; }
        throw new AssertionError("Callback failure was not observed");
    }
    private static void invokeHarvest(SickleHarvestEvent event) {
        try {
            var method = design.inherent.skyweavecompat.cookery.SickleHarvests.class.getDeclaredMethod("harvest", SickleHarvestEvent.class);
            method.setAccessible(true); method.invoke(null, event);
        } catch (java.lang.reflect.InvocationTargetException failure) {
            if (failure.getCause() instanceof RuntimeException runtime) throw runtime;
            if (failure.getCause() instanceof Error error) throw error;
            throw new IllegalStateException(failure.getCause());
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
    }
    private static TreeMap<String, Integer> drops(java.util.List<ItemStack> spawns) {
        var found = new TreeMap<String, Integer>();
        for (var stack : spawns) found.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        spawns.clear();
        return found;
    }
    private static void check(boolean passed, String message) { if (!passed) throw new AssertionError(message); }
}
