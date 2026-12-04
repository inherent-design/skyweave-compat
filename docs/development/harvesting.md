# Harvesting adapters

Compat disables Cookery sickle interaction by default and provides independently selectable RightClickHarvest crop and hoe-footprint adapters. [Player configuration](../configuration/harvesting.md) owns supported families, patterns, defaults, and pack tag requirements. The [research record](../research/harvesting.md) retains the original crop inventory and external-mod audit; retired sickle repair results are not current RCH support.

## Admission and ownership

`FeatureSelection` admits exact RCH, JamLib, and Architectury contracts before resolving `RchExpandedCropsMixin`, `RchHoeFootprintsMixin`, or `RchHarvestAccess`. Optional Cookery families are recognized by their admitted loader/block identities, without loading absent Cookery classes. Missing, explicitly disabled, or unsupported providers retain their existing admission rules; no blanket plant adapter is installed.

`CookeryDisableSickleMixin` disables only the native right-click item path before harvest events, drops, wear, and cooldown. Explicit false restores upstream behavior. It does not unregister items, remove recipes, change ordinary block breaking, or add a hidden sickle/shears fallback. The retired perennial-harvest key has no alias. Recipe removal and RCH configuration remain pack-owned.

## Crop dispatch and native effects

`ExpandedHarvests` resolves four explicit families: native picking, annual rice, attached fruit, and root-preserving columns. Unknown block families return to native RCH. `NativeHarvests` declares exact maturity, tool admission, and picking callbacks. Sweet/glow berries and Cookery tea/tomato/chilli use those native callbacks for yield and regrowth. A scoped `dropStacks` wrapper suppresses generic drops only for the exact pending picking transaction; RCH’s completion helper still owns rewards, wear, statistics, and after-harvest notification.

Rice normalizes any of its three segments to a ripe root, snapshots all segments, reserves the annual seed once, and resets the root through its native neighbor logic. Fruit clicks and correctly facing attached-stem clicks resolve one melon/pumpkin; the stem remains. Unattached/generated fruit is not admitted by that route. Columns resolve the growing base, snapshot retained/cut states, and cut upper growth once. Column discovery is bounded to 256 entries; matching plant-on-top placement remains available instead of becoming a harvest. Tavern grapes stay shear-only.

The mixin dispatch occurs after RCH’s spectator, hand, Sneak, blacklist, hunger, XP, hoe, and radius gates. Primary native break/place events run once. Before drops or writes, `refuseRemainder` requires loaded chunks, permission, relevant protection events, and exact captured block states for every affected part, including retained roots/stems. It rechecks states after callbacks. There is no arbitrary neighbor block-use dispatch or chunk loading. This is the actual supported event path, not proof of every protection plugin or automation actor.

## Shared footprint and batch lifetime

`HarvestFootprints` owns one bounded offset policy used by ordinary RCH crops and expanded families. `RchHoeFootprintsMixin` suppresses only the original hard-coded area loop and calls the native primary action first. Neighbor expansion requires primary success, enabled radius policy, an admitted target, the same held tool, and applicable blacklist permission. `harvestInRadius=false` remains single-target.

A root `onBlockUse` call owns a thread-local batch; nested calls reuse it, and `finally` retires the root batch. Canonical target positions deduplicate columns, rice roots, and stem/fruit aliases. Tool replacement or breakage stops expansion. Each target retains its own permission/state checks and native completion; an earlier successful target is not rolled back when a later neighbor refuses. Unassigned modded hoes keep native tier-tag behavior. Exact patterns and maximum target counts belong to the [configuration reference](../configuration/harvesting.md#hoe-harvest-patterns).

## Maintain and verify

When changing a provider, inspect `onBlockUse`, `completeHarvest`, event ordering, native drop/replant helpers, callbacks, maturity domains, and both blacklist tags. Preserve waterlogging, facing, root/segment identity, seed reservation, and item components. A generic age property or successful codec roundtrip is insufficient to admit another family.

Use the existing [Cookery/RCH fixtures](testing/cookery.md#cookery-inventory-contract) for actual methods, callbacks, loot, permission refusal, state conflicts, tool breakage, radius/feature opt-outs, and provider absence. The [verification record](verification.md) owns executed inputs and limits. Native FakePlayer controls do not establish physical mouse routing, every modded crop, arbitrary protection plugins, or a complete playing-cohort audit.
