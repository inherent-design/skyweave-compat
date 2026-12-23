# Verification

Current implementation coverage is summarized below. Historical results retain their original source and limits; they are not a universal compatibility claim.

Use this index to find executed checks, exact artifacts, and their limits. [Testing](testing.md) explains how to run an affected fixture; [development guides](README.md#settings-and-supported-dependencies) own current behavior. A test recipe, source inspection, normal startup, gameplay effect, screenshot, and performance measurement establish different facts.

## 0.59.0 release checks

On Java 21 and NeoForge 21.1.265, the release build passed `check build probeJar clientProbeJar`. A dedicated server with re:form 0.9.1 and a test-only observer created a world and reopened it in a second process. Both runs generated or loaded the Firelands biome, preserved an igniter on an incomplete frame, lit smooth basalt frames on both axes, and resolved portal destinations into Firelands and back to the Overworld. These were server calls with simulated players. They do not establish client rendering, player movement through a portal, or migration from a prototype save.

The [update guide](../configuration/upgrading.md#updating-to-0590) covers the changed ore bundle and the removed kiln integration.

## Find evidence

| Question                                                                      | Records                                                                       |
| ----------------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| Which source, assets, checksums, and hosted checks were delivered?            | [Release artifacts](verification/releases.md) and the published release below |
| Which settings owners, save/reopen, layout, and admission paths ran?          | [Settings and dependencies](verification/settings.md)                         |
| What was generated, saved, reopened, or protected?                            | [Generation and climate](verification/world-generation.md)                    |
| Which Prison generation, personal state, protection, and recovery checks ran? | [Prison qualification](verification/prison.md)                                |
| Which model, shader, cape, and renderer paths were observed?                  | [Rendering and animation](verification/rendering.md)                          |
| Which searches, targets, or delivery structures were exercised?               | [Navigation and delivery](verification/discovery.md)                          |
| Which equipment, canopy, and saved-item boundaries were covered?              | [Equipment](verification/equipment.md)                                        |
| Which crops, containers, processing, and harvesting paths ran?                | [Food and harvesting](verification/harvesting.md)                             |
| Which input, inventory, encounter, and other interactions ran?                | [Gameplay interactions](verification/gameplay.md)                             |

[Performance and session lifetime](verification/performance.md) records the focused world-close, climate, generated-resource, and configuration trials.

Records keep their original inputs and chronology. Later results can close a named delivery gate without rerunning every earlier feature. Private experiments and paused programs do not become shipped behavior merely because a newer release exists. Historical `.git/captures/` citations identify original evidence; they do not require new output there or guarantee that every disposable fixture remains available.

## Current implementation and release boundary

The island mining update passed the required build, both probe builds, 982 Compat tests, 28 Prison tests, and 61 tooling tests. On a separate merged save, a level-zero command source at Y44 reported B −34, S 246, deep targets Y1–22, and gold near Y81. The actual server dispatcher kept remote search, reporting, settings, and structure branches restricted and rejected the Nether lookup. All 33 requested chunks saved with lighting enabled. Readback preserved 5,856 ore positions, including 61 mining edits, and the minecart with its attached contraption.

The string review covered the English Compat, catwalk, and Prison catalogs, command routes, placeholders, and feedback. This does not establish every client layout or gameplay path. Earlier trials of the same ore profiles covered legacy and disabled policies. The [geometry guide](terrain/geometry.md#placed-ore-distribution) describes the bounds and reproduction procedure.

The earlier [December 20 batch-placement repair](verification/gameplay.md#batch-placement-context--december-20-2026) adds the optional EB 4.2 coordinate correction. Its server-handler and native preview-state/network controls do not qualify the rendered preview, the remaining #40 catwalk extension, or a public release.

The earlier [December 19 provider upgrade](verification/rendering.md#provider-upgrade-december-19-2026) and [Redstone GUI controls](verification/gameplay.md#redstone-link-gui-193) retain their local scope. Hosted/public delivery is recorded separately.

Release 0.54.0 combines the guarded Prison foundation, the native mod → host → feature settings catalog, and the selected optional-animation cleanup. [Release qualification](verification/releases.md#release-0540-qualification) separates its local/native checks from exact-source hosted artifact promotion. The rejected single-page prototype remains historical in [settings qualification](verification/settings.md#unpublished-0540-catalog); it is excluded from this release. Build identity and public delivery provenance come from the selected source and release manifest.

[Fishing records](verification/releases.md#fishing-phase-e-candidate) cover the arranged catch, recapture, measurement, collection, reload, opt-out, fresh-process, and server controls. [Furniture records](verification/gameplay.md#furniture-policy-startup-and-restart) cover startup/restart, configuration stability, and the exercised transformations. [Settings](verification/settings.md) and [rendering](verification/rendering.md) retain their original tested inputs and carry boundaries.

Initial fish profiles remain playtest estimates. Further fishing UI/UX and animation presentation are resting, and the independent world-runtime/Replay programs remain incomplete. Publication does not establish natural sky/void reachability, ecological or reward balance, every optional combination, remote latency, GPU behavior, or sustained cost.

## Combined first-release candidate

The unpublished `0.53.0-construction-dev.1` candidate combines the direct-source updates below with the two Carry On repairs and the Linear Bearing copied-material layer repair. Its runtime SHA-256 is `b554e46508aa2133caf915a9fb82fcd51d335ec4a3d6d8a03ffd415ca57810a9`. The final source passes 958 Java checks and 47 tooling checks; these are automated checks, separate from the native scopes below.

Original, enabled, and explicit-Off controls cover failed Carry On spawn/mount custody and passenger snapshots for bee/chicken placements. Separate actual placing-client and receiving-client controls cover movement and retirement, with an arranged opposite endpoint rather than simultaneous authenticated TCP clients. Paid cauldron/fire-charge actions, selected cake/lily state and costs, bubble behavior, potion depletion, and lantern contact retain their exact component evidence; final fitting and broader animation work remain deferred.

The five construction providers account for 90 block types, 87 items, and 42 model/core groups. Source coverage is broader than native coverage: final terrain submissions and inspected frames cover representative transparent/opaque, partial-shape, pipe, CT-neighbor, and Aeroworks frame/panel paths. Linear Bearing’s glass now uses copied-material render layers; matched explicit-Off controls restore its original placeholder artwork. A real Create bearing rotates and returns the selected specimen with exact saved material data, and the affected current Euphoria frames and resource reload complete. This does not qualify every kinetic renderer, state, moving backface fit, shader, or driver.

The pack’s four exports pass archive, embedded-asset, side, exact candidate, engine/bootstrap, and parent-resource checks. Shader Lab reproduces all three qualified outputs. This is local candidate delivery; hosted/public release and installed-instance updates remain separate. The reproduced SSRD opaque-wall visibility limitation below remains unresolved, and no absence of temporal flicker or performance claim follows from these checks.

## Direct-source successor candidate

The unpublished `0.53.0-direct-source-dev.2` runtime has SHA-256 `4b9471b2ad573f48b30b97c7efce974256c9d17779bc2bdc9841800083795e16`. It implements the [reviewed direct-source contracts](dependencies.md#direct-source-renderer-and-quest-updates) on Main based on `e42ce82d`. The required build passes 953 Java and 47 tool tests, including actual old/new Parachutist transformations, the selected Outline targets, admission/refusal cases, and native SSRD projection calculations. Those checks do not qualify every future admitted artifact.

One current-cohort client passed Complementary/Euphoria activation, shader disable, and reload through Colorwheel instancing. A later same-bench batch observed the exact assembled body near and beyond native render distance: its shader `far` changed from 32 to 512 and restored to 32, occlusion changed from 1 to 0, and sampled GL errors were zero. DH's observed draw and reconstruction matrices matched. An explicit native Sable loading ticket isolated rendering from ordinary world unloading; the ticket and body were retired. The external virtual light changed from 15 to 0 after withdrawal. The distant plate is too small and reticle-overlapped for a clear pixel-visibility claim; autonomous loading, terrain occlusion, every light-source family, Outline GPU effects, other GPUs, and cost remain outside this batch.

Native FTB Library 2101.1.39/Quests 2101.1.38 wrote a flat-world party and claim state, then Library/Quests 2101.1.41 reopened it in a new process. Party/progress and personal/team scopes, overflow delivery and native pickup, complete component-bearing reward stacks, and once-only claims matched. A full-cohort integrated client separately passed the original FTB modal close and creative screen/menu return, compiled all three registered Linear Bearing scenes, opened the translated Ponder UI, and closed it with zero sampled GL error. Embedded migration actors, integrated navigation, remote TCP interaction, and arbitrary reward-editor paths are distinct scopes.

Parachutist 1.2 passed fifteen arranged native responsive-deployment controls and three explicit-Off controls. The fixture uses real support blocks, a Curios test actor, and explicit actor tick counts. A separate integrated client used the original H callback and elapsed descent: the canopy fully opened, landed on actual supporting collision for eight stable grounded ticks, closed natively on both sides, retained health 20 and the named rig, and restored the prior equipment. This does not establish hardware input, remote latency, other canopy sources, or every equipment menu.

Additional native controls used the same common world and unchanged DEV.2 product. Outline completed 28 hand/armor/glint/light/configuration/reload/level/reconnect controls with zero sampled GL errors and no shadow-color writes; clear Off/On, mixed-hand, and armor images were inspected. Lamb illumination changed from 13.77 to zero under its native Off mode, although one source remained registered. Player data, Outline preferences, and chat visibility were restored. This is functional and sampled visual evidence, not a cost, hardware, all-shader, or all-light-source qualification.

Parachutist 1.1 wrote three named, dyed, component-bearing equipment records, including filled backpacks; a separate 1.2 process reopened them with exact component equality and unchanged source files. Body attachments remained usable, while legacy Chest/Back canopies stayed stored and inactive. A second original-input landing held Jump, observed the native flare reach its full travel of 24, released the key, landed with health 20, closed the canopy, and restored equipment. These are constructed-player persistence and integrated-client scopes, not authenticated TCP or a whole-save migration.

A separate SSRD scene exercised native chest and campfire details behind an opaque terrain wall, near and beyond native distance, with FOV 30 and 70. Four images were inspected: chest and smoke visibly penetrated the wall. This reproduces the known partial-shader visibility limitation; it does not qualify occlusion or absence of temporal zoom flicker. Balanced far/depth observations, sampled GL state, light withdrawal, and body/ticket retirement passed, and the temporary wall was restored. Keep this visibility limitation distinct from successful distance controls.

The successful graphical batch and its client both exited normally; the recorded PID was freshly absent before report/image review. Four original captures were inspected. Earlier fixture failures remain separate: obsolete SSRD map keys, an unsaved Iris setup, invalid JVM argument cleanup, unsupported fake-ground state, and unticketed body unloading are not counted as successful runs. Root, Replay Studio, and Shader Lab select the same candidate; these are source/export checks, not publication or installed-instance updates.

## Published maintenance baselines

| Release                                                                           | Main changes and evidence                                                                                                                                                                                                                                      |
| --------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| [0.53.0](verification/releases.md#published-0530)                                 | Direct-source dependency updates, Carry On custody/passenger repairs, and Linear Bearing copied-material layers; 958 Java/47 tools, all three hosted platforms, and six verified public assets. Native scope and known SSRD visibility limits remain explicit. |
| [0.52.0](verification/releases.md#published-0520)                                 | Furniture-policy startup/restart, five transformation targets on both physical sides, 944 Java/43 tooling checks, and six verified public assets. Wider machinery/recovery/balance remains playtest scope.                                                     |
| [0.51.0](verification/releases.md#published-0510)                                 | Fishing consolidation, reviewed dependency/shader changes, and the installed-metadata diagnostics correction; 942 Java/43 tooling checks and public artifact promotion. Earlier native results retain their tested versions.                                   |
| [0.49.1](https://github.com/inherent-design/skyweave-compat/releases/tag/v0.49.1) | Accessories/Sodium preview ON/OFF controls and twelve Easy Anvils server cases. The server cases use arranged native actors, not authenticated TCP or a physical client. Runtime SHA-256 `3b5fc74cd98ec93bbf30f0cdda1bcdbcdb0e866b62cc6d31ca388cb4824c70e2`.   |
| [0.49.0](verification/release-049.md)                                             | DH 3.4 migration, SSRD projection, macOS generic-renderer repair, and Veil modifier handling, with their reduced-cohort limits.                                                                                                                                |
| [0.48.0](https://github.com/inherent-design/skyweave-compat/releases/tag/v0.48.0) | Public-provider resolution, three-platform matching outputs, artifact promotion, checksums, and saved-settings controls. Runtime SHA-256 `9b0215ce349ca52eec8dfe09df461ecd78061f32c3b1101df8852bc636cabb20`.                                                   |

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

## Axiom solo modifier tap — development qualification

The development candidate on December 19, 2026 passed `check build probeJar clientProbeJar`: 939 Core and 103 Prison tests, with no failures, errors, or skips. The focused queue/selection checks cover native click acknowledgement, cancellation, repeats, burst overflow, absent/disabled/incompatible providers, and physical side. The bundled Prison module is unchanged.

Two disposable native Axiom 6.2.1 / Connector / Effortless clients used the authored options, 12 GiB maximum heap, and Generational ZGC. Explicit Off reproduced immediate held-Right-Shift opening and the context-modifier conflict. On loaded exactly two editor wrappers and passed solo release/repeat, keyboard/mouse chords in both orders, scroll, chat, focus, release-all, rebind/recovery, ordinary-key press behavior, native context/Alt ownership, and the actual editor frame. Both retained a temporary exact duplicate warning. Each client saved and exited normally, and its recorded process family retired.

These cases use original dispatch and natural Axiom ticks with fixture-controlled physical polling. They do not qualify every OS layout, full-pack interaction, Axiom editing operation, or dedicated-server editing protocol. The adaptation does not replace Axiom’s permission or editor action owner. [Input maintenance](input.md#axiom-editor-modifier-tap) describes the exact hook boundary and fallback.
