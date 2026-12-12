/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Native damage/use/attribute component journey. No replacement damage, movement, or pose logic. */
public final class ShieldSpecialistReview {
    private static volatile ShieldSpecialistReview active;
    private static final List<String> ITEMS = List.of("minecraft:shield", "kaleidoscope_cookery:stockpot_lid", "artifacts:umbrella");
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final int floor;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final JsonArray impacts = new JsonArray(), descentRows = new JsonArray();
    private final JsonArray accountingFailures = new JsonArray();
    private final JsonObject recovery;
    private CompletableFuture<Void> pending;
    private JsonObject row;
    private ItemStack issued, expected;
    private UUID sourceEntity;
    private int phase, index, age, ticks, lastSampleTick = -1, passiveRows, defensiveRows, resumedRows;
    private boolean ownsUse, done, mobSpawning;
    private volatile boolean serverReady, landed;
    private float health, yaw, pitch;
    private int xp;
    private double ordinaryGravity;
    private Vec3 position;
    private GameType mode;
    private HumanoidArm arm;
    private CameraType camera;
    private Difficulty difficulty;
    private boolean recoveryApplied, observingImpact;
    private Vec3 recoveryPosition;
    private GameType recoveryMode;

    ShieldSpecialistReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output, JsonObject recovery) {
        this.mc=mc;this.floor=floor;this.access=access;this.output=output;
        this.recovery=recovery;
        require(active==null&&Boolean.getBoolean("skyweave_compat.probe.nativeUseSpecialist") && mc.getSingleplayerServer()!=null, "Explicit integrated specialist fixture required");
        for(var e:java.util.Map.of("artifacts","13.2.5","kaleidoscope_cookery","1.7.0-neoforge+mc1.21.1","neoforge","21.1.265").entrySet())
            require(net.neoforged.fml.ModList.get().getModContainerById(e.getKey()).map(m->m.getModInfo().getVersion().toString().equals(e.getValue())).orElse(false),"Specialist provider differs: "+e.getKey());
        report.addProperty("scope","Original Player.hurt mob-source component, four declared damage units, shield/lid/umbrella active blocking and native wear. Native unraised/behind/bypass refusal predicates are queries, not harmful negative attacks. No AI, reach, weapon swing, network attack or projectile interception claim. Umbrella native upright/defensive/released gravity attributes and ten-block native descent/landing; no velocity, gravity, pose or clock writes.");
        report.add("impacts",impacts);report.add("descentRows",descentRows);report.add("accountingFailures",accountingFailures);active=this;
    }

    boolean tick() throws Exception {
        if(done)return true;access.check();require(++ticks<=1800,"Specialist tick bound; preserve interrupted fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(recovery!=null&&!recoveryApplied){
            require(!mc.options.keyUse.isDown()&&!mc.options.keyJump.isDown()&&!mc.options.keyUp.isDown()&&!mc.options.keyDown.isDown(),"Recovery refuses held inputs");
            if(++age<60)return false;recoveryApplied=true;pending=server(this::recoverInterruptedShield);phase=-1;age=0;return false;
        }
        if(phase==-1){require(++age<100,"159 recovery projection timed out");if(!mc.player.getInventory().isEmpty()||mc.gameMode.getPlayerMode()!=recoveryMode||mc.player.position().distanceToSqr(recoveryPosition)>.0001)return false;phase=0;age=0;return false;}
        if(phase==0){
            require(mc.screen==null&&!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Specialist refuses foreign input/use owner");
            position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();mode=mc.gameMode.getPlayerMode();arm=mc.options.mainHand().get();camera=mc.options.getCameraType();
            var before=new JsonObject();before.addProperty("position",position.toString());before.addProperty("yaw",yaw);before.addProperty("pitch",pitch);before.addProperty("mode",mode.getName());before.addProperty("mainArm",arm.name());before.addProperty("camera",camera.name());report.add("actorBefore",before);
            pending=server(()->{empty();quiet();var p=actor();require(!p.getAbilities().flying&&!p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING),"Specialist refuses prior flight/slow-falling owner");health=p.getHealth();xp=p.totalExperience;var s=mc.getSingleplayerServer();difficulty=s.getWorldData().getDifficulty();mobSpawning=s.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
                var config=Class.forName("artifacts.Artifacts").getField("CONFIG").get(null);var items=config.getClass().getField("items").get(config);var umbrella=items.getClass().getField("umbrella").get(items);
                var settings=new JsonObject();for(String name:List.of("isGlider","isShield")){var value=umbrella.getClass().getField(name).get(umbrella);boolean enabled=(boolean)value.getClass().getMethod("get").invoke(value);settings.addProperty(name,enabled);require(enabled,"Native umbrella capability disabled: "+name);}report.add("nativeUmbrellaSettings",settings);
                require(!s.getWorldData().isDifficultyLocked()||difficulty==Difficulty.NORMAL,"Native damage fixture refuses locked non-Normal difficulty");
                s.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,s);s.setDifficulty(Difficulty.NORMAL,false);
                report.addProperty("priorDifficulty",difficulty.getKey());report.addProperty("priorMobSpawning",mobSpawning);report.addProperty("fixtureDifficulty",s.getWorldData().getDifficulty().getKey());
                require(s.getWorldData().getDifficulty()==Difficulty.NORMAL,"Native Normal difficulty did not apply");report.addProperty("healthBefore",health);report.addProperty("xpBefore",xp);
            });phase=1;return false;
        }
        if(phase==1){
            if(index==ITEMS.size()){phase=20;return false;}
            row=new JsonObject();row.addProperty("item",ITEMS.get(index));impacts.add(row);serverReady=false;
            mc.options.mainHand().set(HumanoidArm.RIGHT);mc.options.setCameraType(CameraType.FIRST_PERSON);mc.player.getInventory().selected=0;
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0));
            pending=server(()->{empty();quiet();var p=actor();require(p.getHealth()==health&&p.totalExperience==xp,"Specialist actor health/XP differs");
                p.setGameMode(GameType.SURVIVAL);p.setMainArm(HumanoidArm.RIGHT);p.getInventory().selected=0;p.connection.teleport(10.5,floor+1,-4.5,0,0);
                issued=BuiltInRegistries.ITEM.get(ResourceLocation.parse(ITEMS.get(index))).getDefaultInstance();require(!issued.isEmpty(),"Missing specialist item");
                p.setItemInHand(InteractionHand.MAIN_HAND,issued.copy());p.inventoryMenu.broadcastChanges();
                var h=EntityType.HUSK.create(p.serverLevel());require(h!=null,"Native source entity creation failed");h.setNoAi(true);h.setSilent(true);h.setPos(10.5,floor+1,-2.5);sourceEntity=h.getUUID();require(p.serverLevel().addFreshEntity(h),"Native source entity admission failed");
                row.addProperty("sourceEntity",sourceEntity.toString());row.addProperty("issued",issued.save(p.registryAccess()).toString());
                require(!p.isDamageSourceBlocked(p.damageSources().mobAttack(h)),"Unraised native shield predicate unexpectedly admitted");row.addProperty("unraisedRefused",true);
            });phase=2;age=0;return false;
        }
        if(phase==2){
            require(++age<100,"Specialist equip projection timed out");if(age<30||!ItemStack.matches(mc.player.getMainHandItem(),issued)||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL)return false;
            beginUse();phase=3;age=0;return false;
        }
        if(phase==3){
            require(++age<100,"Native shield warmup timed out");
            if(!serverReady){int observedAge=age;pending=server(()->{var p=actor();var f=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");f.setAccessible(true);int protection=f.getInt(p);
                if(observedAge==1||observedAge==5||observedAge==20||observedAge==60||observedAge==99){if(!row.has("warmup"))row.add("warmup",new JsonArray());var r=new JsonObject();r.addProperty("clientPhaseAge",observedAge);r.addProperty("spawnProtectionCounter",protection);r.addProperty("blocking",p.isBlocking());r.addProperty("useTicks",p.getTicksUsingItem());row.getAsJsonArray("warmup").add(r);}
                serverReady=protection<=0&&p.isBlocking()&&p.getTicksUsingItem()>=6&&ItemStack.matches(p.getUseItem(),issued);});return false;}
            require(mc.player.isUsingItem(),"Client use retired before native impact");
            pending=server(()->{
                var p=actor();var h=husk();require(p.isBlocking()&&p.getHealth()==health&&p.invulnerableTime==0,"Native impact preconditions differ");
                var source=p.damageSources().mobAttack(h);require(p.isDamageSourceBlocked(source),"Front native shield predicate refused");row.addProperty("frontAdmitted",true);
                h.setPos(10.5,floor+1,-6.5);require(!p.isDamageSourceBlocked(p.damageSources().mobAttack(h)),"Behind native shield predicate unexpectedly admitted");row.addProperty("behindRefused",true);
                require(!p.isDamageSourceBlocked(p.damageSources().starve()),"Bypass source unexpectedly blockable");row.addProperty("bypassRefused",true);h.setPos(10.5,floor+1,-2.5);
                int blocked=p.getStats().getValue(Stats.CUSTOM.get(Stats.DAMAGE_BLOCKED_BY_SHIELD));int uses=p.getStats().getValue(Stats.ITEM_USED.get(issued.getItem()));
                expected=issued.copy();if(expected.isDamageableItem())expected.setDamageValue(expected.getDamageValue()+5);
                row.addProperty("expectedAfterImpact",expected.save(p.registryAccess()).toString());row.addProperty("healthBeforeImpact",p.getHealth());row.addProperty("blockedStatBefore",blocked);row.addProperty("useStatBefore",uses);row.addProperty("declaredDamage",4);
                boolean accepted;observingImpact=true;try{accepted=p.hurt(p.damageSources().mobAttack(h),4.0f);}finally{observingImpact=false;}p.inventoryMenu.broadcastChanges();
                row.addProperty("originalHurtReturn",accepted);row.addProperty("declaredDamage",4);row.addProperty("blockedStatBefore",blocked);row.addProperty("blockedStatAfter",p.getStats().getValue(Stats.CUSTOM.get(Stats.DAMAGE_BLOCKED_BY_SHIELD)));
                row.addProperty("useStatBefore",uses);row.addProperty("useStatAfter",p.getStats().getValue(Stats.ITEM_USED.get(issued.getItem())));row.addProperty("damageable",issued.isDamageableItem());row.addProperty("expectedDamageValue",expected.getDamageValue());
                require(p.getHealth()==health&&p.totalExperience==xp,"Native front block changed health/XP");
                require(row.has("nativeBlockTransition"),"Actual native block-container boundary unavailable");var trace=row.getAsJsonObject("nativeBlockTransition");
                require(trace.get("beforeRemainingDamage").getAsFloat()==4&&trace.get("storedBlockedDamage").getAsFloat()==4&&trace.get("afterRemainingDamage").getAsFloat()==0,"Native block-container damage differs");
                int actualStat=p.getStats().getValue(Stats.CUSTOM.get(Stats.DAMAGE_BLOCKED_BY_SHIELD));int nativeReadStat=Math.round(trace.get("eventBlockedDamageAfterApply").getAsFloat()*10);
                require(actualStat==blocked+nativeReadStat,"Observed native statistic differs from actual native getter consumer");
                row.addProperty("semanticExpectedBlockedStat",blocked+40);row.addProperty("semanticBlockedStatMatches",actualStat==blocked+40);
                if(actualStat!=blocked+40){var failure=new JsonObject();failure.addProperty("item",ITEMS.get(index));failure.addProperty("expected",blocked+40);failure.addProperty("actual",actualStat);failure.addProperty("nativeEventGetterAfterApply",trace.get("eventBlockedDamageAfterApply").getAsFloat());accountingFailures.add(failure);}
                require(ItemStack.matches(p.getMainHandItem(),expected),"Native shield wear/components differ; preserve actual fixture");
                row.addProperty("nativeAfterImpact",p.getMainHandItem().save(p.registryAccess()).toString());
            });phase=4;age=0;return false;
        }
        if(phase==4){
            require(++age<100,"Native shield wear projection timed out");if(!ItemStack.matches(mc.player.getMainHandItem(),expected))return false;
            row.addProperty("clientAfterImpact",mc.player.getMainHandItem().save(mc.level.registryAccess()).toString());capture("impact-"+index);endUse();phase=5;age=0;return false;
        }
        if(phase==5){
            require(++age<100,"Native impact use retirement timed out");if(mc.player.isUsingItem())return false;
            pending=server(()->{var p=actor();require(!p.isUsingItem()&&p.getUseItem().isEmpty()&&!p.getCooldowns().isOnCooldown(issued.getItem()),"Native impact cooldown/use still active");
                require(ItemStack.matches(p.getMainHandItem(),expected)&&p.getHealth()==health&&p.totalExperience==xp,"Native impact retirement state differs");otherSlotsEmpty();quiet();var h=husk();require(h.isAlive()&&h.getMainHandItem().isEmpty()&&h.getOffhandItem().isEmpty(),"Declared native source entity differs");h.discard();require(p.serverLevel().getEntity(sourceEntity)==null,"Native source entity retirement failed");
                p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();row.addProperty("fullTypedFixtureRetired",true);row.addProperty("sourceEntityRetired",true);
            });phase=6;return false;
        }
        if(phase==6){if(!mc.player.getInventory().isEmpty())return false;sourceEntity=null;index++;phase=1;return false;}
        if(phase==20){
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            pending=server(()->{empty();quiet();var p=actor();p.connection.teleport(10.5,floor+1,-4.5,0,0);issued=BuiltInRegistries.ITEM.get(ResourceLocation.parse("artifacts:umbrella")).getDefaultInstance();expected=issued.copy();p.setItemInHand(InteractionHand.MAIN_HAND,issued.copy());p.inventoryMenu.broadcastChanges();
            });phase=21;age=0;return false;
        }
        if(phase==21){
            require(++age<100,"Descent umbrella projection timed out");if(age<30||!ItemStack.matches(mc.player.getMainHandItem(),issued))return false;
            pending=server(()->{var p=actor();require(p.onGround()&&!p.isUsingItem()&&!mc.options.keyUse.isDown(),"Descent requires settled native ground");require(p.serverLevel().getBlockState(new net.minecraft.core.BlockPos(10,floor,-5)).is(net.minecraft.world.level.block.Blocks.STONE),"Descent floor differs");
                ordinaryGravity=p.getAttributeValue(Attributes.GRAVITY);require(ordinaryGravity>0&&Double.isFinite(ordinaryGravity),"Invalid native grounded gravity");report.addProperty("ordinaryGravity",ordinaryGravity);p.connection.teleport(10.5,floor+11,-4.5,0,0);});
            phase=22;age=0;lastSampleTick=-1;return false;
        }
        if(phase==22){
            require(++age<160,"Native passive descent timed out");pending=server(()->sampleDescent("upright"));
            if(passiveRows>=8){capture("descent-upright");beginUse();phase=23;age=0;}return false;
        }
        if(phase==23){
            require(++age<80,"Native defensive descent timed out");pending=server(()->sampleDescent("defensive"));
            if(defensiveRows>=3&&mc.player.getTicksUsingItem()>=6){capture("descent-defensive");endUse();phase=24;age=0;}return false;
        }
        if(phase==24){
            require(++age<180,"Native resumed descent/landing timed out");pending=server(()->sampleDescent("released"));
            if(landed){require(resumedRows>=2,"Native resumed glide not observed before landing");phase=25;age=0;}return false;
        }
        if(phase==25){
            if(++age<10)return false;capture("descent-landed");
            pending=server(()->{var p=actor();quiet();otherSlotsEmpty();require(p.onGround()&&p.getHealth()==health&&p.totalExperience==xp&&!p.isUsingItem()&&p.fallDistance==0,"Native landing did not preserve health/XP/retire fall");
                require(Math.abs(p.getAttributeValue(Attributes.GRAVITY)-ordinaryGravity)<1e-8,"Native grounded gravity modifier did not retire");require(ItemStack.matches(p.getMainHandItem(),issued),"Descent changed umbrella components");
                report.addProperty("nativeLandingHealthy",true);report.addProperty("groundedGravityRetired",true);report.addProperty("passiveGravitySamples",passiveRows);report.addProperty("defensiveGravitySamples",defensiveRows);report.addProperty("resumedGravitySamples",resumedRows);
                p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();
            });phase=40;return false;
        }
        if(phase==40){
            if(!mc.player.getInventory().isEmpty())return false;mc.options.mainHand().set(arm);mc.options.setCameraType(camera);
            pending=server(()->{empty();quiet();var p=actor();require(p.getHealth()==health&&p.totalExperience==xp,"Specialist final actor changed");p.setMainArm(arm);p.setGameMode(mode);p.connection.teleport(position.x,position.y,position.z,yaw,pitch);
                var s=mc.getSingleplayerServer();s.setDifficulty(difficulty,false);s.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(mobSpawning,s);require(s.getWorldData().getDifficulty()==difficulty&&s.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)==mobSpawning,"Fixture world policies did not restore");
            });phase=41;age=0;return false;
        }
        if(phase==41){
            require(++age<100,"Specialist restoration projection timed out");if(age<10||mc.gameMode.getPlayerMode()!=mode||mc.player.position().distanceToSqr(position)>.0001||!mc.player.getInventory().isEmpty())return false;
            report.addProperty("status","native_blocking_wear_and_gravity_landing_restored");report.addProperty("noDirectHealthXpStatsVelocityGravityPoseOrClockWrites",true);done=true;close();
            require(accountingFailures.isEmpty(),"Native blocked-damage statistic remains incorrect; specialist fixtures restored");return true;
        }
        throw new IllegalStateException("Unknown specialist phase");
    }
    public static void blockApplied(net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent event,
            net.neoforged.neoforge.common.damagesource.DamageContainer container,float beforeRemaining,float beforeBlocked){
        var s=active;if(s==null||!s.observingImpact||event.getEntity()!=s.actor())return;
        require(!s.row.has("nativeBlockTransition"),"Repeated native block-container application");var r=new JsonObject();
        r.addProperty("beforeRemainingDamage",beforeRemaining);r.addProperty("eventBlockedDamageBeforeApply",beforeBlocked);r.addProperty("storedBlockedDamage",container.getBlockedDamage());
        r.addProperty("afterRemainingDamage",container.getNewDamage());r.addProperty("eventBlockedDamageAfterApply",event.getBlockedDamage());r.addProperty("eventShieldDamageAfterApply",event.shieldDamage());r.addProperty("storedShieldDamage",container.getShieldDamage());s.row.add("nativeBlockTransition",r);
    }
    private void recoverInterruptedShield()throws Exception{
        String sourceSession=recovery.get("sourceSession").getAsString();boolean warmup=sourceSession.equals("0152");require(warmup||sourceSession.equals("0151"),"Unrecognized specialist recovery source");
        var source=net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("packet-sessions/"+sourceSession+"/animation-review-result.json");require(java.nio.file.Files.isRegularFile(source,java.nio.file.LinkOption.NOFOLLOW_LINKS)&&java.nio.file.Files.size(source)<8*1024*1024,"Interrupted report unavailable/bound");
        byte[] bytes=java.nio.file.Files.readAllBytes(source);require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)).equals(recovery.get("reportSha256").getAsString()),"159 report identity differs");
        var original=com.google.gson.JsonParser.parseString(new String(bytes,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();require(original.get("failure").getAsString().endsWith(warmup?"Native shield warmup timed out":"Native blocked-damage accounting differs"),"Interrupted failure differs");
        var state=original.getAsJsonObject("shieldSpecialist");var rows=state.getAsJsonArray("impacts");require(rows.size()==1&&state.getAsJsonArray("descentRows").isEmpty(),"159 phase provenance differs");var issuedRow=rows.get(0).getAsJsonObject();
        require(issuedRow.get("item").getAsString().equals("minecraft:shield")&&issuedRow.get("unraisedRefused").getAsBoolean(),"Interrupted action provenance differs");
        if(warmup)require(state.has("exact159Recovery")&&state.getAsJsonObject("exact159Recovery").get("exactUnpaidWornShieldAndSourceEntityRetired").getAsBoolean()&&!issuedRow.has("originalHurtReturn"),"160 pre-impact/recovery chain differs");
        else require(issuedRow.get("frontAdmitted").getAsBoolean()&&!issuedRow.get("originalHurtReturn").getAsBoolean()&&issuedRow.get("blockedStatAfter").getAsInt()==0,"159 action provenance differs");
        var p=actor();require(p.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a")&&p.getHealth()==state.get("healthBefore").getAsFloat()&&p.totalExperience==state.get("xpBefore").getAsInt()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.getMainArm()==HumanoidArm.RIGHT&&p.getInventory().selected==0,"159 actor provenance differs");
        require(p.onGround()&&Math.abs(p.getY()-(floor+1))<.0001&&Math.abs(p.getX()-10.5)<1.5&&Math.abs(p.getZ()+4.5)<1.5&&!p.isUsingItem()&&p.getUseItem().isEmpty(),"159 native knockback has not settled in declared floor region");otherSlotsEmpty();quiet();
        var item=net.minecraft.nbt.TagParser.parseTag(issuedRow.get(warmup?"issued":"expectedAfterImpact").getAsString());require(p.getMainHandItem().save(p.registryAccess()).equals(item),"Interrupted full shield components differ");
        int expectedBlocked,expectedUses;
        if(warmup){var statsPath=Path.of(recovery.get("savedStats").getAsString());var statsBytes=java.nio.file.Files.readAllBytes(statsPath);require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(statsBytes)).equals(recovery.get("savedStatsSha256").getAsString()),"160 native saved statistics identity differs");
            var stats=com.google.gson.JsonParser.parseString(new String(statsBytes,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("stats");var custom=stats.getAsJsonObject("minecraft:custom");var used=stats.getAsJsonObject("minecraft:used");expectedBlocked=custom!=null&&custom.has("minecraft:damage_blocked_by_shield")?custom.get("minecraft:damage_blocked_by_shield").getAsInt():0;expectedUses=used!=null&&used.has("minecraft:shield")?used.get("minecraft:shield").getAsInt():0;
        }else{expectedBlocked=issuedRow.get("blockedStatAfter").getAsInt();expectedUses=issuedRow.get("useStatAfter").getAsInt();}
        require(p.getStats().getValue(Stats.CUSTOM.get(Stats.DAMAGE_BLOCKED_BY_SHIELD))==expectedBlocked&&p.getStats().getValue(Stats.ITEM_USED.get(p.getMainHandItem().getItem()))==expectedUses,"Interrupted retained native statistics differ");
        sourceEntity=UUID.fromString(issuedRow.get("sourceEntity").getAsString());var h=husk();require(h.isAlive()&&h.isNoAi()&&h.isSilent()&&h.getMainHandItem().isEmpty()&&h.getOffhandItem().isEmpty(),"159 declared source entity differs");
        for(var stack:h.getArmorSlots())require(stack.isEmpty(),"159 unexpected source equipment");require(Math.abs(h.getX()-10.5)<2&&Math.abs(h.getZ()+2.5)<2,"159 source entity left native knockback region");
        var beforePath=Path.of(recovery.get("beforeActor").getAsString());bytes=java.nio.file.Files.readAllBytes(beforePath);require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)).equals(recovery.get("beforeActorSha256").getAsString()),"159 prior actor identity differs");
        var before=net.minecraft.nbt.TagParser.parseTag(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));require(p.getUUID().equals(before.getUUID("UUID"))&&before.getList("Inventory",net.minecraft.nbt.Tag.TAG_COMPOUND).isEmpty()&&before.getInt("playerGameType")==GameType.CREATIVE.getId(),"159 prior actor custody/mode differs");
        var xyz=before.getList("Pos",net.minecraft.nbt.Tag.TAG_DOUBLE);var rot=before.getList("Rotation",net.minecraft.nbt.Tag.TAG_FLOAT);recoveryPosition=new Vec3(xyz.getDouble(0),xyz.getDouble(1),xyz.getDouble(2));recoveryMode=GameType.CREATIVE;
        require(state.getAsJsonObject("actorBefore").get("position").getAsString().equals(recoveryPosition.toString()),"159 prior position differs");
        var server=mc.getSingleplayerServer();require(server.getWorldData().getDifficulty()==Difficulty.NORMAL&&!server.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING),"159 fixture world policy differs");
        h.discard();require(p.serverLevel().getEntity(sourceEntity)==null,"159 exact source retirement failed");sourceEntity=null;p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();p.setGameMode(recoveryMode);p.connection.teleport(recoveryPosition.x,recoveryPosition.y,recoveryPosition.z,rot.getFloat(0),rot.getFloat(1));
        server.setDifficulty(Difficulty.byName(state.get("priorDifficulty").getAsString()),false);server.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(state.get("priorMobSpawning").getAsBoolean(),server);
        var r=new JsonObject();r.addProperty("sourceSession",sourceSession);r.addProperty("sourceReportSha256",recovery.get("reportSha256").getAsString());r.addProperty("exactUnpaidWornShieldAndSourceEntityRetired",true);r.addProperty("priorWorldPoliciesRestored",true);r.addProperty("nativeStatisticsAndHealthXpRetained",true);report.add(warmup?"exact160Recovery":"exact159Recovery",r);
    }

    private void sampleDescent(String stage) throws Exception {
        var p=actor();if(p.tickCount==lastSampleTick)return;lastSampleTick=p.tickCount;
        require(descentRows.size()<240,"Descent evidence bound");require(p.getHealth()==health&&p.totalExperience==xp&&ItemStack.matches(p.getMainHandItem(),issued),"Native descent actor/custody differs");
        boolean glide=(boolean)Class.forName("artifacts.item.UmbrellaItem").getMethod("shouldGlide",net.minecraft.world.entity.LivingEntity.class).invoke(null,p);
        double gravity=p.getAttributeValue(Attributes.GRAVITY);var r=new JsonObject();r.addProperty("stage",stage);r.addProperty("serverActorTick",p.tickCount);r.addProperty("y",p.getY());r.addProperty("velocityY",p.getDeltaMovement().y);r.addProperty("fallDistance",p.fallDistance);r.addProperty("onGround",p.onGround());r.addProperty("using",p.isUsingItem());r.addProperty("shouldGlide",glide);r.addProperty("gravity",gravity);r.addProperty("health",p.getHealth());descentRows.add(r);
        if(stage.equals("upright")&&glide&&Math.abs(gravity-ordinaryGravity*.125)<1e-8)passiveRows++;
        if(stage.equals("defensive")&&p.isUsingItem()&&!glide&&Math.abs(gravity-ordinaryGravity)<1e-8)defensiveRows++;
        if(stage.equals("released")&&glide&&Math.abs(gravity-ordinaryGravity*.125)<1e-8)resumedRows++;
        landed=p.onGround();
    }
    private void beginUse() throws Exception {require(!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Foreign native use owner");mc.options.keyUse.setDown(true);ownsUse=true;var m=Minecraft.class.getDeclaredMethod("startUseItem");m.setAccessible(true);m.invoke(mc);}
    private void endUse(){mc.options.keyUse.setDown(false);ownsUse=false;mc.gameMode.releaseUsingItem(mc.player);}
    private Husk husk(){var e=actor().serverLevel().getEntity(sourceEntity);require(e instanceof Husk,"Declared source entity missing/type changed");return (Husk)e;}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Specialist actor unavailable");return p;}
    private void empty(){require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Specialist requires empty custody");}
    private void otherSlotsEmpty(){var p=actor();require(p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Specialist foreign cursor/menu");for(int i=1;i<p.getInventory().getContainerSize();i++)require(p.getInventory().getItem(i).isEmpty(),"Specialist unexpected other-slot custody");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(5,floor,-8,16,floor+16,22)).isEmpty(),"Specialist refuses nearby item drops");}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task){return CompletableFuture.runAsync(()->{try{access.check();task.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    private void capture(String label)throws Exception{
        try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Specialist screenshot bound");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}
            var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Specialist screenshot bytes bound");java.nio.file.Files.write(output.resolve("specialist-"+label+".jpg"),bytes.toByteArray(),java.nio.file.StandardOpenOption.CREATE_NEW);
        }
    }
    void close(){if(ownsUse){mc.options.keyUse.setDown(false);ownsUse=false;}if(active==this)active=null;}
    private static void require(boolean value,String message){if(!value)throw new IllegalStateException(message);}
}
