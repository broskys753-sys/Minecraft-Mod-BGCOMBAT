#version 150

// 0.173: Muichiro's M1s (client/fx/MuichiroFx), after the user's "Video Project 30.mp4": green strokes of a brush with a hot heart and black fibres,
// their grey after-image, the small yellow spark of a blow (0.174), the cut in the ground.
// colour = (seed, life 0..1, kind / 16, strength). Colours go out premultiplied: alpha 0 = pure light. Ult.x = the time in ticks.
// kinds: 0 stroke, 1 after-image (uv.x along it 0 tail .. 1 head, uv.y = across 0..1 + 2 * (length * 4)), 2 star, 3 stroke white-hot at first (0.175: the cut of the dash),
// 4 line of light, 5 ember, 6 green mote, 7 white dash, 8 cut in the ground (uv.x = blocks along it, uv.y across, strength = how far along 0..1), 9 light on the ground, 10 mist,
// 0.175: 11 blue ring and its light, 12 blue speck, 13 white stroke of a brush (uv as 0)
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;

out vec4 fragColor;

const float FULL = 6.2831853;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float grain(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float ss(float a, float b, float x) {
    float t = clamp((x - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

vec4 stroke(float u, float v, float len, float seed, float k, float heat) {
    float x = u * len, s = seed * 37.0;
    // a crescent: a long pointed tail, a short pointed head, the outer edge clean and the inner one torn
    float wide = pow(ss(0.0, 0.62, u), 0.75) * pow(1.0 - ss(0.80, 1.0, u), 0.6);
    float fine = grain(vec2(x * 1.5 + s, v * 46.0 + s)), hair = grain(vec2(x * 3.2 - s, v * 95.0)), bold = grain(vec2(x * 0.75 + s, v * 17.0 - s));
    float fibre = fine * 0.45 + hair * 0.2 + bold * 0.35;
    float in0 = mix(0.97, 0.06, wide) + (fibre - 0.5) * 0.42 * (0.35 + wide), out0 = 0.985 - 0.05 * (1.0 - wide) - 0.05 * fine;
    float h = min((v - in0) * 2.6, (out0 - v) * 9.0);
    h -= max(0.0, k - 0.18) * (0.35 + 1.9 * fibre); // (it wears away fibre by fibre)
    h -= 0.35 * (1.0 - ss(0.0, 0.05, u));
    float e = max(fwidth(h), 0.02), a = ss(-e, e, h);
    if (a <= 0.003) return vec4(0.0);
    float hot = clamp(h * 0.95 + 0.50 * sin(3.14159 * clamp(u * 1.1, 0.0, 1.0)) * ss(0.25, 0.75, v) - 0.42 * (fibre - 0.25) - k * 0.8 + heat * (1.0 - ss(0.12, 0.50, k)), 0.0, 1.3);
    vec3 c = mix(vec3(0.03, 0.42, 0.09), vec3(0.20, 0.86, 0.20), ss(0.02, 0.22, hot));
    c = mix(c, vec3(0.52, 1.00, 0.36), ss(0.24, 0.48, hot));
    c = mix(c, vec3(0.90, 1.00, 0.62), ss(0.52, 0.80, hot));
    c = mix(c, vec3(1.00, 1.00, 0.93), ss(0.84, 1.08, hot));
    float ink = ss(0.66, 0.76, 0.75 * grain(vec2(x * 0.62 - s, v * 24.0 + s)) + 0.25 * grain(vec2(x * 2.1 + s, v * 70.0))) * ss(0.85, 0.45, v) * ss(0.0, 0.10, h);
    c = mix(c, vec3(0.01, 0.06, 0.03), ink * 0.86 * (1.0 - 0.8 * min(1.0, heat) * (1.0 - ss(0.12, 0.45, k))));
    return vec4(c * a, a * 0.94);
}

// white, blue where it thins out; dry bristles, worn away from its beginning
vec4 brush(float u, float v, float len, float seed, float k) {
    float x = u * len, s = seed * 37.0, wide = pow(ss(0.0, 0.35, u), 0.7) * (0.45 + 0.55 * ss(1.0, 0.6, u));
    float fibre = grain(vec2(x * 1.1 + s, v * 13.0 + s)) * 0.6 + grain(vec2(x * 2.6 - s, v * 34.0)) * 0.4;
    float h = (wide * 0.5 - abs(v - 0.5)) * 2.4 - 0.22 * fibre - max(0.0, k - 0.15) * (0.4 + 1.3 * fibre + 0.6 * (1.0 - u));
    float e = max(fwidth(h), 0.02), a = ss(-e, e, h);
    return vec4(mix(vec3(0.45, 0.78, 1.0), vec3(1.0), ss(0.0, 0.16, h)) * a, a * 0.92);
}

vec4 ghost(float u, float v, float len, float seed, float k) {
    float x = u * len, s = seed * 37.0, wide = pow(ss(0.0, 0.5, u), 0.7) * pow(1.0 - ss(0.72, 1.0, u), 0.7);
    float fibre = grain(vec2(x * 0.5 + s, v * 30.0 + s)) * 0.6 + grain(vec2(x * 0.9, v * 64.0 - s)) * 0.4;
    float h = min((v - mix(0.95, 0.05, wide)) * 2.2, (1.0 - v) * 7.0) - 0.30 * fibre;
    float a = ss(0.0, 0.45, h) * (0.25 + 0.75 * fibre) * 0.62 * (1.0 - ss(0.25, 1.0, k)) * ss(0.0, 0.10, k);
    return vec4(vec3(0.86, 0.90, 0.88) * a, a);
}

// 0.174: yellow, white at the heart (nothing orange, nothing red: the user's wish)
vec4 fire(float h, float aa) {
    float e = clamp(aa, 0.01, 0.12);
    vec3 c = mix(vec3(0.96, 0.78, 0.12), vec3(1.0, 0.88, 0.26), ss(-e, e, h - 0.10));
    c = mix(c, vec3(1.0, 0.96, 0.60), ss(-e, e, h - 0.30));
    c = mix(c, vec3(1.0, 1.0, 0.95), ss(-e, e, h - 0.60));
    float a = ss(-e, e, h);
    return vec4(c * a, a * 0.95);
}

float spikes(vec2 p, float seed, int n, float len0, float len1, float wide) {
    float best = -1.0;
    for (int i = 0; i < n; i++) {
        float f = float(i), g = (f + 0.75 * hash(vec2(f, seed * 91.0))) / float(n) * FULL, l = mix(len0, len1, pow(hash(vec2(seed * 53.0, f)), 1.6));
        vec2 d = vec2(cos(g), sin(g));
        float on = dot(p, d), off = abs(dot(p, vec2(-d.y, d.x)));
        if (on > 0.0) best = max(best, 1.0 - on / l - off / (wide * (0.6 + hash(vec2(f, seed * 17.0)))));
    }
    return best;
}

void main() {
    vec2 uv = texCoord0;
    float seed = vertexColor.r, k = vertexColor.g, al = vertexColor.a;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec4 o = vec4(0.0);
    if (kind <= 1 || kind == 3 || kind == 13) {
        float n = floor(uv.y * 0.5), v = uv.y - 2.0 * n, len = n * 0.25;
        o = kind == 13 ? brush(uv.x, v, len, seed, k) : kind == 1 ? ghost(uv.x, v, len, seed, k) : stroke(uv.x, v, len, seed, k, kind == 3 ? 0.9 : 0.0);
    } else if (kind == 2) {
        // the star of a blow: ragged, wider than high, gone in a few ticks
        float left = 1.0 - ss(0.40, 1.0, k), grow = (0.55 + 0.45 * ss(0.0, 0.18, k)) * (0.25 + 0.75 * left);
        vec2 p = uv / grow;
        float r = length(p), h = max(0.62 - r * 1.75, spikes(p, seed, 13, 0.30, 0.98, 0.20) * 0.8) - (1.0 - left) * 0.25 * grain(uv * 9.0 + seed * 40.0);
        o = fire(h, fwidth(h));
        o.rgb += vec3(0.42, 0.34, 0.06) * pow(max(0.0, 1.0 - length(uv)), 2.0) * 0.55 * left;
    } else if (kind == 4) {
        // yellow; it comes apart into beads
        float off = abs(uv.y * 2.0 - 1.0), body = ss(1.0, 0.25, off) * ss(0.0, 0.10, uv.x) * ss(1.0, 0.90, uv.x);
        body *= 1.0 - ss(0.45, 0.95, k) * ss(0.35, 0.60, grain(vec2(uv.x * 34.0, seed * 60.0)));
        vec3 c = vec3(1.0, 0.88, 0.30);
        c = mix(c, vec3(1.0, 0.97, 0.66), ss(0.35, 0.0, off) * (1.0 - ss(0.2, 0.6, k)));
        float a = body * (1.0 - ss(0.85, 1.0, k));
        o = vec4(c * a, a * 0.88);
    } else if (kind == 5 || kind == 6) {
        float r = length(uv), a = ss(1.0, 0.55, r);
        vec3 c = kind == 5 ? mix(vec3(1.0, 0.95, 0.55), vec3(1.0, 0.84, 0.22), ss(0.1, 0.7, k)) : mix(vec3(0.35, 1.0, 0.45), vec3(0.10, 0.75, 0.32), seed);
        a *= (1.0 - ss(0.6, 1.0, k)) * (kind == 6 ? 0.55 + 0.45 * sin(Ult.x * 0.9 + seed * 60.0) : 1.0) * ss(0.0, 0.05, k);
        o = vec4(c * a, a * 0.80);
    } else if (kind == 7) {
        float a = ss(1.0, 0.4, abs(uv.y * 2.0 - 1.0)) * ss(0.0, 0.3, uv.x) * ss(1.0, 0.7, uv.x) * ss(0.0, 0.15, k) * (1.0 - ss(0.55, 1.0, k));
        o = vec4(vec3(0.92, 1.0, 0.95) * a, a * 0.7);
    } else if (kind == 8) {
        // a slit, dark; hot and white where the blade has just been, then green, longest at its far end
        float t = al, x = uv.x, off = abs(uv.y - 0.5) * 2.0, ends = ss(0.0, 0.10, t) * ss(1.0, 0.93, t);
        float rag = 0.65 + 0.7 * grain(vec2(x * 11.0, seed * 30.0)) - 0.25 * grain(vec2(x * 37.0, seed * 70.0));
        float slit = 0.17 * ends * rag, e = max(fwidth(off), 0.03), gone = 1.0 - ss(0.72, 1.0, k);
        float dark = ss(slit + e, slit - e, off), dust = ss(slit * 2.6 + 0.05, slit, off) * ss(0.35, 0.7, grain(vec2(x * 23.0, uv.y * 8.0 + seed * 9.0)));
        float fresh = 1.0 - ss(0.0, 0.10, k), hot = clamp(ss(0.25, 0.95, t + 0.12 * grain(vec2(x * 3.0, seed))) * (1.0 - 0.55 * ss(0.1, 0.8, k)) + fresh, 0.0, 1.0) * ends;
        float core = ss(slit * 0.75 + e, 0.0, off) * hot, glow = exp(-off * 4.5) * hot * 0.50 * ss(1.0, 0.7, off);
        vec3 light = mix(vec3(0.06, 0.95, 0.42), vec3(0.88, 1.0, 0.80), fresh * 0.8 + 0.25 * core * hot);
        float a = max(dark * 0.88, dust * 0.30) * gone;
        o = vec4(vec3(0.015, 0.03, 0.025) * a + light * (core * 0.95 + glow) * gone, a * (1.0 - core * 0.6));
    } else if (kind == 9) {
        // the blow lights the ground: white, green at its edge, swept fibres
        float r = length(uv), sweep = grain(vec2(atan(uv.y, uv.x) * 3.0 + seed * 20.0, r * 9.0)), h = (1.0 - r) * 1.5 - 0.6 * sweep - 0.9 * ss(0.25, 1.0, k);
        float a = ss(0.0, 0.5, h);
        vec3 c = mix(vec3(0.16, 0.85, 0.25), vec3(0.86, 1.0, 0.80), ss(0.25, 0.75, h));
        o = vec4(c * a * al, a * al * 0.45);
        al = 1.0;
    } else if (kind == 11) {
        // two thin blue lines round a soft light, the ring open where it has faded
        float r = length(uv), g = atan(uv.y, uv.x), left = 1.0 - ss(0.35, 1.0, k), px = fwidth(r);
        float open = ss(0.25, 0.55, grain(vec2(g * 1.3 + seed * 20.0, 3.0)) + 0.55 * left - 0.2);
        float ring = ss(0.018 + px, 0.0, abs(r - 0.93)) + 0.8 * ss(0.012 + px, 0.0, abs(r - 0.87)), halo = exp(-abs(r - 0.90) * 22.0) * 0.35;
        float cloud = pow(max(0.0, 1.0 - r * 1.15), 1.6) * (0.55 + 0.6 * grain(uv * 3.0 + seed * 30.0)) * (1.0 - ss(0.0, 0.85, k));
        vec3 c = (vec3(0.16, 0.42, 1.0) * halo + mix(vec3(0.16, 0.42, 1.0), vec3(0.75, 0.90, 1.0), 0.45) * ring) * open * left + mix(vec3(0.10, 0.42, 1.0), vec3(0.65, 0.92, 1.0), cloud) * cloud * 0.9;
        o = vec4(c * ss(1.0, 0.985, r), (ring * open * left * 0.7 + cloud * 0.35) * ss(1.0, 0.985, r));
    } else if (kind == 12) {
        float a = ss(1.0, 0.45, length(uv)) * (1.0 - ss(0.5, 1.0, k));
        o = vec4(mix(vec3(0.35, 0.70, 1.0), vec3(0.9, 0.97, 1.0), seed) * a, a * 0.6);
    } else {
        float r = length(uv), n = grain(uv * 2.2 + seed * 40.0) * 0.6 + grain(uv * 5.0 - seed * 20.0 + Ult.x * 0.02) * 0.4;
        float a = ss(0.0, 0.7, 1.0 - r - 0.45 * n) * 0.34 * ss(0.0, 0.15, k) * (1.0 - ss(0.3, 1.0, k));
        o = vec4(mix(vec3(0.62, 0.95, 0.74), vec3(0.85, 0.92, 0.88), n) * a, a);
    }
    if (kind == 8) al = 1.0;
    o *= al;
    if (max(max(o.r, o.g), max(o.b, o.a)) < 0.004) discard;
    fragColor = o;
}
