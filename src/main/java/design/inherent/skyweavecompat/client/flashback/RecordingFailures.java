package design.inherent.skyweavecompat.client.flashback;

import com.mojang.logging.LogUtils;
import design.inherent.skyweavecompat.mixin.flashback.FlashbackToastAccess;
import design.inherent.skyweavecompat.mixin.client.RecordingToastWidthAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Persistent native chat/history and an explicit local status command; no configuration writer. */
public final class RecordingFailures {
    private static volatile RecordingFailure latest;
    private static RecordingSaverState pending;
    private RecordingFailures() { }
    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> {
            var dispatcher=event.getDispatcher();
            dispatcher.register(Commands.literal("skyweave_recording_status").executes(ctx -> summary()));
            RecordingRecoveryControls.register(dispatcher);
        });
        // Only this client knows whether local recording commands are installed.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System event) -> {
            if (event.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents title
                    && title.getKey().equals("skyweave_compat.commands.title")) {
                event.setMessage(event.getMessage().copy().append(" ").append(Component.literal("[recording]")
                        .withStyle(style -> style.withColor(net.minecraft.ChatFormatting.AQUA)
                                .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                                        net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/skyweave recording")))));
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> refresh());
    }
    public static void publish(RecordingFailure failure, RecordingSaverState saver) {
        if (!Minecraft.getInstance().isSameThread()) throw new IllegalStateException("Recording status requires the client owner");
        latest = failure;
        failure.observe(saver.skyweave$workerRetired(), saver.skyweave$pendingTasks());
        pending = failure.status().workerRetired() ? null : saver;
        LogUtils.getLogger().error("Recording failed; retained output at {}", failure.status().outputFolder(), failure);
        if (failure.reportFailure() != null) LogUtils.getLogger().error("Could not persist recording failure status", failure.reportFailure());
        show();
        toast();
    }
    static void refresh() {
        RecordingRecoveryControls.poll();
        if (pending == null || !pending.skyweave$workerRetired()) return;
        latest.observe(true, pending.skyweave$pendingTasks());
        pending = null;
        show();
        toast();
    }
    public static boolean canStart() {
        refresh();
        if(RecordingRecoveryControls.hasRunningJob()){
            Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("skyweave_compat.recording.recovery.wait_for_operation"));return false;
        }
        if (pending == null) {
            if (latest == null || !latest.hasUnsavedRetainedData()) return true;
            show();
            return false;
        }
        Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("skyweave_compat.recording.wait_for_worker"));
        show();
        return false;
    }
    public static RecordingFailure.Status latestStatus() { var observed = latest; return observed == null ? null : observed.status(); }
    static RecordingFailure latestFailure(){return latest;}
    static int summary() {
        refresh();
        if (latest == null) { show(); return 0; }
        var chat = Minecraft.getInstance().gui.getChat();
        var line = Component.translatable(latest.status().workerRetired()
                ? "skyweave_compat.recording.stopped" : "skyweave_compat.recording.stopping");
        if (latest.hasUnsavedRetainedData())
            line.append(" ").append(Component.translatable("skyweave_compat.recording.memory_only"));
        for (String action : java.util.List.of("details", "recovery"))
            line.append(" ").append(Component.translatable("skyweave_compat.recording.link."+action)
                    .withStyle(style -> style.withColor(net.minecraft.ChatFormatting.AQUA)
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                                    net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND,"/skyweave recording "+action))));
        chat.addMessage(line);
        return 1;
    }
    static void show() {
        var chat = Minecraft.getInstance().gui.getChat();
        if (latest == null) { chat.addMessage(Component.translatable("skyweave_compat.recording.no_failure")); return; }
        var state = latest.status();
        chat.addMessage(Component.translatable("skyweave_compat.recording.output_location", state.outputFolder()));
        chat.addMessage(Component.translatable("skyweave_compat.recording.output_unverified"));
        var point=state.capturePoint();
        chat.addMessage(Component.translatable("skyweave_compat.recording.capture_channel",point.channel(),
                point.nativeAction() == null ? Component.translatable("skyweave_compat.recording.not_observed") : point.nativeAction()));
        chat.addMessage(Component.translatable("skyweave_compat.recording.capture_ticks",
                point.completedWorkerTicks() == null ? Component.translatable("skyweave_compat.recording.not_observed") : point.completedWorkerTicks(),
                point.lastClientQueuedTicks() == null ? Component.translatable("skyweave_compat.recording.not_observed") : point.lastClientQueuedTicks()));
        chat.addMessage(Component.translatable("skyweave_compat.recording.range_unvalidated"));
        if (!state.outputFolderPresent()) chat.addMessage(Component.translatable("skyweave_compat.recording.output_unavailable"));
        if (latest.reportFailure() != null) chat.addMessage(Component.translatable("skyweave_compat.recording.status_not_saved"));
        if (latest.hasUnsavedRetainedData()) chat.addMessage(Component.translatable("skyweave_compat.recording.memory_only"));
        // Keep the outcome newest, even when the full path needs several lines.
        // Preserve both argument positions for existing translations.
        chat.addMessage(Component.translatable(state.workerRetired() ? "skyweave_compat.recording.failed_stopped" : "skyweave_compat.recording.failed_pending",
                state.outputFolder(), latest.summary()));
    }
    private static void toast() {
        updateRecordingNotice(Minecraft.getInstance().getToasts(), FlashbackToastAccess.skyweave$recordingToastId(),
                Component.translatable("skyweave_compat.recording.failure_title"), Component.translatable(
                        latest.status().workerRetired() ? "skyweave_compat.recording.failure_stopped" : "skyweave_compat.recording.failure_pending"));
    }
    public static void updateRecordingNotice(ToastComponent component, SystemToast.SystemToastId id, Component title, Component message) {
        var current = component.getToast(SystemToast.class, id);
        if (current != null) {
            // Native reset changes text but leaves its final width unchanged.
            // Reuse native sizing so a longer state or translation still fits.
            ((RecordingToastWidthAccess)current).skyweave$recordingToastWidth(new SystemToast(id, title, message).width());
        }
        SystemToast.addOrUpdate(component, id, title, message);
    }
}
