# Fishing integration

`fishing.local_populations` combines the eligible Hands-On Fishing catch pools from Tide and Starcatcher. It requires all three providers and defaults on when their exact private contracts qualify. It does not replace rods, tackle, fish identities, native restrictions, or landing ledgers.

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

Hands-On's handling weight is not an independently calibrated physical measurement. Its landing bridges derive Tide length and Starcatcher's displayed measurements from that weight, potentially replacing a factory's rolled length. The selected species and population adaptations do not change that behavior or rewrite existing catches. A separate measurement policy and affected-consumer review are required before changing it.

## Legacy rods

Hands-On's native acquisition and periodic inventory handlers retain responsibility for Tide and Starcatcher rods. The inventory fallback checks every twenty player ticks; it remains enabled. Native conversion transfers compatible tackle into the new rod, returns excess tackle to inventory or drops it when full, and preserves the supported name, enchantment, and repair-history fields. Closed containers are not rescanned by this inventory fallback. This integration adds no second converter or claim that the existing scan causes lag.

## Qualification

[Executed fishing checks](verification/gameplay.md#fishing-pools-species-and-landings) record original/corrected controls, actual landing results, and remaining limits. `LocalCatchResolverTest` covers deduplication, lazy construction, budget separation, locality stability, and numeric boundaries. The separate pool and landing observers are disposable fixtures and are not included in the mod.
