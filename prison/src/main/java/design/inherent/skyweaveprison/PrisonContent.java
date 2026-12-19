package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.*;

/** Independent content owner. Pack data opts a world into the permanent dimension ID. */
@Mod(PrisonContent.ID)
public final class PrisonContent {
    public static final String ID="skyweave_prison";
    private static boolean active;
    public static boolean active() { return active; }
    public static final ResourceKey<Level> DIMENSION=ResourceKey.create(Registries.DIMENSION,id("labyrinth"));
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ID);
    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.chunk.ChunkGenerator>> GENERATORS=DeferredRegister.create(Registries.CHUNK_GENERATOR,ID);
    public static final DeferredHolder<Block,ReturnNodeBlock> NODE=BLOCKS.register("return_node",()->new ReturnNodeBlock(BlockBehaviour.Properties.of().strength(-1,3600000).lightLevel(state->5).noLootTable()));
    static {
        ITEMS.register("return_node",()->new BlockItem(NODE.get(),new Item.Properties()));
        GENERATORS.register("spatial_labyrinth",()->SpatialPrisonGenerator.CODEC);
    }
    public PrisonContent(IEventBus bus) {
        active=net.neoforged.fml.ModList.get().isLoaded("skyweave_resource_patches");
        if(!active)return;
        BLOCKS.register(bus);ITEMS.register(bus);GENERATORS.register(bus);
        bus.addListener(NodeAppearance::register);
        PrisonServer.register();
    }
    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID,path); }
}
