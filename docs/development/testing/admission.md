# Minimum installation and admission

[Testing overview](../testing.md)

Case arguments below are fragments unless a full invocation is shown. Run from the repository root, use the named runner’s actual `--help`, and supply the exact product, probe, provider, and owned-output inputs. These recipes describe what a fixture exercises; [verification](../verification.md) records what was actually run.

## Minimum installation

With `tools/startup_probe.py`, `--scenario standalone --extra-mod <reform.jar>` checks the base installation. Adding `--reform-metadata-version <listed-version>` changes only the copied library's metadata. The runner accepts the explicit spellings listed by `--help`, not arbitrary version strings. Compare those available controls with `reform_minimum`/`reform_maximum` and any reviewed private exception in `gradle.properties`; a historical spelling does not establish the current floor or upper boundary. If a required control is absent, extend and check that fixture explicitly or use the actual selected artifacts. It preserves the input JAR and all copied bytecode; a metadata control does not qualify a different upstream binary. Actual older and private library artifacts require their own loader/early-guard controls. `--scenario unsupported-disabled` checks future optional metadata with all hooks off. `--scenario unsupported-enabled --enable <feature-key>` selects one refusal owner; `distant_horizons.world_cache` checks DH before any cache hook resolves. The runner uses the exact NeoForge baseline from `gradle.properties`.
