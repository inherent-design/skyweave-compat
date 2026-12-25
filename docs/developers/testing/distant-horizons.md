# Distant Horizons fixtures

[Testing overview](../testing.md)

## Shutdown under DH load

```sh
python3 tools/probe.py --dh-pregen --dh-stop-after 2 --seed 42 \
  --server /path/to/server/game --java /path/to/java
```

The input server is read-only. The fixture uses a temporary save and random local port, requests a bounded DH job and asks its owned server to stop while the job is active. A normal process exit is required within 90 seconds. Add `--dh-world-key` to exercise UUID cache naming; without it the fixture requires ordinary keys and no new identity marker. These commands never submit work to the input server.

## Native DH progress checks

`./gradlew --no-daemon --max-workers=2 dhUpdateQueueProbe` transforms the pinned DH manager and exercises its actual worker with controlled wrapper/chunk inputs. `-PdhClient` additionally checks native client center updates. `-PdhControl` retains the original worker; `-PdhExpectWait` requires the intentional retry-loop red predicate. These are scoped queue/debounce/termination controls, not a world-output or throughput benchmark.

`check` also runs `dhQueueAdmissionServerOriginal`, `dhQueueAdmissionServerRepaired`, `dhQueueAdmissionClientOriginal`, and `dhQueueAdmissionClientRepaired`. These retain the same observation boundaries on the original and transformed manager. A test-only constructor gate holds its original worker on its original executor, and a recording/rejecting builder boundary checks native queue policy, original data/age identity, center changes, in-flight clear, subsequent progress, and interrupted close. Controlled builder children are not executed; their admission is not reported as useful terrain completion. Real world/material and renderer acceptance remain separate.

The standalone `startup_probe.py` DH fixture accepts `--dh-queue original` or `--dh-queue repaired` with explicit DH, re:form, and probe JARs. Add `--dh-data` for actual naturally loaded flat-spawn data and material comparison. `--dh-data-capture` retains the successfully closed native store; use `--dh-data-store <capture>/dh-data-store` in a separate process for native repository/DTO readback. The copied store is never a live provider. Markers and digests bind its donor source separately from the fresh comparison world; incomplete WAL snapshots refuse. This fixture does not qualify client uploads or renderer shutdown.

## DH executor retirement fixture

Use the existing marked disposable dedicated-server fixture with `tools/startup_probe.py --scenario standalone --dh-queue original --dh-data --dh-workers`, supplying the exact Compat, DH, public re:form, and probe JARs through `--mod` and `--extra-mod`. Add `--dh-worker-repair` for the matched repaired control; queue progress remains independently disabled. Each run requires a new `--output` directory. The worker observer captures the actual shared picker/executors and reports their queues, native configuration subscriptions, termination, and pending picker callback after `ServerStopped`. It also creates and closes a separate native control executor for active configuration, running-result preservation, concurrent close/dispatch, and late callback/submission checks. That executor is confined to the fixture and never substitutes for a gameplay worker.

Require useful decoded data, normal server exit, absence of the native world after stop, all six captured executors retired, and every lifecycle control passed. An expected OFF failure retains the original native report; loader refusal or an incomplete observer is not evidence of the lifecycle defect. The observer does not clear native world queues, cancel shared futures, or force old-world collection. [DH integration](../lod.md#executor-retirement) owns the supported repair boundary.

## Material and storage controls

Run `./gradlew dhParentMaterialOriginal dhParentMaterialRepaired` to compare the provider's same-detail save and parent merge with the corrected methods. Exercise matching IDs for different blocks and biomes, different IDs for the same material, air, and ordinary light and shape changes. `ParentMaterialContractTest` covers changed and missing merge bodies independently of unrelated method changes.

Run `./gradlew dhSqlitePathProbe dhSqliteRepoProbe dhSqliteRepoInitialization` for the JDBC driver and repository controls. Verify the reported platform, reopening, journal, WAL, and lock behavior. A passing macOS or Linux run leaves long Windows paths unqualified. Neither these fixtures nor the material checks enable distant shadows.

## Full and cropped coverage storage

`check` transforms the actual DH conversion and source classes and executes the injected coverage observer against controlled full and four border windows. These controls preserve unknown columns, generation-step eligibility, and renderer-definition identity, and reject out-of-window reads. The native window utility supplies the border bounds; this is headless adapter behavior, not a GPU occlusion scene.

Run the retained full-storage transformation separately with `./gradlew --no-daemon --max-workers=2 -Pdh_test_version=NDESCE0g test --tests design.inherent.skyweavecompat.rendering.PatchTest`. This changes only the test runtime target; compile/hash qualification remains against the selected current DH artifact. Retain current-target `check` results separately before this legacy control, whose latest test-report files replace them. Actual DH upload/reload/world-close and Sable/SSRD coverage output are separate fixture scopes.
