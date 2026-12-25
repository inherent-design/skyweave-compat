#version 150

in vec2 aperture;
in vec3 fragmentPosition;
uniform sampler2D Reflection;
uniform sampler2D SceneDepth;
uniform mat4 MirrorClip;
uniform vec3 Normal;
uniform vec3 Drift;
uniform int Bounce;
uniform int LastBounce;
out vec4 fragColor;

void main() {
    // The shader pack can jitter the backing depth relative to our unjittered pane.
    // Cover subpixel motion without growing the silhouette. Cap the correction
    // at about 1/64 block for the main camera (near = 0.05). Child cameras have a moving near plane.
    float jitter = min(0.75 * fwidth(gl_FragCoord.z), 0.00075 * gl_FragCoord.w * gl_FragCoord.w);
    // With perspective depth, (1-z)/distance is the local depth slope
    // times (1-distance/far). Keep the pull below 1/512 block.
    float childBias = (1.0 - gl_FragCoord.z) * gl_FragCoord.w / 512.0;
    gl_FragDepth = max(0.0, gl_FragCoord.z - (Bounce <= 0 ? jitter : childBias));
    if (Bounce < 0) {
        vec3 ray = reflect(normalize(fragmentPosition), Normal);
        for (int i = 1; i <= 40; ++i) {
            float travel = .035 * float(i * i);
            vec4 p = MirrorClip * vec4(fragmentPosition + ray * travel, 1.0);
            if (p.w <= 0.0) discard;
            vec3 uv = p.xyz / p.w * .5 + .5;
            if (any(lessThanEqual(uv, vec3(0))) || any(greaterThanEqual(uv, vec3(1)))) discard;
            float surface = texture(SceneDepth, uv.xy).r;
            if (uv.z >= surface) {
                if (uv.z - surface > .004 / p.w) discard;
                fragColor = vec4(texture(Reflection, uv.xy).rgb, 1.0);
                return;
            }
        }
        discard;
    }
    vec2 inset = .5 / vec2(textureSize(Reflection, 0));
    vec2 uv = clamp(aperture, inset, 1.0 - inset);
    // One inverse projection step. Retain the unwarped sample at disocclusions,
    // outside the old image, and across large eye jumps.
    vec2 delta = Drift.xy + aperture * Drift.z;
    float shift = max(abs(delta.x), abs(delta.y));
    if (shift > 0.00001 && shift < 0.18) {
        float z = texture(SceneDepth, uv).r;
        vec2 previous = uv + delta * z;
        if (all(greaterThanEqual(previous, inset)) && all(lessThanEqual(previous, 1.0 - inset))) {
            float difference = abs(texture(SceneDepth, previous).r - z);
            float trust = (1.0 - smoothstep(0.03, 0.14, difference)) * (1.0 - smoothstep(0.10, 0.18, shift));
            uv = mix(uv, previous, trust);
        }
    }
    vec3 rgb = texture(Reflection, uv).rgb;
    if (Bounce > 0) {
        // Composite deepest first. Each additional pane filters the accumulated image once.
        vec2 cell = floor(aperture * vec2(textureSize(Reflection, 0)));
        float noise = fract(52.982 * fract(dot(cell, vec2(.06711056,.00583715)) + float(Bounce)*.137));
        // The cached child has already passed through the deeper panes.
        // Successive ratios multiply to 1 - (bounce / last)^2. The last
        // image has no red or blue, even after grain on its way back out.
        float last = float(max(LastBounce, Bounce));
        float stepIndex = float(Bounce);
        float previous = stepIndex - 1.0;
        float keep = (last * last - stepIndex * stepIndex) / (last * last - previous * previous);
        float luminance = dot(rgb, vec3(.2126, .7152, .0722));
        float grain = (noise - .5) * .03;
        rgb.g = mix(rgb.g, luminance, 1.0 - keep) * .94 + grain;
        rgb.rb *= keep * (vec2(.87, .90) + grain);
    }
    fragColor = vec4(max(rgb,vec3(0)), 1.0);
}
