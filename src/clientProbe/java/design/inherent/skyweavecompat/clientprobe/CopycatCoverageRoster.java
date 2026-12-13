/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.copycatsplus.copycats.foundation.copycat.model.CopycatModelCore.ModelEntry;
import com.copycatsplus.copycats.foundation.copycat.model.neoforge.CopycatModelNeoForge;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

/** Current native registration/model owners, without creating a world, tile, or material mutation. */
final class CopycatCoverageRoster {
    private static final Map<String, String> VERSIONS = Map.of("create", "6.0.10", "copycats", "3.0.11+mc.1.21.1-neoforge",
            "linearbearing", "1.3.5", "aeroworks", "1.5.0", "sim_copycats", "1.3.2");
    private CopycatCoverageRoster() {}

    static JsonObject capture() throws Exception {
        var mc = Minecraft.getInstance(); var report = new JsonObject(); var blocks = new JsonArray(); var items = new JsonArray();
        var providers = new JsonObject(); var included = new HashSet<net.minecraft.world.level.block.Block>();
        for (var e : VERSIONS.entrySet()) {
            String actual = ModList.get().getModContainerById(e.getKey()).orElseThrow().getModInfo().getVersion().toString();
            if (!actual.equals(e.getValue())) throw new IllegalStateException("Copycat roster provider changed: " + e.getKey() + "=" + actual);
            providers.addProperty(e.getKey(), actual);
        }
        var coreField = CopycatModelNeoForge.class.getDeclaredField("core"); coreField.setAccessible(true);
        var entriesField = CopycatModelNeoForge.class.getDeclaredField("entries"); entriesField.setAccessible(true);
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!VERSIONS.containsKey(id.getNamespace()) || !copycat(block.getClass(), id.getPath())) continue;
            if (blocks.size() >= 256) throw new IllegalStateException("Split a copycat roster larger than 256 blocks");
            included.add(block); var state = block.defaultBlockState(); var model = mc.getBlockRenderer().getBlockModel(state);
            var row = new JsonObject(); row.addProperty("id", id.toString()); row.addProperty("blockClass", block.getClass().getName());
            row.add("hierarchy", hierarchy(block.getClass())); row.addProperty("stateCount", block.getStateDefinition().getPossibleStates().size());
            row.addProperty("defaultState", state.toString()); row.addProperty("hasBlockEntity", state.hasBlockEntity());
            row.addProperty("modelClass", model.getClass().getName()); row.addProperty("missingModel", model == mc.getModelManager().getMissingModel());
            row.addProperty("originalGeometryProvider", model instanceof design.inherent.skyweavecompat.client.GlassMesh.Provider);
            row.addProperty("hasItem", block.asItem() != Items.AIR);
            var sourceModel = model; var wrappers = new JsonArray();
            if (model.getClass().getName().equals("net.karto.mc2.mc2_interactivefoliage.platform.neoforge.NeoforgeFoliageModel")) {
                var original = net.neoforged.neoforge.client.model.BakedModelWrapper.class.getDeclaredField("originalModel"); original.setAccessible(true);
                wrappers.add(model.getClass().getName()); sourceModel = (net.minecraft.client.resources.model.BakedModel) original.get(model);
                row.add("outerWrappers", wrappers); row.addProperty("underlyingModelClass", sourceModel.getClass().getName());
            }
            if (sourceModel instanceof CopycatModelNeoForge copycat) {
                row.addProperty("coreClass", coreField.get(copycat).getClass().getName()); var entries = new JsonArray();
                for (var raw : (java.util.List<?>) entriesField.get(copycat)) {
                    var entry = (ModelEntry) raw; var part = new JsonObject(); part.addProperty("key", entry.key());
                    part.addProperty("nativeCopycatLogic", entry.type().useCopycatLogic());
                    part.addProperty("partClass", entry.part() == null ? "none" : entry.part().getClass().getName()); entries.add(part);
                }
                row.add("modelEntries", entries);
            }
            var properties = new JsonObject();
            for (var property : state.getProperties()) properties.addProperty(property.getName(), property.getPossibleValues().size());
            row.add("propertyDomains", properties); blocks.add(row);
        }
        for (var item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (!VERSIONS.containsKey(id.getNamespace()) || !(id.getPath().contains("copycat") || item instanceof BlockItem b && included.contains(b.getBlock()))) continue;
            if (items.size() >= 256) throw new IllegalStateException("Split a copycat roster larger than 256 items");
            var row = new JsonObject(); row.addProperty("id", id.toString()); row.addProperty("itemClass", item.getClass().getName());
            if (item instanceof BlockItem block) row.addProperty("block", BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString());
            var model = mc.getItemRenderer().getModel(item.getDefaultInstance(), null, null, 0);
            row.addProperty("defaultItemModelClass", model.getClass().getName()); row.addProperty("customRenderer", model.isCustomRenderer()); items.add(row);
        }
        report.add("providers", providers); report.add("blocks", blocks); report.add("items", items);
        report.addProperty("passed", true); report.addProperty("scope", "Actual current five-provider registration, block/item identity, default model/core/part owners and property domains. No world, tile, material, action, final buffer/draw, CT or persistence acceptance.");
        return report;
    }
    private static boolean copycat(Class<?> type, String id) {
        if (id.contains("copycat")) return true;
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            if (c.getName().toLowerCase(java.util.Locale.ROOT).contains("copycat")) return true;
            for (var i : c.getInterfaces()) if (i.getName().contains("Copycat")) return true;
        }
        return false;
    }
    private static JsonArray hierarchy(Class<?> type) {
        var result = new JsonArray();
        for (Class<?> c = type; c != null && result.size() < 16; c = c.getSuperclass()) result.add(c.getName());
        return result;
    }
}
