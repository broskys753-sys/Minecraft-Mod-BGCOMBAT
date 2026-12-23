#version 150

#moj_import <bgblades:sr_light.glsl>

// 0.104: the pictures of the Supernova (client/fx/SrNovaFx), after the user's "Video Project 19": what stands behind the bodies (kinds 0, 1, 3, 4, 5, 10: the
// whole screen, uv = the place on it, y -1..1, x as wide as the screen is) and what hangs in the world (the others: uv -1..1 over the piece; the beam: x 0..1
// along it; the column: blocks). No images: everything is worked out for the moment of the frame.
// colour = (seed, how far along 0..1, kind / 16, strength). Ult = (time in ticks, the middle of the lines x, y, 0). Colours go out premultiplied: alpha 0 = pure light.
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

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float fbm(vec2 p) {
    return 0.5 * noise(p) + 0.3 * noise(p * 2.1 + 7.0) + 0.2 * noise(p * 4.3 + 19.0);
}

float ss(float a, float b, float x) {
    float t = clamp((x - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

// round the circle without a seam: cells of angle, n of them
float cells(float th, float n, float k) {
    float a = th / FULL * n, i = floor(a), f = fract(a);
    f = f * f * (3.0 - 2.0 * f);
    return mix(hash(vec2(mod(i, n), k)), hash(vec2(mod(i + 1.0, n), k)), f);
}

// navy, blue, azure, cyan, white
vec3 cold(float h) {
    vec3 c = mix(vec3(0.008, 0.012, 0.085), vec3(0.03, 0.12, 0.62), ss(0.0, 0.32, h));
    c = mix(c, vec3(0.06, 0.55, 1.0), ss(0.28, 0.58, h));
    c = mix(c, vec3(0.42, 0.95, 1.0), ss(0.55, 0.8, h));
    return mix(c, vec3(1.0), ss(0.78, 1.0, h));
}

// ---- 0: all red: broad bars of it standing behind his foot, the floor in black strokes
vec3 red(vec2 p, float t) {
    float bars = noise(vec2(p.x * 2.6 + 3.0, 0.5)), thin = noise(vec2(p.x * 11.0, 4.0));
    vec3 c = mix(vec3(0.42, 0.0, 0.01), vec3(0.93, 0.0, 0.01), ss(0.42, 0.50, bars + 0.10 * (thin - 0.5)));
    float low = ss(0.15, -0.35, p.y), ink = fbm(vec2(p.x * 2.4, p.y * 15.0 / (0.55 + max(-p.y, 0.0))));
    c = mix(c, vec3(0.07, 0.0, 0.01), low * ss(0.50, 0.56, ink));
    // dim shapes standing there
    float s = fbm(vec2(p.x * 5.0 + 9.0, p.y * 3.0));
    return mix(c, vec3(0.30, 0.0, 0.01), 0.65 * ss(0.52, 0.60, s) * ss(-0.3, 0.0, p.y) * ss(0.6, 0.2, p.y));
}

// ---- 1: pillars of light on both sides of him: first white out of the dark, then all blue and cyan with violet edges
vec3 pillars(vec2 p, float l, float t) {
    float x = abs(p.x - 0.03), n = noise(vec2(p.x * 9.0 + 5.0, t * 0.25)), w = noise(vec2(p.x * 26.0, p.y * 0.5 + t * 0.6));
    vec3 c = mix(vec3(0.012, 0.014, 0.055), vec3(0.03, 0.07, 0.25), ss(-1.0, 1.0, p.y));
    float a = ss(0.05, 0.30, l), edge = 1.55 - 0.55 * a;
    c = mix(c, vec3(0.90, 0.95, 1.0), a * ss(edge - 0.32, edge + 0.05, x + 0.10 * (w - 0.5)));
    c = mix(c, vec3(1.0), ss(0.02, 0.10, l) * ss(0.17, 0.05, x) * ss(-0.2, 0.3, p.y));
    float b = ss(0.40, 0.70, l);
    vec3 q = mix(vec3(0.05, 0.10, 0.62), vec3(0.38, 0.62, 1.0), ss(0.3, 0.75, n));
    q = mix(q, vec3(0.10, 0.95, 1.0), ss(0.72, 0.76, x + 0.35 * (noise(vec2(p.x * 4.0, 2.0)) - 0.5)));
    q = mix(q, vec3(0.95, 0.98, 1.0), ss(0.62, 0.72, noise(vec2(p.x * 7.0 + 31.0, 8.0))) * (1.0 - ss(0.6, 1.0, l) * 0.6));
    q = mix(q, vec3(0.92, 0.10, 0.72), ss(0.035, 0.0, abs(noise(vec2(p.x * 4.0, 2.0)) - 0.42)) * ss(0.6, 0.9, l) * 0.8);
    return mix(c, q, b);
}

// ---- 2: a column of energy out of a hexagon of the crystal: torn strips of red and black streaming upwards, cyan ones between. It shoots up (l < 0.14),
// stands, then is torn away from below (l > 0.5) and leaves the copy there. p in blocks: round it, and up
vec4 column(vec2 p, float l, float seed, float t) {
    float s = seed * 90.0, bend = 0.10 * (noise(vec2(p.x * 3.0 + s, p.y * 0.9 - t * 0.5)) - 0.5), x = p.x + bend;
    float strip = noise(vec2(x * 6.0 + s, p.y * 0.06 + 7.0)), fine = noise(vec2(x * 26.0 + s, p.y * 0.7 - t * 0.6)), flow = noise(vec2(x * 10.0 + s, p.y * 0.42 - t * 0.45));
    float top = 14.0 * ss(0.0, 0.14, l) + 1.8 * (fine - 0.5) + 1.6 * (strip - 0.5), k = clamp((l - 0.5) * 2.0, 0.0, 1.0);
    float cut = k <= 0.0 ? -9.0 : -1.2 + 14.5 * pow(k, 1.3) * (0.6 + 0.8 * noise(vec2(p.x * 1.7 + s, 17.0))) + 2.6 * (fine - 0.5);
    float a = ss(top, top - 0.6, p.y) * ss(cut, cut + 0.6, p.y) * ss(0.30, 0.35, 0.5 * strip + 0.4 * flow + 0.1 * fine);
    vec3 c = mix(vec3(0.03, 0.0, 0.02), vec3(0.40, 0.0, 0.015), ss(0.40, 0.46, 0.5 * strip + 0.4 * flow + 0.1 * fine));
    c = mix(c, vec3(0.86, 0.015, 0.02), ss(0.50, 0.55, 0.5 * strip + 0.5 * flow + 0.26 * (fine - 0.5)));
    c = mix(c, vec3(1.0, 0.16, 0.10), ss(0.72, 0.77, 0.45 * strip + 0.55 * flow + 0.14 * (fine - 0.5)));
    float cy = ss(0.86, 0.90, noise(vec2(x * 5.5 + 40.0 + s, 29.0)) + 0.10 * (fine - 0.5));
    c = mix(c, mix(vec3(0.05, 0.22, 1.0), vec3(0.20, 0.92, 1.0), ss(0.40, 0.58, flow)), cy);
    a = max(a, cy * ss(cut - 1.5, cut, p.y) * ss(top, top - 0.6, p.y));
    a *= 1.0 - ss(0.86, 1.0, l);
    // the light of the crystal at its foot
    vec3 q = c * a + vec3(0.04, 0.30, 0.85) * exp(-p.y * 1.6) * ss(0.0, 0.1, l) * (1.0 - ss(0.45, 0.8, l));
    return vec4(q, a * (1.0 - 0.45 * cy));
}

// ---- 12: a thin pillar of light, cyan with violet at its side: v = up it, -1..1
vec4 pillar(vec2 p, float l, float seed, float t) {
    float up = (p.y + 1.0) * 0.5, top = ss(0.0, 0.18, l) * (0.55 + 0.6 * seed), n = noise(vec2(up * 9.0 - t * 0.5, seed * 60.0));
    float on = ss(top, top - 0.05, up) * ss(-0.02, 0.0, up - 1.2 * ss(0.6, 1.0, l)), x = abs(p.x);
    float core = ss(0.34, 0.20, x + 0.10 * (n - 0.5));
    vec3 c = mix(vec3(0.05, 0.75, 1.0), vec3(0.85, 1.0, 1.0), ss(0.16, 0.04, x));
    c = mix(c, vec3(0.45, 0.12, 1.0), ss(0.10, 0.24, p.x) * 0.8);
    return vec4(c * core * on + vec3(0.03, 0.22, 0.9) * exp(-x * 4.0) * ss(1.0, 0.6, x) * on * 0.8, core * on * 0.7);
}

// ---- 3: the seal: on black, a cyan sun in a red ring, blue hairs of light round it
vec3 seal(vec2 p, float l, float t) {
    float r = length(p) / (1.02 + 0.12 * l), th = atan(p.y, p.x) + 3.14159265;
    float a = cells(th, 150.0, 1.0), b = cells(th, 64.0, 2.0), e = 0.09 * (a - 0.5) + 0.10 * (b - 0.5);
    vec3 c = vec3(0.0);
    c = mix(c, vec3(0.20, 0.52, 1.0) * (0.5 + 0.9 * a), ss(0.45, 0.62, a) * ss(0.86, 0.92, r + e) * ss(1.12, 1.02, r - e * 1.6));
    c = mix(c, vec3(0.90, 0.0, 0.03), ss(0.84, 0.79, r + e));
    c = mix(c, vec3(1.0, 0.18, 0.72), ss(0.54, 0.46, r + 1.3 * e));
    c = mix(c, vec3(0.78, 0.42, 1.0), ss(0.45, 0.40, r + 1.3 * e));
    return mix(c, vec3(0.10, 0.92, 1.0), ss(0.40, 0.33, r + 1.1 * e));
}

// ---- 4: lines of speed out of one point; seed < 0.5: white and violet over crimson dark, > 0.5: blue on blue, a few red
vec3 speed(vec2 p, float l, float seed, float t) {
    p -= Ult.yz;
    float r = max(length(p), 0.001), th = atan(p.y, p.x) + 3.14159265, lr = log(r), lit = 0.0, pale = 0.0;
    bool deep = seed > 0.5;
    for (int i = 0; i < 4; i++) {
        float n = i == 0 ? 46.0 : i == 1 ? 90.0 : i == 2 ? 150.0 : 230.0, a = th / FULL * n, id = mod(floor(a), n), f = abs(fract(a) - 0.5) * 2.0;
        float h = hash(vec2(id, float(i) + 3.0)), h2 = hash(vec2(id + 9.0, float(i) + 11.0));
        // each a dash on its way out
        float run = fract(lr * (0.42 + 0.3 * h2) - t * (0.045 + 0.05 * h) + h * 7.0), dash_ = ss(0.0, 0.10, run) * ss(0.30 + 0.45 * h2, 0.10, run);
        float w = ss(0.30 + 0.62 * h, 0.05, f) * step(0.34, h2);
        lit = max(lit, w * dash_ * ss(0.05 + 0.10 * h, 0.40 + 0.2 * h2, r));
        pale = max(pale, w * dash_ * step(0.80, h));
    }
    float haze = fbm(vec2(th * 3.0, lr * 1.5 - t * 0.06));
    vec3 c;
    if (deep) {
        c = mix(vec3(0.006, 0.012, 0.12), vec3(0.03, 0.17, 0.62), ss(0.15, 1.3, r + 0.7 * (haze - 0.5)));
        c = mix(c, cold(0.35 + 0.65 * lit), ss(0.10, 0.75, lit));
        c = mix(c, vec3(0.62, 0.16, 0.30), 0.75 * ss(0.80, 0.86, cells(th, 23.0, 5.0)) * ss(0.25, 0.7, r) * (1.0 - lit));
        c += vec3(0.0, 0.16, 0.20) * ss(0.55, 0.8, cells(th, 15.0, 8.0)) * ss(0.2, 0.9, r);
    } else {
        c = mix(vec3(0.05, 0.02, 0.11), vec3(0.40, 0.03, 0.17), ss(0.40, 0.62, haze) * ss(0.2, 0.8, r));
        c = mix(c, vec3(0.07, 0.10, 0.42), ss(0.45, 0.65, fbm(p * 1.4 + 4.0)));
        c = mix(c, mix(vec3(0.42, 0.42, 1.0), vec3(0.94, 0.97, 1.0), ss(0.35, 0.8, lit)), ss(0.08, 0.6, lit));
        c = mix(c, vec3(1.0), pale * 0.7);
    }
    return mix(c, vec3(0.93, 0.98, 1.0), l * (0.55 + 0.45 * ss(0.0, 0.5, haze + lit)));
}

// ---- 5: the rush: broad blades of light slanting down across everything; l = how white it has become
vec3 rush(vec2 p, float l, float t) {
    float q = 0.62, x = p.x * cos(q) - p.y * sin(q), y = p.x * sin(q) + p.y * cos(q), lit = 0.0, white = 0.0;
    for (int i = 0; i < 4; i++) {
        float n = i == 0 ? 3.2 : i == 1 ? 6.5 : i == 2 ? 13.0 : 25.0, a = y * n + float(i) * 3.7, id = floor(a), f = abs(fract(a) - 0.5) * 2.0, h = hash(vec2(id + 40.0, float(i))), h2 = hash(vec2(id + 90.0, float(i) + 5.0));
        float run = fract(x * (0.16 + 0.12 * h) - t * (0.11 + 0.10 * h2) + h2 * 5.0), on = ss(0.0, 0.05, run) * ss(0.45 + 0.4 * h, 0.30, run) * step(0.40 - 0.35 * l, h2);
        float w = ss(0.92, 0.45, f) * on;
        lit = max(lit, w * (0.55 + 0.45 * h));
        white = max(white, w * step(0.62 - 0.4 * l, h) * ss(0.75, 0.25, f));
    }
    float haze = fbm(vec2(x * 0.7 - t * 0.12, y * 5.0));
    vec3 c = mix(vec3(0.006, 0.012, 0.13), vec3(0.03, 0.15, 0.55), ss(0.35, 0.7, haze));
    c = mix(c, vec3(0.42, 0.10, 0.26), 0.7 * ss(0.66, 0.74, noise(vec2(x * 0.5 - t * 0.1, y * 9.0 + 50.0))));
    c = mix(c, vec3(0.08, 0.55, 1.0), ss(0.10, 0.45, lit));
    c = mix(c, vec3(0.35, 0.92, 1.0), ss(0.55, 0.85, lit));
    c = mix(c, vec3(0.94, 1.0, 1.0), white);
    return mix(c, vec3(0.95, 1.0, 1.0), ss(0.15, 1.0, l * 1.25 + 0.35 * (haze - 0.5) * (1.0 - l)));
}

// ---- 6: where a blow lands in the air: a ball of cyan light, sharp white splinters with red edges, then shells of teal broken up
vec4 ball(vec2 p, float l, float seed) {
    float r = length(p), th = atan(p.y, p.x) + 3.14159265, open = 1.0 - exp(-7.0 * (l + 0.05)), gone = ss(0.45, 1.0, l);
    vec4 c = vec4(0.0);
    // the light round it
    c.rgb += vec3(0.04, 0.42, 0.95) * exp(-r * 3.6) * ss(1.0, 0.6, r) * (1.0 - gone);
    // teal shell
    float shell = 0.30 + 0.42 * l, bits = fbm(vec2(cells(th, 26.0, seed * 50.0) * 6.0, r * 7.0 + seed * 20.0));
    float s = ss(0.13, 0.05, abs(r - shell)) * ss(0.42, 0.50, bits - 0.25 * gone) * ss(0.12, 0.30, l) * (1.0 - gone);
    c = mix(c, vec4(mix(vec3(0.0, 0.45, 0.62), vec3(0.25, 0.95, 1.0), ss(0.5, 0.62, bits)), 1.0), s * 0.85);
    // splinters
    for (int k = 0; k < 2; k++) {
        float n = k == 0 ? 46.0 : 27.0, a = th / FULL * n + float(k) * 0.4;
        for (int o = -1; o <= 1; o++) {
            float id = mod(floor(a) + float(o), n), h = hash(vec2(id + 3.0, seed * 91.0 + float(k))), h2 = hash(vec2(id + 7.0, seed * 47.0 + float(k)));
            float at = (floor(a) + float(o) + 0.2 + 0.6 * h2 - float(k) * 0.4) / n * FULL, R = (0.40 + 0.56 * h) * open, in_ = R * mix(0.45 + 0.3 * h2, 0.90, ss(0.10, 0.9, l));
            float u = (r - in_) / max(R - in_, 0.001);
            if (u <= 0.0 || u >= 1.0 || h2 < 0.42) continue;
            float d = abs(sin(th - at)) * r, w = 0.019 * (0.5 + h) * (u < 0.35 ? u / 0.35 : (1.0 - u) / 0.65), px = fwidth(r) + 0.001, on = clamp((w - d) / px + 0.5, 0.0, 1.0);
            vec3 q = mix(vec3(1.0, 0.30, 0.26), vec3(1.0, 0.95, 0.92), ss(0.10, 0.40, 1.0 - d / max(w, 0.0005)));
            c = mix(c, vec4(q, 1.0), on * (1.0 - ss(0.75, 1.0, l)));
        }
    }
    // the ball
    float R = 0.30 * open * (1.0 - ss(0.12, 0.60, l)) * (0.86 + 0.28 * cells(th, 17.0, seed * 33.0)), e = fwidth(r) + 0.01;
    c = mix(c, vec4(mix(vec3(0.95, 1.0, 1.0), vec3(0.10, 0.85, 1.0), ss(0.35, 1.0, r / max(R, 0.001) + 0.4 * (noise(p * 14.0 + seed * 30.0) - 0.5))), 1.0), ss(R + e, R - e, r) * step(0.01, R));
    return c;
}

// ---- 7: a great thin ring; seed > 0.6: of dashes
vec4 ring(vec2 p, float l, float seed) {
    float r = length(p), th = atan(p.y, p.x) + 3.14159265, w = fwidth(r), d = abs(r - 0.93), a;
    if (seed > 0.6) a = ss(0.022 + w, 0.014, d) * ss(0.30, 0.18, abs(fract(th / FULL * 72.0) - 0.5)) * ss(0.35, 0.5, cells(th, 9.0, seed * 40.0) + 0.1);
    else a = ss(0.010 + 1.4 * w, 0.004, d) * (0.55 + 0.45 * ss(0.2, 0.7, cells(th, 5.0, seed * 60.0)));
    a *= 1.0 - ss(0.55, 1.0, l);
    return vec4(mix(vec3(0.20, 0.75, 1.0), vec3(0.92, 1.0, 1.0), 0.45) * a, a * 0.8);
}

// ---- 8: a glare: two thin lines of light crossed
vec4 glare(vec2 p, float l) {
    float k = sin(3.14159 * min(l * 1.25, 1.0));
    float a = pow(max(1.0 - abs(p.x), 0.0), 1.5) * exp(-abs(p.y) * 95.0) + pow(max(1.0 - abs(p.y), 0.0), 1.5) * exp(-abs(p.x) * 95.0) + exp(-length(p) * 26.0);
    return vec4(vec3(0.55, 0.92, 1.0) * min(a * k, 1.2), 0.0);
}

// ---- 9: a firework: hairs of light all round a glowing heart; seed: rose, white, gold-green
vec4 firework(vec2 p, float l, float seed, float t) {
    float r = length(p), th = atan(p.y, p.x) + 3.14159265, a = 0.0, open = 1.0 - exp(-5.0 * (l + 0.08));
    for (int i = 0; i < 3; i++) {
        float n = i == 0 ? 60.0 : i == 1 ? 96.0 : 140.0, q = th / FULL * n, id = mod(floor(q), n), h = hash(vec2(id, seed * 70.0 + float(i))), f = abs(fract(q) - 0.5) * 2.0;
        float to = (0.55 + 0.42 * h) * open, from = to * (0.25 + 0.45 * l);
        a = max(a, ss(0.9, 0.1, f) * ss(from, from + 0.12, r) * ss(to, to - 0.16, r) * (0.45 + 0.55 * h));
    }
    vec3 heart = seed < 0.4 ? vec3(1.0, 0.45, 0.50) : seed < 0.75 ? vec3(0.75, 0.97, 1.0) : vec3(0.75, 1.0, 0.80), hair = seed < 0.4 ? vec3(0.92, 0.70, 0.92) : seed < 0.75 ? vec3(0.45, 0.75, 1.0) : vec3(0.50, 0.90, 0.88);
    float left = 1.0 - ss(0.6, 1.0, l), g = exp(-r * r * 22.0) * 1.15 + 0.35 * exp(-r * 5.0) * ss(1.0, 0.5, r);
    return vec4((hair * a * 0.95 + heart * g + vec3(1.0) * exp(-r * r * 110.0)) * left, a * 0.35 * left);
}

// ---- 10: behind his face: the night, soft blue flames and embers drifting in it
vec3 night(vec2 p, float t) {
    vec3 c = mix(vec3(0.012, 0.012, 0.055), vec3(0.17, 0.02, 0.045), ss(0.45, 0.7, fbm(p * vec2(1.6, 1.0) + 3.0)));
    c = mix(c, vec3(0.05, 0.07, 0.30), 0.8 * ss(0.5, 0.75, fbm(p * 1.3 + vec2(20.0, -t * 0.01))));
    for (int i = 0; i < 16; i++) {
        float h = hash(vec2(float(i), 3.0)), h2 = hash(vec2(float(i), 9.0)), h3 = hash(vec2(float(i), 21.0));
        vec2 at = vec2((h * 2.0 - 1.0) * 1.9, mod(h2 * 2.6 + t * 0.006 * (0.5 + h3), 2.6) - 1.3), d = p - at;
        float R = 0.05 + 0.20 * h3 * h3;
        d += 0.45 * R * (vec2(noise(p * 6.0 + h * 40.0 + t * 0.02), noise(p * 6.0 + h2 * 60.0)) - 0.5) * 2.0;
        d.y *= 0.75;
        float k = ss(R, R * 0.55, length(d));
        c = mix(c, mix(vec3(0.08, 0.28, 0.98), vec3(0.42, 0.80, 1.0), ss(R * 0.8, 0.0, length(d - vec2(0.0, R * 0.2)))), k * 0.95);
        c += vec3(0.02, 0.08, 0.40) * exp(-length(d) / R * 1.6);
    }
    for (int i = 0; i < 2; i++) {
        vec2 q = p * (i == 0 ? 9.0 : 15.0) + vec2(0.0, -t * (0.05 + 0.04 * float(i))), id = floor(q), f = fract(q) - 0.5;
        float h = hash(id + 50.0 * float(i));
        f += 0.6 * (vec2(hash(id + 3.0), hash(id + 8.0)) - 0.5);
        c += (h > 0.90 ? vec3(1.0, 0.35, 0.18) : vec3(0.45, 0.65, 1.0)) * step(0.86, h) * ss(0.15, 0.04, length(f));
    }
    return c;
}

// ---- 11: a beam: a blade of light, white in the middle, cyan at its edges, streaks along it. u along, its head at 1
vec4 beam(float u, float v, float l, float seed, float t) {
    float go = ss(0.0, 0.18, l), a = abs(v), n = noise(vec2(u * 7.0 - t * 1.1 + seed * 40.0, v * 7.0 + seed * 20.0)), f = noise(vec2(u * 2.0 - t * 1.1, v * 26.0 + seed * 70.0));
    float w = (0.90 - 0.55 * u) * (1.0 - 0.75 * ss(0.35, 1.0, l)), h = 1.0 - a / w + 0.75 * (n - 0.5) + 0.45 * (f - 0.5);
    h *= ss(go * 1.08, go * 1.08 - 0.10, u) * ss(0.0, 0.10, u - 0.8 * ss(0.5, 1.0, l));
    float e = fwidth(v) * 2.0 + 0.015, on = ss(0.10 - e, 0.10 + e, h);
    vec3 c = mix(vec3(0.05, 0.42, 1.0), vec3(0.12, 0.88, 1.0), ss(0.18, 0.30, h));
    c = mix(c, vec3(0.62, 0.98, 1.0), ss(0.34, 0.44, h));
    c = mix(c, vec3(0.98, 1.0, 1.0), ss(0.50, 0.60, h));
    float g = exp(-max(a - w * 0.7, 0.0) * 7.0) * ss(1.0, 0.7, a) * ss(0.0, 0.2, u) * ss(1.0, 0.85, u) * go * (1.0 - ss(0.5, 1.0, l));
    return vec4(c * on + vec3(0.02, 0.25, 0.70) * g * 0.6 * (1.0 - on), on * 0.95);
}

void main() {
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0, l = vertexColor.g, force = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec2 p = texCoord0;
    vec4 c = vec4(0.0);
    if (kind == 0) c = vec4(red(p, t), 1.0);
    else if (kind == 1) c = vec4(pillars(p, l, t), 1.0);
    else if (kind == 2) c = column(p, l, seed, t);
    else if (kind == 3) c = vec4(seal(p, l, t), 1.0);
    else if (kind == 4) c = vec4(speed(p, l, seed, t), 1.0);
    else if (kind == 5) c = vec4(rush(p, l, t), 1.0);
    else if (kind == 6) c = ball(p, l, seed);
    else if (kind == 7) c = ring(p, l, seed);
    else if (kind == 8) c = glare(p, l);
    else if (kind == 9) c = firework(p, l, seed, t);
    else if (kind == 10) c = vec4(night(p, t), 1.0);
    else if (kind == 12) c = pillar(p, l, seed, t);
    else c = beam(p.x, p.y, l, seed, t);
    c *= force;
    if (c.r + c.g + c.b + c.a < 0.004) discard;
    fragColor = vec4(lighter(c.rgb), c.a);
}
