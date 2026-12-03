# Rendering fixtures

[Testing overview](../testing.md)

<a id="bow-and-optional-snow-consumers"></a>

## Headless cape ownership

`capeOwnershipOriginalProbe` and `capeOwnershipRepairedProbe` run the pinned Moves attachment and Touch’n Motion cache through the actual Mixin transformer. The external frame clock and render linkage are controlled; the original cache, entry construction, expiry, and attachment execute. The controls distinguish duplicate versus single carry, preserve restored-body fallback, and expire the original cache. The production CapeLayer wrapper is transformed but not rendered. These headless checks do not qualify EMF frame progression, GPU output, shaders, bends, resource reload, or connected gameplay.

## Bow handoff

[Optional snow consumers](world-generation.md#snow-consumers) use the separate generation fixture.

`ClientBowHandoffProbe` is an opt-in client fixture selected with `-Dskyweave_compat.probe.bowHandoff=true` and an owned `c1-bow-fixture.json` marker. Run the packaged mod and separate client probe against the actual production NeoForge classpath, the exact Punchy!/Modefite providers, and the effective Refined Tools resource pack. The fixture uses native item use and release, observes the real Punchy draw stack and original range-property return, and counts server-side arrows and bow damage. Compare enabled and disabled startup choices. Explicit model queries outside the real hand draw must remain native; query-only success does not establish renderer handoff. Check both physical arms, offhand use, early release, resource reload, native Punchy exclusions, and missing providers. Preserve the projectile-arrow resource repair when using the full authored pack.

## Foliage and Veil

`tools/rendering_probe.py --scene foliage` uses an owned full-pack Prism stage and the prepared Visual Patches archive from `--pack`. It builds a small flat creative/Peaceful plant scene, observes actual GPU foliage draw calls and invokes Veil's native shader compiler. The repaired resource must win, install a new linked program and repeat that result after a real resource reload, with zero sampled GL errors. The marker, exact packaged artifacts, source hash, program IDs and per-pass draw counts remain in the run report. The probe and its Mixin never enter the product artifact.

Add `--foliage-control` for the matched negative: only the foliage shader override is removed from the owned Visual Patches copy. All other resources remain selected. The original mod resource must win and retain its fallback program after the reproduced compile refusal. A new upstream parser can legitimately reverse this expected negative; inspect it and retire the workaround rather than weakening the control. Use the normal Java, Compat artifact, owned-stage and Connector-clean arguments; native clients remain bounded by `--timeout`. The runner accepts no personal instance as a fixture source. Source/attribution, guarded generation and removal policy belong to the [modpack's effect-maintenance guide](https://github.com/mannie-exe/create-skyweave/blob/main/docs/developers/patches.md#client-effect-defaults).

## Packaged rendering scenes

Build `clientProbeJar preparePackagedClient` and run the client fixture with a new output directory:

```sh
python3 tools/rendering_probe.py --scene startup --pack /path/to/create-skyweave --root /new/disposable/rendering-startup --java /path/to/java21 --compat /path/to/compat.jar --reform /path/to/reform.jar
```

The startup scene reaches the title in a minimum installation and records optional-feature selection. Full rendering scenes use `--source-prism /owned/stage`. Prepare the stage from the native Prism reference export, materialize it through empack, then place an `owned-rendering-stage.json` marker at the stage root. The marker can be an empty JSON object, or declare the bounded `expectedClientMods` list for the resource scene. The fixture copies the stage’s mods, configuration, packs, shader inputs, and options. It replaces Compat in the disposable copy and adds only the packaged probe. Use a separately owned stage for this procedure.

`--scene poses` observes Touch’n Motion, skin and equipment layers, Carry On, and Create interactions under the stage’s selected shaders. `--scene hand-effects --shader complementary|bsl` observes the Iris hand adapter. Select `--heap 8G` for larger scenes when needed and bound the run with `--timeout`.

`--scene visual-options` uses an owned full-pack stage to check the pack's native RespackOpts definitions and actual resource reloads, converted workstation inventories, a real crafting result, decorative chains, regular/soul lantern joins and optional Fresh mob packs. `--shader complementary` also requires freshly runner-owned Shader Assembly outputs; copying a foreign output ZIP must remain refused. `--visual-menu-only` checks the native configuration pages from the title without creating a world. Screenshots must be unobstructed; the fixture dismisses Punchy Moves' guide through its own API. LibJF Tiny draws category rows outside `Screen.children()`, so the bounded menu control uses the observed coordinates for the pinned backend and fixture scale. These controls do not establish every mob animation, arbitrary machine rendering or performance under dense construction.

`--visual-torch-ui` instead uses the actual category/enum clicks and native Done callbacks, checks persisted held/placed choices after a forced resource reload, then restores and compares the original block/item hashes. It is a separate world scene from `--visual-menu-only`. Wait for category list layout before input; an immediate click after `setScreen` is not a meaningful user control. Keep menu confirmation, saved preferences, selected resource bytes and visible model comparisons as separate observations. The full-pack source must already be installed in its marked disposable stage; extracting a reference export alone does not materialize its options or dependencies.

Connector's development bootstrap needs `--connector-clean /path/to/rename_HASH_output.jar`: the clean Minecraft 1.21.1 NeoForm rename output before loader patching. The adjacent NeoForm provenance file and Minecraft identity are validated, and both digests are recorded. This supplies Connector's existing `connector.clean.path` development input; it is not a production launcher modification. Verify the published distribution through Prism separately.


## Native furniture review

`skyweave_compat.probe.furnitureReview=true` selects the original Cookery/Tavern action review. Use a fresh owned game directory with `animation-review.json` containing `owner:"skyweave-animation-review"`, `scene:"furniture"`, and a unique `runId`. Its `animation-review-lease.json` must carry that same `runId` and a future `expiresEpochMillis`, derived from the actual current desktop grant. Keep the 20-second automation fence continuously renewed while ownership is confirmed; revoke it on pause or lost access. A gap between polling batches is an automation failure, not a provider failure. Use packaged product/probe JARs and the exact admitted playing/research inputs; the current source boundary is Cookery 1.7.0, Tavern 1.2.0, Moves 1.0.9b, and the pinned FWA/Amendments/Supplementaries/Moonlight research tuple in the pack's animation contract. Native FWA and the four experimental animation switches must be off. The runtime profile checks disabled Dynamic FPS and shader-off operation.

The fixture drives 19 original uses across table display storage, chair seating/upholstery, chopping and subsequent collection, stockpot lids, bottle cabinets, and genuine 3×3×3 brewing-barrel placement/lids. It observes the server's winning chopping recipe, counters, inventory/drop output, container state, native block data, and four sparse frames per use. The thin chopping board uses its native outline bounds for camera aiming; `hitResult` is never replaced. Creative item/actor setup and the chair's fixture-reset dismount are explicit. These controls do not qualify paid custody or wear, manual dismount input, offhand/refused cases, continuous motion, physical hand fitting, stockpot processing, barrel transfer, shaders, remote players, replay, or cost. Require both `completed:true` and normal wrapper/JVM termination, then release desktop access before retaining results. Preserve earlier observer failures and required worlds/evidence under their actual ownership policy.


## Native held-item review

`skyweave_compat.probe.heldReview=true` selects the separate stationary lantern/torch comparison. Use the same owned marker/20-second lease protocol with `scene:"held-items"`, plus boolean `expectedHolding` and `expectedGrip` fields. Stage Amendments 2.3.1, Moonlight 3.8.3, Moves 1.0.9b, and Punchy 3.2b; the passive holding witnesses require those exact advertised versions. Configure the three Amendments holding flags before startup, retaining all other preferences, and use the independent Compat lantern-grip switch for its control. The fixture checks native options, actual interface extension discovery, managed resource winners, disabled Dynamic FPS, shader-off state, and the four unrelated experimental adapters remaining inactive.

The twelve cases hold vanilla lantern, soul lantern, and torch in logical main/offhand, each in first-person and front third-person views, with physical main arm Right. Two sparse images accompany each case. Read-only witnesses distinguish Amendments' extension and block-model returns, Moves' held-item apply return, and `ItemRenderer.render` returns by display context. These counts are Java callback boundaries, not GPU draw or pixel counts; custom first-person torches can use another route, and GUI/hotbar draws remain separately named. An extension being attached does not prove it rendered. Creative actor/item setup, stationary views, hidden chat, and cleared toasts are review controls, not gameplay, exact grip-fitting, continuous-motion, lifecycle, shader, remote, replay, notification, or cost acceptance. Keep source-led preference review separate from qualifying any selected integration.
