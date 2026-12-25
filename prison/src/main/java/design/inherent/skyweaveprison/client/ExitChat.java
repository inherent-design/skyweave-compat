/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;

import design.inherent.skyweaveprison.AuthorReply;
import design.inherent.skyweaveprison.TravelBlocker;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import net.minecraft.client.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Match native wrapped rows by identity. Chat owns the messages and their real timestamps. */
public final class ExitChat {
    private static final int HISTORY = 100;
    private static final int LIFETIME = 200;
    private enum Kind {
        GUIDE, STATUS, RELEASED, ENTRY_READY, DISCOVERY, INSTRUCTION, REENTRY, OUTCOME, REQUEST, BLOCKED;

        // Guides are independent. Only movement decisions end a "stay"
        // prompt. A released contact no longer needs "step out".
        boolean replaces(Kind earlier) {
            return switch (this) {
                case GUIDE -> earlier == GUIDE;
                case REQUEST -> earlier == REQUEST || earlier == BLOCKED;
                case BLOCKED -> earlier == REQUEST || earlier == BLOCKED || earlier == STATUS || earlier == RELEASED;
                case STATUS, DISCOVERY -> earlier == STATUS || earlier == RELEASED || earlier == BLOCKED;
                case RELEASED -> earlier == STATUS || earlier == RELEASED || earlier == REENTRY || earlier == BLOCKED;
                case INSTRUCTION, ENTRY_READY, REENTRY, OUTCOME -> earlier != GUIDE;
            };
        }
    }

    private static final class Row extends WeakReference<GuiMessage.Line> {
        final Kind kind;
        boolean retired;

        Row(GuiMessage.Line line, Kind kind) {
            super(line);
            this.kind = kind;
        }
    }

    private final ArrayDeque<Row> rows = new ArrayDeque<>();
    private WeakReference<GuiMessage> latest = new WeakReference<>(null);
    private int expired;
    private int lastTracked;

    public void wrapped(GuiMessage message, GuiMessage.Line line) {
        if (message.signature() != null || !message.content().getStyle().isEmpty()
                || !(message.content().getContents() instanceof TranslatableContents text)
                || text.getFallback() != null || !ownedEnvelope(message.content(),text)) return;
        Kind kind = classify(text);
        if (kind != null) track(message, line, kind);
    }

    private static final java.util.Set<String> CANCEL_LINKS=java.util.Set.of(
            "skyweave_prison.travel.preparing","skyweave_prison.travel.pending",
            "skyweave_prison.travel.entering","skyweave_prison.travel.returning",
            "skyweave_prison.status.preparing","skyweave_prison.status.pending",
            "skyweave_prison.status.entering","skyweave_prison.status.returning");
    private static final java.util.Set<String> RETURN_LINKS=java.util.Set.of(
            "skyweave_prison.travel.entered","skyweave_prison.status.operator_ready");

    /** Recognize only the exact unsigned envelopes emitted by Prison.
     * Arbitrary decorations, commands, styles and additional children stay untouched. */
    private static boolean ownedEnvelope(Component body,TranslatableContents text) {
        var parts=body.getSiblings();String key=text.getKey();
        if(parts.isEmpty())return !RETURN_LINKS.contains(key);
        if(text.getArgs().length!=0)return false;
        if(!parts.getFirst().equals(Component.literal(" ")))return false;
        if(RETURN_LINKS.contains(key))return parts.size()==2 && exactLink(parts.getLast(),"exit","/skyweave prison exit entry");
        if(!CANCEL_LINKS.contains(key))return false;
        boolean cold=key.equals("skyweave_prison.travel.preparing") && parts.size()==4
                && parts.get(1).equals(Component.translatable("skyweave_prison.travel.cold_wait"))
                && parts.get(2).equals(Component.literal(" "));
        if(parts.size()!=2 && !cold)return false;
        var link=parts.getLast();var click=link.getStyle().getClickEvent();
        if(click==null || !click.getValue().startsWith("/skyweave prison cancel "))return false;
        try {
            var id=java.util.UUID.fromString(click.getValue().substring("/skyweave prison cancel ".length()));
            return exactLink(link,"cancel","/skyweave prison cancel "+id);
        } catch(IllegalArgumentException malformed) {return false;}
    }

    private static boolean exactLink(Component actual,String label,String command) {
        return actual.equals(Component.translatable("skyweave_prison.action."+label).withStyle(style->style
                .withColor(net.minecraft.ChatFormatting.AQUA).withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND,command))));
    }

    // Identify the server envelope, independent of language, labels and wrapping.
    private static Kind classify(TranslatableContents text) {
        if (text.getKey().equals(AuthorReply.GUIDE.key()))
            return text.getArgs().length == 1 && text.getArgs()[0] instanceof Component ? Kind.GUIDE : null;
        if(text.getKey().equals("skyweave_prison.travel.returned")) {
            if(text.getArgs().length!=1 || !(text.getArgs()[0] instanceof String value))return null;
            var id=net.minecraft.resources.ResourceLocation.tryParse(value);
            return id!=null && id.toString().equals(value) ? Kind.OUTCOME : null;
        }
        if (text.getArgs().length != 0) return null;
        if (TravelBlocker.REFUSALS.contains(text.getKey())) return Kind.BLOCKED;
        if (TravelBlocker.BESIDE.contains(text.getKey())) return Kind.RELEASED;
        if (TravelBlocker.BEFORE.contains(text.getKey()) || TravelBlocker.INSIDE.contains(text.getKey())) return Kind.STATUS;
        return switch (text.getKey()) {
            case "skyweave_prison.status.away", "skyweave_prison.status.unavailable",
                 "skyweave_prison.status.unvisited", "skyweave_prison.status.discovered",
                 "skyweave_prison.status.paused", "skyweave_prison.status.saved_paused",
                 "skyweave_prison.status.visited", "skyweave_prison.status.held_retry",
                 "skyweave_prison.status.held_preview_timeout", "skyweave_prison.status.held_loading_timeout",
                 "skyweave_prison.status.held_ownership_timeout",
                 "skyweave_prison.status.unvisited_pending", "skyweave_prison.status.visited_pending",
                 "skyweave_prison.status.other_pending",
                 "skyweave_prison.status.preparing", "skyweave_prison.status.held",
                 "skyweave_prison.status.held_timeout", "skyweave_prison.status.held_capacity" -> Kind.STATUS;
            case "skyweave_prison.status.eligible", "skyweave_prison.status.retry" -> Kind.RELEASED;
            case "skyweave_prison.travel.unvisited", "skyweave_prison.travel.unvisited_paused",
                 "skyweave_prison.travel.visit_required", "skyweave_prison.travel.visit_required_paused" -> Kind.DISCOVERY;
            case "skyweave_prison.travel.return_timeout", "skyweave_prison.travel.return_occupied",
                 "skyweave_prison.travel.no_landing", "skyweave_prison.travel.unavailable",
                 "skyweave_prison.travel.return_capacity" -> Kind.REENTRY;
            case "skyweave_prison.travel.preparing","skyweave_prison.travel.pending",
                 "skyweave_prison.travel.entering","skyweave_prison.travel.returning",
                 "skyweave_prison.status.entering","skyweave_prison.status.returning",
                 "skyweave_prison.status.pending" -> Kind.INSTRUCTION;
            case "skyweave_prison.travel.entered","skyweave_prison.status.operator_ready" -> Kind.ENTRY_READY;
            case "skyweave_prison.status.idle" -> Kind.OUTCOME;
            case "skyweave_prison.travel.busy", "skyweave_prison.travel.no_pending","skyweave_prison.travel.idle",
                 "skyweave_prison.travel.capacity", "skyweave_prison.travel.cancel_unavailable" -> Kind.REQUEST;
            case "skyweave_prison.travel.arrived", "skyweave_prison.travel.cancelled",
                 "skyweave_prison.travel.occupied", "skyweave_prison.travel.unsafe", "skyweave_prison.travel.timeout",
                 "skyweave_prison.travel.denied",
                 "skyweave_prison.travel.uncertain", "skyweave_prison.travel.stale" -> Kind.OUTCOME;
            default -> null;
        };
    }

    private void track(GuiMessage message, GuiMessage.Line line, Kind kind) {
        if (!latest.refersTo(message)) {
            latest = new WeakReference<>(message);
            for (var row : rows) {
                if (!row.retired && kind.replaces(row.kind)) {
                    row.retired = true;
                    expired++;
                }
            }
        }
        if (kind == Kind.DISCOVERY || kind == Kind.OUTCOME) return;
        if (rows.size() == HISTORY) {
            var removed = rows.removeFirst();
            if (removed.retired) expired--;
        }
        lastTracked = line.addedTime();
        rows.addLast(new Row(line, kind));
    }

    public int displayTime(GuiMessage.Line line, int original, int now, boolean focused) {
        // Leave open history and naturally expired lines untouched.
        if (focused || expired == 0 || now - original >= LIFETIME || original - lastTracked > 0) return original;
        int left = expired;
        for (var row : rows) {
            if (!row.retired) continue;
            if (row.refersTo(line)) return now - LIFETIME;
            if (--left == 0) break;
        }
        return original;
    }
}
