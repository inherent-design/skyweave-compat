/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.MainIslands;
import design.inherent.skyweaveprison.world.HousingSurvey;
import design.inherent.skyweaveprison.world.RoomDirectory;
import design.inherent.skyweaveprison.world.PrisonSpatialPlan.Point;
import java.util.List;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CourtListingTest {
    private final java.util.Map<Component,Component> details=new java.util.IdentityHashMap<>();

    @Test void directoryUsesTheExitHeightForLinksAndStandingHeightForDoors() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,-1,42),-1115,390,-1361,
                -1215,300,-1461,-1015,500,-1261);
        var headings=List.of("south","west","north","east");
        for (int turns=0;turns<4;turns++) {
            var socket=new CourtNetwork.Socket(main,turns,16,65,24);
            var door=new RoomDirectory.Door("maintenance","Maintenance",1,List.of(
                    new Point(1,17,2),new Point(1,17,3),new Point(-152,17,-195),new Point(-168,53,-172)));
            var page=PrisonServer.roomPage(socket,RoomDirectory.Level.MIDDLE,List.of(door),32);
            assertEquals("Middle rooms at Y85. Face "+headings.get(turns)+" at Y49.",
                    page.getString().lines().findFirst().orElseThrow());
            assertEquals("Entry to hall  Hall to entry  Lower  Upper",page.getString().lines().toList().get(1));
            assertEquals("Left stair at -152 49 -195  Climb to Y55, Y85",page.getString().lines().toList().get(2));
            assertTrue(page.getString().contains("Maintenance  -168 85 -172"));
            var links=page.getSiblings().stream().filter(c->c.getStyle().getClickEvent()!=null).toList();
            assertEquals(5,links.size());
            for (int i=0;i<2;i++) {
                var link=links.get(i);
                var click=link.getStyle().getClickEvent();
                assertEquals(i==0 ? "Entry to hall" : "Hall to entry",link.getString());
                assertTrue(link.getStyle().isUnderlined());
                assertEquals(ClickEvent.Action.SUGGEST_COMMAND,click.getAction());
                assertEquals("/skyweave prison guide rooms -140 73 -171 middle hall"+(i==0 ? "" : " back"),click.getValue());
            }
            var doorLink=links.getLast();
            assertEquals("Maintenance  -168 85 -172",doorLink.getString());
            assertEquals(ClickEvent.Action.SUGGEST_COMMAND,doorLink.getStyle().getClickEvent().getAction());
            assertEquals("/skyweave prison guide rooms -140 73 -171 middle 1",doorLink.getStyle().getClickEvent().getValue());
            assertTrue(doorLink.getStyle().isUnderlined());
            links=links.subList(2,4);
            for (var link:links) {
                var click=link.getStyle().getClickEvent();
                assertEquals(ClickEvent.Action.SUGGEST_COMMAND,click.getAction());
                assertTrue(link.getStyle().isUnderlined());
                assertEquals("/skyweave prison guide rooms -140 73 -171 "+link.getString().toLowerCase(java.util.Locale.ROOT),
                        click.getValue());
            }
        }
    }
    private List<String> instructions(Component guide) {
        var lines=guide.getString().lines().toList();
        assertTrue(lines.size()<=10);
        assertTrue(lines.get(lines.size()-2).endsWith("  Next move"));
        var moveLink=guide.getSiblings().stream().filter(c->c.getString().equals("Next move")).toList();
        assertEquals(1,moveLink.size());
        assertTrue(moveLink.getFirst().getStyle().isUnderlined());
        assertEquals(ClickEvent.Action.SUGGEST_COMMAND,moveLink.getFirst().getStyle().getClickEvent().getAction());
        var legs=lines.subList(2,lines.size()-2);
        for (int i=0;i<legs.size();i++) {
            int count=legs.get(i).split(" \\| ",-1).length;
            assertTrue(count==2 || count==1 && i==legs.size()-1);
        }
        var expanded=guide.getString().replace(" | ","\n").lines().toList();
        var moves=expanded.subList(2,expanded.size()-2);
        var hints=guide.getSiblings().stream().filter(details::containsKey).toList();
        assertEquals(moves.size(),hints.size());
        var start=expanded.get(1).substring("Start at ".length());
        for(int i=0;i<hints.size();i++) {
            var part=hints.get(i);
            assertEquals(moves.get(i),part.getString());
            assertNull(part.getStyle().getClickEvent());
            var text=details.get(part);
            assertNotNull(text);
            var stop=moves.get(i).split("  ")[1];
            var next=i+1==moves.size() ? "End of route." :
                    "Then "+moves.get(i+1).split("  ")[0].toLowerCase(java.util.Locale.ROOT)+".";
            assertEquals(List.of("Move "+(i+1)+" of "+moves.size(),"Start at "+start,"Stop at "+stop,next),
                    text.getString().lines().toList());
            start=stop;
        }
        return expanded;
    }

    @Test void chamberDirectionsPreserveFloorAndExitAcrossEveryFlight() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,-1,42),-1115,390,-1361,
                -1215,300,-1461,-1015,500,-1261);
        for (int turns=0;turns<4;turns++) for (int rise:new int[]{0,24,48}) {
            var socket=new CourtNetwork.Socket(main,turns,16,65,rise);
            for (var floor:RoomDirectory.Level.legacy()) {
                var out=instructions(RoomDirections.HALL.hall(socket,floor).describe(32,details::put));
                var back=instructions(RoomDirections.ENTRY.hall(socket,floor).describe(32,details::put));
                var arrival="-138 "+(49+rise)+" -171";
                var command="/skyweave prison guide rooms -140 "+(49+rise)+" -171 "+floor.argument();
                assertEquals("Start at "+arrival,out.get(1));
                assertTrue(back.get(back.size()-3).endsWith("  "+arrival));
                assertEquals("Start at "+out.get(out.size()-3).split("  ")[1],back.get(1));
                assertEquals(rise/12,out.stream().filter(l->l.startsWith("Descend ")).count());
                assertEquals(rise/12,back.stream().filter(l->l.startsWith("Climb ")).count());
                assertEquals(command,out.getLast());
                assertEquals(command,back.getLast());
            }
        }
    }

    @Test void northCourtUsesTheNearLaneBeforeTheTwoFlights() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,-1,42),-1115,390,-1361,
                -1215,300,-1461,-1015,500,-1261);
        var socket=new CourtNetwork.Socket(main,2,16,65,24);
        var out=RoomDirections.HALL.hall(socket,RoomDirectory.Level.LOWER).describe(32,details::put);
        var back=RoomDirections.ENTRY.hall(socket,RoomDirectory.Level.LOWER).describe(32,details::put);
        var page="/skyweave prison guide rooms -140 73 -171 lower";
        assertEquals(List.of("Court entry to ground hall","Start at -138 73 -171","Walk east  -136 73 -171",
                "Descend south  -136 61 -155","Walk west  -144 61 -155","Descend north  -144 49 -171",
                "Walk north  -144 49 -173","Walk east  -140 49 -173","Walk north  -140 49 -175",
                "Hall to entry  Next move",page),instructions(out));
        assertEquals(List.of("Ground hall to court entry","Start at -140 49 -175","Walk south  -140 49 -173",
                "Walk west  -144 49 -173","Walk south  -144 49 -171","Climb south  -144 61 -155",
                "Walk east  -136 61 -155","Climb north  -136 73 -171","Walk west  -138 73 -171",
                "Entry to hall  Next move",page),instructions(back));
        for (var guide:List.of(out,back)) {
            var links=guide.getSiblings().stream().map(c->c.getStyle().getClickEvent())
                    .filter(java.util.Objects::nonNull).toList();
            assertTrue(links.stream().allMatch(l->l.getAction()==ClickEvent.Action.SUGGEST_COMMAND));
            assertEquals(List.of(page+(guide==out ? " hall back" : " hall"),
                    page+(guide==out ? " hall next" : " hall back next"),page),
                    links.stream().map(ClickEvent::getValue).toList());
        }
    }

    @Test void returnGuideReversesStairAndPreservesSignedExitAndPage() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,-1,42),-1115,390,-1361,
                -1215,300,-1461,-1015,500,-1261);
        var socket=new CourtNetwork.Socket(main,0,16,65,24);
        var door=new RoomDirectory.Door("gallery","Stacked gallery",1,List.of(
                new Point(-140,17,-167),new Point(-140,17,-147),new Point(-128,17,-147),
                new Point(-128,23,-139),new Point(-112,23,-139)));
        var out=RoomDirections.OUT.guide(socket,RoomDirectory.Level.LOWER,List.of(door),1).describe(32,details::put);
        var back=RoomDirections.BACK.guide(socket,RoomDirectory.Level.LOWER,List.of(door),1).describe(32,details::put);
        assertEquals(List.of("Ground hall to Stacked gallery","Start at -140 49 -167",
                "Walk south  -140 49 -147","Walk east  -128 49 -147","Climb south  -128 55 -139",
                "Walk east  -112 55 -139","Show return route  Next move","/skyweave prison guide rooms -140 73 -171 lower"),
                instructions(out));
        assertTrue(String.join("\n",instructions(back)).startsWith("Stacked gallery to ground hall\nStart at -112 55 -139\n"
                +"Walk west  -128 55 -139\nDescend north  -128 49 -147\nWalk west  -140 49 -147\n"
                +"Walk north  -140 49 -167\nShow outward route"));
        for (var guide:List.of(out,back)) {
            var links=guide.getSiblings().stream().map(c->c.getStyle().getClickEvent())
                    .filter(java.util.Objects::nonNull).toList();
            assertEquals(3,links.size());
            assertEquals("/skyweave prison guide rooms -140 73 -171 lower 1"+(guide==out ? "" : " back")+" next",
                    links.get(1).getValue());
            assertTrue(links.stream().allMatch(l->l.getAction()==ClickEvent.Action.SUGGEST_COMMAND));
            assertEquals("/skyweave prison guide rooms -140 73 -171 lower 1"+(guide==out ? " back" : ""),links.getFirst().getValue());
            assertEquals("/skyweave prison guide rooms -140 73 -171 lower",links.getLast().getValue());
        }
        for (int number:new int[]{0,2,6})
            assertThrows(IllegalArgumentException.class,()->RoomDirections.OUT.guide(
                    socket,RoomDirectory.Level.UPPER,List.of(door),number));
    }

    @Test void bothWingsGiveTheThreeRealStairTurnsForEveryUpperCourtRotation() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,-1,42),-1115,390,-1361,
                -1215,300,-1461,-1015,500,-1261);
        var compass=List.of("south","west","north","east");
        for (int turns=0;turns<4;turns++) for (int radius:new int[]{16,24,32}) for (int side:new int[]{1,-1}) {
            var socket=new CourtNetwork.Socket(main,turns,radius,65,48);
            var path=new HousingSurvey.Wing("gallery",socket,side,66).approach();
            var door=new RoomDirectory.Door("gallery","Stacked gallery",side,path);
            var out=RoomDirections.OUT.guide(socket,RoomDirectory.Level.UPPER,List.of(door),1).describe(32,details::put);
            var back=RoomDirections.BACK.guide(socket,RoomDirectory.Level.UPPER,List.of(door),1).describe(32,details::put);
            var up=instructions(out).stream().filter(line->line.startsWith("Climb")).toList();
            var down=instructions(back).stream().filter(line->line.startsWith("Descend")).toList();
            assertEquals(3,up.size());
            assertEquals(3,down.size());
            for (int i=0;i<3;i++) {
                int facing=i==0 ? turns : (turns+2)%4;
                assertTrue(up.get(i).startsWith("Climb "+compass.get(facing)+"  "));
                assertTrue(up.get(i).contains(" "+(55+i*30)+" "));
                assertTrue(down.get(2-i).startsWith("Descend "+compass.get((facing+2)%4)+"  "));
            }
            assertTrue(back.getString().endsWith("/skyweave prison guide rooms -140 97 -171 upper"));
        }
    }

    private static List<String> suggested(Component message) {
        return message.getSiblings().stream().map(row->row.getStyle().getClickEvent())
                .filter(java.util.Objects::nonNull).map(event->{
                    assertEquals(ClickEvent.Action.SUGGEST_COMMAND,event.getAction());
                    return event.getValue();
                }).toList();
    }

    @Test void switchbacksSelectTheOutgoingMoveAtThePlayersHeight() {
        var main=new MainIslands.Main(new MainIslands.Key(0,0,42),1704,390,5808,
                1604,300,5708,1804,500,5908);
        var socket=new CourtNetwork.Socket(main,0,24,65,48);
        var out=RoomDirections.HALL.hall(socket,RoomDirectory.Level.LOWER);
        var page="/skyweave prison guide rooms 213 97 726 lower";
        var first=out.next(209,85,710,32,details::put);
        assertEquals(List.of("Court entry to ground hall","Move 4 of 12","Walk east  217 85 710",
                "Then descend south.","Check again  Turn back  Full route",page),first.getString().lines().toList());
        assertEquals(List.of(page+" hall next",page+" hall back next",page+" hall",page),suggested(first));
        assertEquals("Move 4 of 12\nStart at 209 85 710\nStop at 217 85 710\nThen descend south.",
                details.get(first.getSiblings().stream().filter(details::containsKey).findFirst().orElseThrow()).getString());
        var second=out.next(209,61,710,32,details::put);
        assertTrue(second.getString().contains("Move 8 of 12\nWalk east  217 61 710"));
        var back=RoomDirections.ENTRY.hall(socket,RoomDirectory.Level.LOWER);
        var tread=back.next(209,61.5,712,32,details::put);
        assertTrue(tread.getString().contains("Climb south  209 73 726"));
        assertEquals(List.of(page+" hall back next",page+" hall next",page+" hall back",page),suggested(tread));
        for (double height:new double[]{49,61.5,73,85.25,97}) {
            var lost=out.next(209,height,710,32,details::put);
            assertEquals(List.of("Court entry to ground hall","Off the planned line. Check the full route.",
                    "Check again  Full route",page),lost.getString().lines().toList());
        }
        var home=back.next(215,97,726,32,details::put);
        assertEquals(List.of(page+" hall",page+" hall back",page),suggested(home));
        assertTrue(home.getString().contains("Arrived at 215 97 726"));
        assertTrue(back.next(213,97,726,32,details::put).getString().contains("Off the planned line"));
    }

    @Test void returnChecksKeepSignedSocketAndDoorNumberAndNeverGuessAtAmbiguousPositions() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,-1,42),-1115,390,-1361,
                -1215,300,-1461,-1015,500,-1261);
        var socket=new CourtNetwork.Socket(main,0,16,65,24);
        var path=new HousingSurvey.Wing("gallery",socket,1,66).approach();
        var door=new RoomDirectory.Door("gallery","Stacked gallery",1,path);
        var doors=List.of(door,door);
        var page="/skyweave prison guide rooms -140 73 -171 upper";
        var arrived=RoomDirections.OUT.guide(socket,RoomDirectory.Level.UPPER,doors,2)
                .next(door.entrance().x(),115,door.entrance().z(),32,details::put);
        assertEquals(List.of(page+" 2 back",page+" 2",page),suggested(arrived));
        var back=RoomDirections.BACK.guide(socket,RoomDirectory.Level.UPPER,doors,2);
        for (int i=0;i<path.size()-1;i++) {
            var at=path.reversed().get(i);
            var reply=back.next(at.x(),at.y()+32,at.z(),32,details::put);
            assertTrue(reply.getString().contains("Move "+(i+1)+" of 12"));
            assertEquals(i==0 ? List.of(page+" 2 back next",page+" 2 back",page)
                    : List.of(page+" 2 back next",page+" 2 next",page+" 2 back",page),suggested(reply));
            if (i>0) {
                var reverse=RoomDirections.OUT.guide(socket,RoomDirectory.Level.UPPER,doors,2)
                        .next(at.x(),at.y()+32,at.z(),32,details::put);
                assertTrue(reverse.getString().contains("Move "+(path.size()-i)+" of 12"));
                assertEquals(page+" 2 back next",suggested(reverse).get(1));
            }
        }
        var a=new Point(-1,17,-2);
        var b=new Point(4,17,-2);
        assertEquals(0,RoomDirectory.nextMove(List.of(a,b,a),0,17,-2));
        assertEquals(0,RoomDirectory.nextMove(List.of(a,b,a),-1,17,-2));
    }

    @Test void longestGuideAndFullDirectoryFitTenRowsWithAllLinks() {
        var main=new MainIslands.Main(new MainIslands.Key(0,0,42),1704,390,5808,
                1604,300,5708,1804,500,5908);
        var socket=new CourtNetwork.Socket(main,0,24,65,48);
        var doors=new java.util.ArrayList<RoomDirectory.Door>();
        for (int side:new int[]{1,-1}) for (int i=0;i<3;i++) {
            var wing=new HousingSurvey.Wing("gallery",socket,side,6);
            doors.add(new RoomDirectory.Door("gallery","Stacked gallery",side,wing.approach()));
        }
        var page=PrisonServer.roomPage(socket,RoomDirectory.Level.LOWER,doors,32);
        var lines=page.getString().lines().toList();
        assertEquals(10,lines.size());
        assertEquals("Lower rooms at Y55. Face south at Y49.",lines.getFirst());
        assertEquals("Entry to hall  Hall to entry  Middle  Upper",lines.get(1));
        assertEquals(10,page.getSiblings().stream().filter(c->c.getStyle().getClickEvent()!=null).count());
        var out=RoomDirections.HALL.hall(socket,RoomDirectory.Level.LOWER).describe(32,details::put);
        var rows=out.getString().lines().toList();
        assertEquals(10,rows.size());
        assertEquals("Walk south  215 97 728 | Walk west  209 97 728",rows.get(2));
        assertEquals("Descend north  209 85 710 | Walk east  217 85 710",rows.get(3));
        assertEquals("Walk west  213 49 728 | Walk south  213 49 730",rows.get(7));
        assertEquals(4,out.getSiblings().stream().filter(c->c.getString().startsWith("Descend")
                && c.getStyle().getColor().getValue()==net.minecraft.ChatFormatting.YELLOW.getColor()).count());
    }

    @Test void crossingDirectionsUseTheActualSideOfTheLowerWalk() {
        for (boolean alongX:new boolean[]{true,false}) for (int side:new int[]{-1,1}) {
            int x=alongX ? -256 : -128;
            int z=alongX ? -128 : -256;
            var text=PrisonServer.crossingDirections(new CourtNetwork.Crossing(x,z,alongX,side));
            assertTrue(text.contains(x+" 49 "+z));
            assertTrue(text.contains(alongX ? "east or west" : "north or south"));
            var right=alongX ? "south" : "west";
            var left=alongX ? "north" : "east";
            assertTrue(text.contains((side>0 ? right : left)+" branch for Y55"));
        }
    }

    @Test void linkOffersTheVisibleSignedExitWithoutRunningTheCommand() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,1,42),-9,120,2049,
                -80,40,1990,40,150,2090);
        for (int rise:new int[]{0,24,48}) {
            var socket=new CourtNetwork.Socket(main,1,16,65,rise);
            var link=PrisonServer.entrySuggestion(socket);
            assertEquals("/skyweave prison enter court -2 "+(49+rise)+" 256",link.getString());
            var click=link.getStyle().getClickEvent();
            assertNotNull(click);
            assertEquals(ClickEvent.Action.SUGGEST_COMMAND,click.getAction());
            assertEquals(link.getString(),click.getValue());
        }
    }
}
