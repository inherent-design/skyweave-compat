# Shader assembly and generated identities

[Rendering overview](../rendering.md) · [Fixture instructions](../testing/rendering.md)

These contracts apply only to admitted physical-client integrations. Keep each switch, dependency, resource, and lifecycle boundary independent; dedicated servers must not resolve client targets. [Verification](../verification.md) records the actual executed combinations and their limits.

## Island appearance

Recipe assembly produces an archive. A frame needs a second handoff. When `iris.island_environment` is active, [IslandShaderEnvironmentMixin](../../../src/main/java/design/inherent/skyweavecompat/mixin/client/IslandShaderEnvironmentMixin.java) registers per-frame uniforms. [RegionalWeather](../../../src/main/java/design/inherent/skyweavecompat/climate/RegionalWeather.java) accepts one appearance supplier from Skyweave. It returns zero for `skyweaveDeepDark` when the provider is absent. Keep `skyweaveWorld`, `skyweaveVoidVisuals` and `skyweaveOpenSky` separate from that weight.

The pack owns its Shader Lab recipes and pinned inputs. The lab and [ShaderAssembly](../../../src/main/java/design/inherent/skyweavecompat/client/ShaderAssembly.java) use the same [file engine](../../../src/main/java/design/inherent/skyweavecompat/shader/ShaderEngine.java). A valid shader with no island hook retains its own sky. A failed admitted recipe follows [ShaderAssemblyMixin](../../../src/main/java/design/inherent/skyweavecompat/mixin/client/ShaderAssemblyMixin.java) before Iris opens the selected output. Preserve the failure and never replace it with a similarly named archive.

For the proposed shared sample, Skyweave would resolve the camera once. Compat would read immutable channels for the admitted shader. Until that provider exists the current scalar getter remains stateful. During review, check the selected renderer, supplied value and resulting pixels independently. Include a reconnect, foreign level, resource reload, moving camera and shader switch. Never enable a second sky layer or change the player's choice to hide an unsupported effect.

## Shader assembly

`rendering.shader_patches` is a default-on physical-client adaptation for the reviewed Iris runtime. Without recipes it performs no assembly. Recipes live in `config/skyweave/shaders/recipes/`; the file-only engine is also exposed through `ShaderCli` for authoring builds. It requires Java 21 and Gson already supplied by Minecraft. No Python, shell hook, source compiler or launcher integration runs on recipients.

`ShaderAssemblyMixin` prepares outputs at the beginning of Iris `loadShaderpack`, before the selected archive opens. Native `reload` closes its ZIP filesystem and pipeline first. The configuration screen's **Rebuild shaders** action uses that reload path; it does not overwrite an archive held by the active pipeline. Unsupported recipes fail individually. If the selected recipe fails, Iris does not load its old or unpatched file; other shader selections remain usable.

For an enabled Euphoria recipe and the exact supported Euphoria Patcher version, three additional hooks prepare files before its constructor starts scanning, recognize receipt-verified Unbound output in its existing detection result, and prevent `BootShaderModificator` from rewriting an owned archive. Native runtime uniforms and unrelated user shaders remain with Euphoria. Its normal watcher is not disabled. Colorwheel Patcher supplies an overlay input outside `mods/` and therefore starts no competing patcher. Colorwheel itself remains a runtime mod.

### Recipes and ownership

Schema 1 defines `id`, `version`, `output`, `base`, `inputs`, ordered `steps`, optional `enabled`, exact runtime `requires`, a qualified payload-tree `expected` digest, and optional `settings`. Disabled recipes do not read inputs or constrain runtime versions. Inputs specify an instance-relative path and SHA-256. They may read verified archives from `shader-inputs/` or runtime JARs from `mods/`.

Recipes admit at most 64 ordered steps, 12 inputs, and 16 independently named outputs per workspace. Engine revision 6 admits the separately hash-qualified Euphoria 1.11.6, 1.11.7, and 1.11.8 engines for Complementary r5.10.1; the expanded step bound does not grant arbitrary execution. Supported steps are deliberately bounded:

- `overlay`: read an input archive or its named `member`; require the preceding payload-tree `before` digest, then overlay only `shaders/` files.
- `euphoria-1.11.6`, `euphoria-1.11.7`, and `euphoria-1.11.8`: require `before`, preserve the base directory layout, normalize the style, call the digest-qualified public ShaderPatcher API and restore Unbound style. The patch library validates both TAR identities. The step must match that executable’s exact reviewed version; a recipe digest cannot authorize another executable. Recipes cannot select a Java class or another executable engine.
- `text`: require a file SHA-256, an exact `find` occurrence `count`, and `replace`. An empty find creates an absent file. Targets are shader sources or the two Skyweave provenance files. Unknown operations and fields stop the recipe.

The recipe owns patch versions and ordered source corrections. SHA-256 checks on Create's input JAR qualify the material assumptions; the shader lab additionally rechecks texture bindings and alpha classification. Changing resource-pack window textures requires material review even when Create's JAR itself is unchanged.

Empack owns source inputs and authored recipes. The runner owns its recorded ZIPs in `shaderpacks/`, plus intermediates and receipts in `.cache/skyweave-shaders/`. It never moves managed inputs, edits unrelated packs or overwrites user presets. Only finished shaders enter Iris's list. Original shader and patcher binaries are not bundled in Compat.

An instance lock serializes assembly. Sorted stored ZIP entries and fixed timestamps make authoring and recipient bytes reproducible. The key includes canonical recipe contents, actual verified input digests and engine revision; exact requirements are part of that recipe. Cached outputs are checked against their receipt. Missing or corrupt outputs can be restored from the verified cache. A forced rebuild still uses the same verification. A failed build keeps the last verified bytes; those bytes are eligible only under the current key and qualified environment.

Publication uses temporary files and atomic replacement, with a pending receipt for recovery between output and receipt publication. A name collision without an ownership record is an error. A corrupt receipt is not authority to remove files. Completed output-name changes retire only a previously recorded, unchanged ZIP. `settings.compatible` permits copying a previous preset only when the destination has none or matches an explicitly recorded `settings.seedSha256`; optional `settings.renames` maps exact option names. Iris selection normally moves only from the previous output of that recipe. For first adoption, `settings.fromInput` names a verified recipe input; migration additionally requires an exact matching playable archive still present in `shaderpacks/`. A missing or user-modified old archive does not grant migration authority. If installation already removed that archive, select the generated output once in Iris. The input is never retired by this migration. Enablement and other selections are preserved. Keep instance-local cache directories when moving the installation if its generated shaders should remain runner-managed.

### Updating

Recheck Iris initial load, archive closing and reload call paths. For Euphoria, inspect constructor ordering, `ShaderDetector`'s result fields, style detection, watcher behavior, `BootShaderModificator`, shaded TAR normalization and BSDIFF API. The reviewed engine JAR digest is a code allowlist, separate from recipe input hashes. Updating it requires code review and a new handler qualification.

Recheck Colorwheel's embedded overlay/configuration and shader version, qualify Create texture bindings and render layers, update source/text preconditions and expected payload hashes, then compare authoring/runtime output bytes. Increment the engine revision when handler behavior changes; increment the independent Skyweave patch version when its authored behavior changes. Retire a correction only after the chosen upstream release covers it. Shader redistribution terms remain separate from technical patch generation.

## Grassrise generated shader identities

`grassrise.shader_recipes` is a separate optional client bridge for Grassrise 2.0.0, the reviewed Iris and Sodium runtime contracts. It admits only the qualified BSL/Colorwheel, Complementary Unbound/Euphoria, and Photon recipient-generated outputs. Shader filenames and upstream transformation guards stay unchanged. The exact supported release tuples live in `GrassriseRecipes`. An enabled recipe, its known base and payload identities, the runner receipt, and exact generated archive bytes must agree. New recipe outputs require explicit qualification and an updated admission table.

Admission is rebuilt once when Iris loads a shader pack and cleared when its pipeline is destroyed. Quad encoding reads the retained identity without filesystem work. Grassrise retains its resource/runtime guards, exact decoder and topology checks, successful-transform activation, and ownership of its blade marker and shader edits. Unsupported or modified outputs fall back to native behavior. Reload, including a same-family reload, clears prior activation before another successful transform.

The exact Photon output leaves grass blocks on material zero. The bridge extends Grassrise's native default-material rule only for that verified output, after the native Photon shadow adapter activates. Grassrise's own specular normalization and marker masking remain authoritative. This does not add blade geometry to Sable's separate renderer or establish driver support and visual/performance parity on every GPU.
