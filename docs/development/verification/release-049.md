# Release 0.49.0 qualification

This release adopts Distant Horizons stable `[3.4.0,3.5.0)` and adds the independently optional, default-on `veil.keybinding_modifiers` client repair. re:form is built against public 0.6.0, SHA-256 `72476b5f7c8fd68315c3b7c2acf5b5a0142f832efd37da96f026ed231fa203ad`; runtime admission remains stable `[0.6.0,0.7)` without private exceptions.

## Implementation and checks

The DH implementation at `94425840` carries the renderer-definition/vertex-stream changes, residual update-worker progress, SSRD projection bridge, and macOS generic-effect guard. Its disposable client controls exercised useful uploads, reload, world reopening, camera/projection agreement, and resource retirement. The same-product generic-effect opt-out reproduced the native renderer failure. Dedicated-server controls exercised nonempty decoded data with client hooks excluded. These results retain their original reduced-cohort scope.

The owner subsequently reported successfully loading an old world and regenerating its LODs in the playing pack, without observed problems. That is user-reported acceptance, not an independent full-pack matrix or performance measurement.

The Veil repair wraps the released keyboard and mouse editor-binding comparisons. Transformation and executable wrapper checks retain the original match and add NeoForge binding admission. Metadata tests cover the default, explicit opt-out, provider absence, both admitted versions, unsupported versions, and dedicated servers. The affected handler bytes are identical in Veil 4.3.2 and 4.4.0. Input admission is controlled in these tests; physical keyboard/mouse gestures and editor rendering were not newly exercised.

Local `./gradlew --offline --no-daemon --max-workers=2 check build` passes 750 Java and 56 tooling tests. All 1,283 unrelated runtime classes are byte-identical to the qualified DH development candidate; changes are limited to the feature/catalog declarations, their generated classes, the new input hook, translations, and package metadata. Initial checks caught translation ordering and an obsolete credits-link expectation; the generator output and verifier were corrected before the passing run.

## Delivery and limits

[Publishing](../../publishing.md) owns public dependency resolution, clean reproduction, exact-source three-platform checks, artifact promotion, and public-download verification. Those distribution results are separate from the local behavior checks above.

The docs rewrite preserves published history, attribution, stable configuration identities, and technical contracts. No full world-runtime completion, experimental C9 adoption, sustained performance, new shader matrix, or personal instance update is claimed. LOD regeneration is accepted for this DH update; a downgrade-compatible cache is not promised. Pack configuration, Polygon Fix removal, exports, and installation remain with the pack owner.
