/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonServer;
import design.inherent.skyweaveprison.state.PrisonData;
import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.PrisonSpatialPlan;
import design.inherent.skyweaveprison.world.RoomDirectory;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Read actual delivered command results during the existing discovery waits.
 * Only the observer inspects the plan on the far side of a region boundary. */
final class PrisonRoomReview {
    private final CourtNetwork.Socket socket;
    private final SpatialPrisonGenerator generator;
    private final String prefix;
    private final JsonArray pages=new JsonArray();
    private Component listing;

    PrisonRoomReview(CourtNetwork.Socket socket,SpatialPrisonGenerator generator,JsonObject report) {
        this.socket=socket;
        this.generator=generator;
        prefix="/skyweave prison guide rooms "+socket.main().blockX()+" "+socket.exitY()+" "+socket.main().blockZ()+" ";
        report.addProperty("courtTurns",socket.turns());
        report.addProperty("courtRadius",socket.radius());
        report.add("roomPages",pages);
    }

    Component listing() { return listing; }

    private String suggestion(Component result,RoomDirectory.Level level,boolean directory) {
        var command=prefix+level.argument();
        String label=directory ? level.label() : command;
        var links=result.getSiblings().stream().filter(c->c.getString().equals(label)).toList();
        if (links.size()!=1) throw new IllegalStateException("Missing or duplicate "+command);
        var action=links.getFirst().getStyle().getClickEvent();
        if (action==null || action.getAction()!=ClickEvent.Action.SUGGEST_COMMAND || !command.equals(action.getValue())
                || directory && !links.getFirst().getStyle().isUnderlined())
            throw new IllegalStateException("Unsafe directory suggestion for "+command);
        return action.getValue();
    }

    boolean step(int age,JourneyPlayer player,JourneyPlayer peer) throws Exception {
        if (age<3 || age>12 || age%3!=0) return false;
        int index=age/3-1;
        if (player.guides()!=index || peer.guides()!=0)
            throw new IllegalStateException("Missing, repeated or misdirected guide "+index);
        var result=index==0 ? player.authorResult() : player.guide();
        var levels=RoomDirectory.Level.legacy();
        if (index==0) listing=result;
        else verify(result,levels[index-1]);
        if (index==levels.length) return true;
        var command=suggestion(result,levels[index],index!=0).substring(1);
        var source=player.createCommandSourceStack();
        var server=source.getServer();
        var dispatcher=server.getCommands().getDispatcher();
        if (source.hasPermission(2) || !PrisonCommandAssertions.denied(dispatcher,command,source))
            throw new IllegalStateException("Directory allowed for ordinary player");
        var data=PrisonData.get(server);
        var before=data.save(new CompoundTag(),server.registryAccess());
        var travel=PrisonServer.returnStatus(player);
        var author=source.withPermission(2);
        if (index==0) {
            var main=socket.main();
            String stale="skyweave prison guide rooms "+main.blockX()+" 49 "+main.blockZ()+" lower";
            String adjacent="skyweave prison guide rooms "+socket.approachX()+" "+socket.exitY()+" "+main.blockZ()+" lower";
            if (dispatcher.execute(stale,author)!=0 || dispatcher.execute(adjacent,author)!=0)
                throw new IllegalStateException("Directory accepted a mismatched exit");
        }
        if (dispatcher.execute(command,author)!=1 || travel.activeTrips()!=0
                || !travel.equals(PrisonServer.returnStatus(player))
                || !before.equals(data.save(new CompoundTag(),server.registryAccess())))
            throw new IllegalStateException("Directory failed or changed travel or personal progress");
        return false;
    }

    static String verifiedDoor(SpatialPrisonGenerator generator,RoomDirectory.Door door,Component page) {
        var at=door.entrance();
        int x=at.x()&255,z=at.z()&255;
        var plan=generator.district(at.x()>>8,at.z()>>8).structure();
        String line=door.name()+"  "+at.x()+" "+(at.y()+generator.profile.verticalOffset())+" "+at.z();
        if (page.getString().lines().filter(line::equals).count()!=1
                || !plan.standable(new PrisonSpatialPlan.Point(x,at.y()-1,z))
                || plan.volumes().stream().filter(v->v.id().startsWith("room/"+door.family()+"_")
                    && v.box().contains(x,at.y(),z)).count()!=1)
            throw new IllegalStateException("Reported door differs from clipped plan at "+line);
        return line;
    }

    private void verify(Component result,RoomDirectory.Level level) {
        var page=new JsonObject();
        pages.add(page);
        page.addProperty("command",prefix+level.argument());
        page.addProperty("text",result.getString());
        var links=new JsonArray();
        page.add("links",links);
        for (var other:RoomDirectory.Level.legacy()) if (other!=level) links.add(suggestion(result,other,true));
        var doors=new JsonArray();
        page.add("doors",doors);
        for (var door:generator.roomDoors(socket,level)) {
            doors.add(verifiedDoor(generator,door,result));
        }
        if (doors.size()!=(level==RoomDirectory.Level.UPPER ? 5 : 6))
            throw new IllegalStateException("Incomplete directory at "+level);
    }
}
