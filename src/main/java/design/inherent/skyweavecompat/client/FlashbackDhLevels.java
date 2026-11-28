package design.inherent.skyweavecompat.client;

import com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper_neoforge;
import com.seibel.distanthorizons.core.api.internal.ServerApi;
import com.seibel.distanthorizons.core.api.internal.SharedApi;
import com.seibel.distanthorizons.core.world.DhClientServerWorld;
import net.minecraft.server.level.ServerLevel;

/** Replays publish replacement levels outside NeoForge's ordinary level events. */
public final class FlashbackDhLevels {
    private FlashbackDhLevels() {}

    public static void published(ServerLevel level) {
        if (!replayLevel(level) || level.getServer().getLevel(level.dimension()) != level) return;
        if (!(SharedApi.getAbstractDhWorld() instanceof DhClientServerWorld world)) return;
        var wrapper = ServerLevelWrapper_neoforge.getWrapper(level);
        if (world.getLevel(wrapper) == null) ServerApi.INSTANCE.serverLevelLoadEvent(wrapper);
    }

    public static void retiring(ServerLevel level) {
        if (!replayLevel(level)) return;
        if (!(SharedApi.getAbstractDhWorld() instanceof DhClientServerWorld world)) return;
        var wrapper = ServerLevelWrapper_neoforge.getWrapper(level);
        if (world.getLevel(wrapper) != null) ServerApi.INSTANCE.serverLevelUnloadEvent(wrapper);
    }

    private static boolean replayLevel(ServerLevel level) {
        return level != null && level.getServer().getClass().getName()
                .equals("com.moulberry.flashback.playback.ReplayServer");
    }
}
