/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import com.yyon.grapplinghook.client.ModKeys;
import com.yyon.grapplinghook.content.item.GrapplehookItem;
import com.yyon.grapplinghook.content.item.type.IGlobalKeyObserver;
import design.inherent.skyweavecompat.interaction.SkyboundUsePacket;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;

/** One shared physical press around the original native Use path, without replaying interactions. */
public final class SkyboundSharedUse {
    private static Context context;
    private static long serial;
    private SkyboundSharedUse() {}
    private static final class Context {
        final ClientPacketListener listener;final ClientLevel level;final LocalPlayer player;
        boolean down,available;
        InteractionHand hand;
        Item item;
        InputConstants.Key key;
        KeyModifier modifier;
        long active;
        Attempt pending;
        Context(Minecraft mc){listener=mc.getConnection();level=mc.level;player=mc.player;down=mc.options.keyUse.isDown();}
    }
    private static final class Attempt {
        final long token;final byte action;
        boolean observed,blocked;
        Attempt(long token,byte action){this.token=token;this.action=action;}
    }
    private static Context current(){
        var mc=Minecraft.getInstance();var listener=mc.getConnection();
        if(listener==null || mc.level==null || mc.player==null || !listener.getConnection().isConnected() || !listener.hasChannel(SkyboundUsePacket.TYPE)){retire();return null;}
        if(context==null || context.listener!=listener || context.level!=mc.level || context.player!=mc.player)context=new Context(mc);
        return context;
    }
    public static void retire(){context=null;}
    private static boolean matchesUse(KeyMapping mapping){
        var use=Minecraft.getInstance().options.keyUse;
        return !mapping.isUnbound() && mapping.getKey().equals(use.getKey()) && mapping.getKeyModifier()==use.getKeyModifier();
    }
    private static KeyMapping mapping(IGlobalKeyObserver.Keys key){return switch(key){
        case THROW_OFF_HAND->ModKeys.THROW_OFF_HOOK;
        case THROW_MAIN_HAND->ModKeys.THROW_MAIN_HOOK;
        case THROW_BOTH_HOOKS->ModKeys.THROW_HOOKS.get();
        default->null;
    };}
    /** Only the native tick poller uses this interception; direct item/controller APIs remain native. */
    public static boolean replaces(IGlobalKeyObserver observer,IGlobalKeyObserver.Keys key){
        var mapping=mapping(key);return observer instanceof GrapplehookItem && mapping!=null && matchesUse(mapping) && current()!=null;
    }
    /** Called only from the qualified upstream poll handler; direct item APIs keep their original callers. */
    public static void nativePollDown(IGlobalKeyObserver observer,net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.player.Player player,IGlobalKeyObserver.Keys key,boolean main){
        if(!replaces(observer,key))observer.onCustomKeyDown(stack,player,key,main);
    }
    public static void nativePollUp(IGlobalKeyObserver observer,net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.player.Player player,IGlobalKeyObserver.Keys key,boolean main){
        if(!replaces(observer,key))observer.onCustomKeyUp(stack,player,key,main);
    }
    /** The optional glider adapter changes only shared hook Use, not unrelated item controls. */
    public static boolean sharesHookUse(){
        var owner=current();return owner!=null && (owner.player.getMainHandItem().getItem() instanceof GrapplehookItem || owner.player.getOffhandItem().getItem() instanceof GrapplehookItem)
                && (matchesUse(ModKeys.THROW_OFF_HOOK) || matchesUse(ModKeys.THROW_MAIN_HOOK) || matchesUse(ModKeys.THROW_HOOKS.get()));
    }
    private static byte action(){
        // Explicit single-hook mappings precede the unbound both-hook fallback, matching native poll order.
        if(matchesUse(ModKeys.THROW_OFF_HOOK) && NativeInputAdmission.active(ModKeys.THROW_OFF_HOOK))return 1;
        if(matchesUse(ModKeys.THROW_MAIN_HOOK) && NativeInputAdmission.active(ModKeys.THROW_MAIN_HOOK))return 2;
        var both=ModKeys.THROW_HOOKS.get();return matchesUse(both) && NativeInputAdmission.active(both)?(byte)3:SkyboundUsePacket.NONE;
    }
    private static boolean connected(Context owner){
        var mc=Minecraft.getInstance();return context==owner && mc.getConnection()==owner.listener && mc.level==owner.level && mc.player==owner.player
                && owner.listener.getConnection().isConnected() && owner.listener.hasChannel(SkyboundUsePacket.TYPE);
    }
    private static void send(Context owner,byte kind,long token,byte action){
        if(connected(owner))PacketDistributor.sendToServer(new SkyboundUsePacket(kind,token,(byte)(owner.hand==InteractionHand.OFF_HAND?1:0),action));
    }
    private static void release(Context owner){
        long token=owner.active;owner.active=0;if(token!=0)send(owner,SkyboundUsePacket.RELEASE,token,SkyboundUsePacket.NONE);
    }
    private static void refresh(Context owner){
        var mc=Minecraft.getInstance();boolean down=mc.options.keyUse.isDown();
        if(!down){release(owner);owner.down=false;owner.available=false;owner.hand=null;owner.item=null;return;}
        if(!owner.down){
            owner.down=true;owner.available=true;owner.key=mc.options.keyUse.getKey();owner.modifier=mc.options.keyUse.getKeyModifier();
            var main=mc.player.getMainHandItem().getItem();var off=mc.player.getOffhandItem().getItem();
            if(main instanceof GrapplehookItem){owner.hand=InteractionHand.MAIN_HAND;owner.item=main;}
            else if(!(main instanceof IGlobalKeyObserver) && off instanceof GrapplehookItem){owner.hand=InteractionHand.OFF_HAND;owner.item=off;}
        }
        boolean invalid=mc.screen!=null || mc.isPaused() || !mc.isWindowActive() || !mc.player.isAlive() || mc.player.isSpectator()
                || !mc.options.keyUse.getKey().equals(owner.key) || mc.options.keyUse.getKeyModifier()!=owner.modifier
                || owner.hand==null || mc.player.getItemInHand(owner.hand).getItem()!=owner.item;
        if(invalid){release(owner);owner.available=false;}
    }
    public static void tick(Runnable original){
        var owner=current();if(owner!=null)refresh(owner);
        try{original.run();}finally{owner=current();if(owner!=null)refresh(owner);}
    }
    public static void use(Runnable original){
        var owner=current();if(owner==null){original.run();return;}refresh(owner);
        if(!owner.available){original.run();return;}
        owner.available=false;
        byte action=action();
        if(owner.item==null || action==SkyboundUsePacket.NONE || !NativeInputAdmission.active(Minecraft.getInstance().options.keyUse) || serial==Long.MAX_VALUE){original.run();return;}
        // Use's normal slot synchronization must precede the source snapshot on the server.
        ((design.inherent.skyweavecompat.mixin.client.SkyboundUseCarriedSlotAccess)Minecraft.getInstance().gameMode).skyweave$sendSelectedSlot();
        var attempt=new Attempt(++serial,action);owner.pending=attempt;
        send(owner,SkyboundUsePacket.BEGIN,attempt.token,SkyboundUsePacket.NONE);
        boolean completed=false;Throwable primary=null;
        try{original.run();completed=true;}
        catch(RuntimeException|Error failure){primary=failure;throw failure;}
        finally{
            owner.pending=null;
            byte requested=completed && attempt.observed && !attempt.blocked?attempt.action:SkyboundUsePacket.NONE;
            owner.active=attempt.token;
            try{send(owner,SkyboundUsePacket.COMPLETE,attempt.token,requested);}
            catch(RuntimeException|Error failure){if(primary!=null)primary.addSuppressed(failure);else throw failure;}
        }
    }
    public static InteractionResult result(InteractionResult result){
        var owner=context;var attempt=owner==null?null:owner.pending;
        if(attempt!=null){attempt.observed=true;if(result!=InteractionResult.PASS)attempt.blocked=true;}
        return result;
    }
}
