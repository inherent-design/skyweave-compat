# Structure placement settings

[Configuration overview](../configuration.md)

## Village tuning

`config/skyweave/skyweave_compat-common.toml` is registered only when a village adaptation is active. NeoForge's client config screen edits its distances. The startup feature file owns activation, including `villages.clearance`; the tuning file does not contain a second enable switch.

| Setting               | Default | Meaning                                                     |
| --------------------- | ------- | ----------------------------------------------------------- |
| `minimumGap`          | `64`    | Minimum horizontal column distance to any island terrain    |
| `maximumGap`          | `128`   | Maximum horizontal column distance to a sampled host island |
| `minimumIslandRadius` | `96`    | Minimum native descriptor radius of the host island         |

Distances accept integers from 0 to 2048. `maximumGap` must be at least `minimumGap`; an inverted range fails startup. Even a zero minimum gap rejects terrain inside the footprint. Radius is not habitable surface area. Settings are captured at server startup; existing structures are not moved or removed.

## Ancient Cities

`config/skyweave/skyweave_compat-ancient-cities.json` contains `minimumBuriedFraction`, default `0.90`. Values from 0 to 1 set the minimum sampled share of a normal/NOISE city inside its host's exterior; use `0.95` for a stricter check. Core and floor support remain required independently. HOLLOW cities must remain inside the host and fit an existing cavity floor and roof; they do not inherit the partial-exposure allowance.

This file uses the shared optimistic JSON editor under terrain tuning. The effective values enter generation identity. The [terrain guide](../development/terrain/structures.md#structures) defines the metric, scope and fit limits. The `terrain.ancient_cities` startup switch owns interior placement and bounded room clearance together. Clearance uses the final piece layout, retains the island shell, foundations and authored water beds, and leaves natural terrain between separate pieces. Disabling the switch does not convert saved starts.

## Structure distribution

`config/skyweave/skyweave_compat-structures.json` controls discoveries in the Skyweave preset. Each family shares an allowance across the main island and its companions. Void around the cluster contributes no area. Variants share the allowance: five village biome IDs do not supply five separate village budgets, and ordinary/beached shipwrecks count together.

`targetStartsPer1024Chunks` is an expected allowance per 1,024 eligible terrain chunks, estimated with a bounded physical-terrain/biome sample. It is not a final spawn chance. Fractional allowances use a stable seeded draw; caps, native biome rules, fitting and finite fallback can reduce actual starts. A portal rate of 0.32 with 1,024 eligible chunks gives a 32% allowance for one portal before fitting. Larger eligible areas increase the allowance up to `maximumPerCluster`.

| Family                                             | Rate (rounded) | Maximum per cluster |
| -------------------------------------------------- | -------------: | ------------------: |
| Ruined portals                                     |           0.32 |                   1 |
| Ordinary villages                                  |          0.889 |                   3 |
| Pillager outposts                                  |            0.1 |                   1 |
| Shipwrecks                                         |          0.889 |                   1 |
| Desert temples, jungle temples, swamp huts, igloos |       0.5 each |              1 each |
| Woodland mansions                                  |           0.32 |                   1 |
| Ancient Cities                                     |          0.889 |                   1 |
| Mineshafts                                         |          2.048 |                   3 |
| Trial chambers, trail ruins                        |     0.443 each |              1 each |

Most rates start near half the nominal vanilla source-opportunity density. Villages and mansions have higher encounter targets after native scarcity checks; separate biome and fit checks still apply. These values do not promise vanilla encounter rates. `frequencyMultiplier` defaults to `1`, accepts `0..8`, and scales managed allowances once. Family rates accept `0..16`; maximum counts accept integers `0..16`. A zero rate, cap or multiplier disables the corresponding managed opportunities in a new world. Stronghold rings, Sky Villages, ocean monuments/ruins, local placed features and unknown/mixed modded sets keep their existing controls. City allowances are inactive when the separate interior-city adaptation is disabled. Disabling native custom structure rules, explicitly whitelisting a member or changing a family to an unsupported native category leaves that entire registered set under native placement. Its family rate/cap then does not apply. Supported category changes continue through the corresponding native planner; denylisted variants stay denied.

`outpostVillageSeparationChunks` defaults to `10` (`0..64`). It excludes outposts within that square distance of fitted ordinary-village anchors, rather than void source positions or failed villages. Zero disables this exclusion. Multiple ordinary villages may share a cluster; ordinary villages and Sky Villages are not made mutually exclusive.

The policy preserves native templates, processors and loot. Selected destinations are fitted before commitments. `villageFitting` controls village support and the bounded alternatives independently of the family allowance:

The same `terrain.village_support` adaptation can enforce data-authored required content for composed villages. Bounded `village_composition/` resources identify exact native template/type/processor/projection alternatives and minimum distinct physical pieces. Fitting and commitment retain one immutable contract through support trimming; missing landmarks, unsupported identities and exhausted assessment are separate refusals. A composed-village tag requires a matching contract. No contract means no extra policy for an ordinary legacy definition. These are pack generation rules, not player preferences or a separate UI. An unchanged resource reload remains valid. Changed contracts require a restart and follow the saved world policy. With the adaptation disabled, this consumer is not registered and claims no content qualification.

| Field                            |   Default | Accepted range |
| -------------------------------- | --------: | -------------: |
| `minimumSupportFraction`         |      0.90 |         0.50–1 |
| `maximumGroundGap`               |  3 blocks |            0–8 |
| `maximumUnsupportedDepth`        | 2 columns |            0–4 |
| `requireCompleteBuildingSupport` |      true |     true/false |
| `minimumRetainedBuildings`       |      0.65 |         0.25–1 |
| `siteAttemptsPerVillage`         |         8 |           1–16 |
| `assembliesPerSite`              |        12 |           1–32 |
| `maximumColumnProbes`            |    16,384 |     256–32,768 |

`maximumGroundGap` is a fitting allowance and the limit for eligible shallow completion/positive grading. A nearby solid block does not by itself certify realized contact. The support pass respects explicit structure/element `terrain_adjustment: none`; intentional floating Sky Villages use their independent policy.

With `requireCompleteBuildingSupport` enabled, centers, buildings and farms require every authored root to lie within the shallow-support limit. Roads and decorations retain the coverage and overhang controls. Explicit false restores those coverage rules for inhabited pieces too; it can admit roots that the later support writer must refuse. Ground village support also preserves existing qualified natural anchors from classic carving within that shallow reach. It creates no deep supports and never fills water or cavities or overrides disabled structure generation. The same startup adaptation controls resource-authored ambient-soil processing and qualified native feature protection. Its processor codec remains readable as a no-op when disabled. Fitted layout roles and local decoration conflicts belong to structure distribution; neither changes the family allowance. See the [placement contract](../development/terrain/structures.md#supported-village-layouts).

Support measures structural footing rather than the entire piece rectangle. Unsupported depth is the number of neighboring footing columns to the nearest supported footing; a shallow overhang differs from a deep unsupported strip. The retained-building minimum compares inhabited pieces with the original assembled layout. Sites prefer well-retained layouts before accepting a more trimmed fallback. Biome rejection does not consume an assembly attempt; the weighted variant scan has a separate 256-entry bound. Column limits apply to each support/closure evaluation, not the whole cluster. Other structure slots retain eight ranked alternatives.

These settings affect generation identity. Newly added fields receive defaults in memory without rewriting a file or replacing explicit family rates. Saved buildings retain their placement. Owned igloos use an island-relative surface anchor for their top, ladder and optional basement; their anchor persists through saving. Existing city burial and cavern rules remain independently authoritative. Owned desert pyramids retain their accepted island height instead of reanchoring to a void column during block placement. Water structure placement remains native.

All fields are required, validated at startup and editable through the existing typed configuration page. Changes require a restart and follow the saved world policy. See [placement ownership and update checks](../development/terrain/structures.md#cluster-structure-policy).

## Biome materials

The `skyweave_compat:surface_mud` biome tag selects mud for the upper three soil blocks where upstream selected grass/dirt. It contains `minecraft:mangrove_swamp` by default. Existing Sky Archipelago surface-override tags take precedence; openings, fluids and deeper rock are preserved. Override the tag in a datapack to change eligibility; the resolved set is recorded in generation identity.

## Interaction with Sky Archipelago

Keep `customStructureRulesEnabled` enabled and retain the SKY category for `skyvillages:skyvillage`. Disabling custom rules bypasses the upstream validator this mod extends. Changing the village to a ground category also bypasses this SKY-specific rule and can change its placement behavior.

Leave the village out of `skyStructureWhitelist`: upstream whitelisting skips native vertical-clearance validation. It does not disable this mod's horizontal proximity rule. `DEFAULT` alone does not avoid SKY routing while the ID still matches a sky category token.

The neighbor filter uses the resolved terrain settings and island field. In ordinary Sky Archipelago worlds it works with upstream spacing modes without changing them. Skyweave Islands uses the geometry profile above. Neither path overrides biome eligibility.

## Tuning

Skyweave records these neighbor settings in saved generation identity.

Increase `maximumGap` to admit more distant floating villages. Decrease it to keep villages closer, at the cost of more clusters without a village. Decrease `minimumIslandRadius` to allow small islands to qualify as hosts. Increase `minimumGap` to leave a wider void around villages.

In the versioned Skyweave preset, a four-chunk candidate lattice samples the actual shaped exterior with a provisional 144-block footprint. The complete native layout must still pass exact clearance and a substantial same-cluster host check; dry fringe columns cannot prove a host. Native retries and biome rejection may leave an allowance unfilled. Each anchor receives a deterministic allowance of 0–3 villages. The weights are 96:24:8:3: approximately 73.3% receive zero, 18.3% one, 6.1% two and 2.3% three. Companions share their anchor's allowance. These are maximums, not promised counts: biome, layout and clearance rules can reject a site. The profile owns this distribution and its candidate spacing; `villages.clearance` controls the horizontal neighbor filter, not the preset's count policy.

In ordinary Sky Archipelago presets, frequency remains owned by Sky Villages' structure-set datapack. The neighbor rule only filters those candidates.
