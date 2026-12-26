# Integration preferences

[Configuration overview](../configuration.md)

## Main-menu identity

`interface.main_menu_identity` is a default-on physical-client switch under **Interface and accessibility → Skyweave: Compatibility Patches → Fixes**. It adds one native footer line without replacing Minecraft, NeoForge/count, ModernFix or other mods' lines. Small windows close gaps between menu rows when needed to keep the footer clear of buttons. Changes take effect after restarting the client; no server policy or connection is involved.

The pack version comes from the loaded Resource Patches identity, not its own mod version or filename. Compat always reports its actual loaded version. Missing, foreign, unsupported or malformed pack metadata selects the standalone Compat line. Development packs show `DEV`; released packs retain their installed baseline version even when Compat is updated separately. The pack's [build guide](https://github.com/inherent-design/create-skyweave/blob/main/docs/developers/build.md#installed-pack-identity) owns generation and release semantics.

## Encounter rules

`config/skyweave/skyweave_compat-encounters.json` is server-owned startup tuning under **World → Encounters**. Standalone defaults retain the native 20% patrol roll and `NATIVE_TYPE` V&V spawners. Optional `PER_EMISSION` uses one percentage roll after the first enabled matching rule by ascending priority; its default is 5%. All six native V&V dungeon `*SpawnerChance` values must then be zero, or startup refuses the conflicting modes. The modpack supplies the coherent 15% patrol / 5% emission profile. Names, authored equipment, saved spawner identities and ordinary/trial replacement policies remain separate.

Rules contain an enabled flag, unique per-family priority and bounded biome-tag IDs. Missing/unknown fields, invalid choices and out-of-range percentages are rejected. Apply edits through the existing operator configuration workflow and restart the whole process; no live reload or client-authoritative spawn policy is provided. Murk's local-water correction has its own feature switch and preserves native rarity. See [encounter maintenance](../developers/encounters.md) for exact scopes and dependency-update checks.

## BlueMap viewer

On a dedicated server with BlueMap 5.7, edit `config/skyweave/skyweave_compat-bluemap.json`. The mod default selects no maps. Add map IDs to `maps` to opt in; only maps of the running Sky Archipelago Overworld qualify. Both the ordinary Sky Archipelago generator and Skyweave Islands are supported. The current world's actual vertical bounds are used. Nether, End and foreign generators retain the original viewer.

| Field                | Default | Accepted values                                        |
| -------------------- | ------- | ------------------------------------------------------ |
| `maps`               | `[]`    | Up to 128 nonblank BlueMap map IDs                     |
| `detailDistance`     | 4000    | 1000–8000; camera-distance cutoff for detailed drawing |
| `tileRadius`         | 31      | 1–48; maximum detailed tile radius                     |
| `concurrentRequests` | 4       | 1–8 concurrent detailed tile loads                     |
| `geometryMiB`        | 256     | 32–1024 MiB of retained detailed vertex/index buffers  |

All fields are required. Malformed settings disable the adaptation instead of silently changing values. Run `bluemap reload` after edits; open browsers refresh the adapter settings every 30 seconds. Empty `maps` restores the stock renderer. These settings do not change saved generation identity or require a new world. They do not change BlueMap's map boundaries, tile generation, resource consent or network binding. Keep full-height rendering and cave culling disabled in BlueMap when underside geometry is required. See [implementation and limits](../developers/bluemap.md).

## Distant Horizons

Compat develops against DH 3.5.0 and also admits stable releases in `[3.4.0,3.5.0)`. The range permits compatible update attempts; the [verification records](../developers/verification/rendering.md) identify the tested binaries and limits. Update client and server together. DH updates may reset settings and regenerate old LODs. The pack owns its defaults; Compat does not preserve a downgrade cache.

DH remains responsible for its ordinary generation, delivery, and rendering. The [startup feature reference](features.md#adaptation-switches) owns the independent startup switches. `ssrd.distant_horizons_projection` restores SSRD camera alignment for the admitted DH family; `distant_horizons.generic_rendering` keeps the native macOS restriction on generic effects from disabling terrain rendering. Both default on and can be disabled independently.

**Distant block updates** keeps edits visible even when only a block or biome changes. Leave it on unless a Distant Horizons update reports `SKYWEAVE_DH_PARENT_MATERIAL_BODY_CHANGED`. In that case, set `distant_horizons.parent_material_updates=false` and restart before trying the update again.

**Long Windows cache paths** is an experimental option for long database filenames on Windows. It stays off by default pending a native Windows check. It leaves existing world folders and file locks in place.

`distant_horizons.initialization` remains off by default. Failed repository construction releases acquired storage; client construction also withdraws owned handlers and an atomically owned partial level before resource cleanup. A failed wrapper can retry at most once per second without a terminal deadline or sleeping the caller. Unknown wrappers retain native level publication. Original errors remain visible. This does not shorten paths, change SQLite options, move caches, or repair an inaccessible database itself. See [construction boundaries](../developers/lod.md#failed-client-construction) for qualification limits.

`flashback.distant_horizons_levels` is a separate experimental opt-in for replacement replay worlds. It notifies DH when Flashback publishes a new server-level instance and when that exact instance retires. Existing registrations are retained without duplicate initialization. It leaves ordinary worlds, recorded LOD paths, replay read-only protection, and shader settings unchanged. Source and focused checks support the lifecycle repair; actual corrected replay rendering remains unverified.

`flashback.keyframe_history` delegates only entity-tracking and timelapse serialization to their registered native concrete codecs. It retains their existing fields and type identifiers, other keyframe codecs, and the bridge's Aeronautics adapter. An explicit false selection leaves the original serializer active. Bridge 1.0.19 already preserves these history entries and selects no hook. This focused history repair does not establish replay fidelity, shader-track compatibility, or complete modpack admission. The recording-sound and action-transaction adapters retain their independent version contracts and opt-outs.

Enable `distant_horizons.world_cache` to use a UUID saved in `create-sky-lod-world-id` for Sky Archipelago and Skyweave island saves. Keep the file with its save during backups and restores. DH's `sendLevelKeys` must also be enabled. Enable the cache adapter on the client to suppress ambiguous legacy imports into those UUID namespaces. Foreign generators retain ordinary keys.

An explicit false setting selects upstream cache behavior and installs no cache hooks, even if a Skyweave: Compatibility Patches identity marker exists. Enabling selects a different client namespace without moving, deleting, or populating old caches. A retained marker is reused when re-enabling the adapter; keep it with the save. Malformed markers fail when the adapter is active. Server databases are not renamed.

The old per-world `savedWorldIdentity` setting is no longer read. Operators who used it must explicitly enable the startup cache switch on the applicable sides. See [DH implementation](../developers/lod.md) for boundaries and update checks.

## Questlog

`config/skyweave/skyweave_compat-journal-client.toml` is registered when either client journal feature is active. The Settings bookmark opens grouped Display and Notifications preferences. Mods → Skyweave: Compatibility Patches → Config → Interface and accessibility → Questlog edits the same values. Changes save locally and apply without restart. The three startup switches remain independent.

| Setting            | Default                   | Behavior                                                                                        |
| ------------------ | ------------------------- | ----------------------------------------------------------------------------------------------- |
| `itemImages`       | `true`                    | Show authored objective icons and native reward ItemStacks                                      |
| `conditionSymbols` | `true`                    | Add small symbols beside explicit inventory, interaction, advancement and alternative labels    |
| `notifications`    | `PROGRESS_AND_COMPLETION` | First positive objective progress and first completion; alternatives are `COMPLETION` and `OFF` |

The Rewards tab is a preview; it never grants items. Incomplete choices are read-only. Completed entries use Questlog's native collection protocol. The server validation switch does not affect native automatic rewards or change inventory overflow rules.

Notifications honor `toast_on_complete` exclusions. First-progress notices use that same flag unless a quest definition explicitly supplies `"skyweave_compat": {"toast_on_progress": false}` (or `true`). This optional metadata is not required by ordinary journals. Keep it in the owning authoring source if used; do not hand-edit generated quest files. With the notification adapter enabled, native unlock popups/toasts are suppressed. There are no notices for each subsequent counter increment.

Full synchronization is silent. Completed-cycle resets may announce a new start; non-monotonic third-party objectives and resets before completion have limits explained in the [implementation contract](../developers/questlog.md#notifications). Questlog's own dependencies still apply; its client needs Cloth Config even though its NeoForge metadata does not declare that prerequisite.

## Map zoom preferences

**Maps → Hoofprint** edits `config/skyweave/skyweave_compat-hoofprint.json`. Saving or explicitly reloading minimum/maximum zoom and scroll step updates an open map without recentering it; a narrowed range clamps the existing scale. Initial zoom applies only to a new view, with zero using the native initial scale. Resize and reopening preserve a remembered view for the current connection. These preferences never load terrain or change discovery. Invalid file reloads retain the last valid values.

## Iris world text

Under **Rendering → Iris → Preferences**, the shared rendering-client document independently controls unlit text displays, unlit entity nametags and each kind's shader-shadow exclusion. All four preferences default on and apply during the next relevant render. Shadow exclusion omits glyphs/backgrounds without suppressing the entity body. The associated **Fixes** switches still require a restart and control optional loading; explicit false wins. Neither world-text policy requires the island preset, Sable, Veil or Colorwheel.

Ordinary text rendering and entity-body shadows are retained. Item/block displays, signs and custom world interfaces are outside these switches. A modded nametag renderer that bypasses the base entity renderer is not covered.

A text display's native brightness override controls its lightmap. Its `shadow` flag controls the glyph drop shadow, and its shadow radius controls Minecraft's entity blob shadow. These are separate from Iris shadow-map rendering. Enabling full-bright text does not itself stop a display casting a shader shadow.

## Redstone Link GUI

Under **Machines and signals → Redstone Link GUI**, inline fields provide the client click mode and common relocation range. These are upstream settings, separate from Skyweave: Compatibility Patches startup switches. Default `clickMode="SHIFT_SLOT"` requires an empty hand and Shift + right-click on a frequency slot; default `moveRange=24` applies to the relocation tool. Keep the common value consistent on both sides. Client settings are personal; common settings are not server-to-client configuration sync.

## Better Villages configuration writes

`bettervillage.configuration_writes` defaults on when Better Villages 3.3.1 and Library Ferret 4.0.0 are present, on either physical side. It preserves the existing bytes when Better Villages saves an unchanged properties map, avoiding timestamp-only installation conflicts. Changed values, missing files, added defaults and native error handling retain the original writer. Other Library Ferret consumers are unaffected. [Adapter maintenance](../developers/adapters.md) covers dependency update checks.

## Item use after mining with Better Combat

`bettercombat.mining_item_use` defaults on for Better Combat 2.4.0+1.21.1. Stopping partial mining resets Minecraft's attack meter; Better Combat normally treats that reset as combat recovery and briefly prevents item use. This adaptation remembers whether item use was already eligible immediately before that mining reset and preserves that eligibility only in Better Combat's item-use check.

The original attack meter, attack damage, windup, hit and missed-swing recovery, feints, cooldowns, native main-hand priority, and shield activation delay remain unchanged. The exception applies to ordinary item use, including shields, food, and block/item interaction. It neither forces the offhand nor queues a Use action. If combat recovery was still incomplete before stopping mining, native restrictions remain. A genuine attack, another attack-meter reset, a changed weapon/source/timing context, disconnect, or normal meter recovery retires the exception.

This is a client adaptation. A dedicated server does not select its hooks, and Better Combat's native server authority remains in force. Explicit `false` restores Better Combat's original item-use check. Changing the setting requires restarting Minecraft.

## Experimental cauldron particles

`subtle_effects.fwa_cauldron_particles` remains off by default and requires `fwa.amendments_cauldrons`. Besides the scheduled cauldron-use particle height, it binds ripples created by the original Subtle Effects cauldron-drip callback. The original particle creation, count, scale, color, lifetime, sound, and fluid state remain native. For an admitted rectangular surface, the renderer crops the original quad and UVs to the basin and follows the surface actually submitted in that FWA frame, with the native 0.01-block separation. It does not sample a second animation clock or stretch the cropped texture.

The binding belongs to that particle's level, block, resource revision, and resolved surface material. It does not attach ordinary-water ripples or arbitrary nearby effects to a cauldron. An observed source removal, replacement, unload, material change, or resource reload retires that binding; it cannot subsequently adopt a new level or resource revision. Unsupported model shapes, transformed frames, or particle rotations retain native rendering. This experimental candidate still requires native final-consumer, variant, reload, shader, and lifecycle qualification, including rapid remove-and-replace sequences; the startup opt-in is not a pack adoption decision.

## Experimental resource-pack cauldrons

`amendments.redstone_tweaks_cauldrons` corrects the water-color mismatch between the verified Redstone Tweaks 2.4.5 water-level models and Amendments. It defaults off and does not require or enable Fancy World Animations. The client checks the winning model contents for all three water levels, all three powder-snow levels, and lava, separates their existing vessel and content faces in memory, and lets Amendments' native loader handle the layers. Water retains its corrected tint and translucent layer; lava and powder snow remain untinted and opaque. Geometry, textures, UVs, and fill indicators remain supplied by the selected resource pack. No upstream model or texture is bundled, rewritten on disk, or installed as an extra resource pack.

Only the verified model inputs qualify. Other models and changed overrides retain native parsing and report `CAULDRON_MODEL_UNSUPPORTED`; this is a resource-specific fallback, not a resource-pack version upgrade. Successful admission reports `CAULDRON_MODEL_ADAPTED`. Explicit false removes the loading hook, and missing providers leave it inactive. A resource reload reevaluates the current winning inputs. Restart Minecraft to change the startup switch. Final model, opt-out, reload, and combined-animation qualification remains separate from this experimental implementation.

## Diegesis player-model detection

Under **Animation → Diegesis**, **Detect EMF player models on first use** repairs the initial resource scan in Diegesis beta.25. It defaults on when that provider qualifies. Diegesis still decides animation ownership from its native player-model resource checks and refreshes them every five seconds. This uses its global resource-presence policy, rather than a separate per-player model test. Turning the adaptation Off restores the original initial-scan behavior after a full restart. With EMF absent, the native scan remains inactive.
