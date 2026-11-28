/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/** Post-application marker for the exact native poll-handler call sites. */
@Mixin(Minecraft.class)
abstract class SkyboundGlobalUseMixin {}
