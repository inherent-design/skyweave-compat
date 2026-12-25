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
    public static final DeferredHolder<Block,Block> MIRROR=BLOCKS.register("mirror",
            () -> new MirrorBlock(BlockBehaviour.Properties.of().strength(-1,3600000).noLootTable()));
    public static final DeferredHolder<Block,Block> SKY=BLOCKS.register("night_ceiling",
            () -> new Block(BlockBehaviour.Properties.of().strength(-1,3600000).noLootTable()));
    public static final DeferredHolder<Block,Block> EXIT=BLOCKS.register("island_exit",
            () -> new Block(BlockBehaviour.Properties.of().strength(-1,3600000).noLootTable().noCollission().lightLevel(state->15)));
    static {
        // Keep the old item ID readable in inventories. It no longer places a block.
        ITEMS.register("return_node",()->new Item(new Item.Properties()));
        ITEMS.registerSimpleBlockItem("mirror", MIRROR);
        ITEMS.registerSimpleBlockItem("night_ceiling", SKY);
        GENERATORS.register("spatial_labyrinth",()->SpatialPrisonGenerator.CODEC);
    }
    public PrisonContent(IEventBus bus) {
        active=net.neoforged.fml.ModList.get().isLoaded("skyweave_resource_patches");
        if(!active)return;
        design.inherent.skyweaveprison.world.GeneratedActions.register(bus);
        BLOCKS.register(bus);ITEMS.register(bus);GENERATORS.register(bus);
        bus.addListener(PrisonChannel::register);
        PrisonServer.register();
    }
    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID,path); }
}
