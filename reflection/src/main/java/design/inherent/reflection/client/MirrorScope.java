/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

/** Visible only to hooks inside this thread's reflected render. */
public final class MirrorScope {
    private static final ThreadLocal<Boolean> active = new ThreadLocal<>();
    private MirrorScope() {}
    static void enter() { active.set(true); }
    public static boolean active() { return active.get() != null; }
    static void clear() { active.remove(); }
}
