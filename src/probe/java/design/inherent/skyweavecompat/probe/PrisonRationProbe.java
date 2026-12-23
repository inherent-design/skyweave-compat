/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.world.GeneratedActions;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

import static net.minecraft.world.InteractionHand.*;

/** Server half of the hand loop. The embedded connection has no network
 * tick pump. Advance it once per server tick while observing real item use. */
final class PrisonRationProbe {
    private final JourneyPlayer actor;
    private final ServerLevel level;
    private final BlockHitResult hit;
    private final BlockState wall;
    private final BlockPos adjacent;
    private final JsonArray rows=new JsonArray();
    private JsonObject row;
    private int index,started,duration,sequence;
    private InteractionHand hand;
    private ItemStack input;
    private ThrownPotion projectile;
    private final JsonObject water=new JsonObject();
    private BlockState original,lit,floor;
    private BlockPos feet;
    private int impacts,cooldownWait;
    private boolean floorHit,waterDone;
    private static final List<String> MEALS=List.of("minecraft:bread","minecraft:mushroom_stew",
            "minecraft:carrot","kaleidoscope_cookery:dumpling");
    private static final List<net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion>> SPLASH=
            List.of(Potions.FIRE_RESISTANCE,Potions.WATER_BREATHING,Potions.NIGHT_VISION,Potions.SWIFTNESS);

    PrisonRationProbe(JourneyPlayer actor,BlockPos pos,JsonObject report) {
        this.actor=actor;
        level=actor.serverLevel();
        var face=Direction.getNearest(actor.getX()-pos.getX()-.5,0,actor.getZ()-pos.getZ()-.5);
        hit=new BlockHitResult(Vec3.atCenterOf(pos).relative(face,.5),face,pos,false);
        wall=level.getBlockState(pos);
        adjacent=pos.relative(face);
        report.add("consumables",rows);
        report.add("waterSplash",water);
        report.addProperty("protectedWall",pos.toShortString());
        actor.endArrangement();
        actor.getInventory().selected=1;
        require(!wall.isAir() && actor.canInteractWithBlock(pos,1) && level.getBlockState(adjacent).isAir(),
                "wall and clear adjacent space");
        require(actor.getMainHandItem().isEmpty() && actor.getOffhandItem().isEmpty(),"empty fixture hands");
        deny(MAIN_HAND,Items.WATER_BUCKET);
        deny(OFF_HAND,Items.OAK_PLANKS);
        report.addProperty("placementControls",true);
        // Keep the cooldown in place. Normal ticks must expire it before
        // the later positive throws can succeed.
        var splash=PotionContents.createItemStack(Items.SPLASH_POTION,Potions.SWIFTNESS);
        actor.setItemInHand(OFF_HAND,splash);
        actor.getCooldowns().addCooldown(Items.SPLASH_POTION,3);
        require(actor.gameMode.useItem(actor,level,splash,OFF_HAND)==InteractionResult.PASS
                && actor.getOffhandItem().is(Items.SPLASH_POTION) && splash.getCount()==1
                && level.getEntitiesOfClass(ThrownPotion.class,actor.getBoundingBox().inflate(2),
                        p->p.getOwner()==actor).isEmpty(),"cooldown refused splash");
        actor.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        report.addProperty("cooldownControl",true);
    }

    private void require(boolean ok,String name) {
        if (!ok) throw new IllegalStateException("consumable "+index+" "+name);
    }

    private void unchanged() {
        require(level.getBlockState(hit.getBlockPos())==wall && level.getBlockState(adjacent).isAir()
                && actor.containerMenu==actor.inventoryMenu,"wall and adjacent space unchanged");
    }

    private void deny(InteractionHand tested,Item item) {
        var stack=new ItemStack(item);
        actor.setItemInHand(tested,stack);
        require(!actor.gameMode.useItemOn(actor,level,stack,tested,hit).consumesAction(),"placement rejected");
        var canceled=new java.util.concurrent.atomic.AtomicBoolean();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem>
                witness=event->{
                    if (event.getEntity()==actor && event.getHand()==tested) canceled.set(event.isCanceled());
                };
        var bus=net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST,true,witness);
        try {
            require(!actor.gameMode.useItem(actor,level,stack,tested).consumesAction() && canceled.get(),
                    "air placement rejected");
        } finally { bus.unregister(witness); }
        unchanged();
        require(actor.getItemInHand(tested).is(item) && stack.getCount()==1,"placement costs nothing");
        actor.setItemInHand(tested,ItemStack.EMPTY);
    }

    // Use a unit from an actual resolved chest roll. No guessed components.
    private ItemStack roll(String table,String item) {
        var key=ResourceKey.create(Registries.LOOT_TABLE,PrisonContent.id("rooms/"+table));
        var loot=level.getServer().reloadableRegistries().getLootTable(key);
        var params=new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,actor.position())
                .create(LootContextParamSets.CHEST);
        for (long seed=42;seed<106;seed++) for (var stack:loot.getRandomItems(params,seed)) {
            if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(item)) continue;
            row.addProperty("loot",key.location().toString());
            row.addProperty("seed",seed);
            return stack.copyWithCount(1);
        }
        throw new IllegalStateException("No "+item+" in native rolls from "+key);
    }

    private ItemStack sample() {
        if (index<4) return switch (index) {
            case 1 -> new ItemStack(Items.MUSHROOM_STEW);
            case 2 -> new ItemStack(Items.CARROT);
            default -> roll("food",MEALS.get(index));
        };
        if (index<8) {
            var stack=roll("medical","minecraft:potion");
            require(stack.getOrDefault(DataComponents.POTION_CONTENTS,PotionContents.EMPTY).is(Potions.HEALING),
                    "medical Healing I");
            return stack;
        }
        return PotionContents.createItemStack(Items.SPLASH_POTION,SPLASH.get(index-8));
    }

    private void start(int tick) {
        started=tick;
        row=new JsonObject();
        rows.add(row);
        row.addProperty("start",tick);
        hand=(index&1)==0 ? MAIN_HAND : OFF_HAND;
        boolean aimed=(index&2)!=0;
        row.addProperty("hand",hand.name());
        row.addProperty("target",aimed ? "wall" : "air");
        input=sample();
        row.addProperty("item",BuiltInRegistries.ITEM.getKey(input.getItem()).toString());
        require(actor.getMainHandItem().isEmpty() && actor.getOffhandItem().isEmpty() && !actor.isUsingItem(),
                "fresh action");
        actor.setItemInHand(hand,input.copy());
        if (index<4) {
            require(input.has(DataComponents.FOOD),"food component");
            actor.getFoodData().setFoodLevel(4);
        } else if (index<8) {
            actor.getFoodData().setFoodLevel(8);
            actor.setHealth(6);
        }
        if (index>=8) {
            var effect=SPLASH.get(index-8).value().getEffects().getFirst().getEffect();
            row.addProperty("potion",SPLASH.get(index-8).getRegisteredName());
            require(!actor.hasEffect(effect) && !actor.getCooldowns().isOnCooldown(Items.SPLASH_POTION),
                    "new effect and expired cooldown");
        }
        if (aimed) {
            for (var tried:InteractionHand.values()) {
                var result=actor.gameMode.useItemOn(actor,level,actor.getItemInHand(tried),tried,hit);
                row.addProperty(tried.name(),result.name());
                require(result==InteractionResult.PASS,"native hand fallback");
                if (tried==hand) break;
            }
            require(ItemStack.matches(actor.getItemInHand(hand),input),"target did not consume");
            unchanged();
        }
        var delta=hit.getLocation().subtract(actor.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=aimed ? (float)Math.toDegrees(Math.atan2(-delta.y,delta.horizontalDistance())) : 85;
        actor.connection.handleUseItem(new ServerboundUseItemPacket(hand,++sequence,yaw,pitch));
        duration=input.getUseDuration(actor);
        row.addProperty("duration",duration);
        if (index<8) {
            require(duration>0 && actor.isUsingItem() && actor.getUsedItemHand()==hand
                    && actor.getUseItemRemainingTicks()==duration,"native use started");
        } else {
            var thrown=level.getEntitiesOfClass(ThrownPotion.class,actor.getBoundingBox().inflate(2),p->p.getOwner()==actor);
            require(thrown.size()==1 && actor.getItemInHand(hand).isEmpty(),"single paid splash");
            projectile=thrown.getFirst();
            require(ItemStack.matches(projectile.getItem(),input),"projectile contents");
            row.addProperty("projectile",projectile.getUUID().toString());
        }
    }

    // Observe the actual collision. A miss that leaves a candle lit tells us
    // nothing about the block guard, even if the player got wet.
    void impact(ProjectileImpactEvent event) {
        if (waterDone || projectile==null || event.getProjectile()!=projectile) return;
        water.addProperty("impacts",++impacts);
        water.addProperty("canceled",event.isCanceled());
        water.addProperty("fireAtImpact",actor.getRemainingFireTicks());
        water.addProperty("litAtImpact",level.getBlockState(adjacent)==lit);
        if (event.getRayTraceResult() instanceof BlockHitResult hit) {
            water.addProperty("hit",hit.getBlockPos().toShortString());
            water.addProperty("face",hit.getDirection().name());
            floorHit=!event.isCanceled() && hit.getDirection()==Direction.UP && hit.getBlockPos().equals(feet.below())
                    && actor.isOnFire() && actor.getRemainingFireTicks()>16 && !actor.isInWaterRainOrBubble()
                    && actor.blockPosition().equals(feet) && level.getBlockState(adjacent)==lit;
        }
    }

    // Disposable maintenance writer only. The clear mark position beside
    // the actor is one of the four horizontal neighbours of the splash.
    private boolean waterStep(int tick) {
        actor.connection.tick();
        if (projectile==null) {
            if (actor.getCooldowns().isOnCooldown(Items.SPLASH_POTION)) {
                require(++cooldownWait<=4,"cooldown expired on native ticks");
                return false;
            }
            unchanged();
            feet=actor.blockPosition();
            floor=level.getBlockState(feet.below());
            original=level.getBlockState(adjacent);
            lit=Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT,true);
            require(feet.getY()==adjacent.getY() && feet.distManhattan(adjacent)==1 && !actor.isOnFire()
                    && !actor.isInWaterRainOrBubble() && actor.getMainHandItem().isEmpty()
                    && actor.getOffhandItem().isEmpty() && !actor.isUsingItem(),"dry test position");
            require(!GeneratedActions.recorded(level,adjacent) && level.getBlockEntity(adjacent)==null
                    && lit.canSurvive(level,adjacent) && level.setBlock(adjacent,lit,Block.UPDATE_CLIENTS)
                    && level.getBlockState(adjacent)==lit,"temporary candle on unclaimed air");
            started=tick;
            water.addProperty("actor",actor.getUUID().toString());
            water.addProperty("feet",feet.toShortString());
            water.addProperty("candle",adjacent.toShortString());
            water.addProperty("hand",OFF_HAND.name());
            water.addProperty("start",tick);
            actor.setRemainingFireTicks(80);
            var bottle=PotionContents.createItemStack(Items.SPLASH_POTION,Potions.WATER);
            actor.setItemInHand(OFF_HAND,bottle.copy());
            actor.connection.handleUseItem(new ServerboundUseItemPacket(OFF_HAND,++sequence,0,90));
            var thrown=level.getEntitiesOfClass(ThrownPotion.class,actor.getBoundingBox().inflate(2),
                    p->p.getOwner()==actor);
            water.addProperty("projectiles",thrown.size());
            water.addProperty("remaining",actor.getOffhandItem().getCount());
            require(thrown.size()==1 && actor.getOffhandItem().isEmpty(),"one paid water splash");
            projectile=thrown.getFirst();
            require(ItemStack.matches(projectile.getItem(),bottle),"native water contents");
            water.addProperty("potion",projectile.getItem().get(DataComponents.POTION_CONTENTS)
                    .potion().orElseThrow().getRegisteredName());
            water.addProperty("projectile",projectile.getUUID().toString());
            return false;
        }
        water.addProperty("elapsed",tick-started);
        water.addProperty("removed",projectile.isRemoved());
        water.addProperty("fireAfter",actor.getRemainingFireTicks());
        water.addProperty("litAfter",level.getBlockState(adjacent)==lit);
        require(level.getBlockState(adjacent)==lit && level.getBlockState(feet.below())==floor
                && level.getBlockState(hit.getBlockPos())==wall,"water preserved fixtures");
        if (!projectile.isRemoved() && tick-started<16) return false;
        require(impacts==1 && floorHit && projectile.isRemoved() && !actor.isOnFire()
                && actor.getRemainingFireTicks()<=0 && actor.getOffhandItem().isEmpty(),"native water impact");
        require(level.setBlock(adjacent,original,Block.UPDATE_CLIENTS) && level.getBlockState(adjacent)==original,
                "restore clear mark position");
        unchanged();
        water.addProperty("restored",true);
        projectile=null;
        return true;
    }

    boolean step(int tick) {
        if (!waterDone) {
            waterDone=waterStep(tick);
            return false;
        }
        if (row==null) {
            start(tick);
            return false;
        }
        actor.connection.tick();
        int age=tick-started;
        row.addProperty("elapsed",age);
        unchanged();
        var remaining=actor.getItemInHand(hand);
        if (index<8) {
            row.addProperty("remaining",actor.getUseItemRemainingTicks());
            if (age<duration) {
                require(actor.isUsingItem() && ItemStack.matches(remaining,input),"no early debit");
                return false;
            }
            require(!actor.isUsingItem(),"finished on time");
            row.addProperty("hunger",actor.getFoodData().getFoodLevel());
            row.addProperty("health",actor.getHealth());
            row.addProperty("returned",remaining.toString());
            row.addProperty("returnCount",remaining.getCount());
            if (!remaining.isEmpty()) row.addProperty("returnItem",BuiltInRegistries.ITEM.getKey(remaining.getItem()).toString());
            if (index<4) {
                require(actor.getFoodData().getFoodLevel()>4,"meal restored hunger");
                require(index==1 ? remaining.is(Items.BOWL) && remaining.getCount()==1 : remaining.isEmpty(),
                        "one meal consumed with native remainder");
            } else {
                require(remaining.is(Items.GLASS_BOTTLE) && remaining.getCount()==1 && actor.getHealth()>=10,
                        "healing and one bottle");
            }
            if (!remaining.isEmpty()) {
                require(actor.getInventory().getItem(9+index).isEmpty(),"empty return slot");
                actor.setItemInHand(hand,ItemStack.EMPTY);
                actor.getInventory().setItem(9+index,remaining);
            }
        } else {
            if (!projectile.isRemoved() && age<16) return false;
            var effect=SPLASH.get(index-8).value().getEffects().getFirst().getEffect();
            require(projectile.isRemoved() && actor.hasEffect(effect) && remaining.isEmpty(),"native splash effect");
            row.addProperty("returnCount",remaining.getCount());
            row.addProperty("effectTicks",actor.getEffect(effect).getDuration());
        }
        row.addProperty("passed",true);
        row=null;
        return ++index==12;
    }
}
