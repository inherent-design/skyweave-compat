/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonServer;
import design.inherent.skyweaveprison.state.PrisonData;
import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.RoomDirectory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.Vec3;

/** Follow the printed upper entry route in both directions with ordinary forward input.
 * All turns happen at rest. A missed turn stops the trial without correcting position. */
final class PrisonHallWalk {
    private static final BlockPos STALL = new BlockPos(252,55,739);
    private final boolean restroom;
    private final PrisonStatusView.Snapshot identity;
    private final CompoundTag ledger;
    private final ListTag inventory;
    private final PrisonHallGuide guide;
    private List<BlockPos> route;
    private final JsonObject trace = new JsonObject();
    private final JsonArray legs = new JsonArray();
    private JsonObject leg;
    private JsonArray samples;
    private BlockPos from, to;
    private int index, dx, dz, length, idle, braking, stable, total;
    private float yaw, pitch;
    private boolean moving;
    private String scene;

    private final boolean wallTank;

    PrisonHallWalk(ServerPlayer player, CourtNetwork.Socket socket, int offset, JsonObject parent, boolean restroom) {
        this.restroom = restroom;
        wallTank = parent.get("constructionVersion").getAsInt() == 8;
        identity = status(player);
        require(!identity.visited() && socket.turns() == 0 && socket.radius() == 24 && socket.rise() == 48 && offset == 32,
                "Expected the unvisited upper entry");
        ledger = progress(player);
        inventory = player.getInventory().save(new ListTag());
        var points = RoomDirectory.entryToHall(socket).stream()
                .map(p -> new BlockPos(p.x(), p.y() + offset, p.z())).toList();
        require(points.size() == 13 && points.getFirst().equals(PrisonContactWalk.START)
                && points.getLast().equals(new BlockPos(213,49,730)), "Changed upper hall route");
        // Pin this review entrance independently of the received links.
        // The route used for movement still comes from the delivered text.
        List<BlockPos> room = restroom ? List.of(points.getLast(), new BlockPos(213,49,758),
                new BlockPos(233,49,758), new BlockPos(233,55,766), new BlockPos(241,55,766),
                new BlockPos(247,55,766), new BlockPos(247,55,742), new BlockPos(249,55,742)) : List.of();
        if (restroom) {
            trace.addProperty("detour","lower-2");
            trace.addProperty("stallSurvey", true);
            trace.addProperty("stallControl", wallTank ? "south-v1" : "north-v1");
            trace.addProperty("courtBrake", "last-tread-v1");
            trace.addProperty("turnChecks", "feet-v1");
        }
        guide = new PrisonHallGuide(points, room, trace);
        trace.addProperty("actor",identity.actor().toString());
        trace.addProperty("world",identity.world().toString());
        trace.addProperty("provider",identity.provider());
        trace.addProperty("complete",false);
        trace.add("legs",legs);
        parent.add("hallWalk",trace);
    }

    private static PrisonStatusView.Snapshot status(ServerPlayer player) {
        return PrisonStatusView.observe(player,PrisonContactWalk.START,PrisonContactWalk.EXIT,true);
    }

    private static CompoundTag progress(ServerPlayer player) {
        return PrisonData.get(player.server).save(new CompoundTag(),player.registryAccess());
    }

    boolean ownsScreen(Minecraft mc) {
        return guide.ownsScreen(mc);
    }

    boolean readGuide(Minecraft mc) throws Exception {
        if (!guide.step(mc)) return false;
        route = guide.route();
        require(route.size()==(restroom ? 43 : 25), "Incomplete hall itinerary");
        turn(mc);
        return true;
    }

    private void turn(Minecraft mc) {
        from = route.get(index);
        to = route.get(index+1);
        dx = Integer.signum(to.getX()-from.getX());
        dz = Integer.signum(to.getZ()-from.getZ());
        length = Math.abs(to.getX()-from.getX())+Math.abs(to.getZ()-from.getZ());
        int rise = to.getY()-from.getY();
        require(Math.abs(dx)+Math.abs(dz)==1 && (rise==0 || dx==0 && (Math.abs(rise)==12 || restroom && Math.abs(rise)==6)),
                "Expected one straight leg");
        scene = restroom && index>=12 && index<30 ? switch (index) {
            case 12 -> "court";
            case 14 -> "court-stair";
            case 19 -> "restroom";
            case 20 -> "stall";
            case 21 -> "wash";
            default -> null;
        } : switch (restroom && index>=30 ? index-18 : index) {
            case 2 -> "descent";
            case 5 -> "middle";
            case 12 -> "ground";
            case 15 -> "ascent";
            default -> null;
        };
        yaw = dx>0 ? -90 : dx<0 ? 90 : dz<0 ? 180 : 0;
        pitch = "stall".equals(scene) ? 22 : rise>0 ? -23 : rise<0 ? 35 : 10;
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        idle = braking = stable = 0;
        leg = new JsonObject();
        leg.addProperty("from",from.toShortString());
        leg.addProperty("to",to.toShortString());
        leg.addProperty("yaw",yaw);
        leg.addProperty("pitch",pitch);
        samples = new JsonArray();
        leg.add("samples",samples);
        legs.add(leg);
    }

    private void stairs(Player player) {
        if (from.getY()==to.getY()) return;
        var low = from.getY()<to.getY() ? from : to;
        int count = Math.abs(from.getY()-to.getY());
        boolean court = count==6;
        if (court) require(low.equals(new BlockPos(233,49,758)), "Wrong court stair");
        var up = court || low.getX()==209 ? Direction.SOUTH : Direction.NORTH;
        int first = court ? 1 : up==Direction.SOUTH ? 2 : 3;
        for (int i=0; i<count; i++) {
            var pos = low.relative(up,first+i).above(i);
            require(player.level().hasChunkAt(pos),"Unloaded hall stair "+pos);
            var state = player.level().getBlockState(pos);
            require(state.getBlock() instanceof StairBlock && state.getValue(StairBlock.FACING)==up
                    && state.getValue(StairBlock.HALF)==Half.BOTTOM
                    && state.getValue(StairBlock.SHAPE)==StairsShape.STRAIGHT && state.getFluidState().isEmpty(),
                    "Invalid hall stair "+pos+" "+state);
        }
    }

    record Reading(Vec3 feet, int tick, boolean ground) {
        void append(JsonArray row) {
            row.add(feet.x); row.add(feet.y); row.add(feet.z); row.add(tick); row.add(ground);
        }

        boolean at(BlockPos pos) {
            return ground && Math.abs(feet.y-pos.getY())<.01
                    && Math.abs(feet.x-pos.getX()-.5)<.35 && Math.abs(feet.z-pos.getZ()-.5)<.35;
        }
    }

    private void fixture(Player player) {
        require(player.level().hasChunkAt(STALL), "First stall missing");
        leg.add(player instanceof ServerPlayer ? "serverSurvey" : "clientSurvey", PrisonRestroomSurvey.observe(player));
        var state = player.level().getBlockState(STALL);
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        var side = new JsonObject();
        side.addProperty("block", id);
        side.addProperty("at", STALL.toShortString());
        leg.add(player instanceof ServerPlayer ? "serverFixture" : "clientFixture", side);
        var facing = PrisonRestroomSurvey.facing(state);
        side.addProperty("facing", facing==null ? "absent" : facing.getName());
        require(id.equals("refurbished_furniture:white_toilet") && facing==(wallTank ? Direction.NORTH : Direction.SOUTH),
                "Unexpected first stall "+state);
    }

    private void washCounter(Player player) {
        // The far two rim blocks belong to the next Prison district.
        var blocks = new JsonArray();
        leg.add(player instanceof ServerPlayer ? "serverCounter" : "clientCounter", blocks);
        for (int x=252; x<=257; x++) {
            var pos = new BlockPos(x,55,745);
            require(player.level().hasChunkAt(pos), "Missing wash counter chunk "+pos);
            var state = player.level().getBlockState(pos);
            var id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            var sample = new JsonObject();
            sample.addProperty("at",pos.toShortString());
            sample.addProperty("block",id);
            blocks.add(sample);
            String expected = x==253 || x==255 ? "minecraft:water_cauldron" : "minecraft:smooth_quartz";
            require(id.equals(expected), "Wrong wash counter block "+pos+" "+state);
        }
    }

    private Reading read(Player player,int tick) {
        require(player.getUUID().equals(identity.actor()) && player.isAlive() && !player.isPassenger()
                && !player.isVehicle() && !player.isSprinting() && !player.isFallFlying()
                && !player.isNoGravity() && !player.noPhysics && !player.getAbilities().flying
                && !player.isInWater() && player.level().dimension().equals(PrisonContent.DIMENSION),
                "Changed hall walker");
        if (samples.isEmpty()) {
            stairs(player);
            if ("stall".equals(scene)) fixture(player);
            if ("wash".equals(scene)) washCounter(player);
        }
        var p = player.position();
        double x=p.x-from.getX()-.5, z=p.z-from.getZ()-.5;
        require(Math.abs(x*dz-z*dx)<.4 && x*dx+z*dz>-.4 && x*dx+z*dz<length+.4
                && p.y>=Math.min(from.getY(),to.getY())-.01 && p.y<=Math.max(from.getY(),to.getY())+.01,
                "Left hall route on leg "+index+" at "+p);
        return new Reading(p,tick,player.onGround());
    }

    Reading observe(ServerPlayer player) {
        var state = PrisonServer.returnStatus(player);
        require(player.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && state!=null
                && state.contact().isEmpty() && !state.pending() && state.activeTrips()==0
                && state.requests().isEmpty() && state.search()==null, "Unexpected hall contact or transfer");
        if (restroom && samples.isEmpty()) {
            PrisonTurnCheck.record(player,index,leg);
            require(state.equals(PrisonServer.returnStatus(player)) && ledger.equals(progress(player))
                    && inventory.equals(player.getInventory().save(new ListTag())), "Turn check changed player state");
        }
        return read(player,player.server.getTickCount());
    }

    void unchanged(ServerPlayer player) {
        require(identity.equals(status(player)) && ledger.equals(progress(player))
                && inventory.equals(player.getInventory().save(new ListTag())), "Changed hall progress or inventory");
    }

    void finish(ServerPlayer player) {
        unchanged(player);
        trace.addProperty("complete",true);
    }

    boolean step(Minecraft mc,Reading remote) {
        var p = mc.player;
        var input = p.input;
        require(++total<(restroom ? 2900 : 1700) && samples.size()<(length>20 ? 200 : 160) && mc.gameMode.getPlayerMode()==GameType.SURVIVAL
                && mc.getCameraEntity()==p && mc.options.getCameraType().isFirstPerson()
                && !mc.options.autoJump().get() && !mc.options.hideGui
                && Math.abs(p.getYRot()-yaw)<.1 && Math.abs(p.getXRot()-pitch)<.1,
                "Hall camera changed or timed out on leg "+index);
        require(input.up==moving && !input.down && !input.left && !input.right
                && !input.jumping && !input.shiftKeyDown && !mc.options.keyAttack.isDown()
                && !mc.options.keyUse.isDown(), "Unexpected hall input");
        var local = read(p,p.tickCount);
        var row = new JsonArray();
        row.add(input.up);
        local.append(row);
        remote.append(row);
        samples.add(row);
        require(local.feet.distanceTo(remote.feet)<1.75,"Hall client and server diverged");
        if (moving) {
            double remaining = dx*(to.getX()+.5-local.feet.x)+dz*(to.getZ()+.5-local.feet.z);
            // On the short court descent the last step drops directly onto the turn.
            // Coast down that step instead of holding forward into the landing.
            double release = restroom && from.getY()-to.getY()==6 ? .61 : .3;
            if (remaining<=release) {
                mc.options.keyUp.setDown(false);
                moving = false;
                braking = 1;
            }
        } else if (braking>0) {
            stable = local.at(to) && remote.at(to) ? stable+1 : 0;
            if (++braking>=11 && stable>=5) {
                if (++index==route.size()-1) return true;
                turn(mc);
            }
        } else {
            require(local.at(from) && remote.at(from),"Missing hall landing "+from);
            if (++idle>=5 && (scene==null || leg.has("view"))) {
                moving = true;
                mc.options.keyUp.setDown(true);
            }
        }
        return false;
    }

    JsonObject capture(Minecraft mc,Path root) throws Exception {
        if (route==null) return guide.capture(mc,root);
        if (scene==null || idle<5 || leg.has("view") || moving || braking!=0) return null;
        if ("stall".equals(scene)) {
            require(mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                    && hit.getBlockPos().equals(STALL), "Crosshair missed first stall");
        }
        var file = root.resolve("hall-"+scene).resolve("frame.jpg");
        if (!PrisonFrameCapture.capture(mc,file,image->{})) return null;
        var view = new JsonObject();
        view.addProperty("name",scene);
        if ("stall".equals(scene)) view.addProperty("target", STALL.toShortString());
        view.addProperty("sample",samples.size());
        view.addProperty("clientTick",mc.player.tickCount);
        view.addProperty("yaw",mc.player.getYRot());
        view.addProperty("pitch",mc.player.getXRot());
        view.addProperty("fov",mc.options.fov().get());
        view.addProperty("guiScale",mc.options.guiScale().get());
        view.addProperty("frameSha256",HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));
        leg.add("view",view);
        return view;
    }

    private static void require(boolean ok,String message) {
        if (!ok) throw new IllegalStateException(message);
    }
}
