package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Bounded native catalogue observations, never a substitute for placed/rendered subjects. */
final class ConstructionContentProbe {
    static final Set<String> REQUIRED_RECIPE_NAMESPACES = Set.of("ultramarine", "refurbished_furniture", "kaleidoscope_cookery");

    private ConstructionContentProbe() {}

    static boolean ready() throws Exception {
        return (boolean) Class.forName("dev.emi.emi.runtime.EmiReloadManager").getMethod("isLoaded").invoke(null)
                && Class.forName("dev.emi.emi.jemi.JemiPlugin").getField("runtime").get(null) != null;
    }

    static JsonObject readiness() throws Exception {
        var value = new JsonObject(); value.addProperty("emiLoaded", ready());
        value.addProperty("emiStatus", String.valueOf(Class.forName("dev.emi.emi.runtime.EmiReloadManager").getMethod("getStatus").invoke(null)));
        value.addProperty("jeiRuntimeClass", Class.forName("dev.emi.emi.jemi.JemiPlugin").getField("runtime").get(null).getClass().getName());
        return value;
    }

    /** Existing Debug World registry schema, captured from the actual playing cohort without a new server/world. */
    static JsonObject debugRegistry(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer();
        if (server == null || !ClientResourcesProbe.markedWorld(server)) throw new IllegalStateException("Marked review world required");
        var data = server.submit(() -> {
            var result = new JsonObject(); result.addProperty("schema", 1); result.addProperty("minecraft", net.minecraft.SharedConstants.getCurrentVersion().getName());
            result.addProperty("loader", "neoforge");
            result.addProperty("loaderVersion", net.neoforged.fml.ModList.get().getModContainerById("neoforge").orElseThrow().getModInfo().getVersion().toString());
            result.addProperty("dataPackFormat", net.minecraft.SharedConstants.getCurrentVersion().getPackVersion(net.minecraft.server.packs.PackType.SERVER_DATA));
            var bounds = new JsonObject(); bounds.addProperty("minY", server.overworld().getMinBuildHeight()); bounds.addProperty("maxYExclusive", server.overworld().getMaxBuildHeight()); result.add("buildBounds", bounds);
            var blocks = new JsonArray();
            for (var block : BuiltInRegistries.BLOCK.stream().sorted(java.util.Comparator.comparing(b -> BuiltInRegistries.BLOCK.getKey(b).toString())).toList()) {
                var row = new JsonObject(); row.addProperty("id", BuiltInRegistries.BLOCK.getKey(block).toString()); row.addProperty("translation", block.getDescriptionId());
                row.addProperty("class", block.getClass().getName()); row.addProperty("item", BuiltInRegistries.ITEM.getKey(block.asItem()).toString());
                var hierarchy = new JsonArray(); for (Class<?> type = block.getClass(); type != null; type = type.getSuperclass()) hierarchy.add(type.getName()); row.add("hierarchy", hierarchy);
                var tags = new JsonArray(); block.builtInRegistryHolder().tags().map(t -> t.location().toString()).sorted().forEach(tags::add); row.add("tags", tags);
                var properties = new JsonObject(); var defaults = new JsonObject();
                for (var property : block.getStateDefinition().getProperties()) {
                    var values = new JsonArray(); property.getPossibleValues().stream().map(v -> debugPropertyName(property, v)).sorted().forEach(values::add);
                    properties.add(property.getName(), values); defaults.addProperty(property.getName(), debugPropertyName(property, block.defaultBlockState().getValue(property)));
                }
                row.add("properties", properties); row.add("defaultState", defaults); blocks.add(row);
            }
            result.add("blocks", blocks); var items = new JsonArray(); BuiltInRegistries.ITEM.keySet().stream().sorted().forEach(id -> items.add(id.toString())); result.add("items", items);
            var entities = new JsonArray(); BuiltInRegistries.ENTITY_TYPE.keySet().stream().sorted().forEach(id -> {
                var type = BuiltInRegistries.ENTITY_TYPE.get(id); var row = new JsonObject(); row.addProperty("id", id.toString());
                row.addProperty("width", type.getWidth()); row.addProperty("height", type.getHeight()); row.addProperty("category", type.getCategory().getName()); entities.add(row);
            }); result.add("entities", entities);
            var source = new JsonObject(); source.addProperty("kind", "loaded-dev-native-registry"); source.addProperty("pid", ProcessHandle.current().pid());
            var mods = new JsonObject(); net.neoforged.fml.ModList.get().getMods().forEach(mod -> mods.addProperty(mod.getModId(), mod.getVersion().toString())); source.add("modVersions", mods); result.add("source", source);
            return result;
        }).get(10, java.util.concurrent.TimeUnit.SECONDS);
        var path = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("construction40-debug-registry.json");
        ProbeStateFiles.write(path, new Gson().toJson(data));
        var report = new JsonObject(); report.addProperty("path", path.getFileName().toString()); report.addProperty("blocks", data.getAsJsonArray("blocks").size()); report.addProperty("items", data.getAsJsonArray("items").size()); return report;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static String debugPropertyName(net.minecraft.world.level.block.state.properties.Property property, Comparable value) { return property.getName(value); }

    static JsonObject furnitureContracts() {
        var rows = new JsonArray(); var counts = new TreeMap<String, Integer>();
        var logged = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                net.minecraft.resources.ResourceLocation.parse("offgrid:blockloggable"));
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!REQUIRED_RECIPE_NAMESPACES.contains(id.getNamespace())) continue;
            counts.merge(id.getNamespace(), 1, Integer::sum);
            var state = block.defaultBlockState(); var item = block.asItem();
            var shapes = dev.tazer.clutternomore.shape.ShapeMap.getShapes(item);
            boolean functional = state.hasBlockEntity() || block instanceof net.minecraft.world.level.block.EntityBlock;
            if (!functional && shapes.size() < 2) continue;
            if (rows.size() >= 4096) throw new IllegalStateException("Furniture contract observation exceeds bound");
            var row = new JsonObject(); row.addProperty("id", id.toString()); row.addProperty("class", block.getClass().getName());
            row.addProperty("defaultHasBlockEntity", state.hasBlockEntity()); row.addProperty("entityBlock", block instanceof net.minecraft.world.level.block.EntityBlock);
            row.addProperty("offgridBlockloggableTag", state.is(logged));
            var group = new JsonArray(); for (var shape : shapes) group.add(BuiltInRegistries.ITEM.getKey(shape).toString());
            row.add("cnmShapeGroup", group); rows.add(row);
        }
        var result = new JsonObject(); result.add("registeredByNamespace", new Gson().toJsonTree(counts)); result.add("functionalOrShaped", rows);
        result.addProperty("scope", "Actual default-state/type/tag/shape registration, not every conditional state, placement or stored-data transfer");
        return result;
    }

    static JsonObject recipes(Minecraft mc) throws Exception {
        if (!ready()) throw new IllegalStateException("Native EMI/JEMI still loading");
        var managerType = Class.forName("dev.emi.emi.api.recipe.EmiRecipeManager");
        var recipeType = Class.forName("dev.emi.emi.api.recipe.EmiRecipe");
        var manager = Class.forName("dev.emi.emi.api.EmiApi").getMethod("getRecipeManager").invoke(null);
        var all = (List<?>) managerType.getMethod("getRecipes").invoke(manager);
        if (all.size() > 200000) throw new IllegalStateException("Recipe observation budget exceeded");
        var ids = new TreeMap<String, Integer>(); var outputs = new TreeMap<String, Integer>();
        var categories = new TreeMap<String, Integer>(); var namespaces = new TreeMap<String, Integer>();
        var itemReader = Class.forName("dev.emi.emi.api.stack.EmiStack").getMethod("getItemStack");
        var categoryType = Class.forName("dev.emi.emi.api.recipe.EmiRecipeCategory");
        for (var recipe : all) {
            Object rawId = recipeType.getMethod("getId").invoke(recipe);
            if (rawId instanceof net.minecraft.resources.ResourceLocation id && REQUIRED_RECIPE_NAMESPACES.contains(id.getNamespace()))
                ids.merge(id.getNamespace(), 1, Integer::sum);
            for (var raw : (List<?>) recipeType.getMethod("getOutputs").invoke(recipe)) {
                var stack = (net.minecraft.world.item.ItemStack) itemReader.invoke(raw);
                var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (!REQUIRED_RECIPE_NAMESPACES.contains(id.getNamespace())) continue;
                outputs.merge(id.toString(), 1, Integer::sum); namespaces.merge(id.getNamespace(), 1, Integer::sum);
                var category = recipeType.getMethod("getCategory").invoke(recipe);
                categories.merge(String.valueOf(categoryType.getMethod("getId").invoke(category)), 1, Integer::sum);
            }
        }
        var value = readiness(); value.addProperty("totalViewerRecipes", all.size());
        value.add("recipeIdsByNamespace", new Gson().toJsonTree(ids)); value.add("outputNamespaces", new Gson().toJsonTree(namespaces));
        value.add("selectedOutputRoutes", new Gson().toJsonTree(outputs)); value.add("selectedCategories", new Gson().toJsonTree(categories));
        value.addProperty("scope", "Loaded native viewer routes; not recipe-screen usability, material supply or crafting acceptance");
        return value;
    }

    static JsonObject ultramarine(Minecraft mc) throws Exception {
        var result = new JsonObject(); var tools = new JsonArray(); var foods = new JsonObject();
        var access = mc.level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        for (var field : Class.forName("com.voxelutopia.ultramarine.data.ModFoods").getFields()) {
            if (field.getType() != net.minecraft.world.food.FoodProperties.class) continue;
            var food = (net.minecraft.world.food.FoodProperties) field.get(null);
            foods.add(field.getName(), net.minecraft.world.food.FoodProperties.DIRECT_CODEC.encodeStart(access, food).getOrThrow());
        }
        for (String suffix : List.of("sword", "pickaxe", "axe", "shovel")) {
            var id = net.minecraft.resources.ResourceLocation.parse("ultramarine:blue_and_white_porcelain_" + suffix);
            if (!BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalStateException("Native porcelain tool absent: " + id);
            var item = BuiltInRegistries.ITEM.get(id); var stack = item.getDefaultInstance();
            if (!(item instanceof net.minecraft.world.item.TieredItem tiered)) throw new IllegalStateException("Native tool tier unavailable");
            var tier = tiered.getTier(); var row = new JsonObject(); row.addProperty("item", id.toString());
            row.addProperty("class", item.getClass().getName()); row.addProperty("durability", stack.getMaxDamage());
            row.addProperty("speed", tier.getSpeed()); row.addProperty("tierAttackBonus", tier.getAttackDamageBonus());
            row.addProperty("enchantability", tier.getEnchantmentValue());
            row.addProperty("incorrectBlocksTag", tier.getIncorrectBlocksForDrops().location().toString());
            row.addProperty("incorrectTagMembers", java.util.stream.StreamSupport.stream(
                    BuiltInRegistries.BLOCK.getTagOrEmpty(tier.getIncorrectBlocksForDrops()).spliterator(), false).count());
            row.addProperty("nativeObsidianHarvestPredicate", item.isCorrectToolForDrops(stack, net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState()));
            tools.add(row);
        }
        var seal = BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("ultramarine:imperial_jade_seal"));
        result.addProperty("sealItemClass", seal.getClass().getName());
        result.addProperty("sealBlockClass", seal instanceof net.minecraft.world.item.BlockItem item ? item.getBlock().getClass().getName() : "not_block_item");
        result.add("tools", tools); result.add("foodDefinitions", foods);
        result.addProperty("scope", "Loaded native registry, food definitions and harvest predicate; no consumption, actual mining, progression supply or balance acceptance");
        return result;
    }

    static JsonObject copycats(Minecraft mc) throws Exception {
        var value = ClientTransparencyProbe.inventory(mc); var registered = new JsonArray();
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getPath().contains("copycat") && !block.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("copycat")) continue;
            if (registered.size() >= 512) throw new IllegalStateException("Copycat roster budget exceeded");
            var row = new JsonObject(); row.addProperty("id", id.toString()); row.addProperty("blockClass", block.getClass().getName());
            row.addProperty("hasItem", block.asItem() != net.minecraft.world.item.Items.AIR);
            row.addProperty("defaultHasBlockEntity", block.defaultBlockState().hasBlockEntity());
            var shapeGroup = new JsonArray();
            for (var item : dev.tazer.clutternomore.shape.ShapeMap.getShapes(block.asItem())) shapeGroup.add(BuiltInRegistries.ITEM.getKey(item).toString());
            row.add("cnmShapeGroup", shapeGroup);
            row.addProperty("stateCount", block.getStateDefinition().getPossibleStates().size());
            var model = mc.getBlockRenderer().getBlockModel(block.defaultBlockState());
            if (model instanceof com.copycatsplus.copycats.foundation.copycat.model.neoforge.CopycatModelNeoForge) {
                var field = com.copycatsplus.copycats.foundation.copycat.model.neoforge.CopycatModelNeoForge.class.getDeclaredField("core");
                if (field.trySetAccessible()) row.addProperty("modelCoreClass", field.get(model).getClass().getName());
                else row.addProperty("modelCoreClass", "UNAVAILABLE: native module does not open this metadata field");
            }
            row.addProperty("modelClass", model.getClass().getName()); row.addProperty("missingModel", model == mc.getModelManager().getMissingModel());
            var layers = new JsonArray();
            for (var layer : model.getRenderTypes(block.defaultBlockState(), RandomSource.create(0), ModelData.EMPTY)) layers.add(layer.toString());
            row.add("defaultLayers", layers); registered.add(row);
        }
        value.add("registered", registered);
        value.addProperty("legacyCatwalkPresent", BuiltInRegistries.BLOCK.containsKey(net.minecraft.resources.ResourceLocation.parse("copycats:copycat_catwalk")));
        value.addProperty("scope", "Actual registration/default baked models and index; no placed material, special-state geometry or kinetic acceptance");
        return value;
    }
}
