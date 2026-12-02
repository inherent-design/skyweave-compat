# Contributing

Follow [development guidance](docs/development/README.md) and the repository's ownership, license, optional-provider, and native-qualification boundaries. Before landing implementation changes, run `./gradlew check build`, the affected probes, and the Markdown checks. Keep personal instances, game runs, secrets, downloaded dependencies, and private captures out of commits.

Install the pinned formatting and release-history tools with `mise install`. The normal Gradle checks remain usable without git-cliff; `mise run check:changelog` additionally exercises the real Git/git-cliff integration.

## Commit messages and release history

Use `type(scope): summary`, for example `fix(audio): admit the patched upstream engine`. Supported types are `feat`, `fix`, `perf`, `refactor`, `docs`, `build`, `ci`, `test`, `style`, `chore`, and `revert`. Mark incompatible changes with `!` or a `BREAKING CHANGE:` footer. Keep the existing proportional commit-body convention described in [AGENTS.md](AGENTS.md).

Pinned git-cliff checks every new commit after the convention-adoption boundary (`a4274e1c`), including the current release commits. Five accepted pre-guidance commit identities retain their original subjects through explicit native parser rules; they are not a general exception for new messages. Historical commits and published changelog sections stay unchanged. Release preparation uses `chore(release): ...`, which is excluded from user-facing notes unless it is a breaking change. Generate the new entry and tag body through the [publishing procedure](docs/publishing.md); do not compose a second release history by hand. Run `mise run check:changelog` before landing changes to this procedure.
