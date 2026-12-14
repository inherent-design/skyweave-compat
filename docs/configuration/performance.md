# Performance adaptations

These adaptations reduce redundant work or references held after a server stops. They default on when their providers qualify; disabling a switch restores that provider's original behavior after a restart.

| Adaptation                  | Runs on                        | Effect                                                                                                                     |
| --------------------------- | ------------------------------ | -------------------------------------------------------------------------------------------------------------------------- |
| Exposure session cleanup    | Server, including singleplayer | Releases the stopped server's in-memory photo repository and frame history after normal saving. Photo files remain native. |
| Grapple/Sable world cleanup | Server, including singleplayer | Prevents the bridge's world-tracking map from being a strong owner of unused worlds. Active tracking stays available.      |
| Copycats server cleanup     | Server, including singleplayer | Keeps the running server available without retaining its startup event afterward.                                          |

The island generator also reuses a climate sample within a single biome query. It does not change the selected biome, save format, or generation identity, and has no separate switch.

These repairs do not guarantee that every world can be collected: another mod can still retain it. Keep the pack's existing heap budget until its full workload has been measured; allocating a larger heap does not resolve a retained-world reference.

ModernFix dynamic resources is a separate optional mode. Create: Skyweave keeps its Off default and Compat leaves existing choices alone because startup and save/reopen checks do not establish every placed, held, or custom-model interaction. The [developer contract](../developers/performance.md) records the admission boundaries and remaining investigation.

Return to [configuration](../configuration.md).
