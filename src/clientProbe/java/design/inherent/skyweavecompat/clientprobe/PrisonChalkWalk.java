/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonHooks;
import design.inherent.skyweaveprison.PrisonServer;
import design.inherent.skyweaveprison.state.PrisonData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Fresh client fixture only. Supply one tool, then use the existing mappings
 * and the rendered crosshair. No packet construction or terrain changes. */
public final class PrisonChalkWalk {
    private static final BlockPos MARK = PrisonContactWalk.START.south(2);
    private static final BlockPos FLOOR = MARK.below(), WALL = MARK.south();
    private static final ResourceLocation CHALK = ResourceLocation.parse("chalk:chalk");
    private static final JsonArray packets = new JsonArray();
    private final UUID actor;
    private final BlockState floor, wall;
    private final CompoundTag ledger;
    private final int tool, empty;
    private final JsonObject trace = new JsonObject();
    private final JsonArray clicks = new JsonArray();
    private final boolean reopen;
    private Tag paidTool;
    private int index, wait, stable, frames;
    private boolean sent;

    private enum Action {
        DRAW_FLOOR(FLOOR, Direction.UP, "air", "up", 0),
        DRAW_WALL(WALL, Direction.NORTH, "up", "north,up", 1),
        ERASE_WALL(MARK, Direction.NORTH, "north,up", "up", 2),
        ERASE_FLOOR(MARK, Direction.UP, "up", "air", 2);

        final BlockPos target;
        final Direction face;
        final String before, after;
        final int damage;
        Action(BlockPos target, Direction face, String before, String after, int damage) {
            this.target=target; this.face=face; this.before=before; this.after=after; this.damage=damage;
        }
    }

    // Only the gated probe mixin writes here, on the integrated server.
    public static synchronized void received(Player player, PacketFlow flow, BlockPos at, Direction face, boolean handled) {
        if (packets.size()>=8) return;
        var row=new JsonObject();
        row.addProperty("actor",player.getUUID().toString());
        row.addProperty("server",flow==PacketFlow.SERVERBOUND && player instanceof ServerPlayer p
                && p.server.isSameThread() && p.level().dimension().equals(PrisonContent.DIMENSION));
        row.addProperty("tick",player.tickCount);
        row.addProperty("target",at.toShortString());
        row.addProperty("face",face.getName());
        row.addProperty("handled",handled);
        packets.add(row);
    }

    private static synchronized JsonArray removals() { return packets.deepCopy(); }

    PrisonChalkWalk(ServerPlayer player,JsonObject report,boolean reopen) {
        this.reopen=reopen;
        report.add("chalkWalk",trace);
        require(OptionalIntegrations.enabled(Feature.CHALK_SYMBOL_COMMIT) && PrisonHooks.marks!=null,
                "Chalk adapter unavailable");
        actor=player.getUUID();
        trace.addProperty("actor",actor.toString());
        trace.addProperty("provider","2.0.6");
        trace.addProperty("mark",MARK.toShortString());
        trace.add("clicks",clicks);
        var level=player.serverLevel();
        require(!PrisonStatusView.observe(player,PrisonContactWalk.START,PrisonContactWalk.EXIT,true).visited()
                && level.getBlockState(MARK).isAir() && level.getBlockEntity(MARK)==null
                && player.getOffhandItem().isEmpty() && removals().isEmpty(),"Dirty Chalk station");
        ledger=progress(player);
        floor=level.getBlockState(FLOOR);
        wall=level.getBlockState(WALL);
        trace.addProperty("floor",BuiltInRegistries.BLOCK.getKey(floor.getBlock()).toString());
        trace.addProperty("wall",BuiltInRegistries.BLOCK.getKey(wall.getBlock()).toString());
        require(trace.get("floor").getAsString().equals("create:cut_andesite_bricks")
                && trace.get("wall").getAsString().equals("minecraft:smooth_quartz")
                && floor.isFaceSturdy(level,FLOOR,Direction.UP) && wall.isFaceSturdy(level,WALL,Direction.NORTH)
                && BuiltInRegistries.ITEM.containsKey(CHALK),"Missing Chalk or generated supports");
        var inventory=player.getInventory();
        int[] free=java.util.stream.IntStream.range(0,9).filter(i->inventory.getItem(i).isEmpty()).toArray();
        require(free.length>=2,"Two empty hotbar slots required");
        tool=free[0]; empty=free[1];
        trace.addProperty("tool",tool);
        trace.addProperty("empty",empty);
        inventory.setItem(tool,new ItemStack(BuiltInRegistries.ITEM.get(CHALK)));
        player.inventoryMenu.broadcastChanges();
    }

    private static CompoundTag progress(ServerPlayer player) {
        return PrisonData.get(player.server).save(new CompoundTag(),player.registryAccess());
    }

    private JsonObject state(Player player) {
        var level=player.level();
        require(actor.equals(player.getUUID()) && level.dimension().equals(PrisonContent.DIMENSION)
                && player.blockPosition().equals(PrisonContactWalk.START) && player.onGround() && player.isAlive()
                && !player.isSpectator() && !player.isShiftKeyDown() && !player.getAbilities().flying
                && level.getBlockState(FLOOR)==floor && level.getBlockState(WALL)==wall
                && player.getOffhandItem().isEmpty() && player.getInventory().getItem(empty).isEmpty(),
                "Changed actor, approach or supports");
        var row=new JsonObject();
        row.addProperty("tick",player.tickCount);
        row.addProperty("selected",player.getInventory().selected);
        var stack=player.getInventory().getItem(tool);
        boolean paid=stack.getCount()==1 && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(CHALK);
        row.addProperty("damage",paid ? stack.getDamageValue() : -1);
        var data=new JsonObject();
        row.add("marks",data);
        String faces="air";
        if (level.getBlockState(MARK).isAir()) {
            if (level.getBlockEntity(MARK)!=null) faces="pending";
        } else {
            require(PrisonHooks.marks.mark(level.getBlockState(MARK)),"Unexpected target block");
            var entity=level.getBlockEntity(MARK);
            faces="pending";
            if (entity!=null) {
                var marks=entity.saveWithoutMetadata(level.registryAccess()).getCompound("Marks");
                if (!marks.isEmpty()) {
                    for (String face:marks.getAllKeys()) {
                        var mark=marks.getCompound(face);
                        var value=new JsonObject();
                        value.addProperty("symbol",mark.getString("symbol"));
                        value.addProperty("color",mark.getInt("color"));
                        data.add(face,value);
                    }
                    faces=String.join(",",new java.util.TreeSet<>(marks.getAllKeys()));
                }
            }
        }
        row.addProperty("faces",faces);
        return row;
    }

    JsonObject observe(ServerPlayer player) {
        require(player.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && ledger.equals(progress(player))
                && player.canInteractWithBlock(MARK,0) && player.canInteractWithBlock(WALL,0)
                && player.canInteractWithBlock(FLOOR,0),"Changed authority or reach");
        return state(player);
    }

    private static boolean matches(JsonObject row,int slot,int damage,String faces) {
        for (var mark:row.getAsJsonObject("marks").entrySet()) {
            var value=mark.getValue().getAsJsonObject();
            if (!value.get("symbol").getAsString().equals("chalk:dot") || value.get("color").getAsInt()!=0xffffff)
                return false;
        }
        return row.get("selected").getAsInt()==slot && row.get("damage").getAsInt()==damage
                && row.get("faces").getAsString().equals(faces);
    }

    boolean readyToSave() {
        return reopen && index==2 && !sent && paidTool==null;
    }

    // Only the original constructor supplies a tool. Compare the encoded stack
    // across registries, without retaining the old server or reinstalling items.
    JsonObject checkpoint(ServerPlayer player,boolean restoring) {
        var row=observe(player);
        require(index==2 && !sent && removals().isEmpty() && matches(row,tool,2,"north,up"),
                "Expected both paid faces before any attack");
        var stack=player.getInventory().getItem(tool).save(player.registryAccess());
        if (restoring) require(stack.equals(paidTool),"Changed saved Chalk stack");
        else {
            require(readyToSave(),"Repeated Chalk save");
            paidTool=stack.copy();
        }
        var status=PrisonStatusView.observe(player,PrisonContactWalk.START,PrisonContactWalk.EXIT,true);
        require(!status.visited(),"Unexpected visit during Chalk trial");
        var result=new JsonObject();
        result.addProperty("actor",actor.toString());
        result.addProperty("world",status.world().toString());
        result.addProperty("provider",status.provider());
        result.addProperty("profile",PrisonServer.profile(player.serverLevel()));
        result.addProperty("discovered",status.discovered());
        result.addProperty("visited",status.visited());
        result.add("server",row);
        return result;
    }

    JsonObject bothFaces(Minecraft mc) {
        var row=state(mc.player);
        require(matches(row,tool,2,"north,up") && removals().isEmpty()
                && mc.gameMode.getPlayerMode()==GameType.SURVIVAL && mc.getCameraEntity()==mc.player
                && mc.options.getCameraType().isFirstPerson() && !mc.options.keyUse.isDown()
                && !mc.options.keyAttack.isDown(),"Expected untouched client marks");
        return row;
    }

    boolean restored(Minecraft mc,JsonObject restored,JsonObject server) {
        require(matches(server,tool,2,"north,up"),"Restored server marks changed");
        var client=bothFaces(mc);
        if (++stable==1) {
            mc.player.setYRot(7);
            mc.player.setXRot(32);
        }
        if (!restored.has("frameSha256")) return false;
        restored.add("afterClient",client);
        restored.add("afterServer",server);
        stable=frames=0;
        return true;
    }

    boolean step(Minecraft mc,JsonObject server,int tick) {
        var player=mc.player;
        var client=state(player);
        var packetsNow=removals();
        trace.add("server",server);
        trace.add("client",client);
        trace.add("packets",packetsNow);
        var action=Action.values()[index];
        trace.addProperty("action",action.name());
        trace.addProperty("waitingForResult",sent);
        trace.addProperty("waitTicks",wait);
        require(++wait<=100 && mc.gameMode.getPlayerMode()==GameType.SURVIVAL
                && mc.getCameraEntity()==player && mc.options.getCameraType().isFirstPerson()
                && !mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown(),"Chalk input interrupted or timed out");
        boolean erase=index>=2;
        int slot=erase ? empty : tool;
        if (wait==1 && player.getInventory().selected!=slot) KeyMapping.click(mc.options.keyHotbarSlots[slot].getKey());
        if (!sent) {
            var aim=Vec3.atCenterOf(MARK).relative(action.face,-.5).subtract(player.getEyePosition());
            player.setYRot((float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));
            player.setXRot((float)Math.toDegrees(Math.atan2(-aim.y,aim.horizontalDistance())));
            if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK) return false;
            trace.addProperty("outline",hit.getBlockPos().toShortString());
            trace.addProperty("face",hit.getDirection().getName());
            if (wait<6 || !hit.getBlockPos().equals(action.target) || hit.getDirection()!=action.face
                    || !matches(client,slot,action.damage,action.before) || !matches(server,slot,action.damage,action.before))
                return false;
            var click=new JsonObject();
            clicks.add(click);
            if (reopen) click.addProperty("at",tick);
            click.addProperty("action",action.name());
            click.addProperty("target",hit.getBlockPos().toShortString());
            click.addProperty("face",hit.getDirection().getName());
            click.add("client",client);
            click.add("server",server);
            var key=erase ? mc.options.keyAttack : mc.options.keyUse;
            click.addProperty("mapping",key.getName());
            KeyMapping.click(key.getKey());
            sent=true;
            return false;
        }
        int damage=erase ? 2 : action.damage+1;
        if (!matches(server,slot,damage,action.after) || !matches(client,slot,damage,action.after)) {
            require(stable==0,"Chalk state regressed");
            return false;
        }
        if (++stable==1) {
            // Keep the two faces clear of the crosshair in each comparison.
            player.setYRot(7);
            player.setXRot(32);
        }
        var click=clicks.get(index).getAsJsonObject();
        if (!click.has("frameSha256")) return false;
        require(packetsNow.size()==Math.max(0,index-1),"Unexpected removal count");
        if (erase) {
            var packet=packetsNow.get(index-2).getAsJsonObject();
            require(packet.get("actor").getAsString().equals(actor.toString()) && packet.get("server").getAsBoolean()
                    && packet.get("handled").getAsBoolean() && packet.get("target").getAsString().equals(MARK.toShortString())
                    && packet.get("face").getAsString().equals(action.face.getName()),"Wrong Chalk handler result");
        }
        click.add("afterClient",client);
        click.add("afterServer",server);
        if (reopen) click.addProperty("finishedAt",tick);
        sent=false;
        wait=stable=frames=0;
        return ++index==Action.values().length;
    }

    void capture(Minecraft mc,Path root,JsonObject restored) throws Exception {
        if (restored==null && !sent) return;
        // Let item labels and the provider's short-lived particles settle.
        if (stable<(reopen?55:10) || !mc.levelRenderer.isSectionCompiled(MARK) || ++frames<4) return;
        var click=restored==null?clicks.get(index).getAsJsonObject():restored;
        if (click.has("frameSha256")) return;
        require(Math.abs(mc.player.getYRot()-7)<.1 && Math.abs(mc.player.getXRot()-32)<.1
                && !mc.options.hideGui,"Expected comparison angle and visible HUD");
        var name=restored==null?Action.values()[index].name().toLowerCase(Locale.ROOT):"reopen";
        var frame=root.resolve("chalk-"+name).resolve("frame.jpg");
        if (PrisonFrameCapture.capture(mc,frame,image->{})) {
            if (reopen) {
                click.addProperty("x",mc.player.getX());
                click.addProperty("feetY",mc.player.getY());
                click.addProperty("z",mc.player.getZ());
                click.addProperty("yaw",mc.player.getYRot());
                click.addProperty("pitch",mc.player.getXRot());
                click.addProperty("fov",mc.options.fov().get());
                click.addProperty("guiScale",mc.options.guiScale().get());
            }
            click.addProperty("captured",mc.player.tickCount);
            click.addProperty("frameSha256",HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(frame))));
        }
    }

    private static void require(boolean ok,String message) {
        if (!ok) throw new IllegalStateException(message);
    }
}
