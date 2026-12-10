# Skyweave: Compatibility Patches

Optional fixes and adaptations for Minecraft mods.

Use Compat to improve interactions between supported terrain, gameplay, equipment, and rendering mods. It was developed for [Create: Skyweave](https://github.com/inherent-design/create-skyweave), but the modpack is optional. Each adaptation has its own switch and activates only when its required mod combination is installed.

<a id="feature-highlights"></a>

## What it changes

- **Playing and building:** consistent harvesting, equipment interactions, grave recovery on moving structures, and construction controls.
- **Fishing and quests:** shared eligible fishing pools, separate specimen estimates, and clearer quest browsing and reward feedback.
- **Graphics:** repairs for connected glass, held items, moving structures, shaders, and distant terrain.
- **Island worlds:** an optional world preset with island-relative resources, climate, water, and structure placement.
- **Configuration and administration:** settings grouped by task, plus permission-controlled terrain and structure discovery.

These are optional adaptations to other mods. See [mod compatibility](docs/compatibility.md) for versions and the [feature reference](docs/configuration/features.md) for individual switches, prerequisites, and defaults.

<a id="requirements-and-installation"></a>

## Install

| Requirement                                                   | Version                                     |
| ------------------------------------------------------------- | ------------------------------------------- |
| Minecraft                                                     | 1.21.1                                      |
| NeoForge                                                      | Stable 21.1.265 or later in the 21.1 series |
| Java                                                          | 21                                          |
| [re:form](https://github.com/inherent-design/reform/releases) | Stable 0.8.0 or later in the 0.8 series     |

1. Download the installable JAR from [Compat releases](https://github.com/inherent-design/skyweave-compat/releases), along with the matching game/loader build of re:form. Choose the runtime JAR, rather than the sources JAR or source ZIP.
2. Put both JARs in the installation’s `mods` folder. Follow the other installed mods’ dependency requirements as well.
3. For multiplayer gameplay and terrain adaptations, use matching Compat versions on the client and server. Client rendering fixes belong on the client; they do not provide server behavior.

The requirements and supported mods recorded with your downloaded version take precedence over Main’s development documentation. Main can contain changes beyond the latest published release. Other installed re:form consumers must accept the same stable library version.

<a id="configuration"></a>

## Configure an adaptation

Open **Mods → Skyweave: Compatibility Patches → Config**. Choose the system or task, then edit the relevant settings. Search and **Information** help identify the provider, applicability, and application requirement.

Editing changes a draft. **Save** writes that document; the entry tells you whether the saved choice also needs a reload, world reopen, or restart. Startup adaptation switches require a full game/server restart. Visiting settings does not configure a remote server or convert an existing world.

Startup switches live in `config/skyweave/skyweave_compat-features.properties`. Other files and server-policy commands have their own owners and application requirements. Use the [configuration guide](docs/configuration.md) for locations, defaults, and world controls; use [upgrading](docs/configuration/upgrading.md) before changing an existing save.

<a id="optional-island-preset"></a>

## Create an island world

With Sky Archipelago installed and the terrain integration enabled, select **Skyweave Islands** during world creation. Compat adds the choice without replacing a world type you already selected. Keep the generation configuration with the save; saving different settings does not convert old terrain.

[Island settings](docs/configuration/islands.md) explains the preset, server setup, and existing-world restrictions. Terrain features require their listed content mods; installing Compat alone does not supply those mods.

<a id="documentation-and-support"></a>
<a id="compatibility-matrix"></a>

## Find help

| Task                                                             | Guide                                                                                             |
| ---------------------------------------------------------------- | ------------------------------------------------------------------------------------------------- |
| Configure equipment, harvesting, fishing, or another integration | [Configuration](docs/configuration.md)                                                            |
| Search for terrain or structures, or administer server policy    | [Operator tools](docs/configuration/operator-tools.md)                                            |
| Check supported mods, sides, and opt-outs                        | [Mod compatibility](docs/compatibility.md) and [startup switches](docs/configuration/features.md) |
| Update settings or diagnose an existing-save conflict            | [Upgrading](docs/configuration/upgrading.md)                                                      |
| Browse all player guides                                         | [Documentation](docs/README.md)                                                                   |

If an adaptation appears inactive, check its listed prerequisites, installed versions, switch, and application requirement first. Read the relevant log or retained settings result before retrying a failed or uncertain save. A disabled adaptation leaves the upstream behavior selected; it does not remove that mod’s own requirements.

Report problems in the [issue tracker](https://github.com/inherent-design/skyweave-compat/issues). Include your Compat, game, loader, and relevant mod versions, the action that failed, changed switches, and a useful log or crash report. Remove credentials and other private data before sharing logs. [Releases and update notes](RELEASE_NOTES.md) identify published behavior; the [changelog](CHANGELOG.md) retains commit history.

<a id="credits"></a>
<a id="license"></a>

## Credits and license

Maintained by [mannie-exe](https://github.com/mannie-exe). See [credits](CREDITS.md) for upstream authors and implementation sources.

Original work is licensed under [Apache-2.0](LICENSE). Incorporated portions retain LGPL-3.0-only or MIT; [NOTICE](NOTICE) and the [license texts](licenses) identify them. Upstream binaries are not bundled.

## Develop or contribute

Start with [contributing](CONTRIBUTING.md) and the [developer index](docs/developers/README.md). The index links building, integration contracts, testing, verification, and publishing; those procedures are separate from installing a published mod.
