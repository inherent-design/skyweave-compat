# Skyweave: Compatibility Patches

Maintain independently installable, optional adaptations. Use **Create: Skyweave** for the modpack, **Skyweave: Compatibility Patches** for this mod, **Skyweave: Resource Patches** for shared resources, and **Skyweave: Visual Patches** for the client resource pack. Preserve machine identities unless their migration is explicitly selected. Follow the pack’s [naming policy](https://github.com/inherent-design/create-skyweave/blob/main/AGENTS.md#naming-and-artifact-identity).

## Implementation boundaries

Use Java 21 and the checked-in Gradle wrapper. Keep exact build/test pins separate from [runtime admission](docs/developers/runtime-admission-policy.md). Stable adaptations default on when their providers and physical side qualify; explicit false remains authoritative. Disabled or absent integrations must neither resolve foreign classes nor constrain their versions. Select optional hooks from loader metadata before resolving their targets, and keep client code off dedicated servers.

Preserve native gameplay authority, saved generation identity, and foreign generators. Generation queries must not load neighboring chunks or depend on visitation order. Keep geometry independent of game APIs. Authorize both packets and native menu actions at mutation time; distance alone is insufficient. Do not weaken valid configuration domains, permissions, persistence, or simulation to obtain cheaper execution or a passing check.

The mod owns runtime adapters; the pack owns static resources and pack-specific tuning. Follow its [animation contract](https://github.com/inherent-design/create-skyweave/blob/main/docs/developers/animation-compatibility.md) and [installation ownership policy](https://github.com/inherent-design/create-skyweave/blob/main/AGENTS.md#installation-file-ownership). Preserve native pose, action, inventory, and configuration owners. [Development](docs/developers/README.md) identifies each contract and source owner.

Reuse the pack's [conditional resource authoring](https://github.com/inherent-design/create-skyweave/blob/main/docs/developers/authoring.md#conditional-resource-packs) for optional recipes, tags, and supporting assets. Resource Patches owns their canonical files and shared build; Compat owns feature admission, side, priority, stable pack IDs, and any necessary runtime hooks. Preserve explicit Off behavior and reject mismatched admitted resources. Add a separate producer or patch only for a concrete unsupported contract or an explicit request; keep any compatibility transport tied to its actual consumer and removal condition.

The owner-selected DnD/Deco catwalk bridge is registered Compat content: its identities, required block/model/recipe definitions, conditional resources, and runtime hooks ship with Compat. Reuse Deco's native classes and required DnD artwork references; do not add a separate content artifact or a provider-free duplicate implementation. Keep pack-level appearance composition and curation in the existing pack producers. Saves admitted to the bridge require its provider cohort; a missing-provider or Off path must refuse affected saves before content loss rather than silently unregistering or converting their blocks/items.

## Configuration and interface

Follow [configuration bindings](docs/developers/configuration.md) and [interface writing](docs/developers/interface.md), including its [control and grouping policy](docs/developers/interface.md#choose-controls-and-groups). re:form owns shared controls and navigation; Compat owns semantics, domains, permissions, and application timing. Reuse one draft, history, and save path per document. Keep local preferences, server defaults, running policy, and observed state distinct. A successful save does not prove application. Derive Information, compact facts, and diagnostics from the same actual selection; preserve unattempted, missing, empty, partial, and uncertain results rather than inferring success from display text.

Match controls to the complete accepted domain, including precision, units, open endpoints, and sentinels. Preserve drafts, invalid input, focus, structured issues, diagnostic codes, and translation arguments. Use recognizable concerns and effect-named actions. Keep errors actionable and available beside the affected control, with text alongside icons or color. Inspect uncertain writes before retrying. A cancellation request does not establish rollback or completed shutdown.

## Attribution and inspection

Preserve [NOTICE](NOTICE), [credits](CREDITS.md), license texts, and third-party SPDX headers. Do not bundle upstream binaries, templates, recovered sources, animations, or assets. Update attribution from actual upstream metadata or source when incorporating work; preserve official download references.

## Work and verification

On this host, keep Main at `~/production/mc/skyweave-compat/main`. Place new linked worktrees directly beside it under `~/production/mc/skyweave-compat/<worktree>`, using a task branch. Coordinate moves and removals with the worktree owner; preserve uncommitted work and useful history.

Inspect the affected implementation and tests, make a focused change, and review the final diff. Run `./gradlew check build` after implementation changes, plus [affected fixtures](docs/developers/testing.md). Follow the same guide’s cohort/batching procedure instead of copying a full environment for each case. Preserve runner freshness, acknowledged action/reset, and real process-retirement checks; permission to reuse a fixture does not permit personal-instance use. Verify absence, opt-out, versions, physical sides, and changed lifecycle/failure paths. Unit tests, startup, gameplay, visible output, persistence, and measured cost establish different facts. Follow the [timing protocol](docs/developers/testing/timing.md#client-timing-and-interference) before performance claims.

Prefer Moment for new private evidence and one current continuation; do not create new `.git/goals/` or `.git/captures/` collections. If unavailable, use a small external task checkpoint and reconcile it later. Preserve source/WIP, useful evidence, historical citations, personal data, and current/fallback inputs. Cleanup requires its own selection and closed consumers; migrate legacy continuity before redirecting its checkpoint. Shared context does not transfer another owner’s source, desktop, or release authority. Do not publish or modify live instances without authorization.

## Documentation and delivery

At a checkpoint, follow the [affected consumer](docs/developers/contributing.md#check-the-consumer) across the mod and its optional integrations. Distinguish behavior provided by Compat from the pack's configuration or static resources. Send a concrete discrepancy to the other owner when the fix belongs there.

Keep README complete for players and consumers: purpose, requirements, installation, configuration, updates, and support, with a small developer index at the bottom. Put player guides under `docs/` and contribution, implementation, testing, publishing, research, and verification material under `docs/developers/`. Repair affected links, script paths, and navigation when moving a guide. Keep one canonical [interface guide](docs/developers/interface.md) for control, copy, and feedback conventions. For a broad rewrite, assess a bounded surface checklist and finish each document’s rewrite, source/reader assessment, and revision before the next. Keep an accurate no-change disposition for material that already works.

Organize full explanations by task and audience: README for discovery/install, configuration for use, development for contracts, verification for executed evidence, and credits/notices for provenance. This does not assign documents to people or make decision history, verification, and checkpoints interchangeable. Label proposals; keep procedures current and version-neutral except for pins, ranges, migration boundaries, and history. Preserve published changelogs and stable IDs. Keep Markdown prose unwrapped; run `mise run format:markdown` and `mise run format:markdown:check`.

Keep ordinary prose paragraphs to one to four sentences, usually about two, and stay in the reader's context until a clear transition. Use natural, consistent lists and useful comparative tables; avoid competing full explanations while allowing occasional connective references and preserving distinct contract, verification, decision, and checkpoint provenance.

Follow [Contributing](CONTRIBUTING.md) for Conventional Commits and checks. Commit-body bullets use `- [tag]: message`, under 40 characters, lowercase except names, without a final period. Generate changelogs with pinned git-cliff, preserving published sections. [Publishing](docs/developers/publishing.md) owns release preparation and exact-source artifact promotion; do not add a second build to the tag workflow.
