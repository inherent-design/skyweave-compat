/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.bootstrap;

import java.util.Map;
import java.util.Set;

/** Metadata-only policy shared by the early service and ordinary feature reporting. */
public final class GrassriseBackend {
    public static final String KEY = "grassrise.sodium_backend";
    public static final String STABLE = "0.8.13+mc1.21.1";
    public static final String BETA = "0.8.14-beta.3+mc1.21.1";
    public static final String RELEASE = "0.8.14+mc1.21.1";
    public static final String HOTFIX = "0.8.15+mc1.21.1";
    public static final String IRIS = "1.8.14-beta.1+mc1.21.1";
    public static final Map<String, String> DEPENDENCIES = Map.of(
            "minecraft", "1.21.1", "neoforge", "21.1.265",
            "grassrise_better_lighting", "2.0.0", "sodium", BETA);
    public static final String INTEGRATION = "dev.grassrise.neoforge.Integration";
    public static final String SHADER_INTEGRATION = "dev.grassrise.betterlighting.shader.ShaderIntegration";
    public static final String RUNTIME_GATE = "dev.grassrise.betterlighting.shader.RuntimeGate";
    public static final String EMITTER = "dev.grassrise.betterlighting.shader.mixin.BlockRendererMixin";

    public enum Mode { NONE, NATIVE, BETA }
    private GrassriseBackend() {}

    public static boolean nativePath(Map<String, String> versions) {
        return "2.0.0".equals(versions.get("grassrise_better_lighting")) && STABLE.equals(versions.get("sodium"));
    }

    public static boolean portedPath(String sodium) {
        return BETA.equals(sodium) || RELEASE.equals(sodium) || HOTFIX.equals(sodium);
    }

    public static Mode select(boolean client, boolean enabled, Map<String, String> versions) {
        if (!client || !enabled) return Mode.NONE;
        if (nativePath(versions)) return Mode.NATIVE;
        if (!versions.keySet().containsAll(DEPENDENCIES.keySet())) return Mode.NONE;
        for (var dependency : new java.util.TreeMap<>(DEPENDENCIES).entrySet())
            if (!(dependency.getKey().equals("sodium") ? portedPath(versions.get("sodium"))
                    : dependency.getValue().equals(versions.get(dependency.getKey()))))
                throw new IllegalStateException("Cannot enable " + KEY + ": " + dependency.getKey()
                        + " requires " + dependency.getValue() + (dependency.getKey().equals("sodium") ? " or " + RELEASE + " or " + HOTFIX : "")
                        + ", installed " + versions.get(dependency.getKey())
                        + ". Disable " + KEY + " in " + StartupSnapshot.FILE + " to retain native behavior.");
        return Mode.BETA;
    }

    public static Set<String> targets(Mode mode, String iris) {
        if (mode != Mode.BETA) return Set.of();
        return IRIS.equals(iris) ? Set.of(INTEGRATION, SHADER_INTEGRATION, RUNTIME_GATE, EMITTER) : Set.of(INTEGRATION);
    }
}
