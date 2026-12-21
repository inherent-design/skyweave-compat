# Testing and native probes

Use Java 21 and the checked-in Gradle wrapper from the repository root:

```sh
./gradlew --no-daemon check build
```

Build the separate observers only for an affected native fixture:

```sh
./gradlew --no-daemon probeJar clientProbeJar
```

Probe JARs are not release contents. Tests, native startup, gameplay effects, screenshots, and measured cost establish different facts. [Verification](verification.md) records executed artifacts, results, and limits.

The client vehicle observer is an explicitly selected DEV-only handler control. Its `vehicle-admission-enabled.json` marker selects that observer instead of other flight fixtures. In the original `Debug World`, submit one `vehicle-admission-request.json` with owner `vehicle-admission`, world `Debug World`, a run ID, and an immediate `expiresEpochMillis` no more than 15 seconds ahead. `expectNativeChunkLoad` declares the before/after control; an optional `control` object contains a loaded cabin block's `x`, `y`, `z`, requested `floorY`, and owned cabin UUID in `body`. The observer rejects a foreign save, existing result, loaded negative targets, or changed cabin identity, and writes `vehicle-admission-result.json` once. Archive those files between fresh processes and remove the observer and markers after testing. This invokes the actual integrated-server handler, not a TCP connection; observe rider travel separately.

## Choose the runtime and batch

Choose the smallest real consumer that can establish the changed behavior. Reuse an owned runtime and world for a coherent provider/configuration cohort when the existing runner supports it. Keep personal installations, unrelated saves, current/fallback inputs, and accepted negatives intact; an idle fixture is not automatically disposable.

Use a small manifest of related cases rather than a separate copied environment for every variant. A case needs acknowledged setup, the original action or consumer, useful observations, and reset/retirement checks. An A → B → A sequence and an intentional dirty-state refusal can expose state leakage that repeated identical passes miss. Shared mechanisms justify representative coverage; materially different owners and formats need their own checks.

Relaunch the stopped fixture when code, providers, startup switches, or a fresh-process claim changes. A resource reload proves only its declared reload boundary. Preserve each session's inputs and results rather than overwriting old PID/log controls or weakening a runner's freshness checks to permit reuse. The minimum startup probe below deliberately uses its temporary server; it is not a shared-world gameplay fixture.

Before launch, inspect actual game entry points as well as executable names. Prism may run `org.prismlauncher.EntryPoint`, while development and other loaders use different launchers; a check for `net.minecraft` alone can miss a live personal game. A desktop grant does not make that process disposable or establish exclusive timing.

After a native run, collect the whole wrapper outcome and verify the exact owned process has retired. A child exit of zero does not establish that the wrapper or semantic assertions passed. Release graphical access promptly through the desktop coordinator, then inspect retained reports and images; do not hold the desktop for headless review. Human pause and intentionally live user games take precedence over another test.

## Run a minimum installation

Use an existing server runtime as read-only library input, an exact Compat artifact, and its admitted re:form library. Output must be a selected owned case directory:

```sh
python3 tools/startup_probe.py --server /path/to/server/game \
  --java /path/to/java21/bin/java --scenario standalone \
  --mod /path/to/compat.jar --extra-mod /path/to/reform.jar \
  --output /path/to/owned-evidence
```

The runner stages a disposable loopback server, checks its actual loaded/transformed targets, waits for normal shutdown, and removes its temporary runtime. It does not test a personal server or establish a full-pack client result. Replace example paths with the selected inputs; inspect `--help` for current required flags and enumerated case values. [Admission controls](testing/admission.md) distinguish real provider bytes from metadata-only tests.

## Choose an affected fixture

Topic recipes are argument fragments unless they show a complete command. Run from the repository root; use the runner’s actual `--help` and exact product, probe, provider, and owned output. Recipes describe coverage; [verification](verification.md) records executed checks.

| Reader task                                                | Guide                                               |
| ---------------------------------------------------------- | --------------------------------------------------- |
| Check provider absence, versions, explicit off, or sides   | [Admission](testing/admission.md)                   |
| Establish a comparable client timing/capture baseline      | [Timing and interference](testing/timing.md)        |
| Check equipment, recipes, canopy sources, or item breakage | [Equipment](testing/equipment.md)                   |
| Check settings, drafts, input, or mining/item-use recovery | [Settings and input](testing/settings-and-input.md) |
| Check teleport, rope, redstone, or encounter authority     | [Server interactions](testing/gameplay.md)          |
| Check food processing, containers, crops, or harvesting    | [Cookery inventory](testing/cookery.md)             |
| Check generation, structure placement, or saved identity   | [World generation](testing/world-generation.md)     |
| Prepare an isolated production client and its inputs       | [Packaged client](testing/packaged-client.md)       |
| Check models, animation, shaders, and render state         | [Rendering](testing/rendering.md)                   |
| Check DH shutdown, progress, or executor retirement        | [Distant Horizons](testing/distant-horizons.md)     |

## Inputs, resources, and retention

Physical source layers do not establish native side participation. A client-only provider can occupy `pack/mods/`; a raw copy of common files can therefore create an invalid dedicated fixture. Use the pack's supported staging/export owner or its locked placement environment, preserving authored shared resources and recording the actual fixture inventory. A side-staging refusal is not evidence of an adapter defect.

Python runners require Python 3.12 or newer. `client_bootstrap.py` owns packaged-client argument files and NeoForge mod identification. Its tool checks use Java’s actual argument-file parser, including spaces, quotes, backslashes, Unicode, and empty arguments. CLI help must not launch or prepare a fixture.

Use exact artifacts and fixture configuration, not mutable personal settings. A selected `--minimum-free-bytes N` reserve is independent of heap size: applicable runners check it before staging/launch and during execution, stop only their own JVM on refusal, and retain partial evidence. Choose it from measured staging/output needs and host headroom; zero disables that optional guard. It grants no cleanup authority or weaker acceptance criteria.

Keep new durable private evidence and one continuation under the [work and evidence convention](../../AGENTS.md). Use each runner’s real output option. Where it lacks one, index its actual output instead of inventing a flag or copying a whole fixture. Retain source/artifact identities, useful outcomes, negatives, and reconstruction limits. Historical `.git/captures/` citations describe their original runs, not new output locations. Cleanup requires its own selection and closed readers/processes.

## Boundary evidence

Separate a codec roundtrip, direct handler call, queued mutation and actual TCP dispatch. For a packet control, record the sender's real game mode/permissions, current menu and dimension, and whether the target lookup creates or loads a chunk. Recheck authority after enqueue at the mutation point. A native fake or embedded player is useful for controlled behavior but does not prove a remote transport path. Preserve an ordinary positive action alongside malformed or unauthorized controls.

Inventory and recovery checks count every native custody owner, including carried records, physical block entities, graves, player inventories and drops. Verify actual death/drop/clone ordering and physical placement, not only a planned recovery record. A successful in-memory count requires normal stop and second-JVM readback before it becomes a saved-state claim.

At a coordinate-frame boundary, observe both delivery and the actual native consumer's outcome. A pipeline recorder that cancels or replaces the force can count calls and inputs; it cannot establish resulting world velocity. Use an asymmetric real body, rotated/tilted controls and the original native pipeline for that claim. Restore temporary observers before the next uncontrolled tick and keep optional activation/fallback qualification distinct from a direct consumer control.

For variable-length decoding or persistence, start with the actual writer and supported producer data. Check complete input, integer arithmetic, cumulative allocation, ownership and publication before choosing caps. Wire and disk formats may differ even when they describe the same object. Include valid nonempty data, truncation, failed publication, concurrent requests and restart; an exception or empty decode alone is insufficient. Retain fatal diagnostics and failed-control receipts outside disposable runtimes, then remove only marked task-owned files.

## Reference links

Earlier fragment URLs remain below; new links should target the topic guide.

<a id="minimum-installation"></a>

[Minimum installation and admission](testing/admission.md)

<a id="client-timing-and-interference"></a>

[Client timing and interference](testing/timing.md)

<a id="equipment-and-canopy-cases"></a>
<a id="equipped-item-break"></a>

[Equipment and canopy fixtures](testing/equipment.md)

<a id="shared-settings"></a>
<a id="settings-refinements-and-input-consumers"></a>
<a id="better-combat-mining-and-item-use"></a>

[Settings and input fixtures](testing/settings-and-input.md)

<a id="wayfinder"></a>
<a id="connector-range-contract"></a>
<a id="redstone-checks"></a>
<a id="encounter-fixtures"></a>

[Server interaction fixtures](testing/gameplay.md)

<a id="cookery-inventory-contract"></a>

[Cookery inventory fixtures](testing/cookery.md)

<a id="generator-ownership-controls"></a>
<a id="server-and-generation-probes"></a>
<a id="snow-consumers"></a>
<a id="native-village-composition"></a>

[World generation fixtures](testing/world-generation.md)

<a id="client-probes"></a>
<a id="resource-and-configuration-fixtures"></a>

[Packaged client fixtures](testing/packaged-client.md)

<a id="headless-cape-ownership"></a>
<a id="bow-handoff"></a>
<a id="foliage-and-veil"></a>
<a id="packaged-rendering-scenes"></a>
<a id="bow-and-optional-snow-consumers"></a>

[Rendering fixtures](testing/rendering.md)

<a id="shutdown-under-dh-load"></a>
<a id="native-dh-progress-checks"></a>
<a id="dh-executor-retirement-fixture"></a>

[Distant Horizons fixtures](testing/distant-horizons.md)
