# Contributing

Follow [development guidance](docs/development/README.md) and the repository's ownership, license, optional-provider, and native-qualification boundaries. Before landing implementation changes, run `./gradlew check build`, the affected probes, and the Markdown checks. Keep personal instances, game runs, secrets, downloaded dependencies, and private captures out of commits.

Install the pinned formatting, workflow-validation, and release-history tools with `mise install`. The normal Gradle checks remain usable without git-cliff; `mise run check:changelog` additionally exercises the real Git/git-cliff integration.

## Documentation and interface copy

Follow [interface writing](docs/development/interface.md). Keep maintained procedures current, give each fact one owner, and preserve contracts and published history. Versions belong in pins, ranges, migration boundaries, or executed evidence. Run `mise run format:markdown` and `mise run format:markdown:check`; check local paths, anchors, and examples against source. Documentation-only edits do not require unrelated game scenes.

## Dependency maintenance

Use the [runtime dependency policy](docs/development/runtime-admission-policy.md) and [Compat contracts](docs/development/dependencies.md). Exact build/test pins and pack selections differ from runtime admission. Review private hooks, qualifiers, prerequisites, and failure boundaries before widening a range. Preserve opt-outs and requested values. Qualify changed activation and recovery; do not swallow transformation failures or bypass mandatory persistence/security contracts to permit startup.

## Commit messages and release history

Use `type(scope): summary`, for example `fix(audio): admit the patched upstream engine`. Supported types are `feat`, `fix`, `perf`, `refactor`, `docs`, `build`, `ci`, `test`, `style`, `chore`, and `revert`. Mark incompatible changes with `!` or a `BREAKING CHANGE:` footer. Keep the existing proportional commit-body convention described in [AGENTS.md](AGENTS.md).

Pinned git-cliff checks every new commit after the convention-adoption boundary (`a4274e1c`), including the current release commits. Five accepted pre-guidance commit identities retain their original subjects through explicit native parser rules; they are not a general exception for new messages. Historical commits and published changelog sections stay unchanged. Release preparation uses `chore(release): ...`, which is excluded from user-facing notes unless it is a breaking change. Generate the new entry and tag body through the [publishing procedure](docs/publishing.md); do not compose a second release history by hand. Run `mise run check:changelog` before landing changes to this procedure.

## Release checks

Run `mise run check:ci` after workflow changes. `mod-workflows.json` owns the shared tooling pin and required commands; regenerate its wrappers with that exact tooling revision and check them before committing. Main runs the full three-platform checks once; a release tag prepares a draft from retained artifacts of successful Main push checks for that exact commit. Finish those checks before tagging. The [publishing procedure](docs/publishing.md) owns local validation, source selection, missing-artifact recovery, and publication. Do not add a second Gradle build to the tag workflow or silently use a different commit.
