/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.probe.PrisonLandingCosts;
import design.inherent.skyweaveprison.world.LandingSearch;
import design.inherent.skyweaveprison.world.MainIslands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Times exact original calls. All values and exceptions pass through unchanged. */
@Mixin(targets="design.inherent.skyweaveprison.IslandTravel$Contact",remap=false)
abstract class JourneyLandingWitness {
    @WrapOperation(method="inspect",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/chunk/LevelChunk;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"),require=1,allow=1)
    private int prison$height(LevelChunk chunk,Heightmap.Types type,int x,int z,Operation<Integer> original) {
        long began=System.nanoTime();
        try{return original.call(chunk,type,x,z);}
        finally{PrisonLandingCosts.record("height",began,x,z);}
    }
    @WrapOperation(method="inspect",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),require=1,allow=1)
    private BlockState prison$support(LevelChunk chunk,BlockPos at,Operation<BlockState> original) {
        long began=System.nanoTime();
        try{return original.call(chunk,at);}
        finally{PrisonLandingCosts.record("support",began,at.getX(),at.getZ());}
    }
    @WrapOperation(method="inspect",at=@At(value="INVOKE",target="Ldesign/inherent/skyweaveprison/PrisonServer;space(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;)Ldesign/inherent/skyweaveprison/world/LandingSearch$Reason;"),require=1,allow=1)
    private LandingSearch.Reason prison$space(ServerLevel level,ServerPlayer player,BlockPos at,Operation<LandingSearch.Reason> original) {
        long began=System.nanoTime();
        try{return original.call(level,player,at);}
        finally{PrisonLandingCosts.record("space",began,at.getX(),at.getZ());}
    }
    @WrapOperation(method="inspect",at=@At(value="INVOKE",target="Ldesign/inherent/skyweaveprison/PrisonServer;occupied(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;)Z"),require=1,allow=1)
    private boolean prison$occupied(ServerLevel level,ServerPlayer player,BlockPos at,Operation<Boolean> original) {
        long began=System.nanoTime();
        try{return original.call(level,player,at);}
        finally{PrisonLandingCosts.record("occupied",began,at.getX(),at.getZ());}
    }
    @WrapOperation(method="inspect",at=@At(value="INVOKE",target="Ldesign/inherent/skyweaveprison/world/MainIslands$Surface;belongs(Ldesign/inherent/skyweaveprison/world/MainIslands$Main;II)Z"),require=1,allow=1)
    private boolean prison$belongs(MainIslands.Surface surface,MainIslands.Main main,int x,int z,Operation<Boolean> original) {
        long began=System.nanoTime();
        try{return original.call(surface,main,x,z);}
        finally{PrisonLandingCosts.record("belongs",began,x,z);}
    }
}
