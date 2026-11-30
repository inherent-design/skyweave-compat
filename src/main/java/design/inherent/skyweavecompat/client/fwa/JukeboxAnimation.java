package design.inherent.skyweavecompat.client.fwa;

import design.inherent.skyweavecompat.client.ClientResourceRevision;
import design.inherent.skyweavecompat.mixin.client.fwa.JukeboxAnimationAccess;
import fr.madu59.fwa.FancyWorldAnimationsClient;
import fr.madu59.fwa.anims.JukeBoxAnimation;
import fr.madu59.fwa.config.SettingsManager;
import fr.madu59.fwa.rendering.AnimationRenderingContext;
import net.mehvahdjukaar.amendments.client.renderers.JukeboxTileRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.mehvahdjukaar.amendments.configs.ClientConfigs;

/** Native FWA insertion clock/curve; the actual registered Amendments disc renderer owns spin and geometry. */
public final class JukeboxAnimation extends JukeBoxAnimation {
    private final JukeboxTransitions.Source source;
    private BakedModel currentModel;
    private long modelRevision = Long.MIN_VALUE;
    private BakedModel boundedModel;
    private AABB modelBounds;
    private long boundsRevision = Long.MIN_VALUE;
    private AABB amendmentsBounds;
    private Vec3 boundsPivot;
    private boolean boundsSpinning;

    public JukeboxAnimation(BlockPos pos, double start, boolean wasOpen, boolean isOpen, BlockState before, BlockState after,
            JukeboxTransitions.Source source) {
        super(pos, start, wasOpen, isOpen, before, after);
        this.source = new JukeboxTransitions.Source(source.level(), source.tile(), source.stack().copy());
    }
    public boolean matches(JukeboxTransitions.Source other) {
        return other != null && source.level() == other.level() && source.tile() == other.tile()
                && ItemStack.isSameItemSameComponents(source.stack(), other.stack());
    }
    public boolean valid() { return matches(JukeboxTransitions.source(position)); }
    @Override public boolean isEnabled(BlockState state) { return valid() && SettingsManager.JUKEBOX_STATE.getValue(); }
    @Override public boolean hideOriginalBlockEntity() { return false; }

    public static boolean amendmentsRenders(JukeboxBlockEntity tile) {
        return (Object) Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(tile) instanceof JukeboxTileRenderer;
    }

    /** Translate the native eased displacement to the native Amendments resting plane; no second clock or sampled track. */
    public double lift(double now) {
        if (!valid() || isForRemoval() || isFinished(now) || !SettingsManager.MOD_TOGGLE.getValue() || !SettingsManager.JUKEBOX_STATE.getValue()) return 0;
        var access = (JukeboxAnimationAccess) (Object) this;
        double offset = .67f * (access.skyweave$deltaY(startTick + getAnimDuration()) - access.skyweave$deltaY(now));
        return Double.isFinite(offset) ? offset : 0;
    }

    @Override public AABB getBoundingBox() {
        // The superclass constructor queries this before the actual source is installed.
        if (source == null || !valid()) return super.getBoundingBox();
        if (amendmentsRenders(source.tile())) {
            var pivot = ClientConfigs.JUKEBOX_SPIN_PIVOT.get();
            boolean spinning = ClientConfigs.JUKEBOX_SPIN.get();
            if (amendmentsBounds == null || !pivot.equals(boundsPivot) || spinning != boundsSpinning) {
                amendmentsBounds = JukeboxRenderBounds.amendments(position, pivot, spinning);
                boundsPivot = pivot;
                boundsSpinning = spinning;
            }
            return amendmentsBounds;
        }
        if (Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(source.tile()) != null) return super.getBoundingBox();
        var model = currentModel();
        if (modelBounds == null || boundedModel != model || boundsRevision != modelRevision) {
            modelBounds = JukeboxRenderBounds.fallback(position, source.stack(), model);
            boundedModel = model;
            boundsRevision = modelRevision;
        }
        return modelBounds;
    }

    public static AABB boundsFor(JukeboxBlockEntity tile, AABB original) {
        if (FancyWorldAnimationsClient.animations.getAt(tile.getBlockPos()) instanceof JukeboxAnimation animation
                && animation.source.tile() == tile && animation.valid() && !animation.isForRemoval()
                && !animation.isFinished(FancyWorldAnimationsClient.getPartialTick())
                && SettingsManager.MOD_TOGGLE.getValue() && SettingsManager.JUKEBOX_STATE.getValue()) return animation.getBoundingBox();
        return original;
    }

    public static double liftFor(JukeboxBlockEntity tile) {
        if (FancyWorldAnimationsClient.animations.getAt(tile.getBlockPos()) instanceof JukeboxAnimation animation
                && animation.source.tile() == tile) return animation.lift(FancyWorldAnimationsClient.getPartialTick());
        return 0;
    }

    public BakedModel currentModel() {
        long revision = ClientResourceRevision.revision();
        if (currentModel == null || modelRevision != revision) {
            currentModel = Minecraft.getInstance().getItemRenderer().getModel(source.stack(), source.level(), null, position.hashCode());
            modelRevision = revision;
        }
        return currentModel;
    }

    @Override public void render(AnimationRenderingContext context) {
        // A foreign registered renderer keeps its ownership too. Native FWA is the fallback only when no BER is registered.
        if (valid() && Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(source.tile()) == null) super.render(context);
    }
}
