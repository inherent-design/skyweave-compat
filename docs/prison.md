# Prison foundation

The prison foundation is an unreleased development candidate for Create: Skyweave. It provides connected rooms, hallways, a courtyard, and personal return nodes. Operator commands provide temporary test access; natural entrances, challenges, local warps, and finished transition effects are later work.

The content module is bundled with Compatibility Patches and activates alongside Skyweave: Resource Patches. Use a matching client and server pack. Installing standalone Compatibility Patches does not register this content without the pack resource mod.

## Prepare a return node

These commands require operator permission level 2. Work in a review world first. Note the block coordinates of a clear, supported Overworld landing before entering; temporary test access grants no survival progression.

1. Run `/prison enter`. The default courtyard is in region `0 0`; `/prison enter -1 0` selects a neighboring region for boundary review.
2. Place a node in clear space above its floor, for example `/prison node place skyweave:home 75 81 72` with the distributed profile.
3. Run `/prison test-return X Y Z`, replacing the coordinates with the Overworld landing you recorded. The server prepares and checks that destination before crossing.
4. While standing at that landing, run `/prison node bind skyweave:home skyweave:home_cluster`. The cluster ID is operator-authored in this foundation; automatic island identification belongs to later provider integration.
5. Remain at the landing for a second so the server records your actual visit. Run `/prison node state skyweave:home PLAYER true true true`, replacing `PLAYER` with the intended player, to set the operator test discovery, stabilization, and awakening flags.
6. Enter again and activate the physical return node. Another player needs their own visit and node state; your test activation does not grant theirs.

Record the real result of each crossing. Destination preparation is temporary and may show normal dimension loading; this milestone does not claim seamless transport. Move away or run `/prison cancel` to cancel a pending crossing.

## Inspect or repair a mapping

Use `/prison node inspect skyweave:home` and `/prison node validate skyweave:home` before changing a destination. `/prison node reverse skyweave:home_cluster` derives the main-cluster lookup from the same record.

`bind` refuses an already bound node. Use `replace` with the same arguments only after reviewing the intended remapping. `unbind` removes its destination, and `remove` removes a loaded original node block; both retain personal history. Set all three `state` flags to `false` to reset a player's test activation explicitly.

`bind-satellite NODE CLUSTER ISLAND` records a separate satellite test target from an actual safe landing after its parent main mapping exists. `reverse-target CLUSTER ISLAND` inspects that mapping. This records the target without implementing local-warp gameplay or granting an unvisited destination.

## Travel and recovery

Travel accepts the player, carried inventory, and equipped gear. Dismount and set down Carry On contents first; shoulder entities, passengers, and leashed mobs are also refused. The landing must have solid, harmless support and clearance for the player's standing size, remain within world bounds, and be outside moving-storage coordinates.

An inactive, stale, obstructed, or unavailable destination leaves the crossing uncommitted. If feedback reports an uncertain result, inspect the player's actual location before trying again. Ordinary death, respawn, and grave recovery retain their native owners; the development candidate has passed original death, physical grave claim, repeat-claim refusal, and recovery of item components and carried-container contents in the task world. This does not change the native XP or grave rules.

Prison protection requires supported Carry On, Create, and Sable guards when those providers are installed. A saved prison world refuses to open with a missing required guard. Restore the supported setting or provider; do not delete its generation marker, reset its world, or disable protections to force a load.

Generation settings apply when a prison world is first created. Editing its profile after generation is refused rather than regenerating occupied rooms. See [development and authoring](developers/prison.md) for the editable data and qualification boundaries.
