# Replay recording adapters

Recording adapters preserve Flashback's archive, packet, and recorder ownership. They do not reinterpret shader cue files or edit replay camera tracks. Recording and playback capabilities must be qualified separately for the selected provider cohort.

## Synthetic client sounds

`flashback.synthetic_sounds` is a client-only startup switch, enabled by default for Flashback 0.39.10 and, when present, NeoForge bridge 1.0.19, 1.0.21, 1.0.24, or 1.0.26. These versions select the same sound adapter; other recording, replay, and authoring features retain their own admission requirements. It does not require Iris, Distant Horizons, or the experimental shader-control switches. Explicit false selects no recording-sound hooks and imposes no provider-version constraint for this adaptation.

The adapter handles locally synthesized positional and entity sound events at the recorder boundary. It follows the recorder's current registry context. An already direct sound or a reference encodable by the native holder ID map retains its original representation. Otherwise, the recording receives a direct holder containing the original sound value. Matching resource keys alone do not justify substituting a different registered value or numeric ID.

The native direct form retains the sound identifier and fixed/variable range. Native packet construction retains source, entity attachment or coordinates, volume, pitch, and seed. Gameplay sounds and registries are not modified, and incoming network packets are not rewritten. Playback still needs the referenced sound resource; encoding a sound identifier does not supply an absent audio asset.

This fallback addresses a registry-context mismatch in synthetic sound encoding. It is not general recorder failure isolation, queue admission, transactional action framing, or recovery of unrecorded events. Those paths require their own failure, finalization, and recovery evidence.

Bridge admission is specific to each adapter. Stock keyframe history uses the separate switch below; custom tracks, seek/export, and whole-bridge migration retain their own qualification gates.

## Entity and timelapse history

`flashback.keyframe_history` is an independent client startup switch, enabled by default for Flashback 0.39.10 with NeoForge bridge 1.0.21 or 1.0.24. It delegates exactly the native entity-tracking and timelapse keyframe types to their registered concrete serializers when the bridge routes history through the base keyframe serializer. Their original values, serialized fields, interpolation, and history owner remain unchanged. Other concrete and custom keyframe types keep their existing serialization path.

Bridge 1.0.19 and 1.0.26 preserve these concrete codecs natively and select no adaptation hook. The requested switch remains saved; its effective state reports the installed bridge as the owner. Versions 1.0.21 and 1.0.24 still select the repair. Unknown successors do not inherit this retirement. Explicit false selects no history hook and imposes no provider-version constraint for this adaptation. Dedicated servers and installations missing either provider select no history target. The switch does not depend on synthetic-sound recording, experimental action staging, Iris, or Distant Horizons.

The scoped native checks cover the registered history codecs, native editor Undo/Redo, save, and a fresh-process read of an owned stock scene containing FOV, entity-tracking, and timelapse tracks. This does not qualify custom shader tracks, GUI authoring gestures, seek/export, playback, or recovery of arbitrary failed editor saves.

## Experimental action staging

`flashback.action_transactions` is a separate experimental client switch, off by default, for Flashback 0.39.10 and, when present, NeoForge bridge 1.0.19, 1.0.21, 1.0.24, or 1.0.26. It stages the native action header and payload together, then appends a completed action to the committed writer buffer. Failed or unfinished worker actions discard staging and restore the writer's action fields; snapshot state retains its native owner. Zero-payload actions use the same commit boundary. Raw modded-payload actions retain their existing producer, bytes, and ordering.

The same experimental switch bounds submission waits for the native queue to 100 ms, including admission-lock contention. It retains the native queue and capacity. A producer waits without holding the admission lock; the worker signals available capacity after taking a task. Closing admission and inserting a task share one lock, so a completed close rejects later submissions without discarding tasks already admitted. Interrupted submissions preserve the interruption flag. Full, busy, interrupted, closed, stopped, and failed refusals have distinct typed reasons; worker failures retain their cause and wake waiting producers.

### Finalization and worker retirement

Finalization closes admission and requests the native worker's drain-and-stop behavior. It waits up to five seconds for that worker's terminal boundary and actual thread exit. A timeout reports `DRAIN_PENDING`; the worker retains its admitted queue and output, and may still finish. Observing a stopped flag alone does not count as thread retirement. A later finalization observation can confirm completion. Interruption retains its signal, and a settled worker failure retains its cause. No worker is forcibly stopped, and a pending result never returns a successful output path.

### Failure publication

Runtime exceptions at the recorder's tick, registry update, or custom-task submission boundary retain one failure identity per recorder and request a bounded admission close and worker stop. Transport producers do not publish status, write diagnostic files, change the active recorder, or touch client notices. They schedule one client-owner callback; the client owner closes the failed recorder for writing and detaches it only if it still owns Flashback's active recorder slot. A client operation that observes the failure can handle it before the queued callback without repeating effects. Failure handling does not join the worker on the client thread; status retains a pending result until actual retirement is observed. Finishing a failed recorder throws its retained failure; the native finish and cancel controllers catch that exact failure before they can queue, export, delete, or announce successful completion. Unrelated export/controller exceptions retain their original path. Fatal VM errors are not swallowed by the recorder boundary. A custom-task or registry submission rejected with a typed closed/stopped result after the recorder has already closed for writing leaves normal completion unchanged. This includes a producer that passed the native readiness check just before finalization. Capacity, interruption, pending drain, and worker failures remain failures; an unexpectedly closed saver while its recorder is still open is not ignored.

### Status and retained data

Failure remains available in native chat and `/skyweave_recording_status`. A new diagnostic JSON file in the recording folder records the same status, original cause, output location and availability, actual worker retirement, and queued task count. It never replaces native metadata or calls a partial output a recovered replay. A diagnostic-write failure keeps the in-memory status and client log, with an explicit warning. If the worker remains pending, starting another recording is refused until actual retirement is observed. Worker retirement does not imply that queued tasks ran successfully. Failure status also freezes the observed native action or saver I/O channel, output name when available, worker thread, successfully committed worker tick markers, and the last client-observed queued tick count. Both counters use native 20 Hz replay ticks, not output-video frames. Client observations can lag and neither counter verifies persisted data, cache dependencies, packet semantics, or a playable duration. Unobserved values remain unavailable rather than becoming zero. `recoveryRangeStatus=REQUIRES_RANGE_VALIDATION` stays separate from the recovery operation's independently validated range; an unfinished tick and queued work may be unavailable. No exact lost-event count is inferred.

The native game-packet worker otherwise catches custom-payload encoding exceptions before it opens an action. With action staging enabled, the saver remembers that original exception on its worker and fails the task instead of accepting a silent packet omission. Failure reports identify the `native_packet` channel and payload identifier when available. Previously committed bytes remain available for independent range validation; there is no invented count of missing events. Existing NeoForge raw-payload capture and Sable ordering retain their owners. This does not make an unknown or uncaptured payload recoverable.

The current recording state uses one native recording notification, including failure, without removing unrelated notices. Updates use the native constructor's text sizing so a longer state or translation fits. Chat keeps the failure outcome newest and shows the full output location separately. File-system errors use their concise reason in feedback; the diagnostic report and original exception retain the full cause.

### Raw retention

Before publishing actual worker retirement after a failure, the worker retains a separate raw copy of its committed writer buffer. If a native chunk write already called `popBytes()`, its original returned bytes and corresponding native metadata remain distinct from the reset current buffer. The client owner separately retains the recorder's metadata snapshot. These copies use fresh filenames under the failed recording folder and do not replace native files. Current-buffer copying uses a 32 KiB scratch buffer; popped data retains the original native array without another full-size copy.

Structured status identifies each raw source, native writer state, intended byte count, complete-file result, metadata copy, and persistence error. `completeFile` means the entire source was copied, not that its framing, snapshot, caches, or tick range are valid. Producer metadata can be ahead of completed worker actions. All raw copies remain explicitly unverified. If a copy fails, its source reference remains retained in memory; this does not establish that the source is readable or persisted. Starting another recording is refused while unsaved data remains in memory so a later failure cannot replace that data. Keep the game open and inspect `/skyweave_recording_status` or `/skyweave_recording_recovery` in this state.

Raw retention does not recover a partial snapshot or establish a playable range. The separate recovery candidate described below validates persisted sources. The explicit commands cover saving retained memory, preparing a copy, and publishing an archive; broader producer, worker, I/O, cancellation, and source-loss cases remain required before general recording-safety acceptance. No memory or throughput improvement is claimed; staging adds a transient buffer and copy. The 100 ms admission and five-second finalization budgets are explicit experimental failure policies, not guarantees that arbitrary capture loads fit the existing queue or drain in time.

## Explicit recovery controls

`/skyweave_recording_recovery` and its `status` subcommand show the current session's latest failed recorder, stable failure ID, file-operation state, output paths, and command suggestions. Clicking an action fills the command rather than executing it. The separate `/skyweave_recording_status` command retains the recorder's original cause and status. These controls are selected only with the experimental action adapter; they do not introduce a cue or configuration writer.

Use the shown IDs with these commands:

```text
/skyweave_recording_recovery retry <failureId>
/skyweave_recording_recovery prepare <failureId>
/skyweave_recording_recovery archive <failureId>
/skyweave_recording_recovery cancel <jobId>
/skyweave_recording_recovery discard-memory <failureId>
```

### Save retained memory

`retry` attempts to save memory-held raw bytes and metadata into fresh files in the original recording folder. It never creates a missing recording folder or replaces native files or an earlier partial copy. If the output location is still unavailable, memory stays retained and the result remains incomplete. Restoring access and retrying can save the same source bytes without another full-size allocation. An unavailable or unreadable source cannot be reconstructed by retrying.

### Prepare a separate copy

`prepare` validates persisted sources and creates a new native-format directory under the game's `skyweave-recording-recovery` directory. It writes metadata only after validating the actual copied data, and retains a digest manifest for those files. This result is a prepared folder, not an exported or playback-verified replay. Original failure output remains untouched.

### Publish a recovery archive

`archive` saves the current failure's prepared copy in Flashback's actual replay folder, using a new `Recovered-<id>.zip` filename. It uses the existing native archive layout and preserves the replay UUID and validated tick range. It does not delete the prepared folder or failed source, and it never overwrites an existing destination. File manifests, action/cache requirements, native metadata, decompressed ZIP entry digests, sizes, and CRCs are checked before publication. Staging stays outside the replay list. Publication creates the final name exclusively, then checks that published archive before removing only its own staging link. Storage without the required exclusive publication support is refused, with prepared data and any staging file retained.

An uncertain publication result means an archive may already exist at the destination: inspect it before retrying. An error never deletes that destination. If only staging-link cleanup fails after verified publication, the archive is reported saved and the retained link is identified. Saving the archive does not establish playback verification for arbitrary packet/provider combinations. Open it through Flashback's replay list to review it; the command does not change the current world or replay automatically. The displayed complete-tick count and recovery details describe any excluded incomplete tail.

### Cancellation and exclusive work

Saving and preparation run on one background worker at a time. Starting another recording, launching another operation, or discarding memory is refused while that worker remains live. The operation has its own stable ID. `cancel` requests cancellation of that exact operation; a request is not actual worker retirement and does not roll back files. Partial destinations remain available for inspection. A completed operation can win a late cancellation race, so check its reported outcome before retrying. Machine status distinguishes running, cancellation requested, worker stopping, saved but unverified, incomplete, prepared but unverified, cancelled, failed, and unknown completion. An operation that fails to report a result never becomes a success merely because its worker stopped.

### Discard unsaved memory

`discard-memory` permanently releases only unsaved retained references for the exact confirmed failure ID, after native and recovery workers have retired. It never deletes native files, diagnostic files, prepared copies, or partial files. Unsaved bytes cannot subsequently be recovered by this session. A wrong or stale failure ID refuses the action. The recorder remains failed; explicit discard is not successful recovery. A new recording may start once no worker or unsaved-data barrier remains.

Terminal operation status is kept in memory and native chat, and the client attempts a fresh diagnostic JSON file beside the failed recording. Diagnostic-write failure leaves the result available through the status command and log, with an explicit warning. It does not change whether the actual file operation succeeded. These controls currently address the session's latest failure; they do not scan old folders or claim that newly supported capture can recover previously unrecorded state.

## Recovery candidate boundary

`RecordingRecoveryCandidate.prepare` is an internal operation over a retired failed recorder's retained files. It prepares a new native-format directory; it neither edits the failed source nor exports it. It requires the original replay identity, an available native action registry, a complete initial snapshot, contiguous chunks, complete next-tick boundaries, and every referenced chunk-cache entry. Producer metadata counters do not establish the recovered duration. The candidate derives chunk durations and total ticks from the validated bytes, preserving the native replay UUID and other metadata.

Validation can trim an unfinished trailing tick or stop before an unavailable later chunk. It refuses an incomplete initial snapshot, unknown actions, missing snapshot cache data, and a range with no complete tick. Cache files retain their native indices, copying only the complete prefix needed by retained actions. References in a discarded trailing tick cannot widen that cache prefix. Framing and cache-entry checks do not decode every packet or prove native playback semantics.

The destination must be new and separate from the source. Streaming copies verify their prefix digests, then revalidate the copied framing, tick ranges, snapshots, and cache requirements before writing metadata last. This catches source changes between parsing and hashing, as well as changes during copying. Cancellation or inconsistent bytes refuse success; a failed copy retains its partial destination and names that directory for inspection before retry. No rollback or successful replay is inferred from a partial result. Native playback remains explicitly unverified in the structural result.

Flashback's original exporter deletes its input directory after successful export and can overwrite its destination. It is not used by the recovery archive command. Any other caller must pass only a separate disposable candidate and a new owned destination, then check the actual archive and native playback. Never pass the original failed recording folder or sole prepared copy to that exporter.

## Qualification surfaces

`RecordingSoundsTest` exercises Minecraft's actual holder and positional/entity packet codecs, including a foreign value that the recording registry cannot encode, valid references, a foreign holder whose value is encodable, inline sounds, and a missing registry. It checks parameters, range, source, attachment/coordinates, seed, and optional-provider/side/opt-out selection. A codec test alone does not prove native mixin application or saved recording output.

`tools/rendering_probe.py --scene recording-sounds` uses the existing owned rendering-stage contract. It creates a disposable flat world, starts the native recorder, writes reference/foreign/inline sounds through both recorder methods, finishes the worker, and decodes the actual saved chunk through the native packet codec. It checks six distinct events and original parameters. The fixture disables shaders locally and leaves personal instances untouched. This witness does not claim speaker output, audio-device behavior, playback/seek parity, or injected recorder-failure recovery.

`--recording-sounds-control` explicitly disables this adapter in the disposable fixture and expects the original holder-encoding failure. The witness detaches only its own recorder before flushing, catches the expected error, and observes the native worker stopping. This isolates the negative case from the running game; it is not a production recovery mechanism or a successful recording. An unexpected error or a missing expected failure fails the witness. The fixture retains its output rather than invoking Flashback's cancellation path, which deletes the recording folder.

`--early-window-off` disables NeoForge's native loading window only in the disposable fixture. It retains actual game rendering. Record its use separately from default-startup qualification.

`RecordingActionBufferTest` exercises partial native sound-packet dispatch/encoding, successful append and variable range, a full destination, conflicting destination writes, staging release, and optional startup selection. Its bounded dispatch codec registers only the tested sound packet; it does not bootstrap the complete game protocol.

### Extended failure studies

[Recorder fixture reference](testing/replay-recording.md) owns the separately maintained replay-worktree study options. Those flags are not options of this checkout's runner. Reproduction needs that owner's matching source, product, observer, and providers. The production contracts above do not establish general recording safety, arbitrary payload recovery, or audio-device acceptance.

<a id="recorder-studies-in-the-replay-development-worktree"></a>
