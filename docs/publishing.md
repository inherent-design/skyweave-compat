# Publishing

The Main check workflow builds and tests on Linux, Windows and Intel macOS. Native Apple Silicon checks are recorded separately. The explicit `macos-15-intel` [runner label](https://docs.github.com/en/actions/reference/runners/github-hosted-runners) keeps the matrix independent of the ARM runner pool. A separate `v<mod_version>` tag workflow promotes the checked artifacts; it does not compile or repeat the test matrix. It publishes an initial prerelease only after the binary and source JARs from all three runners match byte for byte. The release includes a complete source ZIP and SHA-256/ SHA-512 manifests. A draft becomes public after asset uploads succeed.

Main branch pushes run validation without publishing a release. Documentation and CI changes need no version bump or tag when they do not change product bytes. Published files and release evidence remain immutable. Each tag uses the workflow present at its selected commit; historical release runs retain their original procedure.

Push the release preparation commit to Main and wait for its checks to succeed before tagging that exact commit. The tag workflow selects only a completed, successful `push` run of `build.yml` from this repository's Main branch at the tag commit. A pull-request, dispatch, foreign-repository, different-commit, failed, or still-running build cannot supply release inputs. All three named build artifacts must be present, unique, and unexpired. Selection rechecks the successful run attempt before exporting its immutable artifact IDs. The download action consumes those IDs and refuses a digest mismatch; a later rerun cannot substitute newly uploaded artifacts by name. If the selected artifacts disappear, the release fails instead of rebuilding or choosing another commit.

If no qualifying run exists, finish or rerun that commit's Main checks, then rerun the tag workflow. Expired or deleted artifacts likewise require rerunning Main checks; the upload step replaces that run's artifact names. There is no release-only fallback build. Cross-platform equality, tag/version/source checks, checksums, source archives, and git-cliff release bodies retain their existing owners in `tools/release.py`.

This follows [re:form's checked-source promotion workflow](https://github.com/mannie-exe/reform/blob/c0949217d24504bc62948a2271bb83dc888dc72d/.github/workflows/release.yml), adapted to Compat's three-platform artifact layout and existing public prerelease policy. [GitHub's artifact-ID download contract](https://github.com/actions/download-artifact/blob/9000827ccba6bdab643e8b6fd33ac0654aef8333/README.md#download-artifacts-by-id) preserves each named directory when downloading the three selected artifacts.

The build explicitly enables Minecraft recompilation for both local and hosted checks. ModDevGradle otherwise switches to a different game ABI when `CI=true`, which can change generated bridge methods in mod classes. Keep this pipeline choice explicit; matching mod source alone does not establish matching compiler inputs. Preserve both variants while investigating a reproducibility discrepancy.

Update `mod_version`, release notes and verification evidence before tagging. After the content commit, use the pinned tool to prepend only the new entry: `mise exec -- git-cliff --config cliff.toml --offline --no-exec --tag v<version> v<previous-release>..HEAD --prepend CHANGELOG.md`. Select the previous published release explicitly; merged release histories can make `--unreleased` include an older release section. When refreshing an unpublished entry, remove only that entry first. Review the generated headings and verify that the published suffix remains byte-exact, then commit as `chore(release): prepare <version>`. Do not regenerate historical entries wholesale. CI checks the supported Conventional Commit types and real-history generation. The release script generates only the current tag's body with git-cliff `--current`; it does not publish the full changelog or a handwritten release body. Never overwrite published release files. The release script accepts `--stage-only` to validate and stage downloaded CI artifacts without calling GitHub releases. Download CI artifacts into `build/ci/build-<runner>/` before staging; `build/release` must not already exist. The tag must resolve to the checked-out commit. No automatic Modrinth upload is configured.

Pending native client checks must remain explicit in release notes and verification. Background checks do not establish GPU or gameplay rendering behavior.

## Shared settings dependency

Compat builds against the exact `design.inherent:reform-neoforge-1.21.1` version in `gradle.properties`; its `reform_minimum` separately declares the stable runtime floor. Its portable build resolves the combined release JAR through the artifact-only GitHub Ivy pattern declared in `build.gradle`. The module name identifies the target; the installable filename remains `reform-<version>-mc1.21.1-neoforge.jar`. [Dependency admission](development/dependencies.md) owns the stable API-family range and exact development-candidate exception. The game supplies the serialization dependencies; do not bundle re:form classes or its development core JAR. Gradle and packaged development metadata must agree with the qualified build artifact. The modpack continues selecting one exact qualified library on both sides.

An explicit `-Preform_repository=<staged-maven-repository>` selects an owned development candidate. Update `reform_version` and `reform_sha256` together from the immutable handoff; `verifyUpstream` checks the actual resolved bytes. Keep machine-local paths out of tracked configuration and release CI. Before publication, verify a clean consumer checkout against the intended immutable release filename and compare its digest. A local mirror verifies resolution mechanics and candidate bytes; it does not prove public release availability. Publish re:form before a Compat release that requires it, then update the modpack's two-sided dependency set. No build or local candidate test authorizes publication or personal-instance rollout.

Run `python3 tools/reform_resolution_probe.py --public --library <downloaded-release.jar> --output build/reform-resolution.json` after committing consumer inputs. It extracts that committed revision, asserts the configured public release repository and absence of a development override, then verifies the actual resolved coordinate and digest without a local mirror. Compare the downloaded JAR with the published checksum too. Omitting `--public` retains the loopback fixture for unpublished trials; it verifies resolver mechanics, not public availability. For an uncommitted local adoption, also pass `--working-tree`: the receipt identifies the selected nonignored source snapshot and its build inputs, including new sources and excluding deleted files. This selection is refused with `--public`. Gradle may normalize a cache filename; compare the configured immutable release path and bytes instead of equating that cache name with the published filename.

When updating re:form, review its actual source/API delta and the affected Compat consumers. Qualify changed format/validation boundaries, paired generation/shape review, native callbacks, live policy effects, retained drafts/results, keybindings, or operator/search lifetimes as relevant. Retain exact carry evidence for unchanged consumers instead of repeating an unrelated matrix. Keep canonical domain definitions and feature gates with Compat. The [configuration development guide](development/configuration.md) owns the bindings; [verification](development/verification.md) records exact qualified artifacts and limits.

## Modrinth selections

Modrinth publication is deferred. Use these fields if publication is approved:

| Field        | Selection                                                                               |
| ------------ | --------------------------------------------------------------------------------------- |
| Project type | Mod                                                                                     |
| Name         | Skyweave: Compatibility Patches                                                         |
| Slug         | `skyweave-compat`                                                                       |
| Summary      | Optional terrain, gameplay, and rendering adaptations with independent startup switches |
| Category     | World Generation; Utility as an optional second category                                |
| Environment  | Required on client and server for the expanded preset                                   |
| License      | Apache-2.0 AND LGPL-3.0-only AND MIT; see NOTICE                                        |
| Source       | `https://github.com/mannie-exe/skyweave-compat`                                         |
| Issues       | `https://github.com/mannie-exe/skyweave-compat/issues`                                  |
| Description  | README installation, placement and configuration sections                               |

For an approved prerelease submission, select **Beta** and the Minecraft version and loader declared by the selected artifact. Upload `skyweave-compat-<version>-mc1.21.1-neoforge.jar` as the primary file. Declare all integrated content mods optional, including Sky Archipelago. Use the [configuration matrix](configuration.md#adaptation-switches) for supported versions and multi-mod requirements instead of maintaining another dependency list.

Sky Villages declares Architectury API as its own required dependency. Its 13.0.12 release is the tested runtime. Do not upload dependency JARs or the test fixture. Install the same Skyweave: Compatibility Patches version and applicable integrations on client and server. Check client-only mixins and server startup before distributing an update.

## Upload process

1. After publication eligibility is resolved, create the draft project and fill the fields above. Use the README's player-facing sections for its description, with working project links.
2. Upload the tested GitHub release binary, select the exact dependency versions, and paste the matching release notes. A human-created project icon can be added.
3. Review the draft and submit it for moderation when ready.
4. Download the published primary file and compare its SHA-512 with the release manifest before referencing it in a pack.

For future automation, use a scoped repository-secret token and upload the tested release artifact through the version API. Keep tokens outside tracked files. These instructions describe publication; they do not establish moderation approval.

References: [project creation](https://docs.modrinth.com/api/operations/createproject/), [version uploads](https://docs.modrinth.com/api/operations/createversion/), [environment selections](https://modrinth.com/news/article/new-environments/).

## Authorship and publication eligibility

The implementation and documentation contain AI-generated contributions. There is no runtime AI functionality or AI-generated artwork. Preserve accurate code and text disclosures; rewriting documentation does not alter implementation provenance.

Modrinth's [content rules](https://modrinth.com/legal/rules), checked 2026-10-25, restrict public projects primarily composed of generated content. Publication eligibility remains unresolved and must be settled before submission. Disclosure alone is not approval. See the [disclosure guidance](https://support.modrinth.com/en/articles/16567675-content-disclosures).
