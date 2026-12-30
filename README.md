# Skyweave: Compatibility Patches

Optional compatibility fixes for Minecraft mods.

Compat repairs interactions between supported gameplay, equipment, world-generation, and rendering mods. It was developed for [Create: Skyweave](https://github.com/inherent-design/create-skyweave), but you can install it independently. Each adaptation has a separate switch and its own requirements.

<a id="feature-highlights"></a>

<a id="what-it-changes"></a>

## What you can use

- **Playing and building:** crop harvesting, equipment handoffs, grave recovery on moving structures, and construction controls.
- **Fishing and quests:** regional catch pools, consistent catch measurements and records, and clearer quest browsing and reward feedback.
- **Graphics:** connected glass, held items, shaders, distant terrain, and rendering on moving structures.
- **Island worlds** use Skyweave for revision 90. Compat still supports the [earlier Sky Archipelago profile](docs/configuration/islands.md) in separate installations.
- **Server administration:** permission-controlled terrain discovery, structure searches, and server-policy settings.
- **Firelands:** build a smooth basalt frame and use a [Firelands Portal Igniter](docs/firelands.md) to gather Nether materials in a playtest dimension. Firelands is included even outside the pack.
- **Alpha pack content:** the [Prison dimension](docs/prison.md) adds a spatial labyrinth and personal return nodes when Skyweave: Resource Patches is installed. Temporary operator access is available; natural entrances and challenges remain later work.

The [DnD/Deco catwalk bridge](docs/developers/construction.md#dnd-deco-catwalks) adds ten gold/netherite forms using Deco behavior and DnD finishes. Both providers, Create, and their required dependencies are needed for that bridge. A save opened with the bridge enabled requires that cohort on subsequent opens; keep Compat and those providers installed. Native payment, recovery, saved reopening, and arranged visual checks cover the selected forms; [verification](docs/developers/verification/gameplay.md#dnddeco-catwalk-bridge--december-20-2026) records their limits.

You do not need every supported mod. Check [mod compatibility](docs/compatibility.md) for the integrations you want; the [switch reference](docs/configuration/features.md) lists their prerequisites, sides, and defaults.

<a id="requirements-and-installation"></a>

## Install

| Requirement                                                   | Supported version                           |
| ------------------------------------------------------------- | ------------------------------------------- |
| Minecraft                                                     | 1.21.1                                      |
| NeoForge                                                      | Stable 21.1.265 or later in the 21.1 series |
| Java                                                          | 21                                          |
| [re:form](https://github.com/inherent-design/reform/releases) | Stable 0.9.0 or later in the 0.9 series     |

1. Download Compat's runtime JAR from [releases](https://github.com/inherent-design/skyweave-compat/releases). The sources JAR and source ZIP are for development.
2. Download the matching Minecraft/NeoForge build of re:form, then place both runtime JARs in the installation's `mods` folder.
3. Install the content mods needed by your chosen adaptations, including their own dependencies.
4. For shared gameplay or terrain features, install matching Compat versions on the client and server. Client rendering fixes run on the client.

Use the requirements and update notes included with your downloaded version. Main can describe later work, and other re:form consumers must accept the same library version. A pack may manage these files for you; follow its update procedure instead of adding a second copy.

<a id="configuration"></a>

<a id="configure-an-adaptation"></a>

## Change a setting

1. Open **Mods → Skyweave: Compatibility Patches → Config**.
2. Choose a mod, then Client, Server, or World, and the feature or settings you need. Use the normal menu search to find a setting or participating mod; **Information** beside a field gives provider details, applicability, and application requirements.
3. Edit the setting and review the current document. Editing changes a draft.
4. Save that document. Startup switches use **Save for restart**; restart the affected game/server process to apply them.

Other documents may require a resource reload, world reopen, or another action. Read the saved result and the entry's application requirement: writing a file does not prove that a running feature changed. **Revert** returns to the editor's starting values before saving; it does not undo an earlier file write.

The [configuration guide](docs/configuration.md) explains documents, file locations, defaults, and recovery. Local settings do not configure a remote server; its administrator uses the [server-policy commands](docs/configuration/operator-tools.md#server-policy-reload).

<a id="optional-island-preset"></a>

## Create an island world

With Sky Archipelago installed and the terrain integration enabled, select **Skyweave Islands** during world creation. Compat adds the choice without replacing an already selected world type. Run `/islands` to see local mining levels without operator access. See [island settings](docs/configuration/islands.md) for prerequisites and server setup.

Keep the generation settings with the save. Changing them does not convert existing terrain; read [upgrading an existing save](docs/configuration/upgrading.md) before updating or replacing its configuration.

<a id="documentation-and-support"></a>
<a id="compatibility-matrix"></a>

<a id="find-help"></a>

## Get help

Start with the [player guides](docs/README.md), [mod compatibility](docs/compatibility.md), or the setting's **Information** panel. If an adaptation is inactive, check its switch, required providers, installed versions, and application requirement. Some unsupported combinations refuse startup; keep the useful error rather than replacing settings with defaults.

For a failed or uncertain save, inspect the retained result and saved file before retrying. [Configuration recovery](docs/configuration.md#edit-and-save-settings) distinguishes unsaved drafts, saved choices, and changes awaiting application.

Report problems through the [issue tracker](https://github.com/inherent-design/skyweave-compat/issues). Include the game, loader, Compat, and relevant mod versions; the action that failed; changed settings; and a useful log or crash report. Remove credentials and private data before sharing logs.

[Release notes](RELEASE_NOTES.md) describe published changes and update requirements. [CHANGELOG.md](CHANGELOG.md) retains commit history.

<a id="credits"></a>
<a id="license"></a>

## Credits and license

Maintained by [mannie-exe](https://github.com/mannie-exe), with upstream authors and sources listed in [CREDITS.md](CREDITS.md).

Original work uses [Apache-2.0](LICENSE). Incorporated portions retain LGPL-3.0-only or MIT; [NOTICE](NOTICE) and the [license texts](licenses) identify those terms. Upstream binaries are not bundled.

## Develop or contribute

[Contributing](CONTRIBUTING.md) and the [developer index](docs/developers/README.md) cover building, adapter contracts, interface guidance, tests, and publishing. These procedures are separate from installing a released mod.
