package design.inherent.skyweaveprison.client;

import design.inherent.skyweaveprison.*;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid=PrisonContent.ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class PrisonClient {
    @SubscribeEvent
    public static void shaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event) {
        if (PrisonContent.active()) NightCeiling.reload(event);
    }

    private static Set<BlockPos> awakened=Set.of();
    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Block event) {
        if(!PrisonContent.active())return;
        NodeAppearance.client=packet->{
            var old=awakened;awakened=packet.awakened();var mc=Minecraft.getInstance();
            if(mc.level!=null) {
                var changed=new java.util.HashSet<>(old);changed.addAll(awakened);
                changed.forEach(p->mc.levelRenderer.setBlocksDirty(p.getX(),p.getY(),p.getZ(),p.getX(),p.getY(),p.getZ()));
            }
        };
        event.register((state,level,pos,tint)->Minecraft.getInstance().level!=null&&Minecraft.getInstance().level.dimension().equals(PrisonContent.DIMENSION)
                &&pos!=null&&awakened.contains(pos)?0xffffff:0x85858f,PrisonContent.NODE.get());
    }
    static void reset() { awakened=Set.of(); }
}
