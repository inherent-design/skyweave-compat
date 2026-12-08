package design.inherent.skyweavecompat.client.input;

import design.inherent.skyweavecompat.recovery.GraveInventorySync;
import net.minecraft.client.Minecraft;
import org.anti_ad.mc.ipnext.event.LockedSlotKeeper;

/** Accepts only the current native snapshot; never changes lock or pickup preferences. */
public final class GraveInventoryClient {
    private GraveInventoryClient() {}

    public static void register() {
        GraveInventorySync.client = notice -> {
            var mc = Minecraft.getInstance();
            if (!mc.isSameThread()) throw new IllegalStateException("Grave restoration notice requires the client thread");
            var player = mc.player;
            if (player != null && player.getUUID().equals(notice.player())
                    && player.inventoryMenu.getStateId() == notice.stateId())
                LockedSlotKeeper.INSTANCE.init();
        };
    }
}
