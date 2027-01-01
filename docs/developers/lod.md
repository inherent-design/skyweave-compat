# Distant Horizons integration

Compat uses DH's terrain generation, storage, and rendering; it does not provide a terrain predictor. `FeatureSelection` owns the DH stable `[3.4.0,3.5.0]` admission contracts, and `build.gradle` owns the digested compile input. [Dependency admission](dependencies.md) explains why an arbitrary DH update is not automatically accepted.

## Cropped neighboring render sources

DH 3.4.1 converts neighboring borders into compact 64×1 or 1×64 render sources. Coverage observes only the native `[minX,maxX) × [minZ,maxZ)` window and indexes its void storage as `(x-minX)*(maxZ-minZ)+(z-minZ)`. The logical coverage grid remains 64×64; columns outside the supplied window remain unknown. A border cannot certify a complete cell as empty. Do not query neighboring terrain to fill those gaps.

The return observer captures the shared conversion arguments independently of the added direction parameter. Metadata selects the cropped-field accessor only for DH 3.4.1 and later admitted stable versions; 3.4.0 retains its full-section storage path. Native renderer-definition, source, level, buffer, and lifetime identities remain authoritative. Requalify both storage layouts when changing this seam. No world identity, saved DTO format, or settings reset is introduced by this port.

## Updating Distant Horizons

Build against 3.5.0. The pack pins this release. Standalone Compat also admits stable 3.4 releases. Require exactly one successful dispatch site in the queue worker. DH 3.5.0 invokes PriorityTaskPicker.Executor directly and the 3.4 branch invokes AbstractExecutorService. A rejected submission must leave the worker eligible for backoff. Older releases and private or prerelease spellings are refused only when an affected adapter is enabled. Disable the named adapter to remove its optional constraint. Admission does not certify every future release or shader combination.

DH may regenerate older LOD rows on first use. This update does not preserve a downgrade-compatible LOD cache or run external generation. Native settings schema changes can reset DH's configuration; the pack owns regenerating current settings and applying its intended defaults. Update client and server together. No mixed-protocol guarantee is provided.

Retain the network, executor, cache identity, initialization, wrapper handoff, and completion repairs: their upstream invariants still require them. Upload ownership now includes the third, without-SSAO stream. Coverage belongs to the exact source, upload, level, and renderer definition. The update-worker repair covers nonempty debounce or unavailable-executor passes; DH's own empty-queue wait remains intact.

`ssrd.distant_horizons_projection` is an independent, default-on client adapter for SSRD 1.8.8. It bridges SSRD's skipped projection hook to DH's renderer-definition argument, preserving the level camera and matching that definition's depth convention. Disabling it restores native DH projection. It does not replace SSRD's shaders or widen SSRD admission. The separate DH Polygon Fix targets the previous DH family and should be removed from the updated pack; it is not bundled here.

`distant_horizons.generic_rendering` preserves DH's native macOS restriction on generic effects. DH's initializer disables unsupported clouds/beacons without creating their shaders; this adapter also skips that unsupported pass's setup and cleanup, preventing its null shader from disabling all terrain rendering. Other platforms retain the native path. It does not implement the missing generic effects.

On the GLA 1.3.0 driver, this switch also selects the existing standard-derivative branch in DH 3.4.1’s GLSL 330 ambient occlusion shader. The compiler rejects the advertised fine derivatives. The guard uses the active GL version at compilation. Other drivers and unrelated shaders keep their original source. Remove this workaround when the admitted compiler supports the fine path.

## Fog with Iris

Iris 1.8.14-beta.1+mc1.21.1 writes the DH fog draw mode on each render callback, including when shaders are off. With DH 3.4.1 and 3.5.0, `IrisFogMixin` keeps Iris’s request to disable fog while a shader handles it. On return to normal rendering, the adapter releases only its own override. DH then uses the player’s saved preference. Neither transition edits the saved setting.

The switch requires the pinned Iris build and an admitted DH client. On an update, check the single draw-mode write in `LodRendererEvents$2.beforeRender` and DH’s API caller tracking. Test both saved preferences across shader activation and deactivation, and check that another caller’s override survives.

### Between islands

With Skyweave and DH 3.5.0, `distant_horizons.generic_rendering` can adapt the stock DH fog program. Skyweave samples the air at the camera using loaded terrain. The stock pass uses those coefficients to change contrast with elevation. Below an island, positive density can also add up to 0.17 opacity before the far fog begins. It fades in over 192 blocks, starting at 1.55 times the game render distance or 96 blocks, whichever is greater.

Test the same view with DH fog off, on, and under a shader. This contribution needs an active DH fog pass, its matching uniforms, and a nonzero fog range. An exponential setting with zero density must receive no added haze. No camera observation gives a neutral response. Shader packs use the pack’s own atmosphere recipe. Check edited settings, identity on resource reload, and both directions of a shader switch before attributing a visual change to this pass.

## Activation and evidence

| Switch                                     | Default | Physical scope and purpose                          |
| ------------------------------------------ | ------- | --------------------------------------------------- |
| `distant_horizons.client_handoff`          | On      | Client wrapper publication and retirement           |
| `distant_horizons.shutdown`                | On      | Yielding during island server shutdown              |
| `distant_horizons.world_cache`             | On      | Saved-world UUID cache identity                     |
| `distant_horizons.client_completion`       | On      | Client render-queue dependencies during close       |
| `distant_horizons.parent_material_updates` | On      | Mapped material comparisons on both sides           |
| `distant_horizons.sqlite_long_paths`       | Off     | Long Windows paths for ordinary SQLite files        |
| `distant_horizons.update_queue`            | On      | Native update-worker retry progress                 |
| `distant_horizons.network_requests`        | On      | Client request admission during close               |
| `distant_horizons.executor_lifecycle`      | On      | Executor subscription and picker retirement         |
| `distant_horizons.iris_fog`                | On      | Release the fog override after shader use           |
| `distant_horizons.render_resources`        | On      | Client buffer-loan cleanup                          |
| `distant_horizons.generic_rendering`       | On      | Client generic effects and GLA 1.3.0 SSAO fallback  |
| `distant_horizons.initialization`          | Off     | Engineering rollback for failed client construction |
| `flashback.distant_horizons_levels`        | Off     | Flashback replacement-level lifecycle bridge        |

Each switch remains independently configurable. Disabled or absent providers must not load foreign classes; no client hook may resolve on a dedicated server. [Operator configuration](../configuration/integrations.md#distant-horizons) owns usage, and [DH fixtures](testing/distant-horizons.md) own test invocations.

[Verification](verification.md) records exact exercised versions and limits. Historical results do not automatically qualify a changed DH family, renderer, or shader. The update requires useful nonempty data and observed resource retirement, not just successful startup.

## Lifecycle ownership

DH's `ClientLevelWrapper_neoforge.getWrapper` publishes a server-keyed wrapper after retiring its predecessor. Concurrent readers can claim the same predecessor, and delayed unconditional removal can erase a replacement. `ClientWrapperHandoffMixin` publishes the replacement under the cache lock before cleanup. `WrapperCache` removes entries only while the retiring wrapper owns them. Cleanup runs outside the cache lock, and delayed upstream publication cannot overwrite a newer owner. This hook loads only on physical clients.

`ChunkUnloadBudgetMixin` limits each shutdown unload pass to 1,024 queue polls in island worlds when DH is installed. Both shutdown and cache selection check the saved generator codec. They cover Sky Archipelago and the Skyweave Overworld without requiring both mods. An unfinished generation reference can requeue an unload callback. Draining indefinitely prevents queued server cleanup from releasing that reference. Yielding preserves queued work and lets Minecraft service the executor between passes. Running servers and foreign generators retain native behavior. Previous integrated-client investigation observed this livelock; verification of the extracted fix is tracked in [verification](verification.md).

## Cache identity

`WorldIdentity` persists one UUID per saved world. `WorldLevelKeyMixin` uses that UUID and a hash of the dimension ID in DH's normal server-key handshake. Creation is enabled by default through `distant_horizons.world_cache`; an explicit false setting selects no cache hooks, including for a save with an existing marker. Re-enabling reuses its marker. Server-side database paths do not change. See [operator configuration](../configuration/integrations.md#distant-horizons) before enabling it on an existing installation.

`LegacyCacheMixin` prevents DH's pre-2.3 dimension-only cache import only for the complete Skyweave: Compatibility Patches UUID key format. It leaves the old directory untouched. Ordinary and merely similar keys retain native migration. This avoids attributing an unidentified old save to a new UUID cache; it is not a general cache migration tool.

## Failed client construction

The engineering `distant_horizons.initialization` selection remains **off by default** pending affected full-cohort and admission qualification. `InitializationRollback` tracks resources acquired during the native constructor. Failure withdraws owned entry points before releasing native modules and storage; successful initialization retains them. Nested repository setup closes a repository that fails before returning, and successful repositories remain covered if a later provider/level stage fails. Cleanup preserves the original throwable and attributes cleanup failures to it. The native wrapper uses an identity compare-and-set, so rollback cannot erase a replacement binding. Level cleanup and retry admission require that atomic handoff. Unknown wrappers retain their native level lifecycle without an added binding getter; failed-repository cleanup remains independent.

Client retry admission belongs to the wrapper rather than a global cache. A failed constructor delays further attempts for one second, with no sleeping caller or terminal deadline. The first failure keeps native logging and chat behavior; skipped immediate retries do not repeat the failing I/O. Normal key discovery and successful creation retain the native path.

[Verification](verification.md) records controlled rollback/retry results and unresolved failures. Default-off status remains intentional; these controls do not establish every constructor failure, platform, subclass, or full-cohort shutdown path.

## Luminous columns and fluid colors

DH can carry an ignored noncolliding block’s tint and material into the segment below. Historical DH 3.3.3 controls reproduced emissive stone and changed liquid materials beneath glow lichen. They are not a general diagnosis for every pale fluid or a qualification of a newer DH conversion path.

The tested workaround appended `minecraft:glow_lichen` to `client.advanced.graphics.culling.ignoredRenderBlockCsv`, preserving other entries. It excluded lichen from LODs while retaining ordinary foliage and native fluid rendering. Compat does not rewrite that setting; pack defaults belong to the pack owner. The [original comparison images](dh-lichen-before.png) and [corrected control](dh-lichen-after.png) retain the historical witness.

### Reproduce the conversion boundary

Compare a side-supported lichen block above a tall stone segment with a bare control beyond native render distance. Use `NON_COLLIDING` and `tintWithAvoidedBlocks=true`; repeat over water and lava. Inspect actual converted materials as well as pixels. Distinguish foliage tint approximation from propagating emission or replacing a liquid material. Use the exact affected column before approaching it, because fluid ticks and chunk capture can change the evidence. The per-block exclusion is a workaround, not an upstream algorithm repair.

## Client completion wait

DH's executor wait is already completion-aware. The repaired dependency is that render-loader workers and wire callbacks can wait for render-thread upload work while that same owner is closing the world. Do not replace the native close order or shorten its five-second diagnostic timeout.

`distant_horizons.client_completion` selects `ClientCompletionWaitMixin` and `ClientWorldCompletionMixin` on the physical client for the admitted DH family. `CompletionAwait` retains the native executor, total wait budget and interruption outcome, checks termination before servicing, and delegates the remaining wait when owner/context admission is lost. It uses `RenderThreadTaskHandler.isCurrentThread` plus the actual Minecraft render thread and main GLFW context; no copied task queue or private owner accessor is needed. Native callbacks retain their own exception and resource handling. An individual native callback may itself exceed its ordinary budget; the wrapper does not preempt useful GL work or promise a hard bound on arbitrary callback execution.

`ClientWorldCompletionMixin` also wraps the original level-close `CompletableFuture.join` with the same captured render owner. It services only the existing DH render queue while that original future is pending. Terminal futures are delegated without service; wrong or lost owners and interruption retain the native uninterruptible join and its result, exception, or cancellation. The original network timeout, future owners, and native level/pool order remain unchanged.

World/session/renderer retirement must invalidate publication without pretending native work stopped. Delayed wrapper removal remains owner-checked by the existing handoff adapter; late uploads cannot attach to a new section with reused coordinates or GL identifiers. Release only owned handles. Recheck `DhClientLevel`, client-side/render-source close, `LodRenderSection` upload futures, `LodBufferContainer` scheduling, `RenderThreadTaskHandler`, and executor await/interrupt semantics when dependencies change. Retire this wrapper only when the released native owner resolves the same dependency and passes useful-data/resource controls.

Matched TCP controls retained useful terrain and reconnect while separating request admission from render completion. Request admission alone left the close warning. Servicing the original DH render queue during the level join settled the observed callbacks. Selected Complementary/Euphoria and BSL, resize, idle-queue, Nether-return, and child-upload-fault controls added lifecycle evidence. They do not establish every shader, arbitrary-failure recovery, or a numerical latency improvement.

## Material updates

Each DH data source has a local table of block states and biomes. Equal IDs in two tables can refer to different materials. The same material can also have different IDs. `distant_horizons.parent_material_updates` compares incoming values using the destination table for both same-detail saves and coarser parent updates. DH still assigns IDs, writes columns, and schedules updates. The empty-data sentinel passes through unchanged.

The Mixin plugin checks the two reviewed merge methods before enabling the hook. If an implementation changes, startup reports `SKYWEAVE_DH_PARENT_MATERIAL_BODY_CHANGED`. Set `distant_horizons.parent_material_updates=false` and restart to use the provider's own change detection. See the [native merge controls](testing/distant-horizons.md#material-and-storage-controls).

## Windows cache paths

`distant_horizons.sqlite_long_paths` is off by default. When enabled on Windows, the connection uses the driver's `win32-longpath` filesystem only for a plain, absolute DH database filename whose journal path could reach 260 characters. Normalized local drive paths also use the escaped Windows extended path prefix. The original file location and native locking stay the same. Explicit URI, memory, and custom connections pass through. No database moves or cache resets are required. Keep the option experimental until the [storage checks](testing/distant-horizons.md#material-and-storage-controls) also pass on Windows.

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

LOD compression may deliberately cull physically buried materials. Compare against the actual writer and occlusion policy rather than treating its image as a block inventory. Occupancy and exposed materials must remain exact; an observer must not load neighbors to justify a difference. Bind closed-store decoding to its donor world and seed.

Client observers must use retained native level identity. In this pinned DH version, `DhClientServerLevel.getClientLevelWrapper()` returns the process-global current client wrapper even for another dimension. Compare the retained server-level object with the current integrated server's actual dimension owner; for remote clients, compare the actual client-level object. Wrapper presence alone does not establish the source or session.

Use the actual chunk cache to establish that a far-data column is not delivered; this version's `ClientLevel.hasChunk` is always true. Bind independent closed-store decoding to its donor world and seed, and never register that copy as a live provider where regeneration can replace the evidence. A reload with no fresh draw demand may produce no new uploads; use the public draw-cache rebuild in the fixture, not terrain deletion or an observer-owned task pump.

### Retained failures and limits

Historical native fatal reports, cold-run timeouts, and incomplete disconnect controls remain recorded in [verification](verification.md); a later pass does not assign their cause or erase them. Follow the [timing protocol](testing/timing.md#client-timing-and-interference): background throttling, focus, frame progress, and queue service are separate observations. Require three matched interleaved useful-data comparisons before latency claims; lower worker CPU or an earlier title screen alone proves no speedup.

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
