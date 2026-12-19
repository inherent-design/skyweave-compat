package design.inherent.skyweavecompat.client.fwa;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.client.ClientResourceRevision;
import fr.madu59.fwa.FancyWorldAnimationsClient;
import fr.madu59.fwa.anims.LayeredCauldronAnimation;
import fr.madu59.fwa.config.SettingsManager;
import fr.madu59.fwa.rendering.AnimationBlockData;
import fr.madu59.fwa.rendering.AnimationRenderer;
import fr.madu59.fwa.rendering.AnimationRenderingContext;
import fr.madu59.fwa.utils.Curves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;

/** Native FWA lifetime/curve with an admitted, data-resolved vessel and surface. */
public final class CauldronAnimation extends LayeredCauldronAnimation {
    private final CauldronTransitions.Change change;
    private final CauldronSnapshot frame;
    private final double fromHeight;
    private final double toHeight;
    private CauldronSurface presentedRippleSurface;
    private long presentedRippleFrame = Long.MIN_VALUE;

    public CauldronAnimation(BlockPos pos, double start, boolean wasOpen, boolean isOpen,
            BlockState before, BlockState after, CauldronTransitions.Change change, CauldronSnapshot current) {
        super(pos, animationStart(pos, start), wasOpen, isOpen, before, after);
        this.change = change;
        this.frame = current == null ? change.beforeFrame() : current;
        // FWA's empty visual baseline is 1/4 block; filled heights come from the actual provider.
        var ready = CauldronTransitions.current(pos);
        this.fromHeight = ready != null && ready.fromVisibleHeight() != null ? ready.fromVisibleHeight()
                : change.beforeFrame() == null ? .25 : change.beforeFrame().contentHeight();
        this.toHeight = current == null ? .25 : current.contentHeight();
    }

    private static double animationStart(BlockPos pos, double nativeStart) {
        var ready = CauldronTransitions.current(pos);
        return ready != null && ready.fromVisibleHeight() != null ? FancyWorldAnimationsClient.getPartialTick() : nativeStart;
    }

    double visibleHeight(double now) {
        return CauldronMotion.offset(fromHeight, toHeight, 0, Curves.ease(getProgress(now), getCurve()));
    }

    /** Only the admitted scheduled particle producer consumes this presentation height. */
    public static double particleHeight(net.minecraft.world.level.Level level, BlockPos pos, double nativeHeight) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.level != level || nativeHeight <= 0
                || !SettingsManager.MOD_TOGGLE.getValue() || !SettingsManager.CAULDRON_STATE.getValue()) return nativeHeight;
        var animation = FancyWorldAnimationsClient.animations.getAt(pos);
        if (!(animation instanceof CauldronAnimation owned) || !owned.valid() || owned.isForRemoval()) return nativeHeight;
        double height = owned.visibleHeight(FancyWorldAnimationsClient.getPartialTick());
        return Double.isFinite(height) ? height : nativeHeight;
    }

    // Animation's constructor dispatches here before this subclass's fields are assigned.
    // Resolved snapshots are supplied by the transition owner, never queried after tile removal.
    @Override public void updateModel() {}

    public boolean valid() {
        var mc = Minecraft.getInstance();
        return frame != null && mc.level == change.level() && CauldronSnapshot.loaded(mc.level, position)
                && frame.resourceRevision() == ClientResourceRevision.revision();
    }
    @Override public boolean isEnabled(BlockState state) { return valid() && SettingsManager.CAULDRON_STATE.getValue(); }
    private boolean presenting() {
        return valid() && SettingsManager.MOD_TOGGLE.getValue() && SettingsManager.CAULDRON_STATE.getValue();
    }
    @Override public BakedModel getStaticModel(BakedModel model) {
        return presenting() ? super.getStaticModel(model) : model;
    }
    @Override protected BakedModel createStaticModel(BakedModel model) {
        return AnimationRenderer.getInvisibleModel(model, newState);
    }
    @Override public boolean hideOriginalBlockEntity() { return presenting(); }
    public boolean matches(CauldronSnapshot current) { return valid() && frame.samePresentation(current); }

    CauldronSnapshot rippleSnapshot() { return frame; }
    CauldronSurface presentedRippleSurface() {
        return presentedRippleFrame == design.inherent.skyweavecompat.mixin.client.fwa.CauldronFrameAccess.skyweave$frameCount()
                ? presentedRippleSurface : null;
    }

    @Override public void render(AnimationRenderingContext context) {
        if (!presenting()) return;
        double offset = visibleHeight(context.getNowTick()) - frame.contentHeight();
        var poses = context.getPoseStack();
        int light = getLight();
        for (var layer : frame.layers()) {
            var data = new AnimationBlockData(frame.state(), position, light);
            data.setRenderTypes(ChunkRenderTypeSet.of(layer.renderType()));
            emit(poses, layer.vessel(), light, data);
            poses.pushPose();
            try {
                poses.translate(0, offset, 0);
                emit(poses, layer.surface(), light, data);
            } finally { poses.popPose(); }
        }
        if (!context.isShadow() && design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.SUBTLE_CAULDRON_PARTICLES)) {
            var camera = context.getCameraPos();
            presentedRippleSurface = CauldronSurface.from(frame).flatMap(surface -> surface.presented(poses.last().pose(),
                    camera.x, camera.y, camera.z, offset)).orElse(null);
            presentedRippleFrame = context.getFrameCount();
        }
    }

    private static void emit(PoseStack poses, java.util.List<CauldronSnapshot.Quad> quads, int light, AnimationBlockData data) {
        var pose = poses.last().copy();
        for (var quad : quads) {
            int color = quad.tint();
            float r = color == -1 ? 1 : ((color >>> 16) & 255) / 255f;
            float g = color == -1 ? 1 : ((color >>> 8) & 255) / 255f;
            float b = color == -1 ? 1 : (color & 255) / 255f;
            AnimationRenderer.renderQuad(pose, quad.nativeQuad(), 1, r, g, b, light, data);
        }
    }
}
