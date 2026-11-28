/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.interaction.SkyboundUseServer;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class SkyboundUsePacketScopeMixin implements SkyboundUseServer.Owner {
    @Shadow public ServerPlayer player;
    @Unique private SkyboundUseServer.State skyweave$sharedUse;
    @Override public SkyboundUseServer.State skyweave$sharedUse(){
        if(skyweave$sharedUse==null)skyweave$sharedUse=new SkyboundUseServer.State((ServerGamePacketListenerImpl)(Object)this);
        return skyweave$sharedUse;
    }
    @Override public SkyboundUseServer.State skyweave$existingSharedUse(){return skyweave$sharedUse;}
    @WrapMethod(method="handleUseItemOn")
    private void skyweave$block(ServerboundUseItemOnPacket packet,Operation<Void> original){
        if(skyweave$sharedUse==null || !player.server.isSameThread()){original.call(packet);return;}
        var scope=SkyboundUseServer.enter(player);boolean completed=false;
        try{original.call(packet);completed=true;}finally{SkyboundUseServer.leave(scope,completed);}
    }
    @WrapMethod(method="handleUseItem")
    private void skyweave$item(ServerboundUseItemPacket packet,Operation<Void> original){
        if(skyweave$sharedUse==null || !player.server.isSameThread()){original.call(packet);return;}
        var scope=SkyboundUseServer.enter(player);boolean completed=false;
        try{original.call(packet);completed=true;}finally{SkyboundUseServer.leave(scope,completed);}
    }
    @WrapMethod(method="handleInteract")
    private void skyweave$entity(ServerboundInteractPacket packet,Operation<Void> original){
        if(skyweave$sharedUse==null || !player.server.isSameThread()){original.call(packet);return;}
        var scope=SkyboundUseServer.enter(player);boolean completed=false;
        try{original.call(packet);completed=true;}finally{SkyboundUseServer.leave(scope,completed);}
    }
}
