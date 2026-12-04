# Contributing

Follow [development guidance](docs/development/README.md) and the repository's ownership, license, optional-provider, and native-qualification boundaries. Before landing implementation changes, run `./gradlew check build`, the affected probes, and the Markdown checks. Keep personal instances, game runs, secrets, downloaded dependencies, and private captures out of commits.

Install the pinned formatting, workflow-validation, and release-history tools with `mise install`. The normal Gradle checks remain usable without git-cliff; `mise run check:changelog` additionally exercises the real Git/git-cliff integration.

## Documentation and interface copy

Follow [interface writing and composition](docs/development/interface.md) for clear action names, state, facts, errors, and responsive presentation. Keep maintained guides about current behavior; use exact versions only for real pins/ranges, migration boundaries, or attributable historical evidence. README introduces installation and behavior; owning development guides specify contracts and commands; verification records executed results. Link instead of duplicating facts, and preserve published history.

For documentation-only changes, run `mise run format:markdown`, `mise run format:markdown:check`, check local paths and anchors, and review examples against their actual callers. Full game builds and native scenes are needed when an implementation or behavior contract changes, not merely to reword an unchanged guide. Changes to release generation or workflows also need their existing history/workflow checks. Preserve unrelated edits and explain any unresolved source/documentation discrepancy.

## Dependency maintenance

Follow the [shared runtime dependency policy](docs/development/runtime-admission-policy.md) and [current Compat contracts](docs/development/dependencies.md). Keep exact build/test inputs and modpack selections distinct from bounded runtime admission. Review the actual API/private-hook, qualifier, mandatory/optional, prerequisite and fallback boundaries before widening a window. Preserve explicit opt-outs and requested values, report tested versus attempted support accurately, and qualify the changed activation/failure paths in useful batches. Do not swallow Mixin failures or disable persistent/security-critical contracts merely to allow startup. Document narrower exceptions and user-visible recovery; policy adoption alone makes no runtime change.

## Commit messages and release history

Use `type(scope): summary`, for example `fix(audio): admit the patched upstream engine`. Supported types are `feat`, `fix`, `perf`, `refactor`, `docs`, `build`, `ci`, `test`, `style`, `chore`, and `revert`. Mark incompatible changes with `!` or a `BREAKING CHANGE:` footer. Keep the existing proportional commit-body convention described in [AGENTS.md](AGENTS.md).

Pinned git-cliff checks every new commit after the convention-adoption boundary (`a4274e1c`), including the current release commits. Five accepted pre-guidance commit identities retain their original subjects through explicit native parser rules; they are not a general exception for new messages. Historical commits and published changelog sections stay unchanged. Release preparation uses `chore(release): ...`, which is excluded from user-facing notes unless it is a breaking change. Generate the new entry and tag body through the [publishing procedure](docs/publishing.md); do not compose a second release history by hand. Run `mise run check:changelog` before landing changes to this procedure.

## Release checks

Run `mise run check:ci` after workflow changes. Main runs the full three-platform checks once; a release tag promotes retained artifacts from successful Main push checks for that exact commit. Finish those checks before tagging. The [publishing procedure](docs/publishing.md) owns source selection, missing-artifact recovery, and publication. Do not add a second Gradle build to the tag workflow or silently use a different commit.
