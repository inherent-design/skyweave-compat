/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.flashback;

import com.google.gson.JsonElement;
import com.google.gson.JsonSerializationContext;
import java.lang.reflect.Type;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Preserve the native concrete codecs omitted by the base serializer used by bridge history. */
@Pseudo
@Mixin(targets = "com.moulberry.flashback.keyframe.Keyframe$TypeAdapter", remap = false)
public abstract class KeyframeHistoryMixin {
    @Inject(method = "serialize(Lcom/moulberry/flashback/keyframe/Keyframe;Ljava/lang/reflect/Type;Lcom/google/gson/JsonSerializationContext;)Lcom/google/gson/JsonElement;",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void skyweave$nativeHistoryCodec(@Coerce Object keyframe, Type type,
            JsonSerializationContext context, CallbackInfoReturnable<JsonElement> callback) {
        if (keyframe != null && switch (keyframe.getClass().getName()) {
            case "com.moulberry.flashback.keyframe.impl.TrackEntityKeyframe",
                    "com.moulberry.flashback.keyframe.impl.TimelapseKeyframe" -> true;
            default -> false;
        }) callback.setReturnValue(context.serialize(keyframe, keyframe.getClass()));
    }
}
