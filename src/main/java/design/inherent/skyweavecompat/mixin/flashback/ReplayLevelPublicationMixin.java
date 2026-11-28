package design.inherent.skyweavecompat.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.FlashbackDhLevels;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.playback.ReplayGamePacketHandler", remap = false)
public class ReplayLevelPublicationMixin {
    @WrapOperation(method = "ensureWorldCreated", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
            require = 1, allow = 1)
    private Object skyweave$publishDhLevel(Map<Object, Object> levels, Object dimension, Object value,
            Operation<Object> original) {
        Object previous = original.call(levels, dimension, value);
        if (value instanceof ServerLevel level) FlashbackDhLevels.published(level);
        return previous;
    }
}
