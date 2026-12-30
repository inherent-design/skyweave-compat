# Rendering adapters

Compat adapts selected client rendering boundaries: glass visibility, item models and hands, construct shaders, world text, and generated shader packs. Sky Archipelago and the Create: Skyweave modpack are not general prerequisites. Some visual adaptations require matching pack-authored resources; their owning contracts say so. Dedicated servers load no renderer classes.

## Find the contract

| Change or symptom                                                                        | Reference                                             |
| ---------------------------------------------------------------------------------------- | ----------------------------------------------------- |
| Glass backfaces, CT, Copycat materials, or mixed window boundaries                       | [Glass visibility](rendering/glass.md)                |
| Model rotations, item definitions, hand effects, or native item-render bridges           | [Items and animation bridges](rendering/items.md)     |
| Distant constructs, DH coverage/depth, materials, framebuffers, or Colorwheel            | [Construct rendering](rendering/constructs.md)        |
| Menu identity, world-text lighting/shadow participation, or balloon overlay              | [Presentation](rendering/presentation.md)             |
| Recipe assembly, output ownership, Euphoria, or Grassrise generated identities           | [Shader assembly](rendering/shader-assembly.md)       |
| Moving lights and authoritative server-light isolation                                   | [Lighting](lighting.md)                               |
| Proposed teleport presentation, weather/particle diagnosis, or unresolved shadow reports | [Investigations and proposals](research/rendering.md) |

For an island sky, compare [the live appearance handoff](rendering/shader-assembly.md#island-appearance) with the selected shader's actual result.

[Feature switches](../configuration/features.md) own activation. [Dependency admission](dependencies.md) explains exact private-hook contracts and failure diagnostics. An Iris public API update does not automatically qualify its hand, material, shader-transform, framebuffer, or lifecycle internals.

## Qualify the affected path

[Rendering fixtures](testing/rendering.md) exercise selected inputs; [verification](verification/rendering.md) records actual artifacts, output, and limits. Controlled transformations and CPU/state tests need no GL context but do not prove native shader pixels. Recheck resource reload, owner replacement, opt-out, and exceptional cleanup alongside visible output. Material classification, shadow geometry, transparency, and dynamic-light behavior establish different facts.

These contracts do not import unfinished DH-shadow or other world-runtime experiments into main. A source diagnosis or historical shader-lab result is not an installed repair or a universal driver, shader, or model guarantee.

## Earlier reference links

Existing fragments remain below. New links should target the owning reference.

<a id="glass-backfaces"></a>
<a id="source-assembly-and-finalization"></a>
<a id="contact-snapshots-and-geometry"></a>
<a id="resource-profiles"></a>
<a id="updating-providers"></a>
<a id="window-faces"></a>

[Glass visibility and backfaces](rendering/glass.md)

<a id="modern-model-element-rotations"></a>
<a id="held-bottle-materials"></a>
<a id="modern-item-definitions"></a>
<a id="item-effects-in-iris-hand-passes"></a>
<a id="moves-and-touchn-motion"></a>
<a id="held-item-selector-and-retired-glider-adapters"></a>

[Item models, hands, and animation bridges](rendering/items.md)

<a id="distant-constructs-with-shaders"></a>
<a id="intervening-construct-coverage"></a>
<a id="framebuffer-state"></a>
<a id="construct-materials-and-single-block-models"></a>
<a id="colorwheel"></a>
<a id="single-block-render-passes"></a>

[Construct rendering and shader ownership](rendering/constructs.md)

<a id="main-menu-branding"></a>
<a id="world-text-shadows"></a>
<a id="world-text-lighting"></a>
<a id="balloon-overlay"></a>

[Menu, world text, and overlay presentation](rendering/presentation.md)

<a id="shader-assembly"></a>
<a id="recipes-and-ownership"></a>
<a id="updating"></a>
<a id="grassrise-generated-shader-identities"></a>

[Shader assembly and generated identities](rendering/shader-assembly.md)

<a id="teleport-presentation-contract"></a>
<a id="sky-and-particle-diagnosis"></a>
<a id="verification-boundary-and-unresolved-shadows"></a>

[Rendering investigations and proposals](research/rendering.md)
