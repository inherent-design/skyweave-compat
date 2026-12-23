package design.inherent.skyweaveprison.client;

import design.inherent.skyweaveprison.PrisonContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid=PrisonContent.ID,value=Dist.CLIENT)
public final class PrisonConnection {
    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) { PrisonClient.reset(); NightCeiling.disconnect(); }
}
