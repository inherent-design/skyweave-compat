# Equipment and movement

[Configuration overview](../configuration.md)

## Parachutist equipment

Compat adapts Parachutist 1.1.0 to use Curios Body wingsuits and removable canopy assemblies. Its equipment, responsive-deployment, and supported backpack switches default on; explicit `false` remains authoritative. Restart the client and server after changing them.

| Switch                              | Effect                                                                                                                                      |
| ----------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------- |
| `parachutist.equipment`             | Use Body for wingsuits, Back for backpacks, and Chest for armor. Canopy Assemblies are crafting inputs, not standalone equipped parachutes. |
| `parachutist.responsive_deployment` | Allow airborne deployment while rising or falling and retain a short takeoff request. Requires the equipment policy.                        |
| `parachutist.backpack_canopy`       | Add a removable Traveler's Backpack canopy upgrade. Requires the equipment policy, Curios 9.6.1, and Traveler's Backpack 10.1.42.           |
| `parachutist.red_bull_removal`      | Refuse Red Bull drinking and hide its creative entries. Recipe/discovery removal is separate pack data; saved stacks remain intact.         |

### Install the matching policy

Equipment hooks require Curios 9.6.1+1.21.1. Without it, native behavior remains and the missing provider is reported. Accessories is optional; its bridge maps Curios Body to its native `cape` slot without changing the separate `back` slot, capacities, or armor rules.

The full pack policy supplies conditional packs in Skyweave: Resource Patches. Main's loader prefers those qualified JAR directories; older published consumers use the matching compatibility files under `config/skyweave/data-packs/`:

- `parachutist-equipment.zip`: assembly acquisition and equipment-slot data.
- `parachutist-red-bull-removal.zip`: recipe/discovery removal.

Each bundle needs its exact admitted identity and enabled switch. A present but mismatched JAR bundle is logged and refused rather than replaced with an older external file. When the embedded directory is absent, the exact legacy ZIP remains supported. Runtime equipment restrictions still apply if the matching data is unavailable. Install matching pack files rather than an unconditional duplicate removal pack. The authored assembly recipe uses wool, chain, leather, and a Simulated rope coupling, so it requires Simulated. Backpack combine/recovery recipes are selected independently with that integration.

### Craft and equip a canopy

A Canopy Assembly and wingsuit use the native rig recipe. Crafting the rig alone returns the exact canopy and suit, preserving names, fabric, and wear. Dyeing the rig changes the suit fabric, not its stored canopy. Standalone Chest/Back canopy admission and direct Use attachment are refused.

An assembly plus a blank backpack upgrade creates a module occupying one existing upgrade slot. Removing and crafting that module returns the original blank with the exact assembly as a remainder. The module keeps passive saved-data identity when its integration is disabled; active recipes, upgrade behavior, and source lookup do not run until the integration is restored. This does not make removing an upstream item provider from a save safe.

Deployment chooses an attached rig before a worn backpack module and keeps that source until retraction. Losing it cannot automatically select another canopy. Backpack deployment requires the matching client source channel.

### Deploy and retract

Use Parachutist's deployment key, normally **H**, or its rebound key. The adapter retains native roll controls and removes only the provider's Sneak + Use deployment handler. It does not overwrite personal keybindings.

With responsive deployment enabled, a canopy can open while rising, at the apex, or falling. A valid-source ground press can wait at most three server ticks for takeoff; it does not open on the ground, queue a later close, or extend its window through repeated taps. The request belongs to the original player, level, and source. Expiry, source/environment changes, reset, death, logout, or world change retire it.

Five ticks still separate successful open/close transitions. Failed attempts do not spend or refresh that debounce. Ground, water, lava, passenger, flight, climb, and admitted rope restrictions remain in force. The adapter changes eligibility, not stored fall distance or canopy physics. Explicit false restores the original descending-only toggle and failed-attempt debounce.

Instant deployment uses the provider's `deploymentTicks=0`; it is pack tuning. Dedicated servers need `allow-flight=true` for sustained native descent or vanilla may disconnect the player. Wing wear, exhaustion, movement, and fall handling remain upstream behavior. Compat adds no wingsuit landing immunity.

### Use items and hooks in flight

The equipment policy refuses ordinary block, item, and entity Use during effective wingsuit flight on both sides. A deployed canopy permits ordinary Use. With the separately enabled shared-grappling adapter, an owned live hook press can proceed as a hook-only action: permission events still run, cancellation or denial wins, and ordinary interaction effects are skipped. Equipping a hook alone grants no exception.

Supported Simulated rope handling validates the actor, connection, rope, endpoints, and request lifetime. Its exact provider combination and remaining canopy/backpack limits are in the [developer contract](../developers/parachutist.md). Earlier wing-only rope controls are not proof of every canopy combination.

### Appearance and recipe viewers

The optional pack-owned `canopy-assembly-icons.zip` supplies square assembly icons while keeping native fabric colors. Its identity is checked separately from server policy. Missing or mismatched icons leave gameplay unchanged and are logged. Deployed canopy textures remain native. Redundant provider pouch meshes are suppressed without hiding the deployed canopy, lines, or harness; fitting and tracking retain their own qualification limits.

`parachutist.recipe_viewer` uses EMI 1.1.24 when the backpack integration is admitted. All 17 assembly variants can find combine recipes, and recovery examples preserve assembly remainders under the same two recipe IDs. Display stacks are representative; actual crafting retains original components. Recipe-tree planning from those representative outputs is disabled. Explicit false restores generic viewer presentation without disabling crafting or changing saved modules.

`parachutist.create_basin_crafting` preserves actual assembly and blank-upgrade components during Create basin crafting. It defaults on with the backpack adapter and Create 6.0.10, applies on both sides, and requires a restart after changes.

## Parachute and hook movement

`grapplemod.canopy_handoff` defaults on for the supported Skybound/Parachutist pair. Enable it on the server and participating clients for both parts of the adaptation, then restart those instances. Each instance reads its own startup setting.

The server keeps hook position updates while preventing hook packets from replacing an active canopy’s velocity and native fall tracking. On the client, the canopy can also take over post-detach air movement through Skybound’s existing opt-out. Its native rocket and first-tick guards remain in effect. Attached hook controls stay native.

This does not grant fall immunity or remove inflation. Native Parachutist still owns deployment, source validity, closure, and fall protection. Turning it off restores Skybound’s original packet writes and post-detach movement.

## Shared hook interactions

`grapplemod.shared_use` is experimental and defaults off on both sides. Enable it on the server and participating clients to share Use with native interactions. A consumed or cancelled block/item/entity action does not also launch a hook; independent hook bindings and native release remain available.

This adapter permits deliberate gliding and grappling but does not repair automatic deployment or durability under every movement owner. Reconnect, death, dimension changes, and full-pack behavior retain the [Longshot design and qualification boundaries](../developers/longshot.md). No retired Reliable Gliders hooks are installed.

## Retired glider settings

Remove `reliable_gliders.moves_rendering`, `reliable_gliders.punchy_rendering`, `parachutist.wingsuit_only`, and `parachutist.safe_landing` from copied older feature files, even when set false. These keys are retired, not aliases; unknown keys are rejected. Preserve unrelated settings and opt-outs.

Changing switches does not convert saved equipment. An old `reliable_gliders:*` stack remains dependent on its item registry even in ordinary inventory. Keep a matched original save/provider cohort and follow the [existing-save upgrade boundary](../developers/parachutist.md#existing-save-upgrade-boundary). Unresolved items, occupied retired slots, unknown storage, or incomplete inventory review block that migration; do not use the only save copy as an implicit conversion.

## Equipment previews

`accessories.sodium_preview` bridges the supported Accessories/Sodium beta pair so the native preview can collect rendered item positions. It does not change equipped items, slot rules, or Curios integration. Stable Sodium 0.8.13 uses Accessories’ original interface. Disable the switch to restore upstream behavior; restart Minecraft after changing it.

## Free anvil repairs

`easyanvils.zero_cost_repairs` lets Easy Anvils retain an otherwise-valid durability repair when its configured XP fee is zero. Configure fees and repair amounts in Easy Anvils; this switch does not set them. Materials and donor items are still consumed, and transferring enchantments still requires the native XP payment. Invalid combinations and repairs that improve no durability remain rejected. Install on both sides for consistent previews and server-authoritative results; restart after changing the switch.
