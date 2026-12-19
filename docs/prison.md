# Prison dimension

The Prison is a protected, shared labyrinth of cells, corridors, galleries, stairs, and large enclosed halls. The content module is bundled with Skyweave: Compatibility Patches and activates alongside Skyweave: Resource Patches. Use matching client and server content.

Operator commands provide temporary entry and personal return-node testing. Natural entrances, earned discovery and stabilization, seamless effects, and finished progression are not implemented. See the [developer contract](developers/prison.md) and [verification limits](developers/verification/prison.md).

## Existing worlds

The current source retains only `skyweave_prison:spatial_labyrinth`. The earlier `labyrinth` and `authored_labyrinth` generator codecs and template-yard commands are removed. The dimension ID remains `skyweave_prison:labyrinth`; it is distinct from its generator type.

Treat this as a new-world boundary for saves containing either removed generator, including saves that have not generated Prison chunks. Their saved dimension descriptors may still require the removed codec. There is no automatic migration, terrain conversion, or fingerprint rewrite. Preserve a complete backup and the exact previous pack and mod artifacts. Recover an earlier public world with its matching Create: Skyweave 0.33.0 and Compat 0.54.0; an unpublished authored world requires its original development cohort. Do not delete a dimension folder or edit `level.dat` to force an upgrade.

Spatial saves also require their original profile and layout revision. A changed profile refuses rather than reinterpreting occupied terrain. A fresh native old-save/refusal and current spatial reopen matrix remains required before a playable release is qualified.

## Prepare a return node

These commands require operator permission level 2. Use an owned review world. Record a clear, supported Overworld landing before entering; temporary commands grant no survival progression.

1. Run `/prison enter`. `/prison enter -1 0` selects a neighboring spatial district.
2. Choose clear space above a solid floor and run `/prison node place skyweave:home X Y Z` with its actual block coordinates.
3. Run `/prison test-return X Y Z` using the recorded Overworld landing. The server prepares and checks the destination before crossing.
4. At that landing, run `/prison node bind skyweave:home skyweave:home_cluster`. Cluster identity is operator-authored; automatic island detection is future work.
5. Remain at the bound landing for a second to record the current proximity-based visit. `/prison node state skyweave:home PLAYER true true true` explicitly sets that player's test discovery, stabilization, and awakening flags.
6. Enter again and use the physical node. Another player needs their own visit and node state.

The visit check concerns the bound safe landing, not island-wide discovery. A guessed island center, flyby, or another player's history grants no visit. Current transport may show ordinary dimension loading. Move away or run `/prison cancel` to cancel a pending crossing.

## Inspect or repair a mapping

Use `/prison node inspect skyweave:home` and `/prison node validate skyweave:home` before changing a destination. `/prison node reverse skyweave:home_cluster` derives the main-cluster lookup from the same record.

`bind` refuses an already bound node. Use `replace` with the same arguments only after reviewing the remapping. `unbind` removes its destination, and `remove` removes a loaded original node block; both retain personal history. Set all three `state` flags to `false` to reset test activation explicitly.

`bind-satellite NODE CLUSTER ISLAND` records a separate satellite test target from an actual safe landing after its parent mapping exists. `reverse-target CLUSTER ISLAND` inspects it. These commands do not implement a satellite warp or grant an unvisited destination.

## Travel and recovery

Travel accepts the player, carried inventory, and equipped gear. Dismount and set down Carry On contents first. Shoulder entities, passengers, leashed mobs, and vehicles are refused. The server checks support, clearance, hazards, world bounds, and moving-storage exclusions at use time.

An inactive, stale, obstructed, or unavailable destination leaves the crossing uncommitted. Inspect the actual player and destination after an uncertain result before retrying. Existing grave and inventory owners remain authoritative; temporary test access does not qualify every recovery or multiplayer path.

The old capture, guide, preview, import, and assembly workflows are retired. Axiom remains an independent building tool. Editing blocks or saved templates does not change the procedural generator.
