package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.Files;
import java.lang.reflect.Method;
import java.util.UUID;
import net.bettercombat.api.MinecraftClient_BetterCombat;
import net.bettercombat.api.client.BetterCombatClientEvents;
import net.bettercombat.client.BetterCombatClientMod;
import net.bettercombat.client.Keybindings;
import net.bettercombat.BetterCombatMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.*;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Actual original client/game-mode/BC calls in an owned integrated world, not physical input. */
final class ClientBetterCombatMiningProbe {
    private final JsonObject report = new JsonObject();
    private final JsonArray rows = new JsonArray();
    private final Minecraft mc = Minecraft.getInstance();
    private final BlockPos target = new BlockPos(1, 81, 0);
    private final boolean enabled = Boolean.getBoolean("skyweave_compat.probe.betterCombatExpected");
    private boolean opened, finished;
    private int stage, ticks, entered, attacks, executions, lastTargets, beforeExecution, startedAt;
    private UUID victim;
    private Method use, attack, guard;
    ClientBetterCombatMiningProbe() {
        BetterCombatClientEvents.ATTACK_START.register((p, hand) -> attacks++);
        BetterCombatClientEvents.ATTACK_HIT.register((p, hand, entities, cursor) -> { executions++; lastTargets = entities.size(); });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }
    private MinecraftClient_BetterCombat api() { return (MinecraftClient_BetterCombat) mc; }
    private void tick() {
        if (finished) return;
        try {
            if (++ticks > 1800) throw new IllegalStateException("Bounded client fixture timeout at stage " + stage);
            if (!opened && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
                opened = true;
                mc.createWorldOpenFlows().createFreshLevel("bettercombat-mining-owned",
                        new LevelSettings("Better Combat mining", GameType.SURVIVAL, false, Difficulty.NORMAL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                        registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                                .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
                return;
            }
            if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null || !BetterCombatClientMod.ENABLED) return;
            switch (stage) {
                case 0 -> {
                    use = Minecraft.class.getDeclaredMethod("startUseItem"); use.setAccessible(true);
                    attack = Minecraft.class.getDeclaredMethod("startAttack"); attack.setAccessible(true);
                    guard = java.util.Arrays.stream(Minecraft.class.getDeclaredMethods()).filter(m ->
                            m.getName().endsWith("$pre_doItemUse") && java.util.Arrays.equals(m.getParameterTypes(), new Class<?>[]{CallbackInfo.class})).findFirst().orElseThrow();
                    guard.setAccessible(true);
                    report.addProperty("guard", guard.getName()); report.addProperty("effectiveUpswingMultiplier", BetterCombatMod.config.upswing_multiplier);
                    mc.getSingleplayerServer().submit(() -> {
                        var s = mc.getSingleplayerServer(); var p = s.getPlayerList().getPlayer(mc.player.getUUID());
                        var l = p.serverLevel(); l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, s);
                        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) l.setBlock(new BlockPos(x,80,z), Blocks.STONE.defaultBlockState(), 3);
                        p.teleportTo(.5,81,.5); p.setYRot(0); p.setXRot(0);
                        p.getInventory().setItem(0,new ItemStack(Items.IRON_AXE)); p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SHIELD));
                        p.getInventory().selected = 0; p.containerMenu.broadcastChanges();
                    }).join(); next();
                }
                case 1 -> { if (ready() && mc.player.getOffhandItem().is(Items.SHIELD) && ticks-entered>25) {
                    mc.setScreen(null); stone(); next();
                }}
                case 2 -> { if (mc.level.getBlockState(target).is(Blocks.STONE) && ready()) {
                    abort("mining-shield", true); miss(); mc.options.keyUse.setDown(true); use.invoke(mc);
                    check(mc.player.isUsingItem() == enabled,"Shield initiation disagrees with policy");
                    check(!mc.player.isBlocking(),"Shield blocked before native activation delay"); startedAt=mc.player.tickCount; next();
                }}
                case 3 -> { if (mc.player.tickCount-startedAt>=6) {
                    check(!enabled || mc.player.isBlocking(),"Native shield activation did not occur");
                    row("native-shield-activation", "using="+mc.player.isUsingItem()+", blocking="+mc.player.isBlocking()); release(); next();
                }}
                case 4 -> { if (ready()) { miss(); int before=attacks; attack.invoke(mc);
                    check(attacks==before+1 && api().getUpswingTicks()>0,"Original BC miss windup did not start");
                    check(cancelled(),"Real windup admitted Use"); beforeExecution=executions; next();
                }}
                case 5 -> { if (executions>beforeExecution) {
                    check(lastTargets==0,"Miss control found targets"); check(cancelled(),"Real missed-swing recovery admitted Use");
                    row("real-miss-windup-recovery","targets=0"); next();
                }}
                case 6 -> { if (ready()) { stone(); next(); }}
                case 7 -> { if (mc.level.getBlockState(target).is(Blocks.STONE) && ready()) {
                    abort("proof-before-nonmining-reset", true); mc.player.resetAttackStrengthTicker();
                    check(cancelled(),"Non-mining reset reused readiness proof"); row("nonmining-reset-invalidates","native reset kept"); next();
                }}
                case 8 -> { if (ready()) {
                    miss(); attack.invoke(mc); check(api().getUpswingTicks()>0,"Feint windup did not start");
                    Keybindings.feintKeyBinding.setDown(true); next();
                }}
                case 9 -> { if (ticks-entered>=2 && api().getCurrentAttackHand()==null) {
                    Keybindings.feintKeyBinding.setDown(false); check(cancelled(),"Feint recovery admitted Use"); row("real-feint-recovery","native feint path"); next();
                }}
                case 10 -> { if (ready()) {
                    mc.player.setYRot(0); mc.player.setXRot(0);
                    victim=mc.getSingleplayerServer().submit(() -> {
                        var s=mc.getSingleplayerServer();var l=s.overworld();var z=EntityType.ZOMBIE.create(l);
                        z.setNoAi(true); z.setSilent(true); z.setPersistenceRequired(); z.setHealth(20);z.moveTo(.5,81,2.5,180,0); l.addFreshEntity(z);return z.getUUID();
                    }).join();next();
                }}
                case 11 -> { var z=mc.level.entitiesForRendering(); net.minecraft.world.entity.Entity found=null;
                    for(var e:z) if(e.getUUID().equals(victim))found=e;
                    if(found!=null && ticks-entered>10 && ready()) {
                        mc.hitResult=new EntityHitResult(found);beforeExecution=executions;int before=attacks;attack.invoke(mc);
                        check(attacks==before+1 && cancelled(),"Hit windup did not retain Use gate");next();
                    }
                }
                case 12 -> { if(executions>beforeExecution) {
                    check(lastTargets>0 && cancelled(),"Real hit targets/recovery not observed");next();
                }}
                case 13 -> { if(ticks-entered>8) {
                    float health=mc.getSingleplayerServer().submit(() -> {
                        var e=(net.minecraft.world.entity.LivingEntity)mc.getSingleplayerServer().overworld().getEntity(victim);return e.getHealth();
                    }).join();check(health<20,"Server did not receive native attack damage");row("real-hit-server-damage-recovery","health="+health);
                    mc.getSingleplayerServer().submit(() -> mc.getSingleplayerServer().overworld().getEntity(victim).discard()).join();next();
                }}
                case 14 -> { if(ready()) {stone();next();}}
                case 15 -> { if(mc.level.getBlockState(target).is(Blocks.STONE)&&ready()) {
                    abort("before-weapon-swap",true);mc.player.getInventory().selected=1;
                    check(!enabled || !retained(),"Missing-weapon lookup retained proof");
                    mc.player.getInventory().selected=0;next();
                }}
                case 16 -> { if(ready()) {
                    mc.getSingleplayerServer().submit(() -> {var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.BREAD));p.getFoodData().setFoodLevel(5);p.containerMenu.broadcastChanges();}).join();stone();next();
                }}
                case 17 -> { if(mc.player.getFoodData().getFoodLevel()<20 && mc.player.getOffhandItem().is(Items.BREAD)&&ready()) {
                    abort("mining-food",true);miss();mc.options.keyUse.setDown(true);use.invoke(mc);check(mc.player.isUsingItem()==enabled,"Food initiation disagrees with mining policy");row("native-food-use","using="+mc.player.isUsingItem());release();next();
                }}
                case 18 -> { if(ready()) {stone();next();}}
                case 19 -> { if(mc.level.getBlockState(target).is(Blocks.STONE)&&ready()) {
                    abort("before-mainhand-use",true);
                    mc.getSingleplayerServer().submit(() -> mc.getSingleplayerServer().overworld().setBlock(target,Blocks.OAK_LOG.defaultBlockState(),3)).join();next();
                }}
                case 20 -> { if(mc.level.getBlockState(target).is(Blocks.OAK_LOG)) {
                    mc.hitResult=new BlockHitResult(Vec3.atCenterOf(target),Direction.UP,target,false);use.invoke(mc);check(!mc.player.isUsingItem(),"Main-hand interaction forced offhand use");next();
                }}
                case 21 -> { if(ticks-entered>6) {
                    check(mc.level.getBlockState(target).is(enabled?Blocks.STRIPPED_OAK_LOG:Blocks.OAK_LOG),"Native main-hand priority/strip result");row("native-mainhand-priority","block="+mc.level.getBlockState(target));finish(null);
                }}
                default -> throw new IllegalStateException("Unknown fixture stage");
            }
        } catch(Throwable failure) { failure.printStackTrace();finish(failure); }
    }
    private boolean ready() { return mc.player.getMainHandItem().is(Items.IRON_AXE) && mc.player.getAttackStrengthScale(0)>=1 && api().getUpswingTicks()==0 && api().getCurrentAttackHand()==null && !mc.player.isUsingItem(); }
    private void stone() { mc.getSingleplayerServer().submit(() -> mc.getSingleplayerServer().overworld().setBlock(target,Blocks.STONE.defaultBlockState(),3)).join(); }
    private void miss() { mc.hitResult=BlockHitResult.miss(mc.player.getEyePosition().add(0,0,3),Direction.NORTH,target); }
    private void release() { mc.options.keyUse.setDown(false); if(mc.player.isUsingItem())mc.gameMode.releaseUsingItem(mc.player); }
    private boolean cancelled() throws Exception { var ci=new CallbackInfo("fixture",true);guard.invoke(mc,ci);return ci.isCancelled(); }
    private boolean retained() throws Exception {
        // Invoke the original guard to make it validate the current source; inspect only our owned proof.
        cancelled(); var c=Class.forName("design.inherent.skyweavecompat.client.input.BetterCombatMiningUse");var f=c.getDeclaredField("POLICY");f.setAccessible(true);
        return (boolean)f.get(null).getClass().getMethod("retained").invoke(f.get(null));
    }
    private void abort(String name,boolean expectedReady) throws Exception {
        check(mc.player.getAttackStrengthScale(0)>=1,"Control did not start charged");
        check(mc.gameMode.startDestroyBlock(target,Direction.UP) && mc.gameMode.isDestroying(),"Native partial mining did not start");
        mc.gameMode.stopDestroyBlock();float low=mc.player.getAttackStrengthScale(0);
        boolean blocked=cancelled();check(blocked!=enabled,"Mining-only guard mismatch at "+name);
        check(mc.player.getAttackStrengthScale(0)==low && low<1,"Readiness view altered actual meter");row(name,"nativeCharge="+low+", cancelled="+blocked);
    }
    private void row(String name,String detail) {var r=new JsonObject();r.addProperty("case",name);r.addProperty("detail",detail);rows.add(r);}
    private void next(){stage++;entered=ticks;}
    private void finish(Throwable error) {
        if(finished)return;finished=true;mc.options.keyUse.setDown(false);Keybindings.feintKeyBinding.setDown(false);report.add("cases",rows);report.addProperty("passed",error==null);report.addProperty("enabled",enabled);report.addProperty("stage",stage);
        report.addProperty("scope","Arranged native client/game-mode/BC callbacks, integrated server and actual tick progression; not physical OS input or full playing pack");
        if(error!=null)report.addProperty("error",error.toString());
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("bettercombat-proof.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch(Exception e){throw new IllegalStateException(e);}mc.stop();
    }
    private static void check(boolean value,String message){if(!value)throw new IllegalStateException(message);}
}
