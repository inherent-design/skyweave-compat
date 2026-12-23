/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.PrisonSpatialPlan.Point;
import design.inherent.skyweaveprison.world.RoomDirectory;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Describe one planned walk. Both directions stop outside the white trigger. */
enum RoomDirections {
    PAGE, OUT, BACK, HALL, ENTRY;

    // Keep the caption and hint paired. Only the running server constructs
    // hover events, whose codecs depend on native registries.
    interface Hints {
        void attach(MutableComponent move,Component hint);
    }

    private static String suffix(String target,boolean back) {
        return " "+target+(back ? " back" : "");
    }

    static Component link(CourtNetwork.Socket socket,RoomDirectory.Level level,int number,boolean back,String label) {
        String command=PrisonServer.roomSuggestion(socket,level).getString()+suffix(Integer.toString(number),back);
        return suggestion(command,label);
    }

    static Component hallLink(CourtNetwork.Socket socket,RoomDirectory.Level level,boolean back) {
        var command=PrisonServer.roomSuggestion(socket,level).getString()+suffix("hall",back);
        return suggestion(command,back ? "Hall to entry" : "Entry to hall");
    }

    static Component floorLink(CourtNetwork.Socket socket,RoomDirectory.Level level) {
        return suggestion(PrisonServer.roomSuggestion(socket,level).getString(),level.label());
    }

    private static Component suggestion(String command,String label) {
        return Component.literal(label).withStyle(style->style.withColor(ChatFormatting.AQUA)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND,command)));
    }

    private static String position(Point p,int offset) {
        return p.x()+" "+(p.y()+offset)+" "+p.z();
    }

    private static String instruction(Point from,Point to) {
        int dx=to.x()-from.x(),dz=to.z()-from.z();
        if ((dx==0)==(dz==0)) throw new IllegalStateException("Expected a straight corridor or stair");
        String direction=dx>0 ? "east" : dx<0 ? "west" : dz>0 ? "south" : "north";
        String verb=to.y()>from.y() ? "Climb" : to.y()<from.y() ? "Descend" : "Walk";
        return verb+" "+direction;
    }

    private static String following(List<Point> path,int i) {
        return i+1==path.size() ? "End of route." :
                "Then "+instruction(path.get(i),path.get(i+1)).toLowerCase(java.util.Locale.ROOT)+".";
    }

    // The route can fill the closed chat. Give each move its own bearings
    // without adding rows or assigning any action to a walking instruction.
    private static Component move(List<Point> path,int i,int offset,Hints hints) {
        var from=path.get(i-1);
        var to=path.get(i);
        var hint=Component.literal("Move "+i+" of "+(path.size()-1)+"\nStart at "+position(from,offset)
                +"\nStop at "+position(to,offset)+"\n"+following(path,i));
        var row=Component.literal(instruction(from,to)+"  "+position(to,offset));
        hints.attach(row,hint);
        return from.y()==to.y() ? row : row.withStyle(ChatFormatting.YELLOW);
    }

    record Route(String title,List<Point> path,Component reverse,Component page,String target,boolean back) {
        private String command(boolean returning) {
            return page.getString()+suffix(target,returning);
        }

        Component describe(int offset,Hints hints) {
            var rows=Component.empty();
            rows.append(Component.literal(title).withStyle(ChatFormatting.GOLD));
            rows.append("\nStart at "+position(path.getFirst(),offset));
            for (int i=1;i<path.size();i++) {
                // Twelve legs on the longest route. Keep every turn and all
                // three links in ten rows, with the stair color on just its leg.
                if (i%2==1) rows.append("\n");
                else rows.append(Component.literal(" | ").withStyle(ChatFormatting.GRAY));
                rows.append(move(path,i,offset,hints));
            }
            return rows.append("\n").append(reverse).append("  ")
                    .append(suggestion(command(back)+" next","Next move")).append("\n").append(page);
        }

        Component next(int x,double feetY,int z,int offset,Hints hints) {
            int index=RoomDirectory.nextMove(path,x,feetY-offset,z);
            var command=command(back);
            var body=Component.empty().append(Component.literal(title).withStyle(ChatFormatting.GOLD));
            if (index==path.size()) {
                body.append("\nArrived at "+position(path.getLast(),offset));
                body.append("\n").append(reverse);
            } else {
                if (index==0) {
                    body.append("\nOff the planned line. Check the full route.");
                } else {
                    body.append("\nMove "+index+" of "+(path.size()-1)+"\n");
                    body.append(move(path,index,offset,hints));
                    body.append("\n"+following(path,index));
                }
                body.append("\n").append(suggestion(command+" next","Check again"));
                // Only offer a reversal where the same feet also identify
                // a unique move toward the start. Recheck on submission.
                if (index>0) {
                    int other=RoomDirectory.nextMove(path.reversed(),x,feetY-offset,z);
                    if (other>0 && other<path.size())
                        body.append("  ").append(suggestion(command(!back)+" next","Turn back"));
                }
            }
            return body.append("  ").append(suggestion(command,"Full route")).append("\n").append(page);
        }
    }

    Route hall(CourtNetwork.Socket socket,RoomDirectory.Level level) {
        if (this!=HALL && this!=ENTRY) throw new IllegalStateException("Choose a chamber route");
        boolean back=this==ENTRY;
        var path=RoomDirectory.entryToHall(socket);
        return new Route(back ? "Ground hall to court entry" : "Court entry to ground hall",
                back ? path.reversed() : path,hallLink(socket,level,!back),
                PrisonServer.roomSuggestion(socket,level),"hall",back);
    }

    Route guide(CourtNetwork.Socket socket,RoomDirectory.Level level,List<RoomDirectory.Door> doors,int number) {
        if ((this!=OUT && this!=BACK) || number<1 || number>doors.size())
            throw new IllegalArgumentException("Choose a listed door on the "+level.argument()+" floor");
        var door=doors.get(number-1);
        boolean back=this==BACK;
        return new Route(back ? door.name()+" to ground hall" : "Ground hall to "+door.name(),
                back ? door.route().reversed() : door.route(),
                link(socket,level,number,!back,back ? "Show outward route" : "Show return route"),
                PrisonServer.roomSuggestion(socket,level),Integer.toString(number),back);
    }
}
