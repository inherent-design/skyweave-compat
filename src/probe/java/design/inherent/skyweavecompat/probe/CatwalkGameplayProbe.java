package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Paid native actions, with Deco brass first as an unchanged fixture control. */
final class CatwalkGameplayProbe {
    private static final BlockPos POS = new BlockPos(3, 80, 3);
    private static final List<String> FORMS = List.of("catwalk", "catwalk_railing", "catwalk_stairs", "support", "support_wedge");
    static void run(MinecraftServer server, JsonObject report) {
        var rows = new JsonArray(); report.add("gameplay", rows);
        var actor = ProbePlayers.stationary(server, "catwalk", POS.offset(0, 0, 2));
        actor.setGameMode(GameType.SURVIVAL);
        try {
            for (String family : List.of("createdeco:brass", "skyweave_compat:gold", "skyweave_compat:netherite")) {
                for (String form : FORMS) {
                    var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(family + "_" + form));
                    check(block != Blocks.AIR, "Missing test block " + family + "_" + form);
                    var row = new JsonObject(); row.addProperty("id", family + "_" + form); rows.add(row);
                    for (boolean water : List.of(false, true)) {
                        actor.getInventory().clearContent(); actor.setShiftKeyDown(true);
                        actor.setYRot(180); actor.setXRot(0);
                        var level = server.overworld();
                        level.setBlockAndUpdate(POS.below(), Blocks.STONE.defaultBlockState());
                        level.setBlockAndUpdate(POS, water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
                        actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block, 8));
                        click(actor, new BlockHitResult(Vec3.atBottomCenterOf(POS), Direction.UP, POS.below(), false));
                        var state = level.getBlockState(POS);
                        check(state.is(block), "Native placement failed " + family + "_" + form + "/water=" + water + ": " + state);
                        check(actor.getMainHandItem().getCount() == 7, "Placement did not debit exactly one item");
                        check(state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED) == water, "Placement lost water state");
                        var drops = Block.getDrops(state, level, POS, null, actor, new ItemStack(Items.DIAMOND_PICKAXE));
                        check(count(drops, block.asItem()) == 1 && drops.stream().mapToInt(ItemStack::getCount).sum() == 1, "Base native loot lost/duplicated material");
                        actor.getInventory().clearContent();
                        if (block instanceof com.simibubi.create.content.equipment.wrench.IWrenchable) {
                            actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item("create:wrench")));
                            click(actor, new BlockHitResult(Vec3.atCenterOf(POS), Direction.UP, POS, false));
                            check(actor.getInventory().countItem(block.asItem()) == 1, "Native wrench refund lost/duplicated " + family + "_" + form);
                            row.addProperty("recovery", "native wrench");
                        } else {
                            var spawned = new java.util.ArrayList<ItemStack>();
                            java.util.function.Consumer<EntityJoinLevelEvent> observer = event -> {
                                if (event.getLevel() == level && event.getEntity() instanceof ItemEntity entity && entity.position().distanceToSqr(Vec3.atCenterOf(POS)) < 4) {
                                    spawned.add(entity.getItem().copy()); event.setCanceled(true);
                                }
                            };
                            actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
                            NeoForge.EVENT_BUS.addListener(observer);
                            try { check(actor.gameMode.destroyBlock(POS), "Native mining refused " + form); }
                            finally { NeoForge.EVENT_BUS.unregister(observer); }
                            check(count(spawned, block.asItem()) == 1 && spawned.stream().mapToInt(ItemStack::getCount).sum() == 1, "Native mining changed recovery");
                            row.addProperty("recovery", "native mining; block is not IWrenchable");
                        }
                        check(level.getBlockState(POS).isAir() || level.getBlockState(POS).is(Blocks.WATER), "Native recovery did not remove " + form);
                    }
                    row.addProperty("paidDryAndWaterlogged", true); row.addProperty("lootAndRecovery", true);
                }
                installedRails(server, actor, family, rows);
            }
            recipes(server, rows);
            report.addProperty("gameplayPassed", true);
        } finally { server.getPlayerList().remove(actor); }
    }

    private static void installedRails(MinecraftServer server, ServerPlayer actor, String family, JsonArray rows) {
        var level = server.overworld();
        var stairs = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(family + "_catwalk_stairs"));
        var railing = item(family + "_catwalk_railing");
        level.setBlockAndUpdate(POS, stairs.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        actor.getInventory().clearContent(); actor.setShiftKeyDown(false);
        actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(railing, 8));
        for (boolean left : List.of(true, false)) {
            click(actor, side(left));
            check(level.getBlockState(POS).getValue(railProperty(stairs, left)), "Native stair did not install selected rail " + family);
        }
        check(actor.getMainHandItem().getCount() == 6, "Two installed rails did not cost two items");
        var drops = Block.getDrops(level.getBlockState(POS), level, POS, null, actor, new ItemStack(Items.DIAMOND_PICKAXE));
        check(count(drops, stairs.asItem()) == 1 && count(drops, railing) == 2 && drops.stream().mapToInt(ItemStack::getCount).sum() == 3,
                "Installed stair loot lost/duplicated native material " + family);
        actor.getInventory().clearContent(); actor.setShiftKeyDown(true);
        actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item("create:wrench")));
        for (boolean left : List.of(true, false)) {
            click(actor, side(left));
            check(level.getBlockState(POS).is(stairs) && !level.getBlockState(POS).getValue(railProperty(stairs, left)), "Native wrench removed the wrong stair/side");
        }
        check(actor.getInventory().countItem(railing) == 2, "Installed rails returned the wrong material " + family);
        click(actor, new BlockHitResult(Vec3.atCenterOf(POS), Direction.UP, POS, false));
        check(level.getBlockState(POS).isAir() && actor.getInventory().countItem(stairs.asItem()) == 1, "Final stair recovery failed");
        var row = new JsonObject(); row.addProperty("family", family); row.addProperty("installedPaidRails", 2); row.addProperty("nativeLootRails", 2); row.addProperty("wrenchRails", 2); rows.add(row);
    }

    private static void recipes(MinecraftServer server, JsonArray rows) {
        for (String material : List.of("gold", "netherite")) {
            for (String form : FORMS) {
                var id = ResourceLocation.parse("skyweave_compat:" + material + "_" + form);
                var holder = server.getRecipeManager().byKey(id).orElseThrow(() -> new IllegalStateException("Missing native recipe " + id));
                ItemStack output;
                if (form.equals("catwalk_stairs")) {
                    var input = CraftingInput.of(2, 2, List.of(ItemStack.EMPTY, new ItemStack(item("skyweave_compat:" + material + "_catwalk")),
                            new ItemStack(item("skyweave_compat:" + material + "_catwalk")), new ItemStack(item("skyweave_compat:" + material + "_catwalk_railing"))));
                    var nativeRecipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld()).orElseThrow();
                    check(nativeRecipe.id().equals(id), "Another recipe captured the new stair input");
                    output = nativeRecipe.value().assemble(input, server.registryAccess());
                } else if (form.equals("support")) {
                    var ingot = item("minecraft:" + material + "_ingot");
                    var input = CraftingInput.of(3, 3, List.of(ItemStack.EMPTY, new ItemStack(ingot), ItemStack.EMPTY, new ItemStack(ingot), ItemStack.EMPTY, new ItemStack(ingot), ItemStack.EMPTY, new ItemStack(ingot), ItemStack.EMPTY));
                    var nativeRecipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld()).orElseThrow();
                    check(nativeRecipe.id().equals(id), "Another recipe captured the support input");
                    output = nativeRecipe.value().assemble(input, server.registryAccess());
                } else if (form.equals("support_wedge")) {
                    var sheet = item("dndecor:" + material + "_sheet_metal");
                    var input = CraftingInput.of(2, 2, List.of(ItemStack.EMPTY, new ItemStack(sheet), new ItemStack(sheet), new ItemStack(sheet)));
                    var nativeRecipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld()).orElseThrow();
                    check(nativeRecipe.id().equals(id), "Another recipe captured the wedge input");
                    output = nativeRecipe.value().assemble(input, server.registryAccess());
                } else {
                    var input = new SingleRecipeInput(new ItemStack(item("minecraft:" + material + "_ingot")));
                    var nativeRecipe = server.getRecipeManager().getAllRecipesFor(RecipeType.STONECUTTING).stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
                    check(nativeRecipe.value().matches(input, server.overworld()), "Stonecutter refused the native ingot");
                    output = nativeRecipe.value().assemble(input, server.registryAccess());
                }
                int expected = form.equals("catwalk_stairs") ? 2 : form.equals("support_wedge") ? 3 : 4;
                check(output.is(item(id.toString())) && output.getCount() == expected, "Wrong recipe output " + id);
                check(server.getAdvancements().get(ResourceLocation.parse("skyweave_compat:recipes/building_blocks/" + material + "_" + form)) != null, "Missing recipe discovery advancement " + id);
                var row = new JsonObject(); row.addProperty("recipe", holder.id().toString()); row.addProperty("outputCount", output.getCount()); rows.add(row);
            }
        }
    }
    private static BooleanProperty railProperty(Block stairs, boolean left) {
        var property = stairs.getStateDefinition().getProperty(left ? "railing_left" : "railing_right");
        check(property instanceof BooleanProperty, "Native stair rail domain changed: " + stairs.getStateDefinition().getProperties());
        return (BooleanProperty) property;
    }
    private static BlockHitResult side(boolean left) { return new BlockHitResult(Vec3.atCenterOf(POS).add(left ? .3 : -.3, 0, 0), Direction.UP, POS, false); }
    private static void click(ServerPlayer actor, BlockHitResult hit) { actor.gameMode.useItemOn(actor, actor.serverLevel(), actor.getMainHandItem(), InteractionHand.MAIN_HAND, hit); }
    private static Item item(String id) { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing item " + id); return item; }
    private static int count(List<ItemStack> stacks, Item item) { return stacks.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum(); }
    private static void check(boolean pass, String message) { if (!pass) throw new IllegalStateException(message); }
}
