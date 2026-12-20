package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.inventory.RefurbishedContentPolicy;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Native catalogue/data confirmation; provider behavior remains owned by its unchanged implementation. */
final class ClientCatwalkRetirementProbe {
    static JsonObject observe(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer();
        if (server == null || !ClientResourcesProbe.markedWorld(server)) throw new IllegalStateException("Marked review world required");
        if (!ConstructionContentProbe.ready()) throw new IllegalStateException("Native EMI not ready");
        var expected = java.util.stream.Stream.of("andesite", "brass", "copper", "industrial", "iron", "zinc", "gold", "netherite")
                .map(metal -> "dndecor:" + metal + "_catwalk").collect(java.util.stream.Collectors.toSet());
        net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), true, mc.level.registryAccess());
        var creative = new java.util.HashSet<String>();
        for (var tab : BuiltInRegistries.CREATIVE_MODE_TAB) for (var stack : tab.getDisplayItems())
            creative.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        check(java.util.Collections.disjoint(expected, creative), "Retired catwalk remains in creative catalogue");
        var index = new java.util.HashSet<String>();
        var api = Class.forName("dev.emi.emi.api.EmiApi"); var type = Class.forName("dev.emi.emi.api.stack.EmiStack");
        var itemReader = type.getMethod("getItemStack");
        for (var entry : (java.util.List<?>)api.getMethod("getIndexStacks").invoke(null)) {
            var stack = (ItemStack)itemReader.invoke(entry); index.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
        check(java.util.Collections.disjoint(expected, index), "Retired catwalk remains in native EMI index");
        check(creative.containsAll(design.inherent.skyweavecompat.construction.CatwalkSaveIdentity.BLOCKS)
                && index.containsAll(design.inherent.skyweavecompat.construction.CatwalkSaveIdentity.BLOCKS), "Replacement discovery is incomplete");
        return server.submit(() -> {
            var report = new JsonObject(); var rows = new JsonArray(); report.add("cases", rows);
            report.addProperty("retiredCreativeEntries", 0); report.addProperty("retiredEmiEntries", 0); report.addProperty("replacementDiscoveryEntries", 10);
            for (String metal : java.util.List.of("andesite", "brass", "copper", "industrial", "iron", "zinc", "gold", "netherite")) {
                String id = "dndecor:" + metal + "_catwalk";
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item instanceof BlockItem, "Legacy registration missing " + id);
                var block = ((BlockItem)item).getBlock();
                check(RefurbishedContentPolicy.disabled(new ItemStack(item)) && RefurbishedContentPolicy.retiredCatwalk(block.defaultBlockState()), "Retirement policy missing " + id);
                var recipeKey = new String[]{"andesite_alloy", "ingots_brass", "ingots_copper", "industrial_iron_block", "ingots_iron", "ingots_zinc", "ingots_gold", "ingots_netherite"}[rows.size()];
                String path = metal + "_catwalk_from_" + recipeKey + "_stonecutting";
                check(server.getRecipeManager().byKey(ResourceLocation.parse("dndecor:" + path)).isEmpty(), "Retired recipe remains " + path);
                check(server.getAdvancements().get(ResourceLocation.parse("dndecor:recipes/building_blocks/" + path)) == null, "Retired unlock remains " + path);
                var row = new JsonObject(); row.addProperty("id", id); row.addProperty("nativeClass", block.getClass().getName()); row.addProperty("policyActive", true); rows.add(row);
            }
            report.addProperty("passed", true);
            report.addProperty("scope", "Eight retained registrations with active retirement tags and absent acquisition/discovery; ten replacement catalogue entries. No world writes. Native placement/recovery parity is retained separately; deeper legacy action qualification deferred by owner, including existing provider/pack failures.");
            return report;
        }).get(10, TimeUnit.SECONDS);
    }
    private static void check(boolean pass, String message) { if (!pass) throw new IllegalStateException(message); }
}
