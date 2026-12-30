/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.inventory;

import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.minecraft.world.level.chunk.LevelChunk;

/** Pack data selects restrictions; absent tags leave standalone furniture behavior unchanged. */
public final class RefurbishedContentPolicy {
    public static final TagKey<Item> ITEMS = TagKey.create(Registries.ITEM, id("disabled_furniture_items"));
    public static final TagKey<Block> BLOCKS = TagKey.create(Registries.BLOCK, id("disabled_furniture_blocks"));
    public static final TagKey<Item> RETIRED_CATWALK_ITEMS = TagKey.create(Registries.ITEM, id("retired_dnd_catwalk_items"));
    public static final TagKey<Block> RETIRED_CATWALK_BLOCKS = TagKey.create(Registries.BLOCK, id("retired_dnd_catwalk_blocks"));
    private static final TagKey<Item> CONSTRUCTION_ITEMS = TagKey.create(Registries.ITEM, id("retired_construction_items"));
    private static final TagKey<Block> CONSTRUCTION_BLOCKS = TagKey.create(Registries.BLOCK, id("retired_construction_blocks"));
    private static final ResourceLocation GENERATOR = ResourceLocation.fromNamespaceAndPath("refurbished_furniture", "light_electricity_generator");

    private RefurbishedContentPolicy() {}
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("skyweave_compat", path); }
    public static boolean disabled(ItemStack stack) {
        return !stack.isEmpty() && (OptionalIntegrations.enabled(Feature.REFURBISHED_CONTENT_POLICY) && stack.is(ITEMS)
                || OptionalIntegrations.enabled(Feature.DND_DECO_CATWALKS) && (stack.is(RETIRED_CATWALK_ITEMS) || stack.is(CONSTRUCTION_ITEMS)));
    }
    public static boolean retiredCatwalk(BlockState state) {
        return OptionalIntegrations.enabled(Feature.DND_DECO_CATWALKS) && state.is(RETIRED_CATWALK_BLOCKS);
    }
    public static boolean disabled(BlockState state) {
        return OptionalIntegrations.enabled(Feature.REFURBISHED_CONTENT_POLICY) && state.is(BLOCKS)
                || retiredCatwalk(state)
                || OptionalIntegrations.enabled(Feature.DND_DECO_CATWALKS) && state.is(CONSTRUCTION_BLOCKS);
    }
    public static boolean electricityDisabled() { return disabled(BuiltInRegistries.BLOCK.get(GENERATOR).defaultBlockState()); }

    /** No inventory, schema, block type, or stored component is replaced. */
    public static void retirePower(BlockEntity entity) {
        var level = entity.getLevel();
        if (level == null || level.isClientSide() || retiredCatwalk(entity.getBlockState()) || !disabled(entity.getBlockState())
                || !level.hasChunkAt(entity.getBlockPos()) || level.getBlockEntity(entity.getBlockPos()) != entity) return;
        BlockState original = entity.getBlockState(), state = original;
        if (state.hasProperty(BlockStateProperties.POWERED)) state = state.setValue(BlockStateProperties.POWERED, false);
        if (state.hasProperty(BlockStateProperties.LIT)) state = state.setValue(BlockStateProperties.LIT, false);
        if (state != original) level.setBlock(entity.getBlockPos(), state, Block.UPDATE_ALL);
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (!OptionalIntegrations.enabled(Feature.REFURBISHED_CONTENT_POLICY)) return;
            if (!(event.getChunk() instanceof LevelChunk chunk) || event.getLevel().isClientSide()) return;
            var server = chunk.getLevel().getServer();
            if (server == null) return;
            var entities = java.util.List.copyOf(chunk.getBlockEntities().values());
            server.execute(() -> entities.forEach(RefurbishedContentPolicy::retirePower));
        });
        modBus.addListener(EventPriority.LOWEST, (BuildCreativeModeTabContentsEvent event) -> {
            // The exposed sets are read-only. Apply removals through NeoForge's event API.
            java.util.stream.Stream.concat(event.getParentEntries().stream(), event.getSearchEntries().stream())
                    .filter(RefurbishedContentPolicy::disabled).toList().forEach(stack ->
                        event.remove(stack, net.minecraft.world.item.CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS));
        });
        NeoForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
            if (disabled(event.getEntity().getMainHandItem())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            // Existing containers retain their native contents-recovery menu. Other retired
            // controls, including switches and doorbells, must not perform instant actions.
            var level = event.getLevel();
            if (disabled(level.getBlockState(event.getPos())) && !retiredCatwalk(level.getBlockState(event.getPos()))
                    && !(level.getBlockEntity(event.getPos()) instanceof Container)) {
                event.setCancellationResult(InteractionResult.FAIL);
                event.setCanceled(true);
            }
        });
    }
}
