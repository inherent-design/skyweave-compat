package design.inherent.skyweaveprison.world;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.*;

/** Native state compilation is separate from full-cube shell palette admission. */
final class PrisonFittings {
    private final Map<Fixture,BlockState> states=new EnumMap<>(Fixture.class);
    private static final Direction[] FACING={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};

    PrisonFittings(CourtPolicy policy) {
        var rooms=policy.rooms().orElseThrow();
        for (var role:Fixture.values()) {
            var state=switch (role) {
                case TABLE -> SpatialPrisonGenerator.fitting(policy.table());
                case BASIN -> SpatialPrisonGenerator.fitting(policy.basin());
                case SINK -> SpatialPrisonGenerator.fitting(policy.sink());
                case TOILET -> SpatialPrisonGenerator.fitting(policy.toilet());
                case STOVE -> SpatialPrisonGenerator.fitting(rooms.stove());
                case DESK -> SpatialPrisonGenerator.fitting(rooms.desk());
                case LOOM -> Blocks.LOOM.defaultBlockState();
                case CRAFT -> Blocks.CRAFTING_TABLE.defaultBlockState();
                case SMITH -> Blocks.SMITHING_TABLE.defaultBlockState();
                case FURNACE -> Blocks.FURNACE.defaultBlockState();
                case ANVIL -> Blocks.ANVIL.defaultBlockState();
                case FOOD, MEDICAL, STAFF, LAUNDRY, SERVICE -> Blocks.BARREL.defaultBlockState();
            };
            if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    || state.hasBlockEntity() && !(state.getBlock() instanceof EntityBlock))
                throw new IllegalArgumentException("Unsupported multi-part Prison fitting: "+role);
            if (state.hasProperty(BlockStateProperties.LIT)) state=state.setValue(BlockStateProperties.LIT,false);
            states.put(role,state);
        }
    }

    BlockState state(Fitting fitting) {
        var state=states.get(fitting.fixture());
        var direction=FACING[fitting.facing()];
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING,direction);
        if (state.hasProperty(BlockStateProperties.FACING))
            return state.setValue(BlockStateProperties.FACING,direction);
        return state;
    }

    /** Only the original noise writer initializes containers. Chunk loading has no repair path. */
    static void initialize(ChunkAccess chunk,BlockPos pos,BlockState state,Fitting fitting) {
        if (!state.hasBlockEntity()) return;
        var entity=((EntityBlock)state.getBlock()).newBlockEntity(pos,state);
        if (entity==null || !entity.getType().isValid(state))
            throw new IllegalStateException("Invalid native Prison fitting at "+pos);
        if (fitting.fixture().cache()) {
            var path="rooms/"+fitting.fixture().name().toLowerCase(Locale.ROOT);
            var table=ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.fromNamespaceAndPath("skyweave_prison",path));
            ((RandomizableContainerBlockEntity)entity).setLootTable(table,fitting.seed());
        }
        chunk.setBlockEntity(entity);
    }
}
