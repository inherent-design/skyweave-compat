# Performance and lifetime verification

The December 14 Main investigation uses public-only source capsules and the existing DEV performance world, with Minecraft `1.21.1`, NeoForge `21.1.265`, Java `21.0.13.1`, generational ZGC, and a 12 GiB heap cap. Unpublished Prison code and pins are excluded. These are scoped diagnostic runs, not a minimum-memory qualification or a general performance guarantee.

## Lifecycle and climate

The `5354e735` candidate passes two integrated-server sessions, normal saves, reopen, and application close. Exposure accepts one synthetic image through its native expected-upload API; the image and frame history persist after reopen, and both static roots are null after each stop. This does not exercise camera capture, network dispatch, or album rendering.

The actual Grapple/Sable tracking map is weak-keyed and still contains the active level. A later run observes that Copycats' supplier captures a weak reference and returns the active server. Dedicated-server installation is not newly exercised by these client circuits; admission/ABI checks cover both physical-side decisions.

Against exact public Compat `0.53.0`, 625 fixed native biome queries agree, avoiding 81 duplicate complete climate samples. This establishes the exercised fallback's output and call reduction, not terrain-generation throughput or every biome query.

Two integrated servers and six levels still survive a post-close full-GC histogram. Current bounded JFR samples do not identify all remaining strong owners; no complete leak-removal, exclusive per-mod byte saving, or lower-heap claim follows. [Copycats issue 448](https://github.com/copycats-plus/copycats/issues/448) independently documents the inspected startup-event retention in the same provider version; unrelated Copycats leak reports are not treated as the same defect.

## AP resource equivalence

An initial comparison finds 462,911 generated model keys, with matching ordered keys, supplier classes, and sampled JSON within one JVM. Its apparent timing gain is not accepted: the prototype omitted resource-identifier construction, and later aggregate digests also differ across JVMs/ModernFix modes. These are retained diagnostic negatives, not evidence of a faster delivered adapter.

The corrected control uses one JVM and identical resource-identifier construction. It enters AP's original recursive body at index one, where the experimental root adapter deliberately yields, after enumerating the first native property. Callback stack witnesses distinguish the injected path from that original-body reference. All 462,911 ordered keys and supplier classes, plus sampled generated JSON, match across the adapter, independent existing-state walk, and original-body reference in all three rounds.

| Round | Experimental adapter | Original-body reference |
| ----- | -------------------: | ----------------------: |
| 1     |               473 ms |                  457 ms |
| 2     |               467 ms |                  582 ms |
| 3     |               484 ms |                  428 ms |

Reflection, hashing, sampled JSON reads, and warmup remain in the diagnostic. There is no repeatable speedup, so the experimental runtime hook, switch, and admission constraint are retired. Native AP generation remains in control; the investigation does not change placement, culling, saved IDs, or #7's broader construction qualification.

## No-change decisions

Punchy's native resolver contains 1,887 definitions in this cohort. Three bounded rounds of 4,096 transient named/ordinary-stack resolutions take about 216, 202, and 202 ms, including reflection. There is no alternative-resolver comparison or exclusive frame-cost claim; parsed selectors already have a cache. The smaller lookup hoist remains an upstream proposal because the inspected adapter seam cannot express it without broader resolver replacement.

ModernFix dynamic resources On passes startup and the two-session save/reopen circuit. That is insufficient to adopt a pack default: a separate Off model-API diagnostic encounters a missing sprite, without identifying a visible placement defect or a new On regression. Placed/held/dropped/custom-model and configuration-migration acceptance remain open, so the pack keeps Off and its existing heap budget. Current On/Off heap observations have different diagnostic work and are not presented as isolated savings.

The private ordered checkpoint retains commands, immutable inputs, JFR/histograms, normal/controlled retirement, restored configuration hashes, and the earlier collector/access negatives. Those negatives are not successful tests. The [implementation guide](../performance.md) owns current behavior; release records own delivered artifacts and hosted checks.
