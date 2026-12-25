package design.inherent.skyweavecompat.terrain;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Use the actual saved generator codec. Mod presence alone does not turn an ordinary level into an island world. */
public final class RegionalWorld {
    public static final ResourceLocation ISLANDS = ResourceLocation.parse("skyweave:islands");

    private static final ResourceLocation ARCHIPELAGO = ResourceLocation.parse("sky_archipelago:sky_island");

    private RegionalWorld() {}

    /** DH's existing cache and shutdown policy applies to both saved generators, even when only one is installed. */
    public static boolean usesIslandLods(ServerLevel level) {
        return level.getChunkSource().getGenerator().getTypeNameForDataFixer()
                .filter(key -> ARCHIPELAGO.equals(key.location())
                        || (level.dimension().equals(Level.OVERWORLD) && ISLANDS.equals(key.location()))).isPresent();
    }

    /** The dimension type travels with the level even on clients without a generator. */
    public static boolean matches(Level level) {
        return level != null && level.dimension().equals(Level.OVERWORLD) && level.dimensionTypeRegistration().is(ISLANDS);
    }

    public static boolean owns(ServerLevel level) {
        return level.dimension().equals(Level.OVERWORLD) && level.getChunkSource().getGenerator()
                .getTypeNameForDataFixer().filter(key -> ISLANDS.equals(key.location())).isPresent();
    }
}
