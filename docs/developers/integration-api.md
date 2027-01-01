# Integration surfaces

Use the declared files, resource schemas, commands, and loader metadata when composing Compat with a pack. Compat is an installable NeoForge mod, not a separately published general-purpose Java library. A Java class being public for a mixin, test, or shared implementation does not by itself establish an external ABI promise.

## Choose the owning surface

| Task                           | Surface and source owner                                     | Contract                                                                                                                                                 |
| ------------------------------ | ------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Select an adaptation           | `Feature`, `FeatureSettings`, and bootstrap `StartupInput`   | Known literal keys and boolean values; omission uses the declared default. Selection is captured before foreign classes resolve.                         |
| Admit installed providers      | `FeatureSelection` and `DependencyVersions`                  | Actual loader IDs/versions, physical side, prerequisite switches, and explicit opt-outs; exact build pins are separate from runtime admission.           |
| Tune an owned document         | `JsonSettings`, typed profile records, and their codecs      | Complete declared fields/domains, coupled validation, source revisions, and application timing. Do not write a partial JSON fragment as a complete file. |
| Bind an editor or command      | `ReformDocuments`, `NativePreferences`, and `SettingsReload` | Reuse the actual owner, validation, source/context checks, retained draft, and persistence/application result.                                           |
| Supply pack resources          | The owning adapter and `IntegrationPacks`                    | Feature-gated data/resources, declared identities, and any required content digests. Static pack data and runtime hooks have distinct owners.            |
| Read generation or search data | The owning terrain/query contract                            | Saved generation identity, immutable captured inputs, loaded-versus-stored coverage, request lifetime, and no implicit mutation or chunk generation.     |

Exact optional versions and qualifiers belong to [dependency admission](dependencies.md). User-facing defaults and controls belong to [configuration](../configuration.md). Do not infer broader compatibility from an artifact filename, source-level method match, or a passed unrelated fixture.

## Skylands provider boundary

Start with the saved generator and the player action. [FeatureSelection](../../src/main/java/design/inherent/skyweavecompat/FeatureSelection.java) allows selected shared services to use the regional provider. The presence of Skyweave alone never authorizes an island operation on every dimension. Keep the Sky Archipelago terrain writers on their own prerequisite.

| Request                         | Current source of truth                                                                                                                                                                                                                | What Compat may do                                                                                                                                             | What should stop the operation                                                                                                        |
| ------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| Find a main or a landing        | Skyweave publishes `skyweave:island_survey_v4`. [IslandAccess](../../src/main/java/design/inherent/skyweavecompat/terrain/IslandAccess.java) checks the binding                                                                        | Open on the level thread, read immutable results, then recheck actual support, collision and permissions in the receiving system                               | A stale handle, incomplete query or different member. A box cannot prove a landing                                                    |
| Plan a Prison court             | Skyweave reports origin, group and bounds. [RegionalPrison](../../src/main/java/design/inherent/skyweavecompat/prison/RegionalPrison.java) decides eligibility for Prison                                                              | Keep closed courts and connections, including at a retained dry site. Check return eligibility separately                                                      | A grouped or joined site stays closed. A current junction still needs a safe live destination                                         |
| Load an ore bundle              | Resource Patches supplies the files. [IntegrationPacks](../../src/main/java/design/inherent/skyweavecompat/IntegrationPacks.java) checks the shipped tree when admitting it                                                            | Expose the selected server data. Skyweave validates the effective rules and owns regional draws and writes                                                     | A mismatched bundled digest, duplicate placed root or incompatible saved policy. Keep the legacy placement code inactive on this path |
| Replace a structure             | [YungReplacements](../../src/main/java/design/inherent/skyweavecompat/terrain/structure/YungReplacements.java) reads registered common settings for installed providers. Skyweave consumes `skyweave_compat:structure_replacements_v2` | Report the version, target and switch. Bind search to the admitted family and keep the [village processor](terrain/structures.md#regional-village-soil) scoped | An unknown switch, extra winner or incomplete family cannot silently suppress a valid start                                           |
| Sample weather or an appearance | [RegionalWeather](../../src/main/java/design/inherent/skyweavecompat/climate/RegionalWeather.java) receives Skyweave's climate query and Deep Dark supplier                                                                            | Project the right coordinates, scope weather calculation and forward the visual weight through [Iris](rendering/shader-assembly.md#island-appearance)          | Never substitute plot storage coordinates or a biome name. Missing appearance provider yields zero                                    |
| Change scheduling or distance   | The server owns chunks. Skyweave supplies supported terrain products. DH owns its cache and renderer                                                                                                                                   | Keep [cache and close handling](lod.md), C2ME search prerequisites and [lighting](lighting.md) on their qualified paths                                        | Preserve reservations and task lifetimes. Reject a second unload owner with C2ME. A distant image gives no interaction rights         |

For a sky report, check the camera weight before changing a shader. [IslandShaderEnvironmentMixin](../../src/main/java/design/inherent/skyweavecompat/mixin/client/IslandShaderEnvironmentMixin.java) exposes the Skyweave value through Iris as `skyweaveDeepDark` once per frame. A correct value with a bright cloud points to a different stage from a missing value. Check Shader Lab's selected archive, the cloud light, and the fog pass separately. Compare a clear view, immersion, a resource reload, and departure. Preserve the player's shader choice.

For an update, first establish the stock Minecraft behavior and [the regional consumer](terrain.md#regional-consumers). Then read the paired Skyweave checkout's `docs/development/gameplay-intake.md` and the pack's `docs/developers/skylands-intake.md`. Trace one affected writer and one unaffected path. Check both a matching regional level and a foreign generator. When moving a decision, compare answers before dispatch and remove the old writer in the same adoption.

[ResourceProviders](../../src/main/java/design/inherent/skyweavecompat/terrain/ResourceProviders.java) supplies `skyweave_compat:ore_inputs_v1`. It captures installed configuration and modifier identities at the registry boundary. Check absent and disabled providers separately. Skyweave selects a policy namespace, validates the effective chain and owns the final draw. Do not add a second mixin into Skyweave to bypass this interface.

## Set a startup override

This is a complete valid feature-file example with one explicit override; omitted keys retain their declared defaults:

```properties
# config/skyweave/skyweave_compat-features.properties
navigation.wayfinder=false
```

The file uses regular UTF-8 input and the bootstrap's size/duplicate/key checks. Only literal `true` and `false` are accepted. Unknown or retired keys refuse instead of becoming aliases. Restart the full process after changing it; saving cannot unload a selected mixin or retroactively change the running selection.

## Add or update an adapter

1. Inspect the actual target binary and its caller, effect, lifetime, and failure behavior. Record the exact build artifact/hash and the runtime contract it justifies.
2. Declare an independent feature key, default, dependency/side/prerequisite selection, and required target hooks. Keep disabled or absent providers unresolved. Required base libraries remain mandatory.
3. Keep game-independent logic separate from native adapters. Mutation, authority, source identity, resource cleanup, and per-call accounting stay with their actual owners. Preserve foreign continuation and original exceptions unless the selected contract explicitly changes them.
4. Add configuration catalog/translation entries through the existing binding. Aliases and auxiliary views share one owner and draft. Captions must not redefine keys, values, validation, permissions, or application timing.
5. Verify the affected baseline, negative, opt-out, missing-provider, and physical-side cases. Use native effect and persistence controls where the boundary requires them; record unrun or unsupported cases.

[Adapter maintenance](adapters.md) owns existing seams and retirement conditions. [Configuration binding](configuration.md) owns document APIs and source/application coordination. [Testing](testing.md) owns executable fixtures. The presence of a design or source declaration is not runtime acceptance.

## Preserve compatibility

Changes to serialized IDs, packet meaning, saved-world identity, config schema, or admitted provider semantics are contract changes, not wording cleanups. Inspect actual consumers and migration paths before changing them. Keep routine captions separate from stable codes and interpolation arguments. Use the existing typed facts for UI, commands, logs, and results rather than interpreting translated text.

When examples cannot be executed safely, record source inspection as the limit. A related compiled test does not prove a pasted example is complete. Documentation work must not manufacture another runtime owner or public API to hide an implementation inconsistency.
