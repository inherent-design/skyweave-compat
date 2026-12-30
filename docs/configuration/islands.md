# Island terrain settings

## Choose the generator

With **Skyweave** installed, create a fresh `skyweave:islands` world. The preset and its saved revision 90 settings control generation. The pack supplies the Dynamic Waters 15.0.1 catchment settings. Compat checks dimension access and supplies Prison and Firelands.

The pack uses the island cloud and void settings in the Overworld. With Iris, the shader reads the same weather as the island. With Sable, air pressure reaches 1 at Y 508 and decreases toward the ceiling. Ship temperatures follow the craft’s world position when that climate data is available. The older terrain climate settings do not control a Skyweave world.

With `terrain.ore_placement` on, Compat verifies and loads the island ore data from Resource Patches. Skyweave handles rock, vein shapes, and placement. The pack’s `island_ores_v1` program requires those rules. If they are missing or differ from the saved inputs, restore the matching configuration and resources before opening the world. Keep `skyweave-islands.json` with its save.

The pack’s `island_sites_v2` program reads the installed YUNG replacement switches through Compat. It keeps one placement allowance per family. If a switch changes after creation, restore the original configuration before reopening that world. Replacing a mod or copying a new preset into an existing save does not migrate its starts.

## Find an island in a regional world

Run `/islands` or `/skyweave islands here` for the nearest natural rock in your column and that island’s center. The command looks up to 256 blocks above and below you. It can see another island across a gap. It does not check the blocks you have built or mined.

Operators at level 2 can use the following commands. Each also works under `/skyweave islands`.

| Command                                  | What you get                                                                                                                                                        |
| ---------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `/islands inspect` or `/islands details` | The local geological reference, nominal depth, and member ID.                                                                                                       |
| `/islands ores`                          | Suggested mining levels at this X and Z, when the loaded ore rules supply a guide.                                                                                  |
| `/islands cluster`                       | The local member’s cluster, member, and fragment numbers.                                                                                                           |
| `/islands nearby`                        | Main island centers within 2,048 blocks. Add a radius to change the distance.                                                                                       |
| `/islands search 8192 origin=joined_water` | Planned centers in joined water within 8,192 blocks. |
| `/islands search 24000 water=springs` | Planned main islands with a spring system. |
| `/islands cluster <id>`                  | A center from your latest search. Select a result to fill in the command.                                                                                           |

After the radius, press Tab for compatible filters. Each filter takes one value. Combine different filters with spaces.

- `profile` picks an exact main profile. Try `/skyweave islands search 24000 profile=skyweave:deep_dark` in a world that offers it.
- `origin` distinguishes an independent junction, a group site, or joined water. Use `origin=junction` to focus on independent sites.
- `landscape` selects a landform. `water` selects the main island’s planned water treatment. An ordinary island can have a lagoon. A planned water treatment cannot confirm a finished river or predict your landing block.

Select a result to draft an inspection. Inspect the center to get an editable teleport. Check the destination before sending.

Searches accept a radius of 1 to 131,072 blocks. One search runs at a time and keeps the 64 nearest matches. Use `/islands status`, `/islands watch on`, `/islands page 1`, or `/islands cancel` to follow or stop it. A planned center can sit in water, rock, or open air. Check the ground before traveling. Only independent islands can provide Prison exits, and the destination still needs safe footing.

## Earlier Sky Archipelago worlds

The following settings, mining reports, and commands apply to `skyweave_compat:islands_v1` with Sky Archipelago 1.4. Preserve the original installation for those worlds. Adding Skyweave to it does not convert them.

[Configuration overview](../configuration.md)

## Check your depth

Run `/islands` or `/skyweave islands here` while standing on a Skyweave island. Anyone can check their current position. At operator level 2 or higher, use `/islands ores` for the mining bands and `/islands details` for the reference heights. The report gives the local center and the main island’s reference bottom (B), plateau (S), and height between them. Your percentage measures how far you are up from B. Actual ground can extend beyond those reference heights.

Companions share the main island’s mining levels. With island ore placement enabled, use the suggested heights as starting points. The command reads the current world’s rules without revealing ore locations. Over a gap, move back over the island and try again. Remote island and structure searches require operator level 2.

Existing worlds keep their original ore distribution. On a new world, the pack can supply extra ore rules. Keep those rules with the save. If startup reports an ore policy mismatch, restore the matching pack and settings.

## Island geometry

`config/skyweave/skyweave_compat-generation.json` is created at startup and applies only to **Skyweave Islands**. Edit it with the game/server stopped; restart the whole process to reload it. It is separate from the NeoForge village settings screen. Use matching files on client and server. Geometry changes follow the saved world policy.

| Fields                                       | Defaults  | Purpose                                                                                  |
| -------------------------------------------- | --------- | ---------------------------------------------------------------------------------------- |
| `spacing`, `jitter`                          | 2400, 750 | Cell spacing and bounded center displacement                                             |
| `activation`                                 | 0.85      | Native cluster activation before biome rejection                                         |
| `centerMinY`, `centerMaxY`                   | 200, 490  | Requested anchor-center band                                                             |
| `anchorMinRadius`, `anchorMaxRadius`         | 270, 370  | Anchor descriptor radii                                                                  |
| `anchorPlateau`                              | 28        | Native upper-body shape                                                                  |
| `anchorMinHeight`, `anchorMaxHeight`         | 250, 400  | Uniform target total terrain height, before native relief and erosion                    |
| `companionMinRadius`, `companionMaxRadius`   | 40, 110   | Companion radii; spires retain 12–28                                                     |
| `companionMinOrbit`, `companionMaxOrbit`     | 470, 680  | Horizontal orbit around host                                                             |
| `companionMinOffsetY`, `companionMaxOffsetY` | −60, 50   | Companion-center altitude relative to host                                               |
| `minimumClusterGap`                          | 350       | Minimum separation between different clusters’ individual native plan support rectangles |
| `floorClearance`, `buildingHeadroom`         | 32, 200   | Terrain clearance inside build bounds                                                    |

The loader rejects unknown/missing fields, nonintegral integer settings, impossible vertical geometry, jitter reaching half the cell spacing, and profiles requiring more than eight neighboring cells for conflict checks. It does not silently repair input. The settings screen validates generation and shape edits together and chooses a valid save order. If neither file can be saved first safely, no changes are written. Close candidate clusters are rejected by their complete island support bounds; lowering spacing or increasing the gap can therefore reduce realized density rather than making islands smaller. Changing the JSON does not migrate a save. The requested center band is intersected with safe shape placement: each anchor derives its lower placement limit from its selected thickness. With defaults, short anchors can start at Y=200; the tallest require at least Y=338. The upper center limit remains Y=490, with independently fitted companions. Relief scale must remain between zero and one for the verified shape envelope.

Geometry, activation, floor/headroom and gap controls have this single owner. Upstream size presets, altitude bands, DYNAMIC/CONSISTENT spacing and common TOML do not control this preset. Its embedded settings still own biome, archetype and structure policy. The embedded spacing value is retained only because Sky Archipelago's serialized type cannot represent the actual grid above 2000 blocks. Ordinary Sky Archipelago worlds continue to use upstream controls.

## Island interiors

`config/skyweave/skyweave_compat-interiors.json` controls interior selection in Skyweave Islands. It is generated at startup, applies only to the opted-in preset, and is part of saved generation identity. Current records require all fields; the complete older interior record receives the skylight defaults without being rewritten on load. Invalid values and unknown fields fail explicitly.

| Fields                                                            | Defaults      | Purpose                                                                       |
| ----------------------------------------------------------------- | ------------- | ----------------------------------------------------------------------------- |
| `noiseChance`, `hollowChance`                                     | 0.55, 0.18    | Descriptor selection probabilities; remaining islands keep baseline interiors |
| `shellThickness`                                                  | 12            | Vertical rock margin for ordinary cavities; selected openings bypass it       |
| `noiseHorizontalScale`, `noiseVerticalScale`                      | 64, 32        | Passage/chamber noise scales in blocks                                        |
| `passageWidth`, `chamberThreshold`                                | 0.075, 0.48   | Intersecting-band width and chamber-noise threshold                           |
| `hollowRadius`, `hollowHeight`                                    | 0.58, 0.24    | Hollow radii relative to descriptor horizontal radius and cliff depth         |
| `openingChance`                                                   | 0.35          | Shared seeded roll for side entrances and eligible skylights                  |
| `skylights.enabled`, `skylights.noiseInteriors`                   | true, false   | Roof openings default to HOLLOW; side entrances remain independent            |
| `skylights.radius`, `skylights.warp`, `skylights.aspectVariation` | 6, 0.25, 0.25 | Nominal block radius, smooth outline warping and oval variation               |
| `nativeCarvers`                                                   | true          | Retain Minecraft's subsequent classic cave/canyon pass                        |

Small bodies without four shell-thicknesses of cliff depth keep baseline interiors. Set both selection probabilities to zero for the uncaved comparison. This does not remove upstream density cutouts or native classic carvers. Disable `nativeCarvers` separately when comparing cavity stages. Interiors preserve exterior archetypes and taper; they do not alter the anchor-relative ore datum. Large iron/copper veins use the preset's native `ore_veins_enabled` setting independently of cavity selection.

## Island outlines and fractured terrain

`config/skyweave/skyweave_compat-shapes.json` controls seeded horizontal variation in the Skyweave preset. The native main body retains its taper; added outer fragments have independent depth and a small configurable underside accent. Settings apply at startup and enter generation identity. Use the typed editor under **World → Sky Archipelago → Tuning**; nested groups share the same validation as startup.

| Field/group                                             | Defaults                                                    | Meaning                                                                                   |
| ------------------------------------------------------- | ----------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `enabled`                                               | true                                                        | Enable horizontal shape modifiers                                                         |
| `strengthVariation`                                     | 0.15                                                        | Seeded variation around broad outline displacement; 0 keeps that strength fixed           |
| `outline.aspectChance`, `maximumAspectRatio`            | 0.65, 1.96                                                  | Chance and maximum length-to-width ratio for approximately area-preserving elongation     |
| `outline.warpAmplitude`, `warpWavelength`               | 26, 102                                                     | Broad outline displacement and wavelength, in blocks; small bodies cap displacement       |
| `fringe.enabled`                                        | true                                                        | Add a granular fringe outside land and ocean bodies                                       |
| `fringe.minimumSmoothFraction`, `maximumSmoothFraction` | 0.30, 0.70                                                  | Seeded smooth-perimeter share for Mixed islands                                           |
| `fringe.falloffDistance`                                | 64                                                          | Maximum fringe reach in blocks; coherent local variation shortens individual sectors      |
| `fringe.disintegratingChance`, `disintegratingScale`    | 0.15, 1.6                                                   | Chance and reach multiplier for the intact-core Disintegrating profile                    |
| `fringe.fragmentScale`                                  | 28                                                          | Typical horizontal density-lobe scale in blocks                                           |
| `fringe.fragmentDepthRatio`                             | 0.60                                                        | Near-edge fragment depth relative to parent nominal height, before outward/density taper  |
| `fringe.density`, `falloffExponent`                     | 0.55, 1.2                                                   | Surviving outer density and outward decay                                                 |
| `fringe.undersideAccent`                                | 6                                                           | Maximum small points below the native body underside, in blocks                           |
| `fractures.chance`                                      | 0.35                                                        | Fractured selection among eligible land-biome anchors                                     |
| `fractures.biomes`                                      | Mushroom Fields, Badlands, Eroded Badlands, Wooded Badlands | Exact namespaced biome IDs; other biomes retain ordinary exteriors                        |
| `fractures.cellSize`, `gapWidth`, `verticalRange`       | 72, 6, 32                                                   | Remnant scale, separating gaps, and maximum vertical shift, in blocks                     |
| `fractures.removalChance`                               | 0.28                                                        | Missing-remnant selection outside the protected core                                      |
| `fractures.deepDarkChance`                              | 0.10                                                        | Separate selection at native Deep Dark climate hosts; also requires `terrain.cave_biomes` |
| `deepDark.sculkCoverage`, `surfaceScale`                | 0.94, 48                                                    | Coherent natural cap bias (0–1) and pattern scale (8–128 blocks); not an exact area quota |
| `deepDark.veinChance`, `sensorChance`                   | 0.25, 0.25                                                  | Independent per-chunk chances, at most one of each with bounded placement attempts        |
| `deepDark.catalystChance`, `shriekerChance`             | 0.08, 0.02                                                  | Independent per-chunk chances; shriekers retain native Warden summoning                   |

These are selection settings, not measured worldwide frequencies. Deep Dark selection samples native underground climate eligibility; it does not turn every existing cave patch into a surface island or guarantee an Ancient City. Its natural body is deepslate with a coherent sculk cap and a bounded HOLLOW cavern using the interior shell/opening controls. Fractured HOLLOW interiors retain the original body’s chamber through the remnant transform: cuts expose that chamber, while surviving parent roofs, floors and outer shoulders retain their shell. Thin cut remnants are not given a new enclosing lining. Ordinary fractured terrain retains its separately selected interior. Cap coverage and device chances are independent; changing coverage does not add more sensors or shriekers. The complete `deepDark` group replaces the retired sculk-patch setting, and stale or partial files fail strict validation. Set `enabled` false to disable outline/exterior modifiers, or `fringe.enabled` false to keep outlines without the fringe. Neither disables ordinary configured interiors. Every admitted ordinary non-spire land host receives Mixed or Disintegrating treatment by default; the latter adds broader, more extensive breakup with quiet sectors, without consuming its core. Fragment radii vary by cell and diminish outward; deterministic thinning increases their average separation. See [sampling and ownership](../developers/terrain-variation.md).

## Island environment

The cloud and void adaptations apply only to the marked Skyweave dimension type. **Rendering → Sky Archipelago → Preferences** edits `config/skyweave/skyweave_compat-rendering-client.toml`. Cloud height offers Vanilla, Build-envelope mapped and Absolute modes. Mapped is the default: vanilla `192` maps from `[-64,320)` into `[-128,768)`, yielding approximately `469.33`. Vanilla and Mapped accept an offset in world blocks; Absolute uses the supplied world Y. Values are bounded by Minecraft's supported vertical domain, and a native no-cloud dimension remains cloudless. The provider reads changes on the next render. Shader-owned volumetric cloud layers can retain their own heights.

The same document provides independent **Exclude below-world fog darkening** and **Exclude dark sky plane** preferences, both on by default. Fog policy also controls the existing `skyweaveVoidVisuals` uniform consumed by generated BSL and Complementary/Euphoria recipes. The plane preference controls the native dark-plane draw; it does not replace shader-owned sky geometry. Startup switches still decide which adaptations are loaded; preferences cannot activate a missing hook.

Void visuals remove native altitude darkening and the black underside-sky draw. They preserve fluid fog, genuine cave lighting, mob effects, normal weather and gameplay void damage. This is separate from glyph drop shadows, entity blob shadows and shader shadow maps.

The Iris adaptation supplies precipitation through the same island-relative temperature query and narrow world/void/exposure uniforms. Versioned shader-lab recipes consume them in supported Complementary/Euphoria and BSL/Colorwheel outputs. Those patches keep low open sky from being classified as a cave solely by vanilla altitude. The exposure heuristic uses available loaded light/blocks, is cached for two ticks and does not request chunks; a very large floorless cave can resemble exposed sky within its finite query range. Unknown shader packs keep their own logic. Photon remains source/config reviewed on unsupported Apple hardware.
