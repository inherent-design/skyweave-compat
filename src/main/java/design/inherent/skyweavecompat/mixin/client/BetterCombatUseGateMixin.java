/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/** Apply after Better Combat's default-priority callback; the patch verifies merged provenance. */
@Mixin(value = Minecraft.class, priority = 500)
abstract class BetterCombatUseGateMixin {}
