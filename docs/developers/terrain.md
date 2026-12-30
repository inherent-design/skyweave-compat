# Island generation

The regional intake uses `skyweave:islands`. Skyweave owns its terrain, structure plans, and geological frame. Compat supplies the [regional village soil processor](terrain/structures.md#regional-village-soil) without enabling the Archipelago planner. The Archipelago settings below apply only to the older preset.

### Regional consumers

Use the [provider map](integration-api.md#skylands-provider-boundary) to trace the selected survey, structure switches, ore data, weather and shader handoffs before adding a patch.

The generator codec selects delivery service in the Overworld. Route distance stays horizontal. Structure search still requires endpoint chunk management, including its ticket accessors even when Wayfinder is off. A Sky Village retry checks a loaded start, then uses the native dry-surface rule within eight blocks. Other dimensions keep the original route code.

The synchronized `skyweave:islands` dimension type selects sky and pressure. Resource Patches selects a dedicated cloud effects provider. Sable keeps the existing pressure curve and honors a higher-priority world override. For weather, `skyweave:weather_v1` scopes the original Iris or snow calculation to the generator’s snapshot. `skyweave_compat:parent_temperature_v1` projects a moving plot on its owning thread. Neither service carries a level into another call.

On a dedicated server BlueMap checks both the regional generator and dimension type. It retains its configured map allowlist, save-folder check, and viewer bundle check. Only the older terrain path consults `skyweave-generation.json`.

Open `IslandAccess` on the server thread for a matching regional Overworld. The `skyweave:island_survey_v4` provider supplies immutable answers on workers. Recheck the generator binding, level, and recipient before acting. A refused or expired request gives no evidence of absence. A main’s transformed bounds are a search aid. Match the exact support at the requested X, feet Y, and Z to the same generation, cluster, and member. A fringe cannot stand in for its parent.

Revision 88 pairs the v2 survey with Prison’s court-2 binding. Spacing and new Stack proposals can change the main or move a companion at the same seed. Reopen the current provider and resolve the member again after changing the recipe. Only a `JUNCTION` can supply a travel destination. `GROUP_SITE` and `JOINED_WATER` retain their group identity, routes, and rooms. Use `complexes()` for construction and `sockets()` for eligible markers in the district. `PrisonRegions.describe` includes the marker height, eligibility, origin, and group even for a closed court. A neighboring complex can overlap the district. Use floor division of the marker X and Z by 256 to find its home district. Do not infer availability from a nearby court, biome, dry column, or occupied room. Check live blocks and collision separately before any movement.

Structure discovery resolves the active `IslandAccess.families()` mapping and uses each level’s actual random-spread placements. Use `IslandAccess.ownsSpread(placement)` to verify a regional draw on this level. A call at the cell origin must cover the only possible starting chunk in the cell. A family name, spacing, or salt cannot prove that guarantee. Keep distinct custom grids separate. The saved-start cursor, live holders, and ticketed native verification still share the search budget. A candidate never counts as a generated structure. Unknown layout bounds limit the result even when a start is found.

### Sky Archipelago

The `skyweave_compat:islands_v1` preset combines Sky Archipelago's island bodies with Compat's geometry, geological frames, material stages, and placement rules. The default-on terrain switch makes the built-in preset available; it does not select a world type for the player or convert an existing world. [Operator configuration](../configuration/islands.md) owns tuning and usage.

## Find the contract

| Change                                                                                 | Owning reference                                                                                              |
| -------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| Dimensions, descriptors, cluster spacing, interiors, ores, or cave coordinates         | [Geometry and geological frames](terrain/geometry.md)                                                         |
| Fill/surface/CARVERS/FEATURES ordering, natural inputs, grading, or support proof      | [Material stages and structural support](terrain/materials.md)                                                |
| Rivers, native water hosts, habitat heights, temperature, or pressure                  | [Water and climate](terrain/water-and-climate.md)                                                             |
| Ancient Cities, village fitting, family allowances, delivery endpoints, or map records | [Structure placement and discovery](terrain/structures.md)                                                    |
| Outlines, shape variation, or resumable structure search                               | [Terrain variation](terrain-variation.md)                                                                     |
| Actual generated blocks, saved reopening, or runtime cost                              | [Fixture instructions](testing/world-generation.md) and [executed evidence](verification/world-generation.md) |

The shared generator and settings snapshots bind queries, filling, planning, and saved identity. A preview, fitted layout, or compiled foot is not a final block or whole-layout receipt. Keep loaded-world queries separate from pure planning, do not load neighboring chunks implicitly, and retain native authority outside the marked generator. The implementation references describe those boundaries in detail.

The Sky Archipelago bridge targets Dynamic Waters 13.1.0. Skyweave owns the 15.0.1 integration for regional worlds. Native observations do not establish complete survival balance, aquatic progression, or vehicle capabilities.

## Saved worlds

Composition contracts reload normally on foreign-only saves. Once a server containing an owned dimension starts, changed contracts refuse replacement before publication; mixed saves remain protected even before visiting their owned level. Unchanged reloads and bounded input/registry validation retain their native lifecycle.

Before levels load, `GenerationGuard` records the seed, algorithm revision, geometry parameters, resolved embedded settings, village policy and structure set, biome source, noise settings, dimension and the ancient-city eligibility policy in `skyweave-generation.json` within each owned dimension's native storage directory. The Overworld retains its root path; secondary dimensions retain separate native paths and verified hashes. Foreign dimensions use their native policy. Owned dimension IDs cannot escape or alias marker paths through dot or empty segments, and replacement-marker lookup stays within the save. Canonical object ordering keeps map iteration out of the identity. The marker records `islands_v1-skyarch-1.4-18` and, when active, the `island_watersheds_v7` water bridge, the `qualified_bearing_native_beardifier_v3` ground support policy and its composed-village content contracts.

Released packs, dedicated servers and standalone Compat require the exact saved identity. Restore the recorded settings and matching artifacts or create a separate world if those inputs change. Existing terrain with no marker and replacing a marked world's generator both fail startup.

An integrated singleplayer host with the installed Create: Skyweave Resource Patches `DEV` stamp can reopen a compatible saved island world after a generation change. The prior marker must name a recognized owned revision, retain the world's seed and native dimension layout, and decode its geometry profile, native noise settings, biome source and Sky Archipelago settings. Malformed markers and incompatible envelopes refuse admission. The guard checks every owned dimension, advances eligible markers atomically under the native save lock and logs each old and current fingerprint. Opening an exact match leaves the marker untouched.

In DEV, the serialized world supplies the seed, native generator and compatible dimension. The running configuration and loaded data supply the current effective generation policy. Unfinished chunks resume their native stages, and chunks generated from scratch use the current policy. Saved buildings, blocks, inventories and player state load through ordinary save handling. Old and new terrain can meet at visible seams.

Natural-source and support records require their level's current fingerprint before they can authorize any write. At LIGHT, DEV can discard obsolete pending records that still match their exact seed, dimension, chunk and bounds. Dynamic Waters includes the level's marker in its watershed cache stamp, so a generation change invalidates stale planning. Deleting a marker does not qualify a populated save. Review the algorithm revision and native codec compatibility when changing the generation contract.

## Native checks

`tools/probe.py --terrain --samples 4` compares actual registered-preset density samples over four layout seeds. These are predictions before carving/features, with sampled volume estimates rather than full island block counts.

`--generation current|adapted|vanilla --seed N` generates two bounded interior samples of nine chunks each using the installed server's mod selection. It records actual blocks and ore counts by reference depth. For Sky Archipelago generators, it also fills standalone native ProtoChunks and compares every block with base- column queries. Those isolated chunks cannot race C2ME surface/feature workers. Full generated chunks are inspected separately because surface and ore features legitimately replace predicted stone and deepslate.

`--islands --seed N` samples one deterministic random chunk from each cell of a 7×7 grid inside twice each of three nearby anchor radii. Counts include only columns dominated by that anchor. Weighting each chunk by its stratum's chunk count yields a bounded-area estimate, not an exact island inventory. Reports keep observed counts and estimates separate, plus reference-depth ore bins, surface biomes, headroom, spawn support/clearance, descriptors, timing and end-of-run heap. Native cell membership also exports exact companion groups and geological frames. An eight-block-or-finer center-line density sample records its longest void gap. Descriptor edge gaps and sampled straight routes are approximations, not navigated or altitude-safe crossings.

`--biomes --seed N` locates native cave-biome footprints and checks stored chunk biomes, surface preservation and actual cave decoration in generated chunks.

`--water --seed N --fluid-ticks 600` selects bounded native water witnesses and compares initial native query material with loaded fluid sources and observed edge flows. `--river-config` supplies an isolated native river/lake configuration; `--ocean-config` supplies the optional coastal/perimeter settings. A missing eligible fixture is a reported failure, not a pass. Zero ticks checks initial material only. These checks do not certify complete rim containment, all heightmap predicates, world-wide frequency or aquatic spawn populations.

`--interiors` checks raw subtraction against its exterior, forbids later native stages from refilling authored cavities, and records completed native additions/removals separately. Independent fields compare snapshot/direct request order. Section records distinguish raw exterior, interior, completed solid and native fluid intervals.

`--reopen` repeats the generated sample after saving and restarting the same throwaway world, requiring unchanged ore counts or natural village observations. The village fixture checks all selected sites in a 12,000-block descriptor survey, native locate, ownership, complete footprints, fresh reverse-order planning and two fully generated villages. Successful reports identify the exact mod/probe JAR hashes. Reports and logs live under ignored `build/verification`. The runner removes its temporary world. Never pass a live save as a test target.

Before changing upstream versions, inspect generator caching, descriptor records, column/material planning and placement modifier call paths. Rerun native Mixin, foreign-preset, bounds, query agreement and reopening checks, then the full resource and gameplay surveys. Build success alone does not validate an injection target.

API references: [NeoForge 1.21.1 biome modifiers](https://docs.neoforged.net/docs/1.21.1/worldgen/biomemodifier/) and [MixinExtras WrapOperation](https://github.com/LlamaLad7/MixinExtras/wiki/WrapOperation). Biome modifiers alone cannot provide the required per-generator placement scope.

## Earlier reference links

Old fragments remain available; new references should link directly to the owning contract.

<a id="ownership-and-scope"></a>
<a id="cluster-placement"></a>
<a id="columns-and-internal-cavities"></a>
<a id="geological-frame"></a>
<a id="carving"></a>
<a id="cave-biomes"></a>
<a id="query-allocation"></a>

[Geometry and geological frames](terrain/geometry.md)

<a id="large-veins"></a>
<a id="surface-and-generation-stages"></a>
<a id="structural-footing"></a>
<a id="feature-coverage-and-limits"></a>

[Material stages and structural support](terrain/materials.md)

<a id="local-water"></a>
<a id="ocean-habitats"></a>
<a id="habitat-altitude"></a>
<a id="climate-and-villages"></a>
<a id="sable-temperature-coordinates"></a>
<a id="dynamic-waters-and-sable-discovery"></a>
<a id="atmosphere"></a>

[Water, habitats, and climate](terrain/water-and-climate.md)

<a id="structures"></a>
<a id="cluster-structure-policy"></a>
<a id="supported-village-layouts"></a>
<a id="floating-villages"></a>
<a id="delivery-endpoints"></a>
<a id="surveyor-structure-records"></a>

[Structure placement and discovery](terrain/structures.md)
