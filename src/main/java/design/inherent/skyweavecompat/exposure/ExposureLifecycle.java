package design.inherent.skyweavecompat.exposure;

import design.inherent.skyweavecompat.mixin.exposure.ExposureRepositoryAccessor;
import design.inherent.skyweavecompat.mixin.exposure.ExposureServerAccessor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Release only the stopped owner's static roots, after the native stop/save path. */
public final class ExposureLifecycle {
    private ExposureLifecycle() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ExposureLifecycle::stopped);
    }

    private static void stopped(ServerStoppedEvent event) {
        var repository = ExposureServerAccessor.skyweave$repository();
        if (repository == null
                || ((ExposureRepositoryAccessor)(Object)repository).skyweave$server() != event.getServer()) return;
        // No save, deletion, synthetic repository, or pending-upload cancellation here.
        // A delayed stop from an older server must not clear a newer session's roots.
        ExposureServerAccessor.skyweave$repository(null);
        ExposureServerAccessor.skyweave$frameHistory(null);
    }
}
