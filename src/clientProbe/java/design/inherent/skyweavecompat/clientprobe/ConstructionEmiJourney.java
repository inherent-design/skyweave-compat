package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Original REMI group interactions/search and EMI recipe UI; never forces an expansion or search result. */
final class ConstructionEmiJourney {
    private static final List<String> GROUPS = List.of(
            "macaw/windows/wood/blinds", "macaw/doors/wood/barn_door", "macaw/bridges/wood/log_bridge_middle",
            "macaw/fences/wood/picket_fence", "macaw/paths/wood/planks_path", "macaw/stairs/wood/railing",
            "refurbished_furniture/chair/wood", "kaleidoscope_cookery/chair/wood", "kaleidoscope_tavern/sofa/color", "ultramarine/roof_tile/color", "rechiseled/amethyst_block/block", "rechiseled/amethyst_block/connecting_block", "rechiseledcreate/acacia_window/block", "rechiseledcreate/acacia_window/connecting_block");
    private final List<String> families;
    private final java.util.Map<String, String> styleQueries = new java.util.HashMap<>();
    private final Minecraft mc;
    private final Path directory;
    private final JsonArray samples = new JsonArray();
    private final String originalSearch;
    private final int limit;
    private final int start;
    private final Class<?> api = Class.forName("dev.emi.emi.api.EmiApi");
    private final Class<?> stack = Class.forName("dev.emi.emi.api.stack.EmiStack");
    private final Class<?> ingredient = Class.forName("dev.emi.emi.api.stack.EmiIngredient");
    private final Class<?> groups = Class.forName("com.evandev.remi.feature.stackgroup.StackGroupManager");
    private final Class<?> groupType = Class.forName("com.evandev.remi.feature.stackgroup.data.StackGroup");
    private final Class<?> stacks = Class.forName("com.evandev.remi.integration.emi.StackManager");
    private final Class<?> sidebar = Class.forName("dev.emi.emi.config.SidebarType");
    private final Object index;
    private Object group, groupStack, real;
    private ResourceLocation groupId;
    private String memberId, name;
    private JsonObject sample;
    private boolean originalExpanded;
    private int phase, selected, frames;
    private String capturedStage;
    private CompletableFuture<Void> reload;
    private Object oldGroupList;
    private Object priorSearchResults;
    private String requestedQuery;

    ConstructionEmiJourney(Minecraft mc, Path directory, boolean reloadResources, int startIndex, JsonArray requested) throws Exception {
        if (requested != null) {
            if (requested.isEmpty() || requested.size() > 24) throw new IllegalArgumentException("Expected 1–24 explicit native family samples");
            var selectedFamilies = new java.util.ArrayList<String>();
            for (var element : requested) {
                var entry = element.getAsJsonObject();
                String family = entry.get("group").getAsString(), query = entry.get("query").getAsString();
                if (!family.matches("[a-z0-9_]+(?:/[a-z0-9_]+)+") || query.isBlank() || query.length() > 120 || styleQueries.put(family, query) != null)
                    throw new IllegalArgumentException("Invalid or duplicate explicit EMI sample");
                selectedFamilies.add(family);
            }
            families = List.copyOf(selectedFamilies);
        } else families = GROUPS;
        this.mc = mc; this.directory = directory; start = reloadResources ? 0 : startIndex;
        if (start < 0 || start >= families.size()) throw new IllegalArgumentException("Unknown family start index");
        selected = start; limit = reloadResources ? 1 : families.size();
        originalSearch = (String) api.getMethod("getSearchText").invoke(null);
        index = sidebar.getField("INDEX").get(null);
        if (reloadResources) {
            oldGroupList = groups.getField("stackGroups").get(null);
            phase = -2; reload = mc.reloadResourcePacks();
        }
    }
    int phase() { return phase; }
    void renderFrame() throws Exception {
        if (!mc.isWindowActive() || mc.getOverlay() != null || mc.screen == null) return;
        frames++;
        if (selected != start || frames < 6 || (phase != 1 && phase != 2 && phase != 6)) return;
        String stage = phase == 1 ? "collapsed" : phase == 2 ? "expanded" : "recipes";
        if (stage.equals(capturedStage)) return;
        if (ConstructionSurfaceProbe.capture(mc, directory.resolve("emi/" + stage + "/frame.jpg"))) capturedStage = stage;
    }
    private void next(int value) { phase = value; frames = 0; }
    private boolean expanded() throws Exception { return (boolean) stacks.getMethod("isGroupExpanded", sidebar, ResourceLocation.class).invoke(null, index, groupId); }
    private void toggle() throws Exception { stacks.getMethod("onStackInteraction", ingredient, sidebar).invoke(null, groupStack, index); }
    private void search(String value) throws Exception {
        api.getMethod("setSearchText", String.class).invoke(null, value);
        var search = Class.forName("dev.emi.emi.search.EmiSearch");
        priorSearchResults = search.getField("stacks").get(null); requestedQuery = value;
        search.getMethod("search", String.class).invoke(null, value); frames = 0;
    }
    private boolean searchPublished() throws Exception {
        var search = Class.forName("dev.emi.emi.search.EmiSearch");
        var thread = (Thread) search.getField("searchThread").get(null);
        return (thread == null || !thread.isAlive()) && search.getField("stacks").get(null) != priorSearchResults
                && requestedQuery.equals(api.getMethod("getSearchText").invoke(null));
    }
    private boolean searchSettled() throws Exception {
        return frames >= 6 && searchPublished();
    }
    private boolean foundMember() throws Exception {
        var type = Class.forName("dev.emi.emi.search.EmiSearch");
        var compiled = type.getField("compiledQuery").get(null);
        boolean direct = compiled != null && (boolean) compiled.getClass().getMethod("test", stack).invoke(compiled, real);
        // Group members can be copies of baked index stacks. Native NameQuery uses
        // identity sets on its baked path; use its original unbaked path for this copy.
        Object full = compiled == null ? null : compiled.getClass().getField("fullQuery").get(compiled);
        boolean matches = full == null || (boolean) Class.forName("dev.emi.emi.search.Query").getMethod("matchesUnbaked", stack).invoke(full, real);
        var witness = new JsonObject(); witness.addProperty("requestedQuery", requestedQuery);
        witness.addProperty("nativeWidgetQuery", (String) api.getMethod("getSearchText").invoke(null));
        witness.addProperty("freshNativePublication", searchPublished()); witness.addProperty("compiledBakedPathOnGroupMember", direct); witness.addProperty("originalUnbakedQueryMatchesMember", matches);
        var list = (List<?>) stacks.getField("searchedStacks").get(null);
        var ids = new JsonArray(); boolean found = false;
        if (list != null) for (var entry : list) {
            String id = stack.getMethod("getId").invoke(entry).toString();
            found |= id.equals(memberId); if (ids.size() < 16) ids.add(id);
        }
        witness.addProperty("nativeSearchEntryCount", list == null ? -1 : list.size());
        witness.add("firstNativeSearchIds", ids); witness.addProperty("memberInNativeSearch", found);
        sample.add("lastSearchWitness", witness); // The original worker publishes only if it is still current (EmiSearch.apply),
        // while compiledQuery is a process-global diagnostic overwritten by any worker.
        // Acceptance follows the fresh published native results, not re-testing a copy
        // against that unbound global object.
        return searchPublished() && found;
    }
    private void requireRecipeScreen() {
        if (mc.screen == null || !mc.screen.getClass().getName().equals("dev.emi.emi.screen.RecipeScreen"))
            throw new IllegalStateException("Original EMI recipe action did not open its native recipe screen for " + memberId);
    }

    JsonObject tick(JsonObject row) throws Exception {
        row.add("emiNativeJourneys", samples); row.addProperty("emiPhase", phase); row.addProperty("emiSample", selected);
        if (phase == -2) {
            row.addProperty("resourceReloadDone", reload.isDone());
            row.addProperty("nativeEmiReady", ConstructionContentProbe.ready());
            row.addProperty("nativeGroupListReplaced", groups.getField("stackGroups").get(null) != oldGroupList);
        }
        if (phase == -2) {
            if (!reload.isDone() || !ConstructionContentProbe.ready() || mc.getOverlay() != null) return null;
            reload.join();
            if (groups.getField("stackGroups").get(null) == oldGroupList) throw new IllegalStateException("Native REMI groups did not rebuild after original resource reload");
            row.addProperty("nativeResourceReloadAndFreshGroups", true); oldGroupList = null; reload = null; next(0);
        }
        if (phase == 0) {
            if (selected == limit) {
                search(originalSearch); mc.setScreen(null); next(9); return null;
            }
            groupId = ResourceLocation.parse("create_skyweave:" + families.get(selected));
            group = null;
            for (var candidate : (List<?>) groups.getField("stackGroups").get(null))
                if (groupId.equals(groupType.getMethod("getId").invoke(candidate))) { group = candidate; break; }
            if (group == null) throw new IllegalStateException("Authored native EMI family missing: " + groupId);
            groupStack = groups.getMethod("getGroupStack", groupType).invoke(null, group);
            var members = (List<?>) groupStack.getClass().getMethod("getItems").invoke(groupStack);
            if (members.size() < 2) throw new IllegalStateException("Native family has fewer than two visible members: " + groupId);
            real = members.getFirst().getClass().getField("realStack").get(members.getFirst());
            memberId = stack.getMethod("getId").invoke(real).toString();
            name = ((Component) stack.getMethod("getName").invoke(real)).getString();
            sample = new JsonObject(); sample.addProperty("group", groupId.toString()); sample.addProperty("visibleMembers", members.size());
            sample.addProperty("member", memberId); sample.addProperty("memberName", name); samples.add(sample);
            originalExpanded = expanded(); if (originalExpanded) toggle();
            var label = ((Component) groupStack.getClass().getMethod("getName").invoke(groupStack)).getString();
            if (label.startsWith("emi.group.")) throw new IllegalStateException("Untranslated family label: " + label);
            sample.addProperty("label", label);
            mc.setScreen(new InventoryScreen(mc.player));
            String query = label.replaceFirst("^(Macaw's|Refurbished|Cookery|Tavern|Ultramarine) ", "").replaceFirst(" \\(.*\\)$", "");
            if (families.get(selected).startsWith("rechiseled/")) query = "amethyst";
            if (families.get(selected).startsWith("rechiseledcreate/")) query = "acacia window";
            query = styleQueries.getOrDefault(families.get(selected), query);
            sample.addProperty("styleQuery", query); search(query); capturedStage = null; next(1); return null;
        }
        if (phase == 1) {
            if (!searchSettled() || selected == start && !"collapsed".equals(capturedStage)) return null;
            if (expanded()) throw new IllegalStateException("Original collapsed state did not settle");
            if (!foundMember()) throw new IllegalStateException("Native style search lost member: " + memberId);
            sample.addProperty("styleSearch", true); toggle(); next(2); return null;
        }
        if (phase == 2) {
            if (!searchSettled() || selected == start && !"expanded".equals(capturedStage)) return null;
            if (!expanded()) throw new IllegalStateException("Original native expansion did not settle");
            sample.addProperty("nativeExpansion", true); search(name); next(3); return null;
        }
        if (phase == 3) {
            if (!searchSettled()) return null;
            if (!foundMember()) throw new IllegalStateException("Native item-name/material search lost member: " + memberId);
            sample.addProperty("nameMaterialSearch", true);
            search("@" + ResourceLocation.parse(memberId).getNamespace() + " " + name); next(4); return null;
        }
        if (phase == 4) {
            if (!searchSettled()) return null;
            if (!foundMember()) throw new IllegalStateException("Native mod/name search lost member: " + memberId);
            sample.addProperty("modNameSearch", true);
            // Component-specific stacks must survive native grouping without losing their patch.
            var named = ((ItemStack) stack.getMethod("getItemStack").invoke(real)).copy();
            named.set(DataComponents.CUSTOM_NAME, Component.literal("construction7-component-control"));
            var namedEmi = stack.getMethod("of", ItemStack.class).invoke(null, named);
            var output = (List<?>) groups.getMethod("buildGroupedStacks", List.class).invoke(null, List.of(namedEmi));
            if (output.size() != 1 || !ItemStack.matches(named, (ItemStack) stack.getMethod("getItemStack").invoke(output.getFirst())))
                throw new IllegalStateException("Native component-specific single stack changed");
            sample.addProperty("namedComponentAndSingleMemberPreserved", true);
            if (selected == start) { search("construction7_no_such_item_020d1b"); next(5); }
            else { api.getMethod("displayRecipes", ingredient).invoke(null, real); next(6); }
            return null;
        }
        if (phase == 5) {
            if (!searchSettled()) return null;
            var original = (List<?>) Class.forName("dev.emi.emi.search.EmiSearch").getField("stacks").get(null);
            var displayed = (List<?>) stacks.getField("searchedStacks").get(null);
            if (original == null || displayed == null || !original.isEmpty() || !displayed.isEmpty())
                throw new IllegalStateException("Original unknown-item search did not publish empty results");
            sample.addProperty("nativeEmptySearchNegative", true); search(name); next(10); return null;
        }
        if (phase == 10) {
            if (!searchSettled() || !foundMember()) return null;
            api.getMethod("displayRecipes", ingredient).invoke(null, real); next(6); return null;
        }
        if (phase == 6) {
            if (frames < 6 || selected == start && !"recipes".equals(capturedStage)) return null;
            sample.addProperty("recipeScreenActual", mc.screen == null ? "none" : mc.screen.getClass().getName());
            requireRecipeScreen(); sample.addProperty("nativeRecipeScreen", true);
            api.getMethod("displayUses", ingredient).invoke(null, real); next(7); return null;
        }
        if (phase == 7) {
            if (frames < 6) return null;
            sample.addProperty("nativeUsesRequestReturned", true);
            sample.addProperty("usesScreenClass", mc.screen == null ? "none" : mc.screen.getClass().getName());
            if (expanded() != originalExpanded) toggle();
            if (expanded() != originalExpanded) throw new IllegalStateException("Native expansion restoration failed");
            sample.addProperty("expansionRestored", true); selected++; next(0); return null;
        }
        if (phase == 9) {
            if (!searchPublished()) return null;
            if (!originalSearch.equals(api.getMethod("getSearchText").invoke(null)) || mc.screen != null)
                throw new IllegalStateException("Native search/screen restoration failed");
            row.add("emiNativeJourneys", samples);
            row.addProperty("scope", "Original native expansion API, style/name/mod search, named-component/single-member control, recipe screen and uses request; no OS pointer or all-recipe/permission acceptance.");
            var checks = new JsonObject(); checks.addProperty("native_groups_present_and_localized", samples.size() == limit - start);
            checks.addProperty("native_expansion_search_and_recipes", true); checks.addProperty("native_components_and_single_member", true);
            checks.addProperty("native_ui_state_restored", true); return checks;
        }
        return null;
    }
}
