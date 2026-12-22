# Prison dimension

The Prison is an alpha, protected, shared labyrinth of cells, corridors, galleries, stairs, and large enclosed halls. The content module is bundled with Skyweave: Compatibility Patches and activates alongside Skyweave: Resource Patches. Use matching client and server content.

Operator commands provide temporary entry and personal return-node testing. Natural entrances, earned discovery and stabilization, seamless effects, and finished progression are not implemented. See the [developer contract](developers/prison.md) and [verification limits](developers/verification/prison.md).

## Return to your entry point

Operators can stand on a safe floor and run `/prison enter`, then use `/prison exit` inside the Prison. The server remembers the position and facing of your last successful entry across restarts. If the landing is blocked, clear it and retry. A successful exit uses up the return. This shortcut grants no island visits.

Use `/prison status` for your trip, `/prison cancel` to stop a pending crossing, and `/prison visits` for your count. All paths also work under `/skyweave prison`. The island list, court and room reports, and court entry are previews. They report that the feature is unavailable and leave the world unchanged.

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
