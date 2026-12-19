# Configuration bindings

Use this guide when adding a settings owner or changing its UI, validation, persistence, or application behavior. [Operator configuration](../configuration.md) owns filenames and usage; [interface writing](interface.md) owns captions, disclosure, and composition.

<a id="owned-sources"></a>

## Choose the source owner

Reuse the existing owner for every placement of a document. Aliases, information panels, and shortcuts share its draft, history, source checks, and save path. The following bindings have different authority and application boundaries.

| Consumer                  | Source and effect owner                                                                                  |
| ------------------------- | -------------------------------------------------------------------------------------------------------- |
| `StartupFeatureForm`      | Existing properties, explicit false and omitted defaults; immutable loader selection; next-process saves |
| `JsonPreferences`         | Existing admitted JSON profiles, staged for their declared startup, world or reload boundary             |
| `TerrainProfileForms`     | Exact generation/shape definitions and their required complete-pair review                               |
| `NativePreferences`       | Actual loaded NeoForge CLIENT or local COMMON configuration; native serializer and callbacks             |
| `HoofprintPreferences`    | Local map settings with actual immutable live publication and map-cache refresh                          |
| `IntegratedSettings.form` | The current native singleplayer host and its actual registered policy                                    |
| `ClientKeyBindings`       | Compat's registered keys in native Minecraft Options; no additional key registrar or file                |
| `ShaderOperation`         | Existing shader assembly and Iris reload through a bounded identified operation                          |

<a id="contexts-and-navigation"></a>

## Declare the workspace and fields

### Workspace and document lifetime

`ClientConfiguration` registers one native Configure entry. The existing workspace and navigation tree organize mod → host → feature/settings routes. Original form placements retain the Preferences, Fixes, Tuning, and Shader recipes split. The shared library owns responsive composition, measured rows, native fields, search, focus, Information, review, conflict handling, and scoped document actions; no parallel browser or custom inline field mount is used.

The This world destination explains which policies can be edited on a running singleplayer server. It remains visible when unavailable and shows the actual missing-world or permission reason. Its guarded action opens an independent world-policy workflow through re:form's managed child handoff. Local and running-world definitions can share their logical IDs without combining their sources or permissions. The parent installation draft stays open; deliberately closing the world editor follows its own unsaved-changes confirmation and ends that child editing session. Remote administration retains native operator commands; no client forms protocol is introduced.

`IntegrationCatalog` declares one primary host and participating umbrella mod for each compiled feature, plus all participants for global search. Pack-identity targets lead the mod ordering. Classpath-owned metadata never registers features or resolves optional classes; conditional umbrellas remain discoverable when their named mod is absent. Client, Server, and World are navigation concerns, independent of physical side, saved source, and editing authority.

`SettingsCatalog` retains stable source identities, field meaning, timing, and related configuration owners. Each adaptation has one native field alias under its metadata-declared mod and host. Files retain their original form routes; local preference files belong under Client while shared defaults follow their original integration concern. Native rendering preferences use their declared per-field owners, so Island Sky and Iris keep their distinct placements within one rendering document. Controls, file status, shader actions, and the guarded running-world entry retain their actual owners and effects. There is no second document inventory or copied editor.

re:form owns forms, search, filters, focus, native text interaction, retained navigation, review and conflict workflows. Compat contributes labels and relations through `SettingsPresentation`, using existing translations, schema metadata and native spec comments. Field availability explains inactive hooks. Cloud-mode dependencies retain inactive values; changing their visibility does not mutate the document. Numeric units, exact input, bounded probability sliders, collections and native keybindings use shared controls. Do not introduce another widget draft or save path for an auxiliary view.

`ClientWorkflowLayout.Section` frames the actual composed fields with their purpose and mod caption. Whole-document boxes retain the document title, with the mod and purpose in their eyebrow. It is independent of the navigation category and the underlying document. Features under different mod umbrellas still edit the same startup document; Iris and Island Sky projections still share the native rendering owner. Section identities must not become new storage routes, permission contexts, or persistence lanes.

**Document actions…** opens a shared body inside the retained workspace for the current whole document, including fields outside the selected section. Its actions reuse the retained editor and source guard. Preserve that scope when declaring restore-loaded, defaults, reload, import, undo, and redo labels; a section box does not make these operations section-local. An action returns to its retained owner or the action's guarded review/confirmation body. Standalone and genuinely foreign owners retain their explicit auxiliary hosts.

### Field text, domains, and layout

`SettingsLayout` derives labelled groups from existing `SettingSpec.group` metadata, qualified by the field's parent. Only explicitly declared relationships share a row; independent work budgets remain separate controls. It declares bounded sibling rows and labelled boxes through re:form's `FormLayout`; measurement, wrapping, stacking, hit testing, and focus stay in the library. Genuine ordered ranges retain `SettingsCatalog.ranges` and do not receive duplicate related rows. A group of four variant weights uses two related pairs, without adding an ordering constraint. Native category paths supply boxes only: a shared category is insufficient evidence for paired fields. Keep collections in their shared collection editor. Test these declarations against both expanded-map definitions and the exact typed terrain definitions before changing group metadata.

Field purpose appears once, through the field catalog; individual placements do not repeat it above the same control. Inactive-adaptation context appears beside the document. Structured entry facts retain application timing, physical applicability, and field-specific requirements; additional native notices remain supplemental help. A translated purpose cannot erase owner facts. Running-server forms use live-owner presentation rather than next-server-default timing. Preserve these distinctions when adding aliases or resource-pack translations.

`StartupFeatureForm` declares one root section on the shared re:form binding. Native field translations under `skyweave_compat:settings/features/fields/<key>` and `.help` supply each caption and searchable purpose without making each field a structural section. `AdaptationInformation` retains the selected field's running state, inactive reason, dependency versions, and restart facts through its information action. `SettingsPresentation` uses `FormPresentation.FieldText` for JSON and native-field captions; dynamic inactive state stays out of static translations. Dotted feature keys remain one real field key; presentation metadata must not split them into invented storage paths. All placements retain the original startup owner, draft, omission semantics, and save route.

`SettingsCatalog.dependencies` declares inspected JSON availability, and `ranges` contributes genuine paired endpoints. Inactive fields retain their values and full owner validation. Ocean variant weights and spire controls are not blanket-disabled with ocean edge treatments because native consumers use them independently. Numeric display declares stored probability versus percent and nominal 20-tick seconds explicitly; it preserves exact stored numbers and does not promise wall-clock durations.

`ReformDocuments.scalarType` supplies the same shared numeric domain and presentation to map and typed-record definitions. Positive-only activation and climate depth use an open zero endpoint; neither the interaction step nor a slider grid becomes a surrogate minimum. Dimensionless numbers also retain their declared increments. The existing field-meaning catalog declares cooldown zero as Off and opening-zoom zero as Use GUI scale through `NumericDisplay.Caption`. Shared controls and captured information/review projections format these meanings; exact entry, exports, files, and runtime values remain numeric. Complete constructor and paired-profile validation still run after leaf admission.

### Registry suggestions

`SettingsReferences` marks advisory block, biome, biome-tag, and map identities in both map and typed definitions. `SettingsReferenceSources` captures bounded current client registries on the owner thread, builds immutable indices on the shared worker, and refreshes at tag/connection boundaries or deliberate reopening. Tags carry actual match counts, including resolved-empty tags. Unknown or unavailable sources do not invalidate portable optional IDs. Failed or superseded captures publish no partial index, and failures retain an unavailable explanation. BlueMap's dedicated-server map registry is unavailable to a local client editor; no invented client lookup or remote authority fills that gap.

### Inspection and staged editing

Shared game APIs use `design.inherent.reform.minecraft`; actual NeoForge registration and native configuration adapters remain in `design.inherent.reform.neoforge`. `AdaptationInformation` contributes the field's purpose, running selection, loaded and draft choices, last observed next-launch choice, fallback, dependencies and related settings. The workspace retains the same draft while its information panel or technical disclosure is open. Omitted keys, explicit false and unavailable dependencies remain distinct observations.

`SettingsFiles` contributes explicit read-only status and OS-open actions for declared local files. The folder action opens Compat's `config/skyweave` directory; individual delegated files retain their actual native locations. Missing paths refuse without creating them. An OS-open receipt reports that a request was submitted, not that an external application displayed the file. Rendering never reads these files; inspection does not save, reload or apply settings.

Owned JSON definitions remain available for staged future-launch editing while their adaptation is inactive. This does not admit foreign codecs or native registrations. Each field retains its declared save/application timing; disabling an adaptation and making a sub-option inactive remain distinct observations. Generation and shape defaults still require their complete paired review.

<a id="setting-facts"></a>

## Facts, status, and failure recovery

`SettingsEntryMetadata` derives applicability and application facts from `SettingsCatalog`. Retain immediate, new-world, mixed, and unverified timing: the coarse `OWNER_MANAGED` effect cannot reconstruct those distinctions. A requirement does not certify that a saved choice is effective; a running world is an editing context, not another physical side.

[Interface writing](interface.md) owns the presentation conventions. The local workspace keeps an empty subtitle and quiet facts by default. The library-owned Document actions preference can label those facts without changing an application file.

`AdaptationInformation` attaches `FormEntryFacts` to its existing Information provider. Dependency detail comes from `FeatureSelection.describeDependency`, so feature-specific reviewed alternatives match admission rather than a generic provider baseline. The original cached editor view supplies draft and last-observed saved choices; immutable startup observations supply loaded and running state. Unsaved edits, saved choices awaiting restart, deliberate Off, and unavailable optional dependencies remain distinct. A running adapter needs no invented warning. Essential facts and persistent status appear below the entry; the detailed Information sidebar and compact-screen behavior stay in place. Hover and narration reuse the same facts without retargeting the sidebar. Provider failures retain their cause through the library's persistent local failure surface; they do not become validation errors or prevent an authorized opt-out. No new writer, application path, dependency activation, or runtime unload is introduced.

Unavailable whole-document navigation uses the shared workflow recovery surface. Diagnostics and an explicitly admitted Retry stay in the same workflow without manufacturing an editor, defaults, or READY availability. After external source repair, Retry opens the original retained owner. Compat consumes that shared path directly; it does not dismiss the recovery body based on an UNAVAILABLE navigation result or introduce a parallel editor. The exact build provider, stable runtime floor/ceiling, and any explicitly reviewed private exception are declared in `gradle.properties`. A numeric loader interval alone does not admit an unreviewed development version.

## Author schemas and forms

`ReformDocuments` and `ReformJsonStore` bind one canonical `Schema` to each original codec, complete validator, default value, and source identity. Use schema-bound `FieldRef` values for explicit controls. The role facade `ClientReform` distinguishes `startupChoices`, `stagedSettings`, local `preferences`, and `worldDefaults`; their observations are loaded selection, saved values, active publication, and saved new-world defaults respectively. Retain native configuration adapters and integrated-world policy rather than creating another owner for their files.

Author `FormSpec` against that same schema. Hoofprint's typed numeric sections retain the complete minimum/maximum relationship, opening-zoom zero sentinel, and independent scroll factor. Zero uses the GUI scale only when no remembered map view exists, then clamps it to the configured bounds. Exact input, accepted precision, and stored values remain authoritative. Structural profiles and collections keep their complete shared editors; a focused scalar helper must borrow the same editor rather than establish another draft or Save path.

### Preserve existing data

A library API migration does not rename files or keys, change codecs/defaults, add a JSON envelope, or advance a stored schema. Keep existing no-write opens, unchanged source bytes, deferred missing files, and explicit false startup choices. New-world defaults do not migrate existing terrain or replace `skyweave-generation.json`; the generation guard remains authoritative.

Introduce a finite `SchemaHistory` only for an actual reviewed stored-data change. Inspect and preview through the original owner, retain a verified recovery point, and commit conditionally. Invalid or unavailable data retains its cause and bytes. After an uncertain write, reconcile the original operation before retrying; report confirmed persistence and application separately. Installed consumer updates require a coherent provider/consumer cohort and separately selected instance operations, not an implicit conversion on opening Configure.

## Validate and persist owned files

`JsonSettings.Definition` and the runtime codecs remain authoritative. `ReformJsonStore` derives typed map definitions from their declared fields or accepts an exact typed record definition. It validates original input with the existing full domain parser, then applies supported normalization only to the draft. Opening and no-op saving retain original bytes. A changed save preserves CRLF when present and validates the serialized candidate before persistence. Unsupported missing/unknown fields remain errors. An accepted older schema does not imply that its generation identity can open a current world.

`ConfigJson` provides strict object and text-array input independently of any editor. `ProfileJson.object`, terrain/city readers and transparency profiles use it. Preserve duplicate-key rejection, depth limits and exact scalar parsing when changing this seam. `ConfigFile` supplies bounded UTF-8, regular-file and trusted-path checks for runtime loaders. re:form's owned storage handles editing-source revisions, conditional persistence and readback. No render, generation or map callback reads an editor or file per frame.

Nested record parsing qualifies annotation failures with their full source paths. `ReformDocuments` keeps the shared typed decoder and snapshot policy; when an owned record constructor refuses a coupled rule, its decode adapter reuses the complete original JSON parser to recover declared primary/related field issues. It retains generic structural failures when no attributable owner issue exists. This adds no second domain validator or persistence path.

The startup document's bulk default candidate uses this process's loaded choices. This keeps the definition valid when an explicit false admits an unsupported optional target; substituting all omitted-key fallbacks could make the entire owner unavailable. Individual field defaults still mean key omission and use `Feature.defaultEnabled`, subject to complete admission validation. Preserve the distinction in action labels, help and tests; restoring loaded choices is not restoring the original file bytes.

Consumer tests exercise shipped re:form owners and the actual Compat codecs, specifications, and dependency rules. Shared editor/session/presentation mechanics belong to re:form; do not retain a second backend here for comparison. `verify_package.py` rejects retired class names and normal probe/upstream leakage. Historical behavior comparisons use pinned packaged artifacts, with source and runtime qualifications kept separate.

Workflow placements use the 0.9 `FormSelection` API. Whole-document placements select `All`, and existing field aliases select `Subtree`; grouped mod → host → feature navigation remains unchanged. Richer page composition is available upstream but is not selected by this migration.

## Native configuration

`NativeFields` inspects actual `ModConfigSpec` bindings without reading a file. `NativePreferences` waits for registrations, then binds each admitted local CLIENT/COMMON owner before client setup. It reuses one cached `ClientRegisteredSettings` across forms and shortcuts. Remote SERVER caches and caller-selected paths are outside this adapter.

Foreign delegation is explicit. `NativeSettingsPolicy` pins Redstone Link GUI's CLIENT/COMMON fields and all supported Dynamic Waters COMMON fields by actual mod ID, version, filename, type and field path. Compat's navigation route remains independent of the native document ID. Native defaults, kinds, choices, ranges and mandatory restart declarations remain authoritative. Unsupported fields or versions fail admission; an absent or disabled integration does not resolve its target. Collection types are declared rather than inferred from an empty native list.

A native file-watch reload can replace the loaded registration context after a successful save. A later save from its earlier capture must refuse, even when the saved values are equal. **Reload saved** preserves a dirty draft and opens conflict review; resolving the chosen values does not save them. Keep the context check and separate submission rather than silently discarding or retrying a draft.

Whole-document validation is additional to native per-field checks. Sky Villages reuses `NeighborRule.Settings` so individually valid minimum/maximum gaps cannot bypass their coupled rule. `ReformDocuments.invalid` preserves structured primary and related field issues. Do not infer attribution from English exception text.

`SettingsCatalog` declares consumer timing. Dynamic Waters generation enters saved water identity; flow, visuals and audio have their inspected native readers, menu creation uses a new view, welcome text uses the next join, and the Tectonic option has a config-load effect on another mod's settings. Native save/readback does not certify arbitrary downstream effects or make callbacks transactional. Sky Villages values are captured by `NeighborConfig.beginServer` and belong to fresh-world identity. Preserve stronger native game/world restart requirements.

Journal-local buttons borrow a caller-closed `DocumentActions` actor from the same native binding. They serialize through its persistence lane, await its receipt and retain errors. Busy buttons cannot submit another action. A source change conflicts with an existing GUI draft; shortcuts do not copy that draft, write an independent file or bypass native validation.

## Reviews and application

`ProfileEditPlan.review` owns generation/shape compatibility. Both exact definitions participate even when one is clean or hidden. It validates the complete proposed pair and chooses a write order whose saved prefixes remain valid. re:form's required scope supplies fresh source checks before each effect, including after an earlier unrelated save. Expected state advances only after observed readback. A proposal with no safe order is refused before persistence. This is bounded conditional coordination, not cross-process atomicity or rollback over an external writer.

Saved bytes, staged requirements, effective values and failures are separate observations. Local startup/new-world/default files use staged owners without a runtime publication or apply-only operation. Hoofprint uses an actual live owner. Native registered configuration reports its native persistence and requirements. A successful save is not generic gameplay-application evidence. Unknown readback requires reconciliation; partial results keep their actual per-document outcomes and newer edits.

Hoofprint publishes its complete client preference immediately. Its existing map consumer refreshes range and scroll behavior, while opening zoom applies only without a remembered view. Keep that view-specific timing in field facts and help; do not declare it as unfinished preference publication or infer that an existing map was reopened.

`PolicyDefinitions` supplies the exact Wayfinder/search definitions to server registration and integrated forms. `SettingsReload` binds their existing server-thread `SettingsPolicy` through `ServerSettings` and a verified live application. Native command branches and reload aliases share those owners. Authority is checked from the actual command source or current integrated player, connection, level and permission at execution. Stopped/replaced hosts and revoked permissions cannot reuse earlier admission. Save-success/apply-failure remains distinct, and apply-only retry uses qualified saved bytes without repeating the write.

Locator algorithms remain separate from settings infrastructure. `SearchRecipient`, `SearchReport` and shared work budgets bind replies, pages and cancellation to real requests and connections. [Wayfinder development](wayfinder.md) owns those semantics and their native lifecycle checks.

## Runtime consumers

`RenderingPreferences` retains one admitted native CLIENT spec. Island cloud height, void visuals and world-text hooks read its current native values. Cloud bounds use the pinned dimension codec domain, preserve the no-cloud sentinel and retain vanilla mesh invalidation. Text-display and nametag lighting/shadow hooks keep independent choices and native Iris pass/reset ordering. Shader cloud geometry remains outside native cloud-height authority.

`HoofprintPreferences.current()` projects the shared owner's immutable view on the client thread. The map refreshes bounds and step without disk access, clamps an existing scale and retains center/dimension. Initial zoom applies only when there is no remembered connection view. File inspection never replaces runtime state.

`ShaderOperation` calls the existing recipe assembler and `Iris.reload` on the render thread. It retains bounded busy/success/failure outcomes and permits an explicit retry. Failures do not claim rollback of already generated resources. Optional shader classes are reached only after their startup integration is admitted.

## Early startup selection

Grassrise selects its rendering backend before ordinary Mixin plugins can adapt it. An owned nested loader library supplies a standard NeoForge `ICoreMod` service. It selects the adapted backend for reviewed Sodium 0.8.14 beta.3, 0.8.14, and 0.8.15 from installed metadata, physical side, and the canonical `grassrise.sodium_backend` value before resolving foreign classes. The original Sodium 0.8.13 route needs no transformer. Shader ABI targets require the exact supported Iris version; ordinary Grassrise lighting does not require Iris. `grassrise.shader_recipes` independently owns generated shader identities and needs the adapted backend on those ported Sodium APIs, including their stable releases.

The early service uses a generated copy of `FeatureSettings.defaults()`, the shared strict properties parser, bounded UTF-8 reader, and location policy. Capturing this snapshot does not create files or directories. Actual startup consumes the same immutable interpretation and publishes missing defaults through `CREATE_NEW`, retaining the existing village opt-out seed. An edited source or changed seed refuses mixed startup without replacing the authored file. Editors continue to read their current document and never consume the frozen startup snapshot. Keep the generated and runtime catalogs identical, including explicit false selections.

## Dependency changes

For a new or updated owner, reconcile `SettingsCatalog`, `ConfigLocations`, the actual codec/spec, declared fields, application timing, feature gate and package metadata together. Inspect native consumers and callbacks before altering timing. Recheck Dynamic Waters field/list-reference behavior and its Tectonic side effect, Redstone Link's exact registrations, Sky Villages' captured values, Iris pass ordering, and native key Options serialization when their dependencies change.

Keep `SettingsInventoryTest` complete over current JSON, properties and pinned native definitions. Native metadata inventories describe kinds and inspected readers; they do not establish live behavior. Qualify the changed binding through an actual Configure or command path, saved revision, real callback/consumer and relevant absent/disabled/wrong-version controls. Re-run the generation guard for saved-world boundaries. [Testing](testing.md) owns invocations; [verification](verification/settings.md#settings-workspace-earlier-02-migration-evidence) owns the earlier workspace migration evidence, and [dependency admission](dependencies.md) owns the maintained API-family boundary. Earlier verification sections retain their original artifacts and scopes.
