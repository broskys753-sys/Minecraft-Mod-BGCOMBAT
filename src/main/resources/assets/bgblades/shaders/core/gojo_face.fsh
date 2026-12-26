#version 150

// 0.136: the second part of the red variant of Gojo's X (client/fx/GojoRedFx), after the user's video "RedVariant.mp4" (30 frames a second,
// 76 of them): his face upside down, painted over again and again by circles that close on the middle of the picture, red rays turning
// about it, the red sphere they leave, which shrinks to a point; the white one that grows out of that; its drops and lines.
// Sampler0 = the picture (his head and his right hand), Sampler1 = its depth; Ult = (frame of the video, width / height, brightness, how far off his face is).
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec4 Ult;
in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

// how far out each circle is, frame by frame (1 = the height of the picture)
const float ONE[27] = float[27](0.70, 0.70, 0.65, 0.55, 0.50, 0.455, 0.39, 0.385, 0.34, 0.295, 0.29, 0.255, 0.225, 0.20, 0.18, 0.168, 0.165, 0.155, 0.125, 0.11, 0.075, 0.055, 0.045, 0.03, 0.012, 0.0, 0.0);
const float TWO[31] = float[31](1.02, 0.90, 0.78, 0.69, 0.62, 0.56, 0.55, 0.485, 0.42, 0.375, 0.335, 0.30, 0.29, 0.26, 0.198, 0.195, 0.160, 0.116, 0.089, 0.052, 0.042, 0.041, 0.020, 0.018, 0.018, 0.021, 0.024, 0.024, 0.024, 0.025, 0.026); // (from frame 10)
const float THREE[12] = float[12](0.70, 0.57, 0.56, 0.365, 0.26, 0.19, 0.13, 0.096, 0.094, 0.06, 0.03, 0.0); // (from frame 23)
// (the small ring in the middle of the red sphere, from frame 23)
const float RING[8] = float[8](0.066, 0.052, 0.050, 0.043, 0.034, 0.028, 0.017, 0.0);
const float WHITE[17] = float[17](0.0, 0.022, 0.022, 0.026, 0.027, 0.031, 0.040, 0.047, 0.047, 0.048, 0.045, 0.052, 0.050, 0.028, 0.028, 0.037, 0.033); // (from frame 38)
// (the red ring round the white one, from frame 47)
const float ROUND[8] = float[8](0.066, 0.066, 0.065, 0.064, 0.049, 0.049, 0.049, 0.046);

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
    return noise(p) * 0.55 + noise(p * 2.3 + 17.0) * 0.28 + noise(p * 5.1 + 41.0) * 0.17;
}

float grey(vec3 c) {
    return dot(c, vec3(0.30, 0.59, 0.11));
}

// how much of what is there is his hand (nearer than his face): darker, as in the video
float hand = 0.0;

// what is there: rgb = its own colour, a = 0 nothing (behind him), 1 his head and his hand
vec4 scene(vec2 p) {
    vec2 uv = clamp(p / vec2(Ult.y, 1.0) + 0.5, 0.001, 0.999);
    float far = 0.05 / max(1.0 - texture(Sampler1, uv).r, 1e-5);
    hand = smoothstep(Ult.w - 0.17, Ult.w - 0.27, far);
    return far > Ult.w + 1.0 ? vec4(1.0, 1.0, 1.0, 0.0) : vec4(min(texture(Sampler0, uv).rgb * Ult.z, vec3(1.0)), 1.0);
}

// everything but darks and lights gone; the darks (and all lines) in one colour, the lights in the other
vec3 two(float l, vec3 dark, vec3 light) {
    return mix(dark, light, smoothstep(0.22, 0.80, l));
}

vec3 sepia(float l, vec4 s, float r, float f, float near) {
    vec3 c = mix(vec3(0.05, 0.025, 0.02), vec3(0.97, 0.86, 0.76), pow(smoothstep(0.10, 0.80, l), mix(1.0, 1.35, smoothstep(30.0, 44.0, f))));
    c *= mix(vec3(1.0), vec3(0.50, 0.36, 0.33), smoothstep(0.30, 0.72, r));
    c *= mix(1.0, mix(0.72, 0.42, smoothstep(28.0, 44.0, f)), near);
    return s.a < 0.25 ? vec3(0.012, 0.008, 0.01) : c;
}

// the last look of it: cream in the middle, red to the sides
vec3 last(vec4 s, float r, float near) {
    if (s.a < 0.25) return mix(vec3(0.10, 0.0, 0.035), vec3(0.015, 0.0, 0.012), smoothstep(0.5, 0.95, r));
    float skin = smoothstep(0.08, 0.22, s.r - s.b), l = grey(s.rgb);
    vec3 a = mix(vec3(0.42, 0.10, 0.10), mix(vec3(0.90, 0.90, 0.78), vec3(0.78, 0.30, 0.27), smoothstep(0.20, 0.62, r)), smoothstep(0.25, 0.70, l));
    vec3 b = s.rgb * mix(vec3(1.0), vec3(0.46, 0.22, 0.31), smoothstep(0.36, 0.78, r));
    return mix(mix(b, a, skin), s.rgb * vec3(0.66, 0.23, 0.22) * mix(1.0, 0.55, smoothstep(0.55, 1.0, r)), near);
}

// the red rays, soft at their edges, more so farther out: wedges that turn (till frame 32), then thin lines out of the sphere that settle: x = ray, y = the red air round it
const float WAYS[30] = float[30](
    3.08, 3.26, 3.49, 0.10, -0.02, 0.28,      // 32-34: a fan
    2.53, 3.18, 3.22, 0.04, 0.10, -0.68,      // 35-37
    2.22, 3.10, 3.32, 0.09, -0.02, -0.88,     // 38-40
    1.86, 2.97, 3.37, 0.21, -0.17, -1.34,     // 41-42
    1.66, 2.92, 3.40, 0.26, -0.21, -1.46);    // 43-53

vec2 rays(vec2 p, float r, float f) {
    vec2 all = vec2(0.0);
    if (f >= 32.0) {
        int row = f < 35.0 ? 0 : f < 38.0 ? 1 : f < 41.0 ? 2 : f < 43.0 ? 3 : 4;
        float fat = f < 35.0 ? 1.7 : f < 41.0 ? 1.15 : f >= 49.0 && f < 51.0 ? 2.0 : f >= 51.0 ? 1.2 : 0.72;
        for (int i = 0; i < 6; i++) {
            float a = WAYS[row * 6 + i], big = 0.55 + 0.9 * hash(vec2(float(row) + 2.0, float(i)));
            if (i == 0 || i == 5) big *= 1.5;
            vec2 w = vec2(cos(a), sin(a));
            float x = dot(p, w), y = abs(p.x * w.y - p.y * w.x);
            if (x < 0.0) continue;
            float wide = (0.0022 + 0.008 * x) * fat * big;
            all.x = max(all.x, smoothstep(wide * 1.5 + 0.001, wide * 0.35, y) * (1.0 - 0.75 * smoothstep(0.30, 0.95, x)));
            all.y = max(all.y, exp(-max(0.0, y - wide) / (0.008 + 0.022 * x)) * exp(-x / 0.24));
        }
        return all;
    }
    float many = f < 5.5 ? 1.0 : f < 10.5 ? 2.0 : 3.0;
    float fat = f < 10.5 ? 0.016 : f < 19.5 ? 0.030 : 0.036;
    // (they jump a little from drawing to drawing, three frames each)
    float drawing = floor(f / 3.0);
    for (int i = 0; i < 4; i++) {
        float k = float(i);
        if (k >= many) break;
        float a = -0.17 + k * 2.02 + f * (0.135 - 0.05 * k) + (hash(vec2(drawing, k)) - 0.5) * 0.22;
        vec2 w = vec2(cos(a), sin(a));
        float side = dot(p, w) > 0.0 ? hash(vec2(drawing + 3.0, k)) : hash(vec2(drawing + 7.0, k + 5.0));
        float wide = fat * (0.10 + 1.6 * r) * (0.35 + 1.3 * side * side), d = abs(p.x * w.y - p.y * w.x);
        all.x = max(all.x, smoothstep(wide * 1.12 + 0.012 * r, wide * 0.80 - 0.012 * r, d));
        all.y = max(all.y, 0.6 * exp(-max(0.0, d - wide) / (0.004 + 0.03 * r)));
    }
    return all;
}

// drops of red torn off the sphere: blots pointed at the near end, a crumb or two by them, a red blur round each: x = blot, y = blur
vec2 drops(vec2 p, float f) {
    vec2 all = vec2(0.0);
    for (int i = 0; i < 8; i++) {
        float k = float(i), t = (f - 53.6 - k * 1.35) / 5.2, n = floor(t), u = t - n;
        if (t < 0.0 || (n > 0.0 && k > 0.45 * (f - 53.0))) continue;
        float a = k * 2.39996 + n * 1.73 + hash(vec2(k, n + 5.0)) * 1.1 - 1.7, big = hash(vec2(k + 3.0, n + 8.0));
        vec2 w = vec2(cos(a), sin(a));
        float x = dot(p, w), y = p.x * w.y - p.y * w.x, grow = smoothstep(0.0, 0.18, u);
        float at = 0.085 + 0.62 * u * u + 0.20 * u, len = (0.026 + 0.050 * hash(vec2(k, n + 9.0))) * (0.7 + 1.1 * u) * grow, wide = (0.007 + 0.017 * big * big) * (0.8 + 1.0 * u) * grow;
        for (int j = 0; j < 3; j++) {
            if (j > 0 && hash(vec2(k * 3.0 + float(j), n + 14.0)) < 0.55) continue;
            float c = float(j), l = j == 0 ? len : len * 0.30, b = j == 0 ? wide : wide * 0.40;
            float e = (x - (j == 0 ? at : at - len * (0.75 + 0.55 * c * hash(vec2(k, c))))) / l, g = (y - (j == 0 ? 0.0 : wide * (hash(vec2(k + c, n)) - 0.5) * 2.6)) / (b * (0.72 + 0.34 * clamp(e, -1.0, 1.0)));
            float m = (length(vec2(e, g)) - 1.0 + (noise(vec2(x, y) * 55.0 + k * 7.0) - 0.5) * 0.28) * b;
            all.x = max(all.x, smoothstep(0.0022, -0.0022, m));
            all.y = max(all.y, exp(-max(0.0, m) / 0.0085) * 0.60 * smoothstep(0.0025, 0.0075, b) * smoothstep(2.6, 1.3, length(vec2(e, g))));
        }
    }
    return all;
}

// blades of white light out of the ring: narrow where they come out, opening and fading on their way
float blades(vec2 p, float f) {
    float all = 0.0;
    for (int i = 0; i < 6; i++) {
        float k = float(i), t = (f - 56.4 - k * 0.8) / 4.6, n = floor(t), u = t - n;
        if (t < 0.0) continue;
        float a = k * 1.0472 + n * 0.74 + (hash(vec2(k + 1.0, n + 21.0)) - 0.5) * 0.7 + 0.35;
        vec2 w = vec2(cos(a), sin(a));
        float x = dot(p, w), y = abs(p.x * w.y - p.y * w.x), from = 0.036 + 0.10 * u * u, len = 0.05 + 0.34 * u * (0.45 + 0.75 * hash(vec2(k, n + 30.0)));
        float z = (x - from) / len;
        if (z < 0.0 || z > 1.0) continue;
        float wide = 0.0026 + 0.105 * (x - from) * (0.6 + 0.6 * hash(vec2(k, n + 33.0)));
        all = max(all, smoothstep(wide * 1.35, wide * 0.10, y) * smoothstep(0.0, 0.05, z) * (1.0 - z * z) * (1.0 - 0.75 * u * u));
    }
    return all;
}

float at27(float f) { float x = clamp(f, 0.0, 25.99); int i = int(x); return mix(ONE[i], ONE[i + 1], x - float(i)); }
float at31(float f) { float x = clamp(f - 10.0, 0.0, 29.99); int i = int(x); return mix(TWO[i], TWO[i + 1], x - float(i)); }
float at12(float f) { float x = clamp(f - 23.0, 0.0, 10.99); int i = int(x); return mix(THREE[i], THREE[i + 1], x - float(i)); }
float at8(float f) { float x = clamp(f - 23.0, 0.0, 6.99); int i = int(x); return mix(RING[i], RING[i + 1], x - float(i)); }
float at17(float f) { float x = clamp(f - 38.0, 0.0, 15.99); int i = int(x); return f < 46.0 ? mix(WHITE[i], WHITE[i + 1], x - float(i)) : WHITE[int(clamp(f - 38.0, 0.0, 16.0))]; }

// the red sphere over what is under it: a disc of crimson one sees his face through, pale light in blots round its middle, a small ring there
vec3 sphere(vec3 c, vec2 p, float r, float r2, float l, float f, float px) {
    float q = r / r2, a = atan(p.y, p.x), in3 = at8(f), full = 1.0 - smoothstep(28.2, 30.0, f);
    vec3 ball = vec3(0.76, 0.0, 0.085) * (0.62 + 0.46 * smoothstep(0.08, 0.65, l)) * (0.88 + 0.24 * fbm(p * 26.0 + 9.0));
    // (darker blots under the rim)
    ball *= 1.0 - 0.28 * smoothstep(0.55, 0.85, noise(vec2(a * 1.3 + 2.0, 4.0))) * smoothstep(0.35, 0.75, q);
    float blot = exp(-pow((q - 0.42) / 0.17, 2.0)) * smoothstep(0.10, 0.52, noise(vec2(cos(a), sin(a)) * 2.6 + 5.3));
    ball = mix(ball, vec3(0.90, 0.78, 0.75), blot * 0.72 * full);
    if (in3 > 0.004) {
        float d = r - in3;
        ball = mix(ball, vec3(0.86, 0.09, 0.15), smoothstep(px, -px, d) * 0.75);
        ball = mix(ball, vec3(0.70, 0.0, 0.05), smoothstep(0.0055, 0.0015, abs(d)));
    }
    // (small: a bead, rosy, dark at its edge, a light on it)
    vec3 bead = mix(vec3(0.86, 0.24, 0.28), vec3(0.76, 0.02, 0.09), smoothstep(0.45, 0.98, q));
    bead = mix(bead, vec3(0.97, 0.66, 0.62), smoothstep(0.36, 0.0, length(p / r2 - vec2(-0.12, 0.16))) * smoothstep(33.0, 36.0, f) * (0.6 + 0.4 * noise(p * 400.0)));
    return mix(c, mix(bead, ball, full), smoothstep(px, -px, r - r2) * mix(0.92, 0.94, full));
}

void main() {
    float f = Ult.x, px = 1.5 / 540.0;
    vec2 p = (texCoord0 - 0.5) * vec2(Ult.y, 1.0);
    float r = length(p), cloud = fbm(p * 7.0 + 3.0);
    vec4 s = scene(p);
    float near = hand;
    float l = grey(s.rgb);
    vec3 red = vec3(0.80, 0.015, 0.09), c;
    if (f < 23.0) {
        float r1 = at27(f), r2 = f < 10.0 ? 9.0 : at31(f), dim = smoothstep(9.0, 22.0, f);
        // a few dark scraps in the air behind him
        vec2 g = p * 17.0 + vec2(f * 0.05, f * 0.16), cell = floor(g);
        float scrap = s.a < 0.25 && hash(cell + 3.0) > 0.86 ? smoothstep(0.16, 0.08, length((fract(g) - 0.5) * vec2(1.7, 0.8))) : 0.0;
        // outside: pink on a grey that darkens
        c = s.a < 0.25 ? vec3(mix(0.66, 0.20, dim)) + vec3(0.03, 0.0, 0.0) : two(l, vec3(0.83, 0.07, 0.16), vec3(0.97, 0.66, 0.67));
        // between the circles: the picture bleached, red creeping in from both of them
        vec3 pale = s.a < 0.25 ? vec3(0.97, 0.965, 0.95) : mix(vec3(0.20, 0.19, 0.19), vec3(0.93, 0.92, 0.90), smoothstep(0.10, 0.85, l));
        pale *= 0.94 + 0.10 * cloud;
        float in1 = smoothstep(mix(0.17, 0.055, smoothstep(10.0, 17.0, f)) + 0.05 * cloud, 0.0, r - r1), rim = f < 10.0 ? 0.0 : smoothstep(r2 * mix(0.56, 0.47, smoothstep(14.0, 21.0, f)), r2 * mix(0.86, 0.74, smoothstep(14.0, 21.0, f)), r + (cloud - 0.5) * 0.05);
        pale = mix(pale, mix(red, red * (0.35 + 0.9 * l), 0.45), clamp(in1 * 0.92, 0.0, 1.0));
        pale = mix(pale, mix(vec3(0.62, 0.0, 0.05), vec3(0.82, 0.0, 0.085), smoothstep(14.0, 21.0, f)) * (0.45 + 0.75 * l), rim * 0.95);
        c = mix(c, pale, smoothstep(px, -px, r - r2));
        // in the first of them: as he is, then rosy
        vec3 own = s.a < 0.25 ? vec3(1.0) : s.rgb;
        own = mix(own, two(l, vec3(0.80, 0.10, 0.17), vec3(0.99, 0.74, 0.72)), smoothstep(1.0, 7.0, f));
        c = mix(c, own, smoothstep(px, -px, r - r1));
        c = mix(c, vec3(0.10), scrap * 0.8);
    } else if (f < 47.0) {
        float r2 = at31(f), r3 = at12(f);
        c = sepia(l, s, r, f, near);
        // the red he is bathed in: dark at first, then rosy, then it thins out
        float pinker = smoothstep(26.0, 29.0, f);
        vec3 bath = s.a < 0.25 ? vec3(0.05, 0.0, 0.01) : two(l, mix(vec3(0.16, 0.0, 0.02), vec3(0.42, 0.07, 0.10), pinker), mix(vec3(0.82, 0.16, 0.22), vec3(0.84, 0.32, 0.36), pinker));
        float thin = smoothstep(31.0, 38.5, f);
        c = mix(c, bath, (1.0 - thin) * mix(1.0, smoothstep(0.75, 0.05, r), thin) * (0.90 + 0.10 * cloud));
        vec3 cream = s.a < 0.25 ? vec3(0.16, 0.10, 0.10) : two(l, vec3(0.62, 0.06, 0.10), mix(vec3(0.97, 0.68, 0.68), vec3(0.97, 0.87, 0.81), smoothstep(23.0, 26.0, f)));
        c = mix(c, cream, smoothstep(px, -px, r - r3));
        // red in the air close to it
        c = mix(c, vec3(0.86, 0.13, 0.17), 0.78 * exp(-r / 0.068) * smoothstep(29.0, 32.0, f));
        c = sphere(c, p, r, r2, l, f, px);
    } else if (f < 49.0) {
        // the flash: all of it turned to light
        c = s.a < 0.25 ? vec3(0.60) : mix(vec3(0.34), vec3(0.88, 0.86, 0.86), smoothstep(0.05, 0.9, l));
        c = mix(c, vec3(0.60), 0.6 * near);
        c = mix(c, vec3(0.62), smoothstep(0.32, 0.9, r) * 0.7);
    } else if (f < 53.0) {
        // only the lines of it are left
        float e = 0.0035;
        vec4 a = scene(p + vec2(e, 0)), b = scene(p - vec2(e, 0)), u = scene(p + vec2(0, e)), d = scene(p - vec2(0, e));
        float edge = length(vec2(grey(a.rgb) * a.a - grey(b.rgb) * b.a, grey(u.rgb) * u.a - grey(d.rgb) * d.a));
        edge = smoothstep(0.07, 0.30, edge) * mix(1.0, 0.35, smoothstep(0.35, 0.85, r));
        float ground = f < 50.0 ? 0.25 : f < 51.0 ? 0.12 : 0.38;
        c = mix(vec3(ground), f < 51.0 ? vec3(0.98, 0.90, 0.90) : vec3(0.97, 0.66, 0.64), edge);
        if (f >= 52.0) c = mix(c, last(s, r, near), (f - 52.0) * 0.55);
    } else {
        c = last(s, r, near);
        c = mix(vec3(0.40, 0.42, 0.38), c, smoothstep(52.4, 54.0, f));
    }
    if (f < 54.0) {
        vec2 ray = rays(p, r, f) * (1.0 - smoothstep(52.5, 54.0, f));
        // (the sphere lies over the thin ones)
        ray *= f < 32.0 ? 1.0 : smoothstep(0.75, 1.0, r / max(f < 47.0 ? max(at31(f), at17(f)) : ROUND[int(clamp(f - 47.0, 0.0, 7.0))], 0.001));
        vec3 blood = f >= 51.0 ? vec3(0.80, 0.16, 0.18) : vec3(0.77, 0.0, 0.075);
        c = mix(c, blood, ray.y * (f < 32.0 ? 0.30 : 0.55));
        c = mix(c, blood, ray.x * (f < 35.0 ? 0.94 : f < 47.0 ? 0.80 : 0.86));
    }
    if (f >= 38.5) {
        float a = atan(p.y, p.x), w = at17(f), out1 = f < 47.0 ? w : ROUND[int(clamp(f - 47.0, 0.0, 7.0))], drawing = floor(f * 0.5);
        // not quite round: a corner to the left, small dents
        out1 *= f < 47.0 ? 1.0 : 1.0 + 0.045 * (noise(vec2(cos(a), sin(a)) * 1.6 + 3.0) - 0.5) * 2.0 + 0.07 * exp(-pow((a - 2.72) / 0.13, 2.0));
        if (f >= 53.0) {
            vec2 d = drops(p, f);
            c = mix(c, vec3(0.86, 0.16, 0.19), d.y * (1.0 - d.x));
            c = mix(c, mix(vec3(0.80, 0.03, 0.12), vec3(0.70, 0.0, 0.07), noise(p * 60.0)), d.x);
        }
        // the light round it
        float wide = f < 47.0 ? 0.020 : f < 49.0 ? 0.018 : f < 51.0 ? 0.034 : f < 53.0 ? 0.030 : 0.021;
        float halo = exp(-max(0.0, r - out1) / wide) * (f < 47.0 ? 0.60 : f < 49.0 ? 0.55 : f < 51.0 ? 0.74 : f < 53.0 ? 0.70 : 0.72);
        c = mix(c, f >= 49.0 && f < 51.0 ? vec3(0.80, 0.0, 0.08) : vec3(0.88, 0.15, 0.17), halo);
        // the fur of it: strands of white out of its edge, others in every drawing
        float hair = noise(vec2(a * 13.0 + 40.0, drawing * 3.1)) * 0.55 + noise(vec2(a * 31.0 + 90.0, drawing * 5.7)) * 0.45, m = f < 49.0 && f >= 47.0 ? 0.0 : 1.0;
        if (f < 47.0) {
            c = mix(c, vec3(0.95, 0.42, 0.42), smoothstep(w * 1.30, w * 1.0, r));
            c = mix(c, vec3(1.0, 0.985, 0.965), smoothstep(px * 1.6, -px * 2.4, r - w * (0.88 + 0.22 * hair)));
        } else {
            vec3 ring = f < 49.0 ? vec3(0.62, 0.0, 0.08) : f < 51.0 ? vec3(0.74, 0.0, 0.07) : f < 53.0 ? vec3(0.66, 0.11, 0.14) : vec3(0.80, 0.21, 0.26);
            vec3 heart = f < 48.0 ? vec3(0.27, 0.24, 0.23) : f < 49.0 ? vec3(0.13, 0.10, 0.11) : f < 50.0 ? vec3(0.56, 0.55, 0.52) : f < 51.0 ? vec3(0.90) : f < 53.0 ? vec3(0.40, 0.38, 0.37) : f < 55.0 ? vec3(0.80, 0.78, 0.76) : vec3(0.97, 0.965, 0.955);
            float disc = smoothstep(px, -px, r - out1);
            c = mix(c, ring, disc * (f < 51.0 ? 0.97 : 0.92));
            if (f < 53.0 && f >= 51.0) {
                // only its line, rosy inside
                c = mix(c, vec3(0.78, 0.33, 0.35), smoothstep(px * 1.5, -px * 1.5, r - out1 * 0.90));
                c = mix(c, heart, smoothstep(w * 1.35, w * 0.75, r));
            } else if (m < 0.5) c = mix(c, heart, smoothstep(w * 1.10, w * 0.88, r));
            else {
                // (the strands run from the white across the ring)
                float t = (r - w * 0.94) / max(out1 - w * 0.94, 0.001);
                c = mix(c, mix(heart, ring, 0.25), smoothstep(0.30, -0.20, t - hair * hair * 1.10) * step(r, out1));
                c = mix(c, heart, smoothstep(0.20, -0.18, t - hair * hair * 0.62) * step(r, out1));
                if (f < 53.0) c = mix(c, heart, smoothstep(px, -px, r - w * (0.92 + 0.12 * hair)));
                // a finer dark line at the very edge
                c = mix(c, vec3(0.70, 0.05, 0.12), smoothstep(0.0024, 0.0006, abs(r - out1)) * 0.7);
            }
        }
        if (f >= 56.0) c = mix(c, vec3(1.0, 0.985, 0.95), blades(p, f) * 0.82);
    }
    fragColor = vec4(c, vertexColor.a);
}
