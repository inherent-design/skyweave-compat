# Prison content and integration

`prison/` owns the independently registered Prison content bundled with Compat. Resource Patches opts the pack into that content; standalone Compat without the resource mod does not register its dimension content. Compat owns optional Create, Sable, and Carry On bridges, while the module owns blocks, generation, saved identity, node authority, protection, and player transport.

The retained generator is `skyweave_prison:spatial_labyrinth`. The dimension and dimension type remain `skyweave_prison:labyrinth`. Foundation and authored-template codecs, the yard, capture/history/guide commands, and the weighted/WFC experiment are retired. Do not restore one of those paths to mask an incompatible saved descriptor.

## Geography and generation

New pack worlds use the `skyweave_prison:court_network` profile at layout revision 3 and construction version 8. The generator ID stays the same. For the current review, start with the [qualification notes](verification/prison.md).

For revisions 1 and 2, `PrisonSpatialPlanner` produces immutable local structural plans from the seed, district coordinates, and explicit layout revision. `PrisonSpatialPlan` owns intersections, air, clearance, rotations, and chunk emission without game APIs. `SpatialPrisonGenerator` realizes only the requested chunk and provides matching base-column and height queries; it does not read neighboring chunks or player progress.

Revision 2 combines repeated prison fabric, two levels of cells, winding circulation, monumental enclosed halls, galleries, bridges, and stairs. Districts are currently 256 blocks wide; this is the retained prototype's geometry, not a promise of final regional grammar. Matching border routes and negative/native-edge coordinates have dedicated tests. Any optional cache must preserve recomputation and bounded ownership.

The profile codec accepts the existing stable full-cube palette and a native stair block. The seed binds once. Layout revisions 1 and 2 remain explicit; existing occupied geometry must not change under its original fingerprint. `PrisonTerrain.Point` supplies operator entry geometry without retaining the removed piece catalog.

The pack owns `authoring/prison-spatial.json` and `scripts/prison_spatial.py`. That producer writes the profile, generator envelope, and normal dimension selection. Keep the existing spatial identity and revision when only promoting its selection. Geometry changes require a deliberate revision/profile boundary and affected qualification.

## Court network

Revision 3 adds a saved construction policy and binds the Overworld generator, resolved island settings, and admitted terrain fingerprint before terrain access. `PrisonTerrainProfiles` projects accepted main terrain plans through the existing terrain feature. With that feature off or an unsupported generator, there is no automatic island source. The network still connects regions. A changed provider identity refuses reuse of the recorded layout.

`CourtNetwork` fits the chamber and capped court inside each anchor's nearest-point region. All regions clip the same global corridors and complexes. Two protected flights lead to crossings six and twelve blocks above the court floor. The solid night ceiling and its cap are separate from light propagation and dimension time.

### Court ceiling

The client indexes received `night_ceiling` blocks in the Prison. `NightCeiling` processes up to eight changed chunks each tick, skips sections without the block and partitions each horizontal mask into rectangles. After entry, up to six of the eight slots favor a five-by-five area around the player. Oldest requests use the remaining slots. Replacing a sky block invalidates the chunk. Unloading drops its geometry and disconnect clears the level reference. A chunk with more than 64 rectangles keeps its static model. The renderer checks for a received chunk before drawing and removes evicted entries every twenty client ticks. This covers a view radius reduction that drops chunks without individual unload events.

Iris can composite over geometry drawn at the block entity stage. The client draws one batch of visible, compiled undersides at NeoForge’s `AFTER_LEVEL` stage, after level rendering returns and before the vanilla hand depth clear. It requires the main perspective camera, the current main framebuffer with its original color and depth textures, and the matching viewport. The client skips the batch when these checks fail. It never rebinds the framebuffer or allocates another view.

The position-only shader in Resource Patches uses the camera-relative world direction for a fixed midnight sky. The client supplies the actual reciprocal viewport size as `SkyPixel`. The vertex stage allows a bounded difference from the backing depth for subpixel jitter. The pass tests terrain depth and disables depth writes, so check opaque occlusion and inspect effects such as translucent particles that may leave no depth.

The solid block model remains visible during compilation or if the shader cannot load. The pack stitches the End sky sprite into the block atlas and applies color and light to the underside vertices. The block still emits zero light. Use `-Dskyweave_prison.staticCeiling=true` in a separate comparison process to force this path and skip the directional index.

Use the [packaged client observer](testing/packaged-client.md) to check the actual sky on both sides of resource reload. Inspect occlusion, chunk edges, shadows, motion, disconnect and performance with the selected shader pack on and off. Geometry tests and recorded draw submissions cannot establish visible output.

## Furnished construction

The profile keeps the earlier construction version 1 without wings. Version 2 requires a saved room policy. Each complex reserves two bands beside the court before emitting rooms. `CourtRooms` selects two or three housing styles, always including the local character's primary style. Seventeen rooms occupy the two bands at floor offsets 6, 36, and 66. The upper mix varies by anchor. Each room must fit its reserved envelope. Construction version 3 adds a required saved route policy. Versions 1 and 2 omit it and keep their original corridors. Use a fresh world for a different construction version.

Construction version 4 keeps the route policy and requires the gallery materials. The tall mess, forge, library and archive gain a second three-wide walk at offset 12 above the room floor. The chapel climbs to offsets 12 and 18. Transverse masonry flights rise from the inside of a landing, leaving the existing service route open. The upper floors use Deco platforms with sheet metal and glass parapets.

The kitchen window starts beyond the first flight. Its sill, side posts and lintel close the gap between room shells. The bench forms use dry bottom oak slabs. Neither these details nor the upper inspection bays allocate additional block entities, loot or action claims.

Construction version 5 and later require `cell_masonry`. A stacked gallery has four bays on each side at floor offsets 0, 6 and 12. Two three-wide transverse stairs rise in opposite directions, with bridges on the middle and upper walks. Only the original middle bays draw cache rolls. The other sixteen count toward the cell budget without changing fitting seeds.

Radial housing has a second stair and an inspection walk over the booth. Dormitories gain reading benches along the back wall. Isolation cells keep their sanitary fixtures behind deeper thresholds. The room program, exits and rear returns keep their original positions.

The level 2 command `/prison courts <region_x> <region_z> housing` lists housing doors and suggests a room directory for each exit in construction 5 or later. Run `/prison rooms <exit_x> <exit_y> <exit_z> lower` for the first six rooms. Substitute `middle` for six more or `upper` for the last five. All pages use the exact exit Y. An adjacent block or the same X/Z on another floor fails.

Successful room pages and directions use the private `skyweave_prison.authoring.guide` message with one rich text argument. In closed chat each guide hides the wrapped lines of older guides. Opening chat shows the original history and links. Room navigation suppresses the admin broadcast so operators can follow different routes at the same time. Exit instructions, court listings and command errors stay separate. Check both chat states after following a route link to a shorter page.

Append `hall` after the floor for directions from the exact court arrival to the ground hall. Append `hall back` for the reverse. The guide starts at `Socket.approachX()`, which keeps the arrival in the exit chunk. Regional entry always arrives on the east side and can differ. The path goes around the trigger, descends any switchbacks and ends four blocks toward the court from the base of the chamber. The footer reopens the same floor.

Select a room to suggest the same command with a one-based door number. For example, append `middle 1` after the three exit coordinates for Maintenance and `middle 1 back` for the reverse walk. The upper page rejects door 6. The outward and return guides use the same list of standing positions in opposite orders. Every turn names its compass direction and distinguishes a level walk from stairs. Both links retain the level 2 permission check. Neither walk includes the exit trigger.

Append `next` to any of the four walking commands, after `back` when returning. Only a grounded, living player in the Prison can use it on foot. The command takes the player's block X/Z and standing Y, even when the command source has another origin. It uses the same planned route and level 2 access as the full guide. It reads no chunks and stores no progress. A match says nothing about obstacles ahead.

`RoomDirectory.nextMove` assigns a corner to the outgoing move. It counts from the low landing of each flight in both travel directions and accepts either half of a stair at its planned height. No unique match gives a private reminder to consult the full route. At the last waypoint the reply suggests the reverse walk. `CourtNetworkTest` checks the matcher against the generated floors along both walks, including rotations, switchbacks and the two long climbs to the upper rooms.

`RoomDirectory` replays the room selection from the saved policy, salted seed and main key. It uses the housing approach to locate each first stair and turns along the outer corridor to the room's own door. Only standing coordinates are displayed. The command resolves the exit's district without searching for other courts or requesting terrain. It grants no progress and cannot check for later changes to a room.

The dedicated and client observers use `HousingSurvey` to locate both a stacked gallery and a radial wing. The survey expands from the entry district to at most eight rings, with a smaller limit if provider spacing and halo require it. It reads up to 1024 distinct provider cells, including rejected cells, using a temporary map for overlapping queries. A hit requires an accepted main, the matching fitted socket and the actual room shell at the clipped door.

### Connected routes

`DistrictRoutes` derives a shared border position from the world seed, axis and signed edge coordinates. Each arm reaches the region center. One feeder links each chamber to its regional arm and the shorter inter-island links use one of two Manhattan elbows. The optional detour rises six or twelve blocks above the level crossing on paired three-wide flights. Each side checks the same enlarged planning neighborhood for conflicting chambers and feeds. If both lateral positions conflict, only the ground path is built. The planner reads island metadata without requesting neighboring terrain.

Construction 8 changes the orientation of white toilets. In a restroom, the tank belongs against the wall behind the two stalls. In isolation cells it belongs against the opposite local wall. `RoomInterior.fit` converts the intended open side to the provider's tank direction before wing reflection and court rotation. The conversion only applies to `TOILET`. Fitting positions, seeds, loot and shell geometry retain the same draw order. Versions 2 through 7 keep the old facing when generating more chunks. No load or repair hook changes placed blocks.

Use separate worlds and matching profile markers. Check [both regional ends of the restroom](testing/world-generation.md#following-room-directions) before reviewing the installed models on the client.

Construction 7 adds `paired_percent` to the route policy. Where the first raised route fits, both districts use the same signed border coordinates and a separate random draw to decide whether to try a second. The other side must pass the same clearance checks against nearby chambers, feeders and shortcuts. A blocked side leaves the original single flight intact. The two runs use opposite rises of six and twelve blocks and connect across the middle by a six-step stair. The upper walk uses the selected Deco catwalk above DnD sheet metal. Glass closes both ends of the light well over the level trunk.

Each clipped plan reports the same `CourtNetwork.Crossing` for a shared junction. The coordinate names the center of the Y49 passage. Facing east along an X passage or south along a Z passage, a positive side puts the lower branch on the right. Both court listings include directions, even when the district has no return chamber. The metadata comes from the plan without inspecting terrain or player data.

`WingRoutes` links the rear of thirteen gallery families to a service passage and stairs six blocks above their main entrance floors. Return passages reach the far end of housing. The checkpoint and guard room share a staff door and an observation stair. The inspection deck stops before the maintenance partition. A passage behind the court links both wings at floor Y84. A second can open at Y114. The reserved side bands still constrain the shape of each wing. Construction 6 bends the Y84 crossing around the tallest return chamber. Regional through routes remain level. More varied branch growth remains open.

### Return chamber heights

Construction 6 and later require `node_levels`. The saved middle and upper percentages select a candidate rise of 24 or 48 blocks. The remainder stays at ground level. `NodeStairs` rolls once from the network seed and main key without consuming the room or court random sequence. Each endpoint can use half the distance remaining after the direct Manhattan link within the target of twice projected separation plus 64. The two stair options cost 46 or 88 centerline steps. Check neighbors within 240 projected blocks. Farther diagonal links have enough spare distance for two full rises. Close spacing can lower the selected landing without moving the projected X/Z.

The ground hall retains three-wide central and perimeter paths. For elevated exits, two or four masonry flights reverse on enclosed landings. The upper room has a quartz surround. `Socket.exitY()` is the single standing height for commands, entry and destination checks. Only the matching height and projected X/Z resolve the main island. Housing directions begin at ground level. Versions 1 through 5 keep their original exits at Y49. Use a fresh world to change construction or weights.

Both forms of `/prison courts` print a level 2 `/prison enter court <exit_x> <exit_y> <exit_z>` command per exit. Use absolute Prison block coordinates. The regional command still selects the first socket and lands east of it. Exact entry selects one unambiguous generated socket and lands two blocks east, or west when east would cross a chunk edge. This keeps the live exit in the arrival ticket. A missing marker, changed plan or rejected main cancels the transfer. The server checks these again after the cancellable teleport event.

Temporary entry, test return and node travel reject a living, non-spectating player inside the requested standing box. A player who steps in during the event also blocks arrival. Island returns still search for a different column before the event. No crossing changes columns after authorization. Only contact with the exit earns discovery.

`RoomInterior` places the shell, circulation, and fixtures in room coordinates. `CourtNetwork` rotates and clips the result. The planner limits each complex to 96 bays, 64 fitting positions including non-entity stations, 16 processing positions, and 16 caches. The two maintenance panel blocks have individual claims. The full plan uses the same fitted states for noise, base columns, and height queries.

`PrisonFittings` creates native block entities with absolute positions during initial emission. Seeded barrels reference pack loot tables, leaving contents and opened inventories with the native container. `GeneratedActions` saves the original action positions on the chunk and checks the plan and current state on use. Replacing a claimed block removes its claim, including for creative or command edits through the normal chunk setter. A direct conversion from the original barrel to a Lootr barrel retains access. Some native conversions may use intermediate states. Check this in a full pack before claiming compatibility.

A new native station or storage menu opened through block use captures the server actor, level, original plan role and block position. `StationUse` checks the current menu, reach, loaded chunk claim and live state on use. It never loads a chunk or rebuilds the plan during a menu tick. Vanilla menu validity and click processing still own slot transfers and payment. Only a forward anvil damage step at the bound position during a result-slot click can carry the claim through a change of anvil type. A full break or an intervening air state ends access.

Visual Workbench 21.1.2 converts generated vanilla crafting tables on first interaction. `WorkbenchUse` tracks one reachable, ordinary main-hand click admitted by protection. It can retain the original claim through one direct installation or through one removal to air followed by installation. Each write must come from the selected provider during that same native right-click event. A provider frame outside the nearest event dispatch cannot authorize the write.

The server withholds use during conversion. It checks the successful canceled event, original loaded chunk and claim, and the provider’s table and empty nine-slot grid when the interaction returns. Missing evidence, an exception during conversion, an extra write or ordinary removal revokes the claim. The menu stays bound to the exact grid. The adapter never reconstructs a grid, retries a click or restores a lost claim.

The packet listener and per-tick close check require station authority and the native validity decision. Direct slot clicks, shift-click transfers, recipe placement and loom buttons check both again at the menu. An unbound menu follows native behavior.

Visual Workbench declares its own `VisualCraftingMenu.stillValid`. A nearby player may open the same grid through a separate menu. Only the original actor with the current menu can use that particular view. Closing it retires access even if the player immediately reopens the same table.

`PrisonMixinPlugin` selects the override from loader metadata only when Resource Patches and the recognized Visual Workbench version are present. The hook and live table recognition share the existing exact 21.1.2 contract for the conversion writer, grid and menu. The validity hook can only refuse an action. The vanilla superclasses guard transfers and recipe placement, with additional hooks for any provider overrides.

`ProtectedUse` routes one hand at a time. On ordinary protected terrain, a food component, drinkable potion or splash potion disables block activation and on-block item hooks on both sides. NeoForge returns `PASS` so the normal hand loop can request item use. Native use owns hunger, duration, cooldowns, projectiles, effects and leftovers.

Water bottles can change blocks after the hand interaction ends. `PotionBoundaryMixin` cancels only `ThrownPotion.dowseFire` in the Prison dimension. This protects the struck block and neighbouring fixtures regardless of the thrower, including a dispenser or an operator. Direct operator edits keep their existing rules. Impact, water effects on entities, splash effects and projectile removal stay with the game. When updating Minecraft, check the block helper and the separate entity path in `NativeInteractionContractTest` and repeat the maintenance writer.

A generated furnace needs both its saved claim and a live furnace inventory in the loaded chunk. The server checks that all three station slots refer to that same entity and slot order on each action. Lighting can change while the menu stays open. Closing the menu ends that player's access through it. Another player in reach can open a separate view of the same inventory. A missing entity denies access without reconstructing its inventory. A block replacement retires the claim.

Graves and nodes keep their own handlers. A standing click on an authorized cache or workstation suppresses held-item use, even with Chalk selected. Table admission also checks the standing main hand before the provider can convert the block. This ordering matters after rejoining because Minecraft saves the selected hotbar slot.

Sneaking skips station activation. On the remaining item path, evaluate drawing eligibility before consumable fallback. A successful drawing check suppresses block activation and leaves native item use available. Mark removal has separate checks.

For a block break, even a direct server game mode call must pass the Prison event check. Outside the existing grave and creative author exceptions, require a live player in the same level, outside spectator mode, within reach and allowed to interact there. Compare the event state with the loaded chunk without requesting terrain. Allow the active provider's mark or an original claimed cracked stone panel. The supporting wall remains protected.

Breaking a panel retires that block's claim. The other half keeps its own claim. Removing a block and installing identical bricks at the same position cannot restore it. Survival mining handles elapsed time, tool wear, loose drops and pickup by either player.

Buckets and ordinary placement remain blocked. An edible block item can be eaten without planting it.

The optional Compat adapter `PrisonChalk` requires Resource Patches, the matching bundled Prison 0.2.0, Chalk 2.0.6 and enabled `chalk.symbol_commit`. It checks the current hand, candidate surface and adjacent position before asking the provider whether it can draw. Only air or a native mark may receive a mark. The ordinary delayed symbol guard also checks the target against that restriction in the Prison. Keep the provider responsible for symbols, costs, face data and erasure. Ping Wheel retains its own input, channels and rate rules.

`MarkAccess` limits the Prison mark exception to a living, awake player in that level. The server checks the active connection, completed dimension transition and player identity in both the server list and level. Direct drawing, placement and empty-hand use check reach, the border and local interaction permission without requesting terrain. A permitted empty-hand click leaves the block handler available and suppresses item use.

Breaking a mark can remove the whole block. An empty-hand click may leave every face intact. Chalk 2.0.6 also has a separate `DestroyMarkServerboundPacket`. With the same adapter enabled, `ChalkEraseMixin` checks that request before the native handler runs in Prison. It requires a live server player on the server thread, a loaded native mark and local interaction permission within reach of both the mark and the requested support. The provider decides what face data changes. Check the wall and floor separately and compare the saved provider data after each action.

A delayed drawing request is checked against the current session, level and hand. A request without an origin dimension cannot by itself prove which dimension the player was in when the selection began.

The dedicated spatial observer now accepts revision 3 with a supported island source. Use distinct disposable writer and reader processes with the same seed, generation profile, and cohort. It checks the saved generator codec, reconstructed districts, original noise, complete selected chunk bodies, block entities, native loot resolution, action claims, and court stair collision. Its reader expects the writer's untouched chunks. Keep destructive panel tests on a separate disposable fixture.

## Saved worlds and compatibility

`GenerationIdentity`, `GenerationFingerprint`, and the node ledger compare the complete saved generator, world seed, and additional provider identity. Canonical object ordering is stable; actual input changes remain meaningful. Profile mismatches refuse before terrain conversion. Keep the ordinary fingerprint size/depth limits and malformed-data behavior.

## Personal return-node authority

Layout and collision are shared. `NodeLedger` and `PrisonData` own personal visits, discovery, stabilization, awakening, mappings, and saved provenance. Operator-authored mappings continue to check proximity to an already bound safe landing.

Generated sockets use the saved world, network fingerprint, provider cell, and main seed. `IslandTravel` samples eligible Overworld players every ten ticks and tests a continuous segment against the effective bounds with a 64-block horizontal and upper margin. These margins come from `data/skyweave_prison/prison_policy/visits.json`. Server resource replacement loads the policy before the next sample. Missing or invalid data disables automatic detection and logs a warning. Disabling detection or changing either margin discards uncommitted observations. The profile, saved facts, physical discovery and return checks stay independent.

`VisitObservations` keeps up to eight sweeps per player. A single metadata worker reads up to 16 provider cells per batch. The server consumes completed batches in order, including overlapping hits. A repeated endpoint reuses the previous observation. Teleport corrections reset continuity. Overflow refuses the new observation and warns. Disconnect or generator replacement drops unfinished work. `PrisonServer.visitMetrics` reports counts, queue depth and longest completed metadata batch for a connected player. That duration excludes queue delay and the main thread's ledger work.

Each new visit and discovery takes one entry in the existing 4,096-entry personal history. Both are required at a generated exit. Stabilization and awakening do not gate that crossing. A position correction cancels a pending transfer, and remaining in the trigger cannot retry it.

### Crossing requests and cancellation

After the traveller checks, an existing trip for the caller takes precedence over the four-trip limit. Only that player gets the `busy` suggestion to cancel. When the server has no free slots, commands and authored nodes report `capacity`. A generated exit reports `return_capacity` and records `capacity` for that contact. These refusals create no trip, ticket or waiting list. A status check at that held exit describes the previous refusal. It makes no prediction about current capacity.

`/prison cancel` returns 1 when the caller has an active trip and the server retires it through the normal cleanup path. It returns 0 and sends a private reply for an idle caller or unavailable travel service. A second cancellation leaves the held contact, last search and saved facts alone. Lifecycle calls keep their existing silent behavior when idle.

### Personal exit status

For a player missing the island visit, `IslandTravel` announces discovery only when the ledger adds it. A later contact gives a reminder, including after a restart. Both messages use the current visit policy. When detection is paused they direct the player to an operator. The travel outcome remains `unvisited` in all four cases.

Any player can run `/prison status`. The server uses the issuing player's feet block and dimension. At a generated white exit, or up to two blocks along one of its four level approaches, the reply describes that player's saved visit and discovery. A closed or unloaded intermediate block ends the lookup. Two candidate doors give no result. The server checks at most nine positions using the visible cache, verifies the exact socket and provider main, then sends one private reply. No position, identity, other player's history, or landing coordinates appear in the message.

`ExitStatus` reads the same saved facts as the trigger. A paused detector is relevant only to a missing visit. A held contact can require stepping out and back in even when both facts are present. A pending crossing at this exit has its own reply. During a different trip, the server replaces directions to walk into or out of the exit with advice to wait or cancel. Missing visit and discovery facts stay personal. These answers do not predict a safe landing or change contact, tickets, progression, or travel authority.

When a reply would invite a crossing, `ExitStatus` checks the current traveller. The `before_` replies still allow first discovery. The `beside_` replies describe the restriction after discovery, and `inside_` also explains how to rearm the exit. Clearing the restriction restores the current advice, including any remaining retry preference. No visit, no nearby socket or an existing pending reply skips this check.

The same admission check runs for a request, during preparation and after the teleport callback. It inspects loaded entities within the player box expanded by 32 blocks. It checks the native `Leashable` contract and exact holder identity. A boat or chest boat can be on a lead even though it is outside the mob class hierarchy. Leave the tether intact on refusal. Unknown Carry On refusal keys fail closed. The client recognizes only the named translations with zero arguments. A new refusal clears a stale suggestion to walk in, while the instruction for an existing live trip stays visible until that trip ends.

A new status check or an exit event clears the previous status reply from closed chat. Movement instructions have a separate lifetime. Checking status during preparation leaves the instruction to stay put in place. When a crossing ends, the prompt to stay put disappears. If a landing times out, is occupied or cannot be prepared, the prompt to step out disappears when a new crossing starts or a fresh status reply confirms `eligible` or `retry` after stepping clear. A rejected request or idle cancellation replaces earlier request feedback without hiding the crossing instructions. The next crossing or its outcome clears that feedback. Open chat retains the history. Discovery announcements and visit refusals keep their normal display time.

`ExitChat` recognizes plain, unsigned translated replies and tracks their wrapped rows by identity, up to 100 weak references per chat window. Only the closed chat renderer sees an expired timestamp. Open chat retains the messages and their original times. The filter leaves narration and the server's travel decisions unchanged. See [the client check](testing/packaged-client.md#check-exit-replies-in-closed-and-open-chat).

### Landing preparation

When several island chunks need the same structure plan, one worker fits the families in order. After each successful step it publishes an immutable result. A chunk that only needs earlier families can use them while later work continues. A chunk that still needs the active step waits for it. A failed step leaves earlier results intact for the next request. This changes when terrain workers can proceed. Personal crossings still need live inspection and approval within 600 ticks for an initially unloaded center or 100 ticks for a loaded center. Operator trips retain the 100-tick limit.

Within one synchronous family fit, Compat can reuse an island interior decision at the same cell. `FitCavities` checks the field, descriptor, coordinates, height bounds, interior kind, openings and parent frame. Each read still applies its own exterior intervals, water seals, bed protection and skylight. The fit discards its samples on return or failure. No cache travels with the player or enters the save.

During a structure fit the first uncached height in a scan triggers preparation of the column’s horizontal distances, entrance slope and shell limits. Scans covered by cached decisions skip this work. Translated fragments still use the original parent heights. For a hollow island, the maximum amplitude of the native chamber noise bounds the range where that noise can change the answer. Outside that range the worker skips the noise call. It still checks the three pillars wherever they could reach the column. Prediction, ordinary terrain carving and the skylight witnesses keep their original individual reads. Compare first evaluations as well as cache hits in the [structure planning trace](testing/world-generation.md#drainage-during-a-family-fit).

Inside a noise island, either a chamber or the intersection of two passages removes a cell. A fit can test the chamber first if it removed the previous height. Otherwise the worker tries the passage that last ruled out the intersection first. The worker evaluates the same native fields at the current coordinates with the original thresholds. No value crosses heights. Each scan starts in the original order and a gap in the evaluated heights resets the order. See [the passage measurements](testing/world-generation.md#passage-noise-during-a-family-fit).

Each passage or chamber test needs only a decision about a threshold. During a synchronous fit the worker samples the two coarse octaves first. If even the largest possible contribution from both fine octaves leaves the decision unchanged, it stops there. Otherwise it adds one fine octave and checks again. It uses the full native query near equality and for unsupported samplers. Ordinary terrain generation keeps its scalar path. See [checking octave decisions](testing/world-generation.md#checking-octave-decisions).

Columns 32 blocks apart can share a slot. Each of the 1,024 slots retains the most recently used columns, including overlapping contributors with different geometry. A landing prediction retains up to four per slot. A structure fit gives each slot 1,792 bytes for decisions. That holds eight full-height columns or up to sixteen shorter ones. On a miss, the fit evicts the oldest columns until both the byte and key limits allow the new one. A tall column can displace several shorter ones. The newest eight always fit. Each height needs two bits to distinguish unknown, solid and removed. Across the 896-block island envelope, decision arrays use at most 896 KiB per prediction or 1,792 KiB per family fit. Keys, array headers and observer masks are additional. See [how to measure reuse](testing/world-generation.md#cavity-work-during-a-prediction) before drawing conclusions from a timed-out crossing.

An expired crossing leaves the player in the exit with the last outcome `timeout`. For an eligible player checking that same held exit, `held_timeout` means the search examined terrain. With no live inspection, `held_preview_timeout` means no chunk was requested and `held_loading_timeout` means the search requested terrain. A current preference for a delayed area changes the latter answer to `held_retry`. A cancellation retains the ordinary `held` answer.

Leaving the exit clears the contact. A nearby status check can return `retry` instead of `eligible` while the same doorway, main, policy and short-lived preference still match. Checking status neither starts a crossing nor extends the preference. Every new contact must still pass the landing checks.

When the first predicted dry area away from the center times out before any live inspection, the server remembers that column for the player's next contact. The player must step out and back into the same exit within 100 ticks, staying within two blocks by Manhattan distance. Another exit, a position correction, disconnect, leaving Prison, death or a policy reload discards the preference. It holds no ticket and is never saved.

On a new eligible cold crossing with the same main, mapping and policy, the worker checks that column first. It still needs a fresh dry prediction. A miss gives the center and the other opening candidates their usual turn. A visible center, wide footprint or center-only policy bypasses the preference. Both attempts have independent deadlines, ticket lifetimes, live inspections and teleport approvals.

If the opening search expires before requesting a chunk, it has no completed dry choice to remember. A fresh cold contact starts at the center even if the old worker finishes while the new request waits in the queue. Each submission owns a separate diagnostic field for the latest provider operation. Retirement hides it immediately and discards any late answer.

For a personal island return whose standing box fits one chunk, Prison requests a radius of one. On the pinned server this requests block ticking at the center and full terrain in the surrounding eight chunks. This keeps a ring for collision checks near a seam. Operator travel, mapped nodes and standing boxes spanning multiple chunks retain radius two. Other tickets may raise the actual activity level. Each trip keeps its chosen radius through area changes and uses it again when removing its ticket.

After personal eligibility and traveller checks, the server normally requests the main center chunk. Its original pass retains up to 65 center samples, including adjacent columns and even offsets out to six blocks. Missing or invalid `data/skyweave_prison/prison_policy/landings.json` keeps that search alone.

If the center is absent from the visible cache, the traveller fits one chunk and the pack allows other chunks, the server can choose the first area before requesting terrain. During `previewing` there is no ticket or destination yet. The ordinary first sweep checks the center and then at most one candidate per search radius until a usable dry prediction appears. With 64 blocks of reach these offsets are 16 east, 32 south and 64 southeast along both axes. The first clipped candidate or a sweep without a dry prediction selects the center. A visible center always keeps its original priority.

On profiled Archipelago terrain the opening sweep reads one exterior column per candidate before watershed cuts and interior carving. It checks the dominant anchor, the height and any water or river surface already recorded there. This lets the server choose the first area without asking the provider to finish a chunk snapshot for each candidate. A channel cut or a player edit may still flood the chosen floor. The server checks actual terrain, ownership and occupants before moving anyone. After the first ticket, any further outward predictions use completed terrain. An exterior result cannot request an additional ticket. Generators without the Compat terrain profile keep their normal provider reads.

A dedicated worker reads only provider metadata for one column at a time. Each search can have one unfinished prediction. Its queue is separate from visit queries and terrain requests. The server polls the result on later ticks and rechecks the traveller, policy and contact before using it. A retired search removes its own queued task immediately. If the provider has already started, cancellation lets it finish but discards the result. The queue has four places, one for each possible active trip. An overloaded queue fails the trip without blocking the server.

During a prediction the server continues to check the deadline, movement and the exit block. It checks the policy before polling and repeats the full provider and eligibility checks before consuming an answer. The `previewStage` field distinguishes queued work, a running task, a returned answer awaiting consumption and an idle cursor. The reported stage can advance during a status query without changing the player's authority.

If a prediction misses and another candidate remains, the server can submit that candidate on the same tick it consumes the miss. It consumes at most one result and submits at most one new job per tick. Even an immediately returned answer waits for the next tick's validation. This holds during the initial sweep and later outward searches. Each batch still owns its own submission and consumption time. The first ticket can be requested on tick five for four consecutive one-tick predictions. There is no guarantee that the chosen terrain can finish within the remaining time.

The server waits for a successful full chunk future, visible terrain and loaded entity data across the current arrival box before reading columns. A failed live search at a predicted area returns to the original center samples and then the rest of that chunk. This retains the opportunity to use player-built floors. Later probes resume after the initial predictions. All requests share one deadline, including the ticks spent choosing the first area.

All crossings use the same readiness check. `awaiting-visible-chunk` means a retained chunk is missing from the visible cache. `awaiting-entities` means at least one of those chunks still lacks its saved entity data. Neither wait consumes landing candidates or renews the deadline. After the teleport event, the server checks the footprint and readiness again before testing occupancy. If data became unavailable, the approved crossing ends there. The server cannot redirect that approval to a different landing.

`PrisonChunkRequest` dispatches the retained destination's `FULL` request through a worker. The pinned native method can wait when called from the server thread. The worker skips a retired request and passes the native future back without waiting. The server owns the ticket, deadline, visible footprint, player checks and final transfer. Completion after cancellation cannot move a player.

The request samples in `PrisonServer.returnStatus` track each current chunk from `queued` through `dispatching`, `native` and `full` or `failed`. Times are nanoseconds since the request entered the queue. A value of -1 marks a boundary the request has yet to reach. A full chunk can still be waiting for visibility or entity data.

The pack can extend the search to the remaining columns in the same chunk and up to three more chunks on that main island. A provider preview must identify dry ground on the same main before the next ticket request. Each new area replaces the previous ticket within the original crossing deadline. A traveller whose initial footprint spans multiple chunks keeps the original search.

Each active search reads at most 16 live columns and one provider preview per tick. The server admits up to four concurrent trips. The cap for one search is 1,024 columns and 24 metadata previews. The center prediction consumes one of those 24 slots. Each initial prediction takes one batch with zero live columns. `PrisonServer.returnStatus` reports the current attempt or last outcome and separates the original sample counts from total rejection counts. Batch timings combine the server's submission and consumption work. The separate `queueNanos` and `providerNanos` values cover the worker wait and metadata call. The result records `lastStep` even when the worker finishes between server ticks. Chunk loading and transport have separate lifecycles.

A live landing must have the exact prepared footprint, stable dry support, body clearance, fixed terrain, no overlapping player and the current dominant main. After the cancellable teleport event the server rechecks the exact selected column, traveller and contact. A failed check ends that trip. A changed landing policy cancels a pending search without changing earned facts.

## Travel and protection

The server verifies current node identity, personal facts, destination identity, safe standing clearance, and carried attachments before committing transport. Players keep carried/equipped gear. Vehicles and other entities do not cross. Native inventory, grave, permissions, and world ownership remain authoritative.

An approved crossing authorizes one native `DimensionTransition`. The boundary checks the exact player, source level, destination level and transition object at the start of `changeDimension`. The travel event must follow on that thread for that player and those levels. A listener cannot reuse the approval through another transition or either direct teleport overload, even with identical coordinates. The permission expires when the call returns or throws. Same-level movement uses its existing path.

Prison checks the selected floor after the teleport command event and again when NeoForge returns from the dimension travel event. The last check runs before the server sends a respawn packet or removes the player. Both checks require a connected player in the original level, current permissions or personal eligibility, the same footprint, visible chunks, loaded entities and safe, unoccupied ground. A listener can veto the move. If someone steps onto the floor during the event, the traveller gets the occupied message and stays at the source. A fresh attempt needs a new approval.

The server retires the pending request before calling native travel. It retains the ticket until the call returns and refuses replacement requests from the same player during that call. See [Discovery before a visit](testing/world-generation.md#discovery-before-a-visit) for a two-player check.

Create, Sable, and Carry On hooks are separately optional and selected before foreign class resolution. The bundled module must be admitted by all required guards. A version-range edit alone is not qualification: inspect the actual bridge APIs and test physical sides, provider absence, explicit Off, refusal, and actual mutation consumers.

## Iteration and qualification

Source-based plan/profile iteration replaces the old template yard. Axiom is independent authoring tooling, not a dependency of the generator. No offline solver, piece catalog, imported template, or WFC pass is required. Further room families, natural entrances, and VFX remain future work.

Use [world-generation fixtures](testing/world-generation.md) for closed native generation and [packaged-client fixtures](testing/packaged-client.md#spatial-walkthrough-fixture) for arranged frames and rendering observations. [Verification](verification/prison.md) records the tested source and known limits.
