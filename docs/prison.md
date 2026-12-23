# Prison dimension

The Prison is an alpha, protected, shared labyrinth of cells, corridors, galleries, stairs, and large enclosed halls. The content module is bundled with Skyweave: Compatibility Patches and activates alongside Skyweave: Resource Patches. Use matching client and server content.

Operator commands provide temporary entry and personal return-node testing. Natural entrances, seamless effects, and finished progression remain future work. See the [developer contract](developers/prison.md) and [verification limits](developers/verification/prison.md).

## Operator entry and return

Use `/skyweave prison enter` from a stable floor. Inside, `/skyweave prison exit` returns to your last successful entry position and facing. Use `/prison` as a short alias. Your return survives reconnect and restart. If the landing is blocked, clear it and retry. The return clears after a successful departure. It grants no island visits or exit discovery.

Use `/skyweave prison status` to inspect your exit eligibility and pending trip. Its Cancel link belongs to that trip. `/skyweave prison visits` separates island visits, discoveries, and operator-authored destinations. The island directory remains unavailable.

## Try a generated island exit

Use a new review world with matching revision 3 content on both sides and a supported Sky Archipelago Overworld. An operator can run `/skyweave prison courts 0 0` to list generated chamber coordinates and island centers. Try adjacent regions if the list is empty. Looking up an island gives no visit credit.

In construction 5 or later, add `housing` to the listing command to see the housing styles and a room directory link for each exit.

Temporary entry and return require operator permission level 2. Your entry point is saved automatically.

Land on clear, solid ground on the listed main island in the Overworld. Stay there outside spectator mode for a moment so the server can record your visit. Use `/skyweave prison visits` for personal totals. Check the specific exit with `/skyweave prison status` after entry.

Click the `/skyweave prison enter court` line under that exit to put the command in chat. Check the three coordinates, including the height, then send the command to move yourself. The shorter `/skyweave prison enter 0 0` takes you to the first chamber in region 0 0.

You arrive two blocks to one side of the white exit. Type `/skyweave prison status` there to check your own island visit and exit discovery. You can also check from the white block or one or two blocks directly north, south, east, or west on the same floor. Stand where there is a clear path. Only you get the reply. Checking gives no progress and leaves any crossing alone.

With chat closed, a new check replaces the previous answer. Discovering an exit also clears the old answer from the screen. Open chat to read the earlier checks and the discovery message in order.

If you have visited the island, walking into the white block can start a crossing immediately, even on your first discovery.

Unloaded islands take longer to prepare. Stay on the white block. Use Cancel to stay here.

Before you cross, check for passengers, pets on your shoulders and leads in your hand. A lead attached to a boat also stops the crossing. Set down anything you picked up with Carry On. Your inventory and equipped gear come with you.

If the exit refuses you, use `/skyweave prison status` to check what still needs attention. You keep the discovery. Once you have dealt with the problem, step out of the white block and walk back in. Taking a new lead while the island loads cancels the crossing.

If you find the exit first, the white block announces your discovery once. Walking back in reminds you which visit you need. Use `/skyweave prison status` to check what the server recorded. If visit detection is paused, ask an operator for help before making the trip.

When testing with another player, leave the landing clear for them. If they step onto your arrival spot while you enter, you stay in the Overworld. Wait for them to move aside, then send the entry command again.

Entry alone gives no discovery. Walk into the white block and remain there while the server checks for a safe landing. Dismount first. If you discover the exit before visiting the island, you keep that discovery. Step away from the white block and use `/skyweave prison exit` to return to your saved entry. Use `/skyweave prison test-return X Y Z` only for an explicit coordinate test. Visit the island before trying its exit again.

Stay in the exit while the server looks for clear ground. It waits for the terrain and any saved occupants to load before checking the landing. If the island center is unloaded, the server can check another promising spot on the same main island first. A wet, blocked or occupied spot can send the search elsewhere on that island. You can walk out or use `/skyweave prison cancel` to stop the crossing.

If you already have a crossing in progress, wait for it to finish or use `/skyweave prison cancel`. Checking another exit during that time leaves your current crossing alone. If all crossings are in use, the server declines your request. Step out of the white exit, wait a moment and walk back in. Standing still will not start a new crossing.

You can only cancel your own pending crossing. Look for **Travel cancelled**. If you ask again, the server tells you that you have no crossing to cancel. Your visit and discovery still count. Step out and back in to try again.

If another player steps onto your landing during the final check, you stay in Prison. Walk out of the white exit and back in to search again.

At normal tick speed, the exit waits up to 30 seconds for an unloaded island or five seconds if its center is already loaded. If time runs out, the crossing stops. While you remain in the exit, `/skyweave prison status` confirms your visit and discovery. It can also tell you if time ran out before the exit chose an area or checked the ground. Step clear and check again. If you see a reminder to walk back in soon, the exit still remembers an area to try. If you stay within two blocks and return within five seconds at normal tick speed, the exit can check the last promising area first. It still checks that the landing is safe.

You keep your visit and discovery even if the server finds no safe landing. If the server has paused visit detection, previously discovered exits still work for islands you already visited. Keep older worlds on their recorded layouts.

## Explore a furnished court

As an operator, run `/skyweave prison courts 0 0 housing` for region 0 0 or substitute your region. Click the `/skyweave prison rooms` line for your exit and send the suggested command. Each page links to the other two floors. Keep the exit coordinates in the command, even if the room you want is on another floor.

When you follow a link, the new **Prison guide** replaces the previous page on your HUD. Open chat to see earlier directions and use their links again. Check the heading before you start walking.

| Page     | Door height | What to look for                                       |
| -------- | ----------- | ------------------------------------------------------ |
| `lower`  | Y55         | Cells, showers, restroom, checkpoint and guard room    |
| `middle` | Y85         | Mess hall, kitchen, laundry and maintenance            |
| `upper`  | Y115        | Administration and a mix of rooms that varies by court |

After using the exact `/skyweave prison enter court` suggestion, select **Entry to hall** on any room page and send the command. The walk starts two blocks east or west of the white exit. If you arrived another way, check the starting coordinates first. Follow the turns around the white block and down any stairs to the ground hall at Y49. Use the link at the bottom to reopen your room page.

Select an underlined room name and send the suggested command for a list of turns. For example, choose **Middle**, send the suggestion, then select **Maintenance**. Read each row from left to right. A vertical bar separates two moves. Reach the first set of X Y Z coordinates before starting the second move. Yellow text marks stairs. Keep going in the same direction across the landings until you reach the listed height.

For example, `Descend north  209 85 710 | Walk east  217 85 710` means to descend to Y85, then cross that landing to the east. If two landings look alike, open chat and hover over the yellow move. Check its number, starting coordinates, stopping coordinates and next turn. The move on the other side of the bar has its own hint.

If you lose your place, stand still on the route. Open chat, recall the route command with the up arrow and add `next` at the end. For example, use `/skyweave prison rooms 213 97 726 lower hall next` on the way down or `/skyweave prison rooms 213 97 726 lower 2 back next` on the walk from the restroom to the hall.

Read the numbered move and its next turn. At a corner the guide shows the new direction. Use **Check again** after walking or **Full route** to see all the moves. The guide uses the block under your feet and your height on the stairs. If you stand to one side or step inside a room, it can lose your place. Use the full route to find the line again.

To follow a cyan link, open chat and click the link. Check the command in the input box. Press Enter to send it or Escape to leave it unsent.

At the doorway, select **Show return route** and send the suggestion. The last turn brings you back to the ground hall, four blocks from the base of the exit chamber. Reopen the page and use **Hall to entry** to retrace the walk to your starting spot. The directions stop two blocks short of the white exit. Selecting a link only fills in the command.

If you prefer the short directions, face the direction on the page from the ground hall. Left and right refer to that view. Go to the listed stair coordinates, then follow the floor directions. The room coordinates give your standing position in the doorway. The directory shows the original plan. It cannot tell you whether someone has blocked the way.

In a fresh construction 8 world, look for a white toilet at the back of each restroom stall. The bowl faces the aisle. The partitions leave a dry route to the shared washing counter. Older layouts keep their original fittings.

In construction 7 or later, look for a glass ceiling in a lit passage at Y49. You can see the bridge above it. Walk 24 blocks along the passage in either direction, turn left or right and follow the stairs back toward the glass. One branch reaches Y55 and the other reaches Y61. Cross between them using the short stair and metal deck above the glass. The level passage stays open underneath. Operators can use `/skyweave prison courts` with the region coordinates to find these junctions and see which side leads to the lower walk.

In construction 6 or later, check the height in the chamber listing. The white exit can be at Y49, Y73 or Y97. If you arrive upstairs, descend two or four flights to the ground hall at Y49. To find the exit again, look for a row of three floor lights at the foot of the stairs. Follow the switchbacks up to the white doorway.

In a new world with furnished construction (versions 2 through 7), follow the lit approach from the exit chamber. Climb either court stair to the first crossing and turn through the side opening. The passage beside the court serves housing, guard, and wash rooms. The narrow stair at the junction loops back to the higher court crossing. The longer stair behind the turn climbs to the dining and service rooms, then to the offices and other upper rooms.

In versions 3 through 7, follow a housing aisle to its far end and turn through the side passage to return to the main corridor. From the mess hall, take the gallery stairs and follow the rear service passage back down to the public floor. At the long stair landing, a passage behind the court leads to the opposite wing. Some regional tunnels also have a higher route that descends back to the main path.

In versions 4 through 7, look under the mess gallery just past the stairs for the kitchen serving window. From the gallery, turn up the stairs near the rear door for a view over the tables. The archive, library and forge also have overlooks. In the chapel, a final flight near the front leads up to the highest gallery. Retrace your steps to rejoin the service passage.

In versions 5 through 7, the first pair of stairs in a stacked cell block leads to the middle decks. Look for a stair that crosses the far end of the hall. Climb it, turn back along the highest cells, cross the upper bridge and descend near the entrance. In a radial block, the two inspection walks meet over a glass booth. To stay on the ground floor, walk between the stairways before turning around the booth. The far side passage leads back to the public corridor.

Try the workstations with your own materials. A room can contain a working loom, furnace, crafting table, smithing table, or anvil. Furnishings such as cots, sinks, and desks mark the room's purpose. The protected dimension still prevents general harvesting, placing blocks, or claiming a bed.

In the forge, follow the workbench row from the door. The furnace comes first, then the smithing table and anvil. Bring fuel and something to smelt. The furnace is shared. A friend who opens it can collect your result. Pick up any materials you want to keep before you leave.

To eat, drink or throw a splash potion, aim into open space or at an ordinary wall. Leave the main hand empty to try the offhand. A working container or station takes priority when you face it. Sneak to use the held item there instead.

A splash water bottle can put out a burning player. Fires, candles and campfires in Prison stay lit when the water hits.

Look for cracked stone at the back of the maintenance room. Stand close and mine both blocks with a suitable pickaxe to enter the supply recess. Everyone can use the opening, even after a restart. A nearby player may pick up the bricks. Other walls remain protected.

If a crafting table changes on first use without opening, use it again. Other players can see and use ingredients left on a shared workbench. Pick up any materials you want to keep before leaving.

A workstation can close if you walk away or someone removes it. Replacing the table with a matching block does not restore access. An anvil can wear out with use.

With Chalk enabled, hold chalk and press **Use** on a nearby wall or floor to mark your way back. White dots show up better on dark flooring than on the pale quartz beside an exit. Each dot costs durability. Stand upright to open a supply barrel or workbench while holding chalk, or aim beside it to mark the location.

To erase one dot, select an empty slot, aim at that dot, and tap **Attack** once. Check that any dot on the adjoining face is still there. Mining the whole mark block can clear several faces at once.

To point out a location to another player, check your Ping Wheel channel and location binding. Create: Skyweave starts with **G**. Pings and navigation marks grant no island visit or exit discovery.

## Prepare an operator-authored return node

These commands require operator permission level 2. Use an owned review world. Record a clear, supported Overworld landing before entering; temporary commands grant no survival progression.

1. Run `/skyweave prison enter`. `/skyweave prison enter -1 0` selects a neighboring spatial district.
2. Choose clear space above a solid floor and run `/skyweave prison node place skyweave:home X Y Z` with its actual block coordinates.
3. Run `/skyweave prison test-return X Y Z` using the recorded Overworld landing. The server prepares and checks the destination before crossing.
4. At that landing, run `/skyweave prison node bind skyweave:home skyweave:home_cluster`. This mapping uses the cluster ID you supply.
5. Remain at the bound landing for a second to record the current proximity-based visit. `/skyweave prison node state skyweave:home PLAYER true true true` explicitly sets that player's test discovery, stabilization, and awakening flags.
6. Enter again and use the physical node. Another player needs their own visit and node state.

For operator-authored nodes, only your presence near the bound safe landing counts. Current transport may show ordinary dimension loading. Move away or run `/skyweave prison cancel` to cancel a pending crossing.

## Inspect or repair a mapping

Use `/skyweave prison node inspect skyweave:home` and `/skyweave prison node validate skyweave:home` before changing a destination. `/skyweave prison node reverse skyweave:home_cluster` derives the main-cluster lookup from the same record.

`bind` refuses an already bound node. Use `replace` with the same arguments only after reviewing the remapping. `unbind` removes its destination, and `remove` removes a loaded original node block; both retain personal history. Set all three `state` flags to `false` to reset test activation explicitly.

`bind-satellite NODE CLUSTER ISLAND` records a separate satellite test target from an actual safe landing after its parent mapping exists. `reverse-target CLUSTER ISLAND` inspects it. These commands do not implement a satellite warp or grant an unvisited destination.

## Travel and recovery

Travel accepts the player, carried inventory, and equipped gear. Dismount and set down Carry On contents first. Shoulder entities, passengers, leashed mobs or boats, and vehicles are refused. The server checks support, clearance, hazards, world bounds, and moving-storage exclusions at use time.

An inactive, stale, obstructed, or unavailable destination leaves the crossing uncommitted. Inspect the actual player and destination after an uncertain result before retrying. Existing grave and inventory owners remain authoritative; temporary test access does not qualify every recovery or multiplayer path.

The old capture, guide, preview, import, and assembly workflows are retired. Axiom remains an independent building tool. Editing blocks or saved templates does not change the procedural generator.
