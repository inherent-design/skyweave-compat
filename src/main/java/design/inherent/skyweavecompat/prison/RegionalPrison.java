/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.prison;

import design.inherent.skyweavecompat.terrain.IslandAccess;
import design.inherent.skyweavecompat.terrain.RegionalWorld;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonHooks;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import design.inherent.skyweaveprison.world.MainIslands;
import design.inherent.skyweaveprison.world.MainIslands.Main;
import design.inherent.skyweaveprison.world.VisitSweep;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** The level thread selects the saved generator. Workers retain only the immutable survey. */
public final class RegionalPrison implements MainIslands.Regional, MainIslands.Surface {
    private final IslandAccess access;
    private final java.util.Set<PrisonPreview> previews = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private boolean unloaded;

    public RegionalPrison(IslandAccess access) {
        this.access = access;
    }

    synchronized PrisonPreview preview(SpatialPrisonGenerator generator, IslandAccess current) {
        if (unloaded || !access.sameProvider(current)) throw new IllegalStateException("Prison island survey expired");
        var preview = new PrisonPreview(generator, access);
        previews.add(preview);
        return preview;
    }

    private synchronized void unload() {
        unloaded = true;
        previews.forEach(PrisonPreview::close);
        previews.clear();
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(PrisonContent.DIMENSION)
                    && level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator generator
                    && generator.islands() != null && generator.islands().source() instanceof RegionalPrison regional)
                regional.unload();
        });
        var previous = PrisonHooks.mainIslands;
        var settings = PrisonHooks.islandSettings;
        PrisonHooks.mainIslands = level -> {
            if (!RegionalWorld.owns(level)) return previous.apply(level);
            var survey = new RegionalPrison(IslandAccess.open(level));
            return new MainIslands(2048, 0, survey, survey);
        };
        PrisonHooks.islandSettings = level -> RegionalWorld.owns(level)
                ? "skyweave:island_survey_v4/court-2" : settings.apply(level);
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static Main anchor(IslandAccess.Main main) {
        var p = main.center();
        var b = main.bounds();
        String destination = encode(main.source()) + "/" + encode(main.profile()) + "/" + main.id().key();
        var key = new MainIslands.Key(p.getX(), p.getZ(), main.id().cluster(), destination);
        return new Main(key, p.getX(), p.getY(), p.getZ(), b.minX(), b.minY(), b.minZ(),
                b.maxX(), b.maxY(), b.maxZ(), main, main.origin().equals("JUNCTION"), main.origin(), main.group());
    }

    @Override public List<Main> mains(int minX, int minZ, int maxX, int maxZ) {
        return access.mains(minX, minZ, maxX, maxZ, 256).stream().map(RegionalPrison::anchor).toList();
    }

    @Override public boolean current(Main main) {
        return main.witness() instanceof IslandAccess.Main bound && access.owns(bound) && anchor(bound).equals(main);
    }

    @Override public boolean visited(Main main, VisitSweep sweep) {
        if (!main.exitEligible() || !current(main)) return false;
        var bound = (IslandAccess.Main) main.witness();
        var at = sweep.to();
        var pos = BlockPos.containing(at.x(), at.y(), at.z());
        // The sweep may cross an island while the player flies above the
        // world or falls below it. Only an in-world endpoint can earn a visit.
        if (!access.containsHeight(pos.getY())) return false;
        // A crossing of projected bounds alone cannot award a stacked peer's visit.
        var nearest = access.column(pos).stream().filter(layer -> layer.run().min() <= pos.getY())
                .max(java.util.Comparator.comparingInt(layer -> layer.run().end())).orElse(null);
        if (nearest == null) return false;
        var run = nearest.run();
        return !run.fringe() && run.id().cluster() == bound.id().cluster()
                && run.id().member() == bound.id().member() && pos.getY() <= run.end() + sweep.policy().above();
    }

    @Override public OptionalInt feet(Main main, int x, int z) {
        if (!main.exitEligible() || !current(main)) return OptionalInt.empty();
        var bound = (IslandAccess.Main) main.witness();
        return access.floors(x, z).stream().filter(floor -> floor.on(bound))
                .mapToInt(IslandAccess.Floor::feetY).max();
    }

    @Override public boolean belongs(Main main, int x, int z) {
        return feet(main, x, z).isPresent();
    }

    @Override public boolean previewsDry(Main main, int x, int z) {
        return belongs(main, x, z);
    }
}
