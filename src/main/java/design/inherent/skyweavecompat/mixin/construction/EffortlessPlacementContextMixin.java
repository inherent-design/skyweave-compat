package design.inherent.skyweavecompat.mixin.construction;

import design.inherent.skyweavecompat.construction.BatchPlacementHit;
import neoforge.nl.requios.effortlessbuilding.network.PlaceBuildModePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Correct only the two native BlockItem contexts, before replacement and orientation resolve. */
@Mixin(targets = "neoforge.nl.requios.effortlessbuilding.network.PacketHandler", remap = false)
abstract class EffortlessPlacementContextMixin {
    @ModifyArgs(method = "handlePlaceBuildMode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/BlockHitResult;<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Z)V",
            ordinal = 0, remap = true), require = 1, allow = 1)
    private static void skyweave$randomizedHit(Args args, PlaceBuildModePacket packet, ServerPlayer player) {
        skyweave$targetLocalHit(args, packet);
    }

    @ModifyArgs(method = "handlePlaceBuildMode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/BlockHitResult;<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Z)V",
            ordinal = 1, remap = true), require = 1, allow = 1)
    private static void skyweave$heldBlockHit(Args args, PlaceBuildModePacket packet, ServerPlayer player) {
        skyweave$targetLocalHit(args, packet);
    }

    private static void skyweave$targetLocalHit(Args args, PlaceBuildModePacket packet) {
        BlockPos target = args.get(2);
        args.set(0, BatchPlacementHit.translate(packet.hitLocation(), packet.firstPos(), target));
    }
}
