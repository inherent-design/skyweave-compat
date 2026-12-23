package design.inherent.skyweavecompat.prison;

import design.inherent.skyweaveprison.PrisonHooks;
import design.inherent.skyweavecompat.terrain.GeologicalGenerator;
import design.inherent.skyweavecompat.terrain.GenerationGuard;
import design.inherent.skyweavecompat.terrain.AcceptedPlans;

import design.inherent.skyweavecompat.terrain.ProfiledTerrain;
import design.inherent.skyweavecompat.terrain.InteriorField;
import design.inherent.skyweavecompat.terrain.TerrainStage;
import org.sathrek.sky_archipelago.config.SkyIslandSettings;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.ColumnData;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandDescriptor;
import design.inherent.skyweaveprison.world.MainIslands;
import java.util.function.Consumer;
import org.sathrek.sky_archipelago.worldgen.generator.core.SkyIslandChunkGenerator;
import org.sathrek.sky_archipelago.worldgen.generator.field.internal.IslandSearchReach;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandFamily;

/** Reuse the verified generation authority; raw native codecs omit Compat's geological policies. */
public final class PrisonTerrainProfiles {
    private PrisonTerrainProfiles() {}
    private static <T> T preview(java.util.function.Supplier<T> work){return work.get();}

    private static boolean owns(MainIslands.Main main,IslandDescriptor island) {
        return island != null && island.family()==IslandFamily.ANCHOR_PLATEAU
                && island.seed()==main.key().seed() && island.centerX()==main.x() && island.centerZ()==main.z();
    }

    // Rank the initial ticket without constructing a completed snapshot and its
    // watersheds. Later cuts, overlays and player edits can invalidate this hint.
    static boolean opening(InteriorField field,SkyIslandSettings settings,MainIslands.Main main,
                           int x,int z,Consumer<MainIslands.PreviewStep> entered) {
        return preview(() -> {
            entered.accept(MainIslands.PreviewStep.EXTERIOR);
            return dryExterior(main,field.skyweave$planningColumn(x,z,settings,TerrainStage.EXTERIOR));
        });
    }

    static boolean dryExterior(MainIslands.Main main,ColumnData exterior) {
        if (!owns(main,exterior.dominantDescriptor()) || exterior.segments().isEmpty()) return false;
        var column=exterior.profile();
        if (!column.exists() || column.topY()<main.minY() || column.topY()>main.maxY()) return false;
        var ocean=exterior.waterArchetype();
        if (ocean.water() && ocean.fluidSurfaceY()>column.topY()) return false;
        var river=exterior.river();
        return !river.wet() || river.fluidSurfaceY()<=column.topY();
    }

    public static void register() {
        PrisonHooks.islandSettings = level -> {
            if (!(level.getChunkSource().getGenerator() instanceof SkyIslandChunkGenerator generator)) return "";
            var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,level.registryAccess());
            var settings = org.sathrek.sky_archipelago.config.SkyIslandGeneratorSettings.fromRuntimeSettings(generator.resolvedSkyIslandSettings());
            var json = org.sathrek.sky_archipelago.config.SkyIslandGeneratorSettings.CODEC.encodeStart(ops,settings).getOrThrow();
            return design.inherent.skyweaveprison.state.GenerationFingerprint.of(level.getSeed(),json);
        };
        PrisonHooks.mainIslands = level -> {
            var chunks = level.getChunkSource();
            if (!(chunks.getGenerator() instanceof SkyIslandChunkGenerator generator)) return null;
            var owner = (GeologicalGenerator)(Object)generator;
            var field = owner.skyweave$field(chunks.randomState());
            var plans = (AcceptedPlans)(Object)field;
            var settings = generator.resolvedSkyIslandSettings();
            var profile = ((ProfiledTerrain)(Object)field).skyweave$profile();
            if (owner.skyweave$isEnabled() != (profile != null))
                throw new IllegalStateException("Inconsistent Archipelago terrain profile");
            int spacing = plans.skyweave$spacing(settings);
            int halo = profile == null ? IslandSearchReach.cellRadius(spacing, settings) : profile.lookupCells();
            return new MainIslands(spacing,halo,(cx,cz) -> {
                MainIslands.Main main = null;
                for (var plan : plans.skyweave$plans(cx,cz,settings)) {
                    var island = plan.descriptor();
                    if (island.family() != IslandFamily.ANCHOR_PLATEAU) continue;
                    if (main != null) throw new IllegalStateException("Duplicate cluster anchor");
                    var b = plan.bounds();
                    main = new MainIslands.Main(new MainIslands.Key(cx,cz,island.seed()),
                            island.centerX(),island.centerY(),island.centerZ(),
                            b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ());
                }
                return main;
            }, new MainIslands.Surface() {
                @Override public boolean belongs(MainIslands.Main main,int x,int z) {
                    return owns(main,field.sampleDominantIslandDescriptor(x,z,settings));
                }

                @Override public boolean previewsOpening(MainIslands.Main main,int x,int z,
                                                         Consumer<MainIslands.PreviewStep> entered) {
                    if (profile == null) return previewsDry(main,x,z,entered);
                    return opening((InteriorField)(Object)field,settings,main,x,z,entered);
                }

                @Override public boolean previewsDry(MainIslands.Main main,int x,int z) {
                    return previewsDry(main,x,z,ignored->{});
                }

                @Override public boolean previewsDry(MainIslands.Main main,int x,int z,
                                                     Consumer<MainIslands.PreviewStep> entered) {
                    if (profile == null) return dry(main,x,z,entered);
                    return dry(main,x,z,entered);
                }

                private boolean dry(MainIslands.Main main,int x,int z,Consumer<MainIslands.PreviewStep> entered) {
                    // Same metadata sources as spawn planning. Never request a
                    // chunk here. Only the native world can approve a landing.
                    entered.accept(MainIslands.PreviewStep.OWNER);
                    if (!belongs(main,x,z)) return false;
                    entered.accept(MainIslands.PreviewStep.COLUMN);
                    var column=field.sampleColumnProfile(x,z,settings);
                    if (!column.exists() || column.topY()<main.minY() || column.topY()>main.maxY()) return false;
                    entered.accept(MainIslands.PreviewStep.OCEAN);
                    var ocean=field.sampleWaterArchetypeColumnProfile(x,z,settings);
                    if (ocean.water() && ocean.fluidSurfaceY()>column.topY()) return false;
                    entered.accept(MainIslands.PreviewStep.RIVER);
                    var river=field.sampleHydrologyColumn(x,z,settings);
                    return !river.wet() || river.fluidSurfaceY()<=column.topY();
                }
            });
        };
        PrisonHooks.additionalProfile=level->level.getChunkSource().getGenerator() instanceof GeologicalGenerator generator&&generator.skyweave$isEnabled()
                ? GenerationGuard.fingerprint(level) : "";
    }
}
