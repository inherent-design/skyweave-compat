package design.inherent.skyweavecompat.rendering;

/** GLA 1.3.0 advertises fine derivatives but rejects them in DH's GLSL 330 SSAO shader. */
public final class AmbientOcclusion {
    private AmbientOcclusion() {}

    public static CharSequence source(CharSequence source, String version) {
        if (version == null || !version.endsWith("(gla 1.3.0)")) return source;
        String shader = source.toString();
        if (!shader.startsWith("#version 330 core") || !shader.contains("GetSpiralOcclusion(")
                || !shader.contains("dFdxFine(viewPos.xyz)") || !shader.contains("dFdyFine(viewPos.xyz)")
                || !shader.contains("dFdx(viewPos.xyz)") || !shader.contains("dFdy(viewPos.xyz)")) return source;
        return shader.replace("#ifdef GL_ARB_derivative_control", "#if 0");
    }
}
