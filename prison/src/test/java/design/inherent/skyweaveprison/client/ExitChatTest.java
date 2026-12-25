/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;

import net.minecraft.client.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExitChatTest {
    private final ExitChat chat = new ExitChat();

    private static GuiMessage message(String key) {
        return new GuiMessage(40, Component.translatable("skyweave_prison." + key), null, null);
    }

    private GuiMessage.Line add(GuiMessage message, boolean last) {
        var row = new GuiMessage.Line(40, FormattedCharSequence.EMPTY, null, last);
        chat.wrapped(message, row);
        return row;
    }

    private void visible(GuiMessage.Line row) {
        assertEquals(40, chat.displayTime(row, 40, 50, false));
        assertEquals(40, chat.displayTime(row, 40, 50, true));
    }

    private void superseded(GuiMessage.Line row) {
        assertEquals(200, 50-chat.displayTime(row, 40, 50, false));
        assertEquals(40, chat.displayTime(row, 40, 50, true));
        assertEquals(40, chat.displayTime(row, 40, 300, false));
        assertEquals(40, row.addedTime());
    }

    private static GuiMessage guide(String body) {
        return new GuiMessage(40, Component.translatable("skyweave_prison.authoring.guide",
                Component.literal(body)), null, null);
    }

    @Test void shorterReturnGuideRetiresTheWholePreviousPageOnlyInClosedChat() {
        var page = guide("Lower rooms");
        var outward = guide("Ground hall to Restroom");
        var back = guide("Restroom to ground hall");
        for (int pass=0; pass<2; pass++) {
            var directory = new GuiMessage.Line[10];
            for (int i=0; i<directory.length; i++) directory[i]=add(page,i==9);
            var directions = new GuiMessage.Line[8];
            for (int i=0; i<directions.length; i++) directions[i]=add(outward,i==7);
            for (var row : directory) superseded(row);
            for (var row : directions) visible(row);
            var returnTitle = add(back,false);
            var returnLink = add(back,true);
            for (var row : directions) superseded(row);
            visible(returnTitle);
            visible(returnLink);
        }
    }

    @Test void identicalReopenedPageIsFreshAndExitFeedbackStaysIndependent() {
        var stay = add(message("travel.preparing"),true);
        var first = add(guide("Lower rooms"),true);
        var status = add(message("status.preparing"),true);
        visible(first);
        var second = add(guide("Lower rooms"),true);
        superseded(first);
        visible(status);
        visible(stay);
        var timeout = add(message("travel.return_timeout"),true);
        superseded(stay);
        superseded(status);
        visible(second);
        var back = add(guide("To hall"),true);
        superseded(second);
        visible(timeout);
        var released = add(message("status.retry"),true);
        superseded(timeout);
        visible(back);
        visible(released);
    }

    @Test void unrelatedCommandsAndMalformedGuidesDoNotRetireOrBecomePartOfTheGuide() {
        String key = "skyweave_prison.authoring.guide";
        var body = Component.literal("Lower rooms");
        var first = add(guide("Lower rooms"),true);
        var unrelated = new GuiMessage.Line[] {
            add(new GuiMessage(40,Component.translatable("skyweave_prison.authoring.result",body),null,null),true),
            add(new GuiMessage(40,Component.translatable("skyweave_prison.authoring.failed",body),null,null),true),
            add(new GuiMessage(40,Component.translatable(key,body),new MessageSignature(new byte[256]),null),true),
            add(new GuiMessage(40,Component.translatable(key,body).append(" more"),null,null),true),
            add(new GuiMessage(40,Component.translatable(key,"text"),null,null),true),
            add(new GuiMessage(40,Component.translatable(key,body,body),null,null),true),
            add(new GuiMessage(40,Component.translatableWithFallback(key,"else",body),null,null),true),
            add(message("authoring.guide"),true)
        };
        visible(first);
        var second = add(guide("Another page"),true);
        superseded(first);
        for (var row : unrelated) visible(row);
        visible(second);
    }

    @Test void discoveryRetiresEveryLineOfTheOldAnswerButKeepsTheRefusal() {
        var query = message("status.unvisited");
        var first = add(query,false);
        var second = add(query,true);
        visible(first);
        visible(second);
        var discovery = add(message("travel.unvisited"),true);
        superseded(first);
        superseded(second);
        var answer = add(message("status.discovered"),true);
        visible(answer);
        visible(discovery);
        assertEquals(second,answer);
        assertNotSame(second,answer);
        superseded(second);
        var renewed = add(message("status.discovered"),true);
        superseded(answer);
        visible(renewed);
        visible(discovery);
    }

    @Test void signedCompositeForeignAndLiteralMessagesCannotReplaceAnAnswerOrDisappear() {
        var initial = add(message("status.visited"),true);
        var text = Component.translatable("skyweave_prison.status.away");
        var others = new GuiMessage.Line[] {
            add(new GuiMessage(40,text,new MessageSignature(new byte[256]),null),true),
            add(new GuiMessage(40,text.copy().append(" player"),null,null),true),
            add(new GuiMessage(40,text.copy().withStyle(net.minecraft.ChatFormatting.RED),null,null),true),
            add(new GuiMessage(40,Component.translatableWithFallback("skyweave_prison.status.away","else"),null,null),true),
            add(new GuiMessage(40,Component.literal("skyweave_prison.status.away"),null,null),true),
            add(new GuiMessage(40,Component.translatable("skyweave_prison.status.away","arg"),null,null),true),
            add(message("status.unknown"),true), add(message("authoring.result"),true)
        };
        visible(initial);
        var updated = add(message("status.preparing"),true);
        superseded(initial);
        var timeout = add(message("travel.return_timeout"),true);
        superseded(updated);
        visible(timeout);
        for (var other : others) visible(other);
    }

    @Test void twoTimedOutContactsNeverDisplayStayAndStepOutTogether() {
        var eligible = add(message("status.eligible"),true);
        var preparing = message("travel.preparing");
        var first = add(preparing,false);
        var second = add(preparing,true);
        superseded(eligible);
        visible(first);
        visible(second);
        var timeout = add(message("travel.return_timeout"),true);
        superseded(first);
        superseded(second);
        visible(timeout);
        var held = add(message("status.held_timeout"),true);
        visible(timeout);
        visible(held);
        var released = add(message("status.eligible"),true);
        superseded(held);
        superseded(timeout);
        visible(released);
        var retry = add(message("travel.preparing"),true);
        superseded(timeout);
        superseded(released);
        visible(retry);
        var failed = add(message("travel.return_timeout"),true);
        superseded(retry);
        visible(failed);
    }

    @Test void releasedStatusRetiresEveryStepOutRowButNeverHidesAnActiveCrossing() {
        for (String key : new String[]{"return_occupied","no_landing","return_timeout","return_capacity","unavailable"}) {
            for (String held : new String[]{"held_retry","held_loading_timeout","held_preview_timeout"}) {
                var advice = message("travel."+key);
                var top = add(advice,false);
                var bottom = add(advice,true);
                var answer = add(message("status."+held),true);
                visible(top);
                visible(bottom);
                visible(answer);
                var released = add(message("status."+("held_retry".equals(held) ? "retry" : "eligible")),true);
                superseded(top);
                superseded(bottom);
                superseded(answer);
                visible(released);
                var wait = add(message("travel.preparing"),true);
                superseded(released);
                add(message("status.eligible"),true);
                visible(wait);
            }
        }
    }

    @Test void commandFeedbackDoesNotCancelTheTravelInstruction() {
        var wait = add(message("travel.preparing"),true);
        var away = add(message("status.away"),true);
        var busy = add(message("travel.busy"),true);
        visible(wait);
        visible(away);
        visible(busy);
        var result = add(message("travel.arrived"),true);
        superseded(wait);
        superseded(away);
        visible(result);
        superseded(busy);
        add(message("travel.preparing"),true);
        visible(result);
    }

    @Test void checkingAnotherDoorRetainsTheOriginalTripUntilItEnds() {
        for (String key : new String[]{"unvisited_pending","visited_pending","other_pending"}) {
            var stay = add(message("travel.preparing"),true);
            var refused = add(message("travel.busy"),true);
            var query = add(message("status."+key),true);
            visible(stay);
            visible(refused);
            visible(query);
            var end = add(message("travel.cancelled"),true);
            superseded(query);
            superseded(refused);
            superseded(stay);
            visible(end);
        }
    }

    @Test void repeatedCancelAndFullServerNeverEraseTheHeldExitOrASuccessfulCancellation() {
        var previous = add(message("travel.preparing"),true);
        var cancelled = add(message("travel.cancelled"),true);
        superseded(previous);
        var released = add(message("status.eligible"),true);
        var full = add(message("travel.return_capacity"),true);
        superseded(released);
        var held = add(message("status.held_capacity"),true);
        var directory = add(guide("Ground hall"),true);
        var failure = add(message("travel.cancel_unavailable"),true);
        visible(failure);
        var command = add(message("travel.capacity"),true);
        superseded(failure);
        var idle = message("travel.no_pending");
        var top = add(idle,false);
        var bottom = add(idle,true);
        superseded(command);
        visible(full);
        visible(held);
        visible(directory);
        visible(cancelled);
        visible(top);
        visible(bottom);
        var eligible = add(message("status.eligible"),true);
        superseded(full);
        superseded(held);
        visible(eligible);
        var next = add(message("travel.preparing"),true);
        superseded(top);
        superseded(bottom);
        superseded(eligible);
        visible(directory);
        visible(next);
        visible(cancelled);
    }

    @Test void eachTravelEndRetiresThePendingInstructionButKeepsItsOutcome() {
        for (String key : new String[]{"cancelled","return_timeout","return_occupied","no_landing",
                "arrived","denied","unavailable","uncertain","stale","occupied","unsafe","timeout"}) {
            var pending = add(message("travel.preparing"),true);
            var status = add(message("status.preparing"),true);
            var end = add(message("travel."+key),true);
            superseded(pending);
            superseded(status);
            visible(end);
        }
    }

    @Test void retryRetiresStepOutInstructionsAcrossMixedHistoryAndRewrap() {
        for (String key : new String[]{"return_occupied","no_landing","return_timeout","unavailable"}) {
            var advice = message("travel."+key);
            var retry = message("travel.preparing");
            for (int pass=0; pass<2; pass++) {
                var top = add(advice,false);
                var bottom = add(advice,true);
                for (int i=0;i<97;i++) add(message("status.held"),true);
                visible(top);
                visible(bottom);
                var wait = add(retry,false);
                superseded(top);
                var continuation = add(retry,true);
                superseded(bottom);
                visible(wait);
                visible(continuation);
                var cancelled = add(message("travel.cancelled"),true);
                superseded(wait);
                superseded(continuation);
                visible(cancelled);
            }
        }
    }

    @Test void attachmentAdviceFollowsTheActualDoorAndLeavesOpenHistoryIntact() {
        for (var key:design.inherent.skyweaveprison.TravelBlocker.REFUSALS) {
            String suffix=key.substring("skyweave_prison.travel.".length());
            var before=add(message("status.before_"+suffix),true);
            var refused=add(message("travel."+suffix),true);
            superseded(before);
            visible(refused);
            var inside=add(message("status.inside_"+suffix),true);
            superseded(refused);
            visible(inside);
            var instruction=add(message("travel.return_timeout"),true);
            superseded(inside);
            var beside=add(message("status.beside_"+suffix),true);
            superseded(instruction);
            visible(beside);
            var start=add(message("travel.preparing"),true);
            superseded(beside);
            add(message("travel."+suffix),true);
            visible(start);
            add(message("travel.cancelled"),true);
            superseded(start);
        }
    }

    @Test void foreignOrFormattedBlockerKeysCannotRetireAnAnswer() {
        var status=add(message("status.visited"),true);
        add(message("status.before_unknown"),true);
        add(new GuiMessage(40,Component.translatable("skyweave_prison.status.inside_lead","other"),null,null),true);
        add(message("travel.leads"),true);
        visible(status);
    }

    @Test void fullWrappedHistoryAndNativeRewrapKeepOnlyTheNewestAnswerInClosedChat() {
        var earlier = message("status.preparing");
        var later = message("status.held_timeout");
        for (int pass=0; pass<3; pass++) {
            add(earlier,false);
            var rows = new GuiMessage.Line[99];
            for (int i=0;i<rows.length;i++) rows[i]=add(earlier,i==rows.length-1);
            var last = add(later,true);
            for (var row : rows) superseded(row);
            visible(last);
            assertEquals(40,new ExitChat().displayTime(rows[0],40,50,false));
        }
    }
    private static Component actualLink(String label,String command) throws Exception {
        var factory=design.inherent.skyweaveprison.PrisonServer.class.getDeclaredMethod("link",String.class,String.class);
        factory.setAccessible(true);
        return (Component)factory.invoke(null,label,command);
    }
    private static net.minecraft.network.chat.MutableComponent linked(String key,boolean cold) throws Exception {
        var body=Component.translatable("skyweave_prison."+key);
        if(cold)body.append(" ").append(Component.translatable("skyweave_prison.travel.cold_wait"));
        return body.append(" ").append(actualLink("cancel","cancel 11111111-2222-3333-4444-555555555555"));
    }
    // Native wire encoding is checked in JourneyPlayer's lifecycle fixture.
    // These tests retain the actual server factory's structural envelope.
    private static GuiMessage system(Component body) {
        return new GuiMessage(40,body,null,null);
    }

    @Test void actualLinkedPreparationsAndTheirWrappedCancelRowsExpireOnArrival() throws Exception {
        for(String key:java.util.List.of("travel.preparing","travel.entering","travel.returning","travel.pending",
                "status.preparing","status.entering","status.returning","status.pending")) {
            var body=linked(key,key.equals("travel.preparing"));
            var message=system(body);
            var first=add(message,false);var cancel=add(message,true);
            add(system(Component.translatable("skyweave_prison.travel.returned","minecraft:overworld")),true);
            superseded(first);superseded(cancel);
        }
    }

    @Test void entryReturnLinkAndOperatorReadyRemainOwnedUntilTheNextMovementOutcome() throws Exception {
        var wait=add(system(linked("travel.entering",false)),true);
        var entered=system(Component.translatable("skyweave_prison.travel.entered").append(" ").append(actualLink("exit","exit entry")));
        var title=add(entered,false);var action=add(entered,true);
        superseded(wait);
        var ready=add(system(Component.translatable("skyweave_prison.status.operator_ready")
                .append(" ").append(actualLink("exit","exit entry"))),true);
        superseded(title);superseded(action);visible(ready);
        var returning=add(system(linked("travel.returning",false)),true);
        superseded(ready);
        add(system(Component.translatable("skyweave_prison.travel.returned","minecraft:overworld")),true);
        superseded(returning);
    }

    @Test void staleCancelIdleCannotHideANewerLinkedTripButIdleStatusEndsAnOldPrompt() throws Exception {
        var wait=add(system(linked("travel.preparing",true)),true);
        var noMatch=add(message("travel.idle"),true);
        visible(wait);visible(noMatch);
        add(message("status.idle"),true);
        superseded(wait);superseded(noMatch);
    }

    @Test void unknownDecoratedOrSignedEnvelopesDoNotHideOwnedInstructions() throws Exception {
        var wait=add(system(linked("travel.preparing",true)),true);
        var malformed=java.util.List.of(
                linked("travel.returning",false).append(" extra"),
                linked("travel.returning",true),
                linked("travel.entering",false).withStyle(net.minecraft.ChatFormatting.RED),
                Component.translatableWithFallback("skyweave_prison.travel.returning","fallback")
                        .append(" ").append(actualLink("cancel","cancel 11111111-2222-3333-4444-555555555555")),
                Component.translatable("skyweave_prison.travel.returning").append(" ")
                        .append(actualLink("cancel","cancel not-a-uuid")),
                Component.translatable("skyweave_prison.travel.returning").append(" ")
                        .append(actualLink("exit","exit entry")),
                Component.translatable("skyweave_prison.travel.returned",Component.translatable("minecraft:overworld")));
        var rows=new java.util.ArrayList<GuiMessage.Line>();
        for(var body:malformed)rows.add(add(system(body),true));
        rows.add(add(new GuiMessage(40,linked("travel.returning",false),new MessageSignature(new byte[256]),null),true));
        visible(wait);
        add(message("travel.cancelled"),true);
        superseded(wait);
        for(var row:rows)visible(row);
    }

    @Test void alteredCommandsActionsAndStylesAreNotOwnedServerLinks() throws Exception {
        var real=actualLink("cancel","cancel 11111111-2222-3333-4444-555555555555");
        var click=real.getStyle().getClickEvent();
        var variants=java.util.List.of(
                real.copy().withStyle(style->style.withBold(true)),
                real.copy().withStyle(style->style.withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND,click.getValue()))),
                real.copy().withStyle(style->style.withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND,click.getValue().replace("/skyweave prison","/prison")))),
                Component.literal("Cancel").setStyle(real.getStyle()));
        var wait=add(system(linked("travel.preparing",false)),true);
        var ignored=new java.util.ArrayList<GuiMessage.Line>();
        for(var link:variants)ignored.add(add(system(Component.translatable("skyweave_prison.travel.returning").append(" ").append(link)),true));
        visible(wait);add(message("travel.cancelled"),true);superseded(wait);
        for(var row:ignored)visible(row);
    }

}
