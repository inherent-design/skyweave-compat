# Prison content and authoring

The `prison/` Gradle module owns the exit-only content foundation. It has no dependency on Compat or re:form, and the Compat distribution bundles its JAR through JarJar. Content registers only when `skyweave_resource_patches` is present; the pack owns dimension definitions, generation profiles, loot, and provisional models. The current development candidate has scoped native qualification for entry, return nodes, saved state, authoring, region navigation, protection, and normal grave recovery. The owner playtest and final delivery checks remain separate.

The permanent identities are mod ID `skyweave_prison` and dimension `skyweave_prison:labyrinth`. Preserve them in saved worlds. The [player and operator guide](../prison.md) owns the ordinary setup and recovery journey; the pack's [design guide](https://github.com/inherent-design/create-skyweave/blob/main/docs/developers/prison.md) owns the broader experience.

## Generation and editable data

The generator implements four layers: reciprocal regional routes and courtyard anchors, office/service/courtyard districts, connected cell templates, and deterministic lights plus service loot. Each region is eight 16-block cells wide. Central ports agree across region boundaries, including negative coordinates; room connections reach the route graph independently of chunk request order. Generation writes only its current chunk and queries no neighboring chunks.

The pack's `resource-patches/data/skyweave_prison/dimension/labyrinth.json` supplies the biome source, layout revision, and profile. Schema 1 accepts a namespaced profile identity, floor Y from 16 through 224, odd doorway widths 3 or 5, doorway heights 3 through 5, a salt, and exactly four templates: `hall`, `room`, `service`, and `courtyard`. Each template supplies registered floor, wall, ceiling, and light block IDs and a height from 6 through 16. Structural palettes reject air, fluids, and block-entity blocks. The service decoration separately owns its loot barrel.

The initial palettes accept stable, harmless full-cube blocks. Air, fluids, block entities, gravity blocks, TNT, magma, and non-full collision shapes are refused; the light material must emit light in its default state. Broader shapes need an explicit connector/support design rather than an unchecked block-ID substitution.

The generator codec records `layout_revision: 1`. A future geometry change needs a distinct revision and an explicit saved-world decision; do not change the meaning of an occupied revision. Its seed, registry generator ID, canonical profile encoding, and any verified provider policy contribute to mapping identity. Compat's geological provider contributes its existing verified generation fingerprint instead of relying on raw native codec fields alone.

Before generation, `skyweave-prison-profile.sha256` is written and read back in the dimension's storage folder. Changed profiles, malformed markers, symlinked storage, and occupied unmarked region storage refuse automatic adoption. Saved node data retains a matching profile observation. `/reload` is not an instruction to replace occupied geography; initial generation edits require a new review world until migration is explicitly implemented.

The initial loot table is `skyweave_prison:chests/service`. Its paper and bread are a prototype baseline, not accepted progression rewards. `skyweave_prison:unsafe_landings` extends built-in fire, fluid, portal, and damaging-block landing refusals with pack-specific hazards.

## Mapping and personal state

One `NodeLedger` owns node locations and mappings; reverse queries derive from it. A destination records the saved-world UUID, dimension, registry generator ID, profile fingerprint, main-cluster ID, island ID, main/satellite kind, and actual landing. Main-cluster mappings use their cluster ID as the island ID. Satellite records retain their parent cluster and a distinct island ID; recording one does not implement the later local-warp rules.

Personal visits, discovery, stabilization, and awakening remain separate. Actual presence near a current, safe mapped landing establishes a visit. A locator, remote view, binding command, or another player's progress does not. Operator state commands are test authority, not earned survival progression. Rebinding is explicit, and removing a node or mapping retains personal history.

`skyweave_prison_nodes` uses saved-data schema 1. Unknown schemas and malformed records retain the original NBT and refuse mutation. The foundation supports 128 authored nodes and up to 4,096 retained node/visit facts per player. Do not silently truncate records to fit those limits.

## Transport and protection

The server accepts at most four pending crossings, prepares at most four chunks per crossing, and times out after 100 server ticks. It leases destination chunks, validates actual standing-size clearance and support, and rechecks mapping, permission, personal eligibility, attachment state, and world identity immediately before commitment. Current preparation supports standing footprints up to three blocks wide/deep and 16 blocks tall; larger bodies refuse without alteration.

Crossings use the native dimension transition and verify the resulting level and position. The boolean teleport overload alone is insufficient because it can return true after a refused dimension change. Cancellation, timeout, logout, level unload, and server stop retire the request and its tickets. A partial or uncertain native result is reported for inspection rather than retried.

The content module owns vanilla travel, fluid, placement, breaking, piston, and explosion boundaries. It preserves native respawn and permits the selected grave interaction/air-placement paths. Compat independently owns `prison.carryon_travellers`, `prison.create_protection`, and `prison.sable_protection`. These qualify provider metadata and required bytecode members before selecting foreign hooks; absent, disabled, or incompatible optional units resolve no foreign target classes. An installed provider with missing protection prevents opening the selected prison content rather than continuing with an unprotected saved world.

Carry On protection rejects pickup before its script or custody effects. Create protection runs before custom movement-check short circuits. Sable protection refuses native gathering with its no-blocks result and excludes moving-storage landings. These are specific reviewed boundaries, not proof against arbitrary third-party code that writes blocks directly. The current cohort has original Create/Sable query controls outside the prison and refusal inside it, a Carry On pickup refusal, an explosion-preservation check, and original grave recovery. This does not establish every modded tool, complete assembly pipeline, or arbitrary direct world write.

Node appearance is provisional vanilla geometry with per-observer gray/white tint. The server sends only that player's awakened positions; disconnect clears client state. The optional channel preserves standalone installation behavior, and entry refuses clients without the content channel. Finished white-body/outline effects, challenge mechanics, natural entrances, and seamless transport remain later milestones.

## Verification

Run the root `./gradlew check build` and the affected content tests. Structural metadata tests establish early refusal without defining foreign classes; they do not prove provider semantics. Native qualification must cover a connected route, doorway and region boundaries, a negative region, authoring operations, both lookup directions, two eligible main destinations, an ineligible control, a satellite target, personal-state separation, unsafe/refused crossings, inventory and grave custody, and save with a fresh reopen.

Reuse the common bench and related action/reset batches described in [testing](testing.md). Preserve the original world, accepted negatives, and normal process retirement. Provide a representative route for the owner's M1 review, and report pending human feedback separately; an automated walk is not invented user acceptance. Record later provider, rendering, performance, and transition exclusions with their actual milestone instead of importing the entire remaining prison programme into this foundation.
