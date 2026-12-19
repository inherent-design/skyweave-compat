# Parachutist adaptations

Compat changes equipment and interaction ownership around Parachutist's existing flight implementation. Players use Body wingsuits, combined rigs, or a removable Traveler's Backpack canopy module. The provider retains movement, durability, damage, deployment synchronization, and fabric rendering. [Equipment configuration](../configuration/equipment.md) explains installation and player controls; this guide specifies the adapter boundaries.

## Admission and source owners

All current Parachutist switches default on when their prerequisites qualify. `FeatureSelection` owns the exact provider contracts and physical sides; [dependency admission](dependencies.md) explains how those contracts differ from build pins. Do not reuse the retired `parachutist.wingsuit_only` key or its experimental defaults.

| Switch                              | Prerequisite and responsibility                                                                               |
| ----------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| `parachutist.equipment`             | Parachutist and Curios; Body equipment, combined rigs, source binding, action guards, and client presentation |
| `parachutist.responsive_deployment` | Equipment adapter; takeoff request buffering and failed-toggle debounce repair                                |
| `parachutist.backpack_canopy`       | Equipment adapter and Traveler's Backpack; removable canopy upgrade                                           |
| `parachutist.recipe_viewer`         | Backpack adapter and EMI; component-aware recipe display                                                      |
| `parachutist.create_basin_crafting` | Backpack adapter and Create; component-preserving basin assembly                                              |
| `parachutist.red_bull_removal`      | Parachutist; independent drink and creative-entry removal                                                     |

`CanopyModule` owns upgrade and recipe-serializer registration; `ParachutistContent` owns drink retirement and conditional pack registration. Canonical static files belong to the modpack's Resource Patches tree and `authoring/resource-bundles.json`, built through its shared resource producer. Do not add a second always-active recipe, tag, or icon policy to Compat or the root resource tree.

`ParachutistPacks` first admits the exact qualified content under `skyweave_resource_patches/packs/<id>` in the resource JAR, using a content digest independent of ZIP metadata. It preserves the existing repository IDs and top priority. Equipment and Red Bull enter server data only with their own selection; icons enter client resources. A present but changed embedded tree is refused, without falling back to a stale external ZIP. Missing embedded directories retain the previous exact-size/SHA-256 external transport for older pack exports; the current public 0.55.0 consumer still needs those exports. Turning a switch off registers neither representation. This source migration has unit and packaged-resource checks, not a new native gameplay/reload qualification.

## Equipment and component custody

Curios Body supplies wingsuits, Back supplies canopies, and Head supplies goggles; cosmetic equipment does not grant flight. Under the equipment adaptation, Chest is not a wingsuit source and the standalone canopy item is assembly material rather than deployable equipment. The Accessories bridge maps Body equipment to its native `cape` slot; its `back` slot remains independent. Preserve that mapping and the user's equipment preferences.

The preliminary `canEquipFromUse` query can arrive without a slot context. Compat admits that preliminary query while preserving the provider's actual Body and non-cosmetic checks when a context exists. Accessories retains final slot admission and insertion. A successful Body equip consumes only its own per-hand Use: preserve foreign cancellation and consuming prediction, and report server success only for the matching replacement. Wingsuits use ordinary-item Shift-click routing rather than the forbidden armor slot.

Assembly, combination, and recovery must preserve names, wear, fabric patterns, nested canopy components, the named blank module, and unrelated backpack cargo. Mixed wool produces a neutral assembly; dyeing follows the native fabric owner. Keep saved native item and component IDs available even when an item's old placement is inactive.

### Select and retire one canopy source

`CanopySources.choose` prefers a canopy attached to the equipped Body rig, then an admitted backpack module. Opening binds the exact host, slot, module, and canopy until retraction. Losing or replacing that source closes it; it must not fall back to another available canopy or deploy automatically later.

The server publishes the chosen payload before the provider's tracking-state event. Tracking and reentry bind it to the actual entity ID, UUID, and dimension. A backpack source requires the client's source channel; a server-only backpack canopy must not start silently. Logout, clone, world, and tracking lifetimes cannot reuse an unrelated actor or source.

`CanopyModule` and the native backpack upgrade manager retain insertion, duplicate refusal, capacity, removal, and reconstruction rules. A raw inventory wrapper is not an equipment permission check. Test the real menu owner before changing slot eligibility.

## Flight, climbing, and Use

The suit keeps native fall-flying state, `WingsuitMath`, gravity, steering, braking, speed limits, collision damage, and eligible-flight wear. Compat adds no fall immunity, flight-episode damage formula, or `parachutist.safe_landing` switch. An upstream provider can independently alter damage; a minimum-provider positive does not prove the same outcome in a complete pack.

Native climbability retires wing flight and a deployed canopy. Validated Simulated rope ownership supplies a separate guard for controllers that do not set climbability or passenger state. Bind that ownership to the actual actor, connection, source, range, and native controller; generic hook presence is insufficient. Preserve ordinary detach and flight-start packet ordering. A rejected flight request must not be replayed after the rope releases it.

`WingsuitActions` refuses ordinary block, item, and entity Use during effective wing flight. It also stops use begun before flight and suppresses charged-item release effects while retaining native cleanup. Canopy mode keeps ordinary Use. A separately admitted Shared Use hook press passes through the original permission dispatch before skipping ordinary effects; canceled, consumed, and denied results remain authoritative. Wearing a rig alone is not evidence that wing flight owns the action.

## Responsive deployment input

`ResponsiveDeployment` wraps the original toggle rather than replacing deployment. Only its fall-distance eligibility read changes. If no open/close transition occurs, the previous native timestamp is restored so a failed attempt spends no debounce. Successful toggles retain the provider's five-tick debounce, setter, environment checks, and synchronization.

A ground press can leave one request on the actual player for at most three server ticks. It records the originating level, actor tick, and exact source. A read-only environment query scopes out only the ground check; it does not change the player's ground flag or bypass climbing and rope rules. Each tick rechecks the deadline, environment, source identity, and current priority before one original toggle attempt after takeoff. Repeated taps cannot extend the request or enqueue a later close. Expiry, source change, logout, dimension change, and cloning clear it. The scoped query is removed in `finally`; no global UUID queue or saved request exists.

## Skybound canopy movement

The independent switch `grapplemod.canopy_handoff` has a native server packet guard and a client post-detach handoff. The client adapts only `AirFrictionPhysicsController`’s native movement-override predicate. A current local controller, matching actor/world, deployed canopy, valid environment, and nonempty native canopy source are required. The existing upstream opt-out still checks its first-tick and rocket conditions, copies the actor’s actual motion, and disables/unregisters the air controller through its original method. The adapter does not write motion, position, fall distance, damage, or canopy state.

The reproduced failure followed hook attachment, accepted canopy deployment, and hook release. Skybound’s retained air controller accumulated a downward speed while the canopy kept the visible descent slow. A false ground state caused native Parachutist pre-tick closure above the floor; the subsequent movement/fall path applied lethal damage after protection was gone. The correction relinquishes that competing post-detach movement owner. It does not alter attached hook control, native canopy inflation, ordinary unprotected falls, or the authority of genuine closure and equipment loss.

On the server, the original Skybound movement handler still checks the sender’s entity identity and applies its native position update. Only its velocity assignment and two synthetic fall-distance writes defer while the server’s current canopy is deployed, its source exists, and the actor remains alive and outside the other invalid movement environments. Ground alone is not a veto during that accepted canopy’s landing transaction; native Parachutist still closes it. The guard retains no marker, timer, or protection after closure. It neither zeros fall distance nor cancels damage: incomplete inflation and ordinary unprotected falls keep native accounting.

The hook and canopy private contracts remain exact-pinned. Absence and explicit off select no hooks or foreign version constraints. Dedicated servers select the packet guard without resolving the client controller hook. Shared Use and the equipment-source adaptation are independent, rather than prerequisites.

## Instruments and rendering

The altimeter measures native collision/fluid clearance toward the dimension minimum. World Y and descent speed are separate values. Do not substitute island sea height or DH geometry, load chunks, or invent tickets to obtain a reading. An unchanged delivered-chunk count does not prove the whole query was resident or cheap.

`ParachutistInstrumentPlayerMixin` binds the HUD to the actual `LocalPlayer` reference. When that reference changes, it clears the active flag so the original instrument resets and samples for the new player. Native inputs, results, eligibility, text, and five-tick cadence stay unchanged.

`FlightRotation.cosine` corrects only rounding within four representable double steps outside the valid cosine interval. Valid values remain bit-identical; nonfinite and farther-invalid inputs are forwarded unchanged. The original `acos` runs once, including rotation retirement after flight eligibility ends. This repairs one numerical boundary, not arbitrary pose or animation faults.

The canopy adapter suppresses the two pouch/detail parts while preserving the provider's harness, canopy, lines, pilot, bridle, fabric images, and source synchronization. First-person rendering remains native. Check wide/slim skins, owner versus tracked player, source removal, reentry, resource reload, and the selected shader separately; finite matrices alone do not establish visual fit.

## Crafting consumers

EMI keeps one presentation for each stable module combination and recovery recipe ID. It removes only bridge duplicates of those recipes, preserving component-bearing choices and the returned canopy. Recipe display does not establish ingredient debit or server crafting.

The active module exposes a copy of its stored canopy through NeoForge's item crafting remainder. This supports Create's mechanical crafter, which gathers item remainders rather than the recipe remainder. Malformed modules expose none; inactive saved identities stay passive. Ordinary crafting and the vanilla Crafter retain recipe-owned remainders.

Create's shapeless basin path otherwise uses a representative display result. `CanopyBasinRecipeMixin` snapshots indexed ingredients during capacity simulation and assembles the component-bearing result from that same invocation in the commit pass. The dummy's empty backing grid cannot supply this input. Create retains debit, capacity, and remainder handling; unrelated recipes and global crafting are unchanged.

## Existing-save upgrade boundary

No adapter converts Reliable Gliders registry IDs or silently moves old equipment. Moving a `reliable_gliders:*` item into ordinary inventory does not remove its registry dependency. Keep the original provider and slot data until a separately selected recovery or conversion is complete.

Before changing that provider set, stop the original game normally and retain a restorable complete save with its matching providers, configuration, and equipment preferences. Review a separate copy, including offline players, cosmetic/overflow slots, nested containers, graves, item entities, and mod-owned storage. Preserve names, wear, attachments, and restrictions. Unknown storage, unreadable data, or unresolved old items blocks registry removal. A fresh save does not establish whole-save migration or rollback after new writes.

Legacy Parachutist Chest suits and Back canopies remain accessible for explicit recovery, with their complete components. They do not regain flight under the adapted policy. Preserve native detachment recipes. Reverting requires the matched original save and provider cohort together. New-world `defaultconfigs` do not update existing `serverconfig`, and seeded client settings do not override personal bindings.

## Qualification and updates

[Testing](testing/equipment.md) owns commands and fixture inputs. [Verification](verification/equipment.md#parachutist-046-release-carry) records release carry; [responsive deployment evidence](verification/gameplay.md#responsive-deployment-and-shared-hoe-patterns) covers the later input patch. [Earlier equipment studies](research/parachutist.md) summarize controls that informed the current contracts.

Keep these boundaries separate when changing a hook:

| Boundary                | Relevant controls and limits                                                                                                                              |
| ----------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Content and persistence | Seventeen variants, real recipe/result-slot operations, native player-data writer and fresh-process readers; not an exhaustive personal-save conversion   |
| Equipment and actions   | Integrated and TCP per-hand Use, native menu insertion/retrieval, prediction, permission denial, ongoing-use retirement; callbacks are not hardware input |
| Source lifetime         | Rig/backpack priority, source withdrawal, tracked reentry, and component custody; no automatic fallback                                                   |
| Movement                | Native climbing, validated rope stow, deliberate hook overlap, and landing damage; no general latency or custom-controller promise                        |
| Instruments             | Query/result and actor lifetime controls; sampled cost and residency are fixture-specific                                                                 |
| Rendering               | Native layer geometry, fabric, reload, and selected owner/tracked views; not every skin, shader, or resource pack                                         |

Inspect changed provider bodies, target descriptors, recipes, codecs, source-channel order, and actual menu owners. Recheck minimum, disabled, absent, and affected playing combinations. Historical controls retain their original provider and library inputs; later publication or an unrelated library update does not rerun them.

<a id="current-revised-design-evidence"></a>
<a id="historical-wingsuit-only-controls"></a>
<a id="exact-input-and-optional-policy"></a>
<a id="native-content-controls"></a>
<a id="equipment-flight-and-landing"></a>
<a id="instruments-and-world-frames"></a>
<a id="rendering-and-remaining-acceptance"></a>
<a id="native-backpack-upgrade-menu"></a>
<a id="canopy-data-across-server-jvms"></a>
<a id="owner-canopy-geometry-and-fabric"></a>
<a id="native-remote-canopy-presentation"></a>
<a id="tracking-reentry-and-bound-source-removal"></a>
<a id="native-entity-use-and-permissions"></a>
<a id="deliberate-hook-and-canopy-combinations"></a>
<a id="revised-acquisition-and-progression"></a>
<a id="recipe-viewer-presentation"></a>
<a id="create-basin-crafting"></a>
