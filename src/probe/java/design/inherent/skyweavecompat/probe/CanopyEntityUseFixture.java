/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.*;
import com.google.gson.*;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Original entity actions and passive permission readback; only the explicit denial case cancels. */
final class CanopyEntityUseFixture {
    static final List<String> MODES=List.of("rig-shear-main","backpack-shear-off","backpack-stand-main","wing-shear-off","wing-stand-main","backpack-shear-deny");
    private final JsonArray events=new JsonArray();
    private ServerPlayer player;
    private LivingEntity target;
    private String mode;
    private ItemStack original=ItemStack.EMPTY;
    private int eventsAt,denials;
    CanopyEntityUseFixture(JsonObject report){
        report.add("nativeEntityUseEvents",events);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL,false,(PlayerInteractEvent.EntityInteractSpecific e)->{if(deny(e.getEntity(),e.getTarget())){e.setCancellationResult(InteractionResult.FAIL);e.setCanceled(true);}});
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL,false,(PlayerInteractEvent.EntityInteract e)->{if(deny(e.getEntity(),e.getTarget())){e.setCancellationResult(InteractionResult.FAIL);e.setCanceled(true);}});
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,(PlayerInteractEvent.EntityInteractSpecific e)->observe(e,e.getTarget(),"specific",e.isCanceled(),e.getCancellationResult()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,(PlayerInteractEvent.EntityInteract e)->observe(e,e.getTarget(),"general",e.isCanceled(),e.getCancellationResult()));
    }
    private boolean deny(net.minecraft.world.entity.player.Player subject,Entity actor){boolean denied=subject==player && actor==target && mode.endsWith("-deny");if(denied)denials++;return denied;}
    private void observe(PlayerInteractEvent event,Entity actor,String kind,boolean canceled,InteractionResult result){
        if(event.getEntity()!=player || actor!=target)return;
        check(events.size()<128,"Entity action observer bound exceeded");var row=new JsonObject();row.addProperty("case",mode);row.addProperty("kind",kind);row.addProperty("hand",event.getHand().name());row.addProperty("tick",player.tickCount);row.addProperty("targetId",target.getId());row.addProperty("canceled",canceled);row.addProperty("result",result.name());row.addProperty("wing",WingsuitState.flying(player));row.addProperty("canopy",ParachuteState.deployed(player));events.add(row);
    }
    void arrange(ServerPlayer player,String mode){
        if(target!=null){for(var drop:target.level().getEntitiesOfClass(ItemEntity.class,target.getBoundingBox().inflate(8)))drop.discard();target.discard();target=null;}
        this.player=player;this.mode=mode;eventsAt=events.size();denials=0;
        original=new ItemStack(mode.contains("stand")?Items.IRON_BOOTS:Items.SHEARS);original.set(DataComponents.CUSTOM_NAME,Component.literal("Entity fixture "+mode));
        player.setItemInHand(hand(),original.copy());
    }
    void spawn(){
        check(target==null && (mode.startsWith("wing")?WingsuitState.flying(player):ParachuteState.fullyOpen(player)),"Target setup before native flight");
        target=mode.contains("stand")?new ArmorStand(player.serverLevel(),0,0,0):EntityType.SHEEP.create(player.serverLevel());check(target!=null,"Native entity creation refused");
        if(target instanceof Sheep sheep)sheep.setNoAi(true);target.setNoGravity(true);
        var direction=player.getLookAngle().multiply(1,0,1).normalize();var p=player.position().add(direction.scale(2)).add(0,player.getEyeHeight()-.65,0);target.moveTo(p.x,p.y,p.z,0,0);
        check(player.serverLevel().addFreshEntity(target),"Native target spawn refused");
    }
    void inspect(){
        boolean denied=mode.startsWith("wing") || mode.endsWith("-deny");check(target!=null && target.isAlive() && target.level()==player.level() && events.size()>eventsAt,"Native entity interaction was not observed on server");
        check(mode.startsWith("wing")?WingsuitState.flying(player) && !ParachuteState.deployed(player):ParachuteState.fullyOpen(player) && !WingsuitState.flying(player),"Entity Use changed native flight mode");
        if(target instanceof Sheep sheep){
            check(sheep.isSheared()!=denied,"Native shearing effect differs");var expected=original.copy();if(!denied)expected.setDamageValue(1);check(ItemStack.matches(expected,player.getItemInHand(hand())),"Native shears name/count/wear differs");
            int wool=player.serverLevel().getEntitiesOfClass(ItemEntity.class,target.getBoundingBox().inflate(8)).stream().filter(e->e.getItem().is(Items.WHITE_WOOL)).mapToInt(e->e.getItem().getCount()).sum();check(denied?wool==0:wool>=1 && wool<=3,"Native wool drop differs");
        }else{
            check(denied?target.getItemBySlot(EquipmentSlot.FEET).isEmpty() && ItemStack.matches(original,player.getItemInHand(hand())):ItemStack.matches(original,target.getItemBySlot(EquipmentSlot.FEET)) && player.getItemInHand(hand()).isEmpty(),"Native armor stand transfer/custody differs");
        }
        check(!mode.endsWith("-deny") || denials>0,"Foreign permission did not receive original event");
        for(int i=eventsAt;i<events.size();i++)check(events.get(i).getAsJsonObject().get("canceled").getAsBoolean()==denied,"Native entity permission result differs");
    }
    JsonObject state(){var out=new JsonObject();if(player==null || mode==null){out.addProperty("targetId",-1);return out;}out.addProperty("hand",hand().name());out.addProperty("targetId",target==null?-1:target.getId());if(target!=null){out.addProperty("targetUuid",target.getUUID().toString());out.addProperty("targetType",net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString());out.addProperty("sheared",target instanceof Sheep s && s.isSheared());}out.addProperty("events",events.size()-eventsAt);out.addProperty("foreignDenials",denials);out.addProperty("heldCount",player.getItemInHand(hand()).getCount());out.addProperty("heldDamage",player.getItemInHand(hand()).getDamageValue());return out;}
    JsonObject result(){var out=state();out.addProperty("passed",true);out.addProperty("case",mode);out.addProperty("scope","Original TCP entity packets, native shearing/drop/tool wear or named armor transfer, foreign permission preservation; no direct entity interact or hit-result writes");return out;}
    private InteractionHand hand(){return mode.endsWith("-off")?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
