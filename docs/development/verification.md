# Verification

[Release 0.49.0 qualification](verification/release-049.md) records the DH update, Veil input repair, and their limits. Earlier results below retain their original artifacts and scope.

Use this index to find executed checks, exact artifacts, and their limits. [Testing](testing.md) explains how to run an affected fixture; [development guides](README.md#find-the-contract) own current behavior. A test recipe, source inspection, normal startup, gameplay effect, screenshot, and performance measurement establish different facts.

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

## Item previews and zero-cost durability repairs

Local `0.49.1` check/build and both probe builds pass 753 Java cases and 56 tooling cases. The runtime SHA-256 is `3b5fc74cd98ec93bbf30f0cdda1bcdbcdb0e866b62cc6d31ca388cb4824c70e2`; its source JAR is `1a4dbc16f652a34dfb5488754fee2edd6949d1b18eaa1dfa26ee281bd975aab4`. All 1,306 runtime classes match the scoped-qualified development candidate exactly. The stable package changes release metadata, while preserving the packaged placeholder logo. Empty editable symbol/header canvases are source assets, not new runtime artwork.

For Accessories 1.1.0-beta.54 with Sodium 0.8.14-beta.3, actual native classic and experimental equipment menus reproduce the vertex-writer error with the adaptation off and render the same equipped backpack and lantern without that error when on. Native collector, equipment state, and inventory return controls remain intact. This arranged client evidence does not establish arbitrary equipment-transfer behavior or a full-pack playtest.

For Easy Anvils 21.1.0, native dedicated-server ON/OFF controls cover twelve cases each: zero-XP material and matching-item durability repairs, consumption, invalid/no-op refusals, native renaming, paid enchantment transfer, and server XP authority. These use arranged server players and native menu actions, not a physical client or authenticated TCP session. The pack owns repair-fee and rename settings; Compat only retains an otherwise-valid zero-cost result. Both adaptations default on for the admitted providers and retain explicit opt-outs. Hosted artifact promotion and anonymous downloads are separate delivery checks from this local qualification.

## Published 0.48.0

[Public Compat 0.48.0](https://github.com/mannie-exe/skyweave-compat/releases/tag/v0.48.0) publishes source `457b168718626130e84a8aa9a58de1bdb26f540e` as an initial public prerelease. Its runtime has SHA-256 `9b0215ce349ca52eec8dfe09df461ecd78061f32c3b1101df8852bc636cabb20`; its sources have SHA-256 `83bfa7b6cb5b61b153bfbeaf8fb6041d246d09ee6e338d7c4bd0470ae6fdcbc2`. The exact build provider is public re:form 0.6.0, with stable runtime admission `[0.6.0,0.7)` and no private exception.

[Main checks](https://github.com/mannie-exe/skyweave-compat/actions/runs/47349701264) pass on Linux, Windows, and Intel macOS: 743 Java cases per runner, no failures or errors, and the existing single Windows permission skip. All nine hosted JARs match the frozen local runtime/source/bootstrap inputs; downloaded artifact ZIPs match their immutable API digests. The successful [tag workflow](https://github.com/mannie-exe/skyweave-compat/actions/runs/47350728706) promotes those Main artifacts without rebuilding. All five release assets are downloaded anonymously and match API digests and both published checksum manifests. The full source ZIP matches all 1,737 exported tagged files and its commit comment. Local tooling reports 56 passing cases; a clean committed archive reproduces all three release JARs without output-cache reuse. Source-only Trivy and Gitleaks secret scans find no leaks; this does not clear inherited dependency vulnerability findings.

The actual Configure/save/fresh-JVM, minimum dedicated startup, previous-public/private-provider refusals, and 1,297-class development-candidate carry retain the scopes below. This release does not complete the paused world-runtime program or establish fresh whole-pack gameplay, universal crop, shader, physical-input, or performance acceptance. Pack source intake and instance operations remain separately owned.

## 0.48.0 release preparation

The stable package adopts anonymously downloaded public re:form 0.6.0, SHA-256 `72476b5f7c8fd68315c3b7c2acf5b5a0142f832efd37da96f026ed231fa203ad`. Both published checksum manifests cover the selected runtime and sources. A fresh committed-source resolver uses the public repository without a local or development override. Runtime admission is stable `[0.6.0,0.7)`; private candidates are not admitted. This is distinct from the exact build pin.

Required local check/build and client-probe preparation pass 743 Java and 56 tooling tests. All 1,297 runtime classes match the previously qualified development candidate 16 exactly. This carries the selected sickle disable, RightClickHarvest consistency and hoe footprints, responsive parachute deployment, Better Combat mining-use repair, and earlier defaults without claiming a fresh full-pack gameplay audit. The provider's public source delta refreshes Retry eligibility independently of unchanged captions; public API and the candidate-5 footer correction remain intact.

Two actual minimum client JVMs load the final public provider and stable Compat package, enter the original Configure workspace, retain a draft across navigation and reflow, save for restart, and read the saved choice in the fresh JVM. Both exit normally; the fixture is removed and desktop access released. Original wide and narrow Information captures are inspected. The Information sidebar and compact shared-panel behavior remain native. These checks create no world and do not qualify every modded document, optional renderer, physical key gesture, or multiplayer interaction. Minimum dedicated startup with the public provider exits normally. The actual previous public 0.5.0 provider refuses during loader admission, and an actual 0.6.0 development candidate refuses before adapter activation. Hosted artifact comparison, tag promotion, and anonymous release downloads remain separate delivery checks.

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
