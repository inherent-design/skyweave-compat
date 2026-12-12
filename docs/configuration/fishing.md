# Fishing

[Configuration overview](../configuration.md)

Compat connects Hands-On Fishing with Tide and Starcatcher while keeping their fish, tackle, progression, and handling rules. Install the [supported versions](../compatibility.md) on both client and server. Create: Skyweave supplies the pack's fishing configuration and physical profiles; installing Compat alone does not install those pack files.

## Choose adaptations

Open Config and search for **Fishing**, or browse **Inventory and recovery → Harvesting and food → Fishing**. These independent startup switches default on when their providers qualify. Restart the affected client and server after changing them.

| Setting                      | Effect                                                                                                                                                                                                                                      |
| ---------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Local fishing populations    | Combine eligible catches across all three mods. Nearby regions have stable resident species and occasional visitors; native bait, equipment, habitat, and progression restrictions remain.                                                  |
| Fish and seafood recognition | Recognize Starcatcher's declared fish, eels, crabs, and shrimp in Hands-On Fishing and bind supported live fish to their native models without treating junk as fish. Requires Hands-On Fishing and Starcatcher.                            |
| Tide void-fishing height     | Apply Tide's dimension and height limits to its catches. Starcatcher's sky-fishing conditions remain independent. Requires Hands-On Fishing and Tide.                                                                                       |
| Physical fish measurements   | Bind future catches to one physical specimen and expose its measurements and exact collection records. Challenge remains independent; native reward services use the declared rank mapping. Requires all three mods and a matching profile. |

The [switch reference](features.md#adaptation-switches) owns exact keys and prerequisites. Disabling one adaptation does not enable or disable the others.

## Read catch measurements

With a prospective profile, catch feedback reads **Length XX.XX cm Weight XX.XX lb**, with gray labels, white values, and shadow. The fish tooltip shows the same **length in centimetres** and **mass in pounds**. Ordinary values use two decimal places; very small masses retain useful precision. Size rank compares fish within a species on a 0–100 scale. The supplied profile places ordinary fish in 0–95 and Giants in the upper band; this does not imply a 5% giant chance. Species rarity and Golden color remain independent. Earlier specimens retain their original rank interpretation. Fight difficulty is separately calibrated and is not the fish's physical mass.

Open Starcatcher's unsigned guide and choose **Fish collection** for exact longest/heaviest records. Search by name or item ID; wide screens show the list and details together, while narrow screens use a detail view with a back action. **Guide and services** returns to the original guide for habitat, tracking, tournaments, selling, signing, and help. Signed guides retain their historical owner's data. Older grades cannot establish an exact mass, and an unavailable server record is not a zero record.

Existing items retain their saved measurements and model. Changing profiles affects future catches; it does not convert old specimens or reprice an already running tournament. The native reward services still own rewards and selling; physical mass is not a new currency or nutrition rule. A processed remainder labels its original body length separately from its remaining mass.

Hands-On's journal represents water and lava habitats. An air-only species can remain in Starcatcher's catalogue without acquiring an unsupported Hands-On habitat entry.

## Server profiles and recovery

Data packs can supply `data/skyweave_compat/fishing_populations/default.json` and `data/skyweave_compat/fishing_measurements/default.json`. Without a population file, Compat uses its built-in locality defaults. Without a physical profile, it leaves physical measurements unchanged. The [data contract](../developers/fishing.md) specifies fields, units, domains, and model choices for pack authors.

A malformed or invalid profile rejects data reload and retains the previous complete policy. Correct the file named in the error, then reload server data. Do not reset catches or journals to repair a profile. Initial Create: Skyweave physical values are playtest estimates, not verified balance or biological measurements.
