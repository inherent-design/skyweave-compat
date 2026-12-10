package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** One real client menu journey. Recovery calls native server gameplay; no fabricated refunds. */
final class ConstructionChiselJourney {
    private static final BlockPos AT = new BlockPos(6, 83, 0), PAD = new BlockPos(6, 82, 2);
    private final String MENU;
    private final boolean woodworking;
    private boolean recipeSelected;
    private final ResourceLocation recipeId;
    private final Minecraft mc;
    @FunctionalInterface interface AccessCheck { void check() throws Exception; }
    private final AccessCheck access;
    private final List<ItemStack> inputs = new ArrayList<>();
    private final List<Integer> destinations = new ArrayList<>();
    private final List<ItemStack> expected = new ArrayList<>();
    private final JsonArray milestones = new JsonArray();
    private final JsonObject baselineParticles;
    private ItemStack table, output;
    private int phase, ingredient, click, outputSlot, colorStart;
    private List<ItemEntity> drops = List.of();
    private boolean captured;

    ConstructionChiselJourney(Minecraft mc, AccessCheck access) throws Exception { this(mc, access, false); }
    ConstructionChiselJourney(Minecraft mc, AccessCheck access, boolean woodworking) throws Exception {
        this.woodworking = woodworking;
        MENU = "com.voxelutopia.ultramarine.world.block.menu." + (woodworking ? "WoodworkingWorkbenchMenu" : "ChiselTableMenu");
        recipeId = ResourceLocation.parse(woodworking ? "ultramarine:acacia_bracket" : "ultramarine:black_white_blue_carved_wood");
        this.mc = mc; this.access = access; access.check();
        baselineParticles = ConstructionParticles.snapshot(mc, AT);
        if (!ConstructionParticles.settled(baselineParticles)) throw new IllegalStateException("Chisel station particle baseline not settled: " + baselineParticles);
        onServer(() -> {
            var level = actor().serverLevel();
            if (!emptyCell(AT) || !emptyCell(AT.below()) || !emptyCell(PAD)
                    || !level.getBlockState(AT).isAir() || !level.getBlockState(AT.below()).isAir()
                    || !level.getBlockState(PAD).isAir() || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)).isEmpty())
                throw new IllegalStateException("Chisel journey requires the exact empty owned station");
            if (!actor().getInventory().isEmpty() || !actor().containerMenu.getCarried().isEmpty())
                throw new IllegalStateException("Unexpected actor custody before chisel journey");
            table = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(woodworking ? "ultramarine:woodworking_workbench" : "ultramarine:chisel_table")));
            if (table.isEmpty()) throw new IllegalStateException("Native chisel table absent");
            var holder = mc.getSingleplayerServer().getRecipeManager().byKey(recipeId).orElseThrow();
            var recipe = holder.value(); var type = recipe.getClass();
            if (!type.getName().equals("com.voxelutopia.ultramarine.data.recipe." + (woodworking ? "WoodworkingRecipe" : "ChiselTableRecipe"))) throw new IllegalStateException("Wrong native recipe kind");
            try {
                if (woodworking) {
                    inputs.add(recipe.getIngredients().getFirst().getItems()[0].copyWithCount(8));
                    destinations.add(Class.forName(MENU).getField("INPUT_SLOT").getInt(null));
                    outputSlot = Class.forName(MENU).getField("RESULT_SLOT").getInt(null);
                } else {
                inputs.add(((Ingredient) type.getMethod("getMaterial").invoke(recipe)).getItems()[0].copyWithCount(8));
                var template = ((Ingredient) type.getMethod("getTemplate").invoke(recipe)).getItems()[0].copyWithCount(1);
                template.set(DataComponents.CUSTOM_NAME, Component.literal("construction-retained-template")); inputs.add(template);
                var menu = Class.forName(MENU); destinations.add(menu.getField("SLOT_MATERIAL").getInt(null));
                destinations.add(menu.getField("SLOT_TEMPLATE").getInt(null));
                colorStart = menu.getField("SLOT_COLOR_START").getInt(null); outputSlot = menu.getField("SLOT_RESULT").getInt(null);
                @SuppressWarnings("unchecked") var colors = (List<Ingredient>) type.getMethod("getColors").invoke(recipe);
                for (int i = 0; i < colors.size(); i++) if (!colors.get(i).isEmpty()) {
                    inputs.add(colors.get(i).getItems()[0].copyWithCount(8)); destinations.add(colorStart + i);
                }
                }
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
            output = recipe.getResultItem(level.registryAccess()).copy();
            if (output.isEmpty()) throw new IllegalStateException("Native recipe result empty");
            for (int i = 0; i < inputs.size(); i++) expected.add(inputs.get(i).copyWithCount(!woodworking && i == 1 ? 1 : 7));
            expected.add(output.copy());
            level.setBlockAndUpdate(AT.below(), Blocks.SMOOTH_STONE.defaultBlockState());
            level.setBlockAndUpdate(PAD, Blocks.SMOOTH_STONE.defaultBlockState());
            actor().teleportTo(level, 6.5, 83, 2.5, java.util.Set.of(), 180, 20);
            actor().setItemInHand(InteractionHand.MAIN_HAND, table.copy()); actor().inventoryMenu.sendAllDataToRemote();
            return true;
        });
    }

    int phase() { return phase * 100 + ingredient * 3 + click; }
    boolean needsCapture() { return phase == 5 && !captured; }
    void captured() { captured = true; }

    JsonObject tick(JsonObject row) throws Exception {
        row.add("stationParticleBaseline", baselineParticles);
        row.addProperty("acquisitionPhase", phase()); row.add("lastAcquisitionState", state());
        if (phase == 0) {
            if (!ItemStack.matches(mc.player.getMainHandItem(), table)) return null;
            var hit = pickAt(new Vec3(6.5, 83.0001, .5), AT.below()); if (hit == null) return null;
            row.addProperty("placementRay", hit.getLocation().toString());
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit); phase = 1;
        } else if (phase == 1) {
            if (!tablePlaced() || !mc.player.getMainHandItem().isEmpty()) return null;
            milestone("placed");
            var shape = mc.level.getBlockState(AT).getShape(mc.level, AT);
            if (shape.isEmpty()) throw new IllegalStateException("Native workstation has no selectable outline");
            var center = shape.bounds().getCenter().add(AT.getX(), AT.getY(), AT.getZ());
            var hit = pickAt(center, AT); if (hit == null) return null;
            row.addProperty("menuEntryRay", hit.getLocation().toString());
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit); phase = 2;
        } else if (phase == 2) {
            if (!mc.player.containerMenu.getClass().getName().equals(MENU)
                    || !onServer(() -> actor().containerMenu.getClass().getName().equals(MENU) && actor().containerMenu.stillValid(actor()))) return null;
            onServer(() -> {
                for (int i = 0; i < inputs.size(); i++) actor().getInventory().setItem(i, inputs.get(i).copy());
                actor().containerMenu.sendAllDataToRemote(); return true;
            }); phase = 3;
        } else if (phase == 3) {
            var specimen = inputs.get(ingredient); var menu = mc.player.containerMenu;
            if (click == 0) {
                if (!ItemStack.matches(mc.player.getInventory().getItem(ingredient), specimen)) return null;
                int source = -1;
                for (var slot : menu.slots) {
                    if (slot.container == mc.player.getInventory() && slot.getContainerSlot() == ingredient) source = slot.index;
                    if (slot instanceof net.neoforged.neoforge.items.SlotItemHandler itemSlot
                            && itemSlot.getItemHandler() instanceof net.neoforged.neoforge.items.wrapper.InvWrapper wrapper
                            && wrapper.getInv() == mc.player.getInventory() && itemSlot.getSlotIndex() == ingredient) source = slot.index;
                }
                if (source < 0) throw new IllegalStateException("Native player inventory source slot absent");
                click(source); click = 1;
            } else if (click == 1) {
                if (!ItemStack.matches(menu.getCarried(), specimen) || !onServer(() -> ItemStack.matches(actor().containerMenu.getCarried(), specimen))) return null;
                click(destinations.get(ingredient)); click = 2;
            } else {
                if (!menu.getCarried().isEmpty() || !ItemStack.matches(menu.slots.get(destinations.get(ingredient)).getItem(), specimen)
                        || !onServer(() -> actor().containerMenu.getCarried().isEmpty()
                            && ItemStack.matches(actor().containerMenu.slots.get(destinations.get(ingredient)).getItem(), specimen))) return null;
                ingredient++; click = 0; if (ingredient == inputs.size()) phase = 4;
            }
        } else if (phase == 4) {
            if (woodworking && !recipeSelected) {
                @SuppressWarnings("unchecked") var recipes = (List<net.minecraft.world.item.crafting.RecipeHolder<?>>) Class.forName(MENU).getMethod("getRecipes").invoke(mc.player.containerMenu);
                int choice = -1; for (int i = 0; i < recipes.size(); i++) if (recipes.get(i).id().equals(recipeId)) choice = i;
                if (choice < 0) return null;
                if (!mc.player.containerMenu.clickMenuButton(mc.player, choice)) throw new IllegalStateException("Native woodworking recipe selection refused");
                mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, choice); recipeSelected = true; return null;
            }
            if (!ItemStack.matches(mc.player.containerMenu.slots.get(outputSlot).getItem(), output)
                    || !onServer(() -> ItemStack.matches(actor().containerMenu.slots.get(outputSlot).getItem(), output))) return null;
            milestone("native-result-offered"); phase = 5;
        } else if (phase == 5) {
            if (!captured) return null;
            row.add("menuWidgetOwners", widgetOwners(mc.screen));
            click(outputSlot); phase = 6;
        } else if (phase == 6) {
            if (!ItemStack.matches(mc.player.containerMenu.getCarried(), output)
                    || !onServer(() -> ItemStack.matches(actor().containerMenu.getCarried(), output))) return null;
            boolean paid = onServer(() -> {
                for (int i = 0; i < inputs.size(); i++)
                    if (!ItemStack.matches(actor().containerMenu.slots.get(destinations.get(i)).getItem(), expected.get(i))) return false;
                return true;
            });
            if (!paid) throw new IllegalStateException("Native material/color/template cost differs from recipe contract");
            milestone(woodworking ? "woodworking-native-material-paid" : "paid-and-template-retained"); mc.player.closeContainer(); phase = 7;
        } else if (phase == 7) {
            if (mc.screen != null || !onServer(() -> actor().containerMenu == actor().inventoryMenu
                    && actor().containerMenu.getCarried().isEmpty() && inventoryMatches(actor().getInventory(), expected))
                    || !mc.player.containerMenu.getCarried().isEmpty() || !inventoryMatches(mc.player.getInventory(), expected)) return null;
            milestone("native-close-returned-inputs");
            onServer(() -> {
                var level = actor().serverLevel();
                if (!tablePlacedServer() || !emptyCell(AT) || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)).isEmpty())
                    throw new IllegalStateException("Unknown table/drop state before native recovery");
                if (!actor().gameMode.destroyBlock(AT) || !level.getBlockState(AT).isAir()) throw new IllegalStateException("Native table recovery refused");
                drops = List.copyOf(level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)));
                if (drops.size() > 1 || drops.stream().anyMatch(e -> !ItemStack.matches(e.getItem(), table)))
                    throw new IllegalStateException("Unexpected native station drops; refusing cleanup");
                actor().teleportTo(6.5, 83, .5); return true;
            }); expected.add(table.copy()); phase = 8;
        } else if (phase == 8) {
            if (!onServer(() -> inventoryMatches(actor().getInventory(), expected) && drops.stream().noneMatch(e -> !e.isRemoved()))
                    || !inventoryMatches(mc.player.getInventory(), expected)) return null;
            var particles = ConstructionParticles.snapshot(mc, AT); row.add("stationParticleReset", particles);
            if (!ConstructionParticles.settled(particles)) return null;
            milestone("native-table-recovered");
            onServer(() -> {
                var level = actor().serverLevel();
                if (!level.getBlockState(AT).isAir() || !emptyCell(AT) || !emptyCell(AT.below()) || !emptyCell(PAD)
                        || !level.getBlockState(AT.below()).is(Blocks.SMOOTH_STONE) || !level.getBlockState(PAD).is(Blocks.SMOOTH_STONE))
                    throw new IllegalStateException("Unknown station state after native recovery");
                level.removeBlock(AT.below(), false); level.removeBlock(PAD, false); return true;
            });
            row.addProperty("recipeId", recipeId.toString()); row.addProperty("woodworking", woodworking); row.add("acquisitionMilestones", milestones); var ids = new JsonArray(); drops.forEach(e -> ids.add(e.getUUID().toString())); row.add("nativeRecoveredDropIds", ids);
            row.addProperty("recoveryScope", "Native server game-mode destruction and actual pickup, not physical mining-duration qualification");
            var checks = new JsonObject();
            for (String key : (woodworking ? List.of("native_placement", "native_menu_recipe", "native_material_cost", "close_returns_inputs", "station_recovered", "client_inventory_matches", "station_particles_settled") : List.of("native_placement", "native_menu_recipe", "material_color_cost", "named_template_retained", "close_returns_inputs", "station_recovered", "client_inventory_matches", "station_particles_settled"))) checks.addProperty(key, true);
            phase = 9; return checks;
        }
        return null;
    }

    static JsonArray widgetOwners(net.minecraft.client.gui.screens.Screen screen) {
        var rows = new JsonArray(); if (screen == null) return rows;
        record Node(net.minecraft.client.gui.components.events.GuiEventListener value, int depth) {}
        var todo = new java.util.ArrayDeque<Node>(); screen.children().forEach(x -> todo.add(new Node(x, 0)));
        int inspected = 0;
        while (!todo.isEmpty() && inspected++ < 128) {
            var node = todo.removeFirst(); var value = node.value();
            if (value instanceof net.minecraft.client.gui.components.AbstractWidget widget) {
                var row = new JsonObject(); row.addProperty("class", value.getClass().getName()); row.addProperty("x", widget.getX()); row.addProperty("y", widget.getY());
                row.addProperty("width", widget.getWidth()); row.addProperty("height", widget.getHeight()); row.addProperty("visible", widget.visible); row.addProperty("message", widget.getMessage().getString()); rows.add(row);
            }
            if (node.depth() < 6 && value instanceof net.minecraft.client.gui.components.events.ContainerEventHandler container)
                container.children().forEach(x -> todo.add(new Node(x, node.depth() + 1)));
        }
        return rows;
    }
    private void click(int slot) { mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, slot, 0, ClickType.PICKUP, mc.player); }
    private BlockHitResult pickAt(Vec3 target, BlockPos expected) {
        var direction = target.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(direction.y, Math.hypot(direction.x, direction.z))));
        var hit = mc.player.pick(5, 1, false);
        return hit instanceof BlockHitResult block && block.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                && block.getBlockPos().equals(expected) ? block : null;
    }
    private ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T onServer(Supplier<T> action) throws Exception {
        access.check();
        return mc.getSingleplayerServer().submit(() -> {
            try { access.check(); }
            catch (Exception failure) { throw new IllegalStateException("Desktop access ended before workstation action", failure); }
            return action.get();
        }).get(5, TimeUnit.SECONDS);
    }
    private boolean emptyCell(BlockPos pos) { var cell = dev.tazer.offgrid.world.Cells.get(actor().serverLevel(), pos); return cell == null || cell.isEmpty(); }
    private boolean tablePlacedServer() { return actor().serverLevel().getBlockState(AT).getBlock().asItem() == table.getItem(); }
    private boolean tablePlaced() throws Exception { return onServer(this::tablePlacedServer) && mc.level.getBlockState(AT).getBlock().asItem() == table.getItem(); }
    private void milestone(String name) throws Exception { var item = state(); item.addProperty("milestone", name); milestones.add(item); }
    private JsonObject state() throws Exception {
        var result = onServer(() -> {
            var value = new JsonObject(); value.addProperty("worldBlock", BuiltInRegistries.BLOCK.getKey(actor().serverLevel().getBlockState(AT).getBlock()).toString());
            value.addProperty("serverMenu", actor().containerMenu.getClass().getName()); value.addProperty("serverCursor", actor().containerMenu.getCarried().toString());
            value.addProperty("serverCursorData", saved(actor().containerMenu.getCarried(), actor().serverLevel().registryAccess()));
            if (actor().containerMenu.getClass().getName().equals(MENU)) {
                var slots = new JsonArray();
                for (int destination : destinations) slots.add(saved(actor().containerMenu.slots.get(destination).getItem(), actor().serverLevel().registryAccess()));
                value.add("nativeInputs", slots);
                value.addProperty("nativeResult", saved(actor().containerMenu.slots.get(outputSlot).getItem(), actor().serverLevel().registryAccess()));
            }
            value.add("inventory", inventory(actor().getInventory())); return value;
        });
        result.addProperty("clientMenu", mc.player.containerMenu.getClass().getName()); result.addProperty("clientCursor", mc.player.containerMenu.getCarried().toString());
        result.addProperty("clientSelected", mc.player.getInventory().selected); result.addProperty("clientHand", mc.player.getMainHandItem().toString());
        result.addProperty("clientPosition", mc.player.position().toString());
        result.addProperty("nativeRay", mc.player.pick(5, 1, false).toString()); return result;
    }
    private JsonArray inventory(net.minecraft.world.entity.player.Inventory inventory) {
        var result = new JsonArray();
        for (int i = 0; i < inventory.getContainerSize(); i++) if (!inventory.getItem(i).isEmpty())
            result.add(inventory.getItem(i).save(mc.level.registryAccess()).toString());
        return result;
    }
    private static String saved(ItemStack stack, net.minecraft.core.HolderLookup.Provider registries) {
        return stack.isEmpty() ? "empty" : stack.save(registries).toString();
    }
    static JsonObject recoverBeforeFirstClick(Minecraft mc, AccessCheck access) throws Exception {
        access.check();
        return mc.getSingleplayerServer().submit(() -> {
            try { access.check(); }
            catch (Exception failure) { throw new IllegalStateException("Desktop access ended before fixture recovery", failure); }
            var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); var level = actor.serverLevel();
            var template = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ultramarine:carved_wood_template")));
            template.set(DataComponents.CUSTOM_NAME, Component.literal("construction-retained-template"));
            var seeds = List.of(new ItemStack(Items.DARK_OAK_LOG, 8), template, new ItemStack(Items.BLACK_DYE, 8),
                    new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ultramarine:white_dye_powder")), 8), new ItemStack(Items.BLUE_DYE, 8));
            if (!inventoryMatches(actor.getInventory(), seeds) || actor.containerMenu != actor.inventoryMenu
                    || !actor.containerMenu.getCarried().isEmpty() || actor.isUsingItem()
                    || actor.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.SURVIVAL
                    || !BuiltInRegistries.BLOCK.getKey(level.getBlockState(AT).getBlock()).toString().equals("ultramarine:chisel_table")
                    || !level.getBlockState(AT.below()).is(Blocks.SMOOTH_STONE) || !level.getBlockState(PAD).is(Blocks.SMOOTH_STONE)
                    || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)).isEmpty())
                throw new IllegalStateException("Interrupted chisel pre-click setup differs; refusing recovery");
            for (var pos : List.of(AT, AT.below(), PAD)) {
                var cell = dev.tazer.offgrid.world.Cells.get(level, pos);
                if (level.getBlockEntity(pos) != null || cell != null && !cell.isEmpty())
                    throw new IllegalStateException("Unexpected stored data in interrupted chisel fixture");
            }
            // Only the exact owned setup is retired; this is not a successful gameplay recovery or refund.
            for (var pos : List.of(AT, AT.below(), PAD)) level.removeBlock(pos, false);
            var result = new JsonObject(); result.addProperty("kind", "exact-owned-chisel-before-first-click-fixture");
            result.addProperty("knownSeedItemsToRetire", 33); result.addProperty("knownFixtureBlocksRemoved", 3);
            result.addProperty("gameplayRecoveryQualification", false); return result;
        }).get(5, TimeUnit.SECONDS);
    }
    static JsonObject recoverWoodBeforePlacement46(Minecraft mc, AccessCheck access) throws Exception {
        access.check();
        return mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception failure) { throw new IllegalStateException("Desktop access ended before exact46 recovery", failure); }
            var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); var level = actor.serverLevel();
            var table = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ultramarine:woodworking_workbench")));
            if (!inventoryMatches(actor.getInventory(), List.of(table)) || !inventoryMatches(mc.player.getInventory(), List.of(table))
                    || actor.containerMenu != actor.inventoryMenu || mc.screen != null || !actor.containerMenu.getCarried().isEmpty()
                    || !mc.player.containerMenu.getCarried().isEmpty() || actor.isUsingItem() || mc.player.isUsingItem()
                    || actor.getInventory().selected != 0 || mc.player.getInventory().selected != 0
                    || actor.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.SURVIVAL
                    || !level.getBlockState(AT).isAir() || !level.getBlockState(AT.east()).isAir()
                    || !level.getBlockState(AT.below()).is(Blocks.SMOOTH_STONE) || !level.getBlockState(PAD).is(Blocks.SMOOTH_STONE)
                    || !level.getBlockState(AT.east().below()).isAir()
                    || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).expandTowards(1, 0, 0).inflate(2)).isEmpty())
                throw new IllegalStateException("Exact46 woodworking pre-placement state differs; refusing setup retirement");
            for (var pos : List.of(AT, AT.east(), AT.below(), AT.east().below(), PAD)) {
                var cell = dev.tazer.offgrid.world.Cells.get(level, pos);
                if (level.getBlockEntity(pos) != null || cell != null && !cell.isEmpty()) throw new IllegalStateException("Stored data in exact46 fixture");
            }
            level.removeBlock(AT.below(), false); level.removeBlock(PAD, false);
            var result = new JsonObject(); result.addProperty("kind", "exact46-woodworking-before-placement-fixture");
            result.addProperty("knownSeedItemsToRetire", 1); result.addProperty("knownFixtureSupportsRemoved", 2);
            result.addProperty("gameplayRecoveryQualification", false); return result;
        }).get(5, TimeUnit.SECONDS);
    }
    static boolean inventoryMatches(net.minecraft.world.entity.player.Inventory inventory, List<ItemStack> expected) {
        int actual = 0, wanted = expected.stream().mapToInt(ItemStack::getCount).sum();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i); actual += stack.getCount();
            if (!stack.isEmpty() && expected.stream().noneMatch(e -> ItemStack.isSameItemSameComponents(e, stack))) return false;
        }
        if (actual != wanted) return false;
        for (var exemplar : expected) {
            int have = 0, need = 0;
            for (int i = 0; i < inventory.getContainerSize(); i++) if (ItemStack.isSameItemSameComponents(inventory.getItem(i), exemplar)) have += inventory.getItem(i).getCount();
            for (var item : expected) if (ItemStack.isSameItemSameComponents(item, exemplar)) need += item.getCount();
            if (have != need) return false;
        }
        return true;
    }
}
