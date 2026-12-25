package design.inherent.skyweavecompat.client.flashback;

import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Explicit commands over the actual failed recorder; no configuration or cue document. */
public final class RecordingRecoveryControls {
    public record Refusal(String action,String code,String detail,String observedAt) { }
    private static RecordingRecoveryJob job,announced;
    private static Refusal refusal;
    private RecordingRecoveryControls(){ }
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher){
        var root = dispatcher.getRoot().getChild("skyweave");
        if (root != null && root.getChild("recording") != null) return;
        dispatcher.register(Commands.literal("skyweave").then(Commands.literal("recording")
                .executes(ctx -> RecordingFailures.summary())
                .then(Commands.literal("status").executes(ctx -> RecordingFailures.summary()).then(invalid()))
                .then(Commands.literal("details").executes(ctx -> { RecordingFailures.show();return 1; }).then(invalid()))
                .then(recovery("recovery")).then(invalid())));
    }

    public static boolean retired(String input) {
        int end = 0;
        while (end < input.length() && !Character.isWhitespace(input.charAt(end))) end++;
        return switch (input.substring(0, end)) {
            case "skyweave_recording_status", "skyweave_recording_recovery" -> true;
            default -> false;
        };
    }
    public static boolean rejectRetired(String input) {
        if (!retired(input)) return false;
        invalidInput();
        return true;
    }

    // NeoForge forwards unrecognized commands. Consume malformed local tails, including IDs, here.
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack,String> invalid() {
        return Commands.argument("invalid",StringArgumentType.greedyString()).executes(ctx -> invalidInput());
    }
    private static int invalidInput() {
        say("skyweave_compat.recording.invalid");return 0;
    }
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> recovery(String name) {
        var root=Commands.literal(name).executes(ctx->{RecordingFailures.refresh();show();return 1;})
                .then(Commands.literal("status").executes(ctx->{RecordingFailures.refresh();show();return 1;}).then(invalid()));
        for (String action:List.of("retry","prepare","archive","cancel","discard-memory")) {
            boolean cancel=action.equals("cancel");
            String argument=cancel?"jobId":"failureId";
            root.then(Commands.literal(action).executes(ctx->invalidInput())
                    .then(Commands.argument(argument,StringArgumentType.greedyString())
                            .suggests((context,builder)->{
                                var failure=RecordingFailures.latestFailure();
                                if(cancel && job!=null)builder.suggest(job.id());
                                if(!cancel && failure!=null)builder.suggest(failure.failureId());
                                return builder.buildFuture();
                            }).executes(ctx->{
                                String id=StringArgumentType.getString(ctx,argument);
                                if (!id.matches("[a-zA-Z0-9_+.\\-]{1,128}"))return invalidInput();
                                return switch(action) {
                                    case "retry" -> retry(id);
                                    case "prepare" -> prepare(id);
                                    case "archive" -> archive(id);
                                    case "cancel" -> cancel(id);
                                    case "discard-memory" -> discard(id);
                                    default -> invalidInput();
                                };
                            })));
        }
        return root.then(invalid());
    }
    public static RecordingRecoveryJob.Status status(){return job==null?null:job.status();}
    public static RecordingRecoveryCandidate.Result preparedResult(){return job==null?null:job.prepared();}
    public static RecordingRecoveryArchive.Result archivedResult(){return job==null?null:job.archive();}
    public static Refusal lastRefusal(){return refusal;}
    public static boolean hasRunningJob(){return job!=null&&!job.workerRetired();}
    private static int retry(String failureId){return perform("retry",()->{
        var failure=select(failureId);idle();job=RecordingRecoveryJob.retry(failure);showJob();
    });}
    private static int prepare(String failureId){return perform("prepare",()->{
        var failure=select(failureId);idle();
        Path game=Minecraft.getInstance().gameDirectory.toPath().toRealPath(),base=game.resolve("skyweave-recording-recovery");
        if(!Files.exists(base,LinkOption.NOFOLLOW_LINKS))Files.createDirectory(base);
        if(!Files.isDirectory(base,LinkOption.NOFOLLOW_LINKS))throw new RecordingChunkValidator.Refused("DESTINATION_CONFLICT","The recovery output location is not a regular directory");
        job=RecordingRecoveryJob.prepare(failure,base.resolve(UUID.randomUUID().toString()),nativeActions());showJob();
    });}
    private static int cancel(String jobId){return perform("cancel",()->{
        if(job==null||!job.cancel(jobId))throw new RecordingChunkValidator.Refused("JOB_UNAVAILABLE","That recovery operation is no longer running; check its status before retrying");
        showJob();
    });}
    private static int archive(String failureId){return perform("archive",()->{
        var failure=select(failureId);idle();var copy=job==null?null:job.prepared();
        if(copy==null||job.owner()!=failure)throw new RecordingChunkValidator.Refused("COPY_NOT_PREPARED","Prepare a validated copy for this recording failure before saving an archive");
        Path folder=nativeReplayFolder();
        job=RecordingRecoveryJob.publish(failure,copy,folder.resolve("Recovered-"+UUID.randomUUID()+".zip"),nativeActions());showJob();
    });}
    private static int discard(String failureId){return perform("discard-memory",()->{
        var failure=select(failureId);idle();var discarded=failure.discardUnsavedMemory(failureId);
        failure.observe(true,failure.status().pendingTasks());
        say("skyweave_compat.recording.recovery.discarded",discarded.rawBytes(),discarded.metadataDocuments());
    });}
    private static RecordingFailure select(String id)throws IOException{
        var failure=RecordingFailures.latestFailure();
        if(failure==null)throw new RecordingChunkValidator.Refused("FAILURE_UNAVAILABLE","No recording failure is available in this session");
        if(!failure.failureId().equals(id))throw new RecordingChunkValidator.Refused("CONFIRMATION_MISMATCH","The failure ID changed or does not match; check recording status first");
        if(!failure.status().workerRetired())throw new RecordingChunkValidator.Refused("WORKER_PENDING","The recording worker is still stopping");
        return failure;
    }
    private static void idle()throws IOException{
        if(hasRunningJob())throw new RecordingChunkValidator.Refused("OPERATION_BUSY","Wait for the current recovery operation to stop before starting another or discarding memory");
    }
    @FunctionalInterface private interface Action{void run()throws IOException;}
    private static int perform(String action,Action work){
        if(!Minecraft.getInstance().isSameThread())throw new IllegalStateException("Recovery commands require the client owner");
        RecordingFailures.refresh();
        try{work.run();refusal=null;return 1;}
        catch(IOException|RuntimeException failed){
            String code=failed instanceof RecordingChunkValidator.Refused refused?refused.code():"RECOVERY_COMMAND_FAILED";
            refusal=new Refusal(action,code,failed.getMessage(),Instant.now().toString());
            LogUtils.getLogger().warn("Recording recovery {} refused ({})",action,code,failed);
            say("skyweave_compat.recording.recovery.refused",failed.getMessage());return 0;
        }
    }
    public static void poll(){
        if(job==null||!job.workerRetired()||job==announced)return;
        announced=job;
        var failure=job.owner();failure.observe(true,failure.status().pendingTasks());
        var status=job.status();
        if(job.failure()!=null)LogUtils.getLogger().warn("Recording recovery operation stopped: {}",status,job.failure());
        try{
            Path folder=Path.of(failure.status().outputFolder());
            if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))throw new IOException("The recording folder is unavailable");
            Path receipt=Files.createTempFile(folder,"skyweave-recovery-operation-",".json");
            Files.writeString(receipt,new GsonBuilder().setPrettyPrinting().create().toJson(status)+"\n",StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
        }catch(IOException|RuntimeException unavailable){
            LogUtils.getLogger().warn("Could not persist recording recovery operation status",unavailable);
            say("skyweave_compat.recording.recovery.receipt_unavailable");
        }
        showJob();
    }
    public static void show(){
        var failure=RecordingFailures.latestFailure();
        if(failure==null){say("skyweave_compat.recording.no_failure");return;}
        say("skyweave_compat.recording.recovery.failure_id",failure.failureId());
        say("skyweave_compat.recording.output_location",failure.status().outputFolder());
        if(failure.hasUnsavedRetainedData())say("skyweave_compat.recording.memory_only");
        if(failure.status().retainedOutput()!=null&&failure.status().retainedOutput().code().equals("UNSAVED_MEMORY_DISCARDED"))say("skyweave_compat.recording.recovery.memory_discarded");
        for(String action:List.of("retry","prepare","archive","discard-memory")){
            String command="/skyweave recording recovery "+action+" "+failure.failureId();
            Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("skyweave_compat.recording.recovery.command."+action)
                    .withStyle(style->style.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND,command))));
        }
        if(job!=null)showJob();
        if(refusal!=null)say("skyweave_compat.recording.recovery.refused",refusal.detail());
    }
    private static void showJob(){
        var state=job.status();
        say("skyweave_compat.recording.recovery.operation",state.jobId(),state.failureId(),Component.translatable("skyweave_compat.recording.recovery.kind."+state.operation().name().toLowerCase(java.util.Locale.ROOT)));
        say("skyweave_compat.recording.recovery.state."+state.code().toLowerCase(java.util.Locale.ROOT));
        say("skyweave_compat.recording.recovery.destination",state.outputPath());
        if(state.partialDirectory()!=null)say("skyweave_compat.recording.recovery.partial",state.partialDirectory());
        if(state.partialArchive()!=null)say("skyweave_compat.recording.recovery.partial_archive",state.partialArchive());
        if(state.workerRetired()&&state.completeTicks()>0)say("skyweave_compat.recording.recovery.complete_ticks",state.completeTicks());
        for(String note:state.rangeNotes())say("skyweave_compat.recording.recovery.range_note",note);
        if(state.detail()!=null)say("skyweave_compat.recording.recovery.refused",state.detail());
        if(!state.workerRetired()){
            String command="/skyweave recording recovery cancel "+state.jobId();
            Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("skyweave_compat.recording.recovery.cancel_hint")
                    .withStyle(style->style.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND,command))));
        }
    }
    private static Set<String> nativeActions()throws IOException{
        try{
            var names=new HashSet<String>();
            for(Object action:(List<?>)Class.forName("com.moulberry.flashback.action.ActionRegistry").getMethod("getActions").invoke(null))
                names.add(action.getClass().getMethod("name").invoke(action).toString());
            return Set.copyOf(names);
        }catch(ReflectiveOperationException unavailable){
            var failure=new RecordingChunkValidator.Refused("ACTIONS_UNAVAILABLE","The native Flashback action registry is unavailable");failure.initCause(unavailable);throw failure;
        }
    }
    private static Path nativeReplayFolder()throws IOException{
        try{
            Path nativeFolder=((Path)Class.forName("com.moulberry.flashback.Flashback").getMethod("getReplayFolder").invoke(null)).toAbsolutePath().normalize();
            Path game=Minecraft.getInstance().gameDirectory.toPath().toRealPath(),parent=nativeFolder.getParent().toRealPath();
            if(!parent.startsWith(game))throw new RecordingChunkValidator.Refused("DESTINATION_CONFLICT","The native replay folder leaves this game directory");
            Path folder=parent.resolve(nativeFolder.getFileName());
            if(!Files.exists(folder,LinkOption.NOFOLLOW_LINKS))Files.createDirectory(folder);
            if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))throw new RecordingChunkValidator.Refused("DESTINATION_CONFLICT","The native replay destination is not a regular folder");
            return folder;
        }catch(ReflectiveOperationException unavailable){
            var failure=new RecordingChunkValidator.Refused("DESTINATION_UNAVAILABLE","The native Flashback replay folder is unavailable");failure.initCause(unavailable);throw failure;
        }
    }
    private static void say(String key,Object...arguments){Minecraft.getInstance().gui.getChat().addMessage(Component.translatable(key,arguments));}
}
