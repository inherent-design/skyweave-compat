# Fishing integration

`fishing.local_populations` combines the eligible Hands-On Fishing catch pools from Tide and Starcatcher. It requires all three providers and defaults on when their exact private contracts qualify. It does not replace rods, tackle, fish identities, native restrictions, or landing ledgers.

## Species recognition

`fishing.species_recognition` independently recognizes Starcatcher’s declared fish in Hands-On Fishing. Starcatcher leaves some eels, crabs, and shrimp out of Minecraft’s fish tag; the original Hands-On weight bridge therefore excluded them too. The adaptation broadens that bridge’s recognition, retaining its existing weight table. Hands-On’s own `Catches.isFish` then supplies its local approach, reroll, nearby-fish, and journal predicates. Native level, strength, habitat, and journal-representation restrictions still apply. Global item tags remain unchanged, and trash, non-fish entries, and summoned entities are excluded. Tide and population selection are not prerequisites.

Newly listed habitats can supply native journal credit. This does not rewrite saved records, XP thresholds, or measurement values.

The native control identified nine excluded species. The corrected fresh client recognized all nine while their Minecraft tag membership remained unchanged. Its common water path returned 446 explicitly observed unified rolls in 512 samples. This establishes recognition and execution of the new path, rather than a statistical balance claim.

The dev.13 native discriminator also reproduces a second gap: with weights recognized, the original catch path still labels all nine as snags and the journal omits them. After adapting local predicates, seven enter the bite path and two remain subject to native waiting/gates; eight gain journal entries. Chorus Crab remains outside Hands-On’s native water/lava journal representation, with Starcatcher’s catalogue retained. Explicit false on the same artifact restores the original behavior while population selection stays enabled. These are arranged species/state and journal controls, not natural bites, fights, landings, or collection records.

## Native eligibility and one draw

The upstream bridges evaluate each candidate’s conditions, equipment, bait, progression, and weight. Compat captures its identity beside the original lazy factory, without creating every candidate. The common resolver deduplicates imported fish by item identity, preferring their native provider. Only the selected factory runs.

For water, the common draw replaces the adjacent Tide and Starcatcher rerolls. Native fish and tagged ordinary junk remain separate budgets. Treasure, events, and unclassified foreign loot keep their existing owner. The `skyweave_compat:fishing_junk` item tag declares which ordinary junk can share its budget with Starcatcher’s trash entries. Items outside it retain native behavior.

Lava keeps the native fish-versus-junk/treasure decision before combining eligible fish. Air keeps the native sky and void restrictions. The tackle’s position supplies the locality key; the locality labels do not add an altitude restriction. Trophies, messages, crates, and other upstream pre-roll results remain upstream operations.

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

These are the initial playtest defaults. `regionWidth` accepts whole blocks from 16 through 16384. Both fractions accept finite values from zero through one. `residentFraction` describes stable membership, not the chance of catching a fish. `visitorWeight` scales a non-resident’s native weight; it is not an absolute catch probability. Setting both fractions to zero deliberately leaves no eligible fish in this resolver. The profile applies at data reload after complete validation. It changes no existing catch, record, or item component.

## Verification scope

The initial candidate passed the required build, 768 Java tests, and the tool checks. Two fresh native integrated clients each sampled 512 actual `CatchRoll` results at an arranged river-water tackle, with the adaptation off and on. Both produced Tide and Starcatcher catches, retained unlanded bait, and exited normally. The original control already supported both providers; it is not evidence of a universal Starcatcher exclusion. The corrected run emitted no unidentified-factory warning or fishing error.

This sampling does not establish balance, actual rod input, landing, measurements, rewards, ledgers, persistence, lava or air behavior, or full-pack acceptance. Those remain separate qualification work. `ClientFishingPoolProbe` owns the native sampling fixture; `LocalCatchResolverTest` covers deduplication, lazy construction, budget separation, locality stability, and numeric boundaries.
