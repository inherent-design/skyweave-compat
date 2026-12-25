/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ServerPlayer.class)
public interface BedChecks {
    @Invoker("bedInRange") boolean prison$inRange(BlockPos head, Direction facing);
    @Invoker("bedBlocked") boolean prison$blocked(BlockPos head, Direction facing);
}
