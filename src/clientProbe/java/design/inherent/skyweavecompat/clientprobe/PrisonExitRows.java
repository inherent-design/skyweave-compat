/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.FormattedCharSequence;

/** One chat draw pass only. Keep row identities in memory and report only the
 * expected exit messages or guide pages. Never send a command or modify the chat history. */
public final class PrisonExitRows {
    private static final List<WeakReference<FormattedCharSequence>> DRAWN = new ArrayList<>();
    private static int tick = -1;
    private static boolean focused;

    private PrisonExitRows() {}

    public static void begin(int now, boolean open) {
        DRAWN.clear();
        tick = now;
        focused = open;
    }

    public static void drawn(FormattedCharSequence text, int color) {
        if (color >>> 24 > 0 && DRAWN.size() <= 100) DRAWN.add(new WeakReference<>(text));
    }

    private static int drawCount(GuiMessage.Line line) {
        int calls = (int)DRAWN.stream().filter(ref -> ref.refersTo(line.content())).count();
        require(calls<=1, "Duplicate chat draw");
        return calls;
    }

    /** Count draws only for the two adjacent replies already read by the walker.
     * Never record the contents of earlier rows or infer a hidden row from age. */
    static void guide(Minecraft mc, GuiMessage current, GuiMessage previous, boolean open, JsonObject frame)
            throws ReflectiveOperationException {
        var chat = mc.gui.getChat();
        var field = ChatComponent.class.getDeclaredField("trimmedMessages");
        var scroll = ChatComponent.class.getDeclaredField("chatScrollbarPos");
        field.setAccessible(true);
        scroll.setAccessible(true);
        var lines = (List<?>)field.get(chat);
        int capacity = chat.getLinesPerPage();
        require(tick==mc.gui.getGuiTicks() && focused==open && scroll.getInt(chat)==0
                && DRAWN.size()<=100, "Missing guide draw pass");
        var result = new JsonObject();
        frame.add(open ? "openGuide" : "closedGuide", result);
        result.addProperty("tick", tick);
        result.addProperty("focused", focused);
        result.addProperty("capacity", capacity);
        var active = guidePage(lines, current, 0, capacity);
        result.add("current", active);
        result.add("previous", previous==null ? new JsonArray()
                : guidePage(lines, previous, active.size(), capacity));
        if (frame.get("name").getAsString().startsWith("room-"))
            require(result.getAsJsonArray("previous").size()>=2, "Missing prior guide controls");
        checkDraws(active, 1, "current");
        checkDraws(result.getAsJsonArray("previous"), open ? 1 : 0, "previous");
    }

    private static void checkDraws(JsonArray rows, int expected, String page) {
        for (int i=0; i<rows.size(); i++)
            require(rows.get(i).getAsInt()==expected, "Unexpected "+page+" guide draw at row "+i);
    }

    private static JsonArray guidePage(List<?> lines, GuiMessage message, int start, int capacity) {
        var expected = message.content().getString().lines().toList().reversed();
        int count = Math.min(expected.size(), capacity-start);
        require(count>=0 && (start!=0 || count==expected.size()) && start+count<=lines.size()
                && tick>=message.addedTime() && tick-message.addedTime()<180, "Clipped or old guide");
        var result = new JsonArray();
        for (int i=0; i<count; i++) {
            var line = (GuiMessage.Line)lines.get(start+i);
            var text = new StringBuilder();
            line.content().accept((n, style, code) -> { text.appendCodePoint(code); return true; });
            require(line.addedTime()==message.addedTime() && line.endOfEntry()==(i==0)
                    && expected.get(i).contentEquals(text), "Displaced guide row");
            result.add(drawCount(line));
        }
        return result;
    }

    static JsonObject observe(Minecraft mc, JsonArray replies, boolean open) throws ReflectiveOperationException {
        var chat = mc.gui.getChat();
        var field = ChatComponent.class.getDeclaredField("trimmedMessages");
        field.setAccessible(true);
        var lines = (List<?>)field.get(chat);
        var result = new JsonObject();
        var entries = new JsonArray();
        result.addProperty("focused",focused);
        result.addProperty("tick",tick);
        result.addProperty("capacity",chat.getLinesPerPage());
        result.add("entries",entries);
        require(tick==mc.gui.getGuiTicks() && focused==open && DRAWN.size()<=100, "Missing chat pass");
        int index = 0;
        for (int i=replies.size()-1; i>=0; i--) {
            var reply = replies.get(i).getAsJsonObject();
            String key = reply.get("key").getAsString();
            int added = reply.get("added").getAsInt();
            var entry = reply.deepCopy();
            entries.add(entry);
            int start = index, draws = 0;
            var text = new StringBuilder();
            do {
                var row = (GuiMessage.Line)lines.get(index);
                require(row.addedTime()==added && row.endOfEntry()==(index==start), "Displaced exit reply");
                draws += drawCount(row);
                var part = new StringBuilder();
                row.content().accept((n,style,code)->{part.appendCodePoint(code);return true;});
                text.insert(0,part);
                index++;
            } while (index<lines.size() && !((GuiMessage.Line)lines.get(index)).endOfEntry());
            require(text.toString().replace(" ","").equals(I18n.get(key).replace(" ","")), "Changed wrapped exit text");
            entry.addProperty("rows",index-start);
            entry.addProperty("drawn",draws);
            boolean stale = !open && i==0 && replies.size()>1;
            require(index<=chat.getLinesPerPage() && tick>=added && tick-added<180
                    && draws==(stale ? 0 : index-start), "Unexpected visible exit rows for "+key);
        }
        return result;
    }

    private static void require(boolean ok, String why) {
        if (!ok) throw new IllegalStateException(why);
    }
}
