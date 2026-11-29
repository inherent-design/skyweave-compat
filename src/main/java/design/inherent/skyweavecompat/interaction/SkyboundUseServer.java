/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.interaction;

import com.yyon.grapplinghook.content.item.GrapplehookItem;
import com.yyon.grapplinghook.content.item.type.IGlobalKeyObserver;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Observes ordinary server interactions once, then dispatches at most one native hook action. */
public final class SkyboundUseServer {
    private SkyboundUseServer() {}
    public interface Owner {
        State skyweave$sharedUse();
        State skyweave$existingSharedUse();
    }
    public static void register(IEventBus bus){
        bus.addListener((RegisterPayloadHandlersEvent event)->event.registrar("skybound-use-1").optional()
                .playToServer(SkyboundUsePacket.TYPE,SkyboundUsePacket.CODEC,(packet,context)->{
                    if(context.player() instanceof ServerPlayer player)receive(player,packet);
                }));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,(PlayerInteractEvent.RightClickBlock event)->{if(event.isCanceled())denied(event.getEntity());});
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,(PlayerInteractEvent.RightClickItem event)->{if(event.isCanceled())denied(event.getEntity());});
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,(PlayerInteractEvent.EntityInteract event)->{if(event.isCanceled())denied(event.getEntity());});
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,(PlayerInteractEvent.EntityInteractSpecific event)->{if(event.isCanceled())denied(event.getEntity());});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event)->retire(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event)->retire(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event)->retire(event.getEntity()));
    }
    private static void receive(ServerPlayer player,SkyboundUsePacket packet){
        if(!packet.valid())return;
        if(!player.server.isSameThread())throw new IllegalStateException("Skybound Use payload must run on its server owner");
        var state=((Owner)player.connection).skyweave$sharedUse();state.reconcile();
        if(packet.kind()==SkyboundUsePacket.BEGIN)state.begin(packet);
        else if(packet.kind()==SkyboundUsePacket.COMPLETE)state.complete(packet);
        else state.release(packet.token());
    }
    private static State existing(net.minecraft.world.entity.Entity entity){
        return entity instanceof ServerPlayer player && player.connection instanceof Owner owner?owner.skyweave$existingSharedUse():null;
    }
    /** Read-only scope for a native ordinary interaction inside this exact admitted hook press. */
    public static boolean ownsAttempt(net.minecraft.world.entity.player.Player player) {
        var state = existing(player); if (state == null) return false;
        var attempt = state.attempt;
        return attempt != null && state.scope != null && state.scope.attempt == attempt
                && player == state.listener.player && player == attempt.player && player.level() == attempt.level
                && player.getItemInHand(attempt.hand) == attempt.source && State.live(state.listener.player);
    }
    private static void retire(net.minecraft.world.entity.Entity entity){var state=existing(entity);if(state!=null)state.retire();}
    private static void denied(net.minecraft.world.entity.Entity entity){var state=existing(entity);if(state!=null)state.observe(SharedUseAdmission.Outcome.DENIED);}
    public static void result(ServerPlayer player,InteractionResult result){
        var state=existing(player);if(state!=null)state.observe(result==InteractionResult.PASS?SharedUseAdmission.Outcome.PASS:
                result.consumesAction()?SharedUseAdmission.Outcome.CONSUMED:SharedUseAdmission.Outcome.DENIED);
    }
    public static Scope enter(ServerPlayer player){
        var state=existing(player);if(state==null)return null;state.reconcile();
        if(state.attempt==null)return null;
        var scope=new Scope(state,state.attempt,state.scope);state.scope=scope;return scope;
    }
    public static void leave(Scope scope,boolean completed){
        if(scope==null)return;var state=scope.owner;
        if(state.scope==scope)state.scope=scope.previous;
        if(state.attempt==scope.attempt && (!completed || !scope.observed))state.admission.observe(SharedUseAdmission.Outcome.DENIED);
    }
    public static final class Scope {
        final State owner;final Attempt attempt;final Scope previous;boolean observed;
        Scope(State owner,Attempt attempt,Scope previous){this.owner=owner;this.attempt=attempt;this.previous=previous;}
    }
    private record Attempt(long token,ServerPlayer player,net.minecraft.server.level.ServerLevel level,InteractionHand hand,ItemStack source){}
    private record Binding(long token,ServerPlayer player,net.minecraft.server.level.ServerLevel level,InteractionHand hand,ItemStack source,IGlobalKeyObserver.Keys action){}
    public static final class State {
        private final ServerGamePacketListenerImpl listener;
        private final SharedUseAdmission admission=new SharedUseAdmission();
        private Attempt attempt;
        private Binding binding;
        private Scope scope;
        public State(ServerGamePacketListenerImpl listener){this.listener=listener;}
        private void reconcile(){
            var player=listener.player;
            if(attempt!=null && (attempt.player!=player || attempt.level!=player.serverLevel() || !live(player)))retire();
            if(binding!=null && (binding.player!=player || binding.level!=player.serverLevel() || !live(player)))binding=null;
        }
        private static boolean live(ServerPlayer player){return player.isAlive() && !player.isRemoved() && player.connection.getConnection().isConnected();}
        private void begin(SkyboundUsePacket packet){
            if(!admission.begin(packet.token()))return;
            attempt=null;
            var player=listener.player;
            if(!live(player) || player.isSpectator() || player.containerMenu!=player.inventoryMenu){admission.retire();return;}
            var hand=packet.hand()==0?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND;var stack=player.getItemInHand(hand);
            if(!(stack.getItem() instanceof GrapplehookItem item) || player.getCooldowns().isOnCooldown(item) && !item.hasHookEntity(player)){admission.retire();return;}
            attempt=new Attempt(packet.token(),player,player.serverLevel(),hand,stack);
        }
        private void observe(SharedUseAdmission.Outcome outcome){
            if(scope==null || scope.attempt!=attempt)return;scope.observed=true;admission.observe(outcome);
        }
        private void complete(SkyboundUsePacket packet){
            var request=attempt;if(request==null || request.token!=packet.token())return;
            attempt=null;boolean admitted=admission.complete(packet.token());
            if(!admitted || packet.action()==SkyboundUsePacket.NONE)return;
            var player=listener.player;
            if(player!=request.player || player.serverLevel()!=request.level || !live(player) || player.isSpectator() || player.containerMenu!=player.inventoryMenu)return;
            var stack=player.getItemInHand(request.hand);
            if(stack!=request.source || !(stack.getItem() instanceof GrapplehookItem item))return;
            var action=switch(packet.action()){
                case 1->IGlobalKeyObserver.Keys.THROW_OFF_HAND;
                case 2->IGlobalKeyObserver.Keys.THROW_MAIN_HAND;
                case 3->IGlobalKeyObserver.Keys.THROW_BOTH_HOOKS;
                default->throw new IllegalStateException("Invalid admitted hook action");
            };
            if(player.getCooldowns().isOnCooldown(item) && !retractsExisting(item,stack,player,action))return;
            binding=new Binding(request.token,player,request.level,request.hand,stack.copy(),action);
            boolean completed=false;
            try{item.onCustomKeyDown(stack,player,action,request.hand==InteractionHand.MAIN_HAND);completed=true;}
            finally{if(!completed)binding=null;}
        }
        private void release(long token){
            var source=binding;if(source==null || source.token!=token)return;binding=null;
            var player=listener.player;
            if(player==source.player && player.serverLevel()==source.level && live(player))
                ((IGlobalKeyObserver)source.source.getItem()).onCustomKeyUp(source.source,player,source.action,source.hand==InteractionHand.MAIN_HAND);
        }
        public void retire(){attempt=null;binding=null;scope=null;admission.retire();}
    }
    /** Cooldown prevents creation, while native own-hook cleanup remains available. */
    public static boolean retractsExisting(GrapplehookItem item,ItemStack stack,ServerPlayer player,IGlobalKeyObserver.Keys action){
        if(action==IGlobalKeyObserver.Keys.THROW_BOTH_HOOKS || !item.getCustomizationsOrDefault(stack).get(com.yyon.grapplinghook.content.registry.CustomizationProperties.DOUBLE_HOOK_ATTACHED.get()))return item.hasHookEntity(player);
        return action==IGlobalKeyObserver.Keys.THROW_MAIN_HAND?item.getHookEntityMainHand(player)!=null:item.getHookEntityOffHand(player)!=null;
    }
}
