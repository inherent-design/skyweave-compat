/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.impl.AnimationProcessor;
import dev.kosmx.playerAnim.core.util.Vec3f;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.bettercombat.api.*;
import net.bettercombat.api.client.BetterCombatClientEvents;
import net.minecraft.client.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

/** Native moving attacks with ordinary/package offhand controls; observers never write animation state. */
public final class CombatCompositionReview {
    private static volatile CombatCompositionReview active;
    private static final ThreadLocal<Boolean> RENDER = new ThreadLocal<>();
    private record Fixture(String id, float pitch, boolean box) {}
    private enum Replacement { HOTBAR_EARLY("hotbar-early-cancel"), HAND_EARLY("hand-swap-early-cancel"), HOTBAR_AFTER_EXECUTION("hotbar-after-execution");final String id;Replacement(String id){this.id=id;} }
    private static final List<Fixture> FIXTURES = List.of(
            new Fixture("level-moving-stone", 0, false),
            new Fixture("upward-moving-stone", -85, false),
            new Fixture("upward-moving-package10x12", -85, true));
    private final boolean hitMode=Boolean.getBoolean("skyweave_compat.probe.combatMovingHits");
    private final boolean transitionMode=Boolean.getBoolean("skyweave_compat.probe.combatTransitions");
    private final List<Replacement> replacementPlan=Boolean.getBoolean("skyweave_compat.probe.combatTransitionsRemaining184")?List.of(Replacement.HAND_EARLY,Replacement.HOTBAR_AFTER_EXECUTION):List.of(Replacement.HOTBAR_EARLY,Replacement.HAND_EARLY,Replacement.HOTBAR_AFTER_EXECUTION);
    private final List<Fixture> fixtures=transitionMode?replacementPlan.stream().map(action->new Fixture(action.id,-45,true)).toList():hitMode?List.of(new Fixture("level-moving-hit-stone",0,false),
            new Fixture("upward-moving-hit-stone",-45,false),new Fixture("upward-moving-hit-package10x12",-45,true)):FIXTURES;
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final int floor;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final Method attack, original;
    private final JsonArray cases = new JsonArray();
    private final Set<String> seen = new HashSet<>();
    private CompletableFuture<Void> pending;
    private int phase, age, index, ticks, attacks, hits, lastTargets;
    private boolean done, ownsMove;
    private Vec3 position, start;
    private float yaw, pitch, health;
    private int xp, food, fov;
    private HumanoidArm arm;
    private GameType mode;
    private CameraType camera;
    private ItemStack sword, offhand;
    private JsonObject row;
    private JsonArray armRows, bodyRows;
    private volatile UUID targetUuid;
    private int targetId;
    private float targetHealthBefore,targetHealthAfter,attackPitch;
    private net.minecraft.core.BlockPos targetSupport;
    private final java.util.function.Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damageListener=this::damaged;
    private java.lang.reflect.Field nativeAttackLayer;
    private ItemStack spare;
    private boolean transitionQueued,resetQueued;
    private int resetAge;
    private final CombatInterruptedRecovery recovery;

    CombatCompositionReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output,JsonObject recoveryDeclaration) throws Exception {
        this.mc=mc;this.floor=floor;this.access=access;this.output=output;
        require(active==null && Boolean.getBoolean("skyweave_compat.probe.combatComposition"),"Combat review admission missing");
        for(var e:Map.of("bettercombat","2.4.0+1.21.1","punchy","3.2c","punchy_moves","1.1","create","6.0.10").entrySet())
            require(net.neoforged.fml.ModList.get().getModContainerById(e.getKey()).map(c->c.getModInfo().getVersion().toString().equals(e.getValue())).orElse(false),"Combat review provider differs: "+e.getKey());
        require(OptionalIntegrations.enabled(Feature.COMBAT_ATTACK_PITCH) && OptionalIntegrations.enabled(Feature.CREATE_PACKAGE_GESTURES),"Combat/package actual feature not selected");
        if(Boolean.getBoolean("skyweave_compat.probe.combatRecover184")){require(transitionMode&&recoveryDeclaration!=null&&Boolean.getBoolean("skyweave_compat.probe.combatTransitionsRemaining184"),"Exact184 recovery/remaining admission missing");recovery=new CombatInterruptedRecovery(mc,floor,access,recoveryDeclaration);report.add("interrupted184Recovery",recovery.report);}else{require(recoveryDeclaration==null,"Undeclared combat recovery metadata");recovery=null;}
        boolean remaining=Boolean.getBoolean("skyweave_compat.probe.combatTransitionsRemaining184");require(!remaining||recovery!=null,"Remaining combat cases require exact prior184 recovery proof");report.addProperty("remaining184Only",remaining);
        if(transitionMode){require(hitMode,"Transition review requires native target/damage observations");for(Class<?> type=mc.player.getClass();type!=null;type=type.getSuperclass()){try{var field=type.getDeclaredField("attackAnimation");if(field.getType()==net.bettercombat.client.animation.AttackAnimationSubStack.class){nativeAttackLayer=field;field.setAccessible(true);break;}}catch(NoSuchFieldException ignored){}}require(nativeAttackLayer!=null,"Exact native attack layer read admission missing");report.addProperty("nativeAttackLayerOwner",nativeAttackLayer.getDeclaringClass().getName());}
        int loaderThreads=net.neoforged.fml.loading.FMLConfig.getIntConfigValue(net.neoforged.fml.loading.FMLConfig.ConfigValue.MAX_THREADS);report.addProperty("nativeLoaderThreads",loaderThreads);Integer expectedThreads=Integer.getInteger("skyweave_compat.probe.combatExpectedLoaderThreads");if(expectedThreads!=null)require(loaderThreads==expectedThreads,"Native loader scheduling differs from declared combat fixture");
        attack=Minecraft.class.getDeclaredMethod("startAttack");attack.setAccessible(true);
        original=design.inherent.skyweavecompat.client.CombatPitch.class.getDeclaredMethod("original",Supplier.class);original.setAccessible(true);
        report.addProperty("scope","Original startAttack/native miss timing while native strafe input moves the actor; actual corrected arm consumer and final body draw, ordinary offhand vs idle10x12 named package. No pose/clock/attack descriptor/controller writes. No hit/damage, dual wield, remote, first-person fit or full visual acceptance claim.");
        report.addProperty("movingHitMode",hitMode);
        report.addProperty("transitionMode",transitionMode);
        if(hitMode){report.addProperty("scope","Actual original BetterCombat startAttack/client target selection/native server damage, movement, sword durability and fullnamedoffhand custody in level/upward contexts. Own NoAI husk on existing floor or one declared temporary stone support; no attack descriptor/damage/target authority/pose/clock writes. Native client health projection and exact unpaid target/support retirement. Not dualwield/FP/remote/shader/replay/cost/fullcombat acceptance.");net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(damageListener);}
        if(transitionMode){float multiplier=net.bettercombat.BetterCombatMod.config.upswing_multiplier;require(multiplier==.5f,"Native upswing policy differs from selected transition fixture");report.addProperty("actualNativeUpswingMultiplier",multiplier);report.addProperty("scope","Original native hotbar/hand-swap key-mapping channels duringwindup andafterclientexecution, actual BetterCombat cancellation/fade/currentnativeattacklayer/damage/health/fullinventory+selectedslot/nativeposeconsumers andexacttarget/supportretirement. Earlycontexts expectzeroexecution/damage/wear; completedcontext retainsone originalhit. No directslot selection, attackcancel call, animation/clock/damage/descriptor or inputmapping writes. No OSinput/dualwield/FP/remote/dedicatedwire/shader/replay/cost/fullcombat acceptance.");}
        if(transitionMode){var bindings=new JsonArray();report.add("nativeInputAdmissionBeforeActions",bindings);for(var key:List.of(mc.options.keyHotbarSlots[0],mc.options.keyHotbarSlots[1],mc.options.keySwapOffhand)){var binding=inspectKey(key);bindings.add(binding);require(admittedKey(binding),"Combat native modifier/context admission refused before actions");}}
        report.add("cases",cases);active=this;
        BetterCombatClientEvents.ATTACK_START.register(CombatCompositionReview::started);
        BetterCombatClientEvents.ATTACK_HIT.register((p,h,entities,cursor)->{var s=active;if(s!=null&&p==s.mc.player&&s.row!=null){s.hits++;s.lastTargets=entities.size();if(s.hitMode){var ids=new JsonArray();entities.forEach(e->ids.add(e.getUUID().toString()));s.row.add("actualClientHitTargetUUIDs",ids);s.row.addProperty("clientMovementAtExecution",s.mc.player.position().distanceTo(s.start));}if(s.transitionMode&&s.replacement()==Replacement.HOTBAR_AFTER_EXECUTION)s.queueTransition();}});
    }
    private static void started(net.minecraft.world.entity.player.Player player, AttackHand hand){var s=active;if(s==null||player!=s.mc.player||s.row==null)return;s.attacks++;s.row.addProperty("nativeAttack",hand.attack().animation());s.row.addProperty("nativeAttackOffhand",hand.isOffHand());if(s.transitionMode)s.row.addProperty("nativeAttackUpswingRate",hand.upswingRate());}
    private MinecraftClient_BetterCombat api(){return (MinecraftClient_BetterCombat)mc;}
    boolean tick() throws Exception {
        if(done)return true;access.check();require(++ticks<1800,"Combat composition lifetime bound; preserve interrupted fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(recovery!=null&&!recovery.complete&&!recovery.tick())return false;
        if(phase==0){
            require(mc.screen==null&&!mc.player.isUsingItem()&&!mc.options.keyUse.isDown()&&!mc.options.keyAttack.isDown()&&!mc.options.keyRight.isDown(),"Combat review refuses foreign input/UI");
            position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();arm=mc.options.mainHand().get();mode=mc.gameMode.getPlayerMode();camera=mc.options.getCameraType();fov=mc.options.fov().get();
            pending=server(()->{empty();quiet();var p=actor();health=p.getHealth();xp=p.totalExperience;food=p.getFoodData().getFoodLevel();p.setGameMode(GameType.SURVIVAL);p.setMainArm(HumanoidArm.RIGHT);p.getInventory().selected=0;});
            mc.options.mainHand().set(HumanoidArm.RIGHT);mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);mc.options.fov().set(50);phase=1;age=0;return false;
        }
        if(phase==1){
            if(index==fixtures.size()){pending=server(()->{empty();quiet();baseline();var p=actor();p.setGameMode(mode);p.setMainArm(arm);p.connection.teleport(position.x,position.y,position.z,yaw,pitch);});mc.options.mainHand().set(arm);mc.options.setCameraType(camera);mc.options.fov().set(fov);phase=6;age=0;return false;}
            var f=fixtures.get(index);row=new JsonObject();row.addProperty("id",f.id);armRows=new JsonArray();bodyRows=new JsonArray();row.add("actualArmConsumer",armRows);row.add("actualBodyDraw",bodyRows);row.add("nativeDamage",new JsonArray());row.add("nativeActionStates",new JsonArray());cases.add(row);seen.clear();attacks=hits=0;lastTargets=-1;targetUuid=null;targetSupport=null;attackPitch=f.pitch;transitionQueued=resetQueued=false;
            pending=server(()->{empty();quiet();baseline();var p=actor();var w=p.serverLevel();for(int x=37;x<=44;x++)for(int z=-11;z<=-6;z++)require(!w.getBlockState(new net.minecraft.core.BlockPos(x,floor,z)).getCollisionShape(w,new net.minecraft.core.BlockPos(x,floor,z)).isEmpty(),"Combat movement requires existing solid floor");p.connection.teleport(40.5,floor+1,-8.5,0,f.pitch);if(hitMode)spawnTarget(f);sword=new ItemStack(Items.IRON_SWORD);sword.set(DataComponents.CUSTOM_NAME,Component.literal("Skyweave combat fixture"));offhand=new ItemStack(f.box?BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:cardboard_package_10x12")):Items.STONE);require(!offhand.is(Items.AIR),"Combat offhand fixture missing");if(f.box){var paper=new ItemStack(Items.PAPER,2);paper.set(DataComponents.CUSTOM_NAME,Component.literal("Combat payload"));offhand.applyComponents(PackageItem.containing(List.of(paper)).getComponentsPatch());offhand.set(DataComponents.CUSTOM_NAME,Component.literal("Combat package"));}p.setItemInHand(InteractionHand.MAIN_HAND,sword.copy());p.setItemInHand(InteractionHand.OFF_HAND,offhand.copy());if(transitionMode){spare=new ItemStack(Items.STONE);spare.set(DataComponents.CUSTOM_NAME,Component.literal("Combat hotbar replacement"));p.getInventory().setItem(1,spare.copy());row.addProperty("initialFullInventory",inventoryTag());row.addProperty("replacementAction",replacement().name());row.addProperty("expectedNativeDamage",expectsDamage());row.addProperty("issuedReplacement",tag(spare));}p.inventoryMenu.broadcastChanges();row.addProperty("issuedMain",tag(sword));row.addProperty("issuedOffhand",tag(offhand));});phase=2;age=0;return false;
        }
        if(phase==2){require(++age<180,"Combat fixture projection/readiness timed out");if(age<60||!ItemStack.matches(mc.player.getMainHandItem(),sword)||!ItemStack.matches(mc.player.getOffhandItem(),offhand)||transitionMode&&!ItemStack.matches(mc.player.getInventory().getItem(1),spare)||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||!ready())return false;
            require(api().getComboCount()==0,"Combat fixture refuses a retained native combo");mc.player.setYRot(0);mc.player.setXRot(attackPitch);
            if(hitMode){if(!(mc.level.getEntity(targetId) instanceof LivingEntity t)||!t.getUUID().equals(targetUuid)||!t.isAlive()||t.getHealth()!=targetHealthBefore)return false;
                row.addProperty("actualNativeCrosshairType",mc.hitResult==null?"null":mc.hitResult.getType().name());if(!(mc.hitResult instanceof EntityHitResult hit)||!hit.getEntity().getUUID().equals(targetUuid))return false;
                row.addProperty("actualNativeCrosshairUUID",hit.getEntity().getUUID().toString());}
            else mc.hitResult=BlockHitResult.miss(mc.player.getEyePosition().add(mc.player.getLookAngle().scale(3)),Direction.NORTH,mc.player.blockPosition());
            start=mc.player.position();mc.options.keyRight.setDown(true);ownsMove=true;phase=3;age=0;attack.invoke(mc);require(attacks==1&&api().getUpswingTicks()>0,"Original Better Combat attack did not start");if(transitionMode){sampleActionState();if(replacement()!=Replacement.HOTBAR_AFTER_EXECUTION)queueTransition();}return false;
        }
        if(phase==3){age++;if(transitionMode)sampleActionState();require(!mc.player.isUsingItem(),"Idle offhand unexpectedly started use");if(age==12){mc.options.keyRight.setDown(false);ownsMove=false;row.addProperty("actualClientMovement",mc.player.position().distanceTo(start));require(mc.player.position().distanceTo(start)>.2,"Native strafe produced no actual movement");capture();}
            if(age<100||!ready())return false;int expectedExecutions=expectsDamage()?1:0;require(attacks==1&&hits==expectedExecutions&&lastTargets==(expectedExecutions==0?-1:hitMode?1:0),"Native attack execution count/targets changed");require(!armRows.isEmpty()&&!bodyRows.isEmpty(),"Combat actual consumer/body draw not observed");if(!transitionMode||expectsDamage())require(armRows.asList().stream().anyMatch(e->e.getAsJsonObject().get("bodyBasisChanged").getAsBoolean())==(fixtures.get(index).pitch<0),"Expected upward-only composed basis correction not observed");if(transitionMode){require(transitionQueued&&!nativeAnimationActive(),"Native replacement or animation fade did not retire");row.addProperty("nativeAttackLayerRetired",true);}
            row.addProperty("nativeStarts",attacks);row.addProperty("nativeExecutions",hits);row.addProperty("nativeTargets",lastTargets);pending=server(()->{var p=actor();baseline();require(p.position().distanceTo(start)>.2,"Server did not observe native movement");row.addProperty("actualServerMovement",p.position().distanceTo(start));if(hitMode)checkDamage();
                if(transitionMode)retireTransitionItems();else{var expectedSword=sword.copy();if(hitMode)expectedSword.setDamageValue(sword.getDamageValue()+1);require(!p.isUsingItem()&&ItemStack.matches(p.getMainHandItem(),expectedSword)&&ItemStack.matches(p.getOffhandItem(),offhand),"Combat full typed items/use or declared native sword wear changed");require(p.getInventory().items.stream().filter(s->!s.isEmpty()).count()==1&&p.getInventory().armor.stream().allMatch(ItemStack::isEmpty)&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Unexpected combat inventory/cursor custody");row.addProperty("finalMain",tag(p.getMainHandItem()));row.addProperty("finalOffhand",tag(p.getOffhandItem()));p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);}
                quiet();p.inventoryMenu.broadcastChanges();empty();row.addProperty("exactUnpaidFixturesRetired",true);});phase=4;age=0;return false;
        }
        if(phase==4){require(++age<120,"Combat client reset/target health projection timed out");if(age<20||!mc.player.getInventory().isEmpty())return false;
            if(transitionMode){if(!resetQueued){queueKey(mc.options.keyHotbarSlots[0],"reset");resetQueued=true;resetAge=age;return false;}if(age<resetAge+6||mc.player.getInventory().selected!=0)return false;row.addProperty("nativeClientSelectedAfterReset",mc.player.getInventory().selected);}
            if(hitMode){if(!(mc.level.getEntity(targetId) instanceof LivingEntity target)||!target.getUUID().equals(targetUuid)||target.getHealth()!=targetHealthAfter)return false;row.addProperty("nativeClientTargetHealth",target.getHealth());pending=server(this::retireTarget);phase=8;age=0;return false;}index++;phase=1;return false;}
        if(phase==8){require(++age<120,"Combat exact target retirement projection timed out");if(age<20||mc.level.getEntity(targetId)!=null)return false;row.addProperty("nativeClientTargetRetired",true);index++;phase=1;return false;}
        if(phase==6){require(++age<120,"Combat original actor projection timed out");if(age<20||!mc.player.getInventory().isEmpty()||mc.gameMode.getPlayerMode()!=mode)return false;report.addProperty("complete",true);done=true;return true;}
        return false;
    }
    private boolean ready(){return !mc.player.isUsingItem()&&api().getUpswingTicks()==0&&api().getCurrentAttackHand()==null&&mc.player.getAttackStrengthScale(0)>=1;}
    private Replacement replacement(){return replacementPlan.get(index);}
    private boolean expectsDamage(){return !transitionMode||replacement()==Replacement.HOTBAR_AFTER_EXECUTION;}
    private boolean nativeAnimationActive(){try{return ((net.bettercombat.client.animation.AttackAnimationSubStack)nativeAttackLayer.get(mc.player)).base.isActive();}catch(IllegalAccessException e){throw new IllegalStateException("Native attack layer observation unavailable",e);}}
    private void sampleActionState(){if(age>15&&age%10!=0)return;var states=row.getAsJsonArray("nativeActionStates");require(states.size()<40,"Combat action observation bound");var r=new JsonObject();r.addProperty("age",age);r.addProperty("actorTick",mc.player.tickCount);r.addProperty("upswingTicks",api().getUpswingTicks());r.addProperty("descriptorPresent",api().getCurrentAttackHand()!=null);r.addProperty("actualNativeAttackLayerActive",nativeAnimationActive());r.addProperty("selectedSlot",mc.player.getInventory().selected);r.addProperty("mainItem",BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString());r.addProperty("offItem",BuiltInRegistries.ITEM.getKey(mc.player.getOffhandItem().getItem()).toString());states.add(r);}
    private void queueTransition(){require(!transitionQueued&&phase==3,"Combat refuses duplicate/outside-action replacement");if(replacement()!=Replacement.HOTBAR_AFTER_EXECUTION)require(api().getUpswingTicks()>0&&hits==0,"Early replacement missed native windup boundary");else require(hits==1,"Post-execution replacement lacks original native event");row.addProperty("nativeUpswingAtReplacementQueue",api().getUpswingTicks());row.addProperty("nativeExecutionsAtReplacementQueue",hits);queueKey(replacement()==Replacement.HAND_EARLY?mc.options.keySwapOffhand:mc.options.keyHotbarSlots[1],"replacement");transitionQueued=true;}
    private JsonObject inspectKey(KeyMapping key){var owners=new JsonArray();var candidates=new JsonArray();for(var mapping:mc.options.keyMappings)if(mapping.getKey().equals(key.getKey())){var item=new JsonObject();item.addProperty("mapping",mapping.getName());item.addProperty("modifier",mapping.getKeyModifier().toString());item.addProperty("context",mapping.getKeyConflictContext().toString());boolean active=mapping.isActiveAndMatches(key.getKey());item.addProperty("nativeActiveAndMatches",active);candidates.add(item);if(active)owners.add(mapping.getName());}var r=new JsonObject();r.addProperty("mapping",key.getName());r.addProperty("actualBoundKey",key.saveString());r.add("physicalCandidates",candidates);r.add("registeredOwners",owners);return r;}
    private static boolean admittedKey(JsonObject binding){var owners=binding.getAsJsonArray("registeredOwners");return owners.size()==1&&owners.get(0).equals(binding.get("mapping"));}
    private void queueKey(KeyMapping key,String label){require(mc.screen==null&&!key.isDown(),"Combat native binding refuses foreign UI/held input");var binding=inspectKey(key);row.add(label+"NativeKey",binding);require(admittedKey(binding),"Combat native binding has an unreviewed active modifier/context overlap");KeyMapping.click(key.getKey());}
    private String inventoryTag(){return actor().getInventory().save(new net.minecraft.nbt.ListTag()).toString();}
    private void retireTransitionItems(){var p=actor();var expectedSword=sword.copy();if(expectsDamage())expectedSword.setDamageValue(sword.getDamageValue()+1);boolean swap=replacement()==Replacement.HAND_EARLY;var expected=Map.of(0,swap?offhand:expectedSword,1,spare,40,swap?expectedSword:offhand);require(!p.isUsingItem()&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Combat replacement has foreign use/menu/cursor");require(p.getInventory().selected==(swap?0:1),"Native server replacement slot differs");for(int i=0;i<p.getInventory().getContainerSize();i++)require(ItemStack.matches(p.getInventory().getItem(i),expected.getOrDefault(i,ItemStack.EMPTY)),"Native replacement full inventory differs at slot "+i);row.addProperty("nativeServerSelectedAfterAction",p.getInventory().selected);row.addProperty("finalFullInventory",inventoryTag());row.addProperty("finalMain",tag(p.getMainHandItem()));row.addProperty("finalOffhand",tag(p.getOffhandItem()));for(int slot:expected.keySet())p.getInventory().setItem(slot,ItemStack.EMPTY);}
    public static Boolean enter(LivingEntity actor){var prior=RENDER.get();var s=active;if(s!=null&&s.row!=null&&s.phase==3&&actor==s.mc.player)RENDER.set(true);else RENDER.remove();return prior;}
    public static void leave(Boolean prior){if(prior==null)RENDER.remove();else RENDER.set(prior);}
    public static void arm(AnimationProcessor processor,String part,TransformType type,Vec3f input,Vec3f nativeArm,Vec3f actual){
        var s=active;if(s==null||!Boolean.TRUE.equals(RENDER.get())||type!=TransformType.ROTATION||(!part.equals("leftArm")&&!part.equals("rightArm"))||s.age>40||!s.seen.add("arm:"+part+":"+s.mc.player.tickCount))return;
        require(s.armRows.size()<100,"Combat arm evidence bound");try{
            Vec3f adjusted=processor.get3DTransform("body",type,Vec3f.ZERO);
            Vec3f body=(Vec3f)s.original.invoke(null,(Supplier<Vec3f>)()->processor.get3DTransform("body",type,Vec3f.ZERO));
            Vec3f arm=(Vec3f)s.original.invoke(null,(Supplier<Vec3f>)()->processor.get3DTransform(part,type,input));
            var old=rotation(body).mul(new Matrix3f().scaling(-1,-1,1)).mul(rotation(arm));
            var current=rotation(adjusted).mul(new Matrix3f().scaling(-1,-1,1)).mul(rotation(actual));
            var a=old.get(new float[9]);var b=current.get(new float[9]);float error=0;for(int i=0;i<9;i++){require(Float.isFinite(a[i])&&Float.isFinite(b[i]),"Nonfinite combat composed basis");error=Math.max(error,Math.abs(a[i]-b[i]));}require(error<.0001f,"Actual corrected native arm changed composed orientation");
            var r=new JsonObject();r.addProperty("part",part);r.addProperty("actorTick",s.mc.player.tickCount);r.addProperty("age",s.age);r.addProperty("nativeSwingProgress",s.api().getSwingProgress());r.addProperty("maxBasisError",error);r.addProperty("bodyBasisChanged",!body.equals(adjusted));r.add("incomingArm",vector(nativeArm));r.add("originalBody",vector(body));r.add("adjustedBody",vector(adjusted));r.add("originalComposedArm",vector(arm));r.add("actualReturnedArm",vector(actual));s.armRows.add(r);
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Combat original source observation failed",e);}
    }
    public static void body(LivingEntity actor,HumanoidModel<?> model,PoseStack pose){var s=active;if(s==null||actor!=s.mc.player||s.phase!=3||s.age>40||!s.seen.add("body:"+actor.tickCount))return;require(s.bodyRows.size()<50,"Combat body evidence bound");var r=new JsonObject();r.addProperty("actorTick",actor.tickCount);r.addProperty("age",s.age);r.addProperty("nativeSwingProgress",s.api().getSwingProgress());r.addProperty("nativeUsingItem",actor.isUsingItem());r.add("body",angles(model.body));r.add("rightArm",angles(model.rightArm));r.add("leftArm",angles(model.leftArm));r.add("rightLeg",angles(model.rightLeg));r.add("leftLeg",angles(model.leftLeg));var matrix=new JsonArray();for(float f:pose.last().pose().get(new float[16])){require(Float.isFinite(f),"Nonfinite native body draw matrix");matrix.add(f);}r.add("actualBodyDrawMatrix",matrix);s.bodyRows.add(r);}
    private static JsonArray angles(net.minecraft.client.model.geom.ModelPart p){return vector(new Vec3f(p.xRot,p.yRot,p.zRot));}
    private static JsonArray vector(Vec3f v){var a=new JsonArray();for(float f:new float[]{v.getX(),v.getY(),v.getZ()}){require(Float.isFinite(f),"Nonfinite native pose");a.add(f);}return a;}
    private static Matrix3f rotation(Vec3f v){return new Matrix3f().rotation(new Quaternionf().rotationZYX(v.getZ(),v.getY(),v.getX()));}
    private void spawnTarget(Fixture fixture){
        var p=actor();var w=p.serverLevel();boolean elevated=fixture.pitch<0;
        if(elevated){targetSupport=new net.minecraft.core.BlockPos(40,floor+1,-8);require(w.getBlockState(targetSupport).isAir()&&w.getFluidState(targetSupport).isEmpty()&&w.getBlockEntity(targetSupport)==null,"Combat target support refuses occupied cell");row.addProperty("declaredSupport",targetSupport.toShortString());require(w.setBlockAndUpdate(targetSupport,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()),"Combat target support placement refused");}
        var target=EntityType.HUSK.create(w);require(target!=null,"Native husk fixture creation failed");
        target.setNoAi(true);target.setPersistenceRequired();target.setCustomName(Component.literal("Skyweave moving combat target"));target.moveTo(40.5,floor+(elevated?2:1),-7.25,180,0);
        require(w.noCollision(target),"Combat target fixture intersects existing collision");require(w.addFreshEntity(target),"Native target publication refused");
        targetUuid=target.getUUID();targetId=target.getId();targetHealthBefore=target.getHealth();require(targetHealthBefore>12&&target.getMainHandItem().isEmpty()&&target.getOffhandItem().isEmpty(),"Unexpected native husk health/held equipment");target.getArmorSlots().forEach(stack->require(stack.isEmpty(),"Unexpected native target armor"));
        attackPitch=elevated?(float)-Math.toDegrees(Math.atan2(target.getEyeY()-.1-p.getEyeY(),1.25)):0;
        p.connection.teleport(40.5,floor+1,-8.5,0,attackPitch);
        row.addProperty("nativeTargetUUID",targetUuid.toString());row.addProperty("nativeTargetId",targetId);row.addProperty("nativeTargetHealthBefore",targetHealthBefore);row.addProperty("declaredNativeAimPitch",attackPitch);row.addProperty("nativeInitialTargetNBT",target.saveWithoutId(new net.minecraft.nbt.CompoundTag()).toString());
    }
    private void damaged(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event){
        if(active!=this||targetUuid==null||row==null||event.getEntity().level().isClientSide||!event.getEntity().getUUID().equals(targetUuid))return;
        require(mc.getSingleplayerServer().isSameThread()&&event.getSource().getEntity()==actor(),"Target damage has foreign authority/source");
        var r=new JsonObject();r.addProperty("targetUUID",targetUuid.toString());r.addProperty("attackerUUID",actor().getUUID().toString());r.addProperty("damageType",event.getSource().getMsgId());r.addProperty("originalDamage",event.getOriginalDamage());r.addProperty("healthDamage",event.getNewDamage());r.addProperty("targetHealthAtPost",event.getEntity().getHealth());r.addProperty("serverActorMovementAtDamage",actor().position().distanceTo(start));r.addProperty("serverGameTime",actor().serverLevel().getGameTime());row.getAsJsonArray("nativeDamage").add(r);
    }
    private LivingEntity target(){var entity=actor().serverLevel().getEntity(targetUuid);require(entity instanceof net.minecraft.world.entity.monster.Husk&&entity.getId()==targetId&&entity.isAlive(),"Exact live native target missing/replaced");return (LivingEntity)entity;}
    private void checkDamage(){
        var target=target();var damage=row.getAsJsonArray("nativeDamage");targetHealthAfter=target.getHealth();if(expectsDamage()){require(damage.size()==1,"Expected one original native target damage event");float amount=damage.get(0).getAsJsonObject().get("healthDamage").getAsFloat();require(amount>0&&targetHealthAfter>0&&Math.abs(targetHealthBefore-amount-targetHealthAfter)<.0001f,"Native target health delta differs from actual damage");require(row.getAsJsonArray("actualClientHitTargetUUIDs").size()==1&&row.getAsJsonArray("actualClientHitTargetUUIDs").get(0).getAsString().equals(targetUuid.toString()),"Native client targeted a foreign entity");}else require(damage.isEmpty()&&targetHealthAfter==targetHealthBefore&&!row.has("actualClientHitTargetUUIDs"),"Cancelled native windup dealt damage or executed selection");row.addProperty("nativeTargetHealthAfter",targetHealthAfter);row.addProperty("nativeFinalTargetNBT",target.saveWithoutId(new net.minecraft.nbt.CompoundTag()).toString());
    }
    private void retireTarget(){
        if(transitionMode){require(actor().getInventory().selected==0,"Native server hotbar reset not observed");row.addProperty("nativeServerSelectedAfterReset",actor().getInventory().selected);}
        var target=target();require(target.getHealth()==targetHealthAfter,"Target changed after native damage readback");target.discard();require(actor().serverLevel().getEntity(targetUuid)==null,"Exact unpaid target retirement failed");
        if(targetSupport!=null){var w=actor().serverLevel();require(w.getBlockState(targetSupport).equals(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState())&&w.getBlockEntity(targetSupport)==null,"Combat support changed before retirement");require(w.setBlockAndUpdate(targetSupport,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState())&&w.getBlockState(targetSupport).isAir(),"Exact unpaid support retirement failed");}
        quiet();row.addProperty("exactUnpaidTargetAndSupportRetired",true);
    }
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Combat actor unavailable");return p;}
    private void empty(){var p=actor();require(p.getInventory().isEmpty()&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Combat refuses prior item/cursor custody");}
    private void baseline(){var p=actor();require(p.getHealth()==health&&p.totalExperience==xp&&p.getFoodData().getFoodLevel()==food,"Combat actor health/XP/food changed");}
    private void quiet(){var p=actor();var a=new AABB(20,floor-2,-30,70,floor+15,20);require(p.serverLevel().getEntitiesOfClass(ItemEntity.class,a).isEmpty()&&p.serverLevel().getEntitiesOfClass(PackageEntity.class,a).isEmpty(),"Combat fixture has foreign drops/packages");if(hitMode)require(p.serverLevel().getEntitiesOfClass(LivingEntity.class,a).stream().allMatch(e->e==p||e.getUUID().equals(targetUuid)),"Combat refuses a foreign living target");}
    private String tag(ItemStack s){return s.save(actor().registryAccess()).toString();}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access action){return CompletableFuture.runAsync(()->{try{access.check();action.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    private void capture()throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Combat capture dimensions");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Combat capture bytes");Files.write(output.resolve("combat-"+fixtures.get(index).id+".jpg"),bytes.toByteArray(),StandardOpenOption.CREATE_NEW);}}
    void close(){if(ownsMove){mc.options.keyRight.setDown(false);ownsMove=false;}if(hitMode)net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(damageListener);if(active==this)active=null;RENDER.remove();}
    private static void require(boolean test,String message){if(!test)throw new IllegalStateException(message);}
}
