/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthorReplyTest {
    @Test void onlyTheRequesterGetsTheInteractiveRoomPage() {
        var link = new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/prison guide rooms 213 97 726 lower");
        var page = Component.literal("Hall to entry").withStyle(style -> style.withClickEvent(link));
        assertFalse(AuthorReply.GUIDE.informAdmins);
        var message = AuthorReply.GUIDE.message(page);
        assertTrue(message.getSiblings().isEmpty());
        assertTrue(message.getStyle().isEmpty());
        var text = assertInstanceOf(TranslatableContents.class, message.getContents());
        assertEquals("skyweave_prison.authoring.guide", text.getKey());
        assertNull(text.getFallback());
        assertEquals(1, text.getArgs().length);
        assertSame(page, text.getArgs()[0]);
        assertSame(link, page.getStyle().getClickEvent());
        assertTrue(AuthorReply.RESULT.informAdmins);
        assertEquals("skyweave_prison.authoring.result", AuthorReply.RESULT.key());
    }
}
