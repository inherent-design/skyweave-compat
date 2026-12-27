# Water and climate settings

[Configuration overview](../configuration.md)

## Skyweave Islands revision 84

The Skyweave generator owns rivers and ship currents. Use Dynamic Waters 15.0.1 with `Generation.normalRiverMode` set to `DYNAMIC` for the pack’s catchment program. The Sky Archipelago settings below apply only to that older generator.

To find nearby river water, use `/locate_river_terrain` with permission level 2. Skyweave searches loaded chunks within 64 blocks horizontally. Operators can reload palettes and water plants with `/dynamicwaters reload` without a radius.

Under **Ships → Sable Beyond**, both options start off and require Sable 2.0.6 and Sable Beyond 0.5.0.

- **Limit samples to world height** skips positions outside the world and keeps the remaining contacts in order.
- **Sample thin currents** checks every vertical layer and the middle of three-block spans. It can increase physics work on large or tilted ships.

Sable Beyond still controls its force and cap. Neither option enables propulsion.

## Sky Archipelago rivers and lakes

Dynamic Waters' registered generation values update their owner when saved. The editor keeps these drafts unsaved while an integrated server is running; leave the local world before saving them and follow the saved world policy above. This prevents a native TOML edit from changing terrain underneath the active world. Other local settings retain their registered application timing.

`config/skyweave/skyweave_compat-rivers.json` controls native Sky Archipelago 1.4 hydrology in Skyweave Islands. It uses the upstream codec and explicit new-world defaults; missing, unknown or incorrectly typed fields fail instead of silently restoring defaults. Values apply at startup and enter generation identity. The shared editor groups the native anchor and satellite settings.

| Fields                                                             | Defaults                                    | Purpose                                                                    |
| ------------------------------------------------------------------ | ------------------------------------------- | -------------------------------------------------------------------------- |
| `enabled`, `lakes_enabled`                                         | false, false                                | Native rivers and lakes; leave both off when Dynamic Waters owns hydrology |
| `anchors.frequency`, `satellites.frequency`                        | 0.60, 0.25                                  | Candidate frequencies, before terrain admission                            |
| `anchors.minimum_radius`, `satellites.minimum_radius`              | 52, 32                                      | Minimum host descriptor radius                                             |
| `anchors.minimum_width`, `anchors.maximum_width`                   | 6, 12                                       | Anchor river widths                                                        |
| `satellites.minimum_width`, `satellites.maximum_width`             | 3, 6                                        | Satellite river widths                                                     |
| `anchors.minimum_lake_radius`, `anchors.maximum_lake_radius`       | 16, 30                                      | Anchor lake radii                                                          |
| `satellites.minimum_lake_radius`, `satellites.maximum_lake_radius` | 7, 14                                       | Satellite lake radii                                                       |
| `anchors.maximum_tributaries`, `satellites.maximum_tributaries`    | 2, 0                                        | Tributary limits                                                           |
| `minimum_depth`, `maximum_depth`                                   | 2, 4                                        | Native channel depth                                                       |
| `meander_strength`                                                 | 0.65                                        | Native meander parameter                                                   |
| `headwater_lake_chance`, `standalone_lake_chance`                  | 0.35, 0.35                                  | Native lake candidate choices                                              |
| `fluid_block`                                                      | `minecraft:water`                           | Native supported source fluid                                              |
| `temperate_biome`, `cold_biome`                                    | `minecraft:river`, `minecraft:frozen_river` | Native river-biome projection                                              |
| `ecological_bank_width`                                            | 4                                           | Bank projection width                                                      |
| `excluded_biomes`                                                  | `[]`                                        | Biomes excluded from native hydrology                                      |

These native controls remain available when the optional Dynamic Waters adaptation is disabled. They do not enable the global ocean or change sea level. Configured frequency is not realized river coverage. When Dynamic Waters owns hydrology, its watershed plans feed the same solid/fluid columns; the two planners must not run together. Native fluid ticks and later features remain authoritative. See [terrain stages and ownership](../developers/terrain/water-and-climate.md#local-water).

## Dynamic Waters 13.1.0 with Sky Archipelago

The optional adaptation uses Dynamic Waters 13.1.0's mountain watershed planner against the accepted island surface. Connected void mouths retain their incoming routed height; impossible uphill water receivers are refused before path publication. These are correctness rules under `dynamic_waters.island_hydrology`, without separate tuning fields. In **World → Dynamic Waters**, the registered TOML editor exposes `config/dynamicwaters-common.toml`, including quoted string lists. Validation, serialization and reloads remain owned by the upstream NeoForge specification. Edits preserve external changes and drafts through the shared optimistic editor. `Generation` changes trigger the generation-change confirmation and enter the saved generator identity; force, visual and audio controls do not change terrain identity. Flow, particle, panorama and sound readers consult current registered values. The main-menu button is created when its screen is initialized; welcome text is checked on the next player join. These are distinct application boundaries, shown on the individual controls.

`General.disableTectonicUndergroundRivers` is a native config-load/server-start action, not a live river preference. When enabled, Dynamic Waters can set `continents.underground_rivers` to false in an existing `config/tectonic.json`. Turning the option off does not restore that file; Tectonic owns consumption of its changed settings. Editing this local common config does not administer a connected remote server.

For island hydrology, set `Generation.normalRiverMode` to `VANILLA`, leave `mountainRiverTunnels` false and both native Sky Archipelago river/lake flags false. `NONE` also rewrites the climate ridge input and is not equivalent to leaving the native lowland planner alone. Mountain rivers, natural basin lakes, supported edge falls, river-biome painting, materials and flow remain upstream-owned. Wet ocean habitats keep their own beds/seals and are excluded from watershed carving. Unsupported combinations fail with an actionable startup error.

**Ship climate coordinates** appears with the terrain fixes. It defaults on when island climate and Sable 2.0.6 qualify. Only temperature inputs from a real Sable plot project into its parent world before island-relative altitude is selected; physical light, fluid and collision checks retain their original positions. Parent X/Z also supplies native temperature noise and cache identity. Missing parent climate metadata retains the existing temperature fallback. This adaptation does not require Dynamic Waters or change habitat AI; explicit false restores unprojected temperature input. The feature switch applies after a full restart.

Ship currents appear under **Ships → Dynamic Waters**. They use actual loaded water touching the craft's world bounding envelope, submit one world-space impulse and preserve dry/airborne craft. Contact queries never request chunks and stop after 4096 candidate blocks per craft. This envelope policy is deliberately bounded: sparse or very large bounding boxes can miss contact, and it is not a voxel-accurate hull immersion calculation. Dynamic Waters' flow multipliers remain authoritative. Ordinary block/entity positions on a ship are projected through pinned Sable APIs, avoiding the upstream dedicated-server reflection failure. The same optional adapter gives Dynamic Waters a server-only container reflection surface, so native physics discovery also works outside the marked island dimension. Foreign-world force policy remains upstream-owned; disabling this adapter restores native discovery as well as native currents.

See [terrain stages](../developers/terrain/water-and-climate.md#local-water) for placement ownership and [adapter maintenance](../developers/adapters.md) for dependency update seams.

## Island climate

The separate Snow! Real Magic! and Snow Under Trees switches scope their world-bound queries through the same natural contributor reference. They preserve the selected biome and physical block, light, water, and support checks. Supported foreign worlds keep native temperature; unsupported generator/type pairings keep the existing startup refusal. These adapters do not change accumulation, gravity, snowlogging, melting, or spawn settings, or scan existing terrain to remove snow. New generation and already-configured ongoing decisions use the corrected authority.

`config/skyweave/skyweave_compat-climate.json` is server-owned startup policy under **World → Sky Archipelago → Tuning → Island climate**. The depth and biome policy enter generation identity. Runtime temperature also affects existing entities and ice after startup. Remote clients consume the server's tracked policy, not a locally edited generation configuration.

| Field              | Default | Meaning                                                                                         |
| ------------------ | ------- | ----------------------------------------------------------------------------------------------- |
| `altitudeScale`    | 1       | Native-rate cooling above the contributor's nominal plateau; 0 disables the altitude difference |
| `airReach`         | 256     | Maximum vertical distance outside a natural exterior for climate association                    |
| `minimumCaveCover` | 16      | Surface cover reserved before ordinary cave-biome selection                                     |
| `bottomDepth`      | 1.1     | Native multi-noise depth coordinate at the contributor's bottom                                 |

Physical world Y, thermal altitude, underground cover and geological ore reference are distinct. Climate does not cancel mountain cooling by using each column's actual surface as its datum. An owned server generator projects temperature. A remote client keeps physical coordinates until the current level has admitted server climate policy; unavailable columns after admission use reference Y=64. Cold biomes retain their native modifiers. See [climate ownership and tracking](../developers/terrain/water-and-climate.md#climate-and-villages).

## Ocean habitats

`config/skyweave/skyweave_compat-oceans.json` controls native floating ocean habitats independently of the disabled global ocean layer. Only locations admitted by `sky_archipelago:spawn_ocean_islands` qualify. Rejected locations remain void; ordinary land is not substituted. The resolved marked preset owns these settings; foreign Sky Archipelago presets retain upstream behavior.

| Fields                                      | Defaults   | Purpose                                                                                                       |
| ------------------------------------------- | ---------- | ------------------------------------------------------------------------------------------------------------- |
| `enabled`, `admissionChance`                | true, 0.20 | Enable habitats and admit one fifth of activated ocean-biome opportunities before clearance                   |
| `lagoonWeight`, `brokenReefWeight`          | 1, 1       | Relative weights among admitted ocean candidates                                                              |
| `reefRingWeight`, `deadOceanShelfWeight`    | 0, 0       | Disabled by default; positive weights retain explicit native alternatives                                     |
| `coastalChance`, `perimeterChance`          | 0.25, 0    | Lagoon-only treatments; 75% retains the native rim. Falling perimeters remain available by explicit selection |
| `coveOpeningDegrees`, `coveShoulderDegrees` | 100, 20    | Angular mouth width and transition on each side                                                               |
| `outletDepth`                               | 2          | Open-edge bed depth below the native fluid surface                                                            |
| `sealThickness`                             | 4          | Minimum retaining-bed thickness                                                                               |
| `spireCompanions`, `spireClearance`         | true, 16   | Separate solid needles around ocean hosts and horizontal clearance from their footprints                      |

Open-cove mode lowers a broad arc of the Lagoon shore with graded shoulders, retaining native basin floors and interior islets. Perimeter mode lowers the rim around the wet footprint. All ocean anchors use the normal generation radii and seeded aspect/warp settings. Mixed and Disintegrating dry fragments can surround the native outer footprint; they do not replace water beds and are restricted to the sampled outer silhouette, and the cove mouth stays clear. Broken Reef and other native water types retain their own wet edges. Ocean clusters receive solid spires rather than ordinary land satellites. There is no separate enclosed-basin or underside-outlet generator. Actual fluid ticks and feature generation remain authoritative over realized waterfalls.

All fields enter generation identity. Supply the complete canonical profile; retired schemas, unknown fields and incomplete or malformed profiles are rejected. Startup and opening the editor do not rewrite files. Saving writes the complete validated schema through the existing conflict checks. Explicit false values remain authoritative. [Verification](../developers/verification.md) records tested material, flow, persistence, and consumer coverage separately from aquatic progression.
