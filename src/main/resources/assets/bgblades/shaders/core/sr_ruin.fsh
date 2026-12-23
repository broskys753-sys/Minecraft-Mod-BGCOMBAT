#version 150

#moj_import <bgblades:sr_light.glsl>

// 0.77: the pictures of the end of Seiran's ability "Ruin" (client/fx/SrRuinFx), after the user's "Video Project 17": the
// violet room, the sphere between the hands, the threads of light, the eye, the ink, the two fists, the spiral, the star, the
// dome, the column. His energy is blue with a red outline; what lies behind is violet and magenta as in the video.
// Colours go out premultiplied. Ult = (which picture, its time in ticks, two knobs); the vertex colour is a tint, its alpha
// the strength. uv from the middle of the picture, y one = half the screen (or half its own height).
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;

out vec4 fragColor;

const float PI = 3.14159265;
const vec3 RED = vec3(1.0, 0.03, 0.10), CYAN = vec3(0.10, 0.82, 1.0), PALE = vec3(0.72, 0.98, 1.0), MAGENTA = vec3(0.86, 0.08, 0.80);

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
    return s / 0.96875;
}

float ramp(float a, float b, float t) {
    return clamp((t - a) / (b - a), 0.0, 1.0);
}

float round_(float a, float n, float seed) {
    return noise(vec2(cos(a), sin(a)) * n + vec2(seed * 7.3 + 40.0, seed * 3.1 + 40.0));
}

float hairs(float a, float seed) {
    return round_(a, 9.0, seed) * 0.5 + round_(a, 26.0, seed + 3.0) * 0.32 + round_(a, 70.0, seed + 5.0) * 0.18;
}

// streaks along x
float streaks(vec2 p) {
    return noise(p) * 0.5 + noise(p * vec2(1.7, 2.3) + 11.0) * 0.3 + noise(p * vec2(2.9, 5.1) + 23.0) * 0.2;
}

float ink(float x) {
    float w = max(fwidth(x), 0.002);
    return smoothstep(-w, w, x);
}

vec2 turn(vec2 p, float a) {
    return mat2(cos(a), -sin(a), sin(a), cos(a)) * p;
}

vec4 over(vec4 under, vec4 top) {
    return top + under * (1.0 - top.a);
}

// the painted fire: h 0 = its edge .. 1 = its heart; red outline, blue, cyan, white
vec4 fire(float h) {
    vec3 c = RED * 0.9;
    c = mix(c, vec3(0.10, 0.08, 0.92), smoothstep(0.12, 0.20, h));
    c = mix(c, vec3(0.02, 0.42, 1.0), smoothstep(0.30, 0.40, h));
    c = mix(c, CYAN, smoothstep(0.50, 0.60, h));
    c = mix(c, PALE, smoothstep(0.80, 0.92, h));
    c = mix(c, vec3(1.0), smoothstep(1.05, 1.25, h));
    float a = smoothstep(0.0, 0.05, h);
    return vec4(c * a + vec3(0.7, 0.02, 0.12) * 0.35 * smoothstep(-0.35, 0.0, h) * (1.0 - a), a);
}

// ---- 0: the violet dark behind him; z = 1: light breaking out behind his shoulders
vec3 room(vec2 p, float t, float z) {
    float n = fbm(p * 1.3 + vec2(t * 0.02, 3.0));
    vec3 c = mix(vec3(0.030, 0.0, 0.055), vec3(0.16, 0.0, 0.22), smoothstep(0.35, 0.85, n + 0.22 * p.y));
    c += vec3(0.42, 0.02, 0.46) * smoothstep(0.25, 1.3, p.y * 0.75 + p.x * 0.25 + (n - 0.5) * 0.8) * 0.8;
    // blue bands at the left, blurred by speed
    float b = streaks(vec2(p.x * 0.5 - t * 0.12, p.y * 4.5 + 7.0));
    c += vec3(0.04, 0.09, 0.85) * smoothstep(0.52, 0.85, b) * smoothstep(0.2, -1.2, p.x) * 1.1;
    // the rays at the right, out of a black middle
    vec2 q = p - vec2(1.12, 0.16);
    float a = atan(q.y, q.x) + 0.02 * t, r = length(q);
    float dark = smoothstep(0.95, 0.15, r);
    c *= 1.0 - 0.85 * dark;
    float ray = pow(round_(a, 8.0, 2.0), 3.0) * 1.8 + pow(round_(a, 21.0, 4.0), 5.0) * 2.4;
    c += vec3(0.16, 0.12, 0.85) * ray * smoothstep(0.02, 0.35, r) * smoothstep(1.25, 0.45, r) * 0.9;
    // a magenta curtain falling under it
    float fold = p.x + 0.05 * sin(p.y * 3.0), cur = smoothstep(0.50, 0.62, fold) * smoothstep(1.02 + 0.12 * p.y, 0.96 + 0.12 * p.y, fold) * smoothstep(0.35, -0.5, p.y);
    c = mix(c, mix(vec3(0.42, 0.0, 0.22), vec3(0.98, 0.05, 0.50), smoothstep(0.3, 0.8, noise(vec2(fold * 26.0, p.y * 0.8)))), cur * 0.9 * (1.0 - z));
    if (z > 0.0) {
        for (int i = 0; i < 2; i++) {
            float sd = i == 0 ? -1.0 : 1.0;
            vec2 o = p - vec2(0.30 * sd, -0.62);
            o.x *= sd;
            float g = atan(o.y, o.x), l = length(o), sp = round_(g, 13.0, 8.0 + sd) * 0.6 + round_(g, 34.0, 9.0 + sd) * 0.4;
            float in_ = smoothstep(0.0, 0.10, g) * smoothstep(0.80, 0.55, g + 0.25 * (sp - 0.5));
            float s = in_ * ink(0.30 + 1.6 * sp - l) * z;
            c = mix(c, mix(vec3(1.0), vec3(1.0, 0.35, 0.85), smoothstep(0.35, 1.3, l)), s);
            c += MAGENTA * 0.4 * exp(-abs(g - 0.4) * 3.0) * exp(-l) * z;
        }
        c += vec3(0.02, 0.10, 0.75) * smoothstep(0.5, 1.5, p.x - p.y * 0.4) * z * (0.4 + 0.8 * n);
    }
    return c;
}

// ---- 1: the sphere between his hands: rings that turn and bend what is behind, a heart of water and light
vec4 vortex(vec2 p, float t, float z) {
    float r = length(p), a = atan(p.y, p.x);
    if (r > 1.0) return vec4(0.0);
    float wob = fbm(p * 2.6 + vec2(t * 0.10, -t * 0.07)) - 0.5;
    float e = r + wob * 0.10, sw = a + 2.6 * r - t * 0.55;
    float ring = sin(e * 30.0 - t * 1.6 + 1.2 * sin(sw)) * 0.5 + 0.5;
    float brush = round_(sw, 3.2, 2.0 + floor(e * 9.0)) * 0.6 + round_(sw, 9.0, 5.0 + floor(e * 16.0)) * 0.4;
    // the heart
    float heart = smoothstep(0.60 + 0.10 * z, 0.46 + 0.10 * z, e), water = fbm(p * 3.2 + wob * 3.0 + vec2(-t * 0.08, t * 0.05));
    vec3 c = mix(vec3(0.02, 0.48, 1.0), vec3(0.15, 0.88, 1.0), smoothstep(0.35, 0.60, water));
    c = mix(c, vec3(0.92, 1.0, 1.0), smoothstep(0.60, 0.80, water + 0.20 * z));
    // the shell: white and blue rings, see-through between them
    float line = smoothstep(0.55, 0.85, ring * 0.55 + brush * 0.65);
    vec3 s = mix(vec3(0.05, 0.18, 0.85), vec3(0.85, 0.98, 1.0), line);
    float sa = (0.30 + 0.65 * line) * smoothstep(1.0, 0.90, r);
    vec4 o = vec4(mix(s * sa, c, heart), mix(sa, 0.96, heart));
    // a bright ring where the heart ends
    o.rgb += vec3(0.6, 0.95, 1.0) * exp(-abs(e - 0.60 - 0.10 * z) * 34.0) * (0.4 + 0.8 * brush);
    // the red outline, torn
    float rim = smoothstep(0.045, 0.015, abs(r - 0.935 + 0.05 * (round_(a, 7.0, 3.0 + floor(t * 0.5)) - 0.5)));
    rim *= smoothstep(0.25, 0.45, round_(sw, 4.0, 11.0));
    o = mix(o, vec4(RED, 1.0), rim * 0.95);
    o.rgb += vec3(0.35, 0.0, 0.04) * smoothstep(0.80, 0.97, r) * smoothstep(1.0, 0.97, r);
    return o;
}

// ---- 2: threads of light curling out from the middle; z = how many, w = how far out they start
vec4 threads(vec2 p, float t, float z, float w) {
    float r = length(p), a = atan(p.y, p.x), f = floor(t * 0.75), px = length(vec2(dFdx(p.x), dFdy(p.y)));
    vec4 o = vec4(0.0);
    for (int i = 0; i < 3; i++) {
        float s = float(i) * 13.0 + f * 5.0;
        vec2 q = p * (1.25 + 0.55 * float(i)) + s;
        q += 1.1 * (vec2(fbm(q * 1.1 + s), fbm(q * 1.1 + s + 31.0)) - 0.5);
        float n = fbm(vec2(cos(a), sin(a)) * 1.6 + r * 0.6 + s) * 0.45 + noise(q * 1.7) * 0.55;
        float d = abs(n - 0.5) / max(1e-5, length(vec2(dFdx(n), dFdy(n)))) * px;
        float on = smoothstep(0.50, 0.62, noise(q * 0.9 + 50.0) + 0.22 * z) * smoothstep(w, w + 0.18, r) * smoothstep(1.75, 1.0, r);
        float core = smoothstep(0.0125, 0.004, d) * on, red = smoothstep(0.024, 0.014, d) * on, gl = exp(-d * 26.0) * on;
        vec4 l = vec4(RED * red * 0.75, red * 0.75);
        l = over(l, vec4(vec3(0.45, 0.97, 1.0) * core, core));
        l.rgb += vec3(0.0, 0.35, 0.80) * gl * 0.6;
        o = over(o, l);
    }
    // (on a board in the world it thins out before the edge)
    return o * z * (w > 0.11 ? smoothstep(1.0, 0.55, r) : 1.0);
}

// ---- 3: the energy gathered on a fist
vec4 ball(vec2 p, float t, float z) {
    float r = length(p), a = atan(p.y, p.x);
    if (r > 1.0) return vec4(0.0);
    float f = floor(t), edge = 0.55 + 0.20 * (round_(a, 4.0, f * 0.7) - 0.5) + 0.24 * (round_(a, 14.0, f * 1.3) - 0.5);
    float n = fbm(p * 4.5 + vec2(t * 0.3, -t * 0.22));
    float h = (edge - r) * 4.2 + (n - 0.5) * 1.1;
    vec4 o = fire(h);
    // white cracks running out of the middle
    float cr = round_(a + 0.5 * n, 12.0, 3.0 + f);
    o.rgb = mix(o.rgb, vec3(1.0), smoothstep(0.60, 0.78, cr + 0.35 * (0.45 - r)) * smoothstep(0.03, 0.2, h));
    // splinters of red and cyan thrown off it
    float s0 = 0.52 + 0.25 * round_(a, 12.0, f + 7.0), sp = ink(round_(a, 34.0, f * 3.0) - 0.66) * ink(r - s0) * ink(s0 + 0.16 - r) * smoothstep(0.98, 0.80, r);
    o = over(o, vec4(mix(RED, CYAN, step(0.5, round_(a, 5.0, f))), 1.0) * sp * 0.9);
    o.rgb += (vec3(0.05, 0.40, 1.0) * exp(-r * 3.2) + RED * 0.30 * exp(-abs(r - 0.62) * 8.0)) * smoothstep(1.0, 0.7, r) * z;
    return o;
}

// ---- 4: his eye
vec3 eye(vec2 p, float t) {
    p *= 1.0 - 0.016 * t;
    vec2 q = turn(p - vec2(0.02, 0.02), 0.10);
    // skin: lilac light, the dark lines of his face
    vec3 c = mix(vec3(0.80, 0.72, 0.98), vec3(0.97, 0.94, 1.0), smoothstep(-0.2, 0.9, p.y - p.x * 0.6));
    c = mix(c, vec3(0.43, 0.34, 0.66), smoothstep(-0.55, -0.62, p.y - 0.25 * p.x) * 0.85);
    c = mix(c, vec3(0.10, 0.07, 0.36), ink(0.085 - abs(p.x + 0.62 - 0.30 * p.y - 0.10 * p.y * p.y) * (1.0 + 0.6 * p.y)) * step(0.30, p.y));
    c = mix(c, vec3(0.10, 0.07, 0.36), ink(0.06 - abs(p.x - 0.75 - 0.25 * p.y)) * step(0.50, p.y));
    c = mix(c, vec3(0.52, 0.42, 0.78), smoothstep(0.55, 0.78, q.y + 0.18 * q.x) * 0.6);
    // behind his cheek: magenta and a wedge of white light
    float side = p.x - 1.05 - 0.10 * sin(p.y * 2.0);
    c = mix(c, mix(vec3(0.30, 0.0, 0.16), vec3(0.75, 0.05, 0.45), noise(p * 4.0)), ink(side));
    c = mix(c, vec3(1.0, 0.9, 1.0), ink(min(side, -p.y - 0.15 - 1.3 * (p.x - 1.35))));
    // the opening
    float up = 0.50 * (1.0 - pow(abs(q.x - 0.06) / 0.98, 2.2)) + 0.06, lo = -0.50 * (1.0 - pow(abs(q.x - 0.10) / 0.95, 1.9)) + 0.06;
    float in_ = min(up - q.y, q.y - lo);
    float m = ink(in_);
    vec2 ic = vec2(-0.16, -0.05);
    float r = length(q - ic), a = atan(q.y - ic.y, q.x - ic.x);
    vec3 w = mix(vec3(0.50, 0.66, 1.0), vec3(0.22, 0.30, 0.82), smoothstep(0.15, 1.1, r));
    // veins
    vec2 vq = vec2(cos(a), sin(a)) * 2.4 + r * 2.4 + 0.6 * vec2(noise(q * 5.0), noise(q * 5.0 + 9.0));
    float v = abs(fbm(vq + 4.0) - 0.5);
    float v2 = abs(round_(a + 0.15 * noise(q * 6.0), 7.0, 3.0) - 0.5);
    w = mix(w, vec3(0.10, 0.10, 0.45), max(smoothstep(0.022, 0.006, v), smoothstep(0.05, 0.012, v2) * 0.8) * smoothstep(0.28, 0.40, r));
    w += RED * 0.28 * smoothstep(0.28, 0.04, in_);
    // the iris: light blue fire in a red ring, a star of black strokes
    float ir = 0.27;
    vec3 i = mix(vec3(0.75, 1.0, 1.0), vec3(0.0, 0.50, 1.0), smoothstep(0.02, 0.24, r + 0.10 * (round_(a, 12.0, 4.0) - 0.5)));
    vec2 iq = turn(q - ic, 0.25);
    float star = min(abs(iq.x) + 0.5 * abs(iq.y), abs(iq.y) + 0.5 * abs(iq.x));
    i = mix(i, vec3(0.02, 0.02, 0.12), ink(0.085 - star) * step(r, ir * 0.85));
    i = mix(i, vec3(0.02, 0.02, 0.12), ink(0.012 - abs(r - 0.185)));
    i = mix(i, RED, ink(r - ir * 0.84));
    i = mix(i, vec3(0.10, 0.0, 0.05), ink(0.012 - abs(r - ir)));
    w += vec3(0.1, 0.6, 1.0) * exp(-max(0.0, r - ir) * 9.0) * 0.6;
    w = mix(w, i, ink(ir + 0.006 - r));
    w += vec3(1.0) * ink(0.045 - length(q - ic - vec2(0.10, 0.11)));
    w *= 0.45 + 0.55 * smoothstep(0.0, 0.16, up - q.y);
    c = mix(c, w, m);
    // lids and lashes: ragged, dark blue edged with red
    float lash = 0.055 + 0.16 * pow(noise(vec2(q.x * 11.0 - q.y * 3.0, 2.0)), 2.0) * smoothstep(-1.0, 0.6, q.x);
    float lid = ink(q.y - up + 0.012) * ink(up + lash - q.y) * ink(1.02 - abs(q.x - 0.06));
    float out2 = ink(q.y - up + 0.012) * ink(up + lash * 1.35 + 0.015 - q.y) * ink(1.04 - abs(q.x - 0.06));
    float lo1 = ink(lo + 0.012 - q.y) * ink(q.y - lo + 0.035 + 0.06 * pow(noise(vec2(q.x * 13.0 + q.y * 3.0, 6.0)), 2.0)) * ink(0.95 - abs(q.x - 0.10));
    c = mix(c, vec3(0.95, 0.06, 0.28), max(out2, lo1));
    c = mix(c, vec3(0.12, 0.02, 0.30), lid);
    return c;
}

// ---- 5: z = 0: magenta and red torn by black; z = 1: black ink thrown from a point, on white
vec3 slash(vec2 p, float t, float z) {
    if (z < 0.5) {
        vec2 q = p - vec2(0.72, 0.42);
        float a = atan(q.y, q.x), r = length(q), n = round_(a, 5.0, 3.0) * 0.6 + round_(a, 15.0, 8.0) * 0.4;
        vec3 c = mix(vec3(0.98, 0.06, 0.20), vec3(0.95, 0.30, 0.92), ramp(0.3, -1.6, p.x + p.y * 0.2));
        float k = smoothstep(0.06, -0.10, (n - 0.44) * r - 0.07);
        return mix(c, vec3(0.05, 0.0, 0.03), k);
    }
    vec2 q = p - vec2(-0.98, 0.12);
    float a = atan(q.y, q.x), r = length(q), s = floor(t * 1.5);
    float edge = 0.70 + 0.34 * (streaks(vec2(r * 4.0 - 14.0 * abs(a) + s, abs(a) * 24.0 + s)) - 0.5) + 0.10 * noise(vec2(r * 3.0, s));
    float n = streaks(vec2(r * 0.8 + s, a * 9.0 + s)) + 0.5 * (streaks(vec2(r * 3.5, a * 34.0 + s)) - 0.5);
    float band = smoothstep(0.30, 0.10, abs(abs(a) - 0.64));
    float k = max(band * 0.75 + n - 0.62, (n - 0.56) * 2.2 + 0.25 * sin(a * 5.0 + 2.0));
    k *= step(abs(a), edge);
    k = k * smoothstep(0.0, 0.12, r) + 0.6 * smoothstep(0.06, 0.02, r) - 0.04;
    return vec3(1.0 - ink(k) * step(abs(a), edge + 0.02));
}

// ---- 6: the world behind the two fists; z 0 .. 1 = how far the white has eaten it
vec3 storm(vec2 p, float t, float z) {
    vec2 q = p - vec2(2.6, -0.30);
    float r = length(q * vec2(1.0, 0.95)) - 2.05, a = 2.8 * atan(q.y, -q.x);
    float wave = 0.05 * sin(a * 7.0 + t * 0.12) * z;
    // the left: night blue, strips of magenta and violet bent round the blow
    vec3 c = mix(vec3(0.0, 0.015, 0.11), vec3(0.0, 0.002, 0.018), smoothstep(0.9, 1.9, r));
    float st = streaks(vec2(a * 1.6 + t * 0.06, (r + wave) * 13.0)), fine = streaks(vec2(a * 3.5 + t * 0.10, (r + wave) * 34.0));
    float zone = smoothstep(0.75, 1.0, r) * smoothstep(2.1, 1.5, r) ;
    float on = smoothstep(0.60 - 0.16 * z, 0.68 - 0.16 * z, st * 0.65 + fine * 0.40) * zone;
    c = mix(c, mix(vec3(0.36, 0.14, 0.85), vec3(0.92, 0.14, 0.88), smoothstep(0.4, 0.65, noise(vec2(r * 6.0, a * 2.0)))), on * (0.45 + 0.55 * z));
    c = mix(c, vec3(1.0, 0.45, 1.0), on * smoothstep(0.72, 0.80, fine) * 0.7);
    // the top: the blue of the blow
    c += vec3(0.0, 0.18, 0.75) * smoothstep(0.2, 1.1, p.y) * smoothstep(-1.4, 0.2, p.x) * 0.8;
    // the right: white, cyan at its edges, black strokes swept through it
    float lim = mix(0.42, -0.42, smoothstep(0.0, 1.0, z)), x = p.x - 0.20 * p.y + 0.16 * (fbm(vec2(p.x * 1.4, p.y * 2.2) + t * 0.03) - 0.5);
    float w = smoothstep(lim - 0.12, lim + 0.16, x);
    float b = streaks(vec2(a * 1.5 - t * 0.04, (r + wave) * 8.5 + 30.0)), b2 = streaks(vec2((p.x + p.y * 0.35) * 1.2 - t * 0.12, (p.y - p.x * 0.35) * 8.0 + 4.0 * wave));
    vec3 l = mix(vec3(1.0), CYAN, clamp(smoothstep(0.50, 0.75, b) * (0.85 - 0.45 * z) + 0.45 * smoothstep(0.25, 1.0, p.y) * smoothstep(0.9, 1.7, p.x + p.y * 0.4), 0.0, 1.0));
    float blk = max(ink(b + fine * 0.22 - 0.74 - 0.16 * z) * smoothstep(0.5, -0.7, p.y), ink(b2 - 0.70 - 0.07 * z) * smoothstep(-0.25, 0.5, p.y));
    l = mix(l, vec3(0.0, 0.01, 0.07), blk);
    c = mix(c, l, w);
    // curls of ink on the white
    float cu = abs(fbm(p * 2.2 + vec2(t * 0.03, 0.0)) - 0.52);
    c = mix(c, vec3(0.02, 0.0, 0.08), ink(0.010 - cu) * w * step(0.62, noise(p * 2.4 + 9.0)) * z);
    c += RED * 0.30 * exp(-abs(x - lim) * 12.0) * (1.0 - z) * smoothstep(-0.9, 0.2, p.y);
    return c;
}

// ---- 7: the ground and the dashes before the two of them
vec4 dashes(vec2 p, float t, float z) {
    float y = p.y + 0.80 - 0.10 * p.x, gr = ink(-y - 0.02 * (noise(vec2(p.x * 3.0, 1.0)) - 0.5));
    vec4 o = vec4(vec3(0.045, 0.0, 0.03) * gr, gr) * mix(1.0, smoothstep(0.02, -0.16, y), z * 0.5);
    float run = p.x * 0.55 + t * 0.45, s = streaks(vec2(run, y * 26.0)), s2 = streaks(vec2(run * 1.5 + 9.0, y * 44.0));
    float near = smoothstep(0.16, -0.03, y);
    float wh = ink(s2 - 0.76 + 0.05 * gr) * near, bk = ink(s - 0.70) * near * step(0.0, y);
    o = over(o, vec4(0.0, 0.0, 0.02, 1.0) * bk);
    o = over(o, vec4(vec3(0.80, 0.76, 0.86), 1.0) * wh * 0.85);
    // black hairs over the bodies
    float h = ink(streaks(vec2(p.x * 1.7 + t * 0.5, (p.y - 0.10 * p.x) * 38.0)) - 0.80) * smoothstep(-0.8, -0.55, p.y) * smoothstep(0.35, 0.0, p.y);
    return over(o, vec4(0.02, 0.0, 0.08, 1.0) * h * 0.9);
}

// ---- 8: the energy running off the fists (the middle), up to the right; z = how much is left
vec4 wakes(vec2 p, float t, float z) {
    vec2 q = turn(p, 0.20);
    float u = q.x, r = length(p), a = atan(p.y, p.x);
    vec4 o = vec4(0.0);
    if (u > 0.0) {
        float half_ = 0.13 + 0.30 * sqrt(u), v = q.y / half_, f = u - t * 0.9;
        float s = streaks(vec2(f * 0.8, v * 4.5 + 20.0)), s2 = streaks(vec2(f * 1.3 + 8.0, v * 11.0));
        float in_ = ink(1.0 - abs(v) - 0.35 * s2) * smoothstep(0.02, 0.2, u);
        vec3 c = mix(CYAN, vec3(1.0), smoothstep(0.42, 0.62, s + 0.16 * (1.0 - abs(v))));
        c = mix(c, vec3(1.0, 0.28, 0.62), ink(s2 - 0.68) * smoothstep(0.2, -0.5, v));
        c = mix(c, RED, smoothstep(0.80, 0.95, abs(v) + 0.25 * s2) * 0.9);
        float al = in_ * z * (0.55 + 0.45 * s);
        o = vec4(c * al, al);
    }
    // the head: claws of light closed round the fists
    float back = 0.5 + 0.5 * cos(a), sh = 0.26 + 0.42 * pow(round_(a, 11.0, floor(t * 0.8)), 1.6) * (0.6 + 0.6 * back);
    float h = (sh - r * (1.0 - 0.25 * back)) * 4.0 + (fbm(p * 6.0 + vec2(-t * 0.4, 0.0)) - 0.5) * 1.3;
    vec4 b = fire(h * (0.7 + 0.5 * z));
    o = over(o, b);
    o.rgb += vec3(0.04, 0.45, 1.0) * exp(-r * 2.6) * 0.55 + vec3(0.5, 0.0, 0.05) * exp(-abs(r - 0.5) * 6.0) * 0.35;
    return o;
}

// ---- 9: the spiral, he is in its middle; z 0 .. 1 = it draws together
vec3 spiral(vec2 p, float t, float z) {
    float r = length(p), a = atan(p.y, p.x);
    vec3 c = vec3(0.0);
    // the crown of fire: night blue inside, black hairs, tongues of light, red outside
    float R = mix(0.82, 0.20, smoothstep(0.0, 0.75, z)), f = floor(t * 1.2);
    float tong = (round_(a, 7.0, 3.0 + f) - 0.5) * 0.30 + (round_(a, 26.0, 6.0 + f) - 0.5) * 0.18;
    float e = r / max(0.05, R) - tong;
    float in_ = smoothstep(1.02, 0.97, e) * (1.0 - smoothstep(0.75, 0.95, z));
    vec3 q = mix(vec3(0.10, 0.36, 1.0), vec3(0.0, 0.03, 0.20), smoothstep(0.0, 0.80, r / max(0.05, R)));
    q *= 1.0 - 0.95 * ink(hairs(a, 9.0) - 0.60) * smoothstep(0.22, 0.45, r / max(0.05, R));
    q = mix(q, vec3(0.28, 0.45, 1.0), smoothstep(0.76, 0.84, e));
    q = mix(q, vec3(0.80, 0.95, 1.0), smoothstep(0.84, 0.90, e) * smoothstep(1.0, 0.93, e));
    c = mix(c, q, in_);
    c = mix(c, RED, smoothstep(0.965, 0.985, e) * smoothstep(1.06, 1.02, e) * (1.0 - smoothstep(0.75, 0.95, z)));
    // three arms of turquoise
    float lr = log(max(r, 0.01)), g = a + lr * 1.55 + t * 0.34 + 0.6;
    float m = mod(g, 2.0 * PI / 3.0) / (2.0 * PI / 3.0), wide = mix(0.40, 0.17, z) * smoothstep(0.05, 0.30, r);
    float v = (m - 0.30) / wide, arm = ink(0.5 - abs(v)) * smoothstep(0.10, 0.20, r);
    float gr = streaks(vec2(lr * 1.8 + t * 0.25, v * 5.0 + 9.0));
    vec3 b = mix(vec3(0.0, 0.30, 0.42), vec3(0.06, 0.80, 0.90), smoothstep(0.30, 0.62, gr + 0.25 * v));
    b = mix(b, vec3(0.55, 1.0, 1.0), smoothstep(0.62, 0.80, gr));
    b *= 1.0 - 0.9 * ink(hairs(a, 14.0) - 0.61) * smoothstep(0.35, 0.8, r);
    b = mix(b, RED, smoothstep(0.43, 0.47, abs(v)) * 0.95);
    b *= mix(1.0, 0.55 * smoothstep(1.15, 0.45, r), z);
    c = mix(c, b, arm);
    // fringes of magenta round the edge
    float fr = ink(round_(a, 46.0, f) - 0.60) * ink(0.16 * round_(a, 14.0, f) + 0.05 - abs(r - 0.95 - 0.12 * round_(a, 9.0, 2.0)));
    c += vec3(0.50, 0.02, 0.36) * fr * smoothstep(0.35, 0.8, z);
    // the rings of light behind him
    float rr = 0.21, k = 1.0 - smoothstep(0.45, 0.8, z);
    c += vec3(0.55, 0.75, 1.0) * k * (exp(-abs(r - rr) * 95.0) + 0.7 * exp(-abs(r - rr * 1.16) * 130.0) + 0.5 * exp(-r * 9.0) + 0.6 * exp(-abs(r - rr * 0.72) * 70.0) * round_(a + t * 0.3, 6.0, 1.0));
    return c;
}

// ---- 10: z = 0 the ball of white, 1 the star, 2 it breaks, 3 black on white
vec3 nova(vec2 p, float t, float z) {
    float r = length(p), a = atan(p.y, p.x);
    vec2 g = floor(p * 13.0), o = vec2(hash(g), hash(g + 7.0));
    float dust = smoothstep(0.10, 0.0, length(fract(p * 13.0) - 0.2 - 0.6 * o)) * step(0.80, hash(g + 3.0));
    if (z < 0.5) {
        float R = 0.22, sp = round_(a, 12.0, floor(t)) * 0.6 + round_(a, 34.0, floor(t) + 4.0) * 0.4;
        vec3 c = mix(vec3(0.75, 0.80, 1.0), vec3(0.18, 0.22, 0.42), smoothstep(R, R + 0.18, r)) * ink(R + 0.22 * sp * sp + 0.04 - r);
        c = max(c, vec3(0.9, 0.85, 1.0) * ink(0.30 + 0.65 * pow(round_(a, 60.0, 5.0), 3.0) - r) * ink(round_(a, 90.0, 2.0) - 0.74));
        vec3 in_ = mix(vec3(1.0), vec3(0.45, 0.55, 1.0), smoothstep(0.50, 0.56, fbm(p * 9.0 + t * 0.2)) * 0.8);
        c = mix(c, in_, ink(R - r));
        c = mix(c, vec3(1.0), smoothstep(0.018, 0.006, abs(r - R)));
        return c + RED * 0.8 * exp(-abs(r - R - 0.025) * 60.0) * step(R, r);
    }
    if (z < 2.5) {
        float br = z - 1.0, R = 0.30 + 0.015 * t;
        float cx = exp(-abs(p.x) * mix(150.0, 260.0, br)) * smoothstep(1.35, 0.0, abs(p.y)) + exp(-abs(p.y) * 190.0) * smoothstep(1.55 - 0.9 * br, 0.0, abs(p.x)) + 0.0016 / (0.0012 + r * r);
        float ring = exp(-abs(r + 0.012 * (round_(a, 5.0, 2.0) - 0.5) - R) * 85.0) * mix(1.0, step(0.35, round_(a, 3.0, 8.0)) * 0.5, br);
        vec3 c = mix(vec3(0.62, 0.42, 1.0), vec3(1.0), clamp(cx, 0.0, 1.0)) * min(cx, 1.5) + mix(vec3(0.75, 0.80, 1.0), vec3(0.5), br) * ring;
        c += RED * 0.75 * exp(-abs(r - R - 0.035) * 55.0) * (1.0 - br);
        c += vec3(0.16, 0.16, 0.20) * smoothstep(0.10, 0.02, abs(r - 0.60)) * smoothstep(0.42, 0.62, round_(a, 14.0, 5.0)) * (1.0 - br);
        c += vec3(0.7, 0.75, 0.9) * dust * (0.25 + 0.6 * br);
        if (br > 0.5) {
            // splinters where he was
            vec2 q = p * vec2(26.0, 17.0);
            vec2 i = floor(q), f = fract(q) - 0.5;
            float k = step(0.60, hash(i + 2.0)) * step(abs(f.x) + abs(f.y) * 0.7, 0.36) * smoothstep(0.36, 0.05, length(p * vec2(1.6, 0.8)));
            c = max(c, vec3(0.85, 0.88, 1.0) * k);
        }
        return c;
    }
    // the negative
    vec2 gg = floor(p * 5.0), oo = vec2(hash(gg), hash(gg + 7.0));
    float d = length(fract(p * 5.0) - 0.2 - 0.6 * oo) + step(hash(gg + 3.0), 0.35);
    vec3 c = vec3(0.93 - 0.05 * r) - exp(-d * 13.0) * 0.85;
    c -= vec3(0.45, 0.42, 0.62) * exp(-abs(p.x) * 110.0) * smoothstep(1.4, 0.2, abs(p.y));
    float y = p.y + 0.48 + 0.012 * (noise(vec2(p.x * 9.0, 2.0)) - 0.5);
    c -= ink(0.034 * smoothstep(1.05, 0.0, abs(p.x)) * (0.4 + streaks(vec2(p.x * 4.0, y * 60.0))) - abs(y));
    vec2 q = p * vec2(24.0, 18.0), i = floor(q), f = fract(q) - 0.5;
    c -= step(0.70, hash(i + 5.0)) * step(abs(f.x) + abs(f.y), 0.34) * smoothstep(0.30, 0.05, length((p + vec2(0.0, 0.18)) * vec2(1.8, 0.8)));
    return max(c, 0.0);
}

// a black stone: how deep inside
float stone(vec2 p, vec2 c, float s, float seed, float rot) {
    vec2 q = turn(p - c, rot);
    float d = -1.0;
    for (int i = 0; i < 6; i++) {
        float g = (float(i) + 0.7 * hash(vec2(seed, float(i)))) * PI / 3.0;
        d = max(d, dot(q, vec2(cos(g), sin(g))) - s * (0.62 + 0.38 * hash(vec2(seed + 3.0, float(i)))));
    }
    return -d;
}

// the night behind the blast: violet, torn clouds, a low black line of trees
vec3 night(vec2 p, float t) {
    float n = fbm(vec2(p.x * 1.1 + t * 0.01, p.y * 3.2)), m = fbm(vec2(p.x * 2.3 - t * 0.015, p.y * 6.0) + 9.0);
    vec3 c = mix(vec3(0.05, 0.02, 0.14), vec3(0.20, 0.07, 0.34), smoothstep(0.9, -0.5, p.y));
    c = mix(c, vec3(0.015, 0.01, 0.05), smoothstep(0.48, 0.66, n));
    c += vec3(0.20, 0.12, 0.38) * smoothstep(0.55, 0.75, m) * smoothstep(0.9, 0.0, p.y) * 0.5;
    float side = smoothstep(0.5, 1.3, abs(p.x)), tree = -0.50 + 0.10 * fbm(vec2(p.x * 5.0, 1.0)) * side + 0.05 * noise(vec2(p.x * 26.0, 3.0)) * side;
    return mix(c, vec3(0.012, 0.005, 0.03), ink(tree - p.y));
}

vec3 earth(vec2 p) {
    float d = max(0.02, -0.58 - p.y), n = fbm(vec2(p.x / d * 0.9, 1.0 / d) * 3.0);
    return mix(vec3(0.02, 0.012, 0.035), vec3(0.11, 0.07, 0.13), n * smoothstep(0.0, 0.3, d));
}

// ---- 11: the dome of white; t = ticks since it broke out
vec3 dome(vec2 p, float t) {
    vec2 q = p - vec2(0.0, -0.58);
    float r = length(q), a = atan(q.y, q.x);
    float R = 0.85 + 0.20 * t, ray = round_(a, 9.0, 2.0) * 0.6 + round_(a, 24.0, 7.0) * 0.4;
    vec3 c = mix(night(p, t) + vec3(0.30, 0.0, 0.34), vec3(0.55, 0.05, 0.68), exp(-max(0.0, r - R) * 1.6));
    // long white rays into the sky, soft
    c = mix(c, vec3(0.93, 0.80, 1.0), smoothstep(0.50, 0.72, ray) * smoothstep(2.3, 0.6, r) * 0.75);
    // the ring of magenta that runs out, a red edge
    float ring = smoothstep(0.30, 0.02, abs(r - R * 0.96 + 0.10));
    c = mix(c, vec3(0.95, 0.05, 0.90), ring * 0.85);
    c = mix(c, RED, smoothstep(0.045, 0.01, abs(r - R - 0.03)) * 0.85);
    float lit = 0.80 * R + 0.60 * (ray - 0.45) - 0.05 * t;
    c = mix(c, vec3(1.0), smoothstep(lit + 0.22, lit - 0.06, r));
    // shards of light blue at its foot
    float sh = ink(0.22 * pow(noise(vec2(p.x * 22.0, 2.0 + floor(t))), 2.0) * smoothstep(0.75, 0.2, abs(p.x)) - q.y) * step(0.0, q.y);
    c = mix(c, vec3(0.65, 0.95, 1.0), sh * 0.75);
    for (int i = 0; i < 12; i++) {
        float f = float(i), k = t * (0.03 + 0.05 * hash(vec2(f, 3.0)));
        vec2 o = vec2((hash(vec2(f, 1.0)) - 0.5) * 0.42, -0.56 + 0.30 * hash(vec2(f, 2.0)) + k);
        c = mix(c, vec3(0.16, 0.22, 0.42), ink(stone(p, o, 0.014 + 0.018 * hash(vec2(f, 5.0)), f, f + t * 0.1)));
    }
    if (q.y < 0.0) {
        float g = fbm(vec2(p.x * 1.2, q.y * 14.0)), w = smoothstep(0.30, 0.52, g + 0.45 * exp(q.y * 5.0) + 0.15 * (1.0 - abs(p.x)));
        c = mix(earth(p), vec3(1.0, 0.96, 1.0), w * smoothstep(-0.38, -0.10, q.y));
    }
    return c;
}

// ---- 12: the column; t = ticks since it stood; z 0 .. 1 = it opens like a fan
vec3 column(vec2 p, float t, float z) {
    vec3 c = p.y > -0.58 ? night(p, t) : earth(p);
    vec2 q = p - vec2(0.0, -0.58);
    // the ring still running out, the pale edge of a moon
    float R = 1.05 + 0.20 * t;
    c = mix(c, MAGENTA, smoothstep(0.02, 0.004, abs(length(q) - R)) * step(0.0, q.y) * (1.0 - z));
    c += vec3(0.14, 0.16, 0.24) * smoothstep(0.02, 0.0, abs(length(p - vec2(-1.05, 0.35)) - 0.62)) * step(0.0, q.y) * z;
    c += vec3(0.05, 0.10, 0.55) * exp(-length(q * vec2(0.8, 0.9))) * (0.6 + z);
    // the light: blades standing side by side, leaning out as it opens
    float w0 = mix(0.36, 0.42, z), lean = mix(0.10, 0.62, z), y = max(0.0, q.y), half_ = w0 + lean * y, u = q.x / half_;
    float rr = y * 0.9 - t * 0.55, s = streaks(vec2(rr * 0.5, u * 9.0 + 30.0)), s2 = streaks(vec2(rr * 0.9 + 5.0, u * 27.0));
    float edge = 1.0 - abs(u) - 0.30 * s2 * (0.35 + y), in_ = ink(edge) * step(0.0, q.y);
    vec3 l = mix(vec3(0.22, 0.30, 0.95), vec3(0.55, 0.72, 1.0), smoothstep(0.34, 0.46, s));
    l = mix(l, vec3(0.93, 0.97, 1.0), smoothstep(0.46, 0.58, s + 0.22 * (1.0 - abs(u)) - 0.10 * z));
    l = mix(l, vec3(0.04, 0.03, 0.20), ink(s2 - 0.72 + 0.04 * z) * smoothstep(0.05, 0.5, y));
    l = mix(l, vec3(0.25, 0.92, 1.0), exp(-y * 4.5) * 0.85);
    l = mix(l, RED, smoothstep(0.075, 0.03, edge) * 0.9);
    c = mix(c, l, in_);
    c += vec3(0.10, 0.22, 0.95) * exp(-max(0.0, abs(u) - 1.0) * 5.0) * (1.0 - in_) * step(0.0, q.y) * 0.6;
    // beams far out when it is open
    float fa = atan(q.x, q.y + 0.25), far = ink(round_(fa * 2.0, 16.0, 4.0) - 0.64) * smoothstep(0.75, 0.9, abs(fa) + 0.2) * smoothstep(1.35, 1.1, abs(fa) + 0.1);
    c = mix(c, vec3(0.28, 0.36, 0.44), far * z * 0.8 * step(0.0, q.y) * (1.0 - in_));
    // its foot: torn light
    float ft = 0.06 + 0.14 * noise(vec2(p.x * 13.0, t * 0.5)) + 0.07 * noise(vec2(p.x * 37.0, t * 0.8));
    c = mix(c, vec3(0.75, 1.0, 1.0), ink(ft * smoothstep(w0 + 0.22, w0 - 0.10, abs(p.x)) - abs(q.y) * (q.y < 0.0 ? 4.0 : 1.0)));
    // flames on the ground: blue ones, magenta and red ones
    for (int i = 0; i < 9; i++) {
        float f = float(i), sd = mod(f, 2.0) * 2.0 - 1.0, x0 = sd * (0.48 + 0.15 * f + 0.10 * hash(vec2(f, 1.0))) * (1.0 + 0.35 * z), sz = (0.20 + 0.16 * hash(vec2(f, 4.0))) * (1.0 + 0.9 * z);
        vec2 e = vec2(p.x - x0, q.y + 0.04 * z) / sz;
        if (abs(e.x) > 1.0 || e.y < -0.15 || e.y > 2.0) continue;
        float n = fbm(vec2(e.x * 2.2 + f * 7.0, e.y * 1.6 - t * 0.28)), h = 0.95 - abs(e.x) * (0.9 + 0.7 * e.y) - e.y * 0.52 + (n - 0.5) * 2.1;
        h *= smoothstep(-0.15, 0.05, e.y);
        vec3 k = mod(f, 3.0) < 1.5 ? mix(mix(vec3(0.04, 0.10, 0.90), CYAN, smoothstep(0.3, 0.6, h)), PALE, smoothstep(0.65, 0.95, h)) : mix(mix(RED, vec3(1.0, 0.15, 0.75), smoothstep(0.2, 0.5, h)), vec3(1.0, 0.88, 1.0), smoothstep(0.65, 0.95, h));
        c = mix(c, k, smoothstep(0.10, 0.20, h) * 0.95);
    }
    // black stones going up, faster the nearer
    for (int i = 0; i < 26; i++) {
        float f = float(i), big = hash(vec2(f, 8.0)), v = 0.045 + 0.06 * hash(vec2(f, 2.0)), y0 = mod((t + 12.0 * hash(vec2(f, 6.0))) * v * (1.0 + z), 1.9) - 0.65;
        float x0 = (hash(vec2(f, 1.0)) - 0.5) * (1.1 + 1.5 * z) * (1.0 + 0.5 * (y0 + 0.6));
        float d = stone(p, vec2(x0, y0), (0.016 + 0.055 * big * big) * (1.0 + 0.9 * z), f, f + t * 0.06 * (big - 0.5));
        c = mix(c, vec3(0.010, 0.006, 0.035), ink(d));
    }
    // the two great ones that pass before the eye
    if (z > 0.35) {
        float k = ramp(0.35, 1.0, z);
        c = mix(c, vec3(0.006, 0.0, 0.02), ink(stone(p, vec2(-1.75 + 0.45 * k, -0.95 + 0.75 * k), 0.62 + 0.20 * k, 3.0, 0.3 + 0.4 * k)));
        c = mix(c, vec3(0.006, 0.0, 0.02), ink(stone(p, vec2(1.65 - 0.45 * k, -1.35 + 0.85 * k), 0.60 + 0.22 * k, 8.0, 0.9 - 0.4 * k)));
    }
    return c;
}

// ---- 14: light left in the air over the world: slanting rays of pale blue that thin out, motes; z = how strong
vec4 shafts(vec2 p, float t, float z) {
    vec4 o = vec4(0.0);
    for (int i = 0; i < 11; i++) {
        float f = float(i), x0 = -1.5 + 0.30 * f + 0.2 * hash(vec2(f, 1.0)), lean = 0.28 * (x0 - 0.4), top = 0.75 + 0.5 * hash(vec2(f, 2.0));
        float y = p.y + 0.35, u = p.x - x0 - lean * y - 0.05 * (noise(vec2(p.y * 3.0 - t * 0.15, f * 5.0)) - 0.5);
        float w = 0.055 * (0.5 + hash(vec2(f, 3.0))) * max(0.05, 1.0 - 0.6 * y / top), n = streaks(vec2(p.y * 1.6 - t * 0.1 + f, u * 40.0 + f * 9.0));
        float k = smoothstep(w, w * 0.2, abs(u)) * smoothstep(0.35, 0.62, n + 0.2) * smoothstep(-0.1, 0.05, y) * smoothstep(top, top * 0.4, y);
        o += vec4(mix(vec3(0.20, 0.70, 1.0), vec3(0.80, 1.0, 1.0), smoothstep(0.5, 0.8, n)), 0.35) * k * 0.7;
        o += vec4(RED, 0.2) * smoothstep(0.012, 0.0, abs(abs(u) - w)) * k * 0.8;
    }
    vec2 q = p * 8.0 + vec2(0.0, -t * 0.10), g = floor(q), h = vec2(hash(g), hash(g + 7.0));
    float d = length(fract(q) - 0.2 - 0.6 * h);
    o.rgb += vec3(0.35, 0.95, 1.0) * smoothstep(0.10, 0.02, d) * step(0.45, hash(g + 3.0)) * (0.4 + 0.6 * max(0.0, sin(t * 0.4 + 30.0 * h.x)));
    return o * z;
}

void main() {
    int mode = int(Ult.x + 0.5);
    float t = Ult.y, z = Ult.z, w = Ult.w;
    vec2 p = texCoord0;
    vec4 o;
    if (mode == 0) o = vec4(room(p, t, z), 1.0);
    else if (mode == 1) o = vortex(p, t, z);
    else if (mode == 2) o = threads(p, t, z, w);
    else if (mode == 3) o = ball(p, t, z);
    else if (mode == 4) o = vec4(eye(p, t), 1.0);
    else if (mode == 5) o = vec4(slash(p, t, z), 1.0);
    else if (mode == 6) o = vec4(storm(p, t, z), 1.0);
    else if (mode == 7) o = dashes(p, t, z);
    else if (mode == 8) o = wakes(p, t, z);
    else if (mode == 9) o = vec4(spiral(p, t, z), 1.0);
    else if (mode == 10) o = vec4(nova(p, t, z), 1.0);
    else if (mode == 11) o = vec4(dome(p, t), 1.0);
    else if (mode == 12) o = vec4(column(p, t, z), 1.0);
    else if (mode == 14) o = shafts(p, t, z);
    else o = vec4(1.0);
    o = clamp(o, 0.0, 1.0);
    o *= vec4(vertexColor.rgb, 1.0) * vertexColor.a;
    if (o.r + o.g + o.b + o.a < 0.003) discard;
    fragColor = vec4(lighter(o.rgb), o.a);
}
