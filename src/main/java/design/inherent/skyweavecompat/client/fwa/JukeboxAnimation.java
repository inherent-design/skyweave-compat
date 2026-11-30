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

/** Native FWA insertion clock/curve; the actual registered Amendments disc renderer owns spin and geometry. */
public final class JukeboxAnimation extends JukeBoxAnimation {
    private final JukeboxTransitions.Source source;
    private BakedModel currentModel;
    private long modelRevision = Long.MIN_VALUE;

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
