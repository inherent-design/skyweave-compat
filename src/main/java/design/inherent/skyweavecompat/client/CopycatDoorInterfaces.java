package design.inherent.skyweavecompat.client;

import com.copycatsplus.copycats.foundation.copycat.ICopycatBlock;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.rendering.PlanarSurface;
import design.inherent.skyweavecompat.rendering.TransparencyProfile.Provider;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/** Immutable admission for the original caps of one closed, matching continuous door pair. */
public final class CopycatDoorInterfaces {
    public static final ModelProperty<Snapshot> PROPERTY = new ModelProperty<>();
    public record Snapshot(Direction side, BlockState material, long generation) {}
    private CopycatDoorInterfaces() {}

    /** ModelData may outlive a CT/open-state transition; the current draw state remains authoritative. */
    public static Snapshot forState(BlockState state, Snapshot pair) {
        if (state == null || pair == null || !state.hasProperty(DoorBlock.HALF)
                || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("copycats:copycat_sliding_door")) return null;
        var ct = state.getBlock().getStateDefinition().getProperty("ct");
        var visible = state.getBlock().getStateDefinition().getProperty("visible");
        if (ct == null || visible == null || !Boolean.TRUE.equals(state.getValue(ct))
                || !Boolean.TRUE.equals(state.getValue(visible)) || state.getValue(DoorBlock.OPEN)) return null;
        Direction side = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
        return pair.side() == side ? pair : null;
    }

    public static Snapshot capture(BlockAndTintGetter view, BlockPos pos, BlockState state, TransparencyProfiles.Snapshot profiles) {
        if (!OptionalIntegrations.enabled(Feature.COPYCATS_BACKFACES) || !state.hasProperty(DoorBlock.HALF)
                || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("copycats:copycat_sliding_door")) return null;
        var ct = state.getBlock().getStateDefinition().getProperty("ct");
        var visible = state.getBlock().getStateDefinition().getProperty("visible");
        if (ct == null || visible == null || !Boolean.TRUE.equals(state.getValue(ct))
                || !Boolean.TRUE.equals(state.getValue(visible)) || state.getValue(DoorBlock.OPEN)) return null;
        boolean lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
        Direction side = lower ? Direction.UP : Direction.DOWN;
        var neighbor = view.getBlockState(pos.relative(side));
        var otherHalf = lower ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER;
        // Exact paired state also binds facing, hinge, CT, visibility, power and open state.
        if (!state.setValue(DoorBlock.HALF, otherHalf).equals(neighbor)) return null;
        var material = ICopycatBlock.getMaterial(view, pos);
        if (material.getBlock() instanceof DoorBlock || !profiles.supports(Provider.MATERIAL, material)
                || !material.equals(ICopycatBlock.getMaterial(view, pos.relative(side)))) return null;
        return new Snapshot(side, material, profiles.generation());
    }

    public static List<GlassMesh.Face> removeCoveredCaps(List<GlassMesh.Face> faces, Snapshot pair, GlassSurfaceContacts contacts) {
        if (pair == null || contacts == null || contacts.generation() != pair.generation()) return faces;
        var output = new java.util.ArrayList<GlassMesh.Face>(faces.size());
        for (var face : faces) {
            boolean remove = false;
            if (face.supported() && face.owner().material() == pair.material() && face.quad().getDirection() == pair.side()) {
                var surface = GlassSurfaceContacts.polygon(face.quad());
                double boundary = pair.side() == Direction.UP ? 1 : 0;
                if (surface != null && surface.axis() == 1 && surface.points().stream()
                        .allMatch(p -> Math.abs(p.y() - boundary) <= PlanarSurface.TOLERANCE)) {
                    var opposite = contacts.faces().stream()
                            .filter(c -> c.owner().provider().equals("copycats") && c.owner().material() == pair.material()
                                    && c.owner().layer() == face.owner().layer() && surface.oppositePlane(c.surface()))
                            .map(GlassSurfaceContacts.Contact::surface).toList();
                    var parts = surface.partition(opposite);
                    // Retain native geometry on unavailable, partial or exhausted coverage.
                    remove = parts != null && !parts.isEmpty() && parts.stream().allMatch(PlanarSurface.Part::shared);
                }
            }
            if (!remove) output.add(face);
        }
        return output.size() == faces.size() ? faces : List.copyOf(output);
    }
}
