package design.inherent.skyweavecompat.probe.mixin.spatial;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.probe.PrisonLifecycleProbe;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value=ServerChunkCache.class,remap=false)
abstract class JourneyLifecycleTicketWitness {
    @WrapMethod(method="removeRegionTicket",require=1,allow=1)
    private void prison$release(TicketType<?> type,ChunkPos chunk,int radius,Object key,Operation<Void> original) {
        var row=PrisonLifecycleProbe.beginRelease(type.toString(),chunk.x,chunk.z,key);
        if(PrisonLifecycleProbe.releaseFault(type.toString()))
            throw new IllegalStateException("Owned Prison ticket-removal fault");
        original.call(type,chunk,radius,key);
        if(row!=null)row.addProperty("removed",true);
    }
}
