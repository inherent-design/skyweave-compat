/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.player.ChatVisiblity;

/** Read the operator's actual client replies before walking. Only the exact
 * suggestions for this owned chamber may be submitted by the fixture. */
final class PrisonHallGuide {
    static boolean observeDraws() {
        return Boolean.getBoolean("skyweave_compat.probe.prisonGuideChat");
    }

    private static final String PAGE = "skyweave prison guide rooms 213 97 726 lower";
    private static final String RESULT = "skyweave_prison.authoring.guide";
    private static final List<String> HALL = List.of("page", "out", "back");
    private static final List<String> EXTENDED = List.of("page", "out", "back", "rooms", "room-out", "room-back");
    private final List<String> names;
    private static final Pattern TURN = Pattern.compile(
            "(Start at |(?:Walk|Climb|Descend) (?:north|south|east|west)  )(\\d+) (\\d+) (\\d+)");
    private final List<BlockPos> hall, room;
    private final List<BlockPos> delivered = new ArrayList<>();
    private final List<BlockPos> detour = new ArrayList<>();
    private final JsonArray guide = new JsonArray();
    private GuiMessage prior, reply;
    private PrisonHallChat chat;
    private JsonObject row;
    private String command = PAGE;
    private int index, sent;

    PrisonHallGuide(List<BlockPos> hall, List<BlockPos> room, JsonObject parent) {
        this.hall = hall;
        this.room = room;
        names = room.isEmpty() ? HALL : EXTENDED;
        if (observeDraws()) parent.addProperty("guideChat", "draws-v1");
        parent.addProperty("guideKey", RESULT);
        parent.addProperty("moveLinks", "draft-v1");
        parent.add("guide", guide);
    }

    private static String link(Component body, JsonObject links, String label, String expected) {
        var found = body.getSiblings().stream().filter(c -> c.getString().equals(label)).toList();
        require(found.size()==1, "Missing or duplicate guide link "+label);
        var style = found.getFirst().getStyle();
        var click = style.getClickEvent();
        require(click!=null && click.getAction()==ClickEvent.Action.SUGGEST_COMMAND
                && click.getValue().equals("/"+expected) && (label.startsWith("/") || style.isUnderlined()),
                "Unexpected guide link "+label);
        links.addProperty(label, click.getValue());
        return click.getValue().substring(1);
    }

    private void read(Component body) {
        var links = new JsonObject();
        row.add("links", links);
        if (index==0 || index==3) {
            command = link(body, links, "Entry to hall", PAGE+" hall");
            link(body, links, "Hall to entry", PAGE+" hall back");
            link(body, links, "Middle", PAGE.replace("lower","middle"));
            link(body, links, "Upper", PAGE.replace("lower","upper"));
            int number = 0;
            for (var part : body.getSiblings()) {
                String label = part.getString();
                if (part.getStyle().getClickEvent()==null || links.has(label)) continue;
                link(body, links, label, PAGE+" "+(++number));
            }
            require(number==6 && links.size()==10, "Incomplete lower room directory");
            if (index==3) {
                require(body.getString().equals(guide.get(0).getAsJsonObject().get("body").getAsString()),
                        "Directory changed on return");
                command = link(body, links, "Restroom  249 55 742", PAGE+" 2");
            }
            return;
        }
        boolean roomGuide = index>=4;
        boolean back = index==2 || index==5;
        var expected = roomGuide ? room : hall;
        String outward = roomGuide ? "Ground hall to Restroom" : "Court entry to ground hall";
        String inward = roomGuide ? "Restroom to ground hall" : "Ground hall to court entry";
        String label = roomGuide ? (back ? "Show outward route" : "Show return route")
                                 : (back ? "Entry to hall" : "Hall to entry");
        link(body, links, "Next move", command+" next");
        String reverse = link(body, links, label, PAGE+(roomGuide ? " 2" : " hall")+(back ? "" : " back"));
        String directory = link(body, links, "/"+PAGE, PAGE);
        command = back ? directory : reverse;
        var lines = body.getString().replace(" | ","\n").lines().toList();
        require(lines.size()==expected.size()+3 && lines.getFirst().equals(
                back ? inward : outward), "Wrong guide page");
        var path = new ArrayList<BlockPos>();
        for (String line : lines.subList(1, lines.size()-2)) {
            var match = TURN.matcher(line);
            require(match.matches(), "Invalid guide instruction");
            var to = new BlockPos(Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)),
                    Integer.parseInt(match.group(4)));
            String instruction = "Start at ";
            if (!path.isEmpty()) {
                var delta = to.subtract(path.getLast());
                String verb = delta.getY()>0 ? "Climb" : delta.getY()<0 ? "Descend" : "Walk";
                String heading = delta.getX()>0 ? "east" : delta.getX()<0 ? "west" :
                        delta.getZ()>0 ? "south" : "north";
                instruction = verb+" "+heading+"  ";
            }
            require(match.group(1).equals(instruction), "Wrong heading or action in "+line);
            path.add(to);
        }
        require(path.equals(back ? expected.reversed() : expected), "Delivered guide left the chamber plan");
        (roomGuide ? detour : delivered).addAll(back ? path.subList(1,path.size()) : path);
    }

    boolean ownsScreen(Minecraft mc) {
        return chat==null ? mc.screen==null : chat.owns(mc);
    }

    private void request(int now) {
        sent = now;
        row = new JsonObject();
        row.addProperty("name", names.get(index));
        row.addProperty("command", command);
        row.addProperty("sent", sent);
        guide.add(row);
    }

    boolean step(Minecraft mc) throws Exception {
        var p = mc.player;
        require(ownsScreen(mc) && mc.gameMode.getPlayerMode()==GameType.SURVIVAL && mc.getCameraEntity()==p
                && p.blockPosition().equals(PrisonContactWalk.START) && p.onGround()
                && !p.input.up && !p.input.down && !p.input.left && !p.input.right && !p.input.jumping
                && !p.input.shiftKeyDown && !mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()
                && !mc.options.hideGui && mc.options.getCameraType().isFirstPerson()
                && mc.options.chatVisibility().get()==ChatVisiblity.FULL
                && mc.getLanguageManager().getSelected().equals("en_us"), "Hall guide needs a stationary player and chat");
        int now = mc.gui.getGuiTicks();
        if (index==names.size()) return now-reply.addedTime()>=205;
        if (row==null) {
            require(index==0 && command.equals(PAGE), "Only the directory may be requested directly");
            prior = PrisonStatusView.newest(mc);
            request(now);
            mc.player.connection.sendCommand(command);
            return false;
        }
        require(now>=sent && now-sent<=100, "Timed out reading "+names.get(index));
        var latest = PrisonStatusView.newest(mc);
        if (reply==null) {
            if (latest==null || latest==prior) return false;
            if (!(latest.content().getContents() instanceof TranslatableContents text)
                    || !text.getKey().equals(RESULT)) return false;
            if (text.getArgs().length!=1 || !(text.getArgs()[0] instanceof Component body))
                throw new IllegalStateException("Missing native room component");
            require(latest.addedTime()>=sent && I18n.exists(RESULT)
                    && latest.content().getString().equals(I18n.get(RESULT,body.getString())),
                    "Wrong translated guide");
            if (body.getString().length()>2048) throw new IllegalStateException("Oversized guide");
            row.addProperty("body", body.getString());
            row.addProperty("text", latest.content().getString());
            row.addProperty("added", latest.addedTime());
            read(body);
            reply = latest;
        }
        require(reply==latest, "Guide displaced before capture");
        if (row.has("frameSha256")) {
            if (chat==null) {
                chat = new PrisonHallChat(mc,row,command,index<names.size()-1);
                return false;
            }
            if (observeDraws() && !row.has("openGuide")) return false;
            if (!chat.step(mc,names.get(index))) return false;
            chat = null;
            index++;
            if (index<names.size()) {
                prior = reply;
                reply = null;
                request(now);
            }
        }
        return false;
    }

    // Compare the actual wrapped lines, newest first, with just this reply.
    // Never copy other chat, scroll the history or change the player's options.
    private void visibleRows(Minecraft mc) throws ReflectiveOperationException {
        var chat = mc.gui.getChat();
        var history = ChatComponent.class.getDeclaredField("trimmedMessages");
        var scroll = ChatComponent.class.getDeclaredField("chatScrollbarPos");
        history.setAccessible(true);
        scroll.setAccessible(true);
        var lines = (List<?>)history.get(chat);
        var expected = reply.content().getString().lines().toList().reversed();
        int visible = chat.getLinesPerPage();
        int width = (int)(chat.getWidth()/chat.getScale());
        var widths = new JsonArray();
        row.addProperty("visibleLines", visible);
        row.addProperty("chatWidth", width);
        row.addProperty("scroll", scroll.getInt(chat));
        row.add("lineWidths", widths);
        require(mc.screen==null && scroll.getInt(chat)==0 && expected.size()<=Math.min(10, visible)
                && lines.size()>=expected.size(), "Guide exceeds closed chat");
        for (int i=0; i<expected.size(); i++) {
            var line = (GuiMessage.Line)lines.get(i);
            var content = new StringBuilder();
            line.content().accept((n, style, code) -> {
                content.appendCodePoint(code);
                return true;
            });
            int pixels = mc.font.width(line.content());
            widths.add(pixels);
            require(line.addedTime()==reply.addedTime() && line.endOfEntry()==(i==0)
                    && expected.get(i).contentEquals(content) && pixels>0 && pixels<=width,
                    "Wrapped or displaced guide row "+(expected.size()-i));
        }
    }

    JsonObject capture(Minecraft mc, Path root) throws Exception {
        // Observe the existing native screen before clicking any suggestion.
        if (observeDraws() && chat!=null && !row.has("openGuide")) {
            require(chat.owns(mc) && reply==PrisonStatusView.newest(mc), "Displaced open guide");
            PrisonExitRows.guide(mc, reply, index==0 ? null : prior, true, row);
        }
        if (row==null || reply==null || row.has("frameSha256") || mc.gui.getGuiTicks()-reply.addedTime()<2)
            return null;
        require(reply==PrisonStatusView.newest(mc), "Guide displaced during capture");
        var file = root.resolve("hall-"+names.get(index)).resolve("frame.jpg");
        if (!PrisonFrameCapture.capture(mc,file,image->{})) return null;
        visibleRows(mc);
        if (observeDraws())
            PrisonExitRows.guide(mc, reply, index==0 ? null : prior, false, row);
        row.addProperty("captured", mc.gui.getGuiTicks());
        row.addProperty("clientTick", mc.player.tickCount);
        row.addProperty("x", mc.player.getX());
        row.addProperty("feetY", mc.player.getY());
        row.addProperty("z", mc.player.getZ());
        row.addProperty("yaw", mc.player.getYRot());
        row.addProperty("pitch", mc.player.getXRot());
        row.addProperty("fov", mc.options.fov().get());
        row.addProperty("guiScale", mc.options.guiScale().get());
        row.addProperty("frameSha256", HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));
        return row;
    }

    List<BlockPos> route() {
        require(index==names.size() && delivered.size()==2*hall.size()-1, "Incomplete guide");
        if (room.isEmpty()) return List.copyOf(delivered);
        require(detour.size()==2*room.size()-1 && hall.getLast().equals(detour.getFirst())
                && detour.getLast().equals(detour.getFirst()), "Disconnected restroom directions");
        // The guide ends at the door. Inspect the first stall from the aisle,
        // then retrace those two additional legs before using the return guide.
        var path = new ArrayList<>(delivered.subList(0,hall.size()));
        path.addAll(detour.subList(1,room.size()));
        var door = path.getLast();
        var aisle = door.east(3);
        path.addAll(List.of(aisle, aisle.north(2), aisle, door));
        path.addAll(detour.subList(room.size(),detour.size()));
        path.addAll(delivered.subList(hall.size(),delivered.size()));
        return List.copyOf(path);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }
}
