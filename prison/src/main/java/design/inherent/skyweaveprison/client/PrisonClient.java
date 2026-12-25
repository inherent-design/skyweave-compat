package design.inherent.skyweaveprison.client;

import design.inherent.skyweaveprison.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=PrisonContent.ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class PrisonClient {
    @SubscribeEvent
    public static void shaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event) {
        if (PrisonContent.active()) NightCeiling.reload(event);
    }

}
