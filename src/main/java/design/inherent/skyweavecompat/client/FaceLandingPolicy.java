/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client;

/** Face-only severity; native movement and body landing signals remain authoritative. */
public final class FaceLandingPolicy {
    private FaceLandingPolicy() {}

    public static int weight(int nativeWeight, boolean hurt, float hurtTicks) {
        boolean recentHurt = Float.isFinite(hurtTicks) && hurtTicks >= 0 && hurtTicks < 14;
        return (nativeWeight == 2 || nativeWeight == 3) && !hurt && !recentHurt ? 1 : nativeWeight;
    }
}
