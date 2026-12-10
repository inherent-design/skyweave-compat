# Developer documentation

Use Java 21 and the checked-in Gradle wrapper. `build.gradle` and `gradle.properties` own the exact Minecraft, NeoForge, and library build inputs:

```sh
./gradlew --no-daemon check build
```

Build outputs are in `build/libs`. Exact compilation inputs belong to `build.gradle` and `gradle.properties`; optional development dependencies are not bundled or mandatory at runtime. [Dependency admission](dependencies.md) specifies runtime contracts. [Publishing](publishing.md#shared-settings-dependency) covers public resolution and selected private candidates.

The [fishing contract](fishing.md) owns catch-pool selection, data-pack locality tuning, native authority, and qualification limits.

## Start a change

The [contribution guide](contributing.md) covers prerequisites, formatting, commit conventions, and release checks.

1. Read the [integration API guide](integration-api.md) to choose an existing binding and locate its source owner.
2. Inspect the affected dependency contract and configuration before changing an adapter.
3. Run the ordinary build, then the [affected fixture](testing.md). Record the actual inputs, results, and limitations in the evidence owner.

## Implementation boundaries

`FeatureSettings` reads startup switches, `FeatureSelection` admits providers and physical sides, and `OptionalMixinPlugin` selects their mixins. `SkyweaveCompat` registers admitted callbacks; `IntegrationPacks` exposes gated data packs. [Integration API](integration-api.md) describes extension points.

Generation queries must not load neighboring chunks or depend on visitation order. Keep geometry independent of game APIs. Use [affected fixtures](testing.md) for optional-loading, behavior, and lifecycle checks; observer JARs are separate from release contents. Record exact inputs and limits in [verification](verification.md).

Original project work uses Apache-2.0. Preserve the LGPL-3.0-only rendering headers and BlueMap's MIT notice when editing incorporated work; [NOTICE](../../NOTICE) owns those exceptions. When adding an integration or adapting another implementation, update the [credits](../../CREDITS.md), retain its provenance and required notices, and check packaged license metadata and license texts. Calling an installed API does not change that upstream project's license. Keep build-tool notices, including the Gradle wrapper license, separate from project authorship.

[branding/logo.aseprite](../../branding/logo.aseprite) is the empty 32×32 symbol canvas; [branding/header.aseprite](../../branding/header.aseprite) is the empty 128×32 header/wordmark canvas. These are starter sources, not finished artwork. Edit these directly in Aseprite. Export the selected mod-menu artwork to `src/main/resources/logo.png`; only the PNG is packaged. The existing PNG remains a placeholder until artwork is selected. Keep `logoBlur=false` for crisp pixels. Compat includes client assets and embedded data packs in its mod JAR. It also registers specific, separately authored resource ZIPs supplied by the modpack, including lantern grip and canopy icons. Resource Patches, Visual Patches, and their pack icons remain with the modpack owner.

## Find the contract

[Construction adapters](construction.md) describes optional material units, transaction custody, connected surfaces, and their candidate qualification boundaries.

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

[Publishing](publishing.md) owns artifact preparation, authorized GitHub delivery, and recovery from interrupted release attempts. [Project description](project-description.md) owns the short public summary. These procedures do not update an installed game.

[Verification](verification.md) records executed checks and their artifact boundaries. [Harvesting research](research/harvesting.md) retains the earlier crop and automation survey. [Longshot](longshot.md) is a proposal; its planned keys and behavior are not installed capabilities. A successful startup, a source inspection, and a physical gameplay result establish different facts.
