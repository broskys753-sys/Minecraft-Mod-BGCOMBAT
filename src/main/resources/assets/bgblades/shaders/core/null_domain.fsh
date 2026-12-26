#version 150

// 0.146: what belongs to the wall of Null's domain (client/fx/NullVoidFx). colour = (seed, l, kind / 16, strength), Ult.x = time in ticks. Premultiplied.
// 5 a stretch of a crack.
// 0 the white wall (uv = round it, up it, in radians; l = how squarely it is seen); 1 the blow that cracks it (uv -1..1; l = its age 0..1);
// 2 a ring on the water (uv -1..1; l = its age); 3 a piece of the broken wall (uv 0..1; l = 0 white, 1 void); 4 the light where the wall meets the ground (uv.x round, uv.y across).
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;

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

float zig(float x, float k) {
    float i = floor(x);
    return mix(hash(vec2(i, k)), hash(vec2(i + 1.0, k)), x - i);
}

void main() {
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0 * 37.0, l = vertexColor.g, a = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec2 s = texCoord0;
    vec4 o = vec4(0.0);
    if (kind == 0) {
        float n = noise(vec2(cos(s.x), sin(s.x)) * 3.0 + vec2(s.y * 3.0, t * 0.01));
        vec3 c = mix(vec3(0.74, 0.80, 0.90), vec3(1.0), smoothstep(0.0, 0.75, l)) * (0.95 + 0.05 * n);
        c *= 0.90 + 0.10 * smoothstep(0.0, 0.9, s.y);
        o = vec4(c, 1.0);
    } else if (kind == 1) { // the blow itself: a flash, a thin ring that runs out over the wall, the crushed middle
        float r = length(s), an = atan(s.y, s.x), young = 1.0 - smoothstep(0.0, 0.16, l), R = 0.15 + 0.85 * smoothstep(0.0, 0.14, l);
        float flash = exp(-r * 5.0) * young + 0.5 * exp(-pow((r - R) / 0.03, 2.0)) * (1.0 - smoothstep(0.05, 0.14, l)) * (0.5 + 0.5 * noise(vec2(cos(an), sin(an)) * 4.0 + seed));
        float dent = 0.085 * (0.55 + 0.9 * noise(vec2(cos(an), sin(an)) * 2.3 + seed)), dark = smoothstep(dent, dent * 0.4, r) * 0.75 * (1.0 - smoothstep(0.5, 0.9, l));
        dark += 0.16 * exp(-r * 5.5) * (1.0 - smoothstep(0.4, 0.95, l));
        o = vec4(mix(vec3(0.05, 0.10, 0.22), vec3(0.45, 0.75, 1.0), young * 0.6) * dark + vec3(0.55, 0.82, 1.0) * flash, min(1.0, dark + flash * 0.7));
    } else if (kind == 2) {
        float r = length(s), an = atan(s.y, s.x), R = 0.12 + 0.76 * sqrt(l), wob = 0.045 * sin(an * 3.0 + seed + t * 0.05) + 0.030 * sin(an * 5.0 - seed * 2.0) + 0.05 * (noise(vec2(cos(an), sin(an)) * 2.5 + seed) - 0.5);
        float d = abs(r - R * (1.0 + wob)), w = 0.012 + 0.012 * l;
        float k = exp(-d * d / (w * w)) + 0.45 * exp(-pow((r - R * 0.72 * (1.0 - wob)) / w, 2.0)) + 0.12 * exp(-d * 12.0);
        k *= smoothstep(0.0, 0.07, l) * pow(1.0 - l, 1.3) * smoothstep(1.0, 0.9, r) * (0.6 + 0.4 * noise(vec2(an * 3.0, seed)));
        o = vec4(vec3(0.72, 0.88, 1.0) * k, k * 0.35);
    } else if (kind == 3) {
        vec2 e = min(s, 1.0 - s);
        float edge = smoothstep(0.09, 0.02, min(e.x, e.y));
        vec3 c = mix(vec3(0.95, 0.97, 1.0), vec3(0.03, 0.05, 0.08) + vec3(0.75, 0.85, 0.95) * smoothstep(0.58, 0.72, 0.65 * noise(vec2(s.x * 3.0 + seed, s.y * 1.2 + seed * 1.7)) + 0.35 * noise(s * 8.0 + seed)), l);
        o = vec4(mix(c, vec3(0.80, 0.93, 1.0), edge * 0.8), 1.0);
    } else if (kind == 4) {
        float k = pow(max(0.0, 1.0 - abs(s.y)), 2.0) * (0.7 + 0.3 * noise(vec2(s.x * 12.0, t * 0.3)));
        o = vec4(vec3(0.85, 0.94, 1.0) * k, k * 0.6);
    } else if (kind == 5) { // a stretch of a crack (uv.y across; l = its age; seed under a half: dark in the white wall, over: light in the dark)
        float x = s.y, core = smoothstep(0.72, 0.38, abs(x)), young = 1.0 - smoothstep(0.03, 0.22, l), n = noise(vec2(s.x * 14.0, x * 2.0 + seed));
        bool light = vertexColor.r > 0.5;
        // one lip in the shade, the other catching the light: it has depth
        vec3 deep = mix(vec3(0.03, 0.06, 0.15), vec3(0.16, 0.26, 0.46), 0.5 * n + 0.5 * smoothstep(-0.4, 0.4, x));
        vec3 c = mix(deep, vec3(0.42, 0.76, 1.0), young * (0.45 + 0.4 * n));
        if (light) c = mix(vec3(0.55, 0.80, 1.0), vec3(1.0), core);
        float lip = smoothstep(1.0, 0.62, abs(x)) * (x < 0.0 ? 0.42 : 0.15);
        float halo = (1.0 - abs(x)) * young * 0.5;
        o = vec4(c * core + (light ? vec3(0.30, 0.55, 0.85) : vec3(0.36, 0.44, 0.58)) * lip * (1.0 - core) + vec3(0.35, 0.70, 1.0) * halo * (1.0 - core), min(1.0, core + lip * (1.0 - core)));
    }
    fragColor = o * a;
    if (fragColor.a < 0.004 && dot(fragColor.rgb, fragColor.rgb) < 1e-5) discard;
}
