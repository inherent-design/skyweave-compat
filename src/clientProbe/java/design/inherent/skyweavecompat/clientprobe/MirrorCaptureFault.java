/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

/** Only armed in an isolated single-panel, depth-one window on the render thread. */
public final class MirrorCaptureFault {
    static boolean armed, refused;

    private MirrorCaptureFault() {}

    public static boolean refuseOnce() {
        if (!armed || refused) return false;
        armed = false;
        refused = true;
        return true;
    }
}
