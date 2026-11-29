# Skyweave: Compatibility Patches 0.46.0

Requires Minecraft 1.21.1, Java 21, NeoForge 21.1.265 or later in the stable 21.1 series, and [re:form 0.4.0](https://github.com/mannie-exe/reform/releases/tag/v0.4.0). Use the same Compat version on participating clients and servers. Public Styled 0.2.0 remains compatible; no development UI library is required.

## Flight equipment and controls

- Add experimental, opt-in support for Parachutist 1.1.0, Curios 9.6.0+1.21.1, and separately Traveler's Backpack 10.1.41. Wingsuits and attached-canopy rigs use Body; backpacks keep Back, and armor keeps Chest. Accessories behavior and slot capacities remain native.
- Treat parachute items as dyeable crafting-only Canopy Assemblies. Combine an assembly with a wingsuit using the native reversible rig recipe, or with a blank backpack upgrade for a removable canopy module. Preserve independent fabric colors, names, wear, and stored components.
- Keep dedicated H/rebound canopy deployment and ordinary canopy Use. Remove Sneak + Use deployment. Wing-flight ordinary Use remains disabled, with deliberate hook interactions and canopy transitions handled separately. Native deployment timing remains a server configuration; matching pack files select zero delay.
- Bind each deployment to one source: prefer a rig, then an eligible worn backpack module. Losing that source retracts it without automatically switching equipment. Native movement, canopy rendering, and durability remain authoritative. No custom safe landing or fall immunity is added.
- Keep redundant canopy pouches out of the adapted equipment presentation while retaining the deployed canopy. Optional pack-owned square assembly icons preserve native dye/pattern colors.
- Independently disable Red Bull drinking and discovery when selected. All three content policies default off; restore matching policy files or explicitly opt out.

## Compatibility repairs

- Retain the qualified climbing, rope, instrument, numerical rotation, equipment lifetime, and first/third-person handoffs for the supported provider cohort. Keep client-only presentation out of dedicated-server paths.
- Add independent experimental DH 3.3.3 failed-initialization cleanup and shared Skybound hook Use adaptations, both off by default. Failed initialization cleanup does not repair SQLite paths or database access. No Windows long-path adaptation is included.
- Add an independent default-off Flashback 0.39.10/DH 3.3.3 replacement-level lifecycle bridge. Its focused source checks do not establish general replay, shader, or LOD rendering acceptance.
- Remove the Reliable Gliders-specific Moves/Punchy rendering switches and provider hooks. Generic Curios break handling, lantern repairs, shared input infrastructure, and prior terrain/rendering adaptations remain independent. Unfinished replay/shader work is excluded.

## Installation and existing saves

- The equipment, backpack, and drink switches are explicit opt-ins: `parachutist.equipment`, `parachutist.backpack_canopy`, and `parachutist.red_bull_removal`. Use matching pack-owned data/icons and restart both sides. Preserve explicit opt-outs and personal key rebindings. Pack seed changes do not update existing world server settings automatically.
- Remove retired `reliable_gliders.moves_rendering`, `reliable_gliders.punchy_rendering`, `parachutist.wingsuit_only`, and `parachutist.safe_landing` keys from copied feature files. Unknown keys are refused; unrelated values must be preserved.
- **This release does not convert existing Reliable Gliders saves.** Retain the original save and provider cohort. Old registry items, occupied retired slots, unknown nested/offline/grave/mod-owned storage, or incomplete recovery block provider removal. Moving a glider into inventory does not make removal safe. No whole-save conversion or rollback after new writes is qualified.
- No personal instance, server, saved-world, or resource-pack migration is performed by publishing this release. See [equipment configuration](docs/configuration.md#parachutist-equipment) and the [existing-save boundary](docs/development/parachutist.md#existing-save-upgrade-boundary).

## Qualification and limits

- The E0 shipping implementation carries the completed component controls: equipment/source custody and persistence, native input and Use, deliberate hooks, rope transitions, instruments, tracked presentation, optional-provider refusal, and server recipe/quest kernels. Exact native cohorts and exclusions remain in the development record.
- Qualification is scoped to the selected provider versions and tested configurations. It does not establish arbitrary shader/GPU behavior, automatic saved-item conversion, new quest reward claims, general performance, or the deferred world-runtime/Longshot program. Existing observer failures and incomplete historical runs remain separate from accepted component evidence.
