# Development

Use Java 21 and the checked-in Gradle wrapper. `build.gradle` and `gradle.properties` own the exact Minecraft, NeoForge, and library build inputs:

```sh
./gradlew --no-daemon check build
```

Build outputs are in `build/libs`. The minimum installation requires Minecraft, NeoForge, Compat, and the qualified re:form library on both physical sides. Content integrations remain optional. `build.gradle` owns exact compilation and development-runtime pins; development dependencies are not bundled or implied runtime requirements. [Publishing](../publishing.md#shared-settings-dependency) describes staged candidates and clean release resolution.

Release builds resolve the selected public re:form artifact without a development repository override. An explicitly selected private candidate has its own immutable inputs and admission checks. [Dependency admission](dependencies.md) owns runtime ranges and exact private-hook exceptions; [release notes](../../RELEASE_NOTES.md) and [verification](verification.md) own shipped changes, earlier cohorts, and executed evidence. Proposed work such as [Longshot](longshot.md) does not add installed feature keys or establish runtime support.

## Start a change

1. Read the [integration API guide](integration-api.md) to choose an existing binding and locate its source owner.
2. Inspect the affected dependency contract and configuration before changing an adapter.
3. Run the ordinary build, then the [affected fixture](testing.md). Record the actual inputs, results, and limitations in the evidence owner.

## Implementation boundaries

`FeatureSettings` reads immutable startup switches before Mixin target resolution. `FeatureSelection` admits dependencies, physical sides, and explicit prerequisites from loader metadata; `OptionalMixinPlugin` selects only admitted mixins. Disabled integrations neither resolve foreign classes nor constrain their versions. `SkyweaveCompat` registers admitted callbacks. `IntegrationPacks` exposes separately gated built-in data packs rather than unconditional integration data at the JAR root.

[Dependency admission](dependencies.md) owns development baselines, justified runtime ranges, reviewed aliases, and failure context. Keep private DH/Iris contracts separate from public API-family acceptance.

Keep geometry independent of Minecraft APIs and native adapters small. Generation queries must not load neighboring chunks or depend on visitation order. Minimum, enabled, disabled, and unsupported-disabled native fixtures qualify different boundaries. Unit results, startup, physical generation, and visible rendering retain separate evidence.

The standalone server and client probes are separate artifacts and never release contents. [Testing](testing.md) owns invocation, fixture inputs, and cleanup; [verification](verification.md) owns qualified artifact identities and limits. Historical comparisons use the exact old artifact, not a second implementation compiled into the current suite.

Original project work uses Apache-2.0. Preserve the LGPL-3.0-only rendering headers and BlueMap's MIT notice when editing incorporated work; [NOTICE](../../NOTICE) owns those exceptions. When adding an integration or adapting another implementation, update the [credits](../../CREDITS.md), retain its provenance and required notices, and check packaged license metadata and license texts. Calling an installed API does not change that upstream project's license. Keep build-tool notices, including the Gradle wrapper license, separate from project authorship.

`src/main/resources/logo.png` owns the mod-list image through NeoForge metadata. It is independent of the modpack's resource packs and hosted project icon. Preserve `logoBlur=false` when retaining pixel artwork.

## Find the contract

| Concern                                                             | Guide                                             |
| ------------------------------------------------------------------- | ------------------------------------------------- |
| Integration source owners and extension workflow                    | [Integration API guide](integration-api.md)       |
| Optional admission, dependency updates, and retirement              | [Adapter maintenance](adapters.md)                |
| Writing, fact disclosure, action names, and responsive composition  | [Interface writing](interface.md)                 |
| Settings definitions, storage, commands, and native callbacks       | [Configuration](configuration.md)                 |
| IPN shortcut ownership, text focus, and native input boundaries     | [Input ownership](input.md)                       |
| Overlay filters, attack posture, and managed lantern grip           | [Animation adapters](animation.md)                |
| Island geometry, geological frames, structures, and saved identity  | [Island generation](terrain.md)                   |
| Shapes, ocean admission, and metadata discovery                     | [Terrain variation](terrain-variation.md)         |
| Targeting, search, teleport validation, and connection lifetimes    | [Wayfinder](wayfinder.md)                         |
| ADQ structure discovery, endpoint custody, and retirement           | [Delivery generation](delivery.md)                |
| Proposed extended projectile/rope authority and loading contracts   | [Longshot adaptation design](longshot.md)         |
| DH lifecycle, cache, and optional data boundaries                   | [DH integration](lod.md)                          |
| Native chunk unload owner and queued-callback lifetime              | [Chunk unloading](chunk-unloading.md)             |
| BlueMap's optional terrain view                                     | [BlueMap](bluemap.md)                             |
| Recording, action staging, and retained-output recovery             | [Replay recording](replay-recording.md)           |
| Crop dispatch, footprints, permissions, and harvesting transactions | [Harvesting](harvesting.md)                       |
| Equipment, deployment, recipes, and existing-save identity          | [Parachutist](parachutist.md)                     |
| Client renderers, shaders, and item/model handoffs                  | [Rendering](rendering.md)                         |
| Patrols, spawners, and Murk water rules                             | [Encounters](encounters.md)                       |
| Journal presentation, notifications, and rewards                    | [Questlog](questlog.md)                           |
| Live map zoom and the Connector boundary                            | [Hoofprint](hoofprint.md)                         |
| Playback synchronization and Create registration                    | [Analog Audio](audio.md)                          |
| Construct grave recovery                                            | [Recovery](recovery.md)                           |
| Sodium moving lights                                                | [Lighting](lighting.md)                           |
| Machinery, inspection, and native tutorial scenes                   | [Linear Bearing](linear-bearing.md)               |
| Transmission interaction and signal contracts                       | [Transmission & Linkage](transmission-linkage.md) |
| Macaw bridge lantern shapes and required resource models            | [Bridge lanterns](macaw.md)                       |

Linear Bearing scene prose and the bounded workbench are authored through `python3 tools/generate_ponder.py`. Gradle checks generated resources. Native compile/seek controls, playback, and visible interaction cues are separate qualifications; use the owning guide before updating scenes.

## Read evidence and proposals

[Verification](verification.md) records executed checks and their artifact boundaries. [Harvesting research](../research/harvesting.md) retains the earlier crop and automation survey. [Longshot](longshot.md) is a proposal; its planned keys and behavior are not installed capabilities. A successful startup, a source inspection, and a physical gameplay result establish different facts.
