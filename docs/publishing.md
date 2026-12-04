# Publishing

This guide prepares and verifies a release. Commit, push, tag, upload, and publication require the user's selection; a successful build grants none of them. Pack pins and client/server installation are separate operations.

## Prepare the release inputs

1. Select the source revision and `mod_version`. Reconcile installation requirements, defaults, migration notes, metadata, and [credits](../CREDITS.md) with that revision.
2. Run required build/tool checks and the affected native controls. Record exact artifacts, outcomes, and unrun limits in [verification](development/verification.md). Startup or background tests do not establish GPU output, gameplay, or sustained performance.
3. Resolve required libraries from their intended public source and verify the actual bytes. Use the [shared dependency procedure](#shared-settings-dependency); local candidate success is not public availability.
4. Generate the new changelog entry from the content commits, preserving the published suffix:

```sh
mise exec -- git-cliff --config cliff.toml --offline --no-exec \
  --tag v<version> v<previous-release>..HEAD --prepend CHANGELOG.md
```

Choose the previous published release explicitly; merged histories can make `--unreleased` include an older section. To refresh an unpublished entry, remove only that entry first. Review headings and the unchanged published suffix, then prepare the release commit using the [commit conventions](../CONTRIBUTING.md#commit-messages-and-release-history). Release bodies come from git-cliff's current-tag commits, not a second handwritten history.

## GitHub checked-artifact promotion

Main's `build.yml` tests and builds on Linux, Windows, and Intel macOS. The explicit `macos-15-intel` label keeps that runner independent of the ARM pool. Java/game recompilation is enabled for local and hosted builds: ModDevGradle's different `CI=true` default can otherwise change generated bridge methods despite identical mod source.

For an authorized release, push the prepared Main revision and wait for all checks to succeed. Tag that exact commit with `v<mod_version>`. The tag workflow promotes the retained Main outputs; it does not repeat compilation or the test matrix.

`tools/select_release_build.py` accepts only a completed successful `push` run of `build.yml` from this repository's Main branch at the tag commit. PR, dispatch, foreign-repository, different-commit, failed, or live runs cannot supply artifacts. All three named runner artifacts must be unique and unexpired. Selection rechecks the run attempt and exports immutable artifact IDs; download refuses digest mismatches.

Missing or expired artifacts require rerunning Main checks for the same commit, then the tag workflow. Upload replacement retains the workflow's own artifact semantics. There is no release-only rebuild or different-source fallback. Published files and their original evidence remain immutable.

`tools/release.py` verifies tag/version/checkout agreement and compares runtime and source JARs across the three runner directories. It creates the full tagged source ZIP and SHA-256/SHA-512 manifests, uploads five assets to a draft, and makes the initial prerelease public after uploads succeed. `--stage-only` performs local staging without GitHub publication. Its inputs belong in `build/ci/build-<runner>/`; `build/release` must not already exist. Do not delete another task's output to satisfy that precondition.

After publication, download all assets anonymously. Check both checksum manifests, API digests, JAR integrity, tagged source contents, and agreement with the selected Main artifacts. Send exact public URLs, digests, dependency requirements, defaults, and qualification limits to the pack owner. A public release does not update an installed instance.

The promotion design follows [re:form's checked-source workflow](https://github.com/mannie-exe/reform/blob/c0949217d24504bc62948a2271bb83dc888dc72d/.github/workflows/release.yml) and [GitHub's artifact-ID download contract](https://github.com/actions/download-artifact/blob/9000827ccba6bdab643e8b6fd33ac0654aef8333/README.md).

## Shared settings dependency

`gradle.properties` declares the exact re:form build version/hash, stable runtime floor/ceiling, and any explicitly selected development exception. The target module is `design.inherent:reform-neoforge-1.21.1`; its installable file is `reform-<version>-mc1.21.1-neoforge.jar`. The build uses an artifact-only public GitHub Ivy pattern. Do not bundle re:form classes or substitute its development core JAR; the game supplies serialization dependencies. [Dependency admission](development/dependencies.md) owns actual runtime contracts.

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
| Short description         | Optional terrain, gameplay, and rendering fixes for supported Minecraft mods                                        |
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

[Modrinth's content rules](https://modrinth.com/legal/rules) require clear descriptions and consistent metadata. [CurseForge's project submission guide](https://support.curseforge.com/support/solutions/articles/9000197241-creating-and-submitting-a-project) and [moderation policies](https://support.curseforge.com/support/solutions/articles/9000197279-moderation-policies) describe its listing, dependency, file, and review requirements. Check the host's current controls at submission rather than treating this preparation as approval.

## Authorship and disclosures

The project contains AI-assisted code/text alongside human-authored code, writing, textures/models, and credited upstream work. The owner identifies substantial human contributions as the project's basis for ordinary public submission; do not retain an assumption that the project is entirely AI-generated or automatically ineligible. Rewriting prose does not change implementation provenance.

Modrinth's [AI guidance](https://support.modrinth.com/en/articles/16551575-disclosure-and-usage-of-ai) allows projects with substantial human contributions in another portion, subject to honest disclosure. Use its [content-disclosure guidance](https://support.modrinth.com/en/articles/16567675-content-disclosures) for the actual selected release and listing, including code, text, and assets where applicable. Preserve human and third-party attribution; describe asset provenance accurately rather than copying a blanket code disclosure onto every asset. Provider review and actual publication remain separate from this documented preparation.
