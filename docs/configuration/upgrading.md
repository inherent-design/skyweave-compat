# Updating and recovery

[Configuration overview](../configuration.md)

Update the stopped installation, then confirm that its settings and saved worlds open as expected. A newer JAR, a successful file save, and compatible world generation are different checks.

## Updating to 0.59.0

Use the matching Resource Patches from Create: Skyweave 0.38.0 when island ore placement is enabled. The new bundle contains 14 rules. Mixing it with Compat 0.58.0 or keeping the previous bundle with 0.59.0 stops loading. Standalone users do not need to install Resource Patches.

The pack removes Ultramarine and Compat drops its kiln output fix. Removing the provider can erase items, blocks, or stored contents. Keep the previous installation with existing worlds and use a new world to try the updated pack. There is no automatic save conversion.

## Before updating

1. Read the destination release's [update notes](../../RELEASE_NOTES.md) and required mod versions. Keep a matching client/server cohort for shared gameplay.
2. Stop the game or server normally. Preserve a recoverable copy of its worlds, configuration, and current working mod files.
3. Replace the selected runtime files through the pack or installation procedure. Keep customized settings; do not replace them with defaults just to make startup succeed.
4. Start the installation and inspect any loader, configuration, or generation-identity error. For a refused update, return to the matching prior files and configuration before reopening the save.

Do not remove a mod that owns saved items or block entities merely because Compat's adapter can be switched Off. The upstream saved-data requirements remain.

## Catwalk content

Starting with Compat 0.56.0, an enabled DnD/Deco bridge records `skyweave-catwalk-bridge.json` before a save starts loading levels, even if no new catwalk has been placed. Keep Compat, Create, Create Deco, Design n’ Decor, and their required dependencies installed, with the bridge enabled. If a required provider is missing or the bridge is Off, current Compat refuses that marked save with restoration instructions.

This guard does not make removing Compat or downgrading to code without the guard safe. Preserve a backup before changing the content cohort. Existing DnD blocks and stored items remain registered; this update does not convert them or regenerate terrain.

## Configuration directory

Compat-owned settings belong in `config/skyweave/`. Other mods keep their own settings paths, including those exposed by Compat's editor. Startup switches require a full process restart; other documents state their own application requirement.

An older installation may have `skyweave_compat-*` files directly under `config/`. With the process stopped, move those settings into `config/skyweave/`, preserving their filenames, formats, and customized values. Also move `config/skyweave-shaders/recipes/` to `config/skyweave/shaders/recipes/` when present.

Resolve conflicting copies before starting. Startup reports unmigrated owned files rather than replacing them with defaults. Moving these folders does not change generation settings, convert a world, or migrate shader caches and generated shaderpacks.

If a reload fails, keep the last valid policy and correct the source named in the result. If a write's outcome is uncertain, inspect the saved file before retrying. [The configuration workflow](../configuration.md#edit-and-save-settings) explains draft, saved, and running values.

## Release identity and existing saves

Compat records the generation settings used by a marked island save and rejects incompatible changes. Saving another profile, disabling terrain, or changing the marker alone does not convert the existing terrain. Follow the relevant [island-world instructions](islands.md) and retain the matching settings with the save.

Resource and registry references use `skyweave_compat`. Earlier names are not automatic aliases; a separately selected namespace migration must update the saved references as well as the marker filename.

Some older-looking identifiers deliberately remain persistence contracts. The interior noise salt `create_sky_compat:interiors` is a deterministic input; DH uses `create-sky-lod-world-id` and the `csky_` cache-key format. Keep those values with their owning save or cache instead of renaming them for presentation. Other owned serialized IDs, including grave recovery metadata, use `skyweave_compat`.

A valid update preserves what is already stored; it does not reconstruct previously lost items, turn old fishing grades into exact measurements, or regenerate old chunks. [Feature-specific guides](../README.md) describe their own recovery boundaries.
