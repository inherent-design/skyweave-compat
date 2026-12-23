package design.inherent.skyweavecompat.probe.mixin.spatial;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.probe.PrisonLifecycleProbe;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value=ServerPlayer.class,remap=false)
abstract class JourneyLifecycleMoveWitness {
    @WrapMethod(method="changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;",require=1,allow=1)
    private Entity prison$afterMove(DimensionTransition transition,Operation<Entity> original) {
        var result=original.call(transition);
        if(result==(Object)this && result instanceof ServerPlayer player && PrisonLifecycleProbe.movementFault(player))
            throw new IllegalStateException("Owned native callback fault after confirmed movement");
        return result;
    }
}
