/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import com.yyon.grapplinghook.GrappleMod;
import com.yyon.grapplinghook.content.entity.grapplinghook.GrapplinghookEntity;
import com.yyon.grapplinghook.content.item.GrapplehookItem;
import com.yyon.grapplinghook.content.customization.data.HookCustomization;
import com.yyon.grapplinghook.content.customization.type.enums.CrouchToggle;
import com.yyon.grapplinghook.content.registry.CustomizationProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** Original native hook fixture/API reads; no controller, episode, or hook creation writes. */
final class GrappleWingFixture {
    private GrapplehookItem item;
    private ItemStack source;
    private int jointTicks,down,up,downReturns,upReturns,attachedId;
    private boolean detached;
    private final boolean dual,motor,rocket;
    private final String variant;
    private final String permission;
    private final boolean expectedSharedUse;
    private final JsonArray permissionRows = new JsonArray();
    private int permissionTicks;
    private Object lastRocketFrame;
    private int rocketFramesWhileFlying;
    private int attachedSecondaryId;
    GrappleWingFixture(String variant,String permission){this(variant,permission,true);}
    GrappleWingFixture(String variant,String permission,boolean expectedSharedUse){this.expectedSharedUse=expectedSharedUse;check(java.util.Set.of("single","dual","motor","rocket","dual-motor","dual-rocket","retract","dual-retract").contains(variant),"Unknown native hook fixture variant");check(java.util.Set.of("none","deny","consume").contains(permission) && (permission.equals("none") || variant.equals("single")),"Invalid hook permission fixture");this.permission=permission;this.variant=variant;dual=variant.startsWith("dual");motor=variant.endsWith("motor");rocket=variant.endsWith("rocket");}
    void arrange(ServerPlayer player) {
        check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.SKYBOUND_SHARED_USE)==expectedSharedUse,"Server Shared Use control differs");
        var items=BuiltInRegistries.ITEM.stream().filter(i->i instanceof GrapplehookItem).toList();check(items.size()==1,"Pinned hook registry differs");
        item=(GrapplehookItem)items.getFirst();source=item.getDefaultInstance();player.setItemSlot(EquipmentSlot.MAINHAND,source);
        var custom=item.getCustomizationsOrDefault(source);
        if(dual || motor || rocket){custom=HookCustomization.copyAllFrom(custom);if(dual)custom.set(CustomizationProperties.DOUBLE_HOOK_ATTACHED.get(),true);if(motor){custom.set(CustomizationProperties.MOTOR_ATTACHED.get(),true);custom.set(CustomizationProperties.MOTOR_ACTIVATION.get(),CrouchToggle.WHEN_CROUCHING);}if(rocket)custom.set(CustomizationProperties.ROCKET_ATTACHED.get(),true);item.applyCustomizations(source,custom);custom=item.getCustomizationsOrDefault(source);}
        check(custom.get(CustomizationProperties.DOUBLE_HOOK_ATTACHED.get())==dual && !custom.get(CustomizationProperties.DETACH_HOOK_ON_KEY_UP.get()),"Fixture requires selected native hook/toggle customizations");
        check(custom.get(CustomizationProperties.MAX_ROPE_LENGTH.get())>=20,"Native configured hook cannot reach the owned anchor");
        if (!permission.equals("none")) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.bus.api.EventPriority.NORMAL, false,
                (net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem event) -> {
                    if (event.getEntity() != player || !WingsuitState.flying(player)) return;
                    check(design.inherent.skyweavecompat.interaction.SkyboundUseServer.ownsAttempt(player), "Permission event lacks actual native server packet scope");
                    check(permissionRows.size() < 16, "Permission event bound exceeded");
                    var result = permission.equals("deny") ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.SUCCESS;
                    var row = new JsonObject(); row.addProperty("actorTick", player.tickCount); row.addProperty("hand", event.getHand().name());
                    row.addProperty("ownedPacketScope", true); row.addProperty("nativeResult", result.name()); permissionRows.add(row);
                    event.setCancellationResult(result); event.setCanceled(true);
                });
        for(int x=-4;x<=4;x++)for(int z=-160;z<=20;z++)player.serverLevel().setBlock(new BlockPos(x,100,z),Blocks.STONE.defaultBlockState(),3);
        for(int x=dual?-16:-2;x<=(dual?16:2);x++)for(int y=145;y<=185;y++)player.serverLevel().setBlock(new BlockPos(x,y,-12),Blocks.STONE.defaultBlockState(),3);
    }
    private GrapplinghookEntity hook(ServerPlayer p){return item==null?null:item.getHookEntityMainHand(p);}
    void tick(ServerPlayer p,boolean flying){
        check(p.getMainHandItem()==source,"Native hook source replaced");var hook=hook(p);var other=item.getHookEntityOffHand(p);
        if (!permission.equals("none")) {
            check(hook == null && other == null && down == 0 && up == 0 && downReturns == 0 && upReturns == 0, "Refused native interaction still dispatched a hook action");
            if (!permissionRows.isEmpty()) permissionTicks++;
        }
        if(other!=null){check(dual && other!=hook && other.level()==p.serverLevel() && other.shootingEntity==p && other.shootingEntityID==p.getId() && p.serverLevel().getEntity(other.getId())==other,"Native secondary hook has foreign identity");}
        if(hook!=null){check(hook.level()==p.serverLevel() && hook.shootingEntity==p && hook.shootingEntityID==p.getId() && p.serverLevel().getEntity(hook.getId())==hook,"Native hook has foreign actor/level/entity identity");
            if(hook.isAttachedToAnything() && (!dual || other!=null && other.isAttachedToAnything()) && flying){jointTicks++;attachedId=hook.getId();if(dual)attachedSecondaryId=other.getId();}}
        if(attachedId!=0 && !item.hasHookEntity(p))detached=true;
        if(rocket && flying)GrappleMod.get().getServerPhysicsObserver().getMostRecentFrame(p).ifPresent(f->{if(f.isUsingRocket() && f!=lastRocketFrame){lastRocketFrame=f;rocketFramesWhileFlying++;}});
    }
    JsonObject snapshot(ServerPlayer p){
        var out=new JsonObject();var hook=hook(p);var other=item==null?null:item.getHookEntityOffHand(p);out.addProperty("variant",variant);out.addProperty("rocketFramesWhileFlying",rocketFramesWhileFlying);out.addProperty("secondaryHookId",other==null?0:other.getId());out.addProperty("lastAttachedSecondaryId",attachedSecondaryId);out.addProperty("secondaryAttached",other!=null && other.isAttachedToAnything());out.addProperty("secondaryOwnerMatches",other!=null && other.shootingEntity==p);out.addProperty("secondaryLevelMatches",other!=null && other.level()==p.serverLevel());out.addProperty("stage",detached?"detached":jointTicks>=(variant.endsWith("retract")?32:motor || rocket?18:5)?"detach":jointTicks>0?"attached":p.getFallFlyingTicks()>=3 && WingsuitState.flying(p)?"throw":"start");
        out.addProperty("permissionMode", permission); out.addProperty("permissionTicks", permissionTicks); out.add("permissionEvents", permissionRows);
        if (!permission.equals("none") && permissionTicks >= 20) out.addProperty("stage", "permission-refused");
        out.addProperty("jointTicks",jointTicks);out.addProperty("detached",detached);out.addProperty("hookId",hook==null?0:hook.getId());out.addProperty("lastAttachedId",attachedId);
        out.addProperty("hookY",hook==null?0:hook.getY());out.addProperty("hookX",hook==null?0:hook.getX());out.addProperty("hookZ",hook==null?0:hook.getZ());out.addProperty("hookAlive",hook!=null && hook.isAlive());out.addProperty("attached",hook!=null && hook.isAttachedToAnything());out.addProperty("hookOwnerMatches",hook!=null && hook.shootingEntity==p);out.addProperty("hookLevelMatches",hook!=null && hook.level()==p.serverLevel());
        if(item!=null){out.addProperty("nativeMotor",item.getCustomizationsOrDefault(source).get(CustomizationProperties.MOTOR_ATTACHED.get()));out.addProperty("nativeRocket",item.getCustomizationsOrDefault(source).get(CustomizationProperties.ROCKET_ATTACHED.get()));out.addProperty("nativeDualHook",item.getCustomizationsOrDefault(source).get(CustomizationProperties.DOUBLE_HOOK_ATTACHED.get()));out.addProperty("hookStackReference",p.getMainHandItem()==source);out.addProperty("hookItem",BuiltInRegistries.ITEM.getKey(item).toString());out.addProperty("hookDamage",source.getDamageValue());out.addProperty("nativeMaxRopeLength",item.getCustomizationsOrDefault(source).get(CustomizationProperties.MAX_ROPE_LENGTH.get()));}
        out.addProperty("down",down);out.addProperty("up",up);out.addProperty("downReturns",downReturns);out.addProperty("upReturns",upReturns);
        GrappleMod.get().getServerPhysicsObserver().getMostRecentFrame(p).ifPresent(f->{out.addProperty("nativeFrameType",f.getPhysicsControllerType().toString());out.addProperty("nativeFrameSpeed",f.getSpeed());out.addProperty("nativeFrameRocket",f.isUsingRocket());});
        return out;
    }
    void key(String key,boolean pressed,boolean after){check(key.equals("THROW_BOTH_HOOKS"),"Unexpected original hook action");if(after){if(pressed)downReturns++;else upReturns++;}else{if(pressed)down++;else up++;}}
    void landed(ServerPlayer p,JsonArray trace,boolean protectedLanding){
        if (!permission.equals("none")) {
            check(!protectedLanding && permissionTicks >= 20 && !permissionRows.isEmpty() && jointTicks == 0 && down == 0 && up == 0 && downReturns == 0 && upReturns == 0 && !item.hasHookEntity(p) && source.getDamageValue() == 0,
                    "Native permission refusal or source custody incomplete");
            double damage = 0; for (var e : trace) { var row = e.getAsJsonObject(); if (row.get("operation").getAsString().equals("damage-post") && row.get("damageType").getAsString().equals("fall")) damage += row.get("damage").getAsDouble(); }
            check(damage > 0, "Permission control lost native landing damage"); return;
        }
        check(!rocket || rocketFramesWhileFlying>=2,"Native server rocket frames during wing flight missing");
        check(jointTicks>=5 && detached && (!dual || attachedSecondaryId!=0 && attachedSecondaryId!=attachedId) && !item.hasHookEntity(p),"Hook/wing overlap or original detach missing");check(down==1 && up==1 && downReturns==1 && upReturns==1,"Native hook press/release duplicated or lost");
        double fallDamage=0;for(var e:trace){var r=e.getAsJsonObject();if(r.get("operation").getAsString().equals("damage-post") && r.get("damageType").getAsString().equals("fall"))fallDamage+=r.get("damage").getAsDouble();}
        check(protectedLanding?fallDamage==0:fallDamage>0,"Actual post-detach fall damage differs from landing selection");
    }
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
}
