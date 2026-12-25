# Configure Compat

Open **Mods → Skyweave: Compatibility Patches → Config**. Choose a mod, then Client, Server, or World, and a feature or settings entry in the existing navigation tree. Preferences, Fixes, Tuning, and Shader recipes retain their original split. Use **Information** beside a field for detailed facts and the current document’s actions for review and saving.

## Choose what to change

- [Startup adaptations](configuration/features.md): enable or disable individual fixes.
- [Performance adaptations](configuration/performance.md): session cleanup and climate reuse without changing gameplay.
- [Equipment](configuration/equipment.md), [harvesting](configuration/harvesting.md), [fishing](configuration/fishing.md), and [furniture](configuration/furniture.md): gameplay and item interactions.
- [Integration preferences](configuration/integrations.md): journals, maps, combat input, graphics, and animation.
- [Managed shader recipes](configuration/shaders.md): inspect or rebuild pack-provided shader outputs.
- [Island settings](configuration/islands.md), [water and climate](configuration/water-and-climate.md), and [structure placement](configuration/structures.md): generation and environment.
- [Mirror settings](prison.md#adjust-mirrors) in re:flection control reflection depth, refresh rate, and resolution on this client.
- [Operator tools](configuration/operator-tools.md): discovery, searches, and running server policies.

BlueMap viewer settings belong to BlueMap. Its adaptation runs on dedicated servers; a client’s inactive state does not describe a remote server. Use Information for the current process’s selection and physical scope.

Use [updating and recovery](configuration/upgrading.md) before changing an existing installation or save. The [compatibility reference](compatibility.md) lists the supported mod combinations.

## Edit and save settings

1. Select a feature or settings entry under its mod and host. Check the setting's scope and application requirement; **Information** provides dependencies, related settings, and details.
2. Edit the draft. Invalid input remains available for correction rather than silently reverting to a default.
3. Review and save the current document. A startup document uses **Save for restart**; another document may save through its mod's own settings system.
4. Read the result, then perform the stated reload, world reopen, or restart. A file write and a changed running setting are separate outcomes.

**Document actions…** targets the whole current document, including fields hidden by search. These actions prepare or read a draft; they do not save it:

| Action                     | Draft source                                                                              |
| -------------------------- | ----------------------------------------------------------------------------------------- |
| **Defaults**               | The document's declared defaults                                                          |
| **Restore loaded choices** | Startup switch choices loaded by the current game process, including explicit Off choices |
| **Revert**                 | Values observed when this editor opened                                                   |
| **Reload saved**           | The saved source, with unsaved edits retained for conflict review                         |

Some documents provide only the actions their settings owner supports. An individual startup switch's **Default** removes its explicit override; that differs from restoring the entire document's loaded choices.

If saving fails, keep the draft and inspect the retained result. A stale source or lost permission can refuse a save; an uncertain write needs inspection of the saved file before another attempt. A result may report that saving succeeded while application failed or remains pending.

Opening a page does not create a missing file. Opening a file or folder asks the operating system to display it and cannot confirm that another application appeared. Invalid keys, duplicate fields, and unsupported or oversized source files are reported rather than replaced with defaults.

## Local settings and running policies

Compat-owned files live under `config/skyweave/`; other mods keep their own configuration paths. [Startup switches](configuration/features.md#adaptation-switches) select adapters once per process, so they require a full game/server restart. Other documents retain their own application requirements.

The normal Config workspace edits local preferences and installation defaults. A common file is not automatically synchronized with clients, and editing a client copy does not administer a remote server.

During singleplayer play, **This world → Edit world policies** opens the running Wayfinder and structure-search policies. It requires operator permission and reports persistence separately from application. A remote administrator uses the [server-policy commands](configuration/operator-tools.md#server-policy-reload).

Generation settings stay bound to their save's [generation identity](configuration/upgrading.md#release-identity-and-existing-saves). Saving different values does not convert, repair, or regenerate existing terrain.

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
