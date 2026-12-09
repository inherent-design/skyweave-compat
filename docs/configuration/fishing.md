# Fishing

[Configuration overview](../configuration.md)

Compat connects Hands-On Fishing with Tide and Starcatcher while keeping their fish, tackle, progression, and handling rules. Install the [supported versions](../../README.md#compatibility-matrix) on both client and server. Create: Skyweave supplies the pack's fishing configuration and physical profiles; installing Compat alone does not install those pack files.

## Choose adaptations

Open Config and search for **Fishing**, or browse **Inventory and recovery → Harvesting and food → Fishing**. These independent startup switches default on when their providers qualify. Restart the affected client and server after changing them.

| Setting                      | Effect                                                                                                                                                                                                                      |
| ---------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Local fishing populations    | Combine eligible catches across all three mods. Nearby regions have stable resident species and occasional visitors; native bait, equipment, habitat, and progression restrictions remain.                                  |
| Fish and seafood recognition | Recognize Starcatcher's declared fish, eels, crabs, and shrimp in Hands-On Fishing without treating junk as fish. Requires Hands-On Fishing and Starcatcher.                                                                |
| Tide void-fishing height     | Apply Tide's dimension and height limits to its catches. Starcatcher's sky-fishing conditions remain independent. Requires Hands-On Fishing and Tide.                                                                       |
| Physical fish measurements   | Give future catches size and mass estimates from the server's species profiles. Handling weight, fights, rarity, rewards, and existing specimens remain unchanged. Requires all three mods and a matching physical profile. |

The [switch reference](features.md#adaptation-switches) owns exact keys and prerequisites. Disabling one adaptation does not enable or disable the others.

## Read catch measurements

**Handling weight** is the original fishing statistic. Size and mass estimates describe the specimen separately; they do not replace handling or determine rewards. Existing unit preferences remain with the fishing mods. Changing profiles or disabling physical measurements affects future catches and does not erase values already saved on fish.

Hands-On's journal represents water and lava habitats. An air-only species can remain in Starcatcher's catalogue without acquiring an unsupported Hands-On habitat entry.

## Server profiles and recovery

Data packs can supply `data/skyweave_compat/fishing_populations/default.json` and `data/skyweave_compat/fishing_measurements/default.json`. Without a population file, Compat uses its built-in locality defaults. Without a physical profile, it leaves physical measurements unchanged. The [data contract](../development/fishing.md) specifies fields, units, domains, and model choices for pack authors.

A malformed or invalid profile rejects data reload and retains the previous complete policy. Correct the file named in the error, then reload server data. Do not reset catches or journals to repair a profile. Initial Create: Skyweave physical values are playtest estimates, not verified balance or biological measurements.
