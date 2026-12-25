# Prison qualification

## Construction 14

Run `CourtNetworkTest.distantTilesExactlyCoverAbyssAndNeighbor` to compare all 131,072 columns in two neighboring districts of the seed 42 fixture. Each column must appear exactly once with the same ordered material and air runs as an independent point query. The rectangle count measures avoided queries. Check frame pacing and time to fill a distant view separately.

Use `PrisonDistanceTest` for signed section addressing, native column encoding, and cancellation. Use `MirrorViewTest` for the capture interval and projection. In a client, move past the same mirror with and without shaders, then turn away and check that secondary captures stop.

## Construction 8 court network review

The original review used the `spatial_labyrinth` generator with the `court_network` profile, layout revision 3, and construction version 8. Use the [player walkthrough](../../prison.md) with the matching pack. A new review world avoids mixing generations. Keep existing worlds on their saved profiles.

### Launch scope

The client checks use the bundled Prism export’s content and settings in an isolated ModDev client (`forgeclientdev`). The dedicated forge and cost checks use the server export (`forgeserver`). A normal Prism import and launch still need a separate check.

Two separate ModDev launches failed before world entry. One hit a concurrent modification in Moonlight’s developer language exporter. Another reported duplicate Create client extensions for `create:cardboard_helmet`. Fresh launches passed with the same gameplay inputs. The duplicate registration remains unexplained.

### What the checks establish

- The dedicated writer and reader compared 100 chunks and 6,553,600 cells. The reader generated no new noise chunks in the sampled area. The door checks exercise both directions. Swept chunks and peak loaded chunks measure different things.
- In the bundled server forge test, one player supplied one cobblestone and one coal. After a fresh server start, the other player collected the stone once. Removing the furnace inventory denied further access. A replacement block did not inherit the original claim. Run `tools/prison_forge.py` with the writer report, saved marker, and `--reader` report to check all three together.
- The ModDev client rendered 22 matching viewpoints in seed 42 with shaders off and with the selected Complementary pack active. Check the night ceiling, housing, kitchen, and mess hall in the saved frames. The first dining hall capture showed open sky after a long camera jump. Waiting for the hall sections to compile and checking its floor, walls, and ceiling against the generator produced enclosed views in both runs.
- A survival player drew a paid Chalk mark on the floor and another on the wall. Both survived reopening the integrated world. Erasing the wall mark left the floor mark intact. The player then erased the floor mark.
- One **G** press reached the integrated server. The Ping Wheel marker stayed on the targeted pillar at both camera angles and expired. This checks local receipt and display. A second client is needed to check the audience.
- The camera moves between review points. These images cannot establish a continuous survival route or rule out visible delays during fast travel. Check those separately. Player acceptance remains open.

### Continuous survival route

In seed 42, use `/prison guide courts 0 2 housing` and select `213 97 726`. The integrated client followed the guide down all four flights from Y97 to Y49 and returned on foot. Both sets of directions matched the dedicated writer and reader. Verify with `tools/prison_contact.py --hall SERVER_WRITER SERVER_READER CLIENT_REPORT COMPAT_JAR CAPTURES`.

During the walk, 14,512 frame intervals had a 12.28 ms p95 and an 88.89 ms maximum. The 1,914 integrated server tick event spans had an 8.28 ms p95 and a 59.53 ms maximum. The samples include observer and screenshot work. They do not isolate rendering cost or predict multiplayer performance.

### Server cost sample

Use `tools/prison_costs.py` on the writer and reader spatial proofs. With seed 42 and 99 selected chunks, the bundled dedicated server reported the following times in milliseconds. Both runs counted 195,771 non-air blocks and 62 block entity states. The reader generated no new terrain.

| Work               | Fresh median | Fresh p95 | Reopened median | Reopened p95 |
| ------------------ | -----------: | --------: | --------------: | -----------: |
| Full chunk request |         4.41 |     12.52 |            1.40 |        14.44 |
| Lighting           |         1.95 |      4.69 |            0.14 |         0.24 |

The slower tail on reopen remains visible despite lower median latency. This is one run per condition. The phase timings overlap and include waits. They do not measure server tick duration or establish a speedup over another release.

## Earlier spatial alpha

The following checks cover earlier builds. Their release decisions do not apply to the court network. The foundation and authored generators, weighted planner, and yard tools remain retired.

### Spatial cleanup source checks

The cleanup candidate is Compat `0.55.0-spatial-cleanup-dev.21` with bundled Prison `0.1.0-spatial-dev.20` and public re:form `0.8.0`. Java 21 required `check build probeJar clientProbeJar` passed with 940 Core and 28 retained Prison JUnit tests, no failures, errors, or skips. The Python tooling suite passed 54 tests. Package verification checks the nested payload, the retained spatial class, and exclusion of old generator, catalog, yard, and state classes.

The spatial planner, plan, palette, and selected layout/profile inputs retain their existing geometry. Entry coordinates now use a small retained point record instead of the removed piece catalog. Required adapter-selection checks admit the actual bundled module for Create, Sable, and Carry On on both physical sides, preserve explicit Off and absence, and refuse unknown development successors. These are source/admission checks; the cleaned artifact has not received a new native protection or save matrix.

The first build caught a syntax error in the edited spatial observer before native execution. The corrected required build passed. An initial pack test invocation used a Python interpreter without PyYAML; the documented repository environment passed. Neither setup failure is a gameplay defect or a successful native run.

### Historical spatial generation

The earlier layout-2 dedicated writer and fresh-process reader compared 36 native chunks, 2,359,296 cells, generator codec and base queries, reciprocal boundaries, collision movement, and actual 32- and 48-block stair routes. The reader generated no new noise chunks, and both servers closed normally. Unit controls also exercised negative/native-edge coordinates, rotations, request/concurrent order, explicit air, and changed-profile refusal.

A prior full DEV cold reader used Core dev.18 with Prison dev.19. It reopened seven reference masters and saved yard records, used original entry/return, observed connected tunnel input, and captured five arranged views before normal save/exit. Core dev.20 onboarding On/Off checks were separate; they were not a full-pack spatial re-entry. The yard is now retired, so its successful preservation is historical evidence rather than a current feature claim.

Earlier foundation and authored-template checks retain their original artifacts and saved-state evidence. They do not qualify loading a removed codec with this candidate. Preserve those records and original runtimes for recovery instead of recreating the old source pipeline.

### Earlier alpha release scope

The earlier DEV candidate reopened the existing spatial review world and completed five arranged views with the selected Complementary shader and with shaders off. Nine suspect wall positions were solid, received, compiled, and inside the frustum. The older prototype2 upper-wall fragment was not established as a current generator defect; its cause remains unproven. A later HUD-hidden capture timed out with an inactive window and pause screen and contributes no visual acceptance.

This alpha release uses the existing source, generation, protection, and DEV evidence. Legacy-save migration and another optical matrix are not release requirements. The historical input registration snapshot remains scoped to its recorded cohort; dedicated Axiom controls and source review do not turn it into a new whole-pack capture.

Broader regional grammar, earned visits and node progression, natural entrances, final transition effects, complete multiplayer/recovery and cost qualification, and owner architectural acceptance remain outside this release. Existing review-world test writes were restored, and no new active world was created.
