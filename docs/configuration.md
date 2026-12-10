# Configuration

Open **Mods → Skyweave: Compatibility Patches → Config** to browse settings by system and gameplay task. Provider names remain visible in the relevant sections and information. Each document keeps its draft while you search, navigate, or inspect details. Most settings belong to the local installation; an authorized singleplayer world has a separate **This world** policy editor.

## Choose a task

| Task                                                                 | Guide                                                    |
| -------------------------------------------------------------------- | -------------------------------------------------------- |
| Enable or disable an adaptation                                      | [Startup switches](configuration/features.md)            |
| Configure wingsuits, canopies, or shared Use input                   | [Equipment and movement](configuration/equipment.md)     |
| Configure sickle and right-click harvesting behavior                 | [Harvesting and food](configuration/harvesting.md)       |
| Configure fishing pools, species recognition, or specimen estimates  | [Fishing](configuration/fishing.md)                      |
| Teleport, search for structures, or reload server policy             | [Operator tools](configuration/operator-tools.md)        |
| Change island geometry, interiors, outlines, or sky                  | [Island terrain](configuration/islands.md)               |
| Configure rivers, lakes, oceans, snow, or climate                    | [Water and climate](configuration/water-and-climate.md)  |
| Tune villages and other structures                                   | [Structure placement](configuration/structures.md)       |
| Configure a journal, map, renderer, encounter, or combat integration | [Integration preferences](configuration/integrations.md) |
| Upgrade an existing configuration or saved world                     | [Upgrading](configuration/upgrading.md)                  |

## Edit and save settings

Read the details beneath a setting to see where it applies and when a change takes effect. Open **Information** for its full explanation. Client, server, and world settings have different scopes; a common file is not automatically synchronized between installations.

**Document actions…** affects the entire current document, including fields hidden by search or navigation. **Defaults** puts the declared defaults into the draft. **Restore loaded choices** puts the choices loaded at startup into the draft. **Revert** restores the editor’s observed starting values. **Reload saved** reads the saved file and retains unsaved edits for conflict review. These actions do not save. If a file changes elsewhere or editing permission is lost, a stale save can be refused while the draft remains available.

Save controls name their effect. **Save for restart** writes choices for the next game/server process. **Save native settings** saves through the selected mod’s settings system. A write can succeed while applying the change remains pending or fails. Read the retained result before retrying an uncertain write.

Opening a page does not create missing files. Opening a file or folder asks the operating system to display it; the result cannot confirm that another application appeared. Invalid keys, duplicate JSON fields, and oversized or unsupported startup/profile files are rejected rather than replaced with defaults.

## Local files and world policy

Compat-owned files live under `config/skyweave/`; delegated mods keep their native locations. The [startup file](configuration/features.md#adaptation-switches) controls immutable adapter selection. Restart the full game/server after changing it. Other files retain their own reload or restart requirements.

**This world → Edit world policies** requires a running singleplayer world and operator permission. It edits Wayfinder and structure-search policy through the actual server owner; local files do not administer a remote server. A connected server administrator uses the [policy commands](configuration/operator-tools.md#server-policy-reload). Saved generation settings retain their [world-identity checks](configuration/upgrading.md#release-identity-and-existing-saves); saving never converts or regenerates an existing world.

[Developer binding contracts](developers/configuration.md) describe shared owners, validation, and persistence. [Interface writing](developers/interface.md) owns wording and composition conventions.

## Reference links

The following anchors preserve links from earlier guides. New references should link directly to the topic page.

<a id="adaptation-switches"></a>

[Startup adaptations](configuration/features.md)

<a id="parachutist-equipment"></a>
<a id="shared-hook-interactions"></a>
<a id="retired-glider-settings"></a>

[Equipment and movement](configuration/equipment.md)

<a id="cookery-sickle-interaction"></a>
<a id="consistent-rightclickharvest-crops"></a>
<a id="hoe-harvest-patterns"></a>

[Harvesting and food](configuration/harvesting.md)

<a id="wayfinder"></a>
<a id="structure-search"></a>
<a id="structure-search-commands"></a>
<a id="search-budgets"></a>
<a id="server-policy-reload"></a>

[Operator tools](configuration/operator-tools.md)

<a id="island-geometry"></a>
<a id="island-interiors"></a>
<a id="island-outlines-and-fractured-terrain"></a>
<a id="island-environment"></a>

[Island terrain settings](configuration/islands.md)

<a id="rivers-and-lakes"></a>
<a id="dynamic-waters"></a>
<a id="island-climate"></a>
<a id="ocean-habitats"></a>

[Water and climate settings](configuration/water-and-climate.md)

<a id="village-tuning"></a>
<a id="ancient-cities"></a>
<a id="structure-distribution"></a>
<a id="biome-materials"></a>
<a id="interaction-with-sky-archipelago"></a>
<a id="tuning"></a>

[Structure placement settings](configuration/structures.md)

<a id="main-menu-identity"></a>
<a id="encounter-rules"></a>
<a id="bluemap-viewer"></a>
<a id="distant-horizons"></a>
<a id="questlog"></a>
<a id="map-zoom-preferences"></a>
<a id="iris-world-text"></a>
<a id="redstone-link-gui"></a>
<a id="better-villages-configuration-writes"></a>
<a id="item-use-after-mining-with-better-combat"></a>

[Integration preferences](configuration/integrations.md)

<a id="release-identity-and-existing-saves"></a>
<a id="configuration-directory"></a>

[Configuration and save upgrades](configuration/upgrading.md)

<a id="configuration-interface"></a>

The settings workflow is described in [Edit and save settings](#edit-and-save-settings).
