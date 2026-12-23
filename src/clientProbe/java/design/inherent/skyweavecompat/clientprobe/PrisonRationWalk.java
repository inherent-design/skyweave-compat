/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.state.PrisonData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Disposable Survival contact fixture. Supply once, then exercise normal input,
 * including empty main hand fallback. Never invoke the item's handler. */
final class PrisonRationWalk {
    private static final BlockPos START=PrisonContactWalk.START;
    private static final BlockPos SPACE=START.south(2), WALL=SPACE.south(), FLOOR=SPACE.below();
    private static final String[] ACTIONS={"deny","eat","drink","splash"};
    private final ItemStack[] inputs={new ItemStack(Items.STONE),new ItemStack(Items.BREAD),
            PotionContents.createItemStack(Items.POTION,Potions.FIRE_RESISTANCE),
            PotionContents.createItemStack(Items.SPLASH_POTION,Potions.WATER_BREATHING)};
    private final UUID actor;
    private final BlockState wall,floor;
    private final CompoundTag ledger;
    private final int[] slots;
    private final JsonObject trace=new JsonObject();
    private final JsonArray actions=new JsonArray();
    private int action,wait,stable,frames;
    private boolean held,swapped,crouching;
    private JsonObject click;
    // The collision observer writes on the server. Only publish copies to the client report.
    private final JsonArray impacts=new JsonArray();
    private final JsonArray consumption=new JsonArray();

    PrisonRationWalk(ServerPlayer player,JsonObject report) {
        actor=player.getUUID();
        var status=PrisonStatusView.observe(player,START,PrisonContactWalk.EXIT,true);
        var level=player.serverLevel();
        var inventory=player.getInventory();
        wall=level.getBlockState(WALL);
        floor=level.getBlockState(FLOOR);
        ledger=progress(player);
        slots=IntStream.range(0,9).filter(i->inventory.getItem(i).isEmpty()).limit(4).toArray();
        require(!status.visited() && wall.is(Blocks.SMOOTH_QUARTZ)
                && BuiltInRegistries.BLOCK.getKey(floor.getBlock()).toString().equals("create:cut_andesite_bricks")
                && level.getBlockState(SPACE).isAir() && player.getOffhandItem().isEmpty() && slots.length==4
                && !player.isUsingItem() && !player.hasEffect(MobEffects.FIRE_RESISTANCE)
                && !player.hasEffect(MobEffects.WATER_BREATHING),"Dirty ration station");
        report.add("rationWalk",trace);
        trace.addProperty("actor",actor.toString());
        trace.addProperty("world",status.world().toString());
        trace.addProperty("provider",status.provider());
        trace.addProperty("wall",BuiltInRegistries.BLOCK.getKey(wall.getBlock()).toString());
        trace.addProperty("floor",BuiltInRegistries.BLOCK.getKey(floor.getBlock()).toString());
        trace.add("actions",actions);
        var supply=new JsonArray();
        trace.add("slots",supply);
        for(int i=0;i<inputs.length;i++) {
            supply.add(slots[i]);
            inventory.setItem(slots[i],inputs[i].copy());
        }
        player.getFoodData().setFoodLevel(3);
        player.getFoodData().setSaturation(0);
        player.inventoryMenu.broadcastChanges();
    }

    private static CompoundTag progress(ServerPlayer player) {
        return PrisonData.get(player.server).save(new CompoundTag(),player.registryAccess());
    }

    void target(PlayerInteractEvent.RightClickBlock event) {
        if(!event.getLevel().isClientSide || !actor.equals(event.getEntity().getUUID()) || click==null)return;
        var attempts=click.getAsJsonArray("attempts");
        if(attempts.size()>=8)return;
        var row=new JsonObject();
        row.addProperty("hand",event.getHand().name());
        row.addProperty("pos",event.getPos().toShortString());
        row.addProperty("face",event.getHitVec().getDirection().name());
        row.addProperty("canceled",event.isCanceled());
        row.addProperty("block",event.getUseBlock().name());
        row.addProperty("use",event.getUseItem().name());
        row.addProperty("sneaking",event.getEntity().isShiftKeyDown());
        row.addProperty("item",BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem()).toString());
        attempts.add(row);
    }

    void consumption(LivingEntityUseItemEvent event,String phase,boolean canceled) {
        if(!(event.getEntity() instanceof ServerPlayer player) || !actor.equals(player.getUUID())
                || consumption.size()>=8)return;
        var row=new JsonObject();
        row.addProperty("phase",phase);
        row.addProperty("tick",player.tickCount);
        row.addProperty("item",BuiltInRegistries.ITEM.getKey(event.getItem().getItem()).toString());
        row.addProperty("duration",event.getDuration());
        row.addProperty("sneaking",player.isShiftKeyDown());
        row.addProperty("canceled",canceled);
        consumption.add(row);
    }

    void impact(ProjectileImpactEvent event) {
        if(!(event.getProjectile() instanceof ThrownPotion potion) || potion.level().isClientSide
                || !(potion.getOwner() instanceof ServerPlayer owner) || !actor.equals(owner.getUUID())
                || impacts.size()>=4)return;
        var row=new JsonObject();
        row.addProperty("projectile",potion.getUUID().toString());
        row.addProperty("tick",owner.tickCount);
        row.addProperty("matching",ItemStack.matches(inputs[3],potion.getItem()));
        row.addProperty("canceled",event.isCanceled());
        if(event.getRayTraceResult() instanceof BlockHitResult hit) {
            row.addProperty("pos",hit.getBlockPos().toShortString());
            row.addProperty("face",hit.getDirection().name());
            row.addProperty("distance",owner.distanceTo(potion));
        }
        impacts.add(row);
    }

    private char symbol(ItemStack stack) {
        if(stack.isEmpty())return '-';
        if(stack.is(Items.GLASS_BOTTLE)&&stack.getCount()==1)return 'G';
        for(int i=0;i<inputs.length;i++)if(ItemStack.matches(inputs[i],stack))return "SBPT".charAt(i);
        return '?';
    }

    private JsonObject state(Player player) {
        var level=player.level();
        require(actor.equals(player.getUUID()) && level.dimension().equals(PrisonContent.DIMENSION)
                && player.onGround() && player.blockPosition().equals(START) && player.isAlive()
                && !player.isPassenger() && !player.getAbilities().flying
                && level.getBlockState(WALL)==wall && level.getBlockState(FLOOR)==floor
                && level.getBlockState(SPACE).isAir() && level.getBlockEntity(SPACE)==null,
                "Changed actor or protected masonry");
        var row=new JsonObject();
        var items=new StringBuilder();
        for(int slot:slots)items.append(symbol(player.getInventory().getItem(slot)));
        row.addProperty("items",items.append(symbol(player.getOffhandItem())).toString());
        row.addProperty("tick",player.tickCount);
        row.addProperty("slot",player.getInventory().selected);
        row.addProperty("food",player.getFoodData().getFoodLevel());
        row.addProperty("fire",player.hasEffect(MobEffects.FIRE_RESISTANCE));
        row.addProperty("breathing",player.hasEffect(MobEffects.WATER_BREATHING));
        row.addProperty("using",player.isUsingItem());
        row.addProperty("sneaking",player.isShiftKeyDown());
        return row;
    }

    JsonObject observe(ServerPlayer player) {
        require(player.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && ledger.equals(progress(player))
                && player.canInteractWithBlock(WALL,0) && player.canInteractWithBlock(FLOOR,0),
                "Changed authority or reach");
        var row=state(player);
        var stats=new JsonArray();
        for(var stack:inputs)stats.add(player.getStats().getValue(Stats.ITEM_USED.get(stack.getItem())));
        row.add("used",stats);
        row.add("impacts",impacts.deepCopy());
        row.add("consumption",consumption.deepCopy());
        return row;
    }

    private boolean matches(JsonObject row,boolean after) {
        int completed=action+(after?1:0);
        String items=switch(completed) {
            case 0,1 -> "SBPT-";
            case 2 -> "S-PT-";
            case 3 -> swapped ? "S-G-T" : "S-GT-";
            default -> "S-G--";
        };
        return row.get("slot").getAsInt()==slots[action] && row.get("items").getAsString().equals(items)
                && row.get("sneaking").getAsBoolean()==(action==2)
                && row.get("fire").getAsBoolean()==(completed>=3)
                && row.get("breathing").getAsBoolean()==(completed==4)
                && !row.get("using").getAsBoolean();
    }

    private void active(Player player) {
        if(!player.isUsingItem() || click.has("remaining"))return;
        require(player.getUsedItemHand()==net.minecraft.world.InteractionHand.MAIN_HAND
                && ItemStack.matches(player.getUseItem(),inputs[action]),"Wrong held ration");
        click.addProperty("remaining",player.getUseItemRemainingTicks());
    }

    void release(Minecraft mc) {
        if(held)mc.options.keyUse.setDown(false);
        if(crouching)mc.options.keyShift.setDown(false);
        held=false;
        crouching=false;
    }

    boolean step(Minecraft mc,JsonObject server,int tick) {
        var player=mc.player;
        var client=state(player);
        trace.add("client",client);
        trace.add("server",server);
        trace.addProperty("phase",ACTIONS[action]);
        trace.addProperty("waitTicks",++wait);
        require(wait<=150 && mc.gameMode.getPlayerMode()==GameType.SURVIVAL && mc.getCameraEntity()==player
                && mc.options.getCameraType().isFirstPerson() && !mc.options.hideGui
                && !mc.options.toggleCrouch().get() && mc.options.keyShift.isDown()==crouching
                && mc.options.keyUse.isDown()==held && !mc.options.keyAttack.isDown()
                && !mc.options.keySwapOffhand.isDown(),"Ration input interrupted or timed out");
        if(click==null) {
            if(action==2 && !crouching) {
                mc.options.keyShift.setDown(true);
                crouching=true;
            }
            if(wait==1 && player.getInventory().selected!=slots[action])
                KeyMapping.click(mc.options.keyHotbarSlots[slots[action]].getKey());
            var target=action==3 ? FLOOR : WALL;
            var face=action==3 ? Direction.UP : Direction.NORTH;
            var aim=Vec3.atCenterOf(SPACE).relative(face,-.5).subtract(player.getEyePosition());
            player.setYRot((float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));
            player.setXRot((float)Math.toDegrees(Math.atan2(-aim.y,aim.horizontalDistance())));
            if(wait<6 || !matches(server,false) || !matches(client,false)
                    || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK
                    || !hit.getBlockPos().equals(target) || hit.getDirection()!=face)return false;
            if(action==3&&!swapped) {
                trace.addProperty("swapAt",tick);
                trace.add("beforeSwap",server);
                KeyMapping.click(mc.options.keySwapOffhand.getKey());
                swapped=true;
                return false;
            }
            if(action==1 && (client.get("food").getAsInt()>=20 || server.get("food").getAsInt()>=20))return false;
            click=new JsonObject();
            actions.add(click);
            click.addProperty("action",ACTIONS[action]);
            click.addProperty("at",tick);
            click.add("attempts",new JsonArray());
            click.add("client",client);
            click.add("server",server);
            held=action==1||action==2;
            if(held)mc.options.keyUse.setDown(true);
            KeyMapping.click(mc.options.keyUse.getKey());
            return false;
        }
        if(held) {
            active(player);
            if(!player.isUsingItem()) {
                mc.options.keyUse.setDown(false);
                held=false;
                require(click.has("remaining"),"Native held use did not begin");
                click.addProperty("released",tick);
            }
        }
        if(server.get("using").getAsBoolean())click.addProperty("serverUsing",true);
        if(held || !matches(client,true) || !matches(server,true)) {
            require(stable==0,"Ration result regressed");
            return false;
        }
        if(++stable<12 || !click.has("frameSha256"))return false;
        require(click.getAsJsonArray("attempts").size()>0,"No native target event");
        var before=click.getAsJsonObject("server");
        for(int i=0;i<inputs.length;i++)require(server.getAsJsonArray("used").get(i).getAsInt()
                ==before.getAsJsonArray("used").get(i).getAsInt()+(action==i && i>0 ? 1 : 0),
                "Unexpected native item use count");
        if(action==1||action==2)require(click.has("serverUsing"),"Missing server use");
        if(action==1)require(server.get("food").getAsInt()>=before.get("food").getAsInt()+5,"No meal");
        if(action==3)require(server.getAsJsonArray("impacts").size()==1,"Missing splash impact");
        click.add("afterClient",client);
        click.add("afterServer",server);
        click.addProperty("finished",tick);
        release(mc);
        click=null;
        wait=stable=frames=0;
        return ++action==ACTIONS.length;
    }

    JsonObject capture(Minecraft mc,Path root) throws Exception {
        if(click==null || stable<12 || !mc.levelRenderer.isSectionCompiled(WALL) || ++frames<4
                || click.has("frameSha256"))return null;
        var frame=root.resolve("ration-"+ACTIONS[action]).resolve("frame.jpg");
        if(!PrisonFrameCapture.capture(mc,frame,image->{}))return null;
        click.addProperty("captured",mc.player.tickCount);
        click.addProperty("frameSha256",HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(frame))));
        return click;
    }

    private static void require(boolean ok,String message) {
        if(!ok)throw new IllegalStateException(message);
    }
}
