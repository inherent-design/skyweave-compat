package design.inherent.skyweavecompat.probe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.supermartijn642.rechiseled.api.chiseling.ChiselingRecipeManager;
import com.supermartijn642.rechiseled.api.chiseling.conversion.ChiselingConversionHelper;
import com.supermartijn642.rechiseled.api.chiseling.plugin.ChiselingRecipePlugin;
import com.supermartijn642.rechiseled.api.chiseling.plugin.ChiselingRecipeMutationContext;
import com.supermartijn642.rechiseled.api.chiseling.plugin.ChiselingRecipesLoadedContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.resources.ResourceLocation;
import com.supermartijn642.rechiseled.api.chiseling.ChiselingBlockShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Headless native construction kernels. Not graphical, packet-authority or P5 acceptance. */
public final class ConstructionPacketProbe {
    private static final BlockPos FLOOR = new BlockPos(0, 80, 0);
    private static final AABB AREA = new AABB(-2, 79, -2, 3, 85, 3);
    private static final UUID ACTOR = UUID.fromString("0b65956f-a01f-40e1-99cb-8770239461aa");
    private final JsonObject request;
    private final JsonArray cases;
    private final JsonArray rows = new JsonArray();
    private final JsonArray recipePhases = new JsonArray();
    private final Path output;
    private MinecraftServer server;
    private FakePlayer player;
    private JsonObject current;
    private int index;
    private int settle;
    private boolean blocked;
    private boolean finished;
    private boolean initialContamination;
    private int observeTicks;
    private List<ItemEntity> observedDrops = List.of();
    private final List<ItemEntity> caseDrops = new java.util.ArrayList<>();
    private final JsonArray fixtureRetirements = new JsonArray();
    private boolean fixtureReady;
    private int fixtureWait;

    public ConstructionPacketProbe() {
        try {
            Path source = Path.of(System.getenv("SKYWEAVE_PACKET_REQUEST")).toRealPath();
            request = com.google.gson.JsonParser.parseString(Files.readString(source)).getAsJsonObject();
            output = Path.of(request.get("sessionDirectory").getAsString()).toRealPath();
            if (!source.getParent().equals(output) || Files.exists(output.resolve("native-result.json")))
                throw new IllegalArgumentException("Fresh owned packet request/result directory required");
            cases = request.getAsJsonObject("plan").getAsJsonArray("cases");
        } catch (Exception failure) { throw new IllegalStateException("Construction packet admission", failure); }
        ChiselingRecipeManager.registerPlugin(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("skyweave_compat_probe", "construction_order"), new ChiselingRecipePlugin() {
            @Override public void mutateRecipes(ChiselingRecipeMutationContext context) { recipePhase("mutate"); }
            @Override public void onRecipesLoaded(ChiselingRecipesLoadedContext context) { recipePhase("loaded"); }
        }, Integer.MAX_VALUE);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            server = event.getServer();
            player = FakePlayerFactory.get(server.overworld(), new GameProfile(ACTOR, "construction7"));
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.setPos(0.5, 82, 2.5);
            JsonObject plan = request.getAsJsonObject("plan");
            if (plan.has("injectInitialItem") && plan.get("injectInitialItem").getAsBoolean()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
                initialContamination = true;
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) -> {
            if (server == null || current == null || !current.has("actionStarted") || !current.get("actionStarted").getAsBoolean()
                    || event.getLevel() != server.overworld() || !(event.getEntity() instanceof ItemEntity drop) || !AREA.contains(drop.position())) return;
            if (caseDrops.size() >= 64) throw new IllegalStateException("Owned native case drop budget exceeded");
            caseDrops.add(drop);
            if (!current.has("spawnedEntityIds")) current.add("spawnedEntityIds", new JsonArray());
            current.getAsJsonArray("spawnedEntityIds").add(drop.getUUID().toString());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.BlockDropsEvent event) -> {
            if (current == null || !"torch_slab".equals(current.get("id").getAsString()) || !event.getPos().equals(FLOOR)) return;
            JsonArray captured = new JsonArray();
            for (var drop : event.getDrops()) {
                JsonObject row = new JsonObject(); row.addProperty("position", drop.position().toString());
                row.addProperty("velocity", drop.getDeltaMovement().toString());
                row.addProperty("nativeEffectOffset", dev.tazer.offgrid.world.EffectOffset.at(event.getLevel(), drop.getX(), drop.getY(), drop.getZ()).toString());
                captured.add(row);
            }
            current.add("capturedDropsEvent", captured);
        });
    }

    private void recipePhase(String phase) {
        JsonObject row = new JsonObject(); row.addProperty("phase", phase);
        try {
            Class<?> map = Class.forName("dev.tazer.clutternomore.shape.ShapeMap");
            row.addProperty("shapeGroups", ((java.util.Map<?, ?>) map.getMethod("getShapesByParent").invoke(null)).size());
        } catch (Exception failure) { row.addProperty("error", failure.toString()); }
        recipePhases.add(row);
    }

    private void tick() {
        if (server == null || finished) return;
        try {
            if (!fixtureReady) {
                var plan = request.getAsJsonObject("plan");
                if (plan.has("retireFixtureEntities")) {
                    var selected = plan.getAsJsonArray("retireFixtureEntities");
                    if (selected.size() > 16) throw new IllegalArgumentException("Split fixture entity reconciliation above sixteen exact identities");
                    if (fixtureWait == 0) server.overworld().getChunkAt(FLOOR);
                    for (var value : selected) {
                        var expected = value.getAsJsonObject();
                        var entity = server.overworld().getEntity(UUID.fromString(expected.get("uuid").getAsString()));
                        if (entity == null) {
                            if (++fixtureWait > 100) throw new IllegalStateException("Exact saved fixture entity not loaded; no broad cleanup permitted");
                            return;
                        }
                        if (!(entity instanceof ItemEntity drop) || drop.getItem().getCount() != expected.get("count").getAsInt()
                                || !BuiltInRegistries.ITEM.getKey(drop.getItem().getItem()).toString().equals(expected.get("item").getAsString()))
                            throw new IllegalStateException("Saved fixture cleanup identity/content mismatch");
                    }
                    for (var value : selected) {
                        var expected = value.getAsJsonObject();
                        var entity = server.overworld().getEntity(UUID.fromString(expected.get("uuid").getAsString()));
                        var row = expected.deepCopy(); row.addProperty("position", entity.position().toString());
                        entity.discard(); row.addProperty("retired", entity.isRemoved()); fixtureRetirements.add(row);
                    }
                }
                fixtureReady = true;
                return;
            }
            if (observeTicks > 0) {
                int elapsed = 21 - observeTicks;
                if (List.of(1, 2, 5, 10, 20).contains(elapsed)) {
                    JsonObject sample = new JsonObject(); sample.addProperty("elapsedTicks", elapsed);
                    sample.addProperty("gameTime", server.overworld().getGameTime());
                    JsonArray entities = new JsonArray();
                    for (var entity : observedDrops) {
                        JsonObject row = new JsonObject(); row.addProperty("position", entity.position().toString());
                        row.addProperty("uuid", entity.getUUID().toString());
                        row.addProperty("velocity", entity.getDeltaMovement().toString()); row.addProperty("removed", entity.isRemoved());
                        row.addProperty("collisionClear", server.overworld().noCollision(entity)); row.addProperty("ground", entity.onGround()); entities.add(row);
                    }
                    sample.add("entities", entities); current.getAsJsonArray("earlyTrajectory").add(sample);
                }
                if (--observeTicks == 0) {
                    var checks = current.getAsJsonObject("checks");
                    checks.addProperty("settled_clear", observedDrops.size() == 1 && observedDrops.stream()
                            .allMatch(entity -> !entity.isRemoved() && server.overworld().noCollision(entity)));
                    current.addProperty("status", checks.entrySet().stream().allMatch(entry -> entry.getValue().getAsBoolean()) ? "pass" : "fail");
                    reset(); observedDrops = List.of(); settle = 2;
                }
                return;
            }
            if (settle > 0) {
                if (--settle == 0) {
                    JsonObject reset = snapshot();
                    current.add("reset", reset);
                    if (!reset.equals(cases.get(index).getAsJsonObject().get("reset"))) blocked = true;
                    rows.add(current); current = null; caseDrops.clear(); index++;
                }
                return;
            }
            if (index == cases.size()) { finish(); return; }
            JsonObject planned = cases.get(index).getAsJsonObject();
            current = new JsonObject(); current.addProperty("ordinal", index);
            String id = planned.get("id").getAsString(); current.addProperty("id", id);
            if (blocked) { current.addProperty("status", "not_run"); rows.add(current); current = null; index++; return; }
            JsonObject baseline = snapshot(); current.add("baseline", baseline);
            if (!baseline.equals(planned.get("baseline"))) {
                current.addProperty("actionStarted", false); current.addProperty("status", "blocked");
                blocked = true; rows.add(current); current = null; index++; return;
            }
            current.addProperty("actionStarted", true);
            JsonObject checks = switch (id) {
                case "rechiseled_cycle" -> chiselCycle();
                case "slab_place_break" -> slabPlacement();
                case "recipe_audit" -> recipeAudit();
                case "shape_registry" -> shapeRegistry();
                case "cookery_shelf" -> cookeryShelf();
                case "furniture_storage" -> furnitureStorage();
                case "ultramarine_chisel" -> ultramarineChisel();
                case "torch_slab" -> torchSlab();
                default -> throw new IllegalArgumentException("Unsupported native construction case: " + id);
            };
            current.add("checks", checks);
            boolean pass = checks.entrySet().stream().allMatch(entry -> entry.getValue().getAsBoolean());
            current.addProperty("status", pass ? "pass" : "fail");
            // Record action outcomes before retiring only this case's owned state.
            if (id.equals("torch_slab")) {
                observedDrops = List.copyOf(server.overworld().getEntitiesOfClass(ItemEntity.class, AREA));
                current.add("earlyTrajectory", new JsonArray()); observeTicks = 20;
                return;
            }
            reset();
            if (planned.has("injectDirtyReset") && planned.get("injectDirtyReset").getAsBoolean()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
                current.addProperty("injectedDirtyReset", true);
            }
            settle = 2;
        } catch (Throwable failure) {
            if (current != null) { current.addProperty("error", failure.toString()); rows.add(current); }
            blocked = true; finished = true;
            try { write(failure); } finally { server.halt(false); }
        }
    }

    private JsonObject snapshot() throws Exception {
        JsonObject result = new JsonObject();
        int items = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) items += player.getInventory().getItem(slot).getCount();
        result.addProperty("inventoryItems", items);
        result.addProperty("using", player.isUsingItem());
        result.addProperty("stationBlocks", (server.overworld().isEmptyBlock(FLOOR) ? 0 : 1) + (server.overworld().isEmptyBlock(FLOOR.above()) ? 0 : 1));
        result.addProperty("drops", server.overworld().getEntitiesOfClass(ItemEntity.class, AREA).size());
        result.addProperty("trackedDrops", caseDrops.stream().filter(entity -> !entity.isRemoved()).count());
        var cells = Class.forName("dev.tazer.offgrid.world.Cells").getMethod("get", net.minecraft.world.level.BlockGetter.class, BlockPos.class);
        result.addProperty("offgridCells", (cells.invoke(null, server.overworld(), FLOOR) == null ? 0 : 1)
                + (cells.invoke(null, server.overworld(), FLOOR.above()) == null ? 0 : 1));
        return result;
    }

    private JsonObject chiselCycle() throws Exception {
        var recipe = ChiselingRecipeManager.get(false).getRecipeForItem(Items.OAK_PLANKS);
        if (recipe == null) throw new AssertionError("Loaded native Rechiseled oak recipe missing");
        var conversion = ChiselingConversionHelper.convert(1, recipe.getWorth(Items.OAK_PLANKS), recipe.getWorth(Items.OAK_SLAB));
        ItemStack slabs = new ItemStack(Items.OAK_SLAB, conversion.result());
        slabs.set(DataComponents.CUSTOM_NAME, Component.literal("packet-component"));
        Class<?> map = Class.forName("dev.tazer.clutternomore.shape.ShapeMap");
        @SuppressWarnings("unchecked") List<Item> shapes = (List<Item>) map.getMethod("getShapes", Item.class).invoke(null, Items.OAK_SLAB);
        int target = shapes.indexOf(Items.OAK_PLANKS);
        if (target < 0) throw new AssertionError("Native CNM oak shape group missing");
        ItemStack result = (ItemStack) map.getMethod("transferStack", ItemStack.class, int.class).invoke(null, slabs, target);
        player.setItemInHand(InteractionHand.MAIN_HAND, result);
        current.addProperty("slabWorth", recipe.getWorth(Items.OAK_SLAB).worth());
        current.addProperty("blockWorth", recipe.getWorth(Items.OAK_PLANKS).worth());
        current.addProperty("chiselOutput", conversion.result()); current.addProperty("returnedBlocks", result.getCount());
        JsonObject checks = new JsonObject();
        checks.addProperty("conserved", conversion.leftover() == 0 && result.is(Items.OAK_PLANKS) && result.getCount() == 1);
        checks.addProperty("components", result.getComponentsPatch().equals(slabs.getComponentsPatch()));
        return checks;
    }

    private JsonObject slabPlacement() {
        ServerLevel level = server.overworld();
        level.setBlockAndUpdate(FLOOR, Blocks.STONE.defaultBlockState());
        ItemStack stack = new ItemStack(Items.OAK_SLAB, 7);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("placed-component"));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(new Vec3(0.5, 81, 0.5), Direction.UP, FLOOR, false);
        var outcome = ((BlockItem) Items.OAK_SLAB).useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        boolean placed = outcome.consumesAction() && level.getBlockState(FLOOR.above()).is(Blocks.OAK_SLAB);
        boolean destroyed = level.destroyBlock(FLOOR.above(), true, player);
        var drops = level.getEntitiesOfClass(ItemEntity.class, AREA);
        int count = drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum();
        JsonArray positions = new JsonArray();
        for (ItemEntity drop : drops) {
            JsonObject state = new JsonObject(); state.addProperty("position", drop.position().toString());
            state.addProperty("velocity", drop.getDeltaMovement().toString()); positions.add(state);
        }
        current.add("initialDrops", positions); current.addProperty("heldAfter", player.getMainHandItem().getCount());
        JsonObject checks = new JsonObject();
        checks.addProperty("placed", placed); checks.addProperty("destroyed", destroyed);
        checks.addProperty("conserved", count + player.getMainHandItem().getCount() == 7);
        return checks;
    }

    private JsonObject recipeAudit() throws Exception {
        JsonArray inventory = new JsonArray();
        boolean valid = true;
        int recipeIndex = 0;
        var manager = ChiselingRecipeManager.get(false);
        for (var recipe : manager.getAllRecipes()) {
            int entryIndex = 0;
            for (var entry : recipe.entries()) {
                for (var shape : ChiselingBlockShape.values()) for (boolean connecting : new boolean[]{false, true}) {
                    if (!(connecting ? entry.hasConnectingItem(shape) : entry.hasRegularItem(shape))) continue;
                    var value = connecting ? entry.getConnectingItem(shape) : entry.getRegularItem(shape);
                    JsonObject item = new JsonObject();
                    item.addProperty("recipe", recipeIndex); item.addProperty("entry", entryIndex);
                    item.addProperty("shape", shape.name()); item.addProperty("connecting", connecting);
                    item.addProperty("item", BuiltInRegistries.ITEM.getKey(value.item()).toString());
                    item.addProperty("worth", value.worth()); inventory.add(item);
                    valid &= Float.isFinite(value.worth()) && value.worth() > 0
                            && recipe.contains(value.item()) && recipe.getWorth(value.item()).equals(value);
                }
                entryIndex++;
            }
            recipeIndex++;
        }
        Path dir = output.resolve("cases").resolve(String.format("%04d", index));
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("recipes.json"), new GsonBuilder().create().toJson(inventory));
        current.addProperty("recipeCount", recipeIndex); current.addProperty("itemCount", inventory.size());
        JsonObject checks = new JsonObject(); checks.addProperty("native_queries", valid && inventory.size() > 0);
        return checks;
    }

    private JsonObject shapeRegistry() throws Exception {
        Class<?> map = Class.forName("dev.tazer.clutternomore.shape.ShapeMap");
        var getShapes = map.getMethod("getShapes", Item.class);
        int eligible = 0, grouped = 0, distinct = 0;
        var blockloggable = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                ResourceLocation.fromNamespaceAndPath("offgrid", "blockloggable"));
        int logging = 0;
        for (var item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (!(item instanceof BlockItem blockItem) || !id.getNamespace().equals("rechiseled")) continue;
            String path = id.getPath();
            if (path.endsWith("_slab") || path.endsWith("_slab_connecting") || path.endsWith("_stairs") || path.endsWith("_stairs_connecting")) {
                if (blockItem.getBlock().defaultBlockState().is(blockloggable)) logging++;
                continue;
            }
            String stem = path.endsWith("_connecting") ? path.substring(0, path.length() - 11) : path;
            String suffix = path.endsWith("_connecting") ? "_connecting" : "";
            var slabId = ResourceLocation.fromNamespaceAndPath("rechiseled", stem + "_slab" + suffix);
            var stairId = ResourceLocation.fromNamespaceAndPath("rechiseled", stem + "_stairs" + suffix);
            if (!BuiltInRegistries.ITEM.containsKey(slabId) || !BuiltInRegistries.ITEM.containsKey(stairId)) continue;
            eligible++;
            @SuppressWarnings("unchecked") List<Item> shapes = (List<Item>) getShapes.invoke(null, item);
            if (shapes != null && shapes.contains(BuiltInRegistries.ITEM.get(slabId)) && shapes.contains(BuiltInRegistries.ITEM.get(stairId))) grouped++;
            if (shapes != null && shapes.stream().allMatch(other -> BuiltInRegistries.ITEM.getKey(other).getPath().endsWith("_connecting") == !suffix.isEmpty())) distinct++;
        }
        current.addProperty("eligible", eligible); current.addProperty("grouped", grouped);
        current.addProperty("connectingDistinct", distinct); current.addProperty("taggedShapes", logging);
        JsonObject checks = new JsonObject(); checks.addProperty("shape_groups", eligible > 0 && grouped == eligible);
        checks.addProperty("connecting_distinct", distinct == eligible); checks.addProperty("logging_tags", logging > 0);
        return checks;
    }

    private JsonObject cookeryShelf() throws Exception {
        var level = server.overworld();
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery", "kitchen_shelf"));
        if (block == Blocks.AIR) throw new AssertionError("Native kitchen shelf missing");
        level.setBlockAndUpdate(FLOOR, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(FLOOR.above(), block.defaultBlockState());
        var shelf = level.getBlockEntity(FLOOR.above());
        var interact = shelf.getClass().getMethod("interact", net.minecraft.world.entity.LivingEntity.class, boolean.class);
        var stored = shelf.getClass().getMethod("getStoredStack");
        ItemStack specimen = new ItemStack(Items.APPLE, 50);
        specimen.set(DataComponents.CUSTOM_NAME, Component.literal("shelf-component"));
        ItemStack expected = specimen.copy();
        boolean inserted = true;
        for (int batch = 0; batch < 4; batch++) {
            player.setItemInHand(InteractionHand.MAIN_HAND, specimen.copy());
            inserted &= (boolean) interact.invoke(shelf, player, true) && player.getMainHandItem().isEmpty();
        }
        ItemStack first = ((ItemStack) stored.invoke(shelf)).copy();
        ItemStack other = new ItemStack(Items.APPLE, 7);
        other.set(DataComponents.CUSTOM_NAME, Component.literal("different-component"));
        player.setItemInHand(InteractionHand.MAIN_HAND, other);
        boolean refused = !(boolean) interact.invoke(shelf, player, true) && other.getCount() == 7;
        var saved = shelf.saveWithFullMetadata(level.registryAccess());
        var fresh = BlockEntity.loadStatic(FLOOR.above(), shelf.getBlockState(), saved, level.registryAccess());
        ItemStack restored = (ItemStack) stored.invoke(fresh);
        JsonObject checks = new JsonObject();
        checks.addProperty("capacity_components", inserted && first.getCount() == 200 && ItemStack.isSameItemSameComponents(first, expected));
        checks.addProperty("different_components_refused", refused && ((ItemStack) stored.invoke(shelf)).getCount() == 200);
        checks.addProperty("native_serialization", restored.getCount() == 200 && ItemStack.isSameItemSameComponents(restored, first));
        current.addProperty("storedCount", restored.getCount());
        return checks;
    }

    private JsonObject furnitureStorage() {
        var level = server.overworld();
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("refurbished_furniture", "oak_storage_cabinet"));
        if (block == Blocks.AIR) throw new AssertionError("Native cabinet missing");
        level.setBlockAndUpdate(FLOOR, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(FLOOR.above(), block.defaultBlockState());
        var entity = level.getBlockEntity(FLOOR.above());
        var container = (net.minecraft.world.Container) entity;
        ItemStack specimen = new ItemStack(Items.DIAMOND, 37);
        specimen.set(DataComponents.CUSTOM_NAME, Component.literal("cabinet-component"));
        container.setItem(0, specimen.copy());
        int slots = container.getContainerSize();
        var saved = entity.saveWithFullMetadata(level.registryAccess());
        var fresh = BlockEntity.loadStatic(FLOOR.above(), entity.getBlockState(), saved, level.registryAccess());
        var restored = (net.minecraft.world.Container) fresh;
        int total = 0;
        for (int i = 0; i < restored.getContainerSize(); i++) total += restored.getItem(i).getCount();
        JsonObject checks = new JsonObject();
        checks.addProperty("native_storage", slots > 0 && container.getItem(0).getCount() == 37);
        checks.addProperty("native_serialization", total == 37 && restored.getContainerSize() == slots && ItemStack.isSameItemSameComponents(restored.getItem(0), specimen));
        current.addProperty("slots", slots); current.addProperty("restoredCount", total);
        // Empty the owned container before reset removes its block, avoiding test-created drops.
        container.clearContent();
        return checks;
    }

    private JsonObject ultramarineChisel() throws Exception {
        var holder = server.getRecipeManager().getRecipes().stream()
                .filter(candidate -> candidate.value().getClass().getName().equals("com.voxelutopia.ultramarine.data.recipe.ChiselTableRecipe"))
                .sorted(java.util.Comparator.comparing(candidate -> candidate.id().toString())).findFirst().orElseThrow();
        var recipe = holder.value();
        var type = recipe.getClass();
        var material = (net.minecraft.world.item.crafting.Ingredient) type.getMethod("getMaterial").invoke(recipe);
        var template = (net.minecraft.world.item.crafting.Ingredient) type.getMethod("getTemplate").invoke(recipe);
        @SuppressWarnings("unchecked") var colors = (List<net.minecraft.world.item.crafting.Ingredient>) type.getMethod("getColors").invoke(recipe);
        var level = server.overworld();
        var table = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("ultramarine", "chisel_table"));
        if (table == Blocks.AIR) throw new AssertionError("Native chisel table missing");
        level.setBlockAndUpdate(FLOOR, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(FLOOR.above(), table.defaultBlockState());
        Class<?> menuType = Class.forName("com.voxelutopia.ultramarine.world.block.menu.ChiselTableMenu");
        var menu = (net.minecraft.world.inventory.AbstractContainerMenu) menuType.getConstructor(int.class,
                net.minecraft.world.entity.player.Inventory.class, net.minecraft.world.inventory.ContainerLevelAccess.class)
                .newInstance(7, player.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(level, FLOOR.above()));
        ItemStack mat = material.getItems()[0].copyWithCount(8);
        ItemStack pattern = template.getItems()[0].copyWithCount(1);
        pattern.set(DataComponents.CUSTOM_NAME, Component.literal("retained-template"));
        ItemStack expectedPattern = pattern.copy();
        int materialSlot = menuType.getField("SLOT_MATERIAL").getInt(null);
        int templateSlot = menuType.getField("SLOT_TEMPLATE").getInt(null);
        int colorStart = menuType.getField("SLOT_COLOR_START").getInt(null);
        int outputSlot = menuType.getField("SLOT_RESULT").getInt(null);
        menu.slots.get(materialSlot).set(mat);
        menu.slots.get(templateSlot).set(pattern);
        int usedColors = 0;
        for (int i = 0; i < colors.size(); i++) if (!colors.get(i).isEmpty()) {
            menu.slots.get(colorStart + i).set(colors.get(i).getItems()[0].copyWithCount(8)); usedColors++;
        }
        menuType.getMethod("createResult").invoke(menu);
        var resultSlot = menu.slots.get(outputSlot);
        ItemStack offered = resultSlot.getItem().copy();
        ItemStack expected = recipe.getResultItem(level.registryAccess());
        ItemStack taken = resultSlot.remove(offered.getCount());
        resultSlot.onTake(player, taken);
        boolean consumed = menu.slots.get(materialSlot).getItem().getCount() == 7;
        for (int i = 0; i < colors.size(); i++) if (!colors.get(i).isEmpty())
            consumed &= menu.slots.get(colorStart + i).getItem().getCount() == 7;
        boolean templateKept = ItemStack.matches(menu.slots.get(templateSlot).getItem(), expectedPattern);
        int craftedCount = taken.getCount();
        menu.removed(player);
        player.getInventory().placeItemBackInInventory(taken);
        int total = 0, templates = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i); total += stack.getCount();
            if (ItemStack.isSameItemSameComponents(stack, expectedPattern)) templates += stack.getCount();
        }
        current.addProperty("recipe", holder.id().toString()); current.addProperty("colorInputs", usedColors);
        current.addProperty("offered", BuiltInRegistries.ITEM.getKey(offered.getItem()).toString());
        current.addProperty("returnedInventoryCount", total);
        JsonObject checks = new JsonObject();
        checks.addProperty("native_result", !offered.isEmpty() && ItemStack.matches(offered, expected));
        checks.addProperty("material_color_consumption", consumed);
        checks.addProperty("template_retained", templateKept && templates == 1);
        checks.addProperty("close_returns_inputs", total == 7 + 1 + usedColors * 7 + craftedCount);
        return checks;
    }

    private JsonObject torchSlab() throws Exception {
        var level = server.overworld();
        level.setBlockAndUpdate(FLOOR, Blocks.OAK_SLAB.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH, 7));
        var hit = new BlockHitResult(new Vec3(0.5, 80.5, 0.5), Direction.UP, FLOOR, false);
        var result = ((BlockItem) Items.TORCH).useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var cells = Class.forName("dev.tazer.offgrid.world.Cells");
        var overlays = cells.getMethod("overlays", net.minecraft.world.level.BlockGetter.class, BlockPos.class);
        Class<?> overlayType = Class.forName("dev.tazer.offgrid.world.Overlay");
        var getState = overlayType.getMethod("getState");
        var getOffset = overlayType.getMethod("getOffset");
        var destroy = Class.forName("dev.tazer.offgrid.world.Overlays").getMethod("destroy", ServerLevel.class, BlockPos.class, overlayType);
        int ownedTorches = 0;
        JsonArray placements = new JsonArray();
        for (BlockPos pos : List.of(FLOOR, FLOOR.above())) {
            @SuppressWarnings("unchecked") var list = (List<Object>) overlays.invoke(null, level, pos);
            for (Object overlay : List.copyOf(list)) {
                var state = (net.minecraft.world.level.block.state.BlockState) getState.invoke(overlay);
                if (state.getBlock().asItem() == Items.TORCH) {
                    ownedTorches++;
                    JsonObject placed = new JsonObject(); placed.addProperty("host", pos.toShortString());
                    placed.addProperty("offset", getOffset.invoke(overlay).toString()); placements.add(placed);
                    level.random.setSeed(0xC07L);
                    destroy.invoke(null, level, pos, overlay);
                }
            }
            if (level.getBlockState(pos).getBlock().asItem() == Items.TORCH) {
                ownedTorches++;
                JsonObject placed = new JsonObject(); placed.addProperty("block", pos.toShortString());
                var offset = Class.forName("dev.tazer.offgrid.world.Offsets").getMethod("at", net.minecraft.world.level.BlockGetter.class, BlockPos.class).invoke(null, level, pos);
                placed.addProperty("offset", String.valueOf(offset)); placements.add(placed);
                level.destroyBlock(pos, true, player);
            }
        }
        current.add("placements", placements);
        var drops = level.getEntitiesOfClass(ItemEntity.class, AREA);
        JsonArray trajectories = new JsonArray();
        int dropped = 0;
        for (var entity : drops) {
            dropped += entity.getItem().getCount();
            JsonObject row = new JsonObject(); row.addProperty("item", BuiltInRegistries.ITEM.getKey(entity.getItem().getItem()).toString());
            row.addProperty("position", entity.position().toString()); row.addProperty("velocity", entity.getDeltaMovement().toString()); trajectories.add(row);
        }
        current.add("initialDrops", trajectories);
        current.addProperty("heldAfter", player.getMainHandItem().getCount());
        JsonObject checks = new JsonObject();
        checks.addProperty("native_placement", result.consumesAction() && ownedTorches == 1);
        checks.addProperty("native_recovery", dropped == 1 && player.getMainHandItem().getCount() + dropped == 7);
        checks.addProperty("spawn_clear", drops.size() == 1 && drops.stream().allMatch(level::noCollision));
        checks.addProperty("settled_clear", false);
        return checks;
    }

    private void reset() {
        player.stopUsingItem(); player.getInventory().clearContent();
        server.overworld().removeBlock(FLOOR.above(), false); server.overworld().removeBlock(FLOOR, false);
        // Native physics can eject a drop outside the station box. Retire exact spawned
        // identities wherever they travelled, then measure their liveness at the barrier.
        for (ItemEntity entity : List.copyOf(caseDrops)) entity.discard();
    }

    private void finish() { finished = true; try { write(null); } finally { server.halt(false); } }
    private void write(Throwable error) {
        JsonObject report = new JsonObject(); report.addProperty("schemaVersion", 1);
        report.addProperty("sessionId", request.get("sessionId").getAsString());
        report.addProperty("planSha256", request.get("planSha256").getAsString());
        report.addProperty("pid", ProcessHandle.current().pid()); report.add("cases", rows);
        report.add("recipePhases", recipePhases);
        report.addProperty("injectedInitialItem", initialContamination);
        report.add("fixtureRetirements", fixtureRetirements);
        report.addProperty("scope", "Dedicated native conversion, placement, Offgrid drop, furniture serialization and Ultramarine menu kernels; measured local reset/refusal. No TCP, GUI, rendering, moving-frame or full P1/P5 acceptance.");
        if (error != null) report.addProperty("error", error.toString());
        try { Files.writeString(output.resolve("native-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception failure) { throw new IllegalStateException("Cannot retain construction packet result", failure); }
    }
}
