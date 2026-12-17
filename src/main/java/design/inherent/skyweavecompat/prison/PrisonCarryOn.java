package design.inherent.skyweavecompat.prison;

import design.inherent.skyweaveprison.PrisonHooks;
import net.minecraft.world.entity.player.Player;

/** Installed only after the optional provider's bounded metadata contract qualifies. */
public final class PrisonCarryOn {
    private PrisonCarryOn() {}
    public static void register() {
        PrisonHooks.protectedProviders.add("carryon");
        PrisonHooks.carriedAttachment=player->{
            try {
                var manager=Class.forName("tschipp.carryon.common.carry.CarryOnDataManager");
                var data=manager.getMethod("getCarryData",Player.class).invoke(null,player);
                return Boolean.TRUE.equals(data.getClass().getMethod("isCarrying").invoke(data))
                        ? "skyweave_prison.travel.attachment" : null;
            } catch(ReflectiveOperationException|LinkageError unavailable) {
                return "skyweave_prison.travel.carry_guard_unavailable";
            }
        };
    }
}
