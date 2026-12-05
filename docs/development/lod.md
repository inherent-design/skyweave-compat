# Distant Horizons integration

Compat uses DH's terrain generation, storage, and rendering; it does not provide a terrain predictor. `FeatureSelection` owns the DH stable `[3.4.0,3.5.0)` admission contracts, and `build.gradle` owns the digested compile input. [Dependency admission](dependencies.md) explains why an arbitrary DH update is not automatically accepted.

## Updating Distant Horizons

The exact build input is 3.4.0; runtime admission attempts stable releases from 3.4.0 below 3.5.0. Older releases and private or prerelease spellings are refused only when an affected adapter is enabled. Disable the named adapter to remove its optional constraint. Admission does not certify every future release or shader combination.

DH may regenerate older LOD rows on first use. This update does not preserve a downgrade-compatible LOD cache or run external generation. Native settings schema changes can reset DH's configuration; the pack owns regenerating current settings and applying its intended defaults. Update client and server together. No mixed-protocol guarantee is provided.

Retain the network, executor, cache identity, initialization, wrapper handoff, and completion repairs: their upstream invariants still require them. Upload ownership now includes the third, without-SSAO stream. Coverage belongs to the exact source, upload, level, and renderer definition. The update-worker repair covers nonempty debounce or unavailable-executor passes; DH's own empty-queue wait remains intact.

`ssrd.distant_horizons_projection` is an independent, default-on client adapter for SSRD 1.8.8. It bridges SSRD's skipped projection hook to DH's renderer-definition argument, preserving the level camera and matching that definition's depth convention. Disabling it restores native DH projection. It does not replace SSRD's shaders or widen SSRD admission. The separate DH Polygon Fix targets the previous DH family and should be removed from the updated pack; it is not bundled here.

`distant_horizons.generic_rendering` preserves DH's native macOS restriction on generic effects. DH's initializer disables unsupported clouds/beacons without creating their shaders; this adapter also skips that unsupported pass's setup and cleanup, preventing its null shader from disabling all terrain rendering. Other platforms retain the native path. It does not implement the missing generic effects.

## Activation and evidence

| Switch                                | Default | Physical scope and purpose                          |
| ------------------------------------- | ------- | --------------------------------------------------- |
| `distant_horizons.client_handoff`     | On      | Client wrapper publication and retirement           |
| `distant_horizons.shutdown`           | On      | Yielding during Sky Archipelago server shutdown     |
| `distant_horizons.world_cache`        | On      | Saved-world UUID cache identity                     |
| `distant_horizons.client_completion`  | On      | Client render-queue dependencies during close       |
| `distant_horizons.update_queue`       | On      | Native update-worker retry progress                 |
| `distant_horizons.network_requests`   | On      | Client request admission during close               |
| `distant_horizons.executor_lifecycle` | On      | Executor subscription and picker retirement         |
| `distant_horizons.render_resources`   | On      | Client buffer-loan cleanup                          |
| `distant_horizons.generic_rendering`  | On      | Client unsupported generic-effect setup/cleanup     |
| `distant_horizons.initialization`     | Off     | Engineering rollback for failed client construction |
| `flashback.distant_horizons_levels`   | Off     | Flashback replacement-level lifecycle bridge        |

Each switch remains independently configurable. Disabled or absent providers must not load foreign classes; no client hook may resolve on a dedicated server. [Operator configuration](../configuration/integrations.md#distant-horizons) owns usage, and [DH fixtures](testing/distant-horizons.md) own test invocations.

The historical DH 3.3.3 control for the five completion, queue, request, executor, and buffer repairs covered: two world epochs, saved reopening, 32 far-data columns covering 12,288 cells, resource reload, and 622 fresh uploads. All 11,880 observed CPU loans and 1,932 VBO generations retired. Minimum, absent, unsupported, explicit-disable, and dedicated admission controls passed separately. These functional results do not establish sustained whole-pack performance or clear every earlier failure. Historical candidates used different defaults; their results must retain those inputs.

## Lifecycle ownership

DH's `ClientLevelWrapper_neoforge.getWrapper` publishes a server-keyed wrapper after retiring its predecessor. Concurrent readers can claim the same predecessor, and delayed unconditional removal can erase a replacement. `ClientWrapperHandoffMixin` publishes the replacement under the cache lock before cleanup. `WrapperCache` removes entries only while the retiring wrapper owns them. Cleanup runs outside the cache lock, and delayed upstream publication cannot overwrite a newer owner. This hook loads only on physical clients.

`ChunkUnloadBudgetMixin` limits each shutdown unload pass to 1,024 queue polls in Sky Archipelago dimensions when DH is installed. An unfinished generation reference can requeue an unload callback. Draining indefinitely prevents queued server cleanup from releasing that reference. Yielding preserves queued work and lets Minecraft service the executor between passes. Running servers and foreign generators retain native behavior. Previous integrated-client investigation observed this livelock; verification of the extracted fix is tracked in [verification](verification.md).

## Cache identity

`WorldIdentity` persists one UUID per saved world. `WorldLevelKeyMixin` uses that UUID and a hash of the dimension ID in DH's normal server-key handshake. Creation is enabled by default through `distant_horizons.world_cache`; an explicit false setting selects no cache hooks, including for a save with an existing marker. Re-enabling reuses its marker. Server-side database paths do not change. See [operator configuration](../configuration/integrations.md#distant-horizons) before enabling it on an existing installation.

`LegacyCacheMixin` prevents DH's pre-2.3 dimension-only cache import only for the complete Skyweave: Compatibility Patches UUID key format. It leaves the old directory untouched. Ordinary and merely similar keys retain native migration. This avoids attributing an unidentified old save to a new UUID cache; it is not a general cache migration tool.

## Failed client construction

An original constructor control forced `SQLITE_CANTOPEN`. Native network handlers rose from nine to ten, a failed repository remained registered, and the wrapper retained a partial level. This reproduced one publication failure, not the reported Windows path limit or every subsequent data error.

The engineering `distant_horizons.initialization` selection remains **off by default** pending affected full-cohort and admission qualification. `InitializationRollback` tracks resources acquired during the native constructor. Failure withdraws owned entry points before releasing native modules and storage; successful initialization retains them. Nested repository setup closes a repository that fails before returning, and successful repositories remain covered if a later provider/level stage fails. Cleanup preserves the original throwable and attributes cleanup failures to it. The native wrapper uses an identity compare-and-set, so rollback cannot erase a replacement binding. Level cleanup and retry admission require that atomic handoff. Unknown wrappers retain their native level lifecycle without an added binding getter; failed-repository cleanup remains independent.

Client retry admission belongs to the wrapper rather than a global cache. A failed constructor delays further attempts for one second, with no sleeping caller or terminal deadline. The first failure keeps native logging and chat behavior; skipped immediate retries do not repeat the failing I/O. Normal key discovery and successful creation retain the native path.

Controlled SQL and renderer failures, replacement-binding cases, and a production-loopback obstruction/recovery journey exercised rollback, retry, useful terrain, reload, reconnect, and observed resource retirement. The initialization hook remains default off. Construction-time callback barriers, arbitrary failures, custom subclasses, Windows paths, whole-world collection, and sustained cost remain outside those controls. Disconnect buffer errors were also retained separately; successful initialization rollback did not qualify all shutdown behavior.

## Luminous columns and fluid colors

DH 3.3.3's `FullDataToRenderDataTransformer.setRenderColumnView` transfers an ignored noncolliding block's color and material to the segment below when `tintWithAvoidedBlocks=true`. With glow lichen, one thin surface block can therefore make a tall stone segment emissive. The same path can replace lava's or water's color and material. Complementary/Euphoria's `DH_BLOCK_ILLUMINATED` branch makes the resulting gray-green segment particularly bright.

The physical-client probe reproduced this through DH's actual conversion code: lichen above a 40-block segment changed stone, lava and water to material 15 and color `ff72847a`. Without lichen, lava was material 6 / `ffd96f21` and water material 12 / `bf2b529f`. A rendered stone/lichen fixture produced a white stripe at night. Native source and flowing lava states retained the correct orange particle color; this was not a general failure to recognize flowing lava.

The smallest verified remedy is to append `minecraft:glow_lichen` to `client.advanced.graphics.culling.ignoredRenderBlockCsv` in DH's configuration. Preserve the other entries. This excludes lichen from distant representations; native lichen, fluid rendering and ordinary foliage tinting remain unchanged. Reopening the same fixture and LOD database removed the stripe and preserved all three substrates' original materials and colors. No cache deletion or new fluid Mixin is needed. Skyweave: Compatibility Patches does not rewrite an operator's DH configuration; the modpack owns its chosen default.

| Lichen included in LOD tinting                                           | Lichen excluded; same saved fixture                                   |
| ------------------------------------------------------------------------ | --------------------------------------------------------------------- |
| ![An emissive stripe covers the left stone column](dh-lichen-before.png) | ![Both stone columns retain their dark material](dh-lichen-after.png) |

The left stone column has one side-supported lichen block above it; the right column is the bare control. Lava and water columns remain in the same scene.

Live inspection also identified native glow lichen at the reported island, but did not prove that every historical pale-fluid observation has this cause. Modded fluids and other shaders remain untested. If the symptom persists with this exclusion, capture the exact affected column before approaching it: normal fluid ticks and newly captured chunks can change the evidence.

### Reproduce the conversion boundary

The retained conversion control used 3.3.3, Minecraft 1.21.1 and NeoForge 21.1.264 as the tested versions. Use a side-supported glow-lichen block directly above a tall stone segment and a matching bare control; inspect it beyond native render distance with `NON_COLLIDING` and `tintWithAvoidedBlocks=true`. The same conversion input over lava/water demonstrates incorrect fluid material assignment. The report should distinguish intended foliage tint approximation from carrying an emissive material through an entire segment or replacing a liquid material. The per-block exclusion is a workaround, not an upstream algorithm correction. No upstream report was submitted by this work.

## Client completion wait

DH's executor wait is already completion-aware. The repaired dependency is that render-loader workers and wire callbacks can wait for render-thread upload work while that same owner is closing the world. Do not replace the native close order or shorten its five-second diagnostic timeout.

`distant_horizons.client_completion` selects `ClientCompletionWaitMixin` and `ClientWorldCompletionMixin` on the physical client for the admitted DH family. `CompletionAwait` retains the native executor, total wait budget and interruption outcome, checks termination before servicing, and delegates the remaining wait when owner/context admission is lost. It uses `RenderThreadTaskHandler.isCurrentThread` plus the actual Minecraft render thread and main GLFW context; no copied task queue or private owner accessor is needed. Native callbacks retain their own exception and resource handling. An individual native callback may itself exceed its ordinary budget; the wrapper does not preempt useful GL work or promise a hard bound on arbitrary callback execution.

`ClientWorldCompletionMixin` also wraps the original level-close `CompletableFuture.join` with the same captured render owner. It services only the existing DH render queue while that original future is pending. Terminal futures are delegated without service; wrong or lost owners and interruption retain the native uninterruptible join and its result, exception, or cancellation. The original network timeout, future owners, and native level/pool order remain unchanged.

World/session/renderer retirement must invalidate publication without pretending native work stopped. Delayed wrapper removal remains owner-checked by the existing handoff adapter; late uploads cannot attach to a new section with reused coordinates or GL identifiers. Release only owned handles. Recheck `DhClientLevel`, client-side/render-source close, `LodRenderSection` upload futures, `LodBufferContainer` scheduling, `RenderThreadTaskHandler`, and executor await/interrupt semantics when dependencies change. Retire this wrapper only when the released native owner resolves the same dependency and passes useful-data/resource controls.

Matched TCP controls retained useful terrain and reconnect while separating request admission from render completion. Request admission alone left the close warning. Servicing the original DH render queue during the level join settled the observed callbacks. Selected Complementary/Euphoria and BSL, resize, idle-queue, Nether-return, and child-upload-fault controls added lifecycle evidence. They do not establish every shader, arbitrary-failure recovery, or a numerical latency improvement.

## Update queue progress

`distant_horizons.update_queue` selects the admitted native chunk-update manager on either physical side. After a non-progressing pass with queued updates, only that manager's own worker waits, for at most 50 ms or the remaining native debounce interval. A successful dispatch keeps native progress immediate. External enqueue, center updates, clear, and close wake the worker; its own center update does not fabricate new work. Keep native queue/debounce identity, priorities, source ownership, and executor behavior. No caller sleep, new content cutoff, or copied task queue is introduced.

## Network request lifecycle

`NetworkRequestLifecycleMixin` serializes submission and close publication with the native tick monitor. Before closing it delegates the original request unchanged. After closing it returns a new, already-cancelled result for that refused submission, without cancelling existing shared data futures or creating a placeholder terrain result. Repeated close requests reuse the native queue's existing close future, including its failure or cancellation. The original close body, cancellation policy, semaphore accounting, and five-second diagnostic remain unchanged.

Native submission after close originally admitted thousands of new pending results even though tick refused to dispatch them. Matched controls show the guard prevents entry into that original body after close while preserving data and reconnect. This guard does not itself settle callbacks queued behind render completion; keep the two selections independent.

## Executor retirement

`distant_horizons.executor_lifecycle` is an independently configurable, default-on adaptation for the admitted DH family on either physical side. The native task picker and its six executors are shared facilities, not individual world identities. Native world unloading shuts those executors down, but their thread-count listeners remain registered. An actual dedicated-server stop then runs a native preset update that recreates all six inner pools through those listeners, after the native shutdown has returned.

The adapter serializes submission, native configuration callbacks, and the transition into shutdown for each executor. Retirement is permanent for that executor. It detaches only that executor's native configuration listener and ignores a callback captured before retirement. The native pool shutdown, running work, termination wait, priorities, and returned pending-task list remain with DH. Listener removal happens after releasing the executor monitor because native configuration dispatch takes the listener-list monitor first. After the native parent's immediate shutdown has returned, the same adaptation cancels only that picker's pending retry and clears its abandoned private queues under the native picker lock. Dispatch checks retirement while holding that lock, including callers already waiting at close. Native termination waits run without the picker lock. The process-wide scheduler remains active, running work retains native completion, and no shared future is cancelled.

Matched native server controls retained the decoded 256-column image: the original recreated six pools and retained six subscriptions after shutdown; the repaired path left six terminated pools with no subscriptions or pending work. Paused-picker, concurrent reconfiguration, running-result, interruption, and separate-scheduler controls exercised ownership without canceling shared work. Client reconnect/reload controls additionally observed returned loans and VBO deletion. These results do not prove total heap reclamation or collection of the final world.

## Rendering buffer loans

`distant_horizons.render_resources` is a separate, default-on client adaptation for the admitted DH family. It scopes the native worker's vertex/index checkouts and retains native upload futures, pool operations and error handling. Cleanup returns missing loans only before submission or after the private native upload result establishes completed usage. Pending work retains its bytes; cancellation or unknown partial submission alone cannot authorize recycling. The wrapper does not cancel shared futures, pump tasks or change the original wait.

Native index-return callbacks retain their original loan generation. If worker cleanup already returned that object and another worker reused it, the old callback cannot return the new loan. Identity comparison and a return-once gate preserve normal returns and concurrent cleanup; a failed pool publication is not blindly retried. The helper's unit controls and actual transformed native methods pass. Its bounded native fault, opt-out, normal, and current-cohort lifecycle controls retain the scopes above. Requalify affected consumers after dependency or lifetime changes; these checks do not establish total-memory or sustained-performance acceptance.

Matched post-upload and child-upload faults reproduced missing vertex/index returns with the repair disabled and completed returns with it enabled. Pending usage cannot be recycled merely because cancellation was requested or a worker returned. Count observed generations and actual native deletion separately from physical memory or total GPU allocations.

## Validate data and lifecycle separately

Qualification needs real nonempty terrain/LOD data, queued uploads, integrated stop, TCP disconnect, same-process reconnect, resource reload, and supported shaders off/on. Preserve decoded useful data and source identities across a second-JVM reopen; database integrity/count alone is insufficient. Track actual workers, callbacks, checked-out/returned buffers, GL state/errors, old-world references, and normal process completion. Retain the exact deadline in every control. Three matched interleaved nonempty-data comparisons are required before a latency claim; record useful output and tail stalls as well as named await duration.

A retained native-store control covers the entire loaded flat spawn chunk: 256 columns, 98,304 occupancy cells and 1,024 solid cells. Original and repaired output and independent native closed-store decoding retain the same compressed image. DH's original `FullDataSourceV2.updateFromDataSource` invokes `FullDataOcclusionCuller` under `VISUALLY_EQUAL`; the native image differs from 450 physically buried material cells. Each difference is independently enclosed by six loaded opaque neighbors. Occupancy and exposed materials must remain exact, and the observer must not load a neighbor to justify a difference. Treating compressed LOD data as a physical block inventory would be an invalid oracle.

Client observers must use retained native level identity. In this pinned DH version, `DhClientServerLevel.getClientLevelWrapper()` returns the process-global current client wrapper even for another dimension. Compare the retained server-level object with the current integrated server's actual dimension owner; for remote clients, compare the actual client-level object. Wrapper presence alone does not establish the source or session.

Use the actual chunk cache to establish that a far-data column is not delivered; this version's `ClientLevel.hasChunk` is always true. Bind independent closed-store decoding to its donor world and seed, and never register that copy as a live provider where regeneration can replace the evidence. A reload with no fresh draw demand may produce no new uploads; use the public draw-cache rebuild in the fixture, not terrain deletion or an observer-owned task pump.

### Retained failures and limits

| Observation                                                                      | What it establishes                                                                                                                                                          |
| -------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Queue-enabled and separate queue-disabled cold runs timed out                    | Useful uploads alone did not establish an accepted far-data result. Later unchanged-product controls passed; the earlier timeouts remain unexplained.                        |
| Native C2 SIGBUS and Metal command-buffer aborts                                 | Both fatal reports remain unresolved. Passing isolated or full-cohort journeys neither assign their cause nor erase them.                                                    |
| Full-pack disconnect entered a Backpack key callback, then Create cleanup failed | Moving the fixture's disconnect after its observation callback produced a pass on unchanged bytes. That pass does not repair the separate unloaded-configuration input path. |
| All-five-disabled stop retained six configuration listeners                      | The fixture deliberately stopped at its unchanged retirement guard; controlled termination is not normal-exit acceptance.                                                    |
| Nonempty unthrottled queue OFF/ON controls passed                                | Useful output, reopening, reload, and observed resources survived. Different work counts do not establish speedup or whole-field byte parity.                                |

Follow the [timing protocol](testing/timing.md#client-timing-and-interference). Background throttling, native frame progress, focus, and actual queue service are separate observations. Three matched interleaved nonempty-data comparisons are required before a latency claim; record useful output and tail stalls as well as the named wait. Lower worker CPU or an earlier title screen does not prove preserved output.

## Dependency updates

| Boundary                 | Recheck when updating                                                                        | Required evidence                                                                                     |
| ------------------------ | -------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| Client wrapper ownership | DH `getWrapper`, `onUnload`, keyed branch and weak-reference map                             | Concurrent ownership tests, actual connection/reconnect and shutdown                                  |
| Shutdown unloading       | Minecraft `ChunkMap.processUnloads`/`scheduleUnload`; DH generation cleanup                  | Isolated shutdown with generation active, retained queued work                                        |
| Cache identity           | DH server wrapper key creation and level-key handshake                                       | Explicit-disable preservation, UUID identity across reopen and dimensions                             |
| Legacy import            | DH `DhClientLevel` constructor's legacy-folder check                                         | Actual client constructor with ordinary and Skyweave: Compatibility Patches keys; no user cache edits |
| Fluid colors             | DH block/material wrappers, client color cache and render-data conversion; installed shaders | Known source/flow states, native/LOD views and shader controls                                        |

Keep optional adapters selected through loader metadata before resolving DH classes. Do not load client hooks on a dedicated server. Preserve independent terrain, BlueMap and physics behavior when changing this integration. The incorporated [rendering adapters](rendering.md) and pack-owned resource patches retain separate activation and verification boundaries.

<a id="candidate-implementation"></a>
<a id="upstream-report-candidate"></a>
