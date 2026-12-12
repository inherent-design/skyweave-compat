# Fishing integration

`fishing.local_populations` combines the eligible Hands-On Fishing catch pools from Tide and Starcatcher. It requires all three providers and defaults on when their exact private contracts qualify. It does not replace rods, tackle, fish identities, native restrictions, or landing ledgers.

The four Hands-On fishing units admit only the reviewed Hands-On Fishing 1.1.3 and retained 1.1.1 contracts, with the existing exact Starcatcher/Tide providers. Build pins use 1.1.3; neither neighboring versions nor unknown releases are implicitly admitted. The 1.1.3 provider adds native first-person rod/unhook camera handling and preserves its own optional-provider routes. Source admission and compiled hooks do not qualify visible fishing, landing custody, remote players, or the new Diegesis station behavior; run the affected native checks before claiming those outcomes.

## Starcatcher team sharing

`starcatcher.team_catches` independently repairs the reviewed Starcatcher 4.4 / FTB Teams 2101.1.12 recipient filter on both logical-server hosts. It requires neither Hands-On Fishing nor Tide. Starcatcher's native `enable_ftb_team_sharing` setting still decides whether sharing runs.

The native counter credits the catcher before calling its sharing helper. The inspected helper then selects only UUIDs equal to the catcher, duplicating that award and skipping other online members. `StarcatcherTeamCatchMixin` reverses that one comparison so the existing loop selects other online members. Native membership, online-player lookup, the original award call, its arguments, and subsequent ledger publication remain upstream-owned. This changes neither caught-item custody nor catch eligibility, timing, physical measurements, grades, or inventory. No award is fabricated for offline players or nonmembers.

Explicit Off restores the native filter. Missing providers leave the unit inactive; unsupported active targets refuse before hook selection, while unsupported-but-disabled targets impose no constraint. Headless checks cover the catcher, equal UUID objects, online teammates, offline members, nonmembers, and empty parties. Native catch statistics and item/record custody need a separate changed-versus-original landing check; a synthetic party test alone does not qualify remote multiplayer.


## Species recognition

`fishing.species_recognition` independently recognizes Starcatcher’s declared fish in Hands-On Fishing. Starcatcher leaves some eels, crabs, and shrimp out of Minecraft’s fish tag; the original Hands-On weight bridge therefore excluded them too. The adaptation broadens that bridge’s recognition, retaining its existing weight table. Hands-On’s own `Catches.isFish` then supplies its local approach, reroll, nearby-fish, and journal predicates. Native level, strength, habitat, and journal-representation restrictions still apply. Global item tags remain unchanged, and trash, non-fish entries, and summoned entities are excluded. Tide and population selection are not prerequisites.

Newly listed habitats can supply native journal credit. This does not rewrite saved records, XP thresholds, or measurement values.

Hands-On's journal represents water and lava habitats. An air-only species such as Chorus Crab remains outside that journal, with Starcatcher's catalogue retained. Species recognition does not create a habitat entry the journal cannot represent.

## Native eligibility and one draw

The upstream bridges evaluate each candidate’s conditions, equipment, bait, progression, and weight. Compat captures its identity beside the original lazy factory, without creating every candidate. The common resolver deduplicates imported fish by item identity, preferring their native provider. Only the selected factory runs.

For water, the common draw replaces the adjacent Tide and Starcatcher rerolls. Native fish and tagged ordinary junk remain separate budgets. Treasure, events, and unclassified foreign loot keep their existing owner. The `skyweave_compat:fishing_junk` item tag declares which ordinary junk can share its budget with Starcatcher’s trash entries. Items outside it retain native behavior.

Lava keeps the native fish-versus-junk/treasure decision before combining eligible fish. `fishing.tide_void_boundary` independently applies Tide's configured void surface to its imported fish and extras. The tackle must be strictly below that surface, matching Tide's positive-depth requirement. Absolute and dimension-relative settings remain Tide-owned. Starcatcher's sky conditions are unchanged. Disabling this switch restores the original HOF bridge, which can offer Tide void fish high above the world. The tackle’s position supplies the locality key, and the locality labels add no altitude restriction. Trophies, messages, crates, and other upstream pre-roll results remain upstream operations.

An unidentified lazy factory causes that roll to retain the original selection path and reports a warning. It is not discarded or evaluated merely to discover its identity. Review the installed fishing integrations or disable the adaptation while investigating.

## Local populations

Residents are deterministic for the world seed, dimension, biome, medium, region, and species. Conditional native eligibility can change which residents are available without reshuffling another species’ membership. Non-residents retain a lower visitor weight. Locality multiplies native fish weights; it cannot admit a fish its provider rejected. Non-fish budgets keep their native relative weights.

A server data pack can supply `data/skyweave_compat/fishing_populations/default.json`:

```json
{
  "schema": 1,
  "regionWidth": 512,
  "residentFraction": 0.35,
  "visitorWeight": 0.03
}
```

These are the initial playtest defaults. `regionWidth` accepts whole blocks from 16 through 16384. Both fractions accept finite values from zero through one. `residentFraction` describes stable membership, not the chance of catching a fish. `visitorWeight` scales a non-resident’s native weight; it is not an absolute catch probability. Setting both fractions to zero deliberately leaves no eligible fish in this resolver. The highest-priority profile applies at data reload after complete validation. A missing profile uses the built-in defaults. A malformed or invalid profile rejects the reload, reports its resource path, pack, and cause, and retains the previous policy. Correct the file and reload data. Profile changes affect future draws, not existing catches, records, or item components.

## Landing and measurements

The population resolver preserves the selected factory's stack for the existing landing bridges. Hands-On owns the fight, bait use, angler progression, inventory delivery, and vanilla statistic. The existing Starcatcher and Tide bridges own their collection records and item components; Compat does not add a second landing or reward writer.

`fishing.physical_measurements` independently separates future physical measurements from Hands-On’s handling weight. It requires the exact Hands-On, Starcatcher, and Tide contracts and defaults on. A missing profile retains the native measurement writers. Population selection and species recognition are not prerequisites.

The server data-pack owner supplies `data/skyweave_compat/fishing_measurements/default.json`. Schema 1 declares `units` (`size: cm`, `mass: g`), named `bodyTypes`, and `fish` keyed by native item ID. Each body type declares its model, reference size/mass, size/mass deviations, exponent, and basis. Each fish selects a body type, supplies `sizeBasis` and `massBasis`, and may override numeric calibration or positive fallback size bounds. These are physical estimates, not handling statistics or biological certification.

| Model      | Physical interpretation                                                                                                                                                                                                                      |
| ---------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POWER`    | Preserve the native Tide factory size and compute mass as `referenceMassGrams × (sizeCm / referenceSizeCm)^exponent`. Without a factory size, map the existing native grade across the declared fallback bounds without another random draw. |
| `PAIRED`   | Keep an authored paired size/mass profile using Starcatcher’s inverse linear grade parameter.                                                                                                                                                |
| `MASSLESS` | Preserve an intentional zero-mass fantasy exception.                                                                                                                                                                                         |

The native giant’s scale above its ordinary maximum extends the physical estimate; the adaptation never writes that scale or handling weight. New values enter the existing Tide length and Starcatcher caught-fish components before the native journal writers and bucket copy. Original grade, rarity, golden rules, rewards, fillet yield, and model-scale ownership remain unchanged. The only supplemental item data identifies the physical profile and its document digest. Existing specimens and records are not scanned or rewritten.

Profiles publish only after complete validation. Invalid data rejects reload with the file, pack, affected fish or body type, and cause, retaining the prior policy. Units, finite numeric domains, and positive size bounds are enforced; missing optional item identities do not load a foreign mod. Correct the data and reload, or disable the switch for future landings. Opting out does not erase measurements already saved on an item.

For newly measured fish, the native item tooltip distinguishes **Handling weight** from size/mass estimates. Small metric measurements retain useful precision; imperial and novelty unit selections retain their native formatting. Native scale still uses grade and rarity rather than the newly estimated mass. Complex catalogue consolidation remains a later playtest gate.

## Legacy rods

Hands-On's native acquisition and periodic inventory handlers retain responsibility for Tide and Starcatcher rods. The inventory fallback checks every twenty player ticks; it remains enabled. Native conversion transfers compatible tackle into the new rod, returns excess tackle to inventory or drops it when full, and preserves the supported name, enchantment, and repair-history fields. Closed containers are not rescanned by this inventory fallback. This integration adds no second converter or claim that the existing scan causes lag.

## Qualification

[Executed fishing checks](verification/gameplay.md#fishing-pools-species-and-landings) record original/corrected controls, actual landing results, and remaining limits. `LocalCatchResolverTest` covers deduplication, lazy construction, budget separation, locality stability, and numeric boundaries. The separate pool and landing observers are disposable fixtures and are not included in the mod.
