# Contributing

Use Java 21 and the checked-in Gradle wrapper from the repository root. [The developer index](README.md) helps you find the implementation contract for the change; [AGENTS.md](../../AGENTS.md) records durable repository rules.

## Make and check a change

1. Inspect the relevant code, configuration, tests, and provider contract. Preserve unrelated work and user data.
2. Keep the change with its existing owner. Runtime hooks belong here; pack-specific tuning, static resources, and composed artwork retain their own producers.
3. Run `./gradlew --no-daemon check build` for implementation changes and the [affected fixtures](testing.md) for behavior that a unit test cannot establish.
4. Review the final source/generated diff and record actual commands, inputs, outcomes, and unrun limits. Do not infer gameplay, visuals, or performance from compilation alone.

Keep personal worlds, instance state, secrets, downloaded dependencies, and private captures out of commits. Probe JARs are development tools, not release contents.

## Check the consumer

For a changed adaptation, identify who supplies the behavior and where a player first sees it. Check the supported combination, then consider what should happen when the optional mod is absent or its version falls outside the supported range. Use [runtime admission](runtime-admission-policy.md) to distinguish the range Compat accepts from the particular version used in a pack.

For example, saving a [startup feature](configuration.md) changes the next process. Compare the saved value, running state, displayed feedback, and restart instructions. A successful save alone cannot establish a live change.

Before release, follow the installation and update paths from the README. Compare the declared requirements with the built mod and the combinations actually checked. Keep an untested integration visible as a gap in the release assessment.

<a id="documentation-and-interface-copy"></a>

## Documentation and interface changes

Follow [interface writing](interface.md) and its [journey review](interface.md#review-a-changed-journey). Start from the reader's ordinary task, trace consequential claims to source, and finish each document's rewrite, assessment, and revision before moving to the next. Existing material that is accurate and useful can remain unchanged.

Keep player/server guides under `docs/` and implementation, contribution, testing, publishing, research, and verification under `docs/developers/`. Avoid competing full explanations while retaining distinct contracts, accepted rationale, and attributable verification. Preserve public links and published history.

Install the pinned tools with `mise install`. Run `mise run format:markdown` and `mise run format:markdown:check`, then check affected paths, anchors, commands, and examples. Documentation-only edits need no unrelated game scenes. Executable copy changes need their producer, state, placeholders, and failure paths checked as well as their wording.

<a id="dependency-maintenance"></a>

## Dependencies and adapters

[Runtime admission policy](runtime-admission-policy.md) and [dependency contracts](dependencies.md) distinguish reproducible build pins, supported runtime attempts, and exact pack selections. Review actual private hooks, qualifiers, prerequisites, and failure boundaries before changing a range. A version-number change alone does not prove compatibility or justify refusing an otherwise supported public API.

Keep explicit Off choices and safe optional absence. Preserve entered failures, saved identity, permissions, and item custody; do not swallow transformation failures or disable mandatory protection to make startup succeed. [Adapter maintenance](adapters.md) covers update and retirement checks.

## Attribution and artwork

Original project work uses Apache-2.0. Preserve incorporated LGPL-3.0-only rendering headers, BlueMap's MIT notice, and all other terms identified by [NOTICE](../../NOTICE). Update [credits](../../CREDITS.md) from actual source or metadata when incorporating work. Calling an installed API is distinct from redistributing its implementation; build-tool notices retain their separate purpose.

[branding/logo.aseprite](../../branding/logo.aseprite) and [branding/header.aseprite](../../branding/header.aseprite) are empty starter canvases, not finished art. Edit the Aseprite sources and export selected mod-menu artwork to `src/main/resources/logo.png`; only the PNG is packaged. Keep `logoBlur=false` for crisp pixels.

The mod includes its own client assets and embedded data packs, while separately authored resource ZIPs can supply admitted canopy icons. Resource Patches, Visual Patches, pack artwork, and their licenses remain with the pack's authoring tools.

## Commit messages and release history

Use `type(scope): summary`. Supported types are `feat`, `fix`, `perf`, `refactor`, `docs`, `build`, `ci`, `test`, `style`, `chore`, and `revert`. Mark an incompatible change with `!` or a `BREAKING CHANGE:` footer. Follow [AGENTS.md](../../AGENTS.md#documentation-and-delivery) for the proportional commit-body convention.

Pinned git-cliff checks new commits after `a4274e1c`. Five explicitly recorded pre-guidance subjects retain their original identities; they are not exceptions for new messages. Preserve historical commits and published changelog sections. Generate new entries through [publishing](publishing.md) rather than maintaining a second history. Run `mise run check:changelog` when changing that procedure; ordinary Gradle checks do not require git-cliff.

<a id="release-checks"></a>

## Delivery and workflows

Commit, push, tagging, publication, and instance updates each require the user's selection. `mod-workflows.json` owns the shared tooling pin, required commands, and artifact contract. After a reviewed workflow change, regenerate its wrappers with the exact selected tooling revision and run `mise run check:ci`.

A release promotes retained artifacts from successful Main push checks for the exact source commit. It does not rebuild on the tag or use a different commit's successful run. [Publishing](publishing.md) describes preparation, verification, and recovery; a green build alone does not authorize a release.
