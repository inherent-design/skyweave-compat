package design.inherent.skyweavecompat.rendering;

/** DH 3.5.0, on its own depth before the stock fog clamp. Foreign sources pass through. */
public final class IslandFog {
    private IslandFog() {}

    private static final String DECLARATION = "uniform float uFogVerticalScale;";
    private static final String APPLY = "fragColor.a = clamp(mixedFogThickness, 0.0, 1.0);";

    public static CharSequence adapt(CharSequence original) {
        var source = original.toString();
        if (!source.contains("getFarFogThickness(activeDistance)") || source.contains("uSkyweaveAir")
                || source.contains("uSkyweaveNear") || !unique(source, DECLARATION) || !unique(source, APPLY)
                || !unique(source, "uniform float uFarFogRange;") || !unique(source, "uniform float uFarFogDensity;")
                || !unique(source, "uniform int uFogFalloffType;")
                || !source.contains("vec3 vertexWorldPos = calcViewPosition(fragmentDepth, uInvMvmProj);")) return original;
        return source.replace(DECLARATION, DECLARATION + "\nuniform vec3 uSkyweaveAir;\nuniform float uSkyweaveNear;")
                .replace(APPLY, """
                        float elevation = vertexWorldPos.y;
                        float shift = uSkyweaveAir.x
                            + uSkyweaveAir.y * (smoothstep(8.0, 128.0, -elevation) - 0.4 * smoothstep(8.0, 128.0, elevation))
                            + uSkyweaveAir.z * (1.0 - smoothstep(36.0, 192.0, length(vertexWorldPos)));
                        float weight = clamp(mixedFogThickness, 0.0, 1.0);
                        // Start beyond the diagonal of the native view. Only the
                        // positive response may add haze before the far fog starts.
                        float reach = smoothstep(uSkyweaveNear, uSkyweaveNear + 192.0, length(vertexWorldPos.xz));
                        float layer = min(0.17, 0.36 * max(0.0, shift));
                        float range = clamp(uFarFogRange, 0.0, 1.0);
                        float haze = uSkyweaveNear > 0.0 && (uFogFalloffType == 0 || uFarFogDensity > 0.0)
                            ? layer * reach * range : 0.0;
                        mixedFogThickness += (shift * weight + haze * (1.0 - weight)) * (1.0 - weight);
                        """ + APPLY);
    }

    private static boolean unique(String source, String token) {
        return source.contains(token) && source.indexOf(token) == source.lastIndexOf(token);
    }
}
