package design.inherent.skyweavecompat.client.fwa;

import design.inherent.skyweavecompat.client.ClientResourceRevision;
import design.inherent.skyweavecompat.mixin.client.fwa.CauldronHeightAccess;
import design.inherent.skyweavecompat.mixin.client.fwa.CauldronModelAccess;
import java.util.ArrayList;
import java.util.List;
import net.mehvahdjukaar.amendments.common.block.ModCauldronBlock;
import net.mehvahdjukaar.amendments.common.tile.LiquidCauldronBlockTile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Resolved native presentation survives the source tile's removal without retaining the world. */
public record CauldronSnapshot(BlockState state, double contentHeight, long resourceRevision, List<Layer> layers) {
    public CauldronSnapshot { layers = List.copyOf(layers); }
    public record Quad(BakedQuad nativeQuad, int tint) {}
    public record Layer(RenderType renderType, List<Quad> vessel, List<Quad> surface) {
        public Layer { vessel = List.copyOf(vessel); surface = List.copyOf(surface); }
    }
    public enum Status { READY, WAITING_FOR_FLUID, UNSUPPORTED }
    public record Capture(Status status, CauldronSnapshot snapshot) {
        public Capture {
            if ((status == Status.READY) != (snapshot != null)) throw new IllegalArgumentException("Snapshot readiness mismatch");
        }
    }
    private static Capture unavailable(Status status) { return new Capture(status, null); }

    // ClientLevel.hasChunk returns true even when its cache has no actual chunk.
    static boolean loaded(ClientLevel level, BlockPos pos) {
        return level != null && level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
    }

    /** Same-state native packet notifications must not restart an unchanged owned animation. */
    public boolean samePresentation(CauldronSnapshot other) {
        if (other == null || state != other.state || contentHeight != other.contentHeight
                || resourceRevision != other.resourceRevision || layers.size() != other.layers.size()) return false;
        for (int i = 0; i < layers.size(); i++) {
            var a = layers.get(i); var b = other.layers.get(i);
            if (a.renderType != b.renderType || !sameQuads(a.vessel, b.vessel) || !sameQuads(a.surface, b.surface)) return false;
        }
        return true;
    }

    private static boolean sameQuads(List<Quad> a, List<Quad> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            var x = a.get(i); var y = b.get(i);
            if (x.tint != y.tint || x.nativeQuad.getSprite() != y.nativeQuad.getSprite()
                    || x.nativeQuad.getDirection() != y.nativeQuad.getDirection()
                    || x.nativeQuad.getTintIndex() != y.nativeQuad.getTintIndex()
                    || x.nativeQuad.isShade() != y.nativeQuad.isShade()
                    || !java.util.Arrays.equals(x.nativeQuad.getVertices(), y.nativeQuad.getVertices())) return false;
        }
        return true;
    }

    public static boolean supports(BlockState state) {
        var block = state.getBlock();
        String namespace = BuiltInRegistries.BLOCK.getKey(block).getNamespace();
        return block instanceof AbstractCauldronBlock && (namespace.equals("minecraft")
                || namespace.equals("amendments") && block instanceof ModCauldronBlock);
    }

    public static Capture capture(ClientLevel level, BlockPos pos, BlockState state) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.level != level || !loaded(level, pos)
                || level.getBlockState(pos) != state || !supports(state)) return unavailable(Status.UNSUPPORTED);
        var model = mc.getBlockRenderer().getBlockModel(state);
        if (!(model instanceof CauldronModelAccess semantic)
                || !(state.getBlock() instanceof CauldronHeightAccess height)) return unavailable(Status.UNSUPPORTED);
        var tile = level.getBlockEntity(pos);
        if (state.getBlock() instanceof net.mehvahdjukaar.amendments.common.block.LiquidCauldronBlock
                && (!(tile instanceof LiquidCauldronBlockTile liquid) || liquid.getSoftFluidTank().isEmpty()))
            return unavailable(Status.WAITING_FOR_FLUID);
        ModelData data = tile == null ? ModelData.EMPTY : tile.getModelData();
        data = model.getModelData(level, pos, state, data);
        double contentHeight = height.skyweave$contentHeight(state);
        if (!Double.isFinite(contentHeight)) return unavailable(Status.UNSUPPORTED);
        var layers = new ArrayList<Layer>();
        for (var renderType : model.getRenderTypes(state, RandomSource.create(state.getSeed(pos)), data)) {
            var vessel = new ArrayList<Quad>();
            var surface = new ArrayList<Quad>();
            for (int face = -1; face < Direction.values().length; face++) {
                Direction side = face < 0 ? null : Direction.values()[face];
                long seed = state.getSeed(pos);
                var resolved = model.getQuads(state, side, RandomSource.create(seed), data, renderType);
                var prefix = semantic.skyweave$translucent() && renderType == RenderType.translucent()
                        ? List.<BakedQuad>of() : semantic.skyweave$vessel().getQuads(state, side, RandomSource.create(seed));
                var parts = CauldronParts.split(resolved, prefix);
                if (parts.isEmpty()) return unavailable(Status.UNSUPPORTED);
                for (var quad : parts.get().vessel()) vessel.add(new Quad(quad, tint(mc, level, pos, state, quad)));
                for (var quad : parts.get().surface()) surface.add(new Quad(quad, tint(mc, level, pos, state, quad)));
            }
            layers.add(new Layer(renderType, vessel, surface));
        }
        if (layers.isEmpty()) return unavailable(Status.UNSUPPORTED);
        return new Capture(Status.READY, new CauldronSnapshot(state, contentHeight, ClientResourceRevision.revision(), layers));
    }

    private static int tint(Minecraft mc, ClientLevel level, BlockPos pos, BlockState state, BakedQuad quad) {
        return quad.isTinted() ? mc.getBlockColors().getColor(state, level, pos, quad.getTintIndex()) : -1;
    }
}
