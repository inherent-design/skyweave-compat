/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.interaction;

/** One connection-owned shared press; only actual native interaction results can admit it. */
public final class SharedUseAdmission {
    public enum Outcome { PASS, CONSUMED, DENIED }
    private long latest;
    private long pending;
    private boolean observed;
    private boolean blocked;

    /** New press IDs are monotonic for this connection, including across world changes. */
    public boolean begin(long token) {
        if(token<=0 || token<=latest)return false;
        latest=token;pending=token;observed=false;blocked=false;return true;
    }

    /** Native results outside an open owned request have no effect. */
    public void observe(Outcome outcome) {
        if(pending==0)return;
        observed=true;if(outcome!=Outcome.PASS)blocked=true;
    }

    /** Detach before calling an upstream action; repeated or reentrant completion cannot act twice. */
    public boolean complete(long token) {
        if(token<=0 || token!=pending)return false;
        boolean allowed=observed && !blocked;retire();return allowed;
    }

    /** Retire the request without making an old press ID eligible again. */
    public void retire(){pending=0;observed=false;blocked=false;}
}
