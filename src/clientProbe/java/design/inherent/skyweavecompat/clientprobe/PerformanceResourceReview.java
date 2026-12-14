package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Bounded diagnostic geometry checks; these are not a whole-pack visual acceptance claim. */
final class PerformanceResourceReview {
    private PerformanceResourceReview() {}

    static JsonObject capture(Minecraft mc, String stage) throws Exception {
        var result = new JsonObject(); result.addProperty("stage", stage);
        var blocks = new JsonArray(); var items = new JsonArray();
        for (var namespace : List.of("additionalplacements", "copycats", "minecraft", "kaleidoscope_cookery")) {
            var perClass = new java.util.HashMap<Class<?>, Integer>();
            var selected = BuiltInRegistries.BLOCK.keySet().stream()
                    .filter(id -> id.getNamespace().equals(namespace))
                    .filter(id -> !List.of("air", "cave_air", "void_air").contains(id.getPath()))
                    .sorted()
                    .filter(id -> !namespace.equals("additionalplacements")
                            || perClass.merge(BuiltInRegistries.BLOCK.get(id).getClass(), 1, Integer::sum) <= 4)
                    .limit(namespace.equals("additionalplacements") ? 48 : 12).toList();
            for (var id : selected) {
                var states = BuiltInRegistries.BLOCK.get(id).getStateDefinition().getPossibleStates();
                for (int index : new int[]{0, states.size() / 2, states.size() - 1}) {
                    var state = states.get(index); var model = mc.getBlockRenderer().getBlockModel(state);
                    require(model != mc.getModelManager().getMissingModel(), "Missing block model: " + state);
                    var row = geometry(model, state, null); row.addProperty("state", state.toString()); blocks.add(row);
                }
            }
        }
        for (var name : List.of("minecraft:iron_pickaxe", "minecraft:iron_sword", "minecraft:torch",
                "minecraft:lantern", "minecraft:glass", "minecraft:flower_pot", "minecraft:cave_vines",
                "kaleidoscope_cookery:knife", "copycats:copycat_slab")) {
            var id = ResourceLocation.parse(name);
            if (!BuiltInRegistries.ITEM.containsKey(id)) continue;
            var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
            var model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 42);
            require(model != mc.getModelManager().getMissingModel(), "Missing item model: " + id);
            var row = geometry(model, null, stack); row.addProperty("item", name); items.add(row);
        }
        result.add("blocks", blocks); result.add("items", items);
        var winning = new JsonArray();
        for (var id : List.of("minecraft:models/block/lantern.json", "minecraft:models/item/iron_pickaxe.json",
                "minecraft:models/block/flower_pot.json", "minecraft:models/block/cave_vines.json")) {
            var resource = mc.getResourceManager().getResource(ResourceLocation.parse(id));
            if (resource.isEmpty()) continue;
            try (var input = resource.get().open()) {
                var row = new JsonObject(); row.addProperty("id", id);
                row.addProperty("pack", resource.get().sourcePackId());
                row.addProperty("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.readAllBytes())));
                winning.add(row);
            }
        }
        result.add("winningResources", winning);
        if (stage.equals("world-0")) result.add("punchyResolution", punchyResolution());
        return result;
    }

    static JsonObject punchyResolution() throws Exception {
        var type = Class.forName("punchy.client.bedrockitems.BedrockItemSystem");
        var system = type.getMethod("get").invoke(null);
        var definitions = type.getDeclaredField("definitions"); definitions.setAccessible(true);
        var method = type.getDeclaredMethod("resolveDefinition", ItemStack.class); method.setAccessible(true);
        var stacks = new java.util.ArrayList<ItemStack>();
        for (var id : List.of("minecraft:iron_sword", "minecraft:torch", "minecraft:stick", "minecraft:book")) {
            var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))); stacks.add(stack);
            var named = stack.copy(); named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    net.minecraft.network.chat.Component.literal("Performance diagnostic")); stacks.add(named);
        }
        var result = new JsonObject(); result.addProperty("definitions", ((List<?>)definitions.get(system)).size());
        var rounds = new JsonArray(); result.add("rounds", rounds);
        for (int round = 0; round < 3; round++) {
            long start = System.nanoTime(); int matches = 0;
            for (int i = 0; i < 512; i++) for (var stack : stacks)
                if (method.invoke(system, stack) != null) matches++;
            var row = new JsonObject(); row.addProperty("calls", 4096); row.addProperty("matches", matches);
            row.addProperty("nanos", System.nanoTime() - start); rounds.add(row);
        }
        result.addProperty("scope", "Native resolution of transient named/ordinary stacks, including reflection; no alternative, frame-time, or exclusive-cost claim");
        return result;
    }

    private static JsonObject geometry(BakedModel model, BlockState state, ItemStack stack) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256"); int count = 0;
        for (var pass : stack == null ? List.of(model) : model.getRenderPasses(stack, false))
            for (int side = -1; side < 6; side++)
                for (var quad : pass.getQuads(state, side < 0 ? null : Direction.values()[side], RandomSource.create(42), ModelData.EMPTY, null)) {
                    var sprite = quad.getSprite().contents().name().toString();
                    require(!sprite.equals("minecraft:missingno"), "Missing sprite in selected native geometry: " + (state != null ? state : stack.getItem()));
                    digest.update((sprite + ":" + quad.getDirection() + ":" + quad.getTintIndex()
                            + ":" + Arrays.toString(quad.getVertices())).getBytes(StandardCharsets.UTF_8)); count++;
                }
        var row = new JsonObject(); row.addProperty("quads", count);
        row.addProperty("sha256", HexFormat.of().formatHex(digest.digest()));
        row.addProperty("customRenderer", model.isCustomRenderer()); return row;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
