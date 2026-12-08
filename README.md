# Skyweave: Compatibility Patches

Optional fixes and adaptations for terrain, gameplay, and rendering, developed for [Create: Skyweave](https://github.com/inherent-design/create-skyweave). It works without the pack. Each adaptation can be disabled independently.

## Feature highlights

- Consistent harvesting, equipment, and combat interactions across supported mods.
- Rendering fixes for glass, moving structures, shaders, and held items.
- Island-aware terrain, structures, climate, and water behavior.
- Shared settings, improved quest interfaces, and operator discovery tools.

## Requirements and installation

- Minecraft **1.21.1** and **Java 21**.
- Stable **NeoForge 21.1.265 or later in the 21.1 series**.
- [re:form](https://github.com/inherent-design/reform/releases), the **0.8 runtime family**. This development candidate requires exactly `0.8.0-dev.5`.

The build uses the reviewed re:form development candidate; public `0.7.0` belongs to the retained earlier cohort. Runtime admission accepts the stated stable family and only the named development exception. Published Compat releases retain the requirements recorded with their release.

Download [Compat](https://github.com/inherent-design/skyweave-compat/releases) and re:form into your `mods` folder. Install on the client for client fixes; use matching copies on both client and server for shared gameplay and terrain adaptations. Other installed re:form consumers must accept the same library version.

The content mods below are optional. Their adaptations activate only when the required mod combination is present and its feature switch is enabled.

## Compatibility matrix

These optional integrations have the following runtime admission. A range permits an update attempt; it does not mean every version or combination was tested. Version names are abbreviated; [configuration](docs/configuration/features.md#adaptation-switches) records exact version spellings, per-feature prerequisites, and opt-outs.

| Mod(s)                                                        | Accepted versions                                                                          | Why Compat adapts it                                                                                                          |
| ------------------------------------------------------------- | ------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------- |
| Minecraft                                                     | 1.21.1                                                                                     | Operator terrain targeting and structure discovery, patrol controls, and an experimental chunk-unload repair.                 |
| Aeronautics Delivery Quests                                   | 1.1.1                                                                                      | Make delivery distances, searches, and village landing sites usable across floating islands.                                  |
| Analog Audio + AnalogLib; optional Create                     | 0.1.6 + 0.1.1; Create 6.0.10                                                               | Keep delayed audio playback synchronized and register radio behavior on moving Create structures.                             |
| Better Combat; optional Player Animator                       | 2.4.0; Player Animator 2.0.4                                                               | Allow item use after mining while retaining attack recovery; control excessive upward attack lean.                            |
| Better Villages + Library Ferret                              | 3.3.1 + 4.0.0                                                                              | Expose village-generation settings alongside the other world controls.                                                        |
| BlueMap + Sky Archipelago                                     | 5.7 + 1.4                                                                                  | Adapt the web map to island terrain. Opt-in on dedicated servers.                                                             |
| C2ME                                                          | 0.4.0-alpha.0.124                                                                          | Keep saved-structure discovery and client lighting compatible with its replacement storage and loading paths.                 |
| Colorwheel                                                    | 1.3.2                                                                                      | Preserve construct material information and avoid unused shader texture-slot conflicts.                                       |
| Copycats+ + Create                                            | 3.0.11 + 6.0.10                                                                            | Keep shaped glass visible from both sides without joining unrelated materials.                                                |
| Create                                                        | 6.0.10                                                                                     | Correct window and glass visibility while retaining connected textures.                                                       |
| Create Confectionery / Design n’ Decor / Create Bits ’n’ Bobs | `1.1.3.` (distribution 1.1.3b) / 2.2b / 2.3.5                                              | Keep transparent and grated decorative blocks visible from both sides.                                                        |
| Accessories + Sodium                                          | Accessories 1.1.0-beta.54; Sodium 0.8.14-beta.3 or 0.8.14                                  | Restore equipped-item previews after Sodium’s vertex-writer interface change. Sodium 0.8.13 uses the native interface.        |
| Easy Anvils                                                   | 21.1.0                                                                                     | Allow valid zero-XP durability repairs when configured, while retaining material use and enchantment charges.                 |
| Curios + Accessories + Accessories Compatibility Layer        | 9.6.1 + 1.1.0-beta.54 + 0.1.13                                                             | Preserve tagged equipment-slot assignments and item-break replacement notifications.                                          |
| Distant Horizons                                              | [3.4.0,3.5.0)                                                                              | Keep distant-terrain tasks and resources tied to the correct world; isolate island-save caches.                               |
| Dynamic Waters + Sky Archipelago                              | 13.1.0 + 1.4                                                                               | Fit river, lake, and climate behavior to island geometry.                                                                     |
| Effortless Building                                           | 4.2                                                                                        | Respect shortcut modifiers and release behavior in building controls.                                                         |
| EMI + Parachutist                                             | EMI 1.1.24; Parachutist 1.1.0                                                              | Show canopy assembly, dyeing, and backpack-upgrade recipes.                                                                   |
| Flashback; optional NeoForge Fixed / Distant Horizons         | 0.39.10; bridge 1.0.19/1.0.21/1.0.24; DH [3.4.0,3.5.0)                                     | Preserve recorded sounds and keyframe undo. Replacement replay-terrain support is experimental and defaults off.              |
| FTB Quests + FTB Library                                      | 2101.1.38 + 2101.1.39                                                                      | Support item alternatives in quests and restore inventory screens to the correct menu.                                        |
| Fusion                                                        | 1.3.16 or 1.3.17                                                                           | Show connected glass from both sides.                                                                                         |
| Grappling Hook Mod: Skybound                                  | 1.1                                                                                        | Keep active canopy descent consistent with hook movement. Shared Use remains experimental and off by default.                 |
| Grassrise + Iris + Sodium                                     | 2.0.0 + Iris 1.8.14-beta.1; Sodium versions below                                          | Keep custom grass lighting and shader materials working with the selected renderer.                                           |
| Hoofprint + Surveyor + Connector                              | 1.3.0 + 1.2.4 + 2.0.0-beta.17                                                              | Provide smooth, pointer-anchored map zoom and retain the current map view.                                                    |
| Inventory Profiles Next + libIPN                              | 2.2.5 + 6.6.3                                                                              | Prevent inventory shortcuts from intercepting typing or keybinding capture.                                                   |
| Hands-On Fishing + Starcatcher + Tide                         | 1.1.1 + 4.4 + 2.1.1                                                                        | Share eligible catches, preserve handling, show optional physical estimates, and apply Tide’s void-height limits.             |
| YiGD + optional Inventory Profiles Next + libIPN              | 2.0.13 + 2.2.5 + 6.6.3                                                                     | Keep restored grave items in locked slots while retaining ordinary pickup prevention.                                         |
| InvMove                                                       | 0.9.3                                                                                      | Release held Sneak after menus close without changing Toggle Sneak.                                                           |
| Iris                                                          | 1.8.14-beta.1                                                                              | Keep text-display and nametag lighting consistent with shader passes; assemble externally supplied shader recipes.            |
| Iris + Outline Effects / Punchy!                              | Iris 1.8.14-beta.1; Outline Effects 2.4.0 / Punchy! 3.2b/3.2c                              | Keep hand effects and held-bottle materials working through shader rendering.                                                 |
| Iris + Sable + Sodium                                         | Iris 1.8.14-beta.1; Sable 2.0.6; Sodium 0.8.13, 0.8.14-beta.3, or 0.8.14                   | Carry shader materials and render passes onto moving structures.                                                              |
| Kaleidoscope Cookery                                          | 1.7.0                                                                                      | Repair processing, food-container copies, and steamer contents; disable sickle interaction in favor of consistent harvesting. |
| Linear Bearing + Create / Sable / Simulated                   | 1.3.5; Create 6.0.10, Sable 2.0.6, Simulated 1.3.3                                         | Repair startup, drops, carriage braking, transmission, sensing, and glass. Optional Ponder/Jade guidance is available.        |
| Lithostitched + Sky Archipelago                               | 1.8.1 + 1.4                                                                                | Keep structure placement aligned with the island layout.                                                                      |
| Macaw’s Bridges                                               | 3.1.2                                                                                      | Match standing and stair lantern shapes to the pack’s models.                                                                 |
| Macaw’s Windows                                               | 2.4.2                                                                                      | Preserve mosaic glass visibility and connected patterns.                                                                      |
| Modefite                                                      | 1.0.1                                                                                      | Support modern item definitions, tint selections, and model rotations.                                                        |
| Parachutist + Curios; optional Traveler’s Backpack            | 1.1.0 + Curios 9.6.1; Backpack 10.1.42                                                     | Provide Body-slot wingsuits, removable canopy assemblies, backpack deployment, and more responsive deployment input.          |
| Ponder / Jade + Linear Bearing                                | Ponder 1.0.87 / Jade 15.10.6 or 15.11.0; Linear Bearing 1.3.5                              | Explain machinery assembly and show carriage brake and link state.                                                            |
| Power Grid                                                    | 0.6.2                                                                                      | Honor circuit-editor shortcut modifiers and wiring release behavior.                                                          |
| Punchy! + Modefite; optional Moves                            | 3.2b/3.2c + 1.0.1; Moves 1.0.9b/1.1                                                        | Coordinate first-person bow rendering and supported lantern grips with the animation owners.                                  |
| Punchy! Moves                                                 | 1.0.9b/1.1                                                                                 | Respect camera/emote shortcut modifiers and preserve arm/item animation filters.                                              |
| Punchy! Moves + Touch’n Motion                                | 1.0.9b/1.1 + 1.0.5                                                                         | Connect body and cape motion without applying torso movement twice.                                                           |
| Questlog                                                      | 3.5.4 or 3.5.5                                                                             | Improve condition/reward browsing, progress notifications, and reward-request validation.                                     |
| Rechiseled                                                    | 1.2.6                                                                                      | Correct visibility of rotated glass, including its Create windows.                                                            |
| Redstone Additions + Create                                   | 1.0.6 + 6.0.10                                                                             | Keep crossroad feedback isolated to the world and circuit being queried.                                                      |
| Redstone Link GUI + Create; optional Sable                    | 1.21.1-1.9.2 + 6.0.10; Sable 2.0.6                                                         | Authorize menu edits and link relocation, including supported moving structures.                                              |
| RightClickHarvest + JamLib + Architectury                     | 4.7.2 + 1.3.6; Architectury stable [13.0.12,14)                                            | Use one harvest interaction for crops, berries, farmed fruit, and supported columns, with consistent hoe footprints.          |
| Sable                                                         | 2.0.6                                                                                      | Adapt island pressure and temperature; preserve model data on moving structures.                                              |
| Sable Dynamic Lights + LambDynamicLights + Create             | 2.0.1 + 4.8.11 + 6.0.10; optional Sodium versions above                                    | Keep moving lights in the correct world and support the selected Sodium renderer.                                             |
| Sky Archipelago                                               | 1.4                                                                                        | Add the Skyweave Islands preset with island-relative terrain, climate, resources, and structure placement.                    |
| Sky Villages + Sky Archipelago + Architectury                 | 1.0.6 + 1.4; Architectury stable [13.0.12,14)                                              | Keep floating villages clear of island terrain and place them in its altitude band.                                           |
| Snow! Real Magic! / Snow Under Trees                          | 12.2.8 / 1.7                                                                               | Use island-relative climate for snow generation, weather, and melting.                                                        |
| SSRD + Sable; optional Iris / Distant Horizons                | 1.8.8 + 2.0.6; Iris 1.8.14-beta.1 / DH [3.4.0,3.5.0)                                       | Render distant moving structures with appropriate shader range and terrain occlusion.                                         |
| Surveyor + Sky Archipelago                                    | 1.2.4 + 1.4                                                                                | Report accepted structure starts and physical layout names without duplicate aliases.                                         |
| Throwable Rope Connector + Create Simulated                   | 0.4.3 + 1.3.3                                                                              | Preserve configured rope ranges and enforce the server’s loaded limit.                                                        |
| Transmission & Linkage + Create / Sable / Simulated           | 0.2.9; Create 6.0.10, Sable 2.0.6, Simulated 1.3.3                                         | Keep rod edits authorized and reconnect physics joints to the correct moving bodies.                                          |
| Variants & Ventures; optional Lithostitched                   | 1.0.30; Lithostitched 1.8.1                                                                | Coordinate spawn controls, trial aliases, and Murk water behavior with island worlds.                                         |
| Veil; optional Iris / Sodium                                  | Veil 4.3.2, 4.4.0, or 4.5.2; rendering pairs and exact qualifiers in the feature reference | Honor editor shortcut modifiers; restore Iris render targets and preserve fluid normals with the supported renderer pair.     |
| YUNG’s API + Better Mineshafts / Better Witch Huts            | API 5.1.9; Mineshafts 5.1.1 / Witch Huts 4.1.1                                             | Fit supported underground and surface structures to island terrain.                                                           |
| You’re in Grave Danger + Sable                                | 2.0.13 + 2.0.6                                                                             | Keep graves attached to moving structures and recover their contents safely.                                                  |

## Optional island preset

With Sky Archipelago installed, the default-on terrain integration adds **Skyweave Islands** to world creation. Select it for a new island world; Compat does not automatically replace the chosen world type. [Terrain configuration](docs/configuration/islands.md#island-outlines-and-fractured-terrain) covers server setup and saved-world restrictions.

## Configuration

Open **Mods → Skyweave: Compatibility Patches → Config** to browse settings by mod and purpose. Feature switches live in `config/skyweave/skyweave_compat-features.properties` and require a full game/server restart. Other settings show their application requirements in the menu.

See the [configuration guide](docs/configuration.md) for defaults, file locations, and server/world controls. Saving settings does not convert an existing world.

## Documentation and support

- [Documentation](docs/README.md): configuration and feature guides.
- [Releases](https://github.com/inherent-design/skyweave-compat/releases) and [changelog](CHANGELOG.md): downloads and changes.
- [Issue tracker](https://github.com/inherent-design/skyweave-compat/issues): report problems with your mod versions, relevant switches, and logs.
- [Development](docs/development/README.md): building, contributing, and verification.

<a id="credits"></a>
<a id="license"></a>

## Credits and license

Maintained by [mannie-exe](https://github.com/mannie-exe). See [credits](CREDITS.md) for upstream authors and implementation sources.

Original work is licensed under [Apache-2.0](LICENSE). Incorporated portions retain LGPL-3.0-only or MIT; [NOTICE](NOTICE) and the [license texts](licenses) identify them. Upstream binaries are not bundled.
