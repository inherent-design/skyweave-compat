# Operator tools

[Configuration overview](../configuration.md)

## Wayfinder

`navigation.wayfinder` enables the server command and native client Mod+X binding (Command+X on macOS, Control+X elsewhere). `navigation.wayfinder_dh` adds client targeting through the pinned DH integration. Both switches default on and apply at process startup; DH is optional.

The **Maps → Skyweave: Compatibility Patches** page separates live **Debug messages** from server **Wayfinder policy**. `config/skyweave/skyweave_compat-wayfinder-client.toml` is a local client preference: messages default off and change immediately on save, including while connected to a dedicated server. Only the requesting operator receives diagnostic states. It grants no permission and does not change server work limits. Minecraft Controls owns key rebinding.

`config/skyweave/skyweave_compat-wayfinder.json` owns access, cooldown, placement and work limits. These values apply when a local server starts, including an integrated server. A client copy never administers a remote server. Spectator mode, riding and fall-flying remain ineligible. An explicit command without a compatible client retains native command feedback; an accidental non-operator Wayfinder shortcut remains silent.

| Setting                 | Default    | Meaning                                                                                            |
| ----------------------- | ---------- | -------------------------------------------------------------------------------------------------- |
| `operatorsOnly`         | `true`     | Require native operator permission level 2; false explicitly permits other players                 |
| `cooldownTicks`         | `0`        | Successful-warp cooldown in server ticks; zero disables it                                         |
| `placementLookupHeight` | `16`       | Search up to this many blocks above the target for safe support, 0–64; zero checks only the target |
| `stepsPerTick`          | `256`      | Cells or LOD bands evaluated per query slice                                                       |
| `concurrentRequests`    | `4`        | Simultaneous server requests; destination chunk work is bounded separately                         |
| `requestTimeoutTicks`   | `200`      | Stalled client reads and destination-load timeout; progressing rays do not expire by distance      |
| `blockedBlocks`         | Hazard IDs | Block IDs or `#namespace:tag` entries excluded from footing and body space                         |

Lookup stays in the targeted column and never searches downward. The original hit must remain valid; blacklist, fluid, body-space and build-bound checks still apply. A hit on the underside of a block remains ineligible.

Existing policy files containing `debugMessages` or `hideHotkeyPermissionMessage` require a deliberate one-time edit before starting. Remove those retired fields from the server policy while preserving all access and work values. To retain a personal visibility choice, set `debugMessages` in the client TOML instead; `true` enables local operator feedback. Loading does not rewrite or migrate either file. Old and new optional protocol versions do not negotiate: use matching Compat builds for the hotkey and live statuses, or the native loaded-terrain command path.

There is no footing whitelist or maximum-distance setting. Missing optional block IDs match nothing. The default blacklist covers fluids, fire, magma, cactus, berry bushes, wither roses, powder snow, campfires, pointed dripstone, cobwebs and portals. Native collision and available body space remain mandatory after policy edits. Invalid IDs, duplicate entries and out-of-range work limits fail validation.

## Structure search

### Structure search commands

Operators can search by family, structure ID, or tag:

```text
/skyweavecompat structures search 24000 family=villages
/skyweavecompat structures search 24000 structure=ctov:medium/village_plains
/skyweavecompat structures search 24000 structure=#minecraft:village
/skyweavecompat structures status
/skyweavecompat structures page 2
/skyweavecompat structures cancel
```

Results are verified native starts; clicking coordinates prepares a teleport without moving the player automatically. Queries keep up to 64 nearby matches, ten per page. Verification can generate and save early chunk metadata. Incomplete or unsupported coverage does not establish absence. Island-discovery results instead describe planned island centers.

### Search budgets

`config/skyweave/skyweave_compat-search.json` configures operator discovery under **World → Sky Archipelago → Structure search**. It uses the shared validated JSON editor and is excluded from saved generation identity. Publish changes with the owning server’s [policy reload command](#server-policy-reload); existing searches keep their captured work budgets. Changing a search budget does not require a fresh world. Searches cover the selected radius without a whole-search time limit. Legacy `candidateLimit` values become `membershipBatchSize`; legacy `timeLimitSeconds` is ignored. Loading an older file does not rewrite it.

| Field                 | Default | Range                                     |
| --------------------- | ------- | ----------------------------------------- |
| `membershipBatchSize` | 65536   | 16–65536 retained membership records      |
| `concurrentChunks`    | 2       | 1–2 native requests                       |
| `tickBudgetMillis`    | 5       | 1–10 milliseconds of per-tick bookkeeping |

`c2me.structure_search`, under **World → C2ME**, enables saved-start discovery through the supported C2ME storage backend. It defaults on with its dependencies. Disabling it while C2ME replaces native storage leaves historical coverage incomplete; it does not change terrain generation. Vanilla storage needs no C2ME adapter.

These are separate bounds. Metadata checks use at most one active batch across successive jobs; only native verification requests hold chunk leases. The tick budget does not interrupt a single native generation operation, so minimum-status requests use the verified asynchronous engine path. Results remain provisional until the supported domain is exhausted. Cancellation and partial results relinquish search leases; shared native generation may finish independently. [Command usage](#structure-search-commands) distinguishes structure verification from metadata-only island discovery and ordinary synchronous `/locate`.

## Server policy reload

After editing the owning server’s policy file, an operator or server console can run:

```mcfunction
/skyweavecompat settings reload wayfinder
/skyweavecompat settings reload search
```

These permission-level-2 commands validate the complete existing file and apply it on the owning server thread. The command accepts the request first and reports the actual application outcome when it finishes. Invalid or unreadable files retain the active policy. Each command accepts only its declared policy. Search requires the terrain adaptation, and Wayfinder has its own admission switch. The `/skyweavecompat settings wayfinder` and `/skyweavecompat settings search` branches also support inspection, staged edits, review, saving and applying saved values. Use tab completion to find the available operations and fields.

New requests use the published policy. Existing jobs retain their captured work limits and deadlines; reduced concurrency limits new native requests while outstanding work drains. Wayfinder rechecks current permission and both captured/current hazard exclusions before landing. Identical reloads leave the effective revision unchanged. Startup loading still reads the policy normally.

The configuration screen opens the installation workspace Home directly. Saving Wayfinder or search there changes installation defaults and leaves the current server policy intact. During singleplayer play, open **This world → Edit world policies** to edit the running Wayfinder or structure-search policy. The shared editor reports persistence and application separately. This requires operator permission on the current integrated server. Other settings stay in the installation workspace, with registered COMMON settings retaining their native shared-process behavior. Use the native operator commands for remote servers. Operational policies do not alter saved terrain identity.
