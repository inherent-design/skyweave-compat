/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client;

import net.minecraft.world.entity.player.PlayerModelPart;

/** A worn full-body suit covers outer clothes, never the underlying body or head. */
public final class WingsuitSkinCoverage {
    private WingsuitSkinCoverage() {}

    public static boolean visible(boolean nativeVisible, PlayerModelPart part, boolean equipped) {
        if (!nativeVisible || !equipped) return nativeVisible;
        return switch (part) {
            case JACKET, LEFT_SLEEVE, RIGHT_SLEEVE, LEFT_PANTS_LEG, RIGHT_PANTS_LEG -> false;
            default -> true;
        };
    }
}
