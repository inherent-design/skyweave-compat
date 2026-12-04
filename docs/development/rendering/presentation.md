# Menu, world text, and overlay presentation

[Rendering overview](../rendering.md) · [Fixture instructions](../testing/rendering.md)

These contracts apply only to admitted physical-client integrations. Keep each switch, dependency, resource, and lifecycle boundary independent; dedicated servers must not resolve client targets. [Verification](../verification.md) records the actual executed combinations and their limits.

## Main-menu branding

The optional physical-client `MainMenuBrandingMixin` wraps the single immutable-list build in NeoForge 21.1.265's `BrandingControl.computeBranding`. It retains the completed native/third-party contributions and inserts one localized line before their last line. Keeping the original bottom line in place avoids adding a new collision with the native copyright row. Original relative order, reverse/no-Minecraft views, rendering, spacing and fade alpha remain owned by NeoForge. Its ordinary resource reload listener invalidates both branding views; there is no per-frame metadata/file parsing or separate version configuration.

`MainMenuIdentity` reads the actual loaded Compat version and the Resource Patches `IModInfo.getModProperties()` map. `PackIdentity` accepts the versioned pack contract and falls back on absent or malformed metadata. The pack's [identity builder](https://github.com/mannie-exe/create-skyweave/blob/main/docs/development/build.md#installed-pack-identity) owns the property schema and DEV/release stamping. This adapter does not alter early loading, network brand identifiers or dedicated-server behavior.

At title initialization and resize, `MainMenuLayoutMixin` reserves two pixels above the footer by closing excess vertical gaps between existing button rows. It preserves their X positions, sizes, actions and native copyright button, and never moves a row down or across the native logo. Spacious layouts remain exact. If third-party rows cannot fit between the logo and footer, their native layout remains intact. Native count/copyright text can already exceed the width of a very narrow window; neither line is truncated or hidden here.

For NeoForge/FML updates, inspect the exact branding producer, its one build invocation, both cached views, reload invalidation and native title rendering. Check custom-property typing, ModernFix's builder contribution, title initialization/button rows and the logo/edition bounds before changing hooks. Retain minimum/disabled/server absence controls and actual menu/reload/scale captures; a parsed metadata map alone does not establish the visible result. An equivalent native branding extension may retire these hooks after the same controls pass.

## World-text shadows

`rendering.text_display_shadow_pass` and `rendering.nametag_shadow_pass` are independent, default-on physical-client policies requiring only the pinned Iris API. They do not depend on terrain, Veil, Sable or Colorwheel. Metadata selection omits their mixins entirely when unavailable, disabled or on a dedicated server.

`TextDisplayShadowMixin` cancels the concrete `TextDisplayRenderer.renderInner` overload during [`IrisApi.isRenderingShadowPass()`](https://github.com/IrisShaders/Iris/blob/1.21.1/common/src/api/java/net/irisshaders/iris/api/v0/IrisApi.java). It skips glyphs and background together without also injecting into its generic bridge. Item/block display renderers are untouched.

`NametagShadowMixin` guards the base `EntityRenderer.renderNameTag` method. Its priority is 1100, before Iris's priority-1000 nametag material setup. Cancelling after that setup would skip Iris's RETURN restoration and leak material state. The transformed-mixin test includes the exact Iris mixin and checks this ordering. Ordinary nametag rendering retains Iris's setup/restoration, and entity-body rendering is not cancelled. Custom renderers bypassing the base method remain outside coverage.

These policies affect shader shadow-map geometry, not native full-bright display lighting, glyph drop shadows, entity blob shadows or post-processing. They do not classify entities by server tags or introduce a synchronization protocol.

When updating Minecraft or Iris, review concrete/bridge descriptors, base-renderer overrides, Iris material setup/reset hooks and priorities, and the public shadow API. Recheck transformed injection count/order, normal/shadow behavior and both physical sides. Retire or revise a hook only after confirming equivalent behavior in the selected upstream version. The optional native scene is owned by `tools/fixtures/rendering`; dated results belong in [verification](../verification.md).

## World-text lighting

`rendering.text_display_lighting` and `rendering.nametag_lighting` independently route selected glyphs and backgrounds through Iris's native fallback programs. Both default on and require only the pinned Iris client. They are separate from cast-shadow exclusions. Ordinary brightness, depth, alpha, billboarding, text contents and native visibility remain with Minecraft.

Full-bright display data only overrides packed light. The selected Complementary/Euphoria entity program additionally applies directional lighting and fog and caps block-light input. Nametags retain subsequent shader processing even in their special material branch. The fallback route avoids that entity program; later exposure, grading and compositing can still affect displayed color. It does not promise exact RGB output or identical results with every shader.

The concrete text-display renderer and base `EntityRenderer.renderNameTag` receive a buffer-source adapter before emitting vertices. `WorldTextRenderType` keeps those batches distinct from ordinary font rendering, forwards native render states and Iris transparency metadata, and marks setup/draw rather than just the vertex-emission call. This matters because Iris defers and groups entity buffers. It deliberately does not subclass Iris's `OuterWrappedRenderType`, which `wrapExactlyOnce` would unwrap and thereby erase the classification.

`WorldTextScope` restores nested state through exceptions. `WorldTextShaderMixin` selects a fallback only for the current pipeline's `TEXT`, `TEXT_INTENSITY` and `TEXT_BG` lookup during that scope. Shared shader-map slots are never replaced. Signs/block-entity font programs, hand text, shadow programs, entity bodies, item/block displays and ordinary world/HUD text retain their owners. Custom nametag renderers bypassing the base method are outside coverage.

Fallbacks are created on the render thread through Iris's own factory, which registers them with `loadedShaders` and owns their destruction. Each pipeline caches at most three programs and 256 recent font-type wrappers. Destruction clears Skyweave: Compatibility Patches' references without double-closing Iris resources. Shaders off and non-Iris pipelines return the original buffer source.

Before updating Minecraft or Iris, recheck concrete/bridge descriptors, font render types, base-renderer overrides, deferred batch setup/draw and merge mode, transparency/depth state, shader keys, fallback output attachments and `loadedShaders` cleanup. Test reload, shader switches and world transitions; never infer lifecycle safety from a successful first frame. Shader updates also need native glyph/background and unaffected-geometry comparisons. Dated results and remaining limits belong in [verification](../verification.md).

## Balloon overlay

Aeronautics 1.3.3 owns hot-air effect admission through its native `enableHotAirRendering` preference. It disables that screen-space effect whenever Iris shaders are active and releases the retained overlay framebuffer on the disabled path. With shaders inactive and the preference enabled, the ordinary render path remains admitted. No Compat balloon shadow adapter or separate feature switch is needed. This policy affects the hot-air effect, not balloon physics or ship geometry.

A focused fixture executes the released renderer's unchanged decision prefix with controlled native inputs, observing its cleanup and render boundary for every stage, preference, and Iris-availability combination. It establishes native admission and the cleanup call, not actual OpenGL resource release, visual quality, or GPU cost. Those remain part of the combined shader and lifecycle qualification. See the [Aeronautics 1.3.3 release](https://modrinth.com/mod/create-aeronautics/version/demX2roU) for the native rendering policy and related upstream fixes.
