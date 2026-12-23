/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import org.lwjgl.glfw.GLFW;

/** One fresh native chat screen per captured answer. Never type into an
 * existing draft or follow a link other than the checked chamber suggestion. */
final class PrisonHallChat {
    private final ChatScreen screen = new ChatScreen("");
    private final JsonObject trace = new JsonObject();
    private final String expected, next;
    private final boolean send;
    private final EditBox input;
    private final List<String> lines;
    private final double scale;
    private final int lineHeight;

    PrisonHallChat(Minecraft mc, JsonObject frame, String command, boolean send) {
        require(mc.screen==null, "Existing screen before hall suggestion");
        this.expected = "/"+command;
        this.next = "/"+frame.get("command").getAsString()+" next";
        this.send = send;
        lines = frame.get("text").getAsString().lines().toList();
        frame.add("interaction",trace);
        trace.addProperty("opened",mc.gui.getGuiTicks());
        mc.setScreen(screen);
        require(owns(mc), "Chat screen replaced");
        var boxes = screen.children().stream().filter(EditBox.class::isInstance).toList();
        require(boxes.size()==1, "Expected one chat input");
        input = (EditBox)boxes.getFirst();
        require(input.getValue().isEmpty(), "Chat draft already present");
        scale = mc.gui.getChat().getScale();
        lineHeight = (int)(9*(1+mc.options.chatLineSpacing().get()));
        trace.addProperty("scale",scale);
        trace.addProperty("lineHeight",lineHeight);
        trace.addProperty("width",screen.width);
        trace.addProperty("height",screen.height);
    }

    boolean owns(Minecraft mc) { return mc.screen==screen; }

    // Locate the middle of this span in the already verified unwrapped line.
    // Ask chat to hit-test the actual GUI point before sending any input.
    private Style hit(Minecraft mc, int line, String label, JsonObject record) {
        String text = lines.get(line);
        int start = text.indexOf(label);
        require(start>=0 && start==text.lastIndexOf(label), "Missing or ambiguous hall span");
        int row = lines.size()-1-line;
        double x = 4 + scale*(mc.font.width(text.substring(0,start))+mc.font.width(label)*.5);
        double y = screen.height-40-scale*lineHeight*(row+.5);
        record.addProperty("row",row);
        record.addProperty("x",x);
        record.addProperty("y",y);
        require(x>0 && x<screen.width && y>0 && y<screen.height, "Hall span outside screen");
        var style = mc.gui.getChat().getClickedComponentStyleAt(x,y);
        require(style!=null, "No native chat hit at "+x+", "+y);
        return style;
    }

    private void inspectMoves(Minecraft mc) {
        var moves = new JsonArray();
        trace.add("moves",moves);
        for (int i=2;i<lines.size()-2;i++) {
            for (var label : lines.get(i).split(" \\| ")) {
                var move = new JsonObject();
                moves.add(move);
                var style = hit(mc,i,label,move);
                var hover = style.getHoverEvent();
                require(hover!=null && style.getClickEvent()==null, "Missing or actionable walking hint");
                var text = hover.getValue(HoverEvent.Action.SHOW_TEXT);
                require(text!=null && text.getString().length()<=128, "Wrong walking hint type or length");
                move.addProperty("hint",text.getString());
            }
        }
    }

    private void draft(Minecraft mc, JsonObject action, int line, String label, String command) {
        var style = hit(mc,line,label,action);
        var link = style.getClickEvent();
        require(link!=null && link.getAction()==ClickEvent.Action.SUGGEST_COMMAND
                && command.equals(link.getValue()), "Unexpected link at chat position");
        action.addProperty("label",label);
        action.addProperty("clicked",mc.gui.getGuiTicks());
        double x = action.get("x").getAsDouble(), y = action.get("y").getAsDouble();
        require(screen.mouseClicked(x,y,0), "Chat rejected left click");
        screen.mouseReleased(x,y,0);
        require(owns(mc) && command.equals(input.getValue()), "Link did not fill the expected command");
        action.addProperty("draft",input.getValue());
    }

    boolean step(Minecraft mc, String page) {
        require(owns(mc) && input.isFocused() && !Screen.hasShiftDown() && !Screen.hasControlDown()
                && !Screen.hasAltDown(), "Chat input interrupted");
        int tick = mc.gui.getGuiTicks();
        if (!trace.has("clicked")) {
            boolean directory = page.equals("page") || page.equals("rooms");
            if (!directory && !trace.has("nextMove")) {
                require(input.getValue().isEmpty(), "Unexpected chat draft");
                inspectMoves(mc);
                // Inspect the suggestion without sending. On the next tick
                // only the verified reverse or directory may replace it.
                var action = new JsonObject();
                trace.add("nextMove",action);
                draft(mc,action,lines.size()-2,"Next move",next);
                return false;
            }
            require(input.getValue().equals(directory ? "" : next), "Hall draft changed before link");
            String label = switch (page) {
                case "page" -> "Entry to hall";
                case "rooms" -> "Restroom  249 55 742";
                case "out" -> "Hall to entry";
                case "room-out" -> "Show return route";
                case "back", "room-back" -> expected;
                default -> throw new IllegalArgumentException(page);
            };
            int line = directory ? (page.equals("page") ? 1 : 4)
                                 : lines.size()-(page.endsWith("back") ? 1 : 2);
            draft(mc,trace,line,label,expected);
            return false;
        }
        require(expected.equals(input.getValue()), "Hall draft changed before confirmation");
        require(screen.keyPressed(send ? GLFW.GLFW_KEY_ENTER : GLFW.GLFW_KEY_ESCAPE,0,0)
                && mc.screen==null, "Native chat did not close");
        trace.addProperty("key",send ? "enter" : "escape");
        trace.addProperty("closed",tick);
        return true;
    }

    private static void require(boolean valid, String error) {
        if (!valid) throw new IllegalStateException(error);
    }
}
