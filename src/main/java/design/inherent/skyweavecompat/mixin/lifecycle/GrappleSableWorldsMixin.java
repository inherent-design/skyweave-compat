package design.inherent.skyweavecompat.mixin.lifecycle;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Active servers own their levels; the UUID-only tick journal must not own retired levels. */
@Pseudo
@Mixin(targets = "com.weaversworkshop.grapplemod.compat.sable.SableCompatModule", remap = false)
abstract class GrappleSableWorldsMixin {
    @Shadow @Final @Mutable
    private Map<ServerLevel, Set<UUID>> lastSeen;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void skyweave$weakLevelKeys(CallbackInfo ci) {
        lastSeen = new WeakHashMap<>(lastSeen);
    }
}
