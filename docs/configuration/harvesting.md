# Harvesting and food

[Configuration overview](../configuration.md)

## Cookery sickle interaction

`kaleidoscope_cookery.disable_sickle` defaults to `true` for Cookery 1.7.0. Restart after changing it. It disables the sickle's native right-click use action on both sides, before its harvest sweep, item drops, durability charge, and cooldown. It does not remove or alter existing item stacks, disable left-click breaking, remove recipes, or change other blocks' or items' interactions. Recipe changes and RightClickHarvest installation/configuration belong to the modpack.

Explicit `false` restores the original upstream sickle behavior. Compat no longer supplies perennial, berry, regrowth, or annual-crop sickle repairs. The retired `kaleidoscope_cookery.perennial_harvest` key is not an alias; remove it from authored configuration before using the new version. When upgrading an older installation, adopt the artifact declaring this key and its configuration together. [Release history](../../RELEASE_NOTES.md) records the migration boundary. See the [harvesting profile](../development/harvesting.md) for the crop inventory and separate RightClickHarvest review.

## Food processing and containers

Cookery adapters target 1.7.0. Its earlier 1.6.0 artifact is not admitted by enabled adapters; use a matching older Compat cohort or explicitly disable the affected switches. These settings do not convert saved inventories or crops.

`kaleidoscope_cookery.steamer_contents` preserves food already in a lower steamer tier and the contents of containers remaining in a filled stack. It retains native stacking, placement, and container debit. Explicit false restores the upstream path. The repair does not recover food overwritten before it was installed. The [Cookery fixture guide](../development/testing/cookery.md) records the processing and custody controls; [verification](../development/verification.md) retains their executed scope.

## Consistent RightClickHarvest crops

With `rightclickharvest.expanded_crops` enabled, ripe sweet berries, glow berries, Cookery tea, tomatoes, and chillies use their original picking actions through RCH. Sweet berries retain their bush at age 1, glow berries retain their vine, tea resets from age 5 to 3, and tomatoes/chillies reset from age 7 to 5 with their native yields. Native picking supplies its own drops; RCH rewards and tool wear run once afterward. Immature plants are left intact. Cookery families are admitted only for optional Cookery 1.7.0-neoforge+mc1.21.1; vanilla families do not require Cookery.

Cookery rice resolves any of its three segments to the ripe root, emits root loot once using RCH’s annual seed reservation, and resets growth while preserving waterlogging and segment structure. Rice remains annual. Connected melon/pumpkin fruit resolves from either the fruit or its correctly facing attached stem, keeps the mature stem, and deduplicates to one fruit. Generated/unattached fruit remains an ordinary block. Tavern grapes remain shear-only.

One horizontal footprint dispatches all admitted target families. Direct stem/column/segment clicks anchor the footprint at the resolved fruit or growing base. Cane, cactus, bamboo, and kelp cut upper growth once per column and retain the bottom. There is no generic vertical plant-clearing sweep. Native crop, tool, hunger, area, and Sneak policies remain authoritative; no arbitrary block-use actions are dispatched to neighboring blocks.

The complete pack profile removes the earlier temporary tomato/chilli/rice entries from `rightclickharvest:blacklist` only when this adapter is installed. It also removes cocoa, sugar cane, and cactus from the upstream `radius_harvest_blacklist` to permit the selected shared pattern. NeoForge’s tag `remove` entries can make this adjustment without replacing unrelated entries. Those are explicit pack policies, not silent blacklist bypasses by Compat. A higher-priority user blacklist still refuses targets. Disable the adapter or omit RCH to remove its optional hooks; pack-authored tag choices remain independently owned.

### Hoe harvest patterns

`rightclickharvest.hoe_footprints` defaults on for the admitted RCH providers and applies to ordinary RCH crops and the attached-fruit adapter. Patterns lie at clicked Y, anchored on the clicked target. Wood extends in the player's horizontal cardinal facing direction. Diamonds use Manhattan distance. Normal RCH maturity, blacklist, tool, hunger, reward, and protection checks still run per target.

| Held tool             | Footprint                      | Maximum targets |
| --------------------- | ------------------------------ | --------------- |
| No hoe                | Single                         | 1               |
| Wooden hoe            | Clicked target and one forward | 2               |
| Stone hoe             | 3×3 diamond/cross              | 5               |
| Iron hoe              | 3×3 square                     | 9               |
| Golden or diamond hoe | 5×5 diamond                    | 13              |
| Netherite hoe         | 7×7 diamond                    | 25              |

Item durability is unchanged. A batch stops when its held hoe breaks or is replaced. RCH's `harvestInRadius=false` still selects only the clicked target. Unassigned modded hoes keep their native RCH tier-tag assignments and shapes. Cane, cactus, bamboo, and kelp resolve one logical harvest per column, preserving the base. Each can initiate or join the shared footprint when permitted by the radius blacklist. Fruit and stem clicks deduplicate to one fruit. With this adaptation enabled, the clicked native crop must succeed before neighbor harvesting begins. A refused neighbor is left intact without undoing other successful targets. No chunks are loaded to expand the footprint. Explicit false restores native RCH area handling and the fruit adapter's native tier shapes.
