/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Original cooking/use/effect consumers. No forced random samples, progress, sounds or particle clears. */
public final class CampfireCookingReview {
    private static volatile CampfireCookingReview active;
    private static final ThreadLocal<String> SOURCE = new ThreadLocal<>();
    public record Scope(boolean selected, String previous) {}
    private record SeenParticle(WeakReference<Particle> reference, String source) {}
    private static final class SeenSound {
        final WeakReference<SoundInstance> reference;
        final JsonObject row;
        boolean admitted;
        SeenSound(SoundInstance sound,JsonObject row){reference=new WeakReference<>(sound);this.row=row;}
    }
    final JsonObject report=new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final BlockPos pos;
    private final List<BlockPos> cells;
    private final List<BlockState> before=new ArrayList<>();
    private final List<SeenParticle> particles=new ArrayList<>();
    private final List<SeenSound> sounds=new ArrayList<>();
    private final JsonObject particleCounts=new JsonObject(), producerCalls=new JsonObject(), particleTypes=new JsonObject(), particleBounds=new JsonObject();
    private final Map<Particle,String> types=new WeakHashMap<>();
    private final Map<String,Integer> sampleCounts=new HashMap<>();
    private final JsonArray soundRows=new JsonArray(), particleSamples=new JsonArray(), packets=new JsonArray(), failures=new JsonArray();
    private CompletableFuture<Void> pending;
    private BlockState floorState;
    private Vec3 position;
    private float yaw,pitch,health;
    private int xp,food,phase,age,ticks,cookTime,foodStart,emptySteam,emptySizzle,postDouseSizzle;
    private GameType mode;
    private CameraType camera;
    private ItemStack raw,expected,issuedBucket;
    private volatile boolean foodSeen,collected,wet;
    private boolean done,ownsUse;
    private int nativeCookDrops;
    private JsonObject cookDrop;
    private int liquidClient,liquidServer;
    private static final java.lang.reflect.Field[] PARTICLE_POSITION=new java.lang.reflect.Field[3];
    static {try{int n=0;for(String name:List.of("x","y","z")){var f=Particle.class.getDeclaredField(name);f.setAccessible(true);PARTICLE_POSITION[n++]=f;}}catch(Exception e){throw new ExceptionInInitializerError(e);}}

    CampfireCookingReview(Minecraft mc,int floor,LanternPhysicsReview.Access access,Path output)throws Exception{
        this.mc=mc;this.access=access;this.output=output;pos=new BlockPos(30,floor+1,0);
        cells=List.of(pos,pos.north(),pos.south(),pos.east(),pos.west());
        require(active==null&&Boolean.getBoolean("skyweave_compat.probe.campfireCooking")&&mc.getSingleplayerServer()!=null,"Explicit integrated cooking AV admission required");
        for(var e:Map.of("subtle_effects","1.15.3","amendments","1.21-2.3.6","neoforge","21.1.265").entrySet())require(net.neoforged.fml.ModList.get().getModContainerById(e.getKey()).map(m->m.getModInfo().getVersion().toString().equals(e.getValue())).orElse(false),"Cooking AV provider differs: "+e.getKey());
        var config=Class.forName("einstein.subtle_effects.init.ModConfigs").getField("BLOCKS").get(null);
        var volume=config.getClass().getField("campfireSizzlingSoundVolume").get(config);
        report.addProperty("effectiveSizzleVolume",((Number)volume.getClass().getMethod("get").invoke(volume)).doubleValue());
        require(report.get("effectiveSizzleVolume").getAsDouble()>0,"Cooking sound is disabled; preserve effective policy");
        require(mc.options.getSoundSourceVolume(SoundSource.MASTER)>0&&mc.options.getSoundSourceVolume(SoundSource.BLOCKS)>0,"Native sound route muted; no AV claim");
        report.addProperty("scope","Native raw-food use, actual recipe duration/output/custody, native water-bucket use, scoped original effect producers, ParticleEngine queue and SoundEngine channel membership/natural retirement. No forced RNG/progress/effects, OS audibility, final particle mesh, remote/moving/shader/replay/cost claim. Unpaid declared fixture inputs; no acquisition claim.");
        report.add("particleCounts",particleCounts);report.add("particleTypes",particleTypes);report.add("particleBounds",particleBounds);report.add("producerCalls",producerCalls);report.add("particleSamples",particleSamples);report.add("soundRows",soundRows);report.add("nativeSoundPackets",packets);report.add("coverageFailures",failures);active=this;
    }
    boolean tick()throws Exception{
        if(done)return true;access.check();require(++ticks<6000,"Cooking AV lifetime bound; preserve interrupted fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(phase==0){
            require(!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Cooking AV refuses existing Use");
            position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();mode=mc.gameMode.getPlayerMode();camera=mc.options.getCameraType();
            pending=server(()->{var p=actor();empty();quiet();var w=p.serverLevel();for(var c:cells){require(w.getBlockState(c).isAir()&&w.getBlockEntity(c)==null,"Cooking fixture cell occupied: "+c);before.add(w.getBlockState(c));require(w.getBlockState(c.below()).isSolidRender(w,c.below()),"Cooking fixture floor unsupported");}require(w.getBlockState(pos.above()).isAir(),"Cooking fixture above occupied");floorState=w.getBlockState(pos.below());health=p.getHealth();xp=p.totalExperience;food=p.getFoodData().getFoodLevel();
                w.setBlock(pos,Blocks.CAMPFIRE.defaultBlockState(),3);for(var c:cells.subList(1,cells.size()))w.setBlock(c,Blocks.GLASS.defaultBlockState(),3);
                raw=new ItemStack(Items.COD);var recipe=tile().getCookableRecipe(raw).orElseThrow();cookTime=recipe.value().getCookingTime();require(cookTime>0&&cookTime<=2400,"Actual recipe outside declared cooking bound");expected=recipe.value().assemble(new SingleRecipeInput(raw),w.registryAccess());require(!expected.isEmpty()&&expected.getCount()==1,"Declared single food recipe output differs");report.addProperty("nativeRecipeId",recipe.id().toString());report.addProperty("nativeCookingTicks",cookTime);report.addProperty("nativeExpectedOutput",tag(expected));
                p.setGameMode(GameType.SURVIVAL);p.getInventory().selected=0;p.connection.teleport(pos.getX()+.5,pos.getY()+1,pos.getZ()+1.5,180,65.4f);
            });mc.options.setCameraType(CameraType.FIRST_PERSON);phase=1;age=0;return false;
        }
        if(phase==1){require(++age<160,"Cooking fixture/client aim readiness timed out");if(age<30||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||!mc.level.getBlockState(pos).is(Blocks.CAMPFIRE)||!aim())return false;phase=2;age=0;return false;}
        if(phase==2){if(++age<120)return false;emptySteam=countParticle("SteamParticle");emptySizzle=countSound("block.campfire.sizzle");report.addProperty("emptyLitSteam",emptySteam);report.addProperty("emptyLitSizzle",emptySizzle);capture("empty");
            pending=server(()->{empty();quiet();require(tile().getItems().stream().allMatch(ItemStack::isEmpty),"Empty campfire acquired food");actor().setItemInHand(InteractionHand.MAIN_HAND,raw.copy());actor().inventoryMenu.broadcastChanges();});phase=3;age=0;return false;}
        if(phase==3){require(++age<100,"Cooking input projection timed out");if(!ItemStack.matches(mc.player.getMainHandItem(),raw)||!aim())return false;use();foodStart=ticks;phase=4;age=0;return false;}
        if(phase==4){
            require(++age<cookTime+240,"Native cooking/pickup did not complete; preserve custody");
            if(age==60||age==Math.min(300,cookTime-1))capture("food-"+age);
            if(!collected){pending=server(()->{var p=actor();var items=tile().getItems();if(items.stream().anyMatch(s->ItemStack.matches(s,raw))){foodSeen=true;require(p.getInventory().isEmpty(),"Native food insertion did not consume exact input");}
                if(p.getInventory().isEmpty())return;
                require(foodSeen&&items.stream().allMatch(ItemStack::isEmpty)&&sole(expected),"Unexpected cooked output or inventory custody");collected=true;
            });return false;}
            report.addProperty("foodObservedInNativeTile",foodSeen);report.addProperty("nativeCookDropCalls",nativeCookDrops);if(cookDrop!=null)report.add("nativeCookDrop",cookDrop);report.addProperty("nativeFoodToPickupClientTicks",ticks-foodStart);report.addProperty("actualCookedOutput",tag(expected));report.addProperty("foodSteamBeforeDouse",countParticle("native-food-particle-tick:einstein.subtle_effects.particle.SteamParticle"));capture("cooked");
            pending=server(()->{require(sole(expected)&&tile().getItems().stream().allMatch(ItemStack::isEmpty),"Cooked fixture retirement refused");actor().setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);empty();issuedBucket=new ItemStack(Items.WATER_BUCKET);actor().setItemInHand(InteractionHand.MAIN_HAND,issuedBucket.copy());actor().inventoryMenu.broadcastChanges();});phase=5;age=0;return false;
        }
        if(phase==5){require(++age<120,"Water bucket projection/ray timed out");if(!ItemStack.matches(mc.player.getMainHandItem(),issuedBucket)||!aim())return false;use();phase=6;age=0;return false;}
        if(phase==6){require(++age<120,"Native water-bucket douse projection timed out");pending=server(()->{var state=actor().serverLevel().getBlockState(pos);wet=state.is(Blocks.CAMPFIRE)&&state.getValue(CampfireBlock.WATERLOGGED)&&!state.getValue(CampfireBlock.LIT)&&sole(new ItemStack(Items.BUCKET));});
            var state=mc.level.getBlockState(pos);if(!wet||!state.is(Blocks.CAMPFIRE)||!state.getValue(CampfireBlock.WATERLOGGED)||state.getValue(CampfireBlock.LIT)||!ItemStack.matches(mc.player.getMainHandItem(),new ItemStack(Items.BUCKET)))return false;
            report.addProperty("nativeWaterloggedUnlitAndBucketExchange",true);report.addProperty("nativePlaceLiquidClientReturns",liquidClient);report.addProperty("nativePlaceLiquidServerReturns",liquidServer);postDouseSizzle=countSound("block.campfire.sizzle");capture("doused");phase=7;age=0;return false;
        }
        if(phase==7){if(++age<120)return false;report.addProperty("newSizzleAfterDouse",countSound("block.campfire.sizzle")-postDouseSizzle);
            pending=server(()->{var w=actor().serverLevel();require(sole(new ItemStack(Items.BUCKET))&&tile().getItems().stream().allMatch(ItemStack::isEmpty),"Doused fixture acquired custody");require(w.getBlockState(pos).equals(Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT,false).setValue(CampfireBlock.WATERLOGGED,true)),"Doused campfire state differs before teardown");for(var c:cells.subList(1,cells.size()))require(w.getBlockState(c).equals(Blocks.GLASS.defaultBlockState())&&w.getBlockEntity(c)==null,"Douse containment fixture changed");require(w.getBlockState(pos.below()).equals(floorState),"Campfire floor changed");quiet();
                actor().setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);actor().inventoryMenu.broadcastChanges();w.setBlock(pos,before.get(0),3);for(int i=1;i<cells.size();i++)w.setBlock(cells.get(i),before.get(i),3);
            });phase=8;age=0;return false;
        }
        if(phase==8){require(++age<1200,"Cooking effects did not retire natively; preserve evidence");if(age<30||particles.stream().map(p->p.reference.get()).filter(Objects::nonNull).anyMatch(Particle::isAlive)||!allSoundsRetired())return false;
            pending=server(()->{empty();quiet();baseline();var w=actor().serverLevel();for(int i=0;i<cells.size();i++)require(w.getBlockState(cells.get(i)).equals(before.get(i))&&w.getBlockEntity(cells.get(i))==null,"Cooking source not restored");actor().setGameMode(mode);actor().connection.teleport(position.x,position.y,position.z,yaw,pitch);});mc.options.setCameraType(camera);report.addProperty("nativeEffectRetirementClientTicks",age);phase=9;age=0;return false;
        }
        if(phase==9){require(++age<120,"Cooking actor restore projection timed out");if(age<12||mc.gameMode.getPlayerMode()!=mode||mc.player.position().distanceToSqr(position)>.0001||!mc.player.getInventory().isEmpty())return false;
            report.addProperty("fixturesAndActorRestored",true);report.addProperty("queuedParticleCount",particles.size());report.addProperty("soundPlayReturnCount",sounds.size());
            check(emptySteam==0&&emptySizzle==0,"Empty lit cooking negative emitted steam/sizzle");check(foodSeen&&collected&&nativeCookDrops==1,"Native food insert/cook/drop/pickup coverage missing");check(report.get("foodSteamBeforeDouse").getAsInt()>0,"No native cooking food steam observed");check(countParticle("native-douse:")>0,"No original native douse particles queued");check(countSourceParticles("subtle-sparks")>0,"No actual custom sparks observed");check(countSound("block.campfire.sizzle")>0,"No native cooking sizzle observed");check(countSound("campfire.crackle")>0,"No native campfire crackle observed");check(packets.size()>0&&countSound("extinguish")>0,"No native douse sound packet/engine receipt");check(report.get("newSizzleAfterDouse").getAsInt()==0,"Sizzle continued after native douse");check(sounds.stream().allMatch(s->s.admitted),"Some scoped sound play returns never acquired a native channel");
            report.addProperty("observed",failures.isEmpty());done=true;close();require(failures.isEmpty(),"Cooking AV coverage/semantics refused after verified restoration: "+failures);return true;
        }
        throw new IllegalStateException("Unknown cooking AV phase "+phase);
    }
    public static Scope begin(LevelAccessor level,BlockPos pos,String source){var s=active;if(s==null||s.done||level!=s.mc.level||!s.pos.equals(pos))return new Scope(false,null);var old=SOURCE.get();SOURCE.set(source);bump(s.producerCalls,source);return new Scope(true,old);}
    public static void end(Scope token){if(!token.selected)return;if(token.previous==null)SOURCE.remove();else SOURCE.set(token.previous);}
    public static void particle(Particle particle,boolean queued){var s=active;var source=SOURCE.get();if(s==null||source==null||!queued)return;require(s.particles.size()<4096,"Cooking particle evidence bound");s.particles.add(new SeenParticle(new WeakReference<>(particle),source));String key=source+":"+particle.getClass().getName();bump(s.particleCounts,key);
        String type=s.types.get(particle);require(type!=null,"Queued scoped particle lacks original factory type receipt");bump(s.particleTypes,source+":"+type);
        try{double[] xyz=new double[3];for(int i=0;i<3;i++)xyz[i]=PARTICLE_POSITION[i].getDouble(particle);String group=source+":"+type+":phase"+s.phase;
            var bounds=s.particleBounds.has(group)?s.particleBounds.getAsJsonObject(group):new JsonObject();for(int i=0;i<3;i++){String lo="min"+i,hi="max"+i;double base=i==0?s.pos.getX():i==1?s.pos.getY():s.pos.getZ();double relative=xyz[i]-base;bounds.addProperty(lo,bounds.has(lo)?Math.min(bounds.get(lo).getAsDouble(),relative):relative);bounds.addProperty(hi,bounds.has(hi)?Math.max(bounds.get(hi).getAsDouble(),relative):relative);}bump(bounds,"count");s.particleBounds.add(group,bounds);
            int n=s.sampleCounts.getOrDefault(group,0);if(n<8&&s.particleSamples.size()<192){var r=new JsonObject();r.addProperty("source",source);r.addProperty("type",type);r.addProperty("class",particle.getClass().getName());r.addProperty("tick",s.ticks);r.addProperty("phase",s.phase);var values=new JsonArray();for(double v:xyz)values.add(v);r.add("initialPosition",values);s.particleSamples.add(r);s.sampleCounts.put(group,n+1);}
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    public static void created(Particle particle,net.minecraft.core.particles.ParticleOptions options){var s=active;if(s==null||SOURCE.get()==null||particle==null)return;s.types.put(particle,net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()).toString());}

    public static void sound(SoundInstance sound,Map<SoundInstance,?> channels){var s=active;String source=SOURCE.get();if(s==null||source==null)return;require(s.sounds.size()<512,"Cooking sound evidence bound");var r=new JsonObject();r.addProperty("source",source);r.addProperty("id",sound.getLocation().toString());r.addProperty("category",sound.getSource().toString());r.addProperty("x",sound.getX());r.addProperty("y",sound.getY());r.addProperty("z",sound.getZ());r.addProperty("volume",sound.getVolume());r.addProperty("pitch",sound.getPitch());r.addProperty("tick",s.ticks);r.addProperty("phase",s.phase);var seen=new SeenSound(sound,r);seen.admitted=channels.containsKey(sound);r.addProperty("actualChannelAdmitted",seen.admitted);s.sounds.add(seen);s.soundRows.add(r);}
    public static void soundTick(Map<SoundInstance,?> channels){var s=active;if(s==null)return;for(var seen:s.sounds){var sound=seen.reference.get();if(sound!=null&&channels.containsKey(sound)){seen.admitted=true;seen.row.addProperty("actualChannelAdmitted",true);}seen.row.addProperty("currentlyInChannelMap",sound!=null&&channels.containsKey(sound));}}
    public static Scope packet(ClientboundSoundPacket packet){var s=active;if(s==null||!s.mc.isSameThread()||s.phase<5||Math.abs(packet.getX()-(s.pos.getX()+.5))>.01||Math.abs(packet.getY()-(s.pos.getY()+.5))>.01||Math.abs(packet.getZ()-(s.pos.getZ()+.5))>.01)return new Scope(false,null);var r=new JsonObject();r.addProperty("sound",packet.getSound().value().getLocation().toString());r.addProperty("seed",packet.getSeed());r.addProperty("source",packet.getSource().toString());r.addProperty("volume",packet.getVolume());r.addProperty("pitch",packet.getPitch());s.packets.add(r);return begin(s.mc.level,s.pos,"native-sound-packet");}
    public static void liquid(LevelAccessor level,BlockPos pos,boolean result){var s=active;if(s==null||!s.pos.equals(pos)||!result)return;if(level==s.mc.level)s.liquidClient++;else if(level==s.mc.getSingleplayerServer().overworld())s.liquidServer++;}
    public static void cookDrop(Level level,double x,double y,double z,ItemStack stack){var s=active;if(s==null||level!=s.actor().serverLevel()||x!=s.pos.getX()||y!=s.pos.getY()||z!=s.pos.getZ())return;require(ItemStack.matches(stack,s.expected),"Native cook emitted unexpected full stack");s.nativeCookDrops++;s.cookDrop=new JsonObject();s.cookDrop.addProperty("stack",s.tag(stack));s.cookDrop.addProperty("x",x);s.cookDrop.addProperty("y",y);s.cookDrop.addProperty("z",z);}
    private int countParticle(String suffix){int n=0;for(var e:particleCounts.entrySet())if(e.getKey().contains(suffix))n+=e.getValue().getAsInt();return n;}
    private int countSourceParticles(String source){int n=0;for(var p:particles)if(p.source.equals(source))n++;return n;}
    private int countSound(String id){int n=0;for(var s:sounds)if(s.row.get("id").getAsString().contains(id))n++;return n;}
    private boolean allSoundsRetired(){return sounds.stream().noneMatch(s->s.row.has("currentlyInChannelMap")&&s.row.get("currentlyInChannelMap").getAsBoolean());}
    private void check(boolean okay,String message){if(!okay)failures.add(message);}
    private boolean aim(){return mc.hitResult instanceof BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(pos)&&hit.getDirection()==net.minecraft.core.Direction.UP;}
    private void use()throws Exception{require(aim()&&!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Native use aim/input refusal");mc.options.keyUse.setDown(true);ownsUse=true;try{var method=Minecraft.class.getDeclaredMethod("startUseItem");method.setAccessible(true);method.invoke(mc);}finally{mc.options.keyUse.setDown(false);ownsUse=false;}}
    private CampfireBlockEntity tile(){var tile=actor().serverLevel().getBlockEntity(pos);require(tile instanceof CampfireBlockEntity,"Cooking tile missing");return (CampfireBlockEntity)tile;}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Cooking actor unavailable");return p;}
    private String tag(ItemStack stack){return stack.isEmpty()?"empty":stack.save(actor().registryAccess()).toString();}
    private boolean sole(ItemStack stack){var p=actor();return ItemStack.matches(p.getMainHandItem(),stack)&&p.getInventory().items.stream().filter(s->!s.isEmpty()).count()==1&&p.getInventory().armor.stream().allMatch(ItemStack::isEmpty)&&p.getInventory().offhand.stream().allMatch(ItemStack::isEmpty)&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty();}
    private void empty(){require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Cooking refuses existing custody");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(8)).isEmpty(),"Cooking refuses nearby drops");}
    private void baseline(){require(actor().getHealth()==health&&actor().totalExperience==xp&&actor().getFoodData().getFoodLevel()==food,"Cooking actor health/XP/food changed");}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task){return CompletableFuture.runAsync(()->{try{access.check();task.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    private static void bump(JsonObject values,String key){values.addProperty(key,values.has(key)?values.get(key).getAsInt()+1:1);}
    private void capture(String label)throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Cooking capture dimensions");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Cooking capture byte bound");java.nio.file.Files.write(output.resolve("cooking-av-"+label+".jpg"),bytes.toByteArray(),java.nio.file.StandardOpenOption.CREATE_NEW);}}
    void close(){if(ownsUse){mc.options.keyUse.setDown(false);ownsUse=false;}if(active==this)active=null;SOURCE.remove();}
    private static void require(boolean okay,String message){if(!okay)throw new IllegalStateException(message);}
}
