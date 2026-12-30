# Developer documentation

Start from the repository root with Java 21 and the checked-in Gradle wrapper:

```sh
./gradlew --no-daemon check build
```

The runtime and sources JARs are written to `build/libs`. `build.gradle` and `gradle.properties` own the exact engineering inputs; runtime admission and a pack's installed selections are separate contracts. Development dependencies and probe JARs are not bundled with the mod.

## Start a change

1. Read [contributing](contributing.md), then find the affected contract below.
2. Inspect its implementation, accepted domains, configuration, provider requirements, and existing checks.
3. Make the change through the existing owner, run the required build and [affected checks](testing.md), and review the combined diff.
4. Record the tested inputs, outcomes, and limitations in the appropriate [verification record](verification.md). A check result supports the behavior it exercised.

Use the [integration API guide](integration-api.md) to locate bindings and extension points. `FeatureSettings` reads startup choices, `FeatureSelection` decides provider/side eligibility, `OptionalMixinPlugin` selects hooks, and `SkyweaveCompat` registers callbacks. Keep activation and persistence decisions out of navigation or display code.

<a id="find-the-contract"></a>

<a id="implementation-boundaries"></a>

## Settings and supported dependencies

- [Configuration bindings](configuration.md): definitions, drafts, storage, callbacks, commands, and running policy.
- [Interface writing](interface.md): actions, facts, feedback, controls, and responsive composition.
- [Dependency contracts](dependencies.md) and [runtime admission policy](runtime-admission-policy.md): exact build inputs, accepted runtime versions, optional fallback, and refusal.
- [Adapter maintenance](adapters.md): updating a provider, checking overlapping fixes, and qualifying retirement.
- [Performance and session lifetime](performance.md): stopped-server references, climate reuse, generated resources, and measured acceptance.
- [Input ownership](input.md): shortcuts, text focus, modifiers, and release behavior.

## Gameplay and interactions

- [Construction](construction.md): material units, transaction custody, connected surfaces, and furniture restrictions.
- [Harvesting](harvesting.md) and [fishing](fishing.md): crop dispatch, eligible catches, measurements, records, and item custody.
- [Equipment](parachutist.md), [recovery](recovery.md), and [animation](animation.md): wingsuits, canopies, graves, and presentation handoffs.
- [Questlog](questlog.md), [encounters](encounters.md), and [audio](audio.md): journal feedback, spawn rules, and playback.
- [Linear Bearing](linear-bearing.md), [Transmission & Linkage](transmission-linkage.md), [redstone](redstone.md), and [bridge lanterns](macaw.md): machinery and interaction contracts.

Linear Bearing scenes use `python3 tools/generate_ponder.py`; Gradle checks generated resources. Follow the owning guide before changing scenes, since compilation, playback, and visible interaction cues establish different facts.

## Worlds, maps, and rendering

Start with the [Skylands provider boundary](integration-api.md#skylands-provider-boundary) for the regional generator. Use the Sky Archipelago sections only with the previous provider.

- [Prison content](prison.md): the spatial-only content module, saved-world boundary, pack data, personal node authority, and guarded travel.

- [Island generation](terrain.md) and [terrain variation](terrain-variation.md): geometry, structures, materials, climate, water, and saved identity.
- [Wayfinder](wayfinder.md) and [delivery generation](delivery.md): discovery, authority, endpoint custody, and retirement.
- [Distant Horizons](lod.md), [chunk unloading](chunk-unloading.md), and [lighting](lighting.md): cache identity, callbacks, resource lifetime, and moving lights.
- [Rendering](rendering.md): glass, models, shaders, and item/render handoffs.
- [BlueMap](bluemap.md), [Hoofprint](hoofprint.md), and [Replay recording](replay-recording.md): maps, recording operations, and retained-output recovery.

Generation queries must not load neighboring chunks or depend on visitation order. Keep mathematical geometry independent of game APIs and preserve the active owner when work crosses a world, connection, or callback boundary.

## Read evidence and proposals

[Testing](testing.md) describes how to run a check; [verification](verification.md) records what actually ran, on which inputs, and with which limits. Neither is an installation guide. Keep source inspection, automated checks, native behavior, visual review, persistence, and measured cost distinct.

[Longshot](longshot.md) is a design proposal, not an installed API. [Harvesting research](research/harvesting.md) and [rendering research](research/rendering.md) retain attributed investigations. A repeated historical subject is not a second current implementation contract.

## Prepare delivery

[Publishing](publishing.md) owns exact-source artifact promotion and release recovery. [Project description](project-description.md) owns public summaries; [credits](../../CREDITS.md) and [NOTICE](../../NOTICE) own attribution and incorporated license terms. Review those boundaries before copying source or assets.

A commit, a successful hosted build, a public release, a pack update, and an installed game are separate steps. Perform only the delivery actions selected by the user.
