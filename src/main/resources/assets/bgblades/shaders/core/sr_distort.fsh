#version 150

// Seiran's energy wave: the picture behind it (Sampler0, a copy of the screen) seen through the wave, pushed about by
// its refraction map (Sampler1: RG = the push, A = how strong), a faint blue tint where it bends the most.
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec2 ScreenSize;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 d = texture(Sampler1, texCoord0);
    float s = d.a * vertexColor.a;
    if (s < 0.01) discard;
    vec2 push = (d.rg * 2.0 - 1.0) * s * 0.035;
    vec2 uv = clamp(gl_FragCoord.xy / ScreenSize + push, vec2(0.001), vec2(0.999));
    vec3 c = texture(Sampler0, uv).rgb;
    c = mix(c, c * vec3(0.85, 1.0, 1.15), s * 0.6);
    fragColor = vec4(c, clamp(s * 2.5, 0.0, 1.0));
}
