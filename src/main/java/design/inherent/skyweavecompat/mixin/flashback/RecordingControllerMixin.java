package design.inherent.skyweavecompat.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.moulberry.flashback.Flashback;
import design.inherent.skyweavecompat.client.flashback.RecordingFailureState;
import design.inherent.skyweavecompat.client.flashback.RecordingFailure;
import design.inherent.skyweavecompat.client.flashback.RecordingFailures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.Flashback", remap = false)
public abstract class RecordingControllerMixin {
    @WrapOperation(method = {"startRecordingReplay()V", "pauseRecordingReplay(Z)V", "finishRecordingReplay()V", "cancelRecordingReplay()V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/toasts/SystemToast;add(Lnet/minecraft/client/gui/components/toasts/ToastComponent;Lnet/minecraft/client/gui/components/toasts/SystemToast$SystemToastId;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;)V"), require = 1)
    private static void skyweave$currentRecordingNotice(ToastComponent component, SystemToast.SystemToastId id,
            Component title, Component message, Operation<Void> original) {
        if (id == FlashbackToastAccess.skyweave$recordingToastId()) RecordingFailures.updateRecordingNotice(component, id, title, message);
        else original.call(component, id, title, message);
    }
    @WrapMethod(method = "startRecordingReplay()V")
    private static void skyweave$waitForPreviousWorker(Operation<Void> original) {
        if (RecordingFailures.canStart()) original.call();
    }
    @WrapMethod(method = "finishRecordingReplay()V")
    private static void skyweave$noFalseFinish(Operation<Void> original) {
        var recorder = Flashback.RECORDER;
        try { original.call(); }
        catch (RecordingFailure failure) {
            if (!(recorder instanceof RecordingFailureState state) || state.skyweave$recordingFailure() != failure) throw failure;
        }
    }
    @WrapMethod(method = "cancelRecordingReplay()V")
    private static void skyweave$preserveFailedCancel(Operation<Void> original) {
        var recorder = Flashback.RECORDER;
        try { original.call(); }
        catch (RecordingFailure failure) {
            if (!(recorder instanceof RecordingFailureState state) || state.skyweave$recordingFailure() != failure) throw failure;
        }
    }
}
