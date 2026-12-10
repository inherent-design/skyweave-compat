# Recorder failure and recovery fixtures

[Testing overview](../testing.md) · [Runtime contract](../replay-recording.md)

The extended options below belong to the separately maintained replay development checkout on `dev/shader-vfx`. They are **not** accepted by this main checkout's `tools/rendering_probe.py`. Use the owner's matching immutable runner, probe, product, providers, and handoff. These are argument fragments and expected observations, not a claim that every case ran against the latest main artifact. The main runner's `recording-sounds` scene remains available independently.

## Common boundaries

Use only a marked disposable recording and owned output. Normal sound controls decode six events before fault injection. Preserve the actual original/corrected runtime pair; a study name does not switch production behavior by itself. Do not pass a failed source or sole prepared copy to Flashback's destructive native exporter. A successful process exit, worker flag, or prepared folder alone establishes neither playable output nor actual thread retirement.

Fault barriers control scheduling or introduce one named failure. They must not invent source bytes, reset native counters, cancel shared futures, replace a packet or registry, or weaken custody checks. Keep original partial observations, crash traces, files, and earlier capture frames attributable.

## Action, queue, and failure controls

| Argument fragment                                               | Stimulus and required observations                                                                                                                                                                                                                                                                                 |
| --------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `--recording-action-study original\|staged`                     | Detach only the second recorder, inject an unfinished worker action, and observe committed prefix, action/snapshot fields, and staging references. Original retains a partial action; staged retains the previous prefix and releases staging.                                                                     |
| `--recording-queue-study original\|bounded`                     | Hold the actual worker and fill its 1,024-slot queue. Test blocked submission, interruption during wait, and interruption at entry. Original accepts after release; bounded reports full/interrupted refusal and retains interruption. Settle producers, drain, and observe actual retirement.                     |
| `--recording-queue-study drain-original\|drain-bounded`         | Hold that full queue during native finalization. Original remains blocked beyond six seconds; bounded returns pending after five without discarding tasks. Release the barrier and require all 1,024 tasks exactly once, then thread exit.                                                                         |
| `--recording-failure-study attached-original\|contained`        | Inject a worker exception while the recorder is attached. Original must reproduce its client crash; contained retains gameplay, cause, status, and output. Fixture reattachment tests that native finish/cancel neither save nor delete the failed output.                                                         |
| `--recording-failure-study io-contained`                        | Establish a durable pause/resume checkpoint, then obstruct the next chunk filename with an owned directory. Finish contains the real write error, adds no pending save, and preserves previous metadata/chunk bytes.                                                                                               |
| `--recording-failure-study async-original\|async-contained`     | Submit on an owned producer after worker failure. Observe each publication's actual thread. Corrected handling publishes once on the client owner and preserves finish/cancel behavior; it is not a Sable UDP test.                                                                                                |
| `--recording-failure-study pending-original\|pending-contained` | Hold the worker, fill its remaining queue, then submit once more. Corrected failure returns without joining, reports pending retirement, and refuses a new recorder. After release, admitted tasks drain once; stale calls cannot affect the replacement. Original retains its earlier finalization-wait behavior. |
| `--recording-feedback`                                          | Check exactly one native notification, failed-state title, and text width. Inspect a rendered frame separately from logical status.                                                                                                                                                                                |

## Retention, recovery, and new-process readback

`--recording-retention` requires a contained-failure case. Check raw source identity, committed prefix, metadata, and the distinction between a popped chunk and the reset writer. This does not establish a recovered range.

`--recording-recovery` also requires retention. Prepare a separate copy, export only that disposable copy, and open the archive through the actual replay server. Forward, backward, and repeated forward seeks must preserve processed tick, actor identity, finite position, and registry/player readiness. Failed-source files remain byte-identical. `async-contained` covers a current buffer before a durable chunk; `io-contained` covers a durable prefix and popped chunk. Neither establishes fresh-JVM reopening by itself.

`--recording-memory-study retry|discard` requires `--recording-failure-study async-contained` without the separate retention/recovery/feedback flags. Withdraw only the marked recording folder while preserving every original file, then trigger an attached failure:

- **Retry:** refuse the missing folder and stale IDs; restore the folder; hold the retained reader, cancel, and observe retirement plus the 32 KiB partial file. A later retry saves the exact native bytes to a new file, prepares a copy, and publishes through the real commands. Native replay readback follows; failed and prepared inputs remain exact.
- **Discard:** preparation refuses missing persisted metadata, wrong confirmation refuses, and explicit discard releases only the confirmed unsaved references. Original file hashes remain unchanged; a replacement may start and normal cancellation removes only that replacement.

For independent readback, use `--recording-replay-input /owned/source/archive.zip --recording-replay-report /owned/source/recording-sounds-results.json`. Require the completed source report, matching hashes/range/actor, owned-fixture marker, and actual source-client absence. Only the archive and expected-input manifest enter the fresh JVM; no world or editor state is imported. Action staging is explicitly off. Native seeks preserve actor ID/UUID, duration, registry readiness, and archive digest. This qualifies the selected archive/cohort, not every action or speaker output.

`--recording-diagnostics` requires retention plus a contained worker, asynchronous producer, or chunk-I/O failure. Compare channel/action/output identity, worker/client observations, and the explicit 20 Hz clock with independently validated complete ticks and caches. Equality in a controlled intact-cache case does not validate the original failure or predict equality after missing data.

## Natural and controlled sound sources

`--recording-heartbeat` uses its own `recording-sounds` scene and an explicitly owned stage with Subtle Effects 1.15.3, Fzzy Config 0.7.7+fix1+1.21+neoforge, Kotlin for Forge 5.13.0, and the admitted Flashback cohort. Enable action staging only there. Arrange the fresh integrated player in survival at low health with natural regeneration off; keep the native heartbeat configuration and timer.

Read-only witnesses join the automatic producer, recorder input, and decoded packet by tick, entity/source, gain, pitch, range, and seed. Separate calls through Subtle Effects' positional helper and two private-registry references with a different fixed range test inline fallback. They are controlled codec inputs, not natural heartbeat emissions. Preserve six vanilla reference/direct controls, native 1/8-block positional precision, and the 20 Hz recording clock. This is capture/codec evidence, not audible output, seek, or export acceptance.

## Persistence and unsupported payloads

`--recording-persistence-study all|metadata-move|metadata-write|unfinished|cache-append` uses its own scene after a durable pause/resume checkpoint.

| Case             | Required failure and retained result                                                                                                                                                                                                     |
| ---------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `metadata-move`  | An owned directory obstructs the actual rotation destination; preserve the durable checkpoint and original cause.                                                                                                                        |
| `metadata-write` | Native rotation succeeds first, then publication is obstructed; check old metadata at its rotated path.                                                                                                                                  |
| `unfinished`     | A real worker task returns with an open action; reject it without committing the partial payload.                                                                                                                                        |
| `cache-append`   | Pass a real loaded-chunk packet through the native codec. At append, write 32 bytes then throw `IOException`. Preserve previous cache bytes, exclude the incomplete entry and dependent action tail, and retain the cache channel/cause. |

Every case requires actual worker retirement, original durable chunks, an independently validated complete range, and failed finish/cancel preservation without a successful pending save. Only `cache-append` also exports a disposable prepared copy and exercises native forward/backward/repeated seek and actor identity. Other cases establish structural recovery only. The partial append is a controlled write stimulus, not a disk-pressure or operating-system failure test.

The same study's `payload-original|payload-contained` pair uses one real custom-payload packet and controlled encoder against frozen runtimes. The encoder throws after partial scratch output but before action framing. Original continues and finishes without a recorder failure; contained retains the exception, packet/channel, stopped worker, preserved files, refused successful finish/cancel, and validated prefix. `payload-off` uses corrected bytes with action staging false and requires original behavior with no failure/saver hooks. Six ordinary sound events still decode first. This does not claim that an installed mod naturally emits the failing packet or establish arbitrary payload ordering, audio, or provider semantics.
