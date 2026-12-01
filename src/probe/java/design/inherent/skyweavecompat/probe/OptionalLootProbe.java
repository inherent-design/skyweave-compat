package design.inherent.skyweavecompat.probe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.HashSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Real loaded loot tables and condition controls, without creating or breaking fixture blocks. */
final class OptionalLootProbe {
    private MinecraftServer pending;

    OptionalLootProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            if (System.getProperty("neighbors.probe.packRecipes") == null) inspect(event.getServer());
            else pending = event.getServer();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending != event.getServer()) return;
            var server = pending; pending = null;
            inspect(server);
        });
    }

    private void inspect(MinecraftServer server) {
        var report = new JsonObject(); var rows = new JsonArray(); report.add("tables", rows);
        try {
            var marker = FMLPaths.GAMEDIR.get().resolve("optional-loot-fixture.json");
            check(Files.isRegularFile(marker) && Files.size(marker) < 128 * 1024, "Bounded fixture marker required");
            var input = JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
            check(input.get("owner").getAsString().equals("portfolio8-optional-loot"), "Wrong fixture owner");
            String expectedSource = input.has("expectedSourcePack") ? input.get("expectedSourcePack").getAsString() : "mod/skyweave_loot_probe_data";
            check(expectedSource.equals("mod/skyweave_loot_probe_data") || expectedSource.equals("mod/skyweave_resource_patches"), "Unknown resource owner");
            String mode = System.getProperty("neighbors.probe.optionalLoot");
            check(mode.equals("original") || mode.equals("repaired"), "Unknown control");
            boolean repaired = mode.equals("repaired"); report.addProperty("mode", mode);
            var seen = new HashSet<String>();
            for (var element : input.getAsJsonArray("tables")) {
                var entry = element.getAsJsonObject(); String name = entry.get("table").getAsString();
                check(seen.add(name) && seen.size() <= 273, "Duplicate or excessive table");
                var id = ResourceLocation.parse(name); var item = ResourceLocation.parse(entry.get("item").getAsString());
                check(!BuiltInRegistries.ITEM.containsKey(item), "Control unexpectedly registers " + item);
                var resource = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "loot_table/" + id.getPath() + ".json");
                var winning = server.getResourceManager().getResource(resource).orElseThrow();
                JsonObject body;
                try (var reader = winning.openAsReader()) { body = JsonParser.parseReader(reader).getAsJsonObject(); }
                check(body.has("neoforge:conditions") == repaired, "Wrong condition owner: " + id);
                if (repaired) {
                    var conditions = body.getAsJsonArray("neoforge:conditions"); check(conditions.size() == 1, "Unexpected gate");
                    var condition = conditions.get(0).getAsJsonObject();
                    check(condition.get("type").getAsString().equals("neoforge:item_exists")
                            && condition.get("item").getAsString().equals(item.toString()), "Gate differs from original item");
                    check(winning.sourcePackId().equals(expectedSource), "Candidate did not win: " + winning.sourcePackId());
                }
                var drops = drops(server, id);
                check(drops.isEmpty(), "Absent item produced loot: " + id);
                var row = new JsonObject(); row.addProperty("table", name); row.addProperty("missingItem", item.toString());
                row.addProperty("sourcePack", winning.sourcePackId()); row.addProperty("drops", drops.size()); rows.add(row);
            }
            check(seen.size() == 273, "Incomplete reviewed census");
            var present = drops(server, ResourceLocation.parse("skyweave_loot_probe_data:stone_present"));
            check(present.size() == 1 && present.getFirst().is(Items.STONE) && present.getFirst().getCount() == 1,
                    "Registered-item condition did not preserve native self-drop");
            check(drops(server, ResourceLocation.parse("skyweave_loot_probe_data:item_absent")).isEmpty(), "Missing-item condition did not skip decoding");
            report.addProperty("registeredItemControl", "minecraft:stone x1"); report.addProperty("missingItemControl", "empty");
            if (input.has("recipeGraph") && input.get("recipeGraph").getAsBoolean()) {
                check(System.getProperty("neighbors.probe.packRecipes", "").equals("curated"), "Curated recipe control required");
                var recipes = new JsonObject(); PackRecipeGraphProbe.inspect(server, recipes); report.add("recipeGraph", recipes);
            }
            var versions = new JsonObject();
            net.neoforged.fml.ModList.get().getMods().forEach(mod -> versions.addProperty(mod.getModId(), mod.getVersion().toString()));
            report.add("loadedVersions", versions);
            report.addProperty("recipeCount", server.getRecipeManager().getRecipes().size());
            report.addProperty("serverTickCount", server.getTickCount());
            report.addProperty("worldGenerator", server.overworld().getChunkSource().getGenerator().getClass().getName());
            report.addProperty("scope", "Native absent-item table loads and same native condition codec with a registered stone control; no Dye Depot-present content, physical mining, or complete pack acceptance");
            report.addProperty("passed", true);
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); }
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("optional-loot-proof.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
        server.halt(false);
    }

    private static java.util.List<ItemStack> drops(MinecraftServer server, ResourceLocation id) {
        var table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
        return table.getRandomItems(new LootParams.Builder(server.overworld())
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.BLOCK_STATE, Blocks.STONE.defaultBlockState())
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY).create(LootContextParamSets.BLOCK));
    }

    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
