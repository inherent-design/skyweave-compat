package design.inherent.skyweaveprison.world;

import com.mojang.serialization.Codec;
import design.inherent.skyweaveprison.PrisonContent;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.*;

/** Per-chunk original instances. Neither a matching plan nor a matching block grants use alone. */
public final class GeneratedActions {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES,PrisonContent.ID);
    private static final Supplier<AttachmentType<List<Long>>> ORIGINAL=TYPES.register("generated_actions",
            ()->AttachmentType.<List<Long>>builder(()->List.of()).serialize(Codec.LONG.listOf(0,Claims.LIMIT)).build());

    private GeneratedActions() {}
    public static void register(IEventBus bus) { TYPES.register(bus); }
    static void record(ChunkAccess chunk,List<Long> positions) {
        if (chunk.hasData(ORIGINAL) || positions.size()>Claims.LIMIT)
            throw new IllegalStateException("Duplicate or excessive Prison action claims");
        chunk.setData(ORIGINAL,List.copyOf(positions));
        chunk.setUnsaved(true);
    }

    private static final ResourceLocation LOOTR=ResourceLocation.parse("lootr:lootr_barrel");
    public static boolean convertedBarrel(BlockState state) {
        return LOOTR.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static final ResourceLocation PERSONAL_CHEST=ResourceLocation.parse("lootr:lootr_chest");
    public static boolean convertedChest(BlockState state) {
        return PERSONAL_CHEST.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static final ResourceLocation SHULKER=ResourceLocation.parse("lootr:lootr_shulker");
    public static boolean convertedShulker(BlockState state) {
        return SHULKER.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }
    private static final ResourceLocation POT=ResourceLocation.parse("lootr:decorated_pot");
    public static boolean convertedPot(BlockState state) {
        return POT.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    static ActionKind kind(BlockState state) {
        if (state.is(Blocks.CRACKED_STONE_BRICKS)) return ActionKind.PANEL;
        if (state.getBlock()==Blocks.CRAFTING_TABLE) return ActionKind.CRAFT;
        if (WorkbenchTable.matches(state)) return ActionKind.WORKBENCH;
        if (state.is(Blocks.LOOM)) return ActionKind.LOOM;
        if (state.is(Blocks.SMITHING_TABLE)) return ActionKind.SMITH;
        if (state.is(Blocks.FURNACE)) return ActionKind.FURNACE;
        if (state.is(Blocks.ANVIL)) return ActionKind.ANVIL;
        if (state.is(Blocks.CHIPPED_ANVIL)) return ActionKind.CHIPPED;
        if (state.is(Blocks.DAMAGED_ANVIL)) return ActionKind.DAMAGED;
        if (state.is(Blocks.CHEST) || convertedChest(state)) {
            var property=net.minecraft.world.level.block.state.properties.BlockStateProperties.CHEST_TYPE;
            if (state.hasProperty(property) && state.getValue(property)!=net.minecraft.world.level.block.state.properties.ChestType.SINGLE)
                return ActionKind.NONE;
            return state.is(Blocks.CHEST)?ActionKind.CHEST:ActionKind.PERSONAL_CHEST;
        }
        if (state.is(Blocks.SHULKER_BOX)) return ActionKind.SHULKER;
        if (convertedShulker(state)) return ActionKind.PERSONAL_SHULKER;
        if (state.is(Blocks.DECORATED_POT)) return ActionKind.POT;
        if (convertedPot(state)) return ActionKind.PERSONAL_POT;
        if (state.is(Blocks.BARREL)) return ActionKind.BARREL;
        return convertedBarrel(state) ? ActionKind.LOOTR : ActionKind.NONE;
    }

    public static boolean menu(BlockState state) { return kind(state).menu(); }

    // Generation writes a vanilla seed container. Wait for the provider before opening it.
    public static boolean awaitingConversion(SpatialPrisonGenerator generator,BlockState state) {
        return (state.is(Blocks.BARREL) || state.is(Blocks.CHEST) || state.is(Blocks.SHULKER_BOX)
                || state.is(Blocks.DECORATED_POT))
                && generator.profile.construction().orElseThrow().version()>=17;
    }

    public static boolean convertedTable(BlockState state) { return WorkbenchTable.matches(state); }

    public static void replaced(LevelChunk chunk,BlockPos pos,BlockState before,BlockState after) {
        if (!PrisonContent.active() || before==null || before.getBlock()==after.getBlock()
                || !(chunk.getLevel() instanceof ServerLevel level) || !level.dimension().equals(PrisonContent.DIMENSION)
                || !chunk.hasData(ORIGINAL)) return;
        var saved=chunk.getData(ORIGINAL);
        if (!saved.contains(pos.asLong())) return;
        if (WorkbenchUse.changing(chunk,pos,before,after)) return;
        var change=StationUse.wearing(level,pos) ? ActionKind.Change.ANVIL_WEAR : ActionKind.Change.REPLACEMENT;
        if (kind(before).retains(kind(after),change)) return;
        revoke(chunk,pos);
    }

    static void revoke(LevelChunk chunk, BlockPos pos) {
        if (!claimed(chunk,pos)) return;
        chunk.setData(ORIGINAL,Claims.without(chunk.getData(ORIGINAL),pos.asLong()));
        chunk.setUnsaved(true);
    }

    /** Immutable saved positions, independent of registry bootstrap. */
    static final class Claims {
        static final int LIMIT=512;
        private Claims() {}

        static List<Long> without(List<Long> saved,long pos) {
            return saved.stream().filter(p->p!=pos).toList();
        }
    }

    public static boolean owns(ServerLevel level,BlockPos pos,BlockState actual) {
        return authorized(level,pos,actual)!=ActionKind.NONE;
    }

    static ActionKind authorized(ServerLevel level,BlockPos pos,BlockState actual) {
        var chunks=level.getChunkSource();
        if (!(chunks.getGenerator() instanceof SpatialPrisonGenerator generator) || !generator.furnished())
            return ActionKind.NONE;
        var chunk=chunks.getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (!claimed(chunk,pos) || WorkbenchUse.pending(level,pos) || chunk.getBlockState(pos)!=actual)
            return ActionKind.NONE;
        var original=kind(generator.stateAt(pos.getX(),pos.getY(),pos.getZ()));
        var current=kind(actual);
        if (!backed(chunk,pos,actual)) return ActionKind.NONE;
        return original.matchesPlan(current) ? original : ActionKind.NONE;
    }

    /** Pure admission read, shared by early dispatch and mutation checks. */
    static boolean backed(LevelChunk chunk,BlockPos pos,BlockState state) {
        if(chunk==null)return false;
        return switch(kind(state)) {
            case WORKBENCH -> WorkbenchTable.grid(chunk,pos,state)!=null;
            case FURNACE -> furnace(chunk,pos)!=null;
            case BARREL, LOOTR, CHEST, PERSONAL_CHEST, POT, PERSONAL_POT, SHULKER, PERSONAL_SHULKER -> storage(chunk,pos,state)!=null;
            default -> true;
        };
    }

    // Do not create an empty inventory when a saved furnace has lost its entity.
    static FurnaceBlockEntity furnace(LevelChunk chunk,BlockPos pos) {
        var entity=chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK);
        return entity instanceof FurnaceBlockEntity furnace && !entity.isRemoved()
                && entity.getLevel()==chunk.getLevel() && pos.equals(entity.getBlockPos())
                && entity.getType().isValid(chunk.getBlockState(pos)) ? furnace : null;
    }

    // Restore only an existing saved entity; CHECK never invents an empty cache.
    static net.minecraft.world.level.block.entity.BlockEntity storage(LevelChunk chunk,BlockPos pos,BlockState state) {
        var entity=chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK);
        return entity!=null && !entity.isRemoved() && entity.getLevel()==chunk.getLevel()
                && entity.getBlockPos().equals(pos) && entity.getType().isValid(state) ? entity : null;
    }

    public static boolean recorded(ServerLevel level,BlockPos pos) {
        return claimed(level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4),pos);
    }

    static boolean claimed(LevelChunk chunk,BlockPos pos) {
        return chunk!=null && chunk.hasData(ORIGINAL) && chunk.getData(ORIGINAL).contains(pos.asLong());
    }
}
