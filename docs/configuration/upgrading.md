# Configuration and save upgrades

[Configuration overview](../configuration.md)

## Release identity and existing saves

Skyweave: Compatibility Patches uses `skyweave_compat` resources and configuration filenames. Saved registry references must match the installed resources. Existing saves are not automatically converted, and old names are not aliases. A deliberate namespace migration must update saved references as well as the generation marker filename; changing a marker alone does not migrate a save. The generation guard verifies the recorded settings and rejects incompatible terrain configuration.

The interior noise salt `create_sky_compat:interiors` remains an opaque deterministic input so the same seed retains its terrain algorithm. DH's `create-sky-lod-world-id` marker and `csky_` cache key format remain persistence contracts, preserving existing cache discovery. They are not public resource aliases. Other serialized owned IDs, including grave recovery metadata, use `skyweave_compat`. They do not gain old-namespace aliases or automatic saved-data conversion.

## Configuration directory

Compat-owned settings live in `config/skyweave/`, retaining their existing filenames and formats. Managed shader recipes live in `config/skyweave/shaders/recipes/`; shader caches and generated shaderpacks retain their separate locations. Other mods keep their own native configuration paths, including files exposed by Compat's settings screen.

If an older installation still has these files directly under `config/`, stop the client/server and move its `skyweave_compat-*` settings into this folder without replacing customized values. Move `config/skyweave-shaders/recipes/` to `config/skyweave/shaders/recipes/`. Resolve conflicting copies before starting. Startup reports unmigrated owned files instead of silently replacing them with defaults. The folder change alone does not change terrain settings or saved-world generation identity. Pack updates must move stopped instances explicitly rather than overwrite customized settings with defaults.
