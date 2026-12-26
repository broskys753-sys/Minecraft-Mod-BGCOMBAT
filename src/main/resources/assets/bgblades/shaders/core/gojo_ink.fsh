#version 150
// 0.85: the last blow of Gojo's Z. Ult = (what, ticks since it began, how far the bodies reach, width / height).
// what 0: the two of them in black on white, torn sideways; 1: only scraps of them left; 2: white strokes over the picture.
uniform sampler2D Sampler0;
uniform vec4 Ult;
in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float body(vec2 uv) {
    float far = 0.05 / max(1.0 - texture(Sampler0, clamp(uv, 0.001, 0.999)).r, 1e-5);
    return 1.0 - step(Ult.z, far);
}

// a stroke of the brush along y = at + slope x, thick at 'c', running out
float stroke(vec2 p, float at, float slope, float thick, float c, float len, float seed) {
    float w = thick * (1.0 - pow(clamp(abs(p.x - c) / len, 0.0, 1.0), 2.5)) * (0.75 + 0.5 * noise(vec2(p.x * 5.0, seed)));
    return smoothstep(0.006, -0.006, abs(p.y - at - slope * p.x) - w - 0.006 * noise(vec2(p.x * 60.0, seed + 3.0)) * step(0.001, w)) * step(0.001, w);
}

float hoop(vec2 p, vec2 c, float r, float thick, float from, float to, float seed) {
    vec2 d = p - c;
    float g = atan(d.y, d.x), k = (g - from) / (to - from);
    float w = thick * smoothstep(0.0, 0.35, k) * smoothstep(1.0, 0.65, k);
    return smoothstep(0.006, -0.006, abs(length(d) - r) - w * (0.8 + 0.4 * noise(vec2(g * 7.0, seed)))) * step(0.002, w);
}

void main() {
    vec2 uv = texCoord0;
    vec2 p = (uv - 0.5) * vec2(Ult.w, 1.0);
    if (Ult.x < 1.5) {
        // each line of it pulled aside a little, more at the edges of what moves
        float tear = (noise(vec2(uv.y * 95.0, 3.0)) - 0.5) * 0.035 + (noise(vec2(uv.y * 260.0, 7.0)) - 0.5) * 0.02;
        float b = body(uv + vec2(tear, 0.0));
        float scraps = step(0.60 + 0.06 * Ult.y, noise(p * vec2(5.0, 7.0) + 11.0) * 0.72 + 0.28 * noise(p * vec2(26.0, 40.0)));
        b = Ult.x < 0.5 ? max(b, step(0.80, noise(p * vec2(7.0, 9.0) + 40.0) * 0.8 + 0.2 * noise(p * 50.0)) * step(0.02, abs(p.x))) : b * scraps;
        fragColor = vec4(vec3(mix(0.985, 0.01, b)), 1.0);
        return;
    }
    float t = Ult.y, a = 0.0;
    if (t < 1.6) {
        a = max(hoop(p, vec2(-0.05, 0.02), 0.40, 0.045, -0.9, 1.6, 1.0), hoop(p, vec2(0.02, 0.0), 0.47, 0.030, 1.9, 3.1, 5.0));
        a = max(a, hoop(p, vec2(0.0, 0.0), 0.44, 0.02, -2.9, -1.6, 8.0));
    } else {
        float k = clamp((t - 1.6) / 2.4, 0.0, 1.0), thin = 1.0 - k;
        a = stroke(p, 0.06, 0.03, 0.052 * thin * thin + 0.004, -0.1 + 0.3 * k, 1.1, 2.0);
        a = max(a, stroke(p.yx, 0.27 - 0.1 * k, -0.05, 0.062 * thin * thin, 0.0, 0.62, 4.0));
        a = max(a, hoop(p, vec2(0.05, -0.25), 0.85, 0.05 * thin, 1.7, 3.0, 6.0));
    }
    if (a < 0.01) discard;
    fragColor = vec4(vec3(0.97, 0.985, 1.0), a * vertexColor.a);
}
