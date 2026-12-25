/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.RoomDirectory;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;

/** Follow the delivered suggestions and feed their printed turns to the collision walk. */
final class PrisonDoorWalks implements CommandSource {
    private static final Pattern TURN=Pattern.compile(
            "(?:Start at |(?:Walk|Climb|Descend) (?:north|south|east|west)  )(-?\\d+) (\\d+) (-?\\d+)");
    private final MinecraftServer server;
    private final List<Component> messages=new ArrayList<>();

    PrisonDoorWalks(MinecraftServer server) { this.server=server; }

    public void sendSystemMessage(Component message) { messages.add(message); }
    public boolean acceptsSuccess() { return true; }
    public boolean acceptsFailure() { return true; }
    public boolean shouldInformAdmins() { return false; }

    private Component run(String command) throws CommandSyntaxException {
        var source=server.createCommandSourceStack().withSource(this);
        var dispatcher=server.getCommands().getDispatcher();
        messages.clear();
        if (!PrisonCommandAssertions.denied(dispatcher,command,source.withPermission(0))
                || !PrisonCommandAssertions.denied(dispatcher,command,source.withPermission(1))
                || dispatcher.execute(command,source.withPermission(2))!=1 || messages.size()!=1
                || !(messages.getFirst().getContents() instanceof TranslatableContents content)
                || !content.getKey().equals("skyweave_prison.authoring.guide") || content.getArgs().length!=1
                || !(content.getArgs()[0] instanceof Component result))
            throw new IllegalStateException("Invalid command access or reply for "+command);
        return result;
    }

    // The command source may wrap a failure in a colored parent.
    private static boolean refused(Component message) {
        if (message.getContents() instanceof TranslatableContents content
                && content.getKey().equals("skyweave_prison.authoring.failed")) return true;
        return message.getSiblings().stream().anyMatch(PrisonDoorWalks::refused);
    }

    private static String suggestion(Component page,String label,String command) {
        var links=page.getSiblings().stream().filter(c->label.equals(c.getString())).toList();
        if (links.size()!=1) throw new IllegalStateException("Expected one link for "+label);
        var click=links.getFirst().getStyle().getClickEvent();
        if (click==null || click.getAction()!=ClickEvent.Action.SUGGEST_COMMAND || !click.getValue().equals("/"+command))
            throw new IllegalStateException("Wrong route link for "+label);
        return click.getValue().substring(1);
    }

    private static List<BlockPos> turns(Component guide, JsonObject record, String direction) {
        if (guide.getString().lines().count()>10) throw new IllegalStateException("Oversized route");
        var command=record.get("command").getAsString()+(direction.equals("back") ? " back" : "");
        record.addProperty(direction+"Next",suggestion(guide,"Next move",command+" next"));
        var lines=guide.getString().replace(" | ","\n").lines().toList();
        var path=new ArrayList<BlockPos>();
        for (var line:lines.subList(1,lines.size()-2)) {
            var m=TURN.matcher(line);
            if (!m.matches()) throw new IllegalStateException("Invalid room instruction "+line);
            path.add(new BlockPos(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3))));
        }
        // Verify the command's native components before walking the printed route.
        var hints=new JsonArray();
        record.add(direction+"Hints",hints);
        var moves=guide.getSiblings().stream().filter(part->part.getStyle().getHoverEvent()!=null).toList();
        if (moves.size()!=path.size()-1) throw new IllegalStateException("Missing walking hints");
        for (int i=1;i<path.size();i++) {
            var part=moves.get(i-1);
            var hint=part.getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_TEXT);
            if (hint!=null) hints.add(hint.getString());
            String next=i==moves.size() ? "End of route." :
                    "Then "+lines.get(i+2).split("  ")[0].toLowerCase(java.util.Locale.ROOT)+".";
            String expected="Move "+i+" of "+moves.size()+"\nStart at "+path.get(i-1).toShortString().replace(",","")
                    +"\nStop at "+path.get(i).toShortString().replace(",","")+"\n"+next;
            if (!part.getString().equals(lines.get(i+1)) || part.getStyle().getClickEvent()!=null
                    || hint==null || !expected.equals(hint.getString()))
                throw new IllegalStateException("Wrong walking hint on move "+i);
        }
        return List.copyOf(path);
    }

    private void reject(String command) throws CommandSyntaxException {
        var operator=server.createCommandSourceStack().withSource(this).withPermission(2);
        messages.clear();
        if (server.getCommands().getDispatcher().execute(command,operator)!=0 || messages.size()!=1
                || !refused(messages.getFirst()))
            throw new IllegalStateException("Expected refusal for "+command);
    }

    void select(CourtNetwork.Socket socket,SpatialPrisonGenerator generator,JsonObject report,
                Map<String,List<BlockPos>> walks,Map<Integer,BlockPos> exits) throws CommandSyntaxException {
        var review=new JsonObject();
        report.add("doorWalks",review);
        review.addProperty("radius",socket.radius());
        review.addProperty("turns",socket.turns());
        String prefix="skyweave prison guide rooms "+socket.main().blockX()+" "+socket.exitY()+" "+socket.main().blockZ()+" ";
        reject(prefix+"upper 6");
        for (var floor:RoomDirectory.Level.legacy()) {
            var command=prefix+floor.argument();
            var page=run(command);
            suggestion(page,"Entry to hall",command+" hall");
            suggestion(page,"Hall to entry",command+" hall back");
            var doors=generator.roomDoors(socket,floor);
            if (doors.size()!=(floor==RoomDirectory.Level.UPPER ? 5 : 6))
                throw new IllegalStateException("Incomplete door list on "+floor);
            for (int i=0;i<doors.size();i++) {
                var door=doors.get(i);
                var route=door.route().stream().map(p->new BlockPos(p.x(),p.y()+generator.profile.verticalOffset(),p.z())).toList();
                var label=PrisonRoomReview.verifiedDoor(generator,door,page);
                var selected=suggestion(page,label,command+" "+(i+1));
                var out=run(selected);
                var back=run(suggestion(out,"Show return route",selected+" back"));
                suggestion(back,"Show outward route",selected);
                for (var guide:List.of(out,back)) suggestion(guide,"/"+command,command);
                String name="door-"+floor.argument()+"-"+(i+1);
                var row=new JsonObject();
                review.add(name,row);
                row.addProperty("command",selected);
                row.addProperty("door",label);
                row.addProperty("out",out.getString());
                row.addProperty("back",back.getString());
                var path=turns(out,row,"out");
                if (!path.equals(route) || !turns(back,row,"back").equals(path.reversed()) || walks.putIfAbsent(name,path)!=null)
                    throw new IllegalStateException("Delivered route differs from plan for "+selected);
            }
        }
        for (int height:new int[]{49,73,97}) {
            var exit=exits.get(height);
            var owner=generator.socketAt(exit);
            int other=height==49 ? 73 : 49;
            reject("skyweave prison guide rooms "+exit.getX()+" "+other+" "+exit.getZ()+" lower hall");
            reject("skyweave prison guide rooms "+owner.approachX()+" "+height+" "+exit.getZ()+" lower hall back");
            String base="skyweave prison guide rooms "+exit.getX()+" "+height+" "+exit.getZ()+" ";
            String command=base+"lower";
            var page=run(command);
            if (page.getString().lines().count()!=10) throw new IllegalStateException("Wrong lower page length");
            for (var floor:List.of(RoomDirectory.Level.MIDDLE,RoomDirectory.Level.UPPER))
                suggestion(page,floor.label(),base+floor.argument());
            int number=0;
            for (var door:generator.roomDoors(owner,RoomDirectory.Level.LOWER)) {
                var at=door.entrance();
                String label=door.name()+"  "+at.x()+" "+(at.y()+generator.profile.verticalOffset())+" "+at.z();
                suggestion(page,label,command+" "+(++number));
            }
            if (number!=6) throw new IllegalStateException("Missing lower doors");
            var selected=suggestion(page,"Entry to hall",command+" hall");
            var out=run(selected);
            var reverse=suggestion(page,"Hall to entry",selected+" back");
            var back=run(suggestion(out,"Hall to entry",reverse));
            suggestion(back,"Entry to hall",selected);
            for (var guide:List.of(out,back)) suggestion(guide,"/"+command,command);
            var key="hall-"+height;
            var row=new JsonObject();
            review.add(key,row);
            row.addProperty("command",selected);
            row.addProperty("page",page.getString());
            row.addProperty("out",out.getString());
            row.addProperty("back",back.getString());
            var path=turns(out,row,"out");
            int offset=generator.profile.verticalOffset();
            var hall=generator.roomDoors(owner,RoomDirectory.Level.LOWER).getFirst().route().getFirst();
            var expected=RoomDirectory.entryToHall(owner).stream()
                    .map(p->new BlockPos(p.x(),p.y()+offset,p.z())).toList();
            if (!path.getFirst().equals(new BlockPos(owner.approachX(),height,exit.getZ()))
                    || !path.getLast().equals(new BlockPos(hall.x(),hall.y()+offset,hall.z()))
                    || !path.equals(expected) || !turns(back,row,"back").equals(path.reversed())
                    || walks.putIfAbsent(key,path)!=null)
                throw new IllegalStateException("Broken court entry route for "+selected);
        }
    }
}
