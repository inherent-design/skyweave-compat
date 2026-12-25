#version 150

in vec3 Position;
in vec2 UV0;
uniform mat4 MirrorClip;
out vec2 aperture;
out vec3 fragmentPosition;

void main() {
    aperture = UV0;
    fragmentPosition = Position;
    gl_Position = MirrorClip * vec4(Position, 1.0);
    gl_Position.z -= 0.00000024 * gl_Position.w;
}
