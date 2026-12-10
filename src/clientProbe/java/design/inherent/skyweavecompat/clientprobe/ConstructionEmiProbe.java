package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Read-only native index and REMI membership census; no forced reload or preference writes. */
final class ConstructionEmiProbe {
    private static final Set<String> NAMESPACES = Set.of("mcwwindows", "mcwdoors", "mcwbridges", "mcwfences",
            "mcwpaths", "mcwstairs", "rechiseled", "rechiseledcreate", "createdeco", "dndecor", "copycats", "refurbished_furniture", "kaleidoscope_cookery", "kaleidoscope_tavern", "ultramarine");
    private ConstructionEmiProbe() {}

    static JsonObject inspect(Minecraft mc) throws Exception {
        if (!ConstructionContentProbe.ready()) throw new IllegalStateException("Native EMI not ready");
        var stackType = Class.forName("dev.emi.emi.api.stack.EmiStack");
        var ingredientType = Class.forName("dev.emi.emi.api.stack.EmiIngredient");
        var groupType = Class.forName("com.evandev.remi.feature.stackgroup.data.StackGroup");
        var manager = Class.forName("com.evandev.remi.feature.stackgroup.StackGroupManager");
        var lists = Class.forName("dev.emi.emi.registry.EmiStackList");
        var filtered = (List<?>) lists.getField("filteredStacks").get(null);
        if (filtered.isEmpty() || filtered.size() > 100000) throw new IllegalStateException("Invalid native EMI index size");
        var idReader = stackType.getMethod("getId");
        var itemReader = stackType.getMethod("getItemStack");
        var hiddenReader = Class.forName("dev.emi.emi.runtime.EmiHidden").getMethod("isHidden", ingredientType);
        var observed = new JsonObject();
        observed.addProperty("rawStacks", ((List<?>) lists.getField("stacks").get(null)).size());
        observed.addProperty("filteredStacks", filtered.size());
        var namespaces = new TreeMap<String, Integer>();
        var rows = new JsonArray();
        for (var entry : filtered) {
            var id = (net.minecraft.resources.ResourceLocation) idReader.invoke(entry);

            var row = new JsonObject(); row.addProperty("id", id.toString());
            row.addProperty("hidden", (boolean) hiddenReader.invoke(null, entry));
            row.addProperty("name", ((net.minecraft.network.chat.Component) stackType.getMethod("getName").invoke(entry)).getString());
            var stack = (ItemStack) itemReader.invoke(entry);
            row.addProperty("components", stack.getComponentsPatch().toString());
            row.addProperty("blockItem", stack.getItem() instanceof net.minecraft.world.item.BlockItem);
            var tags = new JsonArray(); stack.getTags().map(t -> t.location().toString()).sorted().forEach(tags::add);
            row.add("itemTags", tags); rows.add(row); namespaces.merge(id.getNamespace(), 1, Integer::sum);
        }
        observed.add("targetStacks", rows);
        var counts = new JsonObject(); namespaces.forEach(counts::addProperty); observed.add("targetNamespaces", counts);
        var groups = new JsonArray();
        for (var entry : (List<?>) manager.getField("stackGroups").get(null)) {
            var row = new JsonObject(); row.addProperty("id", groupType.getMethod("getId").invoke(entry).toString());
            row.addProperty("enabled", groupType.getField("isEnabled").getBoolean(entry));
            row.addProperty("priority", groupType.getField("priority").getInt(entry));
            Object stack = manager.getMethod("getGroupStack", groupType).invoke(null, entry);
            var ids = new JsonArray();
            if (stack != null) for (var wrapper : (List<?>) stack.getClass().getMethod("getItems").invoke(stack)) {
                var real = wrapper.getClass().getField("realStack").get(wrapper);
                ids.add(idReader.invoke(real).toString());
            }
            row.add("visibleMembers", ids); groups.add(row);
            if (groups.size() > 4096) throw new IllegalStateException("Native group census exceeds bound");
        }
        observed.add("groups", groups);
        var grouped = (List<?>) manager.getMethod("buildGroupedStacks", List.class).invoke(null, filtered);
        observed.addProperty("groupedIndexEntries", grouped.size());
        var groupConfig = Class.forName("com.evandev.remi.config.ReliableEmiConfig");
        var config = new JsonObject();
        for (var key : List.of("enableStackGroups", "stackGroupsIndex", "stackGroupsCraftables", "stackGroupsWorkstation", "stackGroupsFavorites"))
            config.addProperty(key, groupConfig.getField(key).getBoolean(null));
        observed.add("effectiveGroupSettings", config);
        observed.addProperty("scope", "Native filtered index, effective item tags, original loaded groups and current hidden-member filtering. No physical UI/search/recipe acceptance.");
        return observed;
    }
}
