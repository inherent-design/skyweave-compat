/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.probe.PrisonLandingCosts;
import design.inherent.skyweaveprison.world.LandingSearch;
import java.util.function.BiPredicate;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Passive decomposition of the real safety check; never supplies a decision. */
@Mixin(targets="design.inherent.skyweaveprison.PrisonServer",remap=false)
abstract class JourneySpaceWitness {
    @WrapMethod(method="space",require=1,allow=1)
    private static LandingSearch.Reason prison$sample(ServerLevel level,ServerPlayer player,BlockPos feet,
                                                       Operation<LandingSearch.Reason> original) {
        try(var scope=PrisonLandingCosts.scope(level,feet)) { return original.call(level,player,feet); }
    }
    @WrapOperation(method="space",at=@At(value="INVOKE",target="Ljava/util/function/BiPredicate;test(Ljava/lang/Object;Ljava/lang/Object;)Z"),require=1,allow=1)
    private static boolean prison$fixed(BiPredicate<?,?> predicate,Object level,Object at,Operation<Boolean> original) {
        long began=System.nanoTime();
        try{return original.call(predicate,level,at);}
        finally{var pos=(BlockPos)at;PrisonLandingCosts.record("fixedTerrain",began,pos.getX(),pos.getZ());}
    }
    @WrapOperation(method="space",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/state/BlockState;isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"),require=1,allow=1)
    private static boolean prison$sturdy(BlockState state,BlockGetter level,BlockPos at,Direction side,Operation<Boolean> original) {
        long began=System.nanoTime();
        try{return original.call(state,level,at,side);}
        finally{PrisonLandingCosts.record("supportShape",began,at.getX(),at.getZ());}
    }
    @WrapOperation(method="space",at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"),require=1,allow=1)
    private static boolean prison$collision(ServerLevel level,Entity entity,AABB box,Operation<Boolean> original) {
        var at=BlockPos.containing((box.minX+box.maxX)/2,box.minY,(box.minZ+box.maxZ)/2);
        PrisonLandingCosts.neighbors(level,at);
        long began=System.nanoTime();
        try{return original.call(level,entity,box);}
        finally{PrisonLandingCosts.record("noCollision",began,at.getX(),at.getZ());}
    }
}
