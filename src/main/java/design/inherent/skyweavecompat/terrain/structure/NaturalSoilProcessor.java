package design.inherent.skyweavecompat.terrain.structure;

import com.mojang.serialization.MapCodec;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.SkyweaveCompat;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.event.lifecycle.InterModProcessEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Explicit authored ambient soil only; paths, paving, crops and wet walkways keep their native output. */
public final class NaturalSoilProcessor extends StructureProcessor {
    public static final NaturalSoilProcessor INSTANCE = new NaturalSoilProcessor();
    public static final MapCodec<NaturalSoilProcessor> CODEC = MapCodec.unit(INSTANCE);
    private static final DeferredRegister<StructureProcessorType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, SkyweaveCompat.ID);
    private static final Supplier<StructureProcessorType<NaturalSoilProcessor>> TYPE = TYPES.register("natural_soil", () -> () -> CODEC);
    private NaturalSoilProcessor() {}
    // The function carries no world reference. Skyweave answers only inside a bound village piece.
    private static volatile BiFunction<LevelReader,BlockPos,BlockState> regionalSoil;

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(NaturalSoilProcessor::bind);
    }

    @SuppressWarnings("unchecked")
    private static void bind(InterModProcessEvent event) {
        InterModComms.getMessages(SkyweaveCompat.ID, "skyweave:natural_soil_v1"::equals)
                .filter(message -> message.senderModId().equals("skyweave"))
                .forEach(message -> {
                    if (regionalSoil != null || !(message.messageSupplier().get() instanceof BiFunction<?,?,?> query))
                        throw new IllegalStateException("Expected one Skyweave village soil provider");
                    regionalSoil = (BiFunction<LevelReader,BlockPos,BlockState>) query;
                });
    }

    public static BlockState material(BlockState output, BlockState natural) {
        if (natural == null || !output.is(Blocks.GRASS_BLOCK) && !output.is(Blocks.DIRT)) return output;
        return natural.is(Blocks.MUD) || natural.is(Blocks.CLAY) || natural.is(Blocks.MOSS_BLOCK) || natural.is(Blocks.SCULK)
                ? natural : output;
    }

    @Override public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos reference,
            StructureTemplate.StructureBlockInfo raw, StructureTemplate.StructureBlockInfo current, StructurePlaceSettings settings) {
        if (current.nbt() != null
                || raw.pos().getY() != 0
                || !current.state().is(Blocks.GRASS_BLOCK) && !current.state().is(Blocks.DIRT)) return current;
        var query = regionalSoil;
        var natural = query == null ? null : query.apply(level, current.pos());
        if (natural == null && OptionalIntegrations.enabled(Feature.GROUND_SUPPORT))
            natural = GroundVillageTerrain.naturalSoil(level, current.pos());
        var state = material(current.state(), natural);
        return state == current.state() ? current : new StructureTemplate.StructureBlockInfo(current.pos(), state, current.nbt());
    }
    @Override protected StructureProcessorType<?> getType() { return TYPE.get(); }
}
