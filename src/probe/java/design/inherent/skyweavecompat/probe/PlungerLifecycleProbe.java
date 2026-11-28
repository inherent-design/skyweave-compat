/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.simibubi.create.content.kinetics.chainConveyor.ServerChainConveyorHandler;
import design.inherent.skyweavecompat.parachutist.RopeFlight;
import dev.simulated_team.simulated.content.entities.launched_plunger.LaunchedPlungerEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Controlled native source APIs after a completed client ride, not additional input or moving-host proof. */
final class PlungerLifecycleProbe {
    static JsonObject run(ServerPlayer player, LaunchedPlungerEntity first, LaunchedPlungerEntity second) throws Exception {
        check(player.server.isSameThread(), "Plunger kernel left owner thread");
        var result=new JsonObject();var rows=new JsonArray();result.add("cases",rows);
        result.addProperty("scope","Completed native plunger journey followed by controlled native setOther/setOwner/collision/reset/removal APIs and explicit adapter requests. No direct synced-data, controller or private owner-state writes; not physical input, moving hosts or actual session replacement.");
        var position=player.position();
        row(rows,"native-stop-retired",player,false);
        near(player,first,second);
        ServerChainConveyorHandler.handleTTLPacket(player);
        row(rows,"generic-ttl-is-not-pair-authority",player,false);
        RopeFlight.received(player,UUID.randomUUID(),false);
        row(rows,"unknown-source-refused",player,false);
        request(player,first);
        row(rows,"real-pair-request",player,true);
        var admitted=((RopeFlight.Owner)player).skyweave$ropeFlight();
        request(player,second);
        check(((RopeFlight.Owner)player).skyweave$ropeFlight()==admitted,"Other endpoint replaced the same pair's captured state");
        row(rows,"other-endpoint-refreshes-same-state",player,true);
        for(var source:new LaunchedPlungerEntity[]{first,second}) {
            var other=source==first?second:first;String side=source==first?"first":"second";
            source.setOther(null);
            row(rows,side+"-native-unlink-retires",player,false);
            source.setOther(other);
            row(rows,side+"-restored-link-needs-request",player,false);
            request(player,source);
            row(rows,side+"-restored-link-fresh-request",player,true);

            var block=source.getData(LaunchedPlungerEntity.PLUNGED_BLOCK_POS);
            var direction=source.getData(LaunchedPlungerEntity.PLUNGED_DIRECTION);
            collide(source,new BlockPos(block),direction);
            check(source.getData(LaunchedPlungerEntity.PLUNGED_BLOCK_POS)==block,"Native equal-value collision replaced its synced position record");
            row(rows,side+"-native-equal-anchor-retains",player,true);
            var replacement=block.offset(1,0,0);
            check(!player.serverLevel().getBlockState(replacement).isAir(),"Replacement anchor is not an owned target");
            collide(source,replacement,direction);
            row(rows,side+"-native-new-anchor-retires",player,false);
            collide(source,block,direction);
            row(rows,side+"-restored-anchor-needs-request",player,false);
            request(player,source);
            row(rows,side+"-restored-anchor-fresh-request",player,true);

            var state=player.serverLevel().getBlockState(block);
            check(!state.isAir(),"Original anchor lacks a native block");
            player.serverLevel().setBlock(block,Blocks.AIR.defaultBlockState(),3);
            row(rows,side+"-missing-anchor-retires-before-projectile-tick",player,false);
            player.serverLevel().setBlock(block,state,3);
            row(rows,side+"-restored-block-needs-request",player,false);
            request(player,source);
            row(rows,side+"-restored-block-fresh-request",player,true);

            source.resetPlunged();
            check(!source.isPlunged(),"Original reset did not withdraw anchor");
            row(rows,side+"-native-reset-retires",player,false);
            request(player,source);
            row(rows,side+"-unplunged-request-refused",player,false);
            collide(source,block,direction);
            row(rows,side+"-native-reanchor-needs-request",player,false);
            request(player,source);
            row(rows,side+"-native-reanchor-fresh-request",player,true);
        }
        var replacementOwner=EntityType.PIG.create(player.serverLevel());
        check(replacementOwner!=null,"Native replacement owner missing");
        replacementOwner.setPos(player.position());
        check(player.serverLevel().addFreshEntity(replacementOwner),"Replacement owner was not admitted");
        try {
            first.setOwner(replacementOwner);
            row(rows,"native-owner-replacement-retires",player,false);
            request(player,first);
            row(rows,"fresh-request-can-capture-new-live-owner",player,true);
            replacementOwner.setHealth(0);
            check(!replacementOwner.isAlive(),"Owner death control lacks dead owner");
            row(rows,"captured-owner-death-retires",player,false);
            first.setOwner(player);
            row(rows,"restored-owner-needs-request",player,false);
            request(player,first);
            row(rows,"restored-owner-fresh-request",player,true);
        } finally { first.setOwner(player);replacementOwner.discard(); }

        for(int i=0;i<19;i++)ServerChainConveyorHandler.tick();
        row(rows,"last-native-lifetime-tick",player,true);
        ServerChainConveyorHandler.handleTTLPacket(player);
        RopeFlight.received(player,UUID.randomUUID(),false);
        ServerChainConveyorHandler.tick();
        check(ServerChainConveyorHandler.hangingPlayers.getInt(player.getUUID())>0,"Unrelated generic TTL was not live");
        row(rows,"generic-refresh-cannot-extend-pair-lifetime",player,false);
        request(player,first);
        row(rows,"fresh-request-after-expiry",player,true);
        first.discard();
        check(first.isRemoved() && second.isRemoved(),"Original removal did not retire both linked sources");
        row(rows,"native-removal-retires-pair",player,false);
        request(player,second);
        row(rows,"removed-peer-request-refused",player,false);
        player.connection.teleport(position.x,position.y,position.z,player.getYRot(),player.getXRot());
        result.addProperty("nativeRemovalRetiredBoth",true);result.addProperty("passed",true);return result;
    }

    private static void collide(LaunchedPlungerEntity source,BlockPos block,Direction direction) throws Exception {
        var method=LaunchedPlungerEntity.class.getDeclaredMethod("onHitBlock",BlockHitResult.class);method.setAccessible(true);
        var hit=Vec3.atCenterOf(block).add(Vec3.atLowerCornerOf(direction.getNormal()).scale(.5));
        method.invoke(source,new BlockHitResult(hit,direction,block,false));
    }
    private static void near(ServerPlayer player,LaunchedPlungerEntity first,LaunchedPlungerEntity second) {
        var point=first.getAttachmentPos().lerp(second.getAttachmentPos(),.5);
        player.absMoveTo(point.x,point.y-player.getEyeHeight(),point.z,player.getYRot(),player.getXRot());
    }
    private static void request(ServerPlayer player,LaunchedPlungerEntity source) {
        ServerChainConveyorHandler.handleTTLPacket(player);RopeFlight.received(player,source.getUUID(),false);
    }
    private static void row(JsonArray rows,String name,ServerPlayer player,boolean expected) {
        check(rows.size()<80,"Plunger case bound exceeded");boolean actual=RopeFlight.blocked(player);
        check(actual==expected,name+": blocked="+actual);
        var row=new JsonObject();row.addProperty("case",name);row.addProperty("blocked",actual);
        row.addProperty("ownerStatePresent",((RopeFlight.Owner)player).skyweave$ropeFlight()!=null);
        row.addProperty("nativeTick",ServerChainConveyorHandler.ticks);row.addProperty("nativeTtl",ServerChainConveyorHandler.hangingPlayers.getInt(player.getUUID()));rows.add(row);
    }
    private static void check(boolean value,String message) { if(!value)throw new AssertionError(message); }
}
