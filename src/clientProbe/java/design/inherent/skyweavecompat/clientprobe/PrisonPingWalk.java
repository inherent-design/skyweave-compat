/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.state.PrisonData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** One keyboard callback pair in an owned integrated Survival fixture.
 * A local payload arrival does not prove a visible marker or a remote audience. */
public final class PrisonPingWalk {
    private static final BlockPos START=PrisonContactWalk.START, WALL=START.south(3);
    private static final String LOCATION="key.pingwheel.ping_location";
    // Ping Wheel 1.12.2 uses a different wire namespace from its key mapping.
    private static final String LOCATION_PAYLOAD="ping-wheel-c2s:ping-location";
    private static final String[] SCENES={"before","opposite-before","active","opposite-active","expired"};
    private static final int ACTIVE=2, EXPIRED=4;
    private static volatile PrisonPingWalk active;
    private final Connection server;
    private Connection client;
    private final UUID actor;
    private final CompoundTag ledger;
    private final ListTag inventory;
    private final int slot;
    private final JsonObject trace=new JsonObject();
    private final JsonArray frames=new JsonArray(), packets=new JsonArray();
    private final Traffic sending=new Traffic(), receiving=new Traffic();
    private KeyMapping key;
    private boolean held, overflow, dispatched;
    private int frame, settled, start, pressed, released;
    private long origin;
    private volatile int now;

    PrisonPingWalk(ServerPlayer player,JsonObject report) {
        require(active==null,"A ping observation is already active");
        var status=PrisonStatusView.observe(player,START,PrisonContactWalk.EXIT,true);
        require(!status.visited(),"Ping station requires discovery only");
        actor=player.getUUID();
        server=player.connection.getConnection();
        require(server.isMemoryConnection(),"Expected integrated server");
        inventory=player.getInventory().save(new ListTag());
        ledger=progress(player);
        slot=player.getInventory().selected;
        report.add("pingWalk",trace);
        trace.addProperty("world",status.world().toString());
        trace.addProperty("provider",status.provider());
        trace.addProperty("actor",actor.toString());
        trace.addProperty("version","1.12.2");
        trace.addProperty("markerSampling","pier-fov-v2");
        trace.add("frames",frames);
    }

    private static CompoundTag progress(ServerPlayer player) {
        return PrisonData.get(player.server).save(new CompoundTag(),player.registryAccess());
    }

    int observe(ServerPlayer p) {
        require(p.connection.getConnection()==server && actor.equals(p.getUUID()) && p.isAlive()
                && p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && p.blockPosition().equals(START)
                && p.onGround() && p.level().dimension().equals(PrisonContent.DIMENSION)
                && p.level().getBlockState(WALL).is(Blocks.SMOOTH_QUARTZ)
                && p.level().getBlockState(WALL.north()).isAir()
                && p.getInventory().selected==slot && inventory.equals(p.getInventory().save(new ListTag()))
                && ledger.equals(progress(p)),"Ping changed actor, inventory, landing or travel facts");
        return p.tickCount;
    }

    // Movement on the same two connections is a positive control for each hook.
    // Count public payload types only during the short input window. No bodies,
    // player names, channel choices or packet references leave the callback.
    private static final class Traffic {
        final JsonObject types=new JsonObject();
        int before, input, after;

        boolean oneLocation() {
            return types.has(LOCATION_PAYLOAD) && types.get(LOCATION_PAYLOAD).getAsInt()==1;
        }

        JsonObject snapshot() {
            var row=new JsonObject();
            row.addProperty("before",before);
            row.addProperty("input",input);
            row.addProperty("after",after);
            row.add("types",types.deepCopy());
            return row;
        }
    }

    public static void sending(Connection source,Packet<?> packet) {
        var walk=active;
        if(walk!=null && source==walk.client)walk.upstream(walk.sending,packet);
    }

    public static void received(Connection source,Packet<?> packet) {
        var walk=active;
        if(walk==null || source!=walk.client && source!=walk.server)return;
        if(source==walk.server)walk.upstream(walk.receiving,packet);
        else if(source==walk.client && packet instanceof ClientboundCustomPayloadPacket down)
            walk.record("client",down.payload().type().id());
    }

    private synchronized void upstream(Traffic traffic,Packet<?> packet) {
        if(active!=this)return;
        boolean inWindow=dispatched && (released==0 || now<=released+20);
        if(packet instanceof ServerboundMovePlayerPacket) {
            if(!dispatched)traffic.before++;
            else if(inWindow)traffic.input++;
            else traffic.after++;
        } else if(packet instanceof ServerboundCustomPayloadPacket up) {
            var id=up.payload().type().id();
            if(inWindow) {
                String type=id.toString();
                if(type.length()>256 || !traffic.types.has(type) && traffic.types.size()>=32)overflow=true;
                else traffic.types.addProperty(type,traffic.types.has(type)?traffic.types.get(type).getAsInt()+1:1);
            }
            record(traffic==sending?"send":"server",id);
        }
    }

    private synchronized void record(String endpoint,net.minecraft.resources.ResourceLocation id) {
        if(active!=this)return;
        switch(id.getNamespace()) {
            case "ping-wheel-c2s", "ping-wheel-s2c", "pingwheel" -> {}
            default -> {return;}
        }
        if(packets.size()>=32 || id.toString().length()>256) {overflow=true;return;}
        var row=new JsonObject();
        row.addProperty("at",now);
        row.addProperty("ms",elapsed());
        row.addProperty("afterPress",dispatched);
        row.addProperty("endpoint",endpoint);
        row.addProperty("id",id.toString());
        packets.add(row);
    }

    private synchronized void publish(boolean close) {
        if(close && active==this)active=null;
        trace.add("sending",sending.snapshot());
        trace.add("receiving",receiving.snapshot());
        trace.add("packets",packets.deepCopy());
        trace.addProperty("overflow",overflow);
    }

    private String delivery() {
        if(overflow)return "Ping observation limit exceeded";
        for(var side:new Traffic[]{sending,receiving}) {
            if(side.before==0 || side.input==0 || side.after==0)
                return "Missing movement control on "+(side==sending?"client send":"server receipt");
        }
        String type=null;
        boolean received=false;
        for(var value:packets) {
            var row=value.getAsJsonObject();
            var endpoint=row.get("endpoint").getAsString();
            if(endpoint.equals("client"))continue;
            if(!row.get("afterPress").getAsBoolean() || row.get("at").getAsInt()>released+20)
                return "Unexpected serverbound Ping Wheel traffic outside the input window";
            String id=row.get("id").getAsString();
            if(!id.equals(LOCATION_PAYLOAD))return "Unexpected Ping Wheel payload "+id;
            if(endpoint.equals("send") && type==null)type=id;
            else if(endpoint.equals("server") && id.equals(type) && !received)received=true;
            else return "Unmatched or repeated Ping Wheel traffic";
        }
        if(type==null)return "No Ping Wheel send observed after G";
        if(received && (!sending.oneLocation() || !receiving.oneLocation()))
            return "Inconsistent Ping Wheel location counts";
        return received?"matched":"No matching Ping Wheel payload at the local server after G";
    }

    private long elapsed() {return (System.nanoTime()-origin)/1_000_000L;}

    private static JsonObject config(Path file) throws Exception {
        require(!Files.isSymbolicLink(file)&&Files.isRegularFile(file)&&Files.size(file)<=16384,
                "Missing or oversized Ping Wheel configuration");
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private void admit(Minecraft mc) throws Exception {
        var config=mc.gameDirectory.toPath().resolve("config");
        var settings=config(config.resolve("pingwheel.json"));
        var policy=config(config.resolve("pingwheel.server.json"));
        require(settings.get("channel").getAsString().isEmpty()&&settings.getAsJsonObject("serverChannels").isEmpty(),
                "Use a fresh, unmodified channel seed");
        var selected=new JsonObject();
        for(String name:new String[]{"pingDuration","pingDistance","raycastDistance"})
            selected.add(name,settings.get(name));
        for(String name:new String[]{"defaultChannelMode","playerTrackingEnabled","msToRegenerate","rateLimit"})
            selected.add(name,policy.get(name));
        trace.add("settings",selected);
        require(selected.equals(JsonParser.parseString("""
                {"pingDuration":10,"pingDistance":2048,"raycastDistance":1024,
                 "defaultChannelMode":"AUTO","playerTrackingEnabled":true,"msToRegenerate":1000,"rateLimit":5}
                """)),"Mismatched Ping Wheel settings");
        var keys=Arrays.stream(mc.options.keyMappings).filter(k->LOCATION.equals(k.getName())).toList();
        require(keys.size()==1,"Expected one Ping Wheel location binding");
        key=keys.getFirst();
        trace.addProperty("mapping",key.getName());
        trace.addProperty("key",key.getKey().getName());
        trace.addProperty("modifier",key.getKeyModifier().name());
        var conflicts=new JsonArray();
        for(var other:mc.options.keyMappings)
            if(other!=key && other.isActiveAndMatches(key.getKey()))conflicts.add(other.getName());
        trace.add("conflicts",conflicts);
        require(conflicts.isEmpty() && !key.isDown() && key.getKey().getName().equals("key.keyboard.g")
                && key.getKeyModifier().name().equals("NONE") && key.isActiveAndMatches(key.getKey()),
                "Expected unconflicted active plain G");
        client=mc.getConnection().getConnection();
        require(client!=server&&client.isMemoryConnection(),"Expected local client");
        origin=System.nanoTime();
        start=now;
        trace.addProperty("start",start);
        active=this;
    }

    private void input(Minecraft mc,boolean down) {
        require(key.isDown()==held && key.isActiveAndMatches(key.getKey())
                && Arrays.stream(mc.options.keyMappings).noneMatch(other->other!=key && other.isActiveAndMatches(key.getKey()))
                && key.getKey().getValue()==GLFW.GLFW_KEY_G,"Changed ping binding or held input");
        synchronized(this) {
            if(down)pressed=now;
            else released=now;
            trace.addProperty(down?"pressed":"released",now);
            trace.addProperty(down?"pressMs":"releaseMs",elapsed());
            if(down)dispatched=true;
        }
        if(down)held=true;
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_G,0,
                down?GLFW.GLFW_PRESS:GLFW.GLFW_RELEASE,0);
        require(key.isDown()==down,"Native G transition did not reach Ping Wheel");
        held=down;
    }

    private static BlockHitResult crosshair(Minecraft mc) {
        if(mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && hit.getBlockPos().equals(WALL) && hit.getDirection()==Direction.NORTH
                && hit.getLocation().distanceTo(Vec3.atCenterOf(WALL).relative(Direction.NORTH,.5))<.01)
            return hit;
        throw new IllegalStateException("Crosshair missed the quartz pier");
    }

    boolean step(Minecraft mc,int serverTick,int tick) throws Exception {
        synchronized(this) {now=tick;}
        if(key==null)admit(mc);
        var p=mc.player;
        require(now-start<600 && mc.getConnection().getConnection()==client
                && mc.gameMode.getPlayerMode()==GameType.SURVIVAL && mc.getCameraEntity()==p
                && mc.options.getCameraType().isFirstPerson() && !mc.options.hideGui
                && actor.equals(p.getUUID()) && p.level().dimension().equals(PrisonContent.DIMENSION)
                && p.blockPosition().equals(START) && p.onGround() && p.getInventory().selected==slot
                && !p.isUsingItem() && !mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()
                && p.level().getBlockState(WALL).is(Blocks.SMOOTH_QUARTZ)
                && p.level().getBlockState(WALL.north()).isAir(),"Interrupted Survival ping trial");
        publish(false);
        trace.addProperty("serverTick",serverTick);
        trace.addProperty("clientTick",p.tickCount);
        if(frames.size()>frame) {
            settled=0;
            if(++frame==SCENES.length) {
                publish(true);
                trace.addProperty("finished",now);
                trace.addProperty("finishMs",elapsed());
                trace.addProperty("delivery",delivery());
                return true;
            }
        }
        if(frame==ACTIVE && released==0) {
            var aim=Vec3.atCenterOf(WALL).relative(Direction.NORTH,.5).subtract(p.getEyePosition());
            p.setYRot((float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));
            p.setXRot((float)Math.toDegrees(Math.atan2(-aim.y,aim.horizontalDistance())));
            if(++settled<6 || !trace.has("aim"))return false;
            var hit=crosshair(mc);
            if(pressed==0) {
                trace.addProperty("target",hit.getBlockPos().toShortString());
                trace.addProperty("face",hit.getDirection().name());
                input(mc,true);
            } else {
                input(mc,false);
                settled=0;
            }
            return false;
        }
        p.setYRot(viewYaw());
        p.setXRot(21);
        settled++;
        return false;
    }

    // Keep the player still and pan past the same point in world space.
    private float viewYaw() {return frame==1 || frame==3 ? -12 : 12;}

    JsonObject capture(Minecraft mc,Path root) throws Exception {
        boolean aiming=frame==ACTIVE && released==0;
        if(frames.size()!=frame || !mc.levelRenderer.isSectionCompiled(WALL)
                || settled<(frame==0?215:aiming?6:15) || aiming&&trace.has("aim")
                || frame==EXPIRED&&(now-released<225 || elapsed()-trace.get("releaseMs").getAsLong()<11000))return null;
        var p=mc.player;
        var scene=aiming?"aim":SCENES[frame];
        var path=root.resolve("ping-"+scene).resolve("frame.jpg");
        var row=new JsonObject();
        if(aiming) {
            var hit=crosshair(mc);
            row.addProperty("block",BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(hit.getBlockPos()).getBlock()).toString());
            row.addProperty("face",hit.getDirection().name());
            row.addProperty("eyeY",p.getEyeY());
            row.addProperty("hitX",hit.getLocation().x);
            row.addProperty("hitY",hit.getLocation().y);
            row.addProperty("hitZ",hit.getLocation().z);
        } else require(Math.abs(p.getYRot()-viewYaw())<.1 && Math.abs(p.getXRot()-21)<.1,"Changed ping camera");
        row.addProperty("at",now);
        row.addProperty("ms",elapsed());
        row.addProperty("clientTick",p.tickCount);
        row.add("serverTick",trace.get("serverTick"));
        row.addProperty("name",scene);
        row.addProperty("x",p.getX());
        row.addProperty("feetY",p.getY());
        row.addProperty("z",p.getZ());
        row.addProperty("yaw",p.getYRot());
        row.addProperty("pitch",p.getXRot());
        row.addProperty("fov",mc.options.fov().get());
        row.addProperty("guiScale",mc.options.guiScale().get());
        if(!PrisonFrameCapture.capture(mc,path,image->{
            if(!aiming)row.add("samples",PrisonPingMarker.observe(image,row.get("fov").getAsInt()));
        }))return null;
        row.addProperty("frameSha256",HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));
        if(aiming)trace.add("aim",row);
        else frames.add(row);
        return row;
    }

    void close() {
        if(held)key.setDown(false);
        held=false;
        publish(true);
    }

    private static void require(boolean ok,String message) {
        if(!ok)throw new IllegalStateException(message);
    }
}
