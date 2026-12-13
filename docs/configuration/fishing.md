# Fishing

[Configuration overview](../configuration.md)

Compat connects Hands-On Fishing with Tide and Starcatcher while retaining their fish, tackle, progression, and handling rules. Install the [supported versions](../compatibility.md) on both client and server. Create: Skyweave supplies its own configuration and physical profiles; installing Compat alone does not install those pack files.

## Choose adaptations

Open Config and search for **Fishing**, or browse **Inventory and recovery → Harvesting and food → Fishing**. These independent startup switches default on when their providers qualify. Restart the affected client and server after changing them.

| Setting                      | Effect                                                                                                                                                                                               |
| ---------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Local fishing populations    | Combine eligible catches across the three mods. Nearby regions have resident species and occasional visitors; bait, equipment, habitat, and progression restrictions remain.                         |
| Fish and seafood recognition | Recognize Starcatcher's fish, eels, crabs, and shrimp in Hands-On Fishing and bind supported live fish to their models without treating junk as fish. Requires Hands-On Fishing and Starcatcher.     |
| Tide void-fishing height     | Apply Tide's dimension and height limits to its catches. Starcatcher's sky-fishing conditions remain independent. Requires Hands-On Fishing and Tide.                                                |
| Physical fish measurements   | Give future catches consistent measurements and exact collection records. Challenge remains separate; reward services use the declared rank mapping. Requires all three mods and a matching profile. |

The [switch reference](features.md#adaptation-switches) owns exact keys and prerequisites. Disabling one adaptation does not change the others.

## Read a catch

With a physical profile, feedback shows the fish name above **Length XX.XX cm Weight XX.XX lb**. Labels are gray, values are white, and text has a shadow. The tooltip shows the same length in centimetres and mass in pounds.

Ordinary values use two decimal places; very small masses retain useful precision. Fight difficulty and handling are calibrated separately from physical mass.

Size rank compares fish within a species on a 0–100 scale. The supplied profile places ordinary fish in 0–95 and Giants in the upper band; this does not imply a 5% Giant chance. Species rarity and the Golden trait remain separate facts, and earlier specimens keep their saved rank interpretation.

## View records and services

1. Open Starcatcher's unsigned guide and choose **Fish collection**.
2. Search by name or item ID. Wide screens show the list and details together; narrow screens open details with a back action.
3. Use **Guide and services** to return to the original guide for habitats, tracking, tournaments, selling, signing, and help.

Signed guides retain their historical owner's data. An unavailable server record is not a zero record, and an older grade cannot supply an exact physical mass.

Existing items retain their saved measurements and model. Changing profiles affects future catches, not old specimens or the scoring basis of an already running tournament. Rewards and selling keep their mod's rules; physical mass is not a new currency or nutrition rule.

A processed remainder distinguishes its original body length from its remaining mass. Hands-On's journal represents water and lava habitats; an air-only species can remain in Starcatcher's catalogue without an unsupported Hands-On habitat entry.

## Server profiles and recovery

Data packs can supply `data/skyweave_compat/fishing_populations/default.json` and `data/skyweave_compat/fishing_measurements/default.json`. Without a population file, Compat uses its built-in locality defaults; without a physical profile, it leaves physical measurements unchanged.

A malformed or invalid profile rejects data reload and retains the previous complete policy. Correct the file named in the error, then reload server data. Do not reset catches or journals to repair a profile.

Initial Create: Skyweave physical values are playtest estimates, not verified balance or biological measurements. The [data contract](../developers/fishing.md) gives pack authors the profile fields, units, domains, model choices, and preservation rules.
