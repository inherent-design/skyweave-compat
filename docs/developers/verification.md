# Verification

Current implementation coverage is summarized below. Historical results retain their original source and limits; they are not a universal compatibility claim.

Use this index to find executed checks, exact artifacts, and their limits. [Testing](testing.md) explains how to run an affected fixture; [development guides](README.md#settings-and-supported-dependencies) own current behavior. A test recipe, source inspection, normal startup, gameplay effect, screenshot, and performance measurement establish different facts.

## Find evidence

| Question                                                             | Records                                                                       |
| -------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| Which source, assets, checksums, and hosted checks were delivered?   | [Release artifacts](verification/releases.md) and the published release below |
| Which settings owners, save/reopen, layout, and admission paths ran? | [Settings and dependencies](verification/settings.md)                         |
| What was generated, saved, reopened, or protected?                   | [Generation and climate](verification/world-generation.md)                    |
| Which model, shader, cape, and renderer paths were observed?         | [Rendering and animation](verification/rendering.md)                          |
| Which searches, targets, or delivery structures were exercised?      | [Navigation and delivery](verification/discovery.md)                          |
| Which equipment, canopy, and saved-item boundaries were covered?     | [Equipment](verification/equipment.md)                                        |
| Which crops, containers, processing, and harvesting paths ran?       | [Food and harvesting](verification/harvesting.md)                             |
| Which input, inventory, encounter, and other interactions ran?       | [Gameplay interactions](verification/gameplay.md)                             |

Records keep their original inputs and chronology. Later results can close a named delivery gate without rerunning every earlier feature. Private experiments and paused programs do not become shipped behavior merely because a newer release exists. Historical `.git/captures/` citations identify original evidence; they do not require new output there or guarantee that every disposable fixture remains available.

## Current implementation and release boundary

The published baseline is [0.52.0](verification/releases.md#published-0520). It includes the selected furniture policy and earlier fishing, recovery, dependency, shader, and settings work. Main can contain later unpublished edits; build identity comes from the checked-out source, not this status summary.

[Fishing records](verification/releases.md#fishing-phase-e-candidate) cover the arranged catch, recapture, measurement, collection, reload, opt-out, fresh-process, and server controls. [Furniture records](verification/gameplay.md#furniture-policy-startup-and-restart) cover startup/restart, configuration stability, and the exercised transformations. [Settings](verification/settings.md) and [rendering](verification/rendering.md) retain their original tested inputs and carry boundaries.

Initial fish profiles remain playtest estimates. Further fishing UI/UX and animation presentation are resting, and the independent world-runtime/Replay programs remain incomplete. Publication does not establish natural sky/void reachability, ecological or reward balance, every optional combination, remote latency, GPU behavior, or sustained cost.

## Published maintenance baselines

| Release                                                                           | Main changes and evidence                                                                                                                                                                                                                                    |
| --------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| [0.52.0](verification/releases.md#published-0520)                                 | Furniture-policy startup/restart, five transformation targets on both physical sides, 944 Java/43 tooling checks, and six verified public assets. Wider machinery/recovery/balance remains playtest scope.                                                   |
| [0.51.0](verification/releases.md#published-0510)                                 | Fishing consolidation, reviewed dependency/shader changes, and the installed-metadata diagnostics correction; 942 Java/43 tooling checks and public artifact promotion. Earlier native results retain their tested versions.                                 |
| [0.49.1](https://github.com/inherent-design/skyweave-compat/releases/tag/v0.49.1) | Accessories/Sodium preview ON/OFF controls and twelve Easy Anvils server cases. The server cases use arranged native actors, not authenticated TCP or a physical client. Runtime SHA-256 `3b5fc74cd98ec93bbf30f0cdda1bcdbcdb0e866b62cc6d31ca388cb4824c70e2`. |
| [0.49.0](verification/release-049.md)                                             | DH 3.4 migration, SSRD projection, macOS generic-renderer repair, and Veil modifier handling, with their reduced-cohort limits.                                                                                                                              |
| [0.48.0](https://github.com/inherent-design/skyweave-compat/releases/tag/v0.48.0) | Public-provider resolution, three-platform matching outputs, artifact promotion, checksums, and saved-settings controls. Runtime SHA-256 `9b0215ce349ca52eec8dfe09df461ecd78061f32c3b1101df8852bc636cabb20`.                                                 |

The [original maintenance records](https://github.com/inherent-design/skyweave-compat/blob/4ce8e6f027c2b920091de0618fc6289060d0056a/docs/development/verification.md) retain complete inputs and outcomes. Empty editable branding canvases remain source placeholders; their inclusion does not imply new runtime artwork.

<a id="item-previews-and-zero-cost-durability-repairs"></a>
<a id="published-0480"></a>
<a id="0480-release-preparation"></a>

## Earlier reference links

Existing fragment links remain available here. Follow the topic link for the original record; new references should link directly to it.

<a id="published-0470"></a>
<a id="public-05-provider-resolution-and-local-release-preparation"></a>
<a id="published-0450"></a>
<a id="published-0440"></a>
<a id="public-04-dependency-and-044-release-preparation"></a>
<a id="published-0433"></a>
<a id="0433-release-identity"></a>
<a id="published-0420"></a>
<a id="preset-eligibility-and-launch-policy-0340"></a>
<a id="packaged-client-and-release-review"></a>
<a id="branding-release-0291"></a>
<a id="historical-evidence"></a>
<a id="terrain-repair-and-structure-discovery-0280"></a>
<a id="terrain-and-structure-compatibility"></a>
<a id="granular-edges-and-island-watersheds"></a>
<a id="horizontal-variation-and-discovery"></a>
<a id="cluster-structure-distribution"></a>
<a id="sky-archipelago-14-terrain-and-city-boundaries"></a>
<a id="release-0221"></a>
<a id="configuration-composition"></a>
<a id="configuration-input-and-selection-polish"></a>
<a id="configuration-pages-and-safe-editors"></a>
<a id="decorative-block-backfaces"></a>
<a id="static-glass-and-bridge-lantern-coverage"></a>
<a id="ssrd-shader-adaptations"></a>
<a id="0211-dependency-qualification"></a>
<a id="0210-shader-assembly-and-glass-integration"></a>
<a id="display-text-0201"></a>
<a id="identity-migration-0200"></a>
<a id="world-text-lighting-0190"></a>
<a id="world-text-shadows-2026-11-04"></a>
<a id="hanging-bridge-lanterns-2026-11-03"></a>
<a id="tiled-glass-and-default-activation"></a>
<a id="glass-backfaces-and-shared-surfaces"></a>
<a id="connected-pane-edges"></a>
<a id="shared-surface-qualification"></a>
<a id="glass-culling-0150"></a>
<a id="configuration-sidebar-0130"></a>
<a id="transmission--linkage-0111"></a>
<a id="questlog-353-support"></a>
<a id="release-0101"></a>
<a id="release-090"></a>
<a id="release-080"></a>
<a id="lighting-adaptation"></a>
<a id="release-070"></a>
<a id="release-061"></a>
<a id="release-060"></a>
<a id="release-052"></a>
<a id="release-051"></a>
<a id="dh-integration"></a>
<a id="release-050"></a>
<a id="bluemap-adapter"></a>
<a id="earlier-terrain-regression-evidence"></a>
<a id="audio-and-construct-recovery-0120"></a>

[Release artifacts and delivery](verification/releases.md)

<a id="main-05-adoption-and-scoped-construct-backport"></a>
<a id="public-04-startup-catalog-integration"></a>
<a id="configuration-migration-04-engineering"></a>
<a id="public-reform-03-adoption"></a>
<a id="grouped-reference-correction-03-candidate"></a>
<a id="settings-composition-03-candidate"></a>
<a id="dependency-admission"></a>
<a id="settings-refinements-and-input-consumers-02-candidate"></a>
<a id="settings-workspace-earlier-02-migration-evidence"></a>
<a id="shared-settings-owners-01-baseline"></a>
<a id="dependency-updates-0400"></a>
<a id="typed-settings-and-live-policy-qualification"></a>
<a id="reform-041-consumer-adoption"></a>
<a id="stable-release-candidate"></a>
<a id="settings-workspace-and-reform-042-intake"></a>

[Settings and dependency admission](verification/settings.md)

<a id="generator-ownership-0420"></a>
<a id="authored-village-contracts"></a>
<a id="bounded-riverbank-and-village-follow-up-0360"></a>
<a id="island-climate-and-tracked-context"></a>
<a id="occupancy-aware-thermal-ownership"></a>
<a id="authored-template-clears"></a>
<a id="raw-host-biome-history"></a>
<a id="native-climate-index-history"></a>
<a id="special-deep-dark-natural-terrain"></a>
<a id="native-ancient-city-assembly-boundary"></a>
<a id="processed-shallow-support-core"></a>
<a id="natural-structure-inputs-at-carvers"></a>
<a id="native-ground-village-preparation-and-feature-reservations"></a>
<a id="actual-fortified-village-contact"></a>
<a id="structural-footings-and-connected-outlets"></a>
<a id="complete-inhabited-footing-and-opportunity-controls"></a>
<a id="assembled-craft-temperature"></a>
<a id="native-elevated-water-movement-and-hatching"></a>
<a id="layered-native-river-ice"></a>
<a id="dedicated-dwsable-discovery"></a>
<a id="native-tree-protection"></a>
<a id="neighboring-soil-and-plant-writes"></a>
<a id="village-fitting-and-discovery-0320"></a>
<a id="terrain-settlements-and-construct-picking"></a>
<a id="settlement-evidence"></a>
<a id="other-log-findings"></a>
<a id="snow-real-magic-1228-candidate"></a>

[Generation, structures, and climate](verification/world-generation.md)

<a id="animation-maintenance-0450-preparation"></a>
<a id="focused-construct-rendering-backport-qualification"></a>
<a id="moves-109b-runtime-port"></a>
<a id="modern-item-definitions-and-held-materials"></a>
<a id="resource-model-rotations"></a>
<a id="rendering-integration-0390"></a>
<a id="flat-plane-dh-shadow-projection"></a>
<a id="cohesive-transparency-0380"></a>
<a id="main-menu-identity-0370"></a>
<a id="sodium-and-sodium-extra-migration"></a>
<a id="moves-and-touchn-motion-cape-candidate"></a>
<a id="radars-connected-assemblies"></a>

[Rendering, models, and animation](verification/rendering.md)

<a id="early-longshot-baseline-preparation"></a>
<a id="delivery-and-resumable-structure-discovery"></a>
<a id="connector-range-startup-candidate"></a>
<a id="bounded-navigation-and-terrain-follow-up"></a>
<a id="wayfinder-0310"></a>
<a id="discovery-and-capability-integration-0300"></a>

[Navigation and delivery discovery](verification/discovery.md)

<a id="parachutist-046-release-carry"></a>
<a id="curios-961-and-backpack-10142-candidate"></a>
<a id="powered-canopy-mixing"></a>

[Equipment and canopy sources](verification/equipment.md)

<a id="cookery-millstone-insertion-0421"></a>
<a id="cookery-stockpot-candidate"></a>
<a id="cookery-filled-steamer-candidate"></a>
<a id="cookery-native-oil-interactions"></a>
<a id="cookery-native-candied-skewer-actions"></a>
<a id="cookery-native-steamer-presentation"></a>
<a id="additional-rightclickharvest-crops"></a>
<a id="consistent-crop-picking-and-multi-block-harvesting"></a>

[Food processing and harvesting](verification/harvesting.md)

<a id="bow-handoff-and-optional-snow-climate"></a>
<a id="encounter-adaptations-0390"></a>
<a id="analog-audio-016-update"></a>
<a id="playback"></a>
<a id="recovery"></a>
<a id="redstone-adapters-0140"></a>
<a id="questlog-355-candidate"></a>
<a id="conditional-block-loot-resource-guard"></a>
<a id="invmove-and-chalk-sneak-retirement"></a>
<a id="recipe-viewer-transfer-and-configuration"></a>
<a id="connected-inventory-consumers"></a>
<a id="controlling-binding-editor"></a>
<a id="responsive-deployment-and-shared-hoe-patterns"></a>

[Input, inventory, and other interactions](verification/gameplay.md)

<a id="reviewed-dependency-and-shader-candidate"></a>
<a id="fishing-phase-e-candidate"></a>
<a id="public-release-preflight"></a>

[Dependency, fishing, and release-preflight records](verification/releases.md#pre-release-dependency-and-fishing-records) preserve their original subjects and limitations. They are historical stages of the published deliveries above, not pending release gates.
