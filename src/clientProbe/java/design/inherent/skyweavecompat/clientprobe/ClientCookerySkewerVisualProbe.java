/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.decoration.CandiedSkewerBlock;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;

/** Native baked models and actual synchronized world exhibit; no product renderer changes. */
final class ClientCookerySkewerVisualProbe {
    private record Display(BlockPos pos, BlockState state) { }
    private static final Minecraft MC = Minecraft.getInstance();
    private static final List<String> ITEMS = List.of("candied_apple_skewer", "candied_chorus_fruit_skewer", "candied_glow_berry_skewer", "candied_sweet_berry_skewer", "candied_caterpillar_skewer");
    private static CompletableFuture<List<Display>> pending;
    private static BakedModel capturedModel;
    private static int frames;
    static {
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            if (pending != null && MC.level != null && MC.screen == null) frames++;
        });
    }
    private ClientCookerySkewerVisualProbe() { }

    static void start() throws Exception {
        check(pending == null && MC.player != null && MC.level != null && MC.screen == null && MC.getSingleplayerServer() != null, "Owned integrated skewer exhibit required");
        var marker = MC.gameDirectory.toPath().resolve("misc-review-fixture.json");
        check(JsonParser.parseString(Files.readString(marker)).getAsJsonObject().get("owner").getAsString().equals("portfolio8-skewer-visual"), "Wrong skewer visual fixture owner");
        MC.options.setCameraType(CameraType.FIRST_PERSON); frames = 0;
        var server = MC.getSingleplayerServer(); var actor = MC.player.getUUID();
        pending = CompletableFuture.supplyAsync(() -> {
            var player = server.getPlayerList().getPlayer(actor); check(player != null && player.getGameProfile().getName().equals("ViewerWitness"), "Wrong skewer exhibit player");
            var level = player.serverLevel(); player.closeContainer(); player.setGameMode(GameType.CREATIVE); player.getInventory().clearContent(); player.getInventory().selected = 0;
            for (var pos : BlockPos.betweenClosed(new BlockPos(-2, 79, -3), new BlockPos(15, 88, 13)))
                level.setBlockAndUpdate(pos, pos.getY() == 79 ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            var displays = new ArrayList<Display>();
            for (int row = 0; row < 4; row++) for (int index = 0; index < ITEMS.size(); index++) {
                boolean upright = row < 2; var name = ITEMS.get(index);
                var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery", name + (upright ? "_upright" : "_side")));
                check(block instanceof CandiedSkewerBlock, "Native skewer exhibit block missing"); var skewer = (CandiedSkewerBlock) block;
                var support = new BlockPos(index * 3, 84 - row, row * 3);
                for (int y = 80; y <= support.getY(); y++) level.setBlockAndUpdate(new BlockPos(support.getX(), y, support.getZ()), Blocks.SMOOTH_STONE.defaultBlockState());
                var target = upright ? support.above() : support.south();
                var state = block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH)
                        .setValue(skewer.getCountProperty(), row % 2 == 0 ? 1 : skewer.getMaxCount());
                level.setBlockAndUpdate(target, state); check(state.canSurvive(level, target), "Native exhibit support/orientation invalid"); displays.add(new Display(target, state));
                if (row == 0) player.getInventory().setItem(index, new ItemStack(skewer.getItem().get()));
            }
            var cargo = new ItemStack(Items.DIAMOND, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated skewer visual cargo")); player.getInventory().setItem(20, cargo);
            player.getAbilities().flying = true; player.onUpdateAbilities(); player.connection.teleport(6.5, 87, 19.5, 180, 28); level.setDayTime(6000); player.inventoryMenu.broadcastFullState();
            return List.copyOf(displays);
        }, server);
    }

    static JsonObject observe(String stage) {
        check(List.of("before", "after-reload").contains(stage), "Explicit skewer visual lifecycle stage required");
        var report = new JsonObject(); report.addProperty("ready", false);
        check(pending != null && MC.player != null && MC.level != null && MC.screen == null && MC.getSingleplayerServer() != null, "Skewer exhibit owner missing");
        if (!pending.isDone() || frames < 10) return report;
        var displays = pending.join();
        for (var display : displays) if (!MC.level.getBlockState(display.pos).equals(display.state)) return report;
        for (int index = 0; index < ITEMS.size(); index++) if (!MC.player.getInventory().getItem(index).is(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery", ITEMS.get(index))))) return report;
        var blocks = BuiltInRegistries.BLOCK.stream().filter(block -> block instanceof CandiedSkewerBlock).toList(); check(blocks.size() == 10, "Native skewer block roster differs");
        var models = new JsonArray(); var sprites = new java.util.TreeSet<String>();
        for (var block : blocks) for (var state : block.getStateDefinition().getPossibleStates()) {
            var model = MC.getBlockRenderer().getBlockModel(state); check(model != MC.getModelManager().getMissingModel(), "Missing native skewer block model");
            int quads = 0;
            for (int side = -1; side < Direction.values().length; side++)
                for (var quad : model.getQuads(state, side < 0 ? null : Direction.values()[side], RandomSource.create(42), net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null)) {
                    String sprite = quad.getSprite().contents().name().toString(); check(!sprite.equals("minecraft:missingno"), "Missing native skewer block sprite"); sprites.add(sprite); quads++;
                }
            check(quads > 0, "Empty native skewer block model"); var row = new JsonObject(); row.addProperty("state", state.toString()); row.addProperty("quads", quads); models.add(row);
        }
        check(models.size() == 276, "Native skewer count/facing domain differs");
        var itemModels = new JsonArray();
        for (var name : ITEMS) {
            var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery", name)));
            var model = MC.getItemRenderer().getModel(stack, MC.level, MC.player, 42); check(model != MC.getModelManager().getMissingModel(), "Missing native skewer item model");
            int quads = 0;
            for (var pass : model.getRenderPasses(stack, false)) for (int side = -1; side < Direction.values().length; side++)
                for (var quad : pass.getQuads(null, side < 0 ? null : Direction.values()[side], RandomSource.create(42), net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null)) {
                    String sprite = quad.getSprite().contents().name().toString(); check(!sprite.equals("minecraft:missingno"), "Missing native skewer item sprite"); sprites.add(sprite); quads++;
                }
            check(quads > 0 && !model.isCustomRenderer(), "Native skewer item model owner changed"); var row = new JsonObject(); row.addProperty("item", name); row.addProperty("quads", quads); itemModels.add(row);
        }
        var selected = MC.getBlockRenderer().getBlockModel(displays.getFirst().state);
        if (stage.equals("before")) { check(capturedModel == null, "Skewer original model already captured"); capturedModel = selected; }
        else check(capturedModel != null && capturedModel != selected, "Native resource reload did not replace selected skewer model");
        var cargo = new ItemStack(Items.DIAMOND, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated skewer visual cargo"));
        check(ItemStack.matches(MC.player.getInventory().getItem(20), cargo), "Native visual exhibit changed cargo");
        report.addProperty("ready", true); report.addProperty("passed", true); report.addProperty("stage", stage); report.addProperty("worldFrames", frames);
        report.addProperty("displaysSynchronized", displays.size()); report.addProperty("camera", MC.options.getCameraType().name()); report.addProperty("windowActive", MC.isWindowActive());
        report.addProperty("clientLevelIdentity", System.identityHashCode(MC.level)); report.addProperty("selectedModelIdentity", System.identityHashCode(selected)); report.addProperty("reloadReplacedCapturedModel", stage.equals("after-reload"));
        report.add("blockModels", models); report.add("itemModels", itemModels); var spriteRows = new JsonArray(); sprites.forEach(spriteRows::add); report.add("sprites", spriteRows);
        var origins = new JsonObject();
        for (var sprite : sprites) {
            var id = ResourceLocation.parse(sprite); var resource = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/" + id.getPath() + ".png");
            origins.addProperty(resource.toString(), MC.getResourceManager().getResource(resource).orElseThrow().sourcePackId());
        }
        report.add("spriteSources", origins);
        var packs = new JsonArray(); MC.getResourcePackRepository().getSelectedIds().forEach(packs::add); report.add("selectedPacks", packs);
        report.addProperty("scope", "Actual native baked block models for all276count/facing states and5item models, plus20server-seeded min/max upright/side world exhibits synchronized to real integrated client. Native world frames/screenshots and same-level resource reload; no pixel visibility inferred from model queries. Not physical placement/input, TCP, full playing resource cohort, all hand/view/lighting/shader contexts, or saved-world lifecycle.");
        return report;
    }
    private static void check(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
