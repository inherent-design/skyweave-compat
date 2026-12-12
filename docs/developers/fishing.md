# Fishing integration

`fishing.local_populations` combines the eligible Hands-On Fishing catch pools from Tide and Starcatcher. It requires all three providers and defaults on when their exact private contracts qualify. It does not replace rods, tackle, fish identities, native restrictions, or landing ledgers.

The four Hands-On fishing units admit only the reviewed Hands-On Fishing 1.1.4 and retained 1.1.3/1.1.1 contracts, with the existing exact Starcatcher/Tide providers. Build pins use 1.1.3; the reviewed 1.1.4 non-animation targets are byte-identical. Unknown optional metadata now leaves the complete affected unit inactive before hooks, while retaining requested settings and native behavior. SC5 is design-only and is not this implementation target. Neighboring versions and unknown releases are not implicitly admitted. The 1.1.3 provider adds native first-person rod/unhook camera handling and preserves its own optional-provider routes. Source admission and compiled hooks do not qualify visible fishing, landing custody, remote players, or the new Diegesis station behavior; run the affected native checks before claiming those outcomes.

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

`fishing.physical_measurements` selects one measurement integration when Hands-On Fishing, Starcatcher 4.4, and Tide qualify. The pack supplies its server data; without a profile, native writers remain available. Schema 1 retains the earlier physical projection contract. Schema 2 enables prospective specimens and the expanded read-only collection. Its optional `giantStartRank` declares a band boundary strictly between zero and one; omission retains the earlier ordinary-rank interpretation. SC5 is a future design target, not an admitted implementation.

After the native species and gear-fit decision, the server binds an immutable specimen before the original visible-item copy and fight. It saves a UUID, species, model/profile digest, exact centimetres and grams, reference size rank, separately calibrated native challenge, projected reward grade, giant status, base rarity, golden result, and origin. Native HOF challenge is the initial independent calibration: mass recalibration does not change rod admission, fight power, stamina, tear, or native giant occurrence. Compatibility challenge inputs are not another displayed physical mass.

### Profiles and projections

`data/skyweave_compat/fishing_measurements/default.json` schema 2 adds `model` and `lengths` to the existing units/body-types/fish document. Every fish needs exactly one length row with `typicalLowCm`, `typicalHighCm`, `minimumCm`, `maximumCm`, and `basis`. Bounds must be finite, positive, and ordered. Typical bounds fit the untruncated lognormal q10/q90; the stored ordinary body is bounded by the explicit minimum/maximum. HOF's settled, gear/level-biased challenge draw maps once to the reference quantile. No extra random draw occurs in a tooltip, projection, guide, reload, or reconnect. Native giant scale extends the ordinary body; golden status does not change mass. The pack’s `length-first-e2` model uses `giantStartRank: 0.95`: ordinary scores are `0.95 × ordinaryQuantile`, while a Giant’s score is `1 − 0.05 × min(1, ordinaryMaximumCm / actualLengthCm)`. Larger Giants therefore continue upward within 95–100 instead of sharing one clamped score. This reference ordering is not a statement of giant frequency. Each specimen saves its boundary; earlier specimens retain their original rank and are labeled accordingly.

Schema 2 uses a length-first `POWER` body calibration or explicit `MASSLESS` exception. Mass is `referenceMassGrams × (lengthCm / referenceSizeCm)^exponent`; massless species remain zero. The pack's native Tide length anchors and authored SC/game estimates are candidate calibration, not biological certification or measured balance. Vanilla species have explicit overrides rather than retaining the contradictory paired tropical-fish mass range. A rejected document identifies its path, pack, and cause and retains the previous complete policy. Duplicate JSON keys are rejected.

Tide receives the actual length before its native journal callback, subject to its native item-save mode. Starcatcher receives actual centimetres/grams and a declared inverse-grade projection before its counter and bucket copy. For banded specimens, grade is `100 × (1 − min(1, score / giantStartRank))`: its ordinary scale is retained, and Giants saturate at zero because SC4 cannot encode their extended tail. This preserves the existing draft’s grade mapping within floating-point precision; it does not establish equivalence with pre-E mass-derived grades or measured reward distributions. Native reward services remain authoritative. A recaptured known Golden specimen keeps its trait without inventing a new golden award or celebration. Tournaments already running when a profile first binds a prospective catch retain the original native challenge-derived scoring basis for their remaining lifetime. The model activation boundary is saved in world data and survives restart.

HOF still owns bait, durability, experience, angler progression, capture, inventory/drop delivery, and native recatch rules. The additional record observer runs after native delivery returns; it never retries an award. There is no crash-atomic transaction across independent player/world saves, XP entities, and native ledgers. A consumer failure retains partial native effects and must be inspected before retrying.

### Records, legacy data, and presentation

Exact supplemental records store separate longest and heaviest specimen snapshots per species/model/profile epoch. They do not imply those bests are the same fish. The collection route pages only the requesting player's saved records; clients cannot submit a specimen, owner identity, or award. Opening the collection is read-only. The original Starcatcher guide remains the owner of habitat, signing, tracking, tournaments, selling, and help. Signed guides keep their original owner/as-of data and do not show the viewer's newer exact records.

Item measurements and catch feedback use centimetres and pounds with two ordinary decimal places; tiny positive masses retain three significant digits. Display rounding never changes saved comparisons. At Starcatcher's original notification boundary during HOF's landing, an optional server-to-client notice supplies the actual specimen to its existing two-line overlay, retaining its visibility preference, timing, and hide-GUI behavior. The first line names the fish and exceptional giant/golden traits; the second reads `Length XX.XX cm Weight XX.XX lb`, with gray labels, white values, and a text shadow. No commas, colons, or ornamental separators join these measurements. Prospective catch feedback sits two font lines above its original position, leaving the action bar available for HOF records, XP, and hints. Other SC overlays keep their original position. The notice retains first-discovery toasts and golden sounds; only the reconstructed measurement display is replaced. Catches without a prospective specimen, other rod routes, and clients without the channel retain their original notification. Counters, synchronization, and guide data are unchanged. HOF unlock/progression messages remain, and challenge records are labeled separately from exact physical bests. The notice has no client write or reward route; incompatible clients retain the native HOF feedback.

Canonical tooltips show one labeled Length/Weight pair, including Golden specimens, with gray labels and white values. Only duplicate SC/Tide measurement lines are suppressed; Tide bait/bucketability and HOF progression information remain. Historical measured items retain their saved values and original provenance. Grade-only old records cannot acquire exact physical values from a newer profile. Unknown future specimen/record schemas are retained and reported unavailable. Turning the integration off does not erase saved components. Unfought native bonus outputs receive distinct, explicitly labeled median bodies without replaying a catch counter, fight, or golden roll. Ordinary cooking retains native recipes and food effects; it does not copy a raw trophy into its output. Fillet remainders retain parent lineage and proportional remaining mass while native knife, yield, and bone services remain authoritative. Length on a remainder describes its original body.

### SC4 live-fish binding

SC4’s generic fish entity chooses its native model and texture from the item in its BODY equipment slot. HOF’s SC4 adapter instead writes and reads CHEST and reconstructs an item without its components. The species adaptation redirects that native setter to BODY and returns a one-item component-preserving copy. Existing CHEST fish remain readable without migrating equipment in a getter. The repair does not call SC4’s `setFish`, which also changes its item-drop policy. Mistback Chub uses SC4’s existing model and texture; no replacement art or renderer is added.

Known prospective bodies travel with the real hooked entity. At hook entry, a same-species native seek result supplies its complete saved primary item, retaining the specimen identity and components through the original fight and landing. Known primary recaptures preserve base rarity and Golden without another Golden roll; unfought bonus outputs remain distinct. Existing native measured fish are not recalibrated. Unsupported future specimen data travels opaquely through entity, item, and bucket custody; an unsupported release or processed remainder fails without consuming the item or spawning a replacement. Physical-measurement opt-out remains separate from species/model binding.

## Execution and qualification

Use the existing finite fishing observer and shared owned runtime/world with explicit cohort admission. Manifest cases require acknowledged setup, native action, observation, teardown, and a clean barrier. Verify heterogeneous A→B→A, deliberate dirty-state refusal, and stopped fresh-process reading. A product failure may continue only after a verified reset; identity, authority, observer, or reset failure stops the affected batch and retains partial/unrun cases. Do not provision another full runtime per fish or case. Code/provider/startup changes require a stopped relaunch, and integrated checks do not establish remote multiplayer behavior.

Current headless checks establish the model/codec domains and compiled integration. The [verification guide](verification/gameplay.md#fishing-pools-species-and-landings) owns executed native scopes; source presence alone does not qualify landing custody, visible output, persistence, or performance. Natural sky/void cast reachability remains a separate qualification question.

## Legacy rods

Hands-On's native acquisition and periodic inventory handlers retain responsibility for Tide and Starcatcher rods. The inventory fallback checks every twenty player ticks; it remains enabled. Native conversion transfers compatible tackle into the new rod, returns excess tackle to inventory or drops it when full, and preserves the supported name, enchantment, and repair-history fields. Closed containers are not rescanned by this inventory fallback. This integration adds no second converter or claim that the existing scan causes lag.

## Qualification

[Executed fishing checks](verification/gameplay.md#fishing-pools-species-and-landings) record original/corrected controls, actual landing results, and remaining limits. `LocalCatchResolverTest` covers deduplication, lazy construction, budget separation, locality stability, and numeric boundaries. The separate pool and landing observers are disposable fixtures and are not included in the mod.
