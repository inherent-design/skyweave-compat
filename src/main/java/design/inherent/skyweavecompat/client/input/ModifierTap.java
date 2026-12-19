package design.inherent.skyweavecompat.client.input;

import java.util.ArrayDeque;

/** Defers acknowledged native presses; it never creates an unacknowledged click. */
public final class ModifierTap {
    private static final int MAX_PENDING = 32;
    private static final class Press {
        boolean down = true;
        boolean cancelled;
        boolean acknowledged;
        Press(boolean isolated) { cancelled = !isolated; }
    }
    private final ArrayDeque<Press> pending = new ArrayDeque<>();
    private Press held;
    private boolean quarantined;
    private boolean physicallyDown;

    public void press(boolean isolated) {
        if (physicallyDown) return;
        physicallyDown = true;
        if (quarantined) return;
        if (pending.size() == MAX_PENDING) {
            pending.clear(); held = null; quarantined = true; return;
        }
        held = new Press(isolated);
        pending.addLast(held);
    }

    public void otherInput() { if (held != null) held.cancelled = true; }

    public void release() {
        physicallyDown = false;
        if (held != null) { held.down = false; held = null; }
    }

    public boolean consume(boolean nativeClick) {
        if (quarantined) {
            if (!nativeClick && !physicallyDown) quarantined = false;
            return false;
        }
        if (nativeClick) {
            for (var press : pending) if (!press.acknowledged) {
                press.acknowledged = true; break;
            }
        }
        while (!pending.isEmpty()) {
            var press = pending.getFirst();
            if (press.down) return false;
            if (!press.acknowledged) {
                // A cleared native queue cannot authorize an old or later borrowed action.
                if (!nativeClick) cancelAll();
                return false;
            }
            pending.removeFirst();
            if (!press.cancelled) return true;
        }
        return false;
    }

    public void cancelAll() {
        pending.clear(); held = null; physicallyDown = false; quarantined = false;
    }
}
