# Publishing

This guide prepares and verifies a release. Commit, push, tag, upload, and publication require the user's selection; a successful build grants none of them. Pack pins and client/server installation are separate operations.

## Choose the delivery boundary

A source-only change can finish with an authorized commit and Main push after its checks pass. That starts the Main check workflow; it does not create a release, upload to a provider, update a pack, or restart an instance. Do not add a tag when only commit/push was selected.

A separately selected release promotes the exact checked Main artifacts through the procedure below. Installation is another operation with its own stopped-state, data-preservation, and post-launch checks. The release record must describe only the steps actually completed.

## Prepare the release inputs

1. Select the source revision and `mod_version`. Reconcile installation requirements, defaults, migration notes, metadata, and [credits](../../CREDITS.md) with that revision.
2. Run required build/tool checks and the affected native controls. Record exact artifacts, outcomes, and unrun limits in [verification](verification.md). Startup or background tests do not establish GPU output, gameplay, or sustained performance.
3. Resolve required libraries from their intended public source and verify the actual bytes. Use the [shared dependency procedure](#shared-settings-dependency); local candidate success is not public availability.
4. Generate the new changelog entry from the content commits, preserving the published suffix:

```sh
mise exec -- git-cliff --config cliff.toml --offline --no-exec \
  --tag v<version> v<previous-release>..HEAD --prepend CHANGELOG.md
```

Choose the previous published release explicitly; merged histories can make `--unreleased` include an older section. To refresh an unpublished entry, remove only that entry first. Review headings and the unchanged published suffix, then prepare the release commit using the [commit conventions](contributing.md#commit-messages-and-release-history). Release bodies come from git-cliff's current-tag commits, not a second handwritten history.

## GitHub checked-artifact promotion

`mod-workflows.json` owns the full-SHA [shared tooling](https://github.com/inherent-design/mc-mod-workflows) pin, target adapter, required commands, artifact selection, and release policy. Its generated `build.yml` wrapper tests and builds on Linux, Windows, and Intel macOS. Windows uses the native Gradle wrapper. Java/game recompilation remains enabled for local and hosted builds: ModDevGradle's different `CI=true` default can otherwise change generated bridge methods despite identical mod source. Product-specific native and owner checks remain separate required preparation; an Actions result does not establish them.

`renovate.json` selects the shared dependency-update preset and retains local game, loader, integration, and artifact-identity holds. Review those inputs with their hashes and native contracts. Update the shared tooling pin and generated wrappers together; Renovate does not change them independently. The shared [maintenance guide](https://github.com/inherent-design/mc-mod-workflows/blob/main/docs/maintenance.md) owns scheduling and bot setup.

For an authorized release, push the prepared Main revision and wait for all checks to succeed. Tag that exact commit with `v<mod_version>`. The tag workflow promotes the retained Main outputs; it does not repeat compilation or the test matrix.

The shared release command accepts only completed successful Main `push` checks of `build.yml` from this repository at the exact tag commit. PR, dispatch, foreign-repository, different-commit, failed, dirty, maintenance, and local results cannot supply release artifacts. All three `check-<runner>` artifacts must be unique, unexpired, and bound to the same configuration, tooling, commands, source, and run attempt. Selection retains immutable artifact IDs and verifies download digests and the unchanged run attempt.

Missing or expired artifacts require rerunning Main checks for the same commit, then the tag workflow. There is no release-only rebuild or different-source fallback. Published files and their original evidence remain immutable. In particular, older releases keep their original source-JAR names and five-asset layout.

New releases compare the runtime and source JAR bytes across all three runners and retain the native package identities. Staging emits six assets: `skyweave-compat-<version>-mc<game>-neoforge.jar`, its `-sources.jar`, the tagged source ZIP, `release-manifest.json`, and both checksum manifests. The source JAR gains the game/loader suffix; the runtime filename is unchanged. The manifest records exact checks, targets, notes, payloads, and omissions. Both checksum files include it.

Release policy is draft-only with a beta channel; provider uploads are disabled. The tag workflow prepares or reconciles a draft without rebuilding. Public publication requires a separately selected action. GitHub delivery receipts live on `provider-publications`; preserve that branch. An interrupted attempt reuses matching remote IDs and refuses conflicting bytes or uncertain writes. Inspect the retained receipt and remote state before retrying.

For local validation, check out the exact tooling commit from `mod-workflows.json` separately, then run:

```sh
PYTHONPATH=/path/to/tooling python3 -m mc_mod_workflows --root . validate
PYTHONPATH=/path/to/tooling python3 -m mc_mod_workflows --root . wrappers --check
PYTHONPATH=/path/to/tooling python3 -m mc_mod_workflows --root . check --runner macos-15-intel
```

Use `wrappers` without `--check` only when rendering a reviewed configuration change. The tooling checkout must be clean at the selected pin. Local checks retain results but cannot qualify publication. Select a fresh `--output build/<owned-path>` for a local retry; never clear another attempt. For an eligible stable tag, `release v<version> --stage-only` downloads and validates the exact hosted inputs without creating a release. The [shared command reference](https://github.com/inherent-design/mc-mod-workflows/blob/main/docs/reference.md) owns the complete CLI and recovery contract.

After publication, download all assets anonymously. Check both checksum manifests, API digests, JAR integrity, tagged source contents, and agreement with the selected Main artifacts. Send exact public URLs, digests, dependency requirements, defaults, and qualification limits to the pack owner. A public release does not update an installed instance.

## Shared settings dependency

`gradle.properties` declares the exact re:form build version/hash, stable runtime floor/ceiling, and any explicitly selected development exception. The target module is `design.inherent:reform-neoforge-1.21.1`; its installable file is `reform-<version>-mc1.21.1-neoforge.jar`. The build uses an artifact-only public GitHub Ivy pattern. Do not bundle re:form classes or substitute its development core JAR; the game supplies serialization dependencies. [Dependency admission](dependencies.md) owns actual runtime contracts.

A selected immutable private candidate can use `-Preform_repository=<staged-maven-repository>`. Update version/hash from its handoff and keep machine-local paths out of tracked configuration and release CI. `verifyUpstream` checks resolved bytes. A local mirror proves resolver mechanics, not public availability.

After committing selected release inputs, check the public source without a development override:

```sh
python3 tools/reform_resolution_probe.py --public \
  --library /path/to/downloaded-release.jar --output /path/to/owned-result.json
```

This extracts the committed revision, asserts the public repository/no override, refreshes resolution, and compares coordinate and digest. Match the downloaded library against its published checksums too. Omit `--public` for the loopback unpublished-candidate fixture. `--working-tree` explicitly selects an uncommitted nonignored source snapshot and is refused with `--public`. A normalized Gradle cache filename need not equal the immutable published filename.

Review an update's actual source/API delta and affected Compat consumers: validation, paired generation/shape review, callbacks, policy application, retained drafts/results, input, or request lifetimes. Preserve exact carry evidence for unchanged consumers rather than repeating unrelated scenes. Publish the required library before a dependent Compat release; pack selections remain exact and separately owned.

## Modrinth and CurseForge listings

Use the same project identity and artifact contract on each selected provider. Preparing these fields does not create or upload a listing.

| Field                     | Source or selection                                                                                                 |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| Name                      | Skyweave: Compatibility Patches                                                                                     |
| Short description         | Use [the canonical project description](project-description.md), adapted only for the host’s field limit            |
| Project type              | Mod; choose relevant categories offered by the provider                                                             |
| Long description          | Adapt the README's purpose, highlights, requirements, and configuration path; link the full compatibility reference |
| Game and loader           | The selected artifact's actual Minecraft and NeoForge metadata                                                      |
| Environment               | Client for client adapters; matching client/server installation for shared gameplay and the island preset           |
| Required dependency       | The selected artifact's admitted re:form contract                                                                   |
| Optional relationships    | The actual enabled integration contracts; listing a mod as compatible does not make it mandatory                    |
| Source and issues         | This repository and its issue tracker                                                                               |
| License and provenance    | `LICENSE`, `NOTICE`, `CREDITS.md`, and packaged third-party notices                                                 |
| Icon and media            | Relevant human-authored/credited assets and representative captures of implemented content                          |
| Release channel and files | Preserve the selected release's actual stability channel and verified installable JAR                               |

Do not paste a repository manual as the listing description or imply every optional feature is universally tested. Keep required prerequisites visible before download. If a required library has no project on the selected host, describe its actual public source and verify the host's supported dependency representation; do not invent a provider project ID or substitute private bytes.

For a selected upload, use the already verified release artifact, its generated release notes, correct compatibility/dependency fields, and supported additional-file roles. Review moderation feedback and verify the resulting public file/checksum before any pack intake. Tokens stay outside tracked files; this repository currently automates GitHub publication only.

Check the provider’s current dependency, file, moderation, and disclosure controls at submission. Listing preparation does not establish approval or publication. Use the verified GitHub release bytes; never substitute a private candidate.

## Authorship and disclosures

The project combines AI-assisted code/text, human-authored code, writing, textures/models, and credited upstream work. Preserve those distinctions in any selected listing. Use accurate release-specific disclosures and asset provenance; neither rewriting prose nor preparing metadata changes authorship. [Credits](../../CREDITS.md) and [NOTICE](../../NOTICE) own attribution and license boundaries.
