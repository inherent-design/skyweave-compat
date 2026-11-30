package design.inherent.skyweavecompat.client.flashback;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** One explicit file operation; cancellation does not imply rollback or thread retirement. */
public final class RecordingRecoveryJob {
    public enum Operation { RETRY_FILES, PREPARE_COPY, PUBLISH_ARCHIVE }
    public record Status(String jobId, String failureId, Operation operation, String code, String outputPath,
                         String partialDirectory, int completeTicks, boolean cancellationRequested,
                         boolean workerRetired, String failureCode, String causeType, String detail, String observedAt,
                         String partialArchive, String publicationState, java.util.List<String> rangeNotes) { }
    private final String id=UUID.randomUUID().toString();
    private final RecordingFailure owner;
    private final Operation operation;
    private final Path destination;
    private final Set<String> actions;
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private final Thread worker;
    private volatile String outcome;
    private volatile Exception failure;
    private volatile RecordingRecoveryCandidate.Result prepared;
    private volatile RecordingRecoveryArchive.Result archive;

    private RecordingRecoveryJob(RecordingFailure owner,Operation operation,Path destination,Set<String> actions,RecordingRecoveryCandidate.Result input)throws IOException {
        if(owner.status()==null||!owner.status().workerRetired())throw new RecordingChunkValidator.Refused("WORKER_PENDING","The recording worker has not retired");
        this.owner=owner;this.operation=operation;this.destination=destination;this.actions=Set.copyOf(actions);this.prepared=input;
        worker=Thread.ofPlatform().daemon(true).name("skyweave-recording-recovery").unstarted(this::run);
        worker.start();
    }
    public static RecordingRecoveryJob retry(RecordingFailure owner)throws IOException {
        return new RecordingRecoveryJob(owner,Operation.RETRY_FILES,null,Set.of(),null);
    }
    public static RecordingRecoveryJob prepare(RecordingFailure owner,Path destination,Set<String> actions)throws IOException {
        return new RecordingRecoveryJob(owner,Operation.PREPARE_COPY,destination.toAbsolutePath().normalize(),actions,null);
    }
    public static RecordingRecoveryJob publish(RecordingFailure owner,RecordingRecoveryCandidate.Result input,Path destination,Set<String> actions)throws IOException{
        return new RecordingRecoveryJob(owner,Operation.PUBLISH_ARCHIVE,destination.toAbsolutePath().normalize(),actions,java.util.Objects.requireNonNull(input));
    }
    public String id(){return id;}
    public RecordingFailure owner(){return owner;}
    public boolean workerRetired(){return !worker.isAlive();}
    public boolean cancel(String jobId){if(!id.equals(jobId)||workerRetired())return false;cancelled.set(true);return true;}
    public RecordingRecoveryCandidate.Result prepared(){return workerRetired()?prepared:null;}
    public RecordingRecoveryArchive.Result archive(){return workerRetired()&&"RECOVERY_ARCHIVE_SAVED_UNVERIFIED".equals(outcome)?archive:null;}
    public Exception failure(){return failure;}
    public Status status(){
        boolean retired=workerRetired();var cause=failure;String partial=null,reason=null;
        if(cause instanceof RecordingRecoveryCandidate.CopyFailed copy){partial=copy.partialDirectory().toString();reason=copy.code();}
        String partialArchive=null,publication=operation==Operation.PUBLISH_ARCHIVE?"ARCHIVE_PENDING":null;
        if(operation==Operation.PUBLISH_ARCHIVE&&workerRetired())publication="ARCHIVE_NOT_PUBLISHED";
        if(cause instanceof RecordingRecoveryArchive.PublicationFailed failed){
            partialArchive=failed.partialArchive()==null?null:failed.partialArchive().toString();
            publication=failed.destinationMayExist()?"ARCHIVE_PUBLICATION_UNCERTAIN":"ARCHIVE_NOT_PUBLISHED";
        }
        if(archive!=null){publication="ARCHIVE_SAVED_UNVERIFIED";partialArchive=archive.retainedPartial()==null?null:archive.retainedPartial().toString();}
        Throwable root=cause;
        for(int i=0;root!=null&&i<16&&root.getCause()!=null&&root.getCause()!=root;i++)root=root.getCause();
        if(root instanceof RecordingChunkValidator.Refused refused)reason=refused.code();
        String code=!retired?(cancelled.get()?"RECOVERY_CANCEL_REQUESTED":outcome==null?"RECOVERY_RUNNING":"RECOVERY_STOPPING")
                :outcome==null?"RECOVERY_WORKER_LOST":outcome;
        String detail=root==null?null:root instanceof java.nio.file.FileSystemException fs&&fs.getReason()!=null?fs.getReason():root.getMessage();
        if(detail!=null&&detail.length()>512)detail=detail.substring(0,509)+"...";
        return new Status(id,owner.failureId(),operation,code,destination==null?owner.status().outputFolder():destination.toString(),partial,
                prepared==null?0:prepared.completeTicks(),cancelled.get(),retired,reason,root==null?null:root.getClass().getName(),detail,Instant.now().toString(),
                partialArchive,publication,archive!=null?archive.notes():prepared==null?java.util.List.of():prepared.notes());
    }
    private void run(){
        try{
            RecordingChunkValidator.checkCancel(cancelled::get);
            if(operation==Operation.RETRY_FILES){
                if(!owner.hasUnsavedRetainedData()){outcome="RECOVERY_NOTHING_TO_SAVE";return;}
                owner.retryRetainedFiles(cancelled::get);
                outcome=owner.hasUnsavedRetainedData()?"RECOVERY_RETRY_INCOMPLETE":"RECOVERY_FILES_SAVED_UNVERIFIED";
            }else if(operation==Operation.PREPARE_COPY){
                prepared=RecordingRecoveryCandidate.prepare(owner.status(),destination,actions,cancelled::get);
                outcome="RECOVERY_COPY_PREPARED_UNVERIFIED";
            }else{
                archive=RecordingRecoveryArchive.publish(prepared,destination,actions,cancelled::get);
                outcome="RECOVERY_ARCHIVE_SAVED_UNVERIFIED";
            }
        }catch(IOException|RuntimeException failed){
            failure=failed;
            Throwable root=failed;for(int i=0;i<16&&root.getCause()!=null&&root.getCause()!=root;i++)root=root.getCause();
            outcome=failed instanceof RecordingRecoveryArchive.PublicationFailed published&&published.destinationMayExist()?"RECOVERY_ARCHIVE_UNCERTAIN"
                    :root instanceof RecordingChunkValidator.Refused refused&&refused.code().equals("CANCELLED")?"RECOVERY_CANCELLED":"RECOVERY_FAILED";
        }
    }
}
