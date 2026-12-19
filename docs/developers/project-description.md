# Skyweave: Compatibility Patches

Optional compatibility fixes for Minecraft mods.

Compat repairs interactions between supported gameplay, equipment, world-generation, and rendering mods. It was developed for [Create: Skyweave](https://github.com/inherent-design/create-skyweave), but you can install it independently. Each adaptation has a separate switch and its own requirements.

## What you can use

- **Playing and building:** crop harvesting, equipment handoffs, grave recovery on moving structures, and construction controls
- **Fishing and quests:** regional catch pools, consistent catch measurements and records, and clearer quest browsing and reward feedback
- **Graphics:** connected glass, held items, shaders, distant terrain, and rendering on moving structures
- **Island worlds:** an optional world preset with island-relative resources, climate, water, and structure placement
- **Server administration:** permission-controlled terrain discovery, structure searches, and server-policy settings
- **Pack content in development:** the [Prison dimension](https://github.com/inherent-design/skyweave-compat/blob/main/docs/prison.md) adds a spatial labyrinth and personal return nodes with Skyweave: Resource Patches. Operator test access is available; natural entrances and challenges remain later work.

You do not need every supported mod. Check [mod compatibility](https://github.com/inherent-design/skyweave-compat/blob/main/docs/compatibility.md) for the integrations you want; the [switch reference](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/features.md) lists their prerequisites, sides, and defaults.

## Requirements

Choose the Minecraft 1.21.1 NeoForge runtime JAR from [Compat releases](https://github.com/inherent-design/skyweave-compat/releases). The sources JAR and source ZIP are for development.

| Component | Requirement                                                                                                                                                                                                                                |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Minecraft | 1.21.1                                                                                                                                                                                                                                     |
| NeoForge  | Stable 21.1.265 or later in the 21.1 series                                                                                                                                                                                                |
| Java      | 21                                                                                                                                                                                                                                         |
| re:form   | Stable 0.8.0 or later in the 0.8 series; available on [Modrinth](https://modrinth.com/project/reform), [CurseForge](https://www.curseforge.com/minecraft/mc-mods/re-form), or [GitHub](https://github.com/inherent-design/reform/releases) |

Place Compat and the matching Minecraft/NeoForge build of re:form in the installation's `mods` folder. Install the content mods needed by your chosen adaptations, following their own dependency requirements as well.

For shared gameplay or terrain features, use matching Compat versions on the client and server. Client rendering fixes run on the client. A local configuration file does not configure a remote server.

Follow the requirements and update notes included with your downloaded release; Main can describe later development. If a modpack manages your files, follow its update procedure rather than installing a second copy.

## Choose adaptations and settings

Open **Mods → Skyweave: Compatibility Patches → Config**. Choose a mod, then Client, Server, or World, and a feature or settings entry. The original menu, search, field controls, Preferences/Fixes/Tuning sections, and document actions remain in use.

Open **Information** beside an entry to check its required mods, installed versions, applicability, and when saved changes take effect. Missing providers and unsupported combinations can leave an adaptation inactive; enabling its switch does not install those mods.

Editing changes the current document's draft. Search, Information, and navigation retain that draft while you inspect your choices.

## Save and check the result

Review the current document, then save it. Startup adaptation switches use **Save for restart**; restart the affected game or server process to apply them.

Other documents may require a resource reload, world reopen, or another action. Read the result and the entry's application requirement: saving a file does not prove that the running behavior changed.

**Defaults** stages the document's defaults, and **Revert** returns to the editor's starting values. Neither action saves a file or undoes an earlier file write. The [configuration guide](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration.md) explains saved choices, loaded values, document actions, and recovery.

## Create an island world

With Sky Archipelago installed and the terrain integration enabled, select **Skyweave Islands** during world creation. Compat adds the choice without replacing an already selected world type.

Keep generation settings with the save. Changing them does not convert existing terrain; read [island settings](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/islands.md) for prerequisites and server setup, and [updating and recovery](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/upgrading.md) before changing an existing world.

## If a change is unavailable or looks unchanged

Check the adaptation's switch, required mods, installed versions, and application requirement. An enabled startup choice can remain pending until restart, and a client setting cannot change a remote server's policy.

If saving fails, keep the draft and inspect the retained result. When the write outcome is uncertain, [inspect the saved file before retrying](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration.md#edit-and-save-settings). Keep useful loader or configuration errors rather than replacing customized settings with defaults.

Report problems through [GitHub issues](https://github.com/inherent-design/skyweave-compat/issues). Include the game, loader, Compat, and relevant mod versions; the action that failed; changed settings; and a useful log or crash report. Remove credentials and private data before sharing logs.

## Further reading and participation

### Player and server guides

The [player guide index](https://github.com/inherent-design/skyweave-compat/blob/main/docs/README.md) links ordinary configuration and server tasks. Start with the guide for the interaction you want to change:

- [Equipment and movement](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/equipment.md) and [harvesting](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/harvesting.md) for tools, canopies, hooks, and crop picking
- [Fishing](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/fishing.md) for catch pools, measurements, collection records, and preserved specimens
- [Integration preferences](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/integrations.md) and [managed shaders](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/shaders.md) for journals, maps, graphics, and shader-recipe results
- [Furniture restrictions](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/furniture.md) for pack-selected item, placement, and electricity policies
- [Water and climate](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/water-and-climate.md), [structure placement](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/structures.md), and [operator tools](https://github.com/inherent-design/skyweave-compat/blob/main/docs/configuration/operator-tools.md) for world setup, discovery, and server administration

[Release notes](https://github.com/inherent-design/skyweave-compat/blob/main/RELEASE_NOTES.md) describe published changes and update requirements. The [changelog](https://github.com/inherent-design/skyweave-compat/blob/main/CHANGELOG.md) retains commit history.

### Development and contributions

To build or change Compat, start with [Contributing](https://github.com/inherent-design/skyweave-compat/blob/main/CONTRIBUTING.md) and the [developer index](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/README.md). The following references cover implementation and maintenance:

- [Integration API](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/integration-api.md) and [configuration bindings](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/configuration.md) for source owners, extension points, drafts, and persistence
- [Interface writing](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/interface.md) for controls, feedback, and documentation
- [Dependency contracts](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/dependencies.md) and [runtime admission](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/runtime-admission-policy.md) for build inputs, supported updates, and failure boundaries
- [Testing](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/testing.md) and [verification](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/verification.md) for procedures, executed results, and remaining limits
- [Publishing](https://github.com/inherent-design/skyweave-compat/blob/main/docs/developers/publishing.md) for release preparation and artifact delivery

## Licensing and attribution

Maintained by [mannie-exe](https://github.com/mannie-exe), with upstream authors and implementation sources listed in [CREDITS.md](https://github.com/inherent-design/skyweave-compat/blob/main/CREDITS.md).

Original work uses [Apache-2.0](https://github.com/inherent-design/skyweave-compat/blob/main/LICENSE). Incorporated portions retain LGPL-3.0-only or MIT; [NOTICE](https://github.com/inherent-design/skyweave-compat/blob/main/NOTICE) and the [license texts](https://github.com/inherent-design/skyweave-compat/tree/main/licenses) identify those terms. Upstream binaries are not bundled.
