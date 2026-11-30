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
