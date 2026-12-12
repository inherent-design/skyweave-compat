/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Exact own interrupted184 setup retirement, never a gameplay repair/refund or generic world cleanup. */
final class CombatInterruptedRecovery {
    final JsonObject report=new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final CompoundTag savedActor,savedTarget;
    private final UUID actorId,targetId;
    private final BlockPos support;
    private final Vec3 originalPosition;
    private final float originalYaw,originalPitch;
    private CompletableFuture<Void> pending;
    private int phase,age,retiredRuntimeId;
    boolean complete;
    CombatInterruptedRecovery(Minecraft mc,int floor,LanternPhysicsReview.Access access,JsonObject declaration)throws Exception{
        this.mc=mc;this.access=access;require(Boolean.getBoolean("skyweave_compat.probe.combatRecover184"),"Explicit combat184 recovery admission missing");
        JsonObject state=read(declaration,"state"),source=read(declaration,"report"),original=read(declaration,"originalActor");
        require(source.get("failure").getAsString().equals("java.lang.IllegalStateException: Combat native binding has an unreviewed registered overlap"),"Recovery source failure differs");var cases=source.getAsJsonObject("combatComposition").getAsJsonArray("cases");require(cases.size()==2,"Prior component count differs");var first=cases.get(0).getAsJsonObject();require(first.get("nativeStarts").getAsInt()==1&&first.get("nativeExecutions").getAsInt()==0&&first.getAsJsonArray("nativeDamage").isEmpty()&&first.get("initialFullInventory").equals(first.get("finalFullInventory"))&&first.get("nativeAttackLayerRetired").getAsBoolean()&&first.get("nativeClientTargetRetired").getAsBoolean(),"Prior hotbar component did not qualify/retire");var last=cases.get(1).getAsJsonObject();require(last.get("id").getAsString().equals("hand-swap-early-cancel")&&!last.has("replacementNativeKey"),"Unqualified combat184 interruption boundary");
        savedActor=TagParser.parseTag(state.get("actorFullNBT").getAsString());savedTarget=TagParser.parseTag(state.get("targetFullNBT").getAsString());actorId=savedActor.getUUID("UUID");targetId=savedTarget.getUUID("UUID");
        var published=TagParser.parseTag(last.get("nativeInitialTargetNBT").getAsString());var initial=TagParser.parseTag("{Inventory:"+last.get("initialFullInventory").getAsString()+"}").getList("Inventory",Tag.TAG_COMPOUND);require(initial.size()==3&&savedActor.getList("Inventory",Tag.TAG_COMPOUND).equals(initial)&&savedTarget.getString("CustomName").equals(published.getString("CustomName"))&&savedTarget.getBoolean("NoAI")&&savedTarget.getList("ArmorItems",Tag.TAG_COMPOUND).equals(published.getList("ArmorItems",Tag.TAG_COMPOUND))&&savedTarget.getList("HandItems",Tag.TAG_COMPOUND).equals(published.getList("HandItems",Tag.TAG_COMPOUND)),"Saved184 custody differs from exact declared initial fixture");
        require(actorId.equals(UUID.fromString("380df991-f603-344c-a090-369bad2a924a"))&&targetId.toString().equals(last.get("nativeTargetUUID").getAsString())&&state.get("nativeSwordWear").getAsInt()==0&&savedTarget.getFloat("Health")==20,"Recovery saved identity/outcome differs");
        require(savedActor.getFloat("Health")==20&&savedActor.getInt("XpTotal")==63&&savedActor.getInt("playerGameType")==0&&savedActor.getInt("SelectedItemSlot")==0&&savedActor.getInt("foodLevel")==20,"Saved combat184 actor baseline differs");
        require(original.get("health").getAsFloat()==20&&original.get("totalXP").getAsInt()==63&&original.get("mode").getAsInt()==1&&original.get("selected").getAsInt()==0&&original.get("inventory").getAsString().equals("[]"),"Original pre184 actor provenance differs");
        var tag=TagParser.parseTag("{Pos:"+original.get("position").getAsString()+",Rotation:"+original.get("rotation").getAsString()+"}");originalPosition=position(tag);var rotation=tag.getList("Rotation",Tag.TAG_FLOAT);originalYaw=rotation.getFloat(0);originalPitch=rotation.getFloat(1);
        support=new BlockPos(40,floor+1,-8);require(state.get("support").getAsString().equals(support.toShortString())&&state.get("savedSupport").getAsString().equals("minecraft:stone"),"Recovery source support differs");
        report.add("sourceDeclaration",declaration.deepCopy());report.addProperty("scope","Only exact native184 fullsavedinventory/actor/targetUUID+typedNoAI/equipment/health/position/support proof before unpaidfixture retirement. No heal, item refund, guessed cargo, unknown entity deletion or gameplay recovery claim.");
    }
    private static JsonObject read(JsonObject declaration,String key)throws Exception{var path=Path.of(declaration.get(key+"Path").getAsString());byte[]bytes=Files.readAllBytes(path);require(bytes.length<2*1024*1024&&HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(declaration.get(key+"SHA256").getAsString()),"Combat recovery source bytes differ: "+key);return JsonParser.parseString(new String(bytes,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();}
    boolean tick()throws Exception{if(complete)return true;access.check();if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(phase==0){require(mc.screen==null&&!mc.player.isUsingItem()&&!mc.options.keyRight.isDown()&&!mc.options.keyUse.isDown()&&!mc.options.keyAttack.isDown()&&mc.player.getInventory().selected==0,"Recovery refuses foreign input/UI/slot");pending=CompletableFuture.runAsync(()->{try{retire();}catch(Exception e){throw new IllegalStateException("Exact interrupted184 recovery refused",e);}},mc.getSingleplayerServer());phase=1;return false;}
        require(++age<160,"Exact combat recovery client projection timed out");if(age<20||!mc.player.getInventory().isEmpty()||mc.gameMode.getPlayerMode()!=GameType.CREATIVE||mc.player.position().distanceToSqr(originalPosition)>.0001||mc.level.getEntity(retiredRuntimeId)!=null||!mc.level.getBlockState(support).isAir())return false;require(mc.player.getInventory().selected==0&&!mc.player.isUsingItem(),"Recovered client slot/use differs");report.addProperty("nativeClientRetirementAndOriginalActorProjected",true);report.addProperty("complete",true);complete=true;return true;
    }
    private void retire()throws Exception{access.check();ServerPlayer player=mc.getSingleplayerServer().getPlayerList().getPlayer(actorId);require(player!=null&&player.isAlive()&&player.getHealth()==20&&player.totalExperience==63&&player.getFoodData().getFoodLevel()==20&&player.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&player.getInventory().selected==0&&player.position().distanceToSqr(position(savedActor))<.0001,"Live recovery actor differs from saved184");
        require(player.containerMenu==player.inventoryMenu&&player.containerMenu.getCarried().isEmpty()&&!player.isUsingItem()&&player.getInventory().save(new ListTag()).equals(savedActor.getList("Inventory",Tag.TAG_COMPOUND)),"Live exact184 fullinventory/cursor/use differs");
        var world=player.serverLevel();var entity=world.getEntity(targetId);require(entity instanceof Husk&&entity.getType()==EntityType.HUSK&&entity.isAlive(),"Exact interrupted target missing/replaced");var husk=(Husk)entity;var current=husk.saveWithoutId(new CompoundTag());require(husk.isNoAi()&&husk.isPersistenceRequired()&&husk.getHealth()==20&&husk.position().distanceToSqr(position(savedTarget))<.0001&&current.getString("CustomName").equals(savedTarget.getString("CustomName")),"Live interrupted target type/health/position differs");
        for(String key:List.of("ArmorItems","HandItems","active_effects","ActiveEffects"))require(current.getList(key,Tag.TAG_COMPOUND).equals(savedTarget.getList(key,Tag.TAG_COMPOUND)),"Recovery target custody/effects differs: "+key);
        var area=new AABB(20,support.getY()-3,-30,70,support.getY()+14,20);require(world.getEntitiesOfClass(ItemEntity.class,area).isEmpty()&&world.getEntitiesOfClass(com.simibubi.create.content.logistics.box.PackageEntity.class,area).isEmpty()&&world.getEntitiesOfClass(LivingEntity.class,area).stream().allMatch(e->e==player||e==husk),"Recovery refuses foreign actor/drop/package");
        require(world.getBlockState(support).equals(Blocks.STONE.defaultBlockState())&&world.getBlockEntity(support)==null,"Exact interrupted support differs");
        report.addProperty("exactNativeInventoryBeforeRetirement",player.getInventory().save(new ListTag()).toString());report.addProperty("exactNativeTargetBeforeRetirement",current.toString());report.addProperty("nativeActorBeforeMode",player.gameMode.getGameModeForPlayer().getName());retiredRuntimeId=husk.getId();husk.discard();require(world.getEntity(targetId)==null,"Own interrupted target retirement failed");
        for(int slot:new int[]{0,1,40})player.getInventory().setItem(slot,ItemStack.EMPTY);require(player.getInventory().isEmpty(),"Unknown recovery inventory remains");require(world.setBlockAndUpdate(support,Blocks.AIR.defaultBlockState())&&world.getBlockState(support).isAir(),"Own interrupted support retirement failed");player.inventoryMenu.broadcastChanges();player.setGameMode(GameType.CREATIVE);player.connection.teleport(originalPosition.x,originalPosition.y,originalPosition.z,originalYaw,originalPitch);require(player.getHealth()==20&&player.totalExperience==63&&player.getFoodData().getFoodLevel()==20,"Recovery changed actor health/XP/food");report.addProperty("exactUnpaid184FixturesRetired",true);report.addProperty("noDamageOrItemRefund",true);report.addProperty("noHeal",true);
    }
    private static Vec3 position(CompoundTag nbt){var p=nbt.getList("Pos",Tag.TAG_DOUBLE);require(p.size()==3,"Native recovery position missing");return new Vec3(p.getDouble(0),p.getDouble(1),p.getDouble(2));}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
}
