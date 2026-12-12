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
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Actual native client emitters with their own random/tick/particle lifetime; no forced samples. */
public final class CampfireSmokeReview {
    private static CampfireSmokeReview active;
    private static final ThreadLocal<Boolean> PRODUCER = new ThreadLocal<>();
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final BlockPos pos;
    private final JsonArray cases = new JsonArray();
    private final List<WeakReference<Particle>> particles = new ArrayList<>();
    private final String[] covers = {"open", "solid", "cauldron", "open"};
    private CompletableFuture<Void> pending;
    private JsonObject row, classes;
    private BlockState before, above, floorState, cover;
    private net.minecraft.nbt.CompoundTag issuedUpperTag;
    private Vec3 position;
    private float yaw, pitch, health;
    private int xp, phase, age, ticks, index, nativeTicks, makeCalls, engineReturns, queued;
    private CameraType camera;
    private boolean done;

    CampfireSmokeReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output) throws Exception {
        this.mc=mc;this.access=access;this.output=output;pos=new BlockPos(30,floor+1,0);
        require(active==null&&Boolean.getBoolean("skyweave_compat.probe.campfireSmoke"),"Campfire witness admission missing before fixture");
        var flag=(java.util.function.Supplier<?>)Class.forName("net.mehvahdjukaar.amendments.configs.ClientConfigs").getField("CAMPFIRE_SMOKE").get(null);
        require(Boolean.TRUE.equals(flag.get()),"Selected solid-overhead smoke policy is not enabled");
        report.addProperty("nativeCoveredSmokeSetting",true);
        report.addProperty("scope","Original CampfireBlockEntity.particleTick and CampfireBlock.makeParticles, original ParticleEngine.add return and actual native queue membership. Open/solid/empty-cauldron/open; normal random/ticks and retirement. No heat/cooking/action/shader/global particle or performance claim.");
        report.add("cases",cases);active=this;
    }

    boolean tick() throws Exception {
        if(done)return true;access.check();require(++ticks<5000,"Campfire bounded lifetime exceeded; preserve fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(phase==0){
            require(!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Campfire refuses held Use");
            position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();camera=mc.options.getCameraType();
            pending=server(()->{empty();quiet();var w=actor().serverLevel();before=w.getBlockState(pos);above=w.getBlockState(pos.above());floorState=w.getBlockState(pos.below());require(before.isAir()&&above.isAir()&&w.getBlockEntity(pos)==null&&w.getBlockEntity(pos.above())==null,"Campfire refuses occupied fixture cells");require(floorState.isSolidRender(w,pos.below()),"Campfire fixture floor is unsupported");health=actor().getHealth();xp=actor().totalExperience;actor().connection.teleport(pos.getX()+.5,pos.getY(),5.5,180,12);});
            mc.options.setCameraType(CameraType.FIRST_PERSON);phase=1;age=0;return false;
        }
        if(phase==1){
            if(index==covers.length){pending=server(()->{empty();quiet();require(actor().getHealth()==health&&actor().totalExperience==xp,"Campfire actor health/XP changed");actor().connection.teleport(position.x,position.y,position.z,yaw,pitch);});mc.options.setCameraType(camera);phase=6;age=0;return false;}
            row=new JsonObject();row.addProperty("ordinal",index);row.addProperty("cover",covers[index]);cases.add(row);classes=new JsonObject();row.add("queuedParticleClasses",classes);nativeTicks=makeCalls=engineReturns=queued=0;particles.clear();
            cover=switch(covers[index]){case "solid"->Blocks.STONE.defaultBlockState();case "cauldron"->Blocks.CAULDRON.defaultBlockState();default->above;};
            pending=server(()->{var w=actor().serverLevel();require(w.getBlockState(pos).equals(before)&&w.getBlockState(pos.above()).equals(above)&&w.getBlockState(pos.below()).equals(floorState),"Campfire fixture drifted before placement");empty();quiet();w.setBlock(pos,Blocks.CAMPFIRE.defaultBlockState(),3);w.setBlock(pos.above(),cover,3);var upper=w.getBlockEntity(pos.above());issuedUpperTag=upper==null?null:upper.saveWithFullMetadata(w.registryAccess());row.addProperty("issuedUpperBlockEntity",issuedUpperTag==null?"none":issuedUpperTag.toString());});phase=2;age=0;return false;
        }
        if(phase==2){require(++age<120,"Campfire client projection readiness timed out");if(age<8||!mc.level.getBlockState(pos).is(Blocks.CAMPFIRE)||!mc.level.getBlockState(pos.above()).equals(cover))return false;row.addProperty("clientCover",mc.level.getBlockState(pos.above()).toString());phase=3;age=0;return false;}
        if(phase==3){
            if(++age<120)return false;
            require(nativeTicks>=100,"Original campfire block-entity tick consumer unavailable");
            if(covers[index].equals("open"))require(makeCalls>0&&queued>0,"Open native smoke positive control did not emit");
            row.addProperty("observedNativeParticleTicks",nativeTicks);row.addProperty("nativeMakeParticlesCalls",makeCalls);row.addProperty("engineAddReturns",engineReturns);row.addProperty("nativeQueueAdmissions",queued);capture();
            pending=server(()->{var w=actor().serverLevel();require(w.getBlockState(pos).equals(Blocks.CAMPFIRE.defaultBlockState())&&w.getBlockState(pos.above()).equals(cover)&&w.getBlockState(pos.below()).equals(floorState),"Campfire changed before exact unpaid teardown");empty();quiet();var tile=w.getBlockEntity(pos);require(tile instanceof net.minecraft.world.level.block.entity.CampfireBlockEntity&&((net.minecraft.world.level.block.entity.CampfireBlockEntity)tile).getItems().stream().allMatch(s->s.isEmpty()),"Campfire acquired cooking custody; preserve fixture");var top=w.getBlockEntity(pos.above());require(issuedUpperTag==null?top==null:top!=null&&top.saveWithFullMetadata(w.registryAccess()).equals(issuedUpperTag),"Upper fixture acquired or changed saved state; preserve fixture");w.setBlock(pos.above(),above,3);w.setBlock(pos,before,3);});phase=4;age=0;return false;
        }
        if(phase==4){
            require(++age<800,"Observed campfire particles did not retire natively in bound");
            if(particles.stream().map(WeakReference::get).filter(Objects::nonNull).anyMatch(Particle::isAlive)||age<12)return false;
            require(mc.level.getBlockState(pos).equals(before)&&mc.level.getBlockState(pos.above()).equals(above),"Campfire client source not retired");row.addProperty("allObservedQueuedParticlesRetiredOrCollected",true);row.addProperty("settlingClientTicks",age);
            pending=server(()->{var w=actor().serverLevel();require(w.getBlockState(pos).equals(before)&&w.getBlockState(pos.above()).equals(above)&&w.getBlockState(pos.below()).equals(floorState),"Campfire source/floor cleanup failed");empty();quiet();require(actor().getHealth()==health&&actor().totalExperience==xp,"Campfire actor baseline changed");});index++;phase=1;age=0;return false;
        }
        if(phase==6){require(++age<120,"Campfire actor restoration timeout");if(age<12||mc.player.position().distanceToSqr(position)>.001)return false;report.addProperty("observed",true);done=true;close();return true;}
        throw new IllegalStateException("Unknown campfire phase");
    }

    public static boolean begin(Level level,BlockPos pos){var s=active;if(s==null||s.done||s.phase!=3||level!=s.mc.level||!pos.equals(s.pos))return false;require(PRODUCER.get()==null,"Nested smoke producer scope");PRODUCER.set(true);s.nativeTicks++;return true;}
    public static void end(boolean token){if(token)PRODUCER.remove();}
    public static void make(Level level,BlockPos pos){var s=active;if(s!=null&&Boolean.TRUE.equals(PRODUCER.get())&&level==s.mc.level&&pos.equals(s.pos))s.makeCalls++;}
    public static boolean observing(){return active!=null&&Boolean.TRUE.equals(PRODUCER.get());}
    public static void particle(Particle particle,boolean queued){var s=active;if(s==null||!Boolean.TRUE.equals(PRODUCER.get()))return;s.engineReturns++;if(!queued)return;require(s.particles.size()<2048,"Campfire particle evidence cap");s.queued++;s.particles.add(new WeakReference<>(particle));String name=particle.getClass().getName();int n=s.classes.has(name)?s.classes.get(name).getAsInt():0;s.classes.addProperty(name,n+1);}
    private void capture()throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Campfire image bound");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Campfire image bytes bound");java.nio.file.Files.write(output.resolve("campfire-smoke-"+index+"-"+covers[index]+".jpg"),bytes.toByteArray(),java.nio.file.StandardOpenOption.CREATE_NEW);}}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Campfire actor unavailable");return p;}
    private void empty(){require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Campfire refuses existing item custody");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(8)).isEmpty(),"Campfire refuses nearby drops");}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task){return CompletableFuture.runAsync(()->{try{access.check();task.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    void close(){if(active==this)active=null;PRODUCER.remove();}
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
}
