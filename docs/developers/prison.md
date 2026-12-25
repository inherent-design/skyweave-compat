# Prison content and integration

`prison/` owns the independently registered Prison content bundled with Compat. Resource Patches opts the pack into that content; standalone Compat without the resource mod does not register its dimension content. Compat owns optional Create, Sable, and Carry On bridges, while the module owns blocks, generation, saved identity, node authority, protection, and player transport.

The retained generator is `skyweave_prison:spatial_labyrinth`. The dimension and dimension type remain `skyweave_prison:labyrinth`. Foundation and authored-template codecs, the yard, capture/history/guide commands, and the weighted/WFC experiment are retired. Do not restore one of those paths to mask an incompatible saved descriptor.

## Check construction 15

Use the pack's `--braced` preview on a fresh world. Keep the saved version when reopening older worlds. The plan resolves overlapping volumes by priority before converting materials into native states. Inspect the final column, including any later furnishing pass. A box placed earlier in the room can disappear under higher priority detail.

| Joint                 | What to trace                                                                                                                                                                                                                                 |
| --------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Abyss catwalk         | Walk the middle lane between two outward Deco rails. At each support the deck continues under two air blocks. The saddle passes beneath the deck and connects to a cable outside the rail. Check the upper hall and the narrower court below. |
| Cell bars and screens | Resolve each arm against the neighboring state at the same height with the native iron bar attachment rule. Query the adjacent plan at a district edge. The checkpoint bench belongs behind the screen so the posts meet both rows of bars.   |
| Laundry               | Check both wall returns at rack height. The iron end pieces anchor the horizontal bars. Fabric hangs below them.                                                                                                                              |
| Dormitory             | Follow the head post on the outside of the bed up to the transverse bracket. The beam carries the upper cot. Keep the lower head, foot, and aisle clear.                                                                                      |
| Lamps and plumbing    | Rotate the lamp facing toward the room and inspect its backing. The toilet points toward its tank. Apply that reversal before reflecting a wing or turning the court.                                                                         |
| Storage and stations  | Inspect the saved original claim, matching kind, current block entity, actor, and reach. A new barrel at the same position must not inherit an open menu. See [survival use](../prison.md) for the player contract.                           |

Run `CourtNetworkTest.gantryClearance` and `furnitureSupports` for resolved geometry. The seed 42 dressed spatial probe reports native block counts in `connections`. It checks interior survival, same-chunk bar arms and lamp supports, and deck support under each rail. It does not force neighbor loads for the audit. Compare writer and fresh reader bodies separately. The action fixture uses fixed maintenance coordinates from construction 8. The version 15 journey fixture can add `-Dneighbors.probe.prisonJourney.rest=true` to test an unprivileged bed interaction after entry.

## Distant Horizons in constructions 14 and 15

Compat offers a level-specific generator for the 512-block Prison with Distant Horizons 3.4.1 and the matching Prison module. It leaves other dimensions, existing providers, and pack-wide generation settings alone. An older save keeps its existing generation path.

The server uses the same district plan as native terrain. Within each 16×16 chunk, `columnTiles` splits the footprint at structural X boundaries and then at the Z boundaries active in each strip. All columns in each rectangle share one immutable set of resolved vertical runs. Unowned space still receives an explicit air column and bedrock. Each 64×64 section encodes vertical spans, explicit air, the bedrock floor, and source emission. DH handles lower resolutions. The prediction preserves openings, decks, and rails. It skips small fittings, bedding, and active effects. It does not simulate light propagation or render the animated sky. Predictions use the FEATURES step so native LIGHT columns take priority.

For the isolated dedicated check, add `-Dneighbors.probe.prisonSpatial.distance=true` to the seed 42 dressed spatial probe. Check the four results before native terrain generation. Inspect the sky and central opening, signed coordinates, native edit precedence, and the noise count. A dedicated check cannot establish client visuals.

## Check construction 14

Use the 512-block dimension type with the matching profile. The 480-block local plan starts at world Y 32. Keep X and Z districts at 256. The tower rises from Y 48 to 496 inclusive. An opening above the existing court joins an anchor-centered 193 × 193 upper hall. Its ceiling plane sits at Y 495. The extra height leaves the horizontal footprint of low circulation unchanged.

Reserve the upper square against other projected main islands before clipping. Check the aperture, the far corners across district boundaries, and the reduced court at a crowded site. Use at least 16 bits for vertical endpoints in preview transport. Do not send the expanded plan through a byte-height encoder.

Create Deco rails occupy the air above the outermost platform blocks. Set the facing edge explicitly after rotation. The rail supports only itself. Retain bars for cells and the solid parapets at stair landings. Test the opaque night fallback from the packaged block model and its own block sprite behind these cutouts.

## Check construction 13

Use the matching Resource Patches and a fresh save. Inspect the outside of the sanitary wing, both sides of the mirror, and the forge walk at floor offset 12. Follow the flue behind the walk. Compare the resolved bar arms against the adjacent blocks at each height and across chunk edges.

A communal wing can add one usable lower berth. Count both block entities for a gray bed. The gray Traveler’s Backpack bag uses a block model and creates no block entity. With `bed_works` enabled, `PrisonRest` rechecks the non-natural dimension refusal, rejects spawn writes to beds, and keeps the level out of sleep voting. Test both ends, a second player, obstruction, wake, and a saved Overworld spawn across reconnect. Include forced bag spawn and a zero-percent sleep rule. Check normal Overworld sleep separately.

## re:flection mirrors

Sodium is optional on the client. With Veil 4.6.0, Iris 1.8.14-beta.1+mc1.21.1, and Sodium 0.8.15+mc1.21.1, reflected terrain draws use a scratch command buffer per renderer. This keeps the main camera’s cached face choices separate from each bounce. Other versions skip this hook. The mirror cannot request extra chunks from the server.

Compat bundles `re-flection` (mod ID `reflection`) next to Prison and Firelands. Prison owns the opaque block, its facing, and the chunk index. re:flection owns the frame allowance, reflected cameras, and compositing. Use the shader bundled with re:flection under `assets/reflection/shaders/core` and the admitted Veil 4.6.0 client. Other Veil versions leave an opaque face. With Iris installed, use the admitted 1.8.14-beta.1+mc1.21.1 build. The main camera keeps its selected shader pack. The mirror camera uses Iris’s vanilla pipeline and the Minecraft lightmap, so bloom, shadows, and color grading can differ. MC2 Interactive Foliage 2.3.1 keeps its shader cache for the main camera. The secondary view skips Distant Horizons 3.4.1 terrain and fade passes to preserve the main view’s terrain cache.

The namespace change is a clean break. Existing prefixed configs are ignored. Before upgrading a restricted server, set the policy explicitly in the new file. Clients start with defaults.

In the server's `config/reflection-server.toml`, set `mirrorVisibility` to `REFLECTED` (default), `SCREEN`, or `SOLID`. Reopen the world after editing. The server synchronizes the policy. REFLECTED allows loaded scenery outside the main view to appear through the aperture. SCREEN samples the current frame's color and depth only. Rays without a visible hit leave the backing exposed. SOLID disables the effect. These controls cannot conceal data already delivered to modified clients.

re:flection requires re:form 0.9.x on the client. Its Mods screen and the Compat menu share the same registered client document. The client owns mirror quality in `config/reflection-client.toml`. Save in **re:flection → Mirrors** to apply changes while playing. The previous server key `extraBounces` has no effect. Set `reflectionDepth` from 1 to 16. The default of 8 includes the first reflection. The first reflection stays clear. Each deeper view loses more red and blue than green and gains stable grain. At the selected depth the last reflection preserves brightness detail in green alone. A chain that ends early keeps its intermediate tint.

The client indexes up to 512 mirror blocks per vertical chunk section, independently of the ceiling mesh limit. It considers two sections above and below the camera as well as the current section. Edge-connected tiles with the same facing form panels across chunk boundaries. Each panel fits a 16 × 16 plane. Larger surfaces split into bounded components. A hole stays open. Visibility checks run before ranking the eight most prominent nearby panels within 12 blocks. Each gets independent history. Screen mode shares a single color and depth snapshot across all panels.

Each grant refreshes one panel and at most one deeper camera. Panel age competes with projected area, whose advantage is capped at two grants. A breadth-first plan admits up to four children per aperture and 16 views per root, including the root. Ordered paths distinguish opposite mirrors revisiting each other. The planner checks projected overlap against occupied rectangles. The actual face meshes and parent depth buffer decide which pixels survive. A branched scene can exhaust the view budget before reaching the chosen depth.

The renderer allocates targets on demand across eight banks of 16 slots. Primary width is 192, 288, or 384 pixels. Each deeper level halves it down to 24 pixels. Cached images propagate back toward the viewer over successive updates. Each published view records its capture eye, generation, and oldest contributing generation. Reproject into its depth texture for small changes in viewpoint. Keep original samples near depth breaks or outside the captured image. Previously visible paths get 1/32 block of overlap tolerance at the aperture, with the same face and depth clipping. Stable views prioritize deeper updates. The nearest return gets another turn after at most three deeper grants, sooner for motion over two capture pixels. Each refresh uses a spare target per width. Only a completed capture replaces the displayed image. A panel rebuilding its mesh can show its last image for up to half a second. Removing a panel invalidates the paths that used it. A large camera jump or policy change invalidates old images. Level reset and resource reload retire the targets.

`RenderBudget.shared()` supplies a single render-thread allowance. Acquire once and charge elapsed nanoseconds even on failure. Completed GPU timestamps inform the estimate when supported. The target follows the frame cap with a 60 FPS reference when unlimited. Recent frame work and variation reduce the allowance. A small refill under load prevents starvation. Moving views aim for 15–30 captures per second when affordable. Stationary views reuse the last frame for at least 125 ms.

## Compare court shapes

Construction 9 adds a required `shape` to the saved court policy. Earlier versions reject it. Use the pack's separate preview output on a fresh world. The generator codec carries the shape into the generation fingerprint. Never change a saved profile in place.

`CourtNetwork` fits the primary court before testing the larger annex reservation. Only the primary has a socket. `ShapedRooms` reserves occupied envelopes before clipping. Count housing wings separately from the number of distinct styles. The summary reports realized counts. A shortfall means no matching space or fitting budget remained. Crosslinks occupy at most one rear crossing per band. The upper crossing roll selects which end of the stack gets priority. Extra service paths loop back to the main spine.

The inspection command reads the current loaded chunk and the player's grounded position. Its expected height comes from the district plan. The report describes the primary room opening and inclusive bounds, without granting discoveries or searching for a destination. Confirm native collision separately, especially for partial blocks.

## Inspect planned pieces

The layout 3 generator binds the seed and verified main-island provider before terrain access. `CourtNetwork.plan` gathers nearby anchors, connects routes, fits courts, and emits room shells and interiors. Each district covers 256 × 256 blocks. The generator keeps up to 32 recent plans. Volumes are clipped to the district. Higher priorities win, and equal priorities cannot specify different materials in the same space. `PrisonSpatialPlan.emitChunk` resolves vertical runs for one chunk. `SpatialPrisonGenerator.fillFromNoise` writes bedrock and block states, initializes fittings, records protected actions, and updates heightmaps.

For a live preview, open [PrisonPreview](../../src/main/java/design/inherent/skyweavecompat/prison/PrisonPreview.java) on the server thread after the Overworld and Prison are bound. This entry point requires layout 3, construction 17, and the regional Skyweave provider. Call `plan` on one serial worker. Reuse that handle for the session, stop submissions at shutdown, and close it in teardown. Unloading the provider invalidates the handle.

Convert each signed world block coordinate to a district with `Math.floorDiv(block, 256)`. Request one district for detail or up to 4 × 4 sequentially for an overview. The preview uses the saved policy and effective seed without populating the gameplay district cache or loading chunks. To compare a tuning change, pass a construction 17 policy as the third argument to `plan`. The preview validates it with `CourtPolicy.CODEC` for that call. Pass the same policy to the helpers.

Use the helpers from the embedded Prison module. Keep your adapter in its own package. For the default policy, read the plan and its [pieces](../../prison/src/main/java/design/inherent/skyweaveprison/world/PrisonPieces.java) together.

```java
var district = preview.plan(districtX, districtZ);
var policy = preview.policy();
long effectiveSeed = preview.seed();
int offset = preview.offset();
int pieceVersion = PrisonPieces.VERSION;
var pieces = PrisonPieces.describe(district, effectiveSeed, policy, offset, districtX, districtZ);
```

The effective seed already includes the profile salt. `PrisonPieces` version 1 supports constructions 8–17 at offset 32. For construction 17, [PrisonRegions.describe](../../prison/src/main/java/design/inherent/skyweaveprison/world/PrisonRegions.java) takes the district, effective seed, and policy. It returns regional character, cadence, and potential height. Read the fitted height from the district summary.

For resolved runs, call `district.structure().columnTiles(chunkX, chunkZ, sink)` with district-local chunk indices 0–15. The half-open X and Z rectangles are in district blocks. Add the district origin to each horizontal axis and the profile offset once to the plan's vertical runs. The metadata helpers already return world coordinates.

- Select by half-open world bounds on all three axes. Include air inside the shell. Only rooms and primary and secondary courtyards intersecting this district appear. Full bounds can extend across a seam. Deduplicate by `id` within a single seed, provider, and settings snapshot. Clear selection when those inputs change.
- `parentId` groups pieces by main island. Keep it as a string to preserve its full seed. `anchor` is the Prison exit. A room's `door` is its primary standing position. `turns` counts clockwise quarter turns from south. Mirroring precedes rotation.
- `controls` lists related construction keys. Read values from the selected policy. A control can change the whole complex. These keys do not explain every random draw. Use the owning district's summary for realized counts.
- An envelope records where the planner placed a shell. An overlapping stair, clearance cut, or fitting can determine the final block. Use resolved material runs for that question. Neither result describes later player edits.

## Preview furnished rooms

Construction 10 introduced the `shape.dressing` policy. Later constructions retain furnished rooms. Use the matching module and generated data on both server and client.

1. `ShapedRooms` reserves housing first. When both shells fit in one band, the kitchen and mess share a three-block-deep hatch through both walls and the intervening gap. Otherwise rooms can still appear separately. Count the extra cooking furnace before optional infill.
2. `RoomInterior` places fixed work surfaces, access lanes, storage, and functional positions. Local depth increases away from the entrance. A provider's facing can refer to its back, as with the toilet tank. Apply the provider convention, reflect the local X axis for the negative wing, then rotate to world coordinates. Reject unsupported multipart fittings.
3. `RoomLayers` uses separate deterministic rolls for trim and furniture. Seat ends and headboards vary on existing footprints. Optional tables use spare positions after the last required fitting. The complex retains ceilings of 64 fittings, 16 processors, 16 caches, and 96 cell bays. Optional trim is limited to 256 boxes per complex. Each affected chunk within a complex is charged for the whole intersecting proposal, up to 32 boxes, 192 blocks, two extra lamps, and two extra tables. Apply those decisions before clipping so either neighbor can generate first.

Use [PrisonDetails](../../prison/src/main/java/design/inherent/skyweaveprison/world/PrisonDetails.java) for furnished rooms. Attach `PrisonDetails.describe(district, pieces, offset, districtX, districtZ)` as `details`. Version 1 returns `budgets` for owned complexes and `items` for this district. Use `kind` to distinguish fitting, opening, seating, and detail proposals. Bounds are clipped, half-open world boxes. A shared hatch can extend beyond its kitchen. Use the resolved runs for visible material. The facing number counts clockwise quarter turns from north before any provider-specific rendering. Never treat the facing of a block without that property as a model guarantee.

A budget records whole-complex proposals. Extra tables are already counted in fittings. Lamps are included in detail blocks. Shed counts exclude slots that lost their density roll. A processor position does not establish a runtime ticker or its cost. The isolated spatial probe's `neighbors.probe.prisonSpatial.dressed` mode checks a seed-42 sample on a new server and a different reader JVM. Only the reader attempts direct furnace callbacks after body and profile comparisons. Use a disposable save. Player menu permissions, actual server tick cost, connected textures, and client views require their own checks.

## Inspect an occupied wing

Construction 11 requires `shape.dressing.program`. The generator derives each room address from the world and main seed, side, floor, center, and family. Preserve this distinction when comparing identical rooms in different wings. Tier, condition, and layout decisions precede district clipping. Only the original noise writer sets the loot table and seed. Chests belong to guard rooms, administration, infirmaries, forges, and general workshops. Other caches remain barrels. A surviving claim admits only the corresponding Lootr form, with an existing backing entity. Double chests are excluded. The table named by a cache determines its possible contents. The room name alone cannot predict a player's inventory.

Use [PrisonProgram](../../prison/src/main/java/design/inherent/skyweaveprison/world/PrisonProgram.java) for constructions 11–17. Pass the already planned district, effective seed after the profile salt, decoded policy, vertical offset 32, and signed district X and Z to `describe`. Attach the result as `program`. Keep the ordinary pieces and details alongside it.

- Version 1 keys rooms by piece ID. A support room appends its own name to its host ID. Bounds cover the full half-open world envelope. A host can be present solely because its attachment intersects the district.
- Join district-local equipment to details by the full item ID. Prefer the equipment parent for a support-room cache. Scenery includes the unlit Cookery stove. The adjacent furnace handles cooking.
- Show the baseline score and ceiling as authoring values. Display missing data as unavailable. A zero score is a real setting. The preview does not expose rolled contents, personal state, or authority.
- For a disposable seed 42 fixture, run the dressed spatial writer and cold reader first. The separate `neighbors.probe.prisonStores=true` mode needs its own clone of the closed writer and a second process with `neighbors.probe.prisonSpatialReopen=true`. It places two test markers in native menus and replaces block entities during the adverse check. Never point it at a player save.

## Geography and generation

New pack worlds use the `skyweave_prison:court_network` profile at layout revision 3 and construction version 17. The pack builds the later policies on top of its construction 8 recipe. The generator ID stays the same. For the current review, start with the [qualification notes](verification/prison.md).

For revisions 1 and 2, `PrisonSpatialPlanner` produces immutable local structural plans from the seed, district coordinates, and explicit layout revision. `PrisonSpatialPlan` owns intersections, air, clearance, rotations, and chunk emission without game APIs. `SpatialPrisonGenerator` realizes only the requested chunk and provides matching base-column and height queries; it does not read neighboring chunks or player progress.

Revision 2 combines repeated prison fabric, two levels of cells, winding circulation, monumental enclosed halls, galleries, bridges, and stairs. Districts are currently 256 blocks wide; this is the retained prototype's geometry, not a promise of final regional grammar. Matching border routes and negative/native-edge coordinates have dedicated tests. Any optional cache must preserve recomputation and bounded ownership.

The profile codec accepts the existing stable full-cube palette and a native stair block. The seed binds once. Layout revisions 1 and 2 remain explicit; existing occupied geometry must not change under its original fingerprint. `PrisonTerrain.Point` supplies operator entry geometry without retaining the removed piece catalog.

The pack owns `authoring/prison-spatial.json` and `scripts/prison_spatial.py`. That producer writes the profile, generator envelope, and normal dimension selection. Keep the existing spatial identity and revision when only promoting its selection. Geometry changes require a deliberate revision/profile boundary and affected qualification.

## Court network

Revision 3 adds a saved construction policy and binds the Overworld generator, resolved island settings, and admitted terrain fingerprint before terrain access. [RegionalPrison](../../src/main/java/design/inherent/skyweavecompat/prison/RegionalPrison.java) projects accepted Skyweave main islands through `IslandAccess`. Retain the full member identity and XYZ when checking an anchor. A descriptor center alone cannot establish a usable landing. A changed provider identity refuses reuse of the recorded layout.

`CourtNetwork` fits the chamber and capped court inside each anchor's nearest-point region. All regions clip the same global corridors and complexes. Two protected flights lead to crossings six and twelve blocks above the court floor. The solid night ceiling and its cap are separate from light propagation and dimension time.

### Court ceiling

The client indexes received `night_ceiling` blocks in the Prison. `NightCeiling` processes up to eight changed chunks each tick, skips sections without the block and partitions each horizontal mask into rectangles. After entry, up to six of the eight slots favor a five-by-five area around the player. Oldest requests use the remaining slots. Replacing a sky block invalidates the chunk. Unloading drops its geometry and disconnect clears the level reference. A chunk with more than 64 rectangles keeps its static model. The renderer checks for a received chunk before drawing and removes evicted entries every twenty client ticks. This covers a view radius reduction that drops chunks without individual unload events.

Iris can composite over geometry drawn at the block entity stage. The client draws one batch of visible, compiled undersides at NeoForge’s `AFTER_LEVEL` stage, after level rendering returns and before the vanilla hand depth clear. It requires the main perspective camera, the current main framebuffer with its original color and depth textures, and the matching viewport. The client skips the batch when these checks fail. It never rebinds the framebuffer or allocates another view.

The position-only shader in Resource Patches uses the camera-relative world direction for a fixed midnight sky. The client supplies the actual reciprocal viewport size as `SkyPixel`. The vertex stage allows a bounded difference from the backing depth for subpixel jitter. The pass tests terrain depth and disables depth writes, so check opaque occlusion and inspect effects such as translucent particles that may leave no depth.

On resource reload, `CeilingMoon` samples the central 8 × 8 face of phase zero from the selected `minecraft:textures/environment/moon_phases.png`. The first visible draw uploads those RGB values to `SkyMoon`. Walk the pack stack from highest priority to vanilla, skipping invalid grids before decoding. Cubic Sun & Moon 1.8.5 supplies 8192 × 4092 instead of 8192 × 4096. The vanilla 128 × 64 atlas supplies the face at X and Y 12 through 19. Only use the procedural moon if no layer works. The shader uses a 64-second `SkyPhase` cycle for independent glints on small stars. Both uniforms belong to the bound program and need no texture unit.

The solid block model remains visible during compilation or if the shader cannot load. The pack stitches the End sky sprite into the block atlas and applies color and light to the underside vertices. The block still emits zero light. Use `-Dskyweave_prison.staticCeiling=true` in a separate comparison process to force this path and skip the directional index.

Use the [packaged client observer](testing/packaged-client.md) to check the actual sky on both sides of resource reload. Inspect occlusion, chunk edges, shadows, motion, disconnect and performance with the selected shader pack on and off. Geometry tests and recorded draw submissions cannot establish visible output.

## Furnished construction

The profile keeps the earlier construction version 1 without wings. Version 2 requires a saved room policy. Each complex reserves two bands beside the court before emitting rooms. `CourtRooms` selects two or three housing styles, always including the local character's primary style. Seventeen rooms occupy the two bands at floor offsets 6, 36, and 66. The upper mix varies by anchor. Each room must fit its reserved envelope. Construction version 3 adds a required saved route policy. Versions 1 and 2 omit it and keep their original corridors. Use a fresh world for a different construction version.

Construction version 4 keeps the route policy and requires the gallery materials. The tall mess, forge, library and archive gain a second three-wide walk at offset 12 above the room floor. The chapel climbs to offsets 12 and 18. Transverse masonry flights rise from the inside of a landing, leaving the existing service route open. The upper floors use Deco platforms with sheet metal and glass parapets.

The kitchen window starts beyond the first flight. Its sill, side posts and lintel close the gap between room shells. The bench forms use dry bottom oak slabs. Neither these details nor the upper inspection bays allocate additional block entities, loot or action claims.

Construction version 5 and later require `cell_masonry`. A stacked gallery has four bays on each side at floor offsets 0, 6 and 12. Two three-wide transverse stairs rise in opposite directions, with bridges on the middle and upper walks. Only the original middle bays draw cache rolls. The other sixteen count toward the cell budget without changing fitting seeds.

Radial housing has a second stair and an inspection walk over the booth. Dormitories gain reading benches along the back wall. Isolation cells keep their sanitary fixtures behind deeper thresholds. The room program, exits and rear returns keep their original positions.

The level 2 command `/prison guide courts <region_x> <region_z> housing` lists housing doors and suggests a room directory for each exit in construction 5 or later. Run `/prison guide rooms <exit_x> <exit_y> <exit_z> lower` for the first six rooms. Substitute `middle` for six more or `upper` for the last five. All pages use the exact exit Y. An adjacent block or the same X/Z on another floor fails.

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

Both forms of `/prison guide courts` print a level 2 `/prison enter court <exit_x> <exit_y> <exit_z>` command per exit. Use absolute Prison block coordinates. The regional command still selects the first socket and lands east of it. Exact entry selects one unambiguous generated socket and lands two blocks east, or west when east would cross a chunk edge. This keeps the live exit in the arrival ticket. A missing marker, changed plan or rejected main cancels the transfer. The server checks these again after the cancellable teleport event.

Temporary entry, test return, and generated exit travel reject a living, non-spectating player inside the requested standing box. A player who steps in during the event also blocks arrival. Island returns still search for a different column before the event. No crossing changes columns after authorization. Only contact with the exit earns discovery.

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

## Generated exit authority

Layout and collision are shared. The server records personal visits and discoveries. Legacy authored mappings remain inert in saved data. No command places, binds, or activates a marker.

On Skyweave Islands, each socket identifies its saved world, generation fingerprint, canonical island source, profile, cluster, member, and fragment. Capture the survey on the level thread after seeding. A district query splits the projected rectangle into windows of at most 8,192 blocks per side and deduplicates repeated parents. Incomplete or expired results cannot describe an empty district. Earlier Sky Archipelago profiles keep their original cell and seed keys.

For a Skyweave visit, the sampled endpoint must also belong to the main island’s natural column. Overlapping bounds alone grant no credit. For a return, the worker selects the highest qualifying two-block opening on that exact parent. The server checks live support, clearance, hazards, and occupants before moving the player. An island overhead cannot supply the return floor.

`IslandTravel` samples eligible Overworld players every ten ticks and tests a continuous segment against the effective bounds with a 64-block horizontal and upper margin. These margins come from `data/skyweave_prison/prison_policy/visits.json`. Server resource replacement loads the policy before the next sample. Missing or invalid data disables automatic detection and logs a warning. Disabling detection or changing either margin discards uncommitted observations. The profile, saved facts, physical discovery and return checks stay independent.

`VisitObservations` keeps up to eight sweeps per player. A single metadata worker reads up to 16 provider cells per batch. The server consumes completed batches in order, including overlapping hits. A repeated endpoint reuses the previous observation. Teleport corrections reset continuity. Overflow refuses the new observation and warns. Disconnect or generator replacement drops unfinished work. `PrisonServer.visitMetrics` reports counts, queue depth and longest completed metadata batch for a connected player. That duration excludes queue delay and the main thread's ledger work.

Each new visit and discovery takes one entry in the existing 4,096-entry personal history. Both are required at a generated exit. Stabilization and awakening do not gate that crossing. A position correction cancels a pending transfer, and remaining in the trigger cannot retry it.

### Crossing requests and cancellation

After the traveller checks, an existing trip for the caller takes precedence over the four-trip limit. The caller can use status to get the pending trip’s Cancel link. When the server has no free slots, commands and authored nodes report `capacity`. A generated exit reports `return_capacity` and records `capacity` for that contact. These refusals create no trip, ticket or waiting list. A status check at that held exit describes the previous refusal. It makes no prediction about current capacity.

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

The server verifies the current generated exit, personal facts, destination identity, safe standing clearance, and carried attachments before committing transport. Players keep carried/equipped gear. Vehicles and other entities do not cross. Native inventory, grave, permissions, and world ownership remain authoritative.

An approved crossing authorizes one native `DimensionTransition`. The boundary checks the exact player, source level, destination level and transition object at the start of `changeDimension`. The travel event must follow on that thread for that player and those levels. A listener cannot reuse the approval through another transition or either direct teleport overload, even with identical coordinates. The permission expires when the call returns or throws. Same-level movement uses its existing path.

Prison checks the selected floor after the teleport command event and again when NeoForge returns from the dimension travel event. The last check runs before the server sends a respawn packet or removes the player. Both checks require a connected player in the original level, current permissions or personal eligibility, the same footprint, visible chunks, loaded entities and safe, unoccupied ground. A listener can veto the move. If someone steps onto the floor during the event, the traveller gets the occupied message and stays at the source. A fresh attempt needs a new approval.

The server retires the pending request before calling native travel. It retains the ticket until the call returns and refuses replacement requests from the same player during that call. See [Discovery before a visit](testing/world-generation.md#discovery-before-a-visit) for a two-player check.

Create, Sable, and Carry On hooks are separately optional and selected before foreign class resolution. The bundled module must be admitted by all required guards. A version-range edit alone is not qualification: inspect the actual bridge APIs and test physical sides, provider absence, explicit Off, refusal, and actual mutation consumers.

## Iteration and qualification

Source-based plan/profile iteration replaces the old template yard. Axiom is independent authoring tooling, not a dependency of the generator. No offline solver, piece catalog, imported template, or WFC pass is required. Further room families, natural entrances, and VFX remain future work.

Use [world-generation fixtures](testing/world-generation.md) for closed native generation and [packaged-client fixtures](testing/packaged-client.md#spatial-walkthrough-fixture) for arranged frames and rendering observations. [Verification](verification/prison.md) records the tested source and known limits.
