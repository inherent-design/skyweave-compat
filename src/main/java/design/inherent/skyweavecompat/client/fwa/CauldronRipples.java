/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import design.inherent.skyweavecompat.client.ClientResourceRevision;
import fr.madu59.fwa.FancyWorldAnimationsClient;
import fr.madu59.fwa.config.SettingsManager;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Binds only a native cauldron-drip-created ripple; no particle/world registry or new effect clock. */
public final class CauldronRipples {
    private CauldronRipples() {}
    public static final class Source {
        private final ClientLevel level;
        private final BlockPos pos;
        private final CauldronSnapshot frame;
        private String retiredReason;
        public Source(ClientLevel level, BlockPos pos, CauldronSnapshot frame) {
            this.level = level; this.pos = pos; this.frame = frame;
        }
        public ClientLevel level() { return level; }
        public BlockPos pos() { return pos; }
        public CauldronSnapshot frame() { return frame; }
        public String retiredReason() { return retiredReason; }
        CauldronSurface retire(String reason) { if (retiredReason == null) retiredReason = reason; return null; }
    }
    public interface Access {
        Source skyweave$rippleSource();
        void skyweave$rippleSource(Source source);
    }
    private static final ThreadLocal<Source> PRODUCER = new ThreadLocal<>();

    public static void spawn(ClientLevel level, BlockPos pos, BlockState state, Runnable original) {
        Source source = null;
        var mc = Minecraft.getInstance();
        if (mc.isSameThread() && mc.level == level && CauldronSnapshot.supports(state)) {
            var capture = CauldronSnapshot.capture(level, pos, state);
            if (capture.status() == CauldronSnapshot.Status.READY && CauldronSurface.from(capture.snapshot()).isPresent())
                source = new Source(level, pos.immutable(), capture.snapshot());
        }
        within(source, original);
    }

    static Source producer() { return PRODUCER.get(); }
    static void within(Source source, Runnable original) {
        var previous = PRODUCER.get();
        if (source == null) PRODUCER.remove(); else PRODUCER.set(source);
        try { original.run(); }
        finally { if (previous == null) PRODUCER.remove(); else PRODUCER.set(previous); }
    }

    public static void bind(Particle particle, ClientLevel level) {
        var source = PRODUCER.get();
        if (source != null && source.level() == level && particle instanceof Access access) access.skyweave$rippleSource(source);
    }

    public static CauldronSurface surface(Source source) {
        if (source == null || source.retiredReason() != null) return null;
        var mc = Minecraft.getInstance();
        var level = source.level(); var pos = source.pos();
        if (!mc.isSameThread()) return null;
        if (mc.level != level) return source.retire("level_changed");
        if (!CauldronSnapshot.loaded(level, pos)) return source.retire("chunk_unloaded");
        if (source.frame().resourceRevision() != ClientResourceRevision.revision()) return source.retire("resources_changed");
        if (level.getBlockState(pos).getBlock() != source.frame().state().getBlock()) return source.retire("block_changed");
        if (SettingsManager.MOD_TOGGLE.getValue() && SettingsManager.CAULDRON_STATE.getValue()
                && FancyWorldAnimationsClient.animations.getAt(pos) instanceof CauldronAnimation owned
                && owned.valid() && !owned.isForRemoval()) {
            return sameSurfaceMaterial(source.frame(), owned.rippleSnapshot())
                    ? owned.presentedRippleSurface() : source.retire("surface_material_changed");
        }
        var current = CauldronSnapshot.capture(level, pos, level.getBlockState(pos));
        if (current.status() != CauldronSnapshot.Status.READY) return source.retire("surface_unavailable");
        if (!sameSurfaceMaterial(source.frame(), current.snapshot())) return source.retire("surface_material_changed");
        return CauldronSurface.from(current.snapshot()).map(s -> s.translated(pos.getX(), pos.getY(), pos.getZ())).orElse(null);
    }

    private record Material(RenderType layer, TextureAtlasSprite sprite, int tint, int tintIndex) {}
    private static Set<Material> materials(CauldronSnapshot frame) {
        var result = new HashSet<Material>();
        for (var layer : frame.layers()) for (var quad : layer.surface())
            result.add(new Material(layer.renderType(), quad.nativeQuad().getSprite(), quad.tint(), quad.nativeQuad().getTintIndex()));
        return result;
    }
    static boolean sameSurfaceMaterial(CauldronSnapshot before, CauldronSnapshot after) {
        return before.state().getBlock() == after.state().getBlock()
                && before.resourceRevision() == after.resourceRevision() && !materials(before).isEmpty()
                && materials(before).equals(materials(after));
    }
}
