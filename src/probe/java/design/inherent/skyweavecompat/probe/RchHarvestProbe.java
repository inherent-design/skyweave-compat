package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.github.jamalam360.rightclickharvest.RightClickHarvest;
import io.github.jamalam360.rightclickharvest.Config;
import io.github.jamalam360.rightclickharvest.neoforge.RightClickHarvestNeoForgeEvents;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Actual transformed RCH entry/helper calls in an arranged, disposable dedicated world. */
final class RchHarvestProbe {
    private MinecraftServer pending;
    private ServerLevel level;
    private FakePlayer player;
    private final BlockPos base = new BlockPos(100, 80, 100);
    private final ArrayList<ItemStack> drops = new ArrayList<>();
    private final JsonArray cases = new JsonArray();
    private Predicate<BlockPos> denyBreak = pos -> false, denyPlace = pos -> false;
    private int rewards, harvests;
    RchHarvestProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending == null) return;
            var server = pending; pending = null; run(server);
        });
    }
    private void run(MinecraftServer server) {
        var report = new JsonObject(); level = server.overworld();
        player = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("d498d028-cb7b-4d88-b02f-d5d1358c39ca"), "RchFixture"));
        player.setGameMode(GameType.SURVIVAL); player.setPos(Vec3.atCenterOf(base));
        java.util.function.Consumer<EntityJoinLevelEvent> capture = event -> {
            if (event.getLevel() != level) return;
            if (event.getEntity() instanceof ItemEntity item) { drops.add(item.getItem().copy()); event.setCanceled(true); }
            if (event.getEntity() instanceof ExperienceOrb orb) { rewards += orb.getValue(); event.setCanceled(true); }
        };
        java.util.function.Consumer<BlockEvent.BreakEvent> breaks = event -> {
            if (event.getPlayer() == player && denyBreak.test(event.getPos())) event.setCanceled(true);
        };
        java.util.function.Consumer<BlockEvent.EntityPlaceEvent> places = event -> {
            if (event.getEntity() == player && denyPlace.test(event.getPos())) event.setCanceled(true);
        };
        java.util.function.Consumer<RightClickHarvestNeoForgeEvents.AfterHarvest> after = event -> harvests++;
        NeoForge.EVENT_BUS.addListener(capture); NeoForge.EVENT_BUS.addListener(breaks);
        NeoForge.EVENT_BUS.addListener(places); NeoForge.EVENT_BUS.addListener(after);
        var config = RightClickHarvest.CONFIG.get();
        boolean hoe = config.requireHoe, radius = config.harvestInRadius;
        var hunger = config.hungerLevel; var xp = config.experienceType;
        try {
            config.requireHoe = false; config.harvestInRadius = true;
            config.hungerLevel = Config.HungerLevel.NONE; config.experienceType = Config.ExperienceType.REWARD;
            boolean enabled = !System.getProperty("neighbors.probe.rch").equals("off");
            if (enabled) { consistency(); expanded(); footprints(); } else original();
            report.addProperty("passed", true); report.addProperty("enabled", enabled);
        } catch (Throwable failure) {
            report.addProperty("passed", false); report.addProperty("error", failure.toString()); failure.printStackTrace();
        } finally {
            config.requireHoe = hoe; config.harvestInRadius = radius; config.hungerLevel = hunger; config.experienceType = xp;
            NeoForge.EVENT_BUS.unregister(capture); NeoForge.EVENT_BUS.unregister(breaks);
            NeoForge.EVENT_BUS.unregister(places); NeoForge.EVENT_BUS.unregister(after);
        }
        report.add("cases", cases); report.addProperty("nativeHarvestCallbacks", harvests); report.addProperty("nativeRewardXp", rewards);
        report.addProperty("scope", "Native RCH entry/helpers/events/loot with arranged FakePlayer; no physical input, client prediction, full playing-pack, elapsed growth, or grape extension claim");
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("rch-proof.json"), report.toString()); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
    }
    private void expanded() {
        for (boolean kelp : new boolean[]{false, true}) {
            column(kelp, 4); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HOE));
            int before = harvests; check(use(base.above(3)) == InteractionResult.SUCCESS, "Column refused");
            check(count(kelp ? Items.KELP : Items.BAMBOO) == 3, "Column loot not once per cut");
            check(level.getBlockState(base).is(kelp ? Blocks.KELP : Blocks.BAMBOO), "Root/head lost");
            for (int y = 1; y < 4; y++) check(kelp ? level.getFluidState(base.above(y)).is(Fluids.WATER) : level.isEmptyBlock(base.above(y)), "Column fluid/clearance changed");
            check(harvests == before + 1 && player.getMainHandItem().getDamageValue() == 1, "Column charged more than one harvest");
            check(use(base) == InteractionResult.PASS && harvests == before + 1, "Single root harvested again");
            mark(kelp ? "kelp-root-water-loot-repeat" : "bamboo-root-loot-repeat");
            for (boolean place : new boolean[]{false, true}) {
                column(kelp, 4); var top = base.above(3); var original = level.getBlockState(top);
                if (place) denyPlace = top::equals; else denyBreak = top::equals;
                before = harvests; int reward = rewards;
                check(use(base) == InteractionResult.FAIL, "Protected upper cell did not refuse");
                check(level.getBlockState(top).equals(original) && level.getBlockState(base.above()).is(kelp ? Blocks.KELP_PLANT : Blocks.BAMBOO)
                        && drops.isEmpty() && rewards == reward && harvests == before, "Denied column partially harvested");
                denyBreak = pos -> false; denyPlace = pos -> false; mark("column-upper-" + (place ? "place" : "break") + "-denial");
            }
        }
        for (boolean melon : new boolean[]{false, true}) for (var direction : Direction.Plane.HORIZONTAL) for (boolean clickStem : new boolean[]{false, true}) {
            clear(); var stemPos = pair(base, melon, direction); player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            int before = harvests; check(use(clickStem ? stemPos : base) == InteractionResult.SUCCESS, "Attached fruit refused");
            check(level.isEmptyBlock(base), "Fruit retained");
            var state = level.getBlockState(stemPos);
            check(state.is(melon ? Blocks.MELON_STEM : Blocks.PUMPKIN_STEM) && state.getValue(StemBlock.AGE) == 7, "Mature stem not retained");
            check(count(melon ? Items.MELON_SLICE : Items.PUMPKIN) > 0 && harvests == before + 1, "Fruit native loot/callback wrong");
            check(use(stemPos) == InteractionResult.PASS && harvests == before + 1, "Fruit duplicated");
            mark((melon ? "melon" : "pumpkin") + "-" + direction + "-" + (clickStem ? "stem" : "fruit"));
        }
        clear(); level.setBlockAndUpdate(base, Blocks.MELON.defaultBlockState());
        check(use(base) == InteractionResult.PASS && drops.isEmpty(), "Unattached melon harvested"); mark("unattached-fruit");
        clear(); level.setBlockAndUpdate(base, Blocks.BAMBOO_SAPLING.defaultBlockState());
        check(use(base) == InteractionResult.PASS, "Bamboo shoot harvested"); mark("shoot-preserved");
        var config = RightClickHarvest.CONFIG.get();
        column(false, 3); player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); config.requireHoe = true;
        check(use(base) == InteractionResult.PASS && drops.isEmpty(), "Hoe requirement bypassed"); config.requireHoe = false;
        player.setShiftKeyDown(true); player.setPose(net.minecraft.world.entity.Pose.CROUCHING); check(player.isCrouching(), "Fixture did not enter native crouching pose"); check(use(base) == InteractionResult.PASS && drops.isEmpty(), "Crouch bypass consumed"); player.setShiftKeyDown(false); player.setPose(net.minecraft.world.entity.Pose.STANDING); mark("native-hoe-and-crouch-gates");
        column(false, 3); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BAMBOO));
        check(RightClickHarvest.onBlockUse(player, level, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(base.above(2)), Direction.UP, base.above(2), false), true) == InteractionResult.PASS, "Planting top consumed"); mark("column-top-placement");
        clear(); for (int x = -1; x <= 1; x++) pair(base.offset(x, 0, 0), false, Direction.SOUTH);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_HOE)); int before = harvests;
        check(use(base) == InteractionResult.SUCCESS && count(Items.PUMPKIN) == 3 && harvests == before + 3, "Hoe radius duplicate/missing fruit"); mark("hoe-radius-three-fruits-deduplicated");
        clear(); for (int x = -1; x <= 1; x++) pair(base.offset(x, 0, 0), false, Direction.SOUTH);
        denyBreak = base::equals; before = harvests;
        check(use(base) == InteractionResult.FAIL && harvests == before && drops.isEmpty() && level.getBlockState(base.east()).is(Blocks.PUMPKIN), "Denied primary still harvested radius"); denyBreak = pos -> false; mark("denied-primary-no-radius");
        clear(); player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        level.setBlockAndUpdate(base.below(), Blocks.FARMLAND.defaultBlockState());level.setBlockAndUpdate(base, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        check(use(base) == InteractionResult.SUCCESS && level.getBlockState(base).getValue(CropBlock.AGE) == 0, "Native wheat regressed");mark("native-wheat-control");
        check(rewards > 0, "Configured native REWARD produced no observed XP");
    }
    private void wheatGrid() {
        clear();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            var pos = base.offset(x, 0, z);
            level.setBlock(pos.below(), Blocks.FARMLAND.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), 2);
        }
    }
    private int picked() {
        int count = 0;
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            var state = level.getBlockState(base.offset(x, 0, z));
            if (state.is(Blocks.WHEAT) && state.getValue(CropBlock.AGE) == 0) count++;
        }
        return count;
    }
    private void footprints() {
        net.minecraft.world.item.Item[] tools = {Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE, Items.GOLDEN_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE};
        int[] counts = {2, 5, 9, 13, 13, 25};
        for (int i = 0; i < tools.length; i++) for (var facing : Direction.Plane.HORIZONTAL) {
            wheatGrid(); player.setYRot(facing.toYRot()); check(player.getDirection() == facing, "Fixture facing mismatch");
            var tool = new ItemStack(tools[i]); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            check(use(base) == InteractionResult.SUCCESS && picked() == counts[i], "Native crop footprint mismatch: " + tools[i] + "/" + facing);
            check(tool.getDamageValue() == counts[i], "Per-crop native wear changed");
            if (i == 0) check(level.getBlockState(base.relative(facing)).getValue(CropBlock.AGE) == 0
                    && level.getBlockState(base.relative(facing.getOpposite())).getValue(CropBlock.AGE) == 7, "Wood forward rectangle misplaced");
            if (i == 1) check(level.getBlockState(base.offset(1, 0, 1)).getValue(CropBlock.AGE) == 7, "Stone cross includes corners");
            if (i == 2) check(level.getBlockState(base.offset(1, 0, 1)).getValue(CropBlock.AGE) == 0, "Iron square excludes corners");
            if (i == 3 || i == 4) check(level.getBlockState(base.offset(2, 0, 0)).getValue(CropBlock.AGE) == 0
                    && level.getBlockState(base.offset(2, 0, 2)).getValue(CropBlock.AGE) == 7, "Gold/diamond Manhattan footprint wrong");
            if (i == 5) check(level.getBlockState(base.offset(3, 0, 0)).getValue(CropBlock.AGE) == 0
                    && level.getBlockState(base.offset(2, 0, 2)).getValue(CropBlock.AGE) == 7, "Netherite Manhattan footprint wrong");
            mark("native-footprint-" + i + "-" + facing);
        }
        wheatGrid(); check(use(base) == InteractionResult.SUCCESS && picked() == 1, "Bare-hand harvesting spread"); mark("no-hoe-single");
        wheatGrid(); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_HOE));
        var config = RightClickHarvest.CONFIG.get(); config.harvestInRadius = false;
        check(use(base) == InteractionResult.SUCCESS && picked() == 1, "RCH area toggle ignored"); config.harvestInRadius = true; mark("native-area-toggle-single");
        wheatGrid(); var fragile = new ItemStack(Items.GOLDEN_HOE); int durability = fragile.getMaxDamage();
        check(durability == 32, "Golden hoe maximum durability changed"); fragile.setDamageValue(durability - 1); player.setItemInHand(InteractionHand.MAIN_HAND, fragile);
        check(use(base) == InteractionResult.SUCCESS && picked() == 1 && player.getMainHandItem().isEmpty(), "Harvest continued after hoe broke"); mark("native-wear-toolbreak-stops-batch");
        wheatGrid(); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HOE));
        level.setBlock(base.north(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 2), 2);
        check(use(base) == InteractionResult.SUCCESS && picked() == 8 && level.getBlockState(base.north()).getValue(CropBlock.AGE) == 2, "Unripe neighbor harvested"); mark("mixed-maturity-native-gate");
        wheatGrid(); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HOE)); denyBreak = base::equals;
        check(use(base) == InteractionResult.FAIL && picked() == 0 && drops.isEmpty(), "Denied native primary expanded radius"); denyBreak = pos -> false; mark("native-denied-primary-no-radius");
        wheatGrid(); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HOE)); denyPlace = base.east()::equals;
        check(use(base) == InteractionResult.SUCCESS && picked() == 8 && level.getBlockState(base.east()).getValue(CropBlock.AGE) == 7, "Denied neighbor changed"); denyPlace = pos -> false; mark("native-neighbor-protection-retained");
        wheatGrid(); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HOE));
        level.setBlock(base.east(), Blocks.BEETROOTS.defaultBlockState().setValue(BeetrootBlock.AGE, 3), 2);
        check(level.getBlockState(base.east()).is(RightClickHarvest.BLACKLIST), "Fixture blacklist input missing");
        check(use(base) == InteractionResult.SUCCESS && picked() == 8 && level.getBlockState(base.east()).getValue(BeetrootBlock.AGE) == 3, "Blacklisted neighbor harvested"); mark("mixed-blacklist-native-gate");
        clear(); for (int z = -1; z <= 1; z++) pair(base.offset(0, 0, z), false, Direction.EAST);
        player.setYRot(Direction.SOUTH.toYRot()); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_HOE));
        check(use(base) == InteractionResult.SUCCESS && count(Items.PUMPKIN) == 2
                && level.getBlockState(base.north()).is(Blocks.PUMPKIN), "Fruit and native wood footprint diverged"); mark("fruit-shares-forward-footprint");
    }
    private BlockState crop(String id, int age) {
        var key = net.minecraft.resources.ResourceLocation.parse(id);
        check(net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(key), "Missing crop " + id);
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(key);
        var property = block.getStateDefinition().getProperty("age");
        return block.defaultBlockState().setValue((net.minecraft.world.level.block.state.properties.IntegerProperty) property, age);
    }
    private int age(BlockState state) {
        return state.getValue((net.minecraft.world.level.block.state.properties.IntegerProperty) state.getBlock().getStateDefinition().getProperty("age"));
    }
    private void single(BlockState state) {
        clear(); level.setBlock(base.below(), (state.getBlock() instanceof CropBlock ? Blocks.FARMLAND : Blocks.DIRT).defaultBlockState(), 2); level.setBlock(base, state, 2);
        if (state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT)) level.setBlock(base.above(), Blocks.STONE.defaultBlockState(), 2);
    }
    private void consistency() {
        check(!Blocks.SUGAR_CANE.defaultBlockState().is(RightClickHarvest.RADIUS_HARVEST_BLACKLIST) && !Blocks.CACTUS.defaultBlockState().is(RightClickHarvest.RADIUS_HARVEST_BLACKLIST) && !Blocks.COCOA.defaultBlockState().is(RightClickHarvest.RADIUS_HARVEST_BLACKLIST), "Intended pack radius policy missing");
        for (int age : new int[]{0, 1, 2, 3}) {
            single(Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, age));
            var tool = new ItemStack(Items.IRON_HOE); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            int before = harvests, reward = rewards;
            var result = use(base);
            check(result == (age >= 2 ? InteractionResult.SUCCESS : InteractionResult.PASS), "Berry maturity/entry " + age);
            check(level.getBlockState(base).getValue(SweetBerryBushBlock.AGE) == (age >= 2 ? 1 : age), "Berry plant/regrowth lost");
            check(harvests == before + (age >= 2 ? 1 : 0) && tool.getDamageValue() == (age >= 2 ? 1 : 0), "Berry charged incorrectly");
            if (age >= 2) check(count(Items.SWEET_BERRIES) >= (age == 3 ? 2 : 1) && count(Items.SWEET_BERRIES) <= (age == 3 ? 3 : 2) && rewards >= reward && rewards <= reward + 2, "Berry native yield/reward");
            else check(drops.isEmpty() && rewards == reward, "Immature berry yielded");
            mark("native-sweet-berry-age-" + age);
        }
        for (var block : new Block[]{Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT}) for (boolean ripe : new boolean[]{false, true}) {
            single(block.defaultBlockState().setValue(CaveVines.BERRIES, ripe));
            check(use(base) == (ripe ? InteractionResult.SUCCESS : InteractionResult.PASS), "Glow berry entry");
            check(level.getBlockState(base).is(block) && !level.getBlockState(base).getValue(CaveVines.BERRIES) && count(Items.GLOW_BERRIES) == (ripe ? 1 : 0), "Vine/yield lost");
            check(use(base) == InteractionResult.PASS, "Glow repeat duplicated"); mark("native-glow-" + block + "-" + ripe);
        }
        single(Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3));
        level.setBlock(base.south().below(), Blocks.FARMLAND.defaultBlockState(), 2); level.setBlock(base.south(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), 2);
        player.setYRot(Direction.SOUTH.toYRot()); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_HOE));
        int berryBefore = harvests; check(use(base) == InteractionResult.SUCCESS && harvests == berryBefore + 2, "Berry did not initiate mixed footprint");mark("berry-initiates-mixed-area");
        single(Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, 2).setValue(CocoaBlock.FACING, Direction.NORTH));
        level.setBlock(base.north(), Blocks.JUNGLE_LOG.defaultBlockState(), 2); level.setBlock(base.east().north(), Blocks.JUNGLE_LOG.defaultBlockState(), 2);
        level.setBlock(base.east(), Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, 2).setValue(CocoaBlock.FACING, Direction.NORTH), 2);
        player.setYRot(Direction.EAST.toYRot()); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_HOE));
        int cocoaBefore = harvests; check(use(base) == InteractionResult.SUCCESS && harvests == cocoaBefore + 2 && count(Items.COCOA_BEANS) == 4 && level.getBlockState(base.east()).getValue(CocoaBlock.FACING) == Direction.NORTH, "Cocoa native seed/facing/area");mark("cocoa-area-native-replant-facing");
        if (design.inherent.skyweavecompat.OptionalIntegrations.loaded("kaleidoscope_cookery")) cookeryConsistency();
        column(true, 3); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.KELP));
        var up = new BlockHitResult(Vec3.atCenterOf(base.above()), Direction.UP, base.above(), false);
        check(RightClickHarvest.onBlockUse(player, level, InteractionHand.MAIN_HAND, up, true) == InteractionResult.PASS && drops.isEmpty(), "Kelp body placement bypass lost");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(RightClickHarvest.onBlockUse(player, level, InteractionHand.MAIN_HAND, up, true) == InteractionResult.SUCCESS && count(Items.KELP) == 2, "Empty hand confused with kelp body item");mark("kelp-body-up-placement-and-empty-hand");
        for (var block : new Block[]{Blocks.BAMBOO, Blocks.KELP, Blocks.SUGAR_CANE, Blocks.CACTUS}) {
            clear();
            for (int x = 0; x <= 1; x++) {
                level.setBlock(base.offset(x, -1, x), Blocks.SAND.defaultBlockState(), 2);
                for (int y = 0; y < 3; y++) level.setBlock(base.offset(x, y, x), block == Blocks.KELP && y < 2 ? Blocks.KELP_PLANT.defaultBlockState() : block.defaultBlockState(), 2);
            }
            level.setBlock(base.offset(0, -1, -1), Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(base.offset(1, -1, 0), Blocks.WATER.defaultBlockState(), 2);
            player.setYRot(Direction.EAST.toYRot()); var tool = new ItemStack(Items.IRON_HOE); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            int before = harvests;
            var outcome = use(base.above(2)); check(outcome == InteractionResult.SUCCESS && harvests == before + 2 && tool.getDamageValue() == 2, "Column did not initiate shared area " + block + " result=" + outcome + " count=" + (harvests-before) + " wear=" + tool.getDamageValue() + " root=" + level.getBlockState(base) + " neighbor=" + level.getBlockState(base.offset(1,0,1)));
            check(level.getBlockState(base).is(block) && level.getBlockState(base.offset(1, 0, 1)).is(block), "Column base lost " + block);
            mark("column-area-root-anchor-" + block);
        }
    }
    private void cookeryConsistency() {
        String[] ids = {"tomato_crop", "chili_crop", "tea_tree"};
        for (String id : ids) {
            int max = id.equals("tea_tree") ? 5 : 7, reset = id.equals("tea_tree") ? 3 : 5;
            for (int current = 0; current <= max; current++) {
                single(crop("kaleidoscope_cookery:" + id, current)); int before = harvests;
                check(use(base) == (current == max ? InteractionResult.SUCCESS : InteractionResult.PASS), "Cookery entry " + id + current);
                check(age(level.getBlockState(base)) == (current == max ? reset : current) && harvests == before + (current == max ? 1 : 0), "Cookery regrowth/callback " + id);
                check(drops.stream().mapToInt(ItemStack::getCount).sum() == (current == max ? 1 : 0), "Cookery native pick duplicated or seed deducted " + id);
            }
            single(crop("kaleidoscope_cookery:" + id, max)); level.setBlock(base.south().below(), Blocks.FARMLAND.defaultBlockState(), 2); level.setBlock(base.south(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), 2);
            player.setYRot(Direction.SOUTH.toYRot()); var tool = new ItemStack(Items.WOODEN_HOE); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            int before = harvests; var outcome = use(base); check(outcome == InteractionResult.SUCCESS && harvests == before + 2 && tool.getDamageValue() == 2 && level.getBlockState(base.south()).is(Blocks.WHEAT) && age(level.getBlockState(base.south())) == 0, "Perennial did not initiate footprint " + id + " result=" + outcome + " harvested=" + (harvests-before) + " wear=" + tool.getDamageValue() + " facing=" + player.getDirection() + " neighbor=" + level.getBlockState(base.south()));
            mark("cookery-maturity-yield-regrowth-area-" + id);
        }
        for (int clicked = 0; clicked < 3; clicked++) {
            clear(); var state = crop("kaleidoscope_cookery:rice_crop", 7);
            var location = (net.minecraft.world.level.block.state.properties.IntegerProperty) state.getBlock().getStateDefinition().getProperty("location");
            level.setBlock(base.below(), Blocks.FARMLAND.defaultBlockState(), 2);
            for (int y = 0; y < 3; y++) level.setBlock(base.above(y), state.setValue(location, y).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, y == 0), 2);
            int before = harvests; check(use(base.above(clicked)) == InteractionResult.SUCCESS && harvests == before + 1, "Rice root harvest " + clicked);
            for (int y = 0; y < 3; y++) {
                var after = level.getBlockState(base.above(y)); check(after.is(state.getBlock()) && age(after) == 0 && after.getValue(location) == y, "Rice segment/state lost " + y);
            }
            check(level.getFluidState(base).is(Fluids.WATER) && !drops.isEmpty() && use(base.above(clicked)) == InteractionResult.PASS, "Rice water/yield/repeat");mark("rice-root-route-" + clicked);
        }
        for (boolean place : new boolean[]{false, true}) {
            clear(); var state = crop("kaleidoscope_cookery:rice_crop", 7);
            var location = (net.minecraft.world.level.block.state.properties.IntegerProperty) state.getBlock().getStateDefinition().getProperty("location");
            level.setBlock(base.below(), Blocks.FARMLAND.defaultBlockState(), 2);
            for (int y = 0; y < 3; y++) level.setBlock(base.above(y), state.setValue(location, y).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, y == 0), 2);
            if (place) denyPlace = base.above(2)::equals; else denyBreak = base.above(2)::equals;
            int before = harvests, reward = rewards;
            check(use(base.above()) == InteractionResult.FAIL && harvests == before && rewards == reward && drops.isEmpty(), "Rice upper denial partially harvested");
            for (int y = 0; y < 3; y++) check(age(level.getBlockState(base.above(y))) == 7, "Denied rice state changed");
            denyBreak = pos -> false; denyPlace = pos -> false;mark("rice-upper-" + (place ? "place" : "break") + "-refusal");
        }
        single(crop("kaleidoscope_cookery:tea_tree", 5));
        var sickle = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("kaleidoscope_cookery:sickle"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(sickle));
        check(use(base) == InteractionResult.PASS && age(level.getBlockState(base)) == 5 && drops.isEmpty(), "Disabled sickle picking route escaped");mark("sickle-native-picking-refusal");
        clear(); var ripe = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.setBlock(base.offset(x, -1, z), Blocks.FARMLAND.defaultBlockState(), 2);
        level.setBlock(base.offset(-1, -1, -1), Blocks.DIRT.defaultBlockState(), 2);
        level.setBlock(base, ripe, 2);
        level.setBlock(base.north(), Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3), 2);
        level.setBlock(base.offset(1, 0, -1), Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true), 2);
        level.setBlock(base.east().below(), Blocks.DIRT.defaultBlockState(), 2);
        level.setBlock(base.east(), crop("kaleidoscope_cookery:tea_tree", 5), 2);
        level.setBlock(base.offset(1, 1, -1), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(base.offset(1, 0, 1), crop("kaleidoscope_cookery:tomato_crop", 7), 2);
        level.setBlock(base.south(), crop("kaleidoscope_cookery:chili_crop", 7), 2);
        level.setBlock(base.offset(-1, 0, 1), crop("kaleidoscope_cookery:lettuce_crop", 7), 2);
        pair(base.west(), false, Direction.EAST);
        for (int y = 0; y < 3; y++) level.setBlock(base.offset(-1, y, -1), Blocks.BAMBOO.defaultBlockState(), 2);
        var tool = new ItemStack(Items.IRON_HOE); player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        int before = harvests, reward = rewards;
        check(use(base) == InteractionResult.SUCCESS && harvests == before + 9 && tool.getDamageValue() == 9 && rewards >= reward && rewards <= reward + 18, "Mixed footprint skipped/duplicated target");
        check(age(level.getBlockState(base.east())) == 3 && age(level.getBlockState(base.south())) == 5 && count(Items.PUMPKIN) == 1 && count(Items.BAMBOO) == 2, "Mixed native yield/regrowth");mark("mixed-nine-family-bed");
        for (boolean place : new boolean[]{false, true}) {
            single(crop("kaleidoscope_cookery:chili_crop", 7)); var original = level.getBlockState(base); before = harvests; reward = rewards;
            if (place) denyPlace = base::equals; else denyBreak = base::equals;
            check(use(base) == InteractionResult.FAIL && level.getBlockState(base).equals(original) && drops.isEmpty() && harvests == before && rewards == reward, "Denied native picking acted");
            denyBreak = pos -> false; denyPlace = pos -> false; mark("perennial-" + (place ? "place" : "break") + "-refusal");
        }
    }
    private void original() {
        column(false, 3); check(use(base) == InteractionResult.PASS && level.getBlockState(base.above()).is(Blocks.BAMBOO), "OFF altered bamboo");mark("off-bamboo");
        column(true, 3); check(use(base) == InteractionResult.PASS && level.getBlockState(base.above()).is(Blocks.KELP_PLANT), "OFF altered kelp");mark("off-kelp");
        clear(); var stem = pair(base, false, Direction.EAST); check(use(stem) == InteractionResult.PASS && use(base) == InteractionResult.PASS && drops.isEmpty(), "OFF altered fruit");mark("off-fruit-both-targets");
        net.minecraft.world.item.Item[] legacyTools = {Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE, Items.GOLDEN_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE};
        int[] legacyCounts = {1, 1, 5, 9, 9, 13};
        for (int i = 0; i < legacyTools.length; i++) {
            wheatGrid(); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(legacyTools[i]));
            check(use(base) == InteractionResult.SUCCESS && picked() == legacyCounts[i], "OFF changed native RCH tier geometry");
            mark("off-native-footprint-" + i);
        }
    }
    private void clear() {
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y <= 5; y++) level.setBlock(base.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        drops.clear(); player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }
    private void column(boolean kelp, int height) {
        clear(); level.setBlockAndUpdate(base.below(), Blocks.DIRT.defaultBlockState());
        for (int y = 0; y < height; y++) level.setBlock(base.above(y), kelp
                ? (y == height - 1 ? Blocks.KELP.defaultBlockState() : Blocks.KELP_PLANT.defaultBlockState()) : Blocks.BAMBOO.defaultBlockState(), 2);
    }
    private BlockPos pair(BlockPos fruit, boolean melon, Direction facing) {
        var stem = fruit.relative(facing.getOpposite());
        level.setBlockAndUpdate(stem.below(), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(fruit, (melon ? Blocks.MELON : Blocks.PUMPKIN).defaultBlockState());
        level.setBlockAndUpdate(stem, (melon ? Blocks.ATTACHED_MELON_STEM : Blocks.ATTACHED_PUMPKIN_STEM).defaultBlockState().setValue(AttachedStemBlock.FACING, facing));
        return stem;
    }
    private InteractionResult use(BlockPos pos) { return RightClickHarvest.onBlockUse(player, level, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false), true); }
    private int count(net.minecraft.world.item.Item item) { return drops.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum(); }
    private void mark(String name) { cases.add(name); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
