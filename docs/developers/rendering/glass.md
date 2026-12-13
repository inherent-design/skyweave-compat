# Glass visibility and backfaces

[Rendering overview](../rendering.md) · [Fixture instructions](../testing/rendering.md)

These contracts apply only to admitted physical-client integrations. Keep each switch, dependency, resource, and lifecycle boundary independent; dedicated servers must not resolve client targets. [Verification](../verification.md) records the actual executed combinations and their limits.

## Glass backfaces

The default-on glass adaptations retain native CT, visibility and render layers while adding inward-facing artwork. Window-material and glass-axis switches still decide whether an interface is visible; backface adapters decide how an admitted surface renders from behind. `create.glass_backfaces` and `fusion.glass_backfaces` retain their existing owners. `create.copycat_backfaces` qualifies Create 6.0.10 panel/step assembly independently of Fusion and Copycats+. `copycats.glass_backfaces` qualifies Copycats+ `3.0.11+mc.1.21.1-neoforge` with Create 6.0.10. All are client-only startup switches; explicit false prevents their optional target hooks from loading.

### Source, assembly and finalization

`linear_bearing.copycat_materials` independently selects the slippery Copycat's native material render layers. LinearBearing 1.3.5 inherits its placeholder's solid-only layer list, so its glass material can remain stored correctly while the native renderer draws the placeholder. The client adapter delegates layer selection to the delivered material model; empty material data and the default item retain the native path. It changes neither material storage nor friction, and it does not require the glass backface switches. Stable LinearBearing `[1.3.5,1.4.0)` and Create `[6.0.10,6.1.0)` are admitted on Minecraft 1.21.1; opt-out, absence, unsupported versions, and dedicated servers leave this optional hook inactive.

Static models use `PlainGlassModels`; Create CT and Fusion use small final-output adapters. Create's CT tile selection and Fusion's block processors run before reversal. Fusion installs its vanilla pane-edge modifier after NeoForge's baking event, so pane wrappers are installed after `applyModelModifiers`, preserving native hidden horizontal edges. Create's Tiled Glass remains on the plain-model path. Inventory models are unchanged.

Copycat material sampling enters `GeometryScope.source()`, suppressing only Compat's additions. Native CT, material mapping, crop/rotation, part occlusion and always-render handling remain active. Create receives backfaces after its final five-argument `getQuads`. Copycats+ tags the actual mapped material and part at its crop seam and finalizes its protected assembled output after native occlusion, before its public cull-group conversion. Supported Simulated models inherit that qualified provider; this does not qualify every specialized block or moving renderer.

Copycats+ RenderSession normally caches by state, RandomSource identity, ModelData identity and layer. A source read calls its native renderer without reading or replacing that finalized cache. The exception-safe, nested source scope therefore separates source and final output even for identical native cache keys. There is no persistent Compat mesh/world cache. Existing two-sided artwork is preserved; deduplication compares owner/material/part/layer, sprite and packed attributes rather than positions alone or a marker surviving foreign geometry clones.

### Contact snapshots and geometry

`GlassSurfaceContacts` reads six immediate neighbors from the supplied mesh view, including its native block-entity ModelData. Qualified Copycat providers expose original assembled faces; explicitly admitted static wrappers and native simple/weighted/multipart models supply static contacts. Empty dynamic material data and unknown dynamic providers retain a bounded fallback. The reviewed Sodium 0.8.14 NeoForge LevelSlice mixin already supplies its copied platform ModelData through this interface; no global ClientLevel lookup or additional Sodium bridge is used. Captures retain immutable geometry and material/part identities, never views, entities or levels, and never request chunks.

Contacts use the origin block's local coordinates and include internal part planes. `SurfaceRegions` partitions rectangular surfaces; `PlanarSurface` clips the finite convex triangles/quads needed by supported slopes and partial forms. Bounding rectangles do not fill diagonal holes. Original faces, source cull groups, UVs, tint, shade, AO, color, packed light and normals remain intact. Only newly added reverse overlap moves 1/256 block into its final owning solid, limited to a quarter of a known thinner parallel span. Exposed reverse areas keep their position. This is render geometry, not collision or physics authority; native translucent blending/sorting remains authoritative.

Budgets admit at most 1,024 source faces per assembled output/neighbor layer, 2,048 contacts and 4,096 finalized faces. Polygon partitioning admits at most 512 contacts and 256 pieces; rectangle partitioning retains its bounded grid. Nonplanar, excessively subdivided or unsupported inputs retain original or unsplit backface behavior with once-per-reason resource-generation debug diagnostics. Those fallbacks do not establish repaired contact separation. Arbitrary intersecting meshes, fluids, BER-only models, DH geometry and unqualified moving Sable/contraption paths are outside this contract.

### Resource profiles

`assets/<namespace>/transparency/*.json` supplies data-only schema-1 profiles. Native resource priority replaces the same ID; a second profile selecting the same state/provider creates a conflict and retains original rendering for that decision, rather than silently unioning rules. Explicit exclusions and `enabled=false` are supported. Providers are the fixed implemented IDs `plain`, `create_ct`, `fusion` and `material`; resources cannot name executable classes or add another adapter. A material rule also respects the owning family's explicit startup false selection, even when that family renderer is absent.

```json
{
  "schema": 1,
  "enabled": true,
  "feature": "fusion.glass_backfaces",
  "providers": ["material"],
  "targets": [{ "block": "minecraft:blue_stained_glass" }],
  "exclusions": []
}
```

Targets select an explicit block or one implemented family, optionally restricted by exact native state properties; exclusions use the same form. Unknown properties/values, duplicate JSON keys, excessive nesting, unrecognized fields/providers and malformed types reject that profile. Absent optional block IDs select nothing. Limits are 128 profiles, 64 KiB per file, 128 selectors, 16 properties per selector, 32,768 states per profile and 131,072 compiled decisions. Meshing reads compiled immutable state decisions; it does not parse JSON or scan profiles per quad.

Profiles are prepared at native model-reload entry, before wrappers bind their immutable generation. Model publication temporarily closes contact admission, then publishes that generation at native apply return. Contact data is admitted only when the model/profile/contact generations agree with the published generation. Reload recreates wrappers without nesting them or retaining old sprites. Startup adapter changes require restart; profile/resource changes use native reload.

Builtin profiles cover vanilla full glass/panes/tinted glass, Create CT/windows/Tiled Glass, Rechiseled pillars, Macaw mosaic blocks/panes, caramel bricks, bubble gum, ornate grate and industrial grating. Create's general family excludes its Tiled family to retain one provider owner. Macaw's ordinary/barred/Gothic artwork is already two-sided; one-way glass and scaffolding remain excluded. The pack's Resource Patches supplies an exact registered-ID replacement for the Macaw mosaic profile. Changed topology, CT declarations, modifier order or layers require new qualification; a texture-only replacement can retain the contract. Static authoring belongs to the pack, shader edits to shader-lab, and runtime geometry to Compat.

### Updating providers

For Create/Catnip, recheck five-argument output/gather descriptors, crop/clone and always-render behavior, material data, CT selection, source cull groups and native panel/step/bar specializations. For Copycats+/Simulated/Connected, recheck mapped ModelEntry/property identity, completed MATERIAL-to-MATERIALS gathering, final assembly/cull/conversion order, RenderSession keys and its thread-local lifecycle; independently review acquisition/visibility and physics policy. Do not reverse specialized bar extrusion merely because a facade is present.

For Fusion, preserve the later pane modifier boundary, processor dispatch and model-publication order. For Sodium, verify actual mesh-view data snapshots, BLOCK vertex format/compact position precision, batching, native visibility and worker rebuilds. For Iris/shaders, qualify native material classification, CT, pane seams and sorting separately; these adapters do not rewrite shader materials. Decorative updates need actual registry/state/model and intentional two-sided/one-way checks. Update exact pins, gates, metadata, package checks and native evidence together; retire hooks only after a released upstream implementation passes equivalent controls. [Verification](../verification.md) records actual supported paths and their limits.

## Window faces

`create.window_culling` selects `CreateWindowCullingMixin` for Create's `ConnectedGlassBlock` and `WindowBlock`. Native `skipRendering` decisions remain unchanged for matching blocks. A different window material no longer suppresses the boundary face through these overrides. Minecraft still performs ordinary shape occlusion, including opaque neighbors; native models keep their `cullface` declarations.

Create's `CTModel.createCTData` normally skips hidden directions. Exposing the boundary through the native visibility decision also lets Create calculate its existing CT context. Removing model culling declarations alone cannot ensure that context exists. The adapter does not replace CT textures, force calculations for every hidden face, change render layers or process other namespaces' models.

Fusion and Rechiseled use independent rendering paths. Rechiseled's connecting models use Fusion predicates, including state/axis conditions, rather than Create's CT model. Different-material boundaries already work in the tested variants.

`rechiseled.glass_culling` independently selects `RechiseledGlassCullingMixin`. The vertical `RechiseledGlassPillarBlock` path hides matching shapes even when the neighbor has another axis; the horizontal path already preserves that boundary. The adapter retains a face when the same block has a different axis, making the two directions consistent. Matching-axis decisions and native slab/stair shape handling remain unchanged. It uses Minecraft's AXIS property, which is the property used by the pinned Rechiseled implementation.

This second correction requires Rechiseled, without linking Create or Fusion APIs. Rechiseled's own required dependencies still apply. No Fusion model or texture processor is replaced. Its pane-culling option addresses pane geometry, not these full-window boundaries. When updating Rechiseled, inspect both axis paths and property identity. Retire this hook when upstream respects differently oriented glass on both sides while retaining its native shape rules.

When updating Create, inspect both block overrides and `CTModel` against the released artifact. Retire this adapter when upstream preserves visible mixed boundaries and their CT context. Recheck horizontal/vertical matching windows, mixed corners, opaque neighbors, native axis variants, shader rendering and resource reload. Do not replace a material-specific rule with a blanket policy for all transparent blocks.

Upstream context: [Create 6.0.10 CT model](https://github.com/Creators-of-Create/Create/blob/mc1.21.1-6.0.10/src/main/java/com/simibubi/create/foundation/block/connected/CTModel.java) and [Fusion issue 148](https://github.com/SuperMartijn642/Fusion/issues/148). The latter explains the separation between texture connections and block culling; it is not an exact upstream report of this Create defect. Native results and remaining limits belong in [verification](../verification.md).
