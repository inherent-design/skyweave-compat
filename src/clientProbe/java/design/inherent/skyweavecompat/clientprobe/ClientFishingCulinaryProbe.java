package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.storage.LevelResource;

/** Original and pack-tag counterpart in one server; no simulated cooking or inventory transaction. */
final class ClientFishingCulinaryProbe {
    private static final TagKey<net.minecraft.world.item.Item> LEGACY = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("c", "raw_fishes"));

    static void start(ServerPlayer player, JsonObject proof, Consumer<JsonObject> done) {
        var data = new JsonObject();
        proof.add("culinary", data);
        try {
            data.add("original", inspect(player, false));
            var source = Path.of(System.getProperty("skyweave_compat.probe.fishingCulinary.tag"));
            var root = player.server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("skyweave-fishing-food-fixture");
            var target = root.resolve("data/c/tags/item/raw_fishes.json");
            Files.createDirectories(target.getParent());
            Files.copy(source, target);
            Files.writeString(root.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Owned fishing ingredient control\"}}");
            player.server.getPackRepository().reload();
            var selected = new ArrayList<>(player.server.getPackRepository().getSelectedIds());
            selected.add("file/skyweave-fishing-food-fixture");
            player.server.reloadResources(selected).whenComplete((ignored, failure) -> player.server.execute(() -> {
                try {
                    if (failure != null) throw new IllegalStateException("Food tag reload failed", failure);
                    data.add("withPackTag", inspect(player, true));
                    data.addProperty("scope", "Actual original and reloaded ingredient membership, Cookery recipe ingredients, native smelting and guide assembly. Direct recipe methods, not crafting/cooking consumption, automation or effect timing.");
                    data.addProperty("status", "PASS");
                    done.accept(proof);
                } catch (Throwable problem) { fail(proof, done, problem); }
            }));
        } catch (Throwable failure) { fail(proof, done, failure); }
    }

    private static JsonObject inspect(ServerPlayer player, boolean forwarded) {
        var data = new JsonObject();
        var level = player.serverLevel();
        var recipes = player.server.getRecipeManager();
        for (String id : List.of("tide:bluegill", "starcatcher:bluegigi")) {
            var fish = item(id);
            require(fish.is(LEGACY) == forwarded, "Unexpected Cookery ingredient admission: " + id);
            var row = new JsonObject();
            row.addProperty("cookeryRawFish", fish.is(LEGACY));
            var soup = recipes.byKey(ResourceLocation.parse("kaleidoscope_cookery:flex_stockpot/seafood_miso_soup")).orElseThrow();
            boolean accepted = soup.value().getIngredients().stream().anyMatch(ingredient -> ingredient.test(fish));
            require(accepted == forwarded, "Actual Cookery recipe did not use expected fish ingredient: " + id);
            row.addProperty("cookeryRecipeAcceptsFish", accepted);
            fish.set(DataComponents.CUSTOM_NAME, Component.literal("Food input witness"));
            com.pockyl.handson_fishing.angler.Catches.write(fish, .75, .9, false);
            var input = new SingleRecipeInput(fish);
            var cooked = recipes.getRecipeFor(RecipeType.SMELTING, input, level).orElseThrow().value()
                    .assemble(input, player.registryAccess());
            require(cooked.getCount() == 1 && !cooked.has(DataComponents.CUSTOM_NAME)
                    && !cooked.has(com.pockyl.handson_fishing.registry.FishingComponents.FISH_WEIGHT.get()),
                    "Native cooking unexpectedly duplicated fish or retained raw specimen data");
            row.addProperty("nativeCookedOutput", cooked.save(player.registryAccess()).toString());
            data.add(id, row);
        }
        require(item("minecraft:cod").is(LEGACY) && item("minecraft:salmon").is(LEGACY), "Existing Cookery vanilla ingredients changed");
        require(!item("starcatcher:starcaught_bucket").is(LEGACY), "Food tag admitted a live-fish container");
        require(!item("starcatcher:black_eel").is(LEGACY), "Food tag broadened Starcatcher's excluded eel classification");
        var guideInput = CraftingInput.of(2, 1, List.of(new ItemStack(Items.BOOK), new ItemStack(Items.COD)));
        var guide = recipes.byKey(ResourceLocation.parse("handson_fishing:starcatcher_guide")).orElseThrow().value();
        @SuppressWarnings("unchecked")
        var crafting = (net.minecraft.world.item.crafting.Recipe<CraftingInput>) guide;
        require(crafting.matches(guideInput, level), "HOF's retained book-and-fish guide recipe does not match");
        var output = crafting.assemble(guideInput, player.registryAccess());
        require(output.is(item("starcatcher:starcatcher_guide").getItem()) && output.getCount() == 1,
                "Retained guide recipe produces the wrong result");
        data.addProperty("guide", output.save(player.registryAccess()).toString());
        return data;
    }

    private static ItemStack item(String id) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        require(!stack.isEmpty(), "Expected item " + id);
        return stack;
    }

    private static void fail(JsonObject proof, Consumer<JsonObject> done, Throwable failure) {
        proof.addProperty("status", "FAIL");
        proof.addProperty("error", failure.toString());
        done.accept(proof);
    }

    private static void require(boolean value, String message) {
        if (!value) throw new IllegalStateException(message);
    }
}
