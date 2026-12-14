# Performance and session lifetime

Keep optimizations at the owner of the repeated work or unwanted reference. Preserve native saving, gameplay authority, resource priority, and generation identity; reduced work is useful only when the relevant output remains equivalent.

## Runtime contracts

| Feature key                        | Contract and implementation                                                                                                                                                                                                                 | Admission                                                          |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------ |
| `exposure.server_lifecycle`        | `ExposureLifecycle` clears Exposure's repository and frame-history static roots at `ServerStoppedEvent`, only when the repository belongs to that stopping server. It does not replace native uploads, callbacks, saving, or photo storage. | Common; Exposure `1.9.21`                                          |
| `grapplemod.sable_world_lifecycle` | `GrappleSableWorldsMixin` replaces the bridge's initially empty world-keyed map with a weak-key map. Its values contain ship UUIDs; native tick reads/writes remain unchanged.                                                              | Common; nested bridge `1.0+1.21.1.neoforge`, Sable `[2.0.6,2.1.0)` |
| `copycats.server_lifecycle`        | `CopycatsServerSupplierMixin` replaces the just-installed startup-event closure with a supplier capturing a weak reference to the same server. The native provider and work queues remain in control.                                       | Common; Copycats `3.0.11+mc.1.21.1-neoforge`                       |

The exact gates cover the private fields and callbacks inspected in those artifacts. They are deliberate exceptions to broad runtime admission, not a template for pinning every optional provider. Unknown versions leave these optional units inactive before resolving targets, and explicit Off remains authoritative. Follow [runtime admission](runtime-admission-policy.md) before widening a contract.

The map and supplier repairs remove particular strong owners. They do not force GC, cancel jobs, clear foreign caches, or establish that no other owner retains a world. Exposure's empty expected-upload player keys remain a separate source lead; Dynamic Waters generator retirement requires worker/epoch/drain qualification in the independent world-runtime work.

## Climate reuse

`terrain/CaveProjection.java` passes an already sampled `Climate.TargetPoint` to its surface fallback. Only depth is projected to zero; the other coordinates and existing biome selection remain unchanged. Paths without an earlier sample still sample once. There is no cross-query cache or change to generation fingerprints.

## Generated resources

The AP existing-state prototype allocates no retained model or path catalogue and passes full ordered-output and sampled-JSON checks. A matched same-JVM comparison shows no repeatable speedup, so no AP runtime adapter or owner-lookup index is installed. The diagnostic retains the original native body as its reference; any future proposal must preserve property/value order, callbacks, suppliers, and the separate first-prefix owner lookup.

An emitted model identifier is a virtual resource, not necessarily a baked model or live heap object. Keep enumeration measurements separate from JSON generation, baking, texture atlases, first use, and overall launch time. [Executed checks](verification/performance.md) describe the actual comparison and its limits.

Punchy already caches parsed selectors. Hoisting its repeated item-ID lookup requires a native resolver refactor or a broader adapter than the inspected narrow hook supports; no final-definition cache or reload-parser cache is installed. Model readiness retries, settled passes, tuning, and API callbacks remain native.

## Testing and configuration

Use the pack's [performance procedure](https://github.com/inherent-design/create-skyweave/blob/main/docs/developers/performance.md), plus the local [testing guide](testing.md). `ClientPerformanceLifecycle` is an opt-in finite probe for the explicitly named test world; it never belongs in a released runtime. Retain exact source/artifacts, controls, partial results, normal save/reopen, process retirement, and configuration restoration.

ModernFix's dynamic-resources mode remains separate from these adapters. Its installed AP compatibility correction is upstream-owned and must not be duplicated. A default change still needs representative placed/held/dropped/custom-model and reload acceptance, first-use assessment, and a reviewed configuration ownership/migration path that preserves other mixin choices. No server-default change is implied.
