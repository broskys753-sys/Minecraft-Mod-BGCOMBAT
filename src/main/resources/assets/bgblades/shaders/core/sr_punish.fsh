#version 150

#moj_import <bgblades:sr_light.glsl>

// 0.74: the pictures of the first ability of Seiran's ultimate (client/fx/SrPunishFx). Colours go out premultiplied:
// alpha 0 = pure light. Ult = (which picture, the tick, two knobs); the vertex colour is a tint, its alpha the strength.
// Pictures over the whole screen: uv from the middle of what is going on, y one = half the screen.
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;
uniform sampler2D Sampler0;

out vec4 fragColor;

const float PI = 3.14159265;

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

float fbm(vec2 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        s += a * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p;
        a *= 0.5;
    }
    return s;
}

float ramp(float a, float b, float t) {
    return clamp((t - a) / (b - a), 0.0, 1.0);
}

// noise round a circle, without a seam
float round_(float a, float n, float seed) {
    return noise(vec2(cos(a), sin(a)) * n + vec2(seed * 7.3 + 40.0, seed * 3.1 + 40.0));
}

// hairs running out from the middle: how strong the one at this angle is
float hairs(float a, float seed) {
    return round_(a, 9.0, seed) * 0.5 + round_(a, 26.0, seed + 3.0) * 0.32 + round_(a, 70.0, seed + 5.0) * 0.18;
}

float ink(float x) {
    float w = max(fwidth(x), 0.002);
    return smoothstep(-w, w, x);
}

vec3 heat(float h, float kind) {
    vec3 a = vec3(0.22, 0.015, 0.0), b = vec3(1.0, 0.30, 0.02), c = vec3(1.0, 0.72, 0.22), d = vec3(1.0, 0.97, 0.80);
    if (kind > 1.5) {
        a = vec3(0.20, 0.0, 0.24); b = vec3(0.95, 0.04, 0.62); c = vec3(0.55, 0.30, 1.0); d = vec3(0.92, 0.90, 1.0);
    } else if (kind > 0.5) {
        a = vec3(0.0, 0.02, 0.26); b = vec3(0.0, 0.26, 1.0); c = vec3(0.20, 0.82, 1.0); d = vec3(0.90, 1.0, 1.0);
    }
    vec3 q = mix(a, b, ramp(0.05, 0.38, h));
    q = mix(q, c, ramp(0.38, 0.68, h));
    return mix(q, d, ramp(0.70, 0.98, h));
}

// fire standing on the ground: x -1 .. 1, y 0 .. 1.5
vec4 flame(vec2 p, float t, float kind, float tall) {
    float bend = fbm(vec2(p.x * 2.4 + kind * 9.0, p.y * 1.7 - t * 0.16)) - 0.47;
    vec2 q = vec2(p.x + bend * 0.55 * p.y, p.y);
    float n = fbm(vec2(q.x * 4.2 + 7.0 * kind, q.y * 2.1 - t * 0.26 + bend));
    float fine = fbm(vec2(q.x * 9.0 - 3.0, q.y * 3.4 - t * 0.42));
    float r = length(vec2(q.x * 0.84, (q.y - 0.30) * (q.y > 0.30 ? 0.88 / tall : 1.3)));
    float body = 1.0 - smoothstep(0.30, 0.98, r + (0.50 - n) * 1.15 * smoothstep(0.1, 0.7, r + 0.15));
    float h = clamp(body * (0.42 + 0.95 * n) + 0.30 * (fine - 0.45) * body, 0.0, 1.0);
    h = mix(h, floor(h * 5.0 + 0.5) / 5.0, 0.45);
    float core = exp(-(p.x * p.x * 12.0 + (p.y - 0.22) * (p.y - 0.22) * 14.0));
    h = clamp(h * (kind < 0.5 ? 0.86 : 1.0) + (kind < 0.5 ? 0.22 : 0.45) * core, 0.0, 1.0);
    h *= smoothstep(1.0, 0.72, abs(p.x)) * smoothstep(1.58, 1.15, p.y);
    float a = smoothstep(0.04, 0.30, h) * smoothstep(-0.02, 0.06, p.y);
    return vec4(heat(h, kind) * a * 1.15, a * 0.72);
}

// a burst drawn in white ink with light blue in it; size 0..1; up = 1: only upwards
vec4 spikes(vec2 p, float t, float size, float up) {
    float a = atan(p.y, p.x), r = length(p), seed = floor(t * 0.7);
    float lean = mix(1.0, smoothstep(-0.25, 0.75, sin(a)) * 1.15, up);
    float edge = size * lean * (0.36 + 0.40 * pow(round_(a, 6.5, seed), 1.2) + 0.34 * pow(round_(a, 21.0, seed + 2.0), 2.0) + 0.10 * round_(a, 60.0, seed));
    float in1 = size * lean * (0.20 + 0.36 * pow(round_(a, 8.0, seed + 9.0), 1.4));
    edge = min(edge, 0.93 + 0.06 * sin(a * 37.0));
    float body = ink(edge - r), hole = ink(in1 - r);
    float brush = round_(a, 34.0, seed + 4.0);
    vec3 c = mix(vec3(1.0), vec3(0.62, 0.93, 1.0), ink(brush - 0.60) * 0.8);
    float blot = fbm(p * 6.0 + seed);
    c = mix(c, mix(vec3(0.06, 0.62, 0.95), vec3(0.93, 1.0, 1.0), smoothstep(0.42, 0.50, blot)), hole);
    float gap = ink(round_(a, 30.0, seed + 6.0) - 0.73) * smoothstep(in1 * 0.8, edge, r);
    body *= 1.0 - gap;
    float haze = exp(-pow(r / max(size * 0.75, 0.01), 2.0) * 1.8) * 0.55 * lean * smoothstep(1.0, 0.6, r);
    return vec4(c * body + vec3(0.55, 0.80, 1.0) * haze * (1.0 - body), body + haze * 0.35 * (1.0 - body));
}

// ---------------------------------------------------------------- the claws
// n strokes side by side, along x: a pale core, full blue, black hairs dragged out of their edges. t = ticks since the blow:
// white and broad at first, then it settles and stays
vec4 claws(vec2 p, float t, float n, float seed) {
    float front = -1.15 + 2.5 * ramp(0.0, 1.3, t), hot = exp(-t * 0.55), open = 1.0 + 0.9 * exp(-t * 0.9);
    float pitch = 1.45 / n;
    vec3 c = vec3(0.0);
    float a = 0.0;
    // the black first
    for (int i = 0; i < int(n + 0.5); i++) {
        float f = float(i), h = hash(vec2(f + 3.0, seed)), g = hash(vec2(f + 9.0, seed + 2.0));
        float mid = (f - (n - 1.0) * 0.5) * pitch + 0.03 * (h - 0.5), u = (p.x - 0.16 * (h - 0.5)) / (0.76 + 0.20 * g);
        float d = p.y - mid - 0.02 * sin(p.x * 2.4 + f);
        float l = clamp(1.0 - pow(abs(u), 1.8), 0.0, 1.0), wide = pitch * 1.05 * l;
        float hair = noise(vec2(p.x * 1.6 + f * 7.0, d * 74.0 / pitch * 0.36)) * 0.6 + noise(vec2(p.x * 4.0, d * 190.0 / pitch * 0.36 + f)) * 0.4;
        float b = smoothstep(wide, wide * 0.35, abs(d)) * smoothstep(-0.03, 0.03, hair - 0.30 - 0.30 * abs(d) / max(wide, 0.001)) * smoothstep(1.0, 0.93, abs(u));
        a = max(a, b * 0.92);
    }
    for (int i = 0; i < int(n + 0.5); i++) {
        float f = float(i), h = hash(vec2(f + 3.0, seed)), g = hash(vec2(f + 9.0, seed + 2.0));
        float mid = (f - (n - 1.0) * 0.5) * pitch + 0.03 * (h - 0.5), u = (p.x - 0.16 * (h - 0.5)) / (0.70 + 0.20 * g);
        float d = p.y - mid - 0.02 * sin(p.x * 2.4 + f);
        float l = clamp(1.0 - pow(abs(u), 1.55), 0.0, 1.0);
        float comb = noise(vec2(p.x * 2.2 + f * 5.0, d * 60.0 / pitch * 0.36));
        float wide = pitch * 0.40 * open * l * (0.84 + 0.32 * comb);
        float in_ = smoothstep(wide, wide * 0.72, abs(d)) * step(0.001, l);
        float k = abs(d) / max(wide, 0.001), end = 0.5 + 0.5 * u;
        vec3 q = mix(vec3(0.62, 0.90, 1.0), vec3(0.03, 0.30, 1.0), smoothstep(0.12, 0.72, k + 0.45 * (1.0 - end) - 0.25 * comb));
        q = mix(q, vec3(0.0, 0.08, 0.62), smoothstep(0.75, 1.0, k));
        q = mix(q, vec3(0.97, 1.0, 1.0), clamp(hot * 1.5 - 0.5 * k, 0.0, 1.0));
        c = mix(c, q, in_);
        a = max(a, in_);
    }
    float run = step(p.x, front);
    float haze = exp(-p.y * p.y * 3.5) * smoothstep(1.0, 0.3, abs(p.x)) * hot;
    return vec4((c * a + vec3(0.15, 0.50, 1.0) * haze) * run, a * run);
}

// strokes of fire bent round the middle: one claw swung; t = ticks since it was
vec4 fireclaw(vec2 p, float t, float n, float seed) {
    float a = atan(p.x, p.y), r = length(p);                 // 0 = straight up
    float head = mix(-1.5, 1.35, ramp(0.0, 1.6, t)), tail = mix(-1.6, 0.9, ramp(1.5, 7.5, t));
    vec4 o = vec4(0.0);
    for (int i = 0; i < int(n + 0.5); i++) {
        float f = float(i), h = hash(vec2(f + 1.0, seed)), R = 0.50 + 0.40 * (f + 0.5) / n + 0.02 * sin(a * 3.0 + f * 2.0);
        float from = tail - 0.25 * h, to = head - 0.30 * hash(vec2(f, seed + 4.0)), u = (a - from) / max(0.01, to - from);
        if (u < 0.0 || u > 1.0) continue;
        float shape = pow(u, 0.7) * pow(1.0 - u, 0.45) * 1.7;
        float lick = fbm(vec2(a * 7.0 + f * 5.0, (r - R) * 16.0 + f) + vec2(-t * 0.35, 0.0));
        float w = (0.36 / n) * shape * (0.55 + 0.95 * lick) * (1.0 - 0.45 * ramp(3.0, 9.0, t));
        float d = abs(r - R + 0.02 * (lick - 0.5));
        float fire = smoothstep(w, w * 0.25, d);
        vec3 c = mix(vec3(0.0, 0.18, 0.95), vec3(0.10, 0.72, 1.0), smoothstep(0.15, 0.80, fire));
        c = mix(c, vec3(0.80, 0.98, 1.0), smoothstep(0.80, 1.05, fire * (0.45 + 0.95 * lick)));
        float on = smoothstep(0.0, 0.10, fire);
        o.rgb += c * on + vec3(0.0, 0.16, 0.75) * exp(-d * 24.0) * 0.8 * shape;
        o.a = max(o.a, on);
    }
    float edge = smoothstep(1.0, 0.90, r);
    return min(o, vec4(1.0)) * edge;
}

// flat tones with soft edges, as painted: indigo rim, blue, azure, cyan, almost white
vec4 bluefire(float h, float pale) {
    vec3 c = vec3(0.10, 0.02, 0.62);
    c = mix(c, vec3(0.05, 0.11, 0.98), smoothstep(0.10, 0.20, h));
    c = mix(c, vec3(0.00, 0.42, 1.00), smoothstep(0.30, 0.38, h));
    c = mix(c, vec3(0.06, 0.80, 1.00), smoothstep(0.48, 0.56, h));
    c = mix(c, vec3(0.45, 0.98, 1.00), smoothstep(0.86, 0.98, h + pale * 0.15));
    c = mix(c, vec3(0.90, 1.00, 1.00), smoothstep(1.16, 1.34, h + pale * 0.35));
    float a = smoothstep(0.02, 0.10, h);
    // the violet light round it
    vec3 glow = vec3(0.16, 0.07, 0.85) * smoothstep(-0.55, 0.05, h) * 0.50;
    return vec4(c * a + glow * (1.0 - a), a * (0.80 + 0.18 * smoothstep(0.25, 0.5, h)));
}

// a sheet of ink flung out: thick at first, then torn to threads; t 0 .. 1
vec4 splash(vec2 p, float t, float seed, float black) {
    float r = length(p), a = atan(p.y, p.x);
    vec2 n = p / max(r, 0.001);
    if (black < 0.5) {
        // 0.75: blue fire, torn open from the middle
        float turn = a + (1.0 - r) * 1.3, b = round_(turn, 2.4, seed + r - t * 0.8), m = fbm(vec2(cos(turn), sin(turn)) * r * 6.0 + seed * 3.7) * 0.6 + round_(turn + r * 1.2, 12.0, seed + r * 0.35) * 0.4;
        float R = 0.62 * t, w = r < R ? 0.34 : 0.62 - 0.22 * t;
        float h = 1.02 - abs(r - R) / w + (b - 0.5) * 1.0 + (m - 0.5) * 2.5 - 1.25 * ramp(0.35, 1.0, t);
        return bluefire(h, 0.3 * (1.0 - t)) * smoothstep(1.0, 0.80, r);
    }
    // pulled outwards: the folds run along the flight
    vec2 q = p * 2.2 + seed * 3.7 - n * t * 0.5;
    q += 0.9 * vec2(fbm(q * 1.3 + 9.0), fbm(q * 1.3 + 31.0));
    float sheet = fbm(q * 1.5), streak = fbm(n * 5.0 + vec2(r * 1.4 - t, seed)), fine = fbm(p * 11.0 + seed - n * t * 2.0);
    float reach = 0.50 + 0.50 * fbm(n * 2.4 + seed * 5.0) + 0.28 * (streak - 0.4);
    float ring = smoothstep(reach, reach - 0.35, r) * smoothstep(-0.12 + 0.50 * t, 0.10 + 0.60 * t, r);
    float v = (0.62 * sheet + 0.38 * streak) * ring + 0.16 * (fine - 0.45);
    float th = mix(0.20, 0.40, t), in_ = ink(v - th) * smoothstep(1.0, 0.94, r), core = ink(v - th - 0.035);
    vec3 c = mix(vec3(0.0, 0.10, 0.62), vec3(0.0, 0.30, 1.0), smoothstep(0.38, 0.60, sheet));
    c = mix(c, vec3(0.16, 0.62, 1.0), ink(fine * 0.6 + sheet * 0.5 - 0.60));
    c = mix(vec3(0.0, 0.02, 0.16), c, core);
    for (int i = 0; i < 16; i++) {
        float f = float(i), g = hash(vec2(f, seed)) * 6.283, s = (0.35 + 0.60 * hash(vec2(f + 2.0, seed))) * (0.50 + 0.50 * t);
        vec2 e = vec2(cos(g), sin(g)), d = p - e * s;
        d = vec2(dot(d, e) * 0.32, dot(d, vec2(-e.y, e.x)));
        float drop = ink(0.007 + 0.013 * hash(vec2(f, seed + 7.0)) - length(d));
        c = mix(c, vec3(0.0, 0.22, 0.95), drop);
        in_ = max(in_, drop);
    }
    c = mix(c, vec3(0.005, 0.01, 0.05), black);
    return vec4(c * in_, in_);
}

// a wheel of white smoke: brushed rings round the middle; t 0 .. 1
vec4 swirl(vec2 p, float t, float turn) {
    float r = length(p), a = atan(p.y, p.x) + turn * (1.5 - r);
    float R = 0.40 + 0.42 * t, w = 0.30 * (1.0 - 0.55 * t);
    float band = exp(-pow((r - R) / w, 2.0));
    float arc = round_(a, 1.6, floor(r * 7.0)) , comb = noise(vec2(r * 34.0, 3.0)) * 0.5 + noise(vec2(r * 90.0, 9.0)) * 0.2;
    float puff = fbm(vec2(cos(a), sin(a)) * 2.3 + r * 3.0 + 20.0);
    float v = smoothstep(0.40, 0.86, arc * 0.55 + comb * 0.75 + puff * 0.30 - 0.30 * t) * band;
    v += 0.55 * smoothstep(0.50, 0.70, puff) * band * (1.0 - t);
    float line = exp(-pow((r - R - 0.10) / 0.010, 2.0)) * smoothstep(0.45, 0.75, round_(a, 1.3, 5.0));
    v = clamp(v + line * 0.8, 0.0, 1.0) * smoothstep(1.0, 0.85, r);
    return vec4(mix(vec3(0.80, 0.90, 1.0), vec3(1.0), v) * v, v * 0.94);
}

// a thin ring of split light; z = where it is
vec4 ring_(vec2 p, float z) {
    float r = length(p);
    vec3 c = vec3(exp(-pow((r - z) / 0.011, 2.0)) * 0.50, exp(-pow((r - z) / 0.012, 2.0)) * 0.85, exp(-pow((r - z) / 0.020, 2.0)));
    return vec4(c + vec3(0.05, 0.16, 0.40) * smoothstep(z, z - 0.35, r) * smoothstep(z - 0.5, z, r) * 0.5, 0.0);
}

// black ink burst out of a body; size 0 .. 1
vec4 blot(vec2 p, float size, float seed) {
    float a = atan(p.y, p.x), r = length(p);
    float e = size * (0.30 + 0.34 * pow(round_(a, 5.0, seed), 1.5) + 0.44 * pow(round_(a, 17.0, seed + 2.0), 2.6) + 0.20 * pow(round_(a, 52.0, seed + 5.0), 2.0));
    float v = ink(e - r);
    for (int i = 0; i < 22; i++) {
        float f = float(i), g = hash(vec2(f, seed + 1.0)) * 6.283, s = size * (0.45 + 0.50 * hash(vec2(f + 5.0, seed)));
        v = max(v, ink((0.010 + 0.034 * hash(vec2(f, seed + 8.0))) * size - length((p - vec2(cos(g), sin(g)) * s) * vec2(1.0 + 0.3 * f / 22.0, 1.0))));
    }
    v = max(v, 0.75 * smoothstep(e * 1.5, e * 0.7, r) * ink(fbm(p * 9.0 + seed) - 0.44));
    return vec4(vec3(0.0, 0.004, 0.02) * v, v * smoothstep(1.0, 0.92, r));
}

// the one colour behind the shadows of the two: slow dark folds through it; w = a light across it
vec3 paper(vec2 p, float t, float z, float w) {
    float s = fbm(vec2(p.x * 0.5 + p.y * 0.8, p.y * 1.1 - p.x * 0.45) * 1.5 + floor(t * 0.5) * 0.35);
    vec3 c = mix(vec3(0.0, 0.035, 0.25), vec3(0.0, 0.085, 0.50), smoothstep(0.30, 0.65, s));
    c += vec3(0.02, 0.30, 1.0) * exp(-abs(p.y) * 14.0) * w * (0.7 + 0.5 * noise(vec2(p.x * 2.0, t)));
    return mix(c, vec3(0.0), z * smoothstep(0.4, 1.7, length(p)));
}

// a torn rush of black and blue from one side of the screen; t 0 .. 1
vec4 rush(vec2 p, float t, float seed) {
    float s = noise(vec2(p.x * 0.6 + seed, p.y * 7.0)) * 0.5 + noise(vec2(p.x * 1.3, p.y * 24.0 + seed)) * 0.32 + noise(vec2(p.x * 2.0, p.y * 70.0)) * 0.18;
    float reach = (p.x + 1.2 - 1.6 * t) * 0.55, body = exp(-p.y * p.y * 1.6);
    float dark = smoothstep(0.30, 0.75, s * 0.65 + reach * 0.45) * body, b = ink(s + reach * 0.30 - 0.74) * body;
    vec3 c = mix(vec3(0.0, 0.14, 0.95), vec3(0.45, 0.88, 1.0), ink(s - 0.62));
    float k = 1.0 - smoothstep(0.55, 1.0, t);
    return vec4(c * b, max(dark * 0.88, b)) * k;
}

// the road the last blow tears to the horizon, lying on the ground: x across, y 0 (here) .. 1 (far); t = ticks since
vec4 road(vec2 p, float t, float seed) {
    float x = abs(p.x), run = smoothstep(p.y - 0.05, p.y, ramp(0.0, 2.5, t));
    float first = 1.0 - ramp(6.0, 11.0, t), s = noise(vec2(p.x * 26.0 + seed, p.y * 1.2)) * 0.55 + noise(vec2(p.x * 90.0, p.y * 2.0 + seed)) * 0.45;
    // blue with black lines in it, at first
    float wide = 0.40 + 0.10 * noise(vec2(p.y * 8.0, seed + (p.x > 0.0 ? 3.0 : 0.0)));
    float in_ = smoothstep(wide, wide - 0.06, x) * first;
    vec3 c = mix(vec3(0.0, 0.16, 0.92), vec3(0.10, 0.50, 1.0), smoothstep(0.45, 0.8, s));
    c = mix(c, vec3(0.0, 0.006, 0.04), ink(0.36 - s) * 0.95);
    float a = in_;
    // pale haze either side
    float haze = smoothstep(1.0, 0.25, x) * smoothstep(0.42, 0.70, s) * (1.0 - ramp(8.0, 20.0, t)) * 0.75;
    c = mix(mix(vec3(0.25, 0.60, 1.0), vec3(1.0), ramp(2.0, 6.0, t)), c, in_);
    a = max(a, haze);
    // the line of light left in the middle of it
    float core = (0.030 + 0.16 * exp(-t * 0.55)) * (1.0 - ramp(14.0, 24.0, t)), l = smoothstep(core + 0.0005, core * 0.35, x) * step(0.002, core);
    c = mix(c, mix(vec3(0.15, 0.55, 1.0), vec3(1.0), smoothstep(core * 0.9, core * 0.3, x)), l);
    a = max(a, l);
    return vec4(c * a, a) * run * smoothstep(1.0, 0.85, p.y);
}

// black scratches in the ground, all from one point; t = ticks since
vec4 scratches(vec2 p, float t, float seed) {
    float r = length(p), a = atan(p.y, p.x), bend = a + 0.04 * sin(r * 7.0);
    float s = round_(bend, 26.0, seed) * 0.5 + round_(bend, 74.0, seed + 3.0) * 0.5, g = round_(a, 5.0, seed + 8.0);
    float long_ = 0.35 + 0.65 * round_(a, 11.0, seed + 5.0), on = smoothstep(0.03, 0.12, r) * smoothstep(long_, long_ * 0.6, r) * ramp(0.0, 2.0, t);
    float v = ink(s - 0.60 + 0.10 * (g - 0.5)) * on * (1.0 - ramp(16.0, 30.0, t) * (0.4 + 0.6 * s));
    v *= 1.0 - ramp(26.0, 36.0, t);
    return vec4(vec3(0.0, 0.004, 0.02) * v * 0.86, v * 0.86);
}

// through the skin: the picture's channels are whole / broken / flesh. z = 0 whole .. 1 broken; w: 0 = the deep blue it ends in,
// 1 = the first flash, violet blue, 2 = black and white turned over; t = smear of the blow (0 .. 1)
vec3 xray(vec2 p, float t, float z, float w) {
    vec2 q = vec2(p.x * 0.5 * 9.0 / 16.0 + 0.5, 0.5 - p.y * 0.5), d = vec2(0.8, 0.62) * 0.13 * t;
    vec3 s = vec3(0.0);
    for (int i = 0; i < 9; i++) s += texture(Sampler0, q + d * (float(i) / 8.0 - 0.5)).rgb;
    s /= 9.0;
    float lum = mix(s.r, s.g, z), flesh = s.b, body = smoothstep(0.02, 0.10, lum);
    if (w > 1.5) {
        // black and white, turned over
        float bone = step(0.40, lum), skin = step(0.09, flesh);
        float spot = step(0.60, fbm(p * 3.4 + 5.0)) * 0.16;
        return vec3(body > 0.5 ? 1.0 - bone : mix(spot, 1.0, skin));
    }
    float stain = fbm(p * 2.6 + 7.0), grit = noise(p * 46.0), streak = noise(vec2((p.x - p.y) * 0.5, (p.x + p.y) * 13.0));
    vec3 deep = w > 0.5 ? vec3(0.0, 0.03, 0.26) : vec3(0.0, 0.018, 0.085), mid = w > 0.5 ? vec3(0.03, 0.22, 0.95) : vec3(0.01, 0.20, 0.62);
    vec3 c = deep * 0.35 + mid * (0.34 * smoothstep(0.48, 0.62, stain + 0.10 * (grit - 0.5)) + 0.42 * smoothstep(0.66, 0.95, streak) * smoothstep(0.2, 1.4, length(p)));
    c = mix(c, mid * (0.35 + 0.8 * flesh), smoothstep(0.02, 0.20, flesh)) + vec3(0.25, 0.55, 0.95) * flesh * flesh * 1.3;
    vec3 bone = w > 0.5 ? mix(vec3(0.0, 0.10, 0.52), vec3(0.86, 0.95, 1.0), lum) : mix(vec3(0.0, 0.06, 0.28), vec3(0.86, 0.98, 1.0), lum);
    bone = mix(bone, w > 0.5 ? vec3(0.45, 0.70, 1.0) : vec3(0.42, 0.78, 1.0), smoothstep(0.15, 0.55, lum) * (1.0 - smoothstep(0.55, 0.92, lum)) * 0.6);
    c = mix(c, bone, max(body, step(0.5, z) * 0.0));
    return c * (1.0 - 0.45 * smoothstep(0.7, 1.9, length(p)));
}

// a sign burning: which = its channel; z = 1 .. 0 burning out, w = 1 white hot
vec4 glyph(vec2 p, float t, int which, float z, float w) {
    vec2 q = p + vec2(0.0, -0.02);
    float lick = fbm(vec2(q.x * 5.0, q.y * 4.0 - t * 0.22)) - 0.48;
    q += vec2(lick * 0.05, -abs(lick) * 0.10 * smoothstep(-0.6, 0.6, q.y));
    if (abs(q.x) > 1.0 || abs(q.y) > 1.0) return vec4(0.0);
    vec3 s = texture(Sampler0, vec2(q.x * 0.5 + 0.5, 0.5 - q.y * 0.5)).rgb;
    float d = (which == 0 ? s.r : which == 1 ? s.g : s.b) - 0.5;
    float gone = (1.0 - z) * 0.55 * fbm(p * 5.0 + 3.0);
    float in_ = smoothstep(-0.02, 0.05, d + 0.10 * lick - gone), rim = smoothstep(-0.16, 0.0, d + 0.16 * lick - gone) * (1.0 - in_);
    float heat = clamp(d * 2.2 + 0.45 * (fbm(vec2(p.x * 4.0, p.y * 3.0 - t * 0.15)) + 0.15) + 0.20 * (0.3 - p.y), 0.0, 1.0);
    vec3 c = mix(vec3(0.0, 0.16, 0.95), vec3(0.08, 0.62, 1.0), smoothstep(0.22, 0.45, heat));
    c = mix(c, vec3(0.72, 0.97, 1.0), smoothstep(0.42, 0.72, heat));
    c = mix(c, vec3(0.0, 0.12, 0.60), (1.0 - z) * 0.8);
    c = mix(c, vec3(1.0), w * 0.85);
    vec3 glow = vec3(0.0, 0.22, 0.95) * smoothstep(-0.48, 0.02, d) * 0.55 * z;
    return vec4(c * in_ + vec3(0.0, 0.05, 0.42) * rim + glow * (1.0 - in_), max(in_, rim * 0.9)) * mix(0.0, 1.0, ramp(0.0, 0.35, z));
}

void main() {
    int mode = int(Ult.x + 0.5);
    float t = Ult.y, z = Ult.z, w = Ult.w, k = vertexColor.a;
    vec2 uv = texCoord0;
    vec3 tint = vertexColor.rgb;
    vec4 o = vec4(0.0);
    if (mode == 0) o = flame(uv, t, z, w);
    else if (mode == 1) o = spikes(uv, t, z, w);
    else if (mode == 2) o = claws(uv, t, z, w);
    else if (mode == 3) o = fireclaw(uv, t, z, w);
    else if (mode == 4) o = splash(uv, t, z, w);
    else if (mode == 5) o = swirl(uv, t, z);
    else if (mode == 6) o = ring_(uv, z);
    else if (mode == 7) o = blot(uv, z, w);
    else if (mode == 8) o = vec4(paper(uv, t, z, w), 1.0);
    else if (mode == 9) o = rush(uv, t, z);
    else if (mode == 10) o = road(uv, t, z);
    else if (mode == 11) o = scratches(uv, t, z);
    else if (mode == 12) o = vec4(xray(uv, t, z, w), 1.0);
    else if (mode == 13) o = glyph(uv, t, int(floor(z)), min(1.0, fract(z) * 1.02), w);
    else if (mode == 14) {
        // a light: a core, a halo, a streak across (z = size of the core, w = of the streak)
        float d = length(uv), edge = smoothstep(1.0, 0.55, d);
        float halo = exp(-d * 3.4) * 1.25, core = exp(-pow(d / max(z, 0.001), 2.0));
        float streak = exp(-abs(uv.y) * 46.0) * pow(max(0.0, 1.0 - abs(uv.x)), 2.0) * w;
        o = vec4(tint * (halo * edge + streak) + vec3(1.0) * (core * edge + 0.7 * streak * exp(-abs(uv.x) * 5.0)), 0.0);
        tint = vec3(1.0);
    } else if (mode == 15) {
        // the dark laid over the world: what is left of it (1 - z), the colour of the night; w = darker towards the edge
        float d = length(uv * vec2(0.6, 0.9)), a = clamp(z + w * smoothstep(0.35, 1.3, d), 0.0, 1.0);
        o = vec4(vec3(0.010, 0.035, 0.115) * a, a);
    } else {
        // one colour, flat
        o = vec4(1.0);
    }
    fragColor = vec4(lighter(o.rgb * tint), o.a) * k;
}
