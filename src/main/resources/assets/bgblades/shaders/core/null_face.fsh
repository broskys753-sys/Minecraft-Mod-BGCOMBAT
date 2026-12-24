#version 150

// 0.136: the second part of the red variant of Null's X (client/fx/NullRedFx), after the user's video "RedVariant.mp4" (30 frames a second,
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
const float TWO[31] = float[31](1.02, 0.90, 0.78, 0.69, 0.62, 0.56, 0.55, 0.485, 0.42, 0.375, 0.335, 0.30, 0.29, 0.26, 0.195, 0.19, 0.155, 0.12, 0.09, 0.06, 0.036, 0.034, 0.022, 0.018, 0.016, 0.015, 0.015, 0.015, 0.015, 0.012, 0.0); // (from frame 10)
const float THREE[12] = float[12](0.70, 0.57, 0.56, 0.365, 0.26, 0.19, 0.13, 0.096, 0.094, 0.06, 0.03, 0.0); // (from frame 23)
const float WHITE[17] = float[17](0.0, 0.018, 0.021, 0.024, 0.028, 0.032, 0.038, 0.046, 0.050, 0.060, 0.064, 0.056, 0.055, 0.044, 0.044, 0.045, 0.045); // (from frame 38)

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
    vec3 c = mix(vec3(0.05, 0.025, 0.02), vec3(0.97, 0.86, 0.76), pow(l, mix(1.3, 1.9, smoothstep(30.0, 44.0, f))));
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

float rays(vec2 p, float r, float f) {
    float all = 0.0, many = f < 5.5 ? 1.0 : f < 10.5 ? 2.0 : f < 19.5 ? 3.0 : f < 31.5 ? 4.0 : 3.0;
    float fat = f < 10.5 ? 0.016 : f < 19.5 ? 0.034 : f < 31.5 ? 0.040 : 0.015;
    // (they jump a little from drawing to drawing, three frames each)
    float step1 = floor(f / 3.0);
    for (int i = 0; i < 4; i++) {
        float k = float(i);
        if (k >= many) break;
        float a = -0.17 + k * 2.02 + f * (0.135 - 0.05 * k) + (hash(vec2(step1, k)) - 0.5) * 0.22;
        vec2 w = vec2(cos(a), sin(a));
        float side = dot(p, w) > 0.0 ? hash(vec2(step1 + 3.0, k)) : hash(vec2(step1 + 7.0, k + 5.0));
        float wide = fat * (0.12 + 1.5 * r) * (0.45 + 1.1 * side), d = abs(p.x * w.y - p.y * w.x);
        all = max(all, smoothstep(wide, wide * 0.55, d));
    }
    return all * (f < 40.0 ? 1.0 : mix(1.0, 0.25, smoothstep(0.25, 0.85, r)));
}

// drops of red torn off the sphere, long along their way, a few loose crumbs behind each
float drops(vec2 p, float f) {
    float all = 0.0, r = length(p);
    for (int i = 0; i < 34; i++) {
        float k = float(i), from = 54.0 + 21.0 * pow(k / 34.0, 0.62), u = (f - from) / (5.0 + 4.0 * hash(vec2(k, 2.0)));
        if (u < 0.0 || u > 1.0) continue;
        float a = k * 2.39996 + hash(vec2(k, 5.0)) * 1.3;
        vec2 w = vec2(cos(a), sin(a));
        float x = dot(p, w), y = p.x * w.y - p.y * w.x;
        if (x < 0.0) continue;
        float at = 0.06 + 1.05 * u, len = (0.035 + 0.15 * hash(vec2(k, 8.0))) * (0.5 + 1.6 * u), wide = (0.007 + 0.013 * hash(vec2(k, 11.0))) * (0.6 + 1.7 * u);
        float e = (x - at) / len, w1 = wide * sqrt(max(0.0, 1.0 - e * e)) * (0.55 + 0.45 * e) * (0.7 + 0.6 * noise(vec2(x * 40.0, k)));
        all = max(all, smoothstep(w1 + 0.0025, w1 - 0.0025, abs(y)) * step(abs(e), 1.0));
        vec2 c = vec2(x - at + len * 1.35, y - 0.012 * (hash(vec2(k, 14.0)) - 0.5));
        all = max(all, smoothstep(wide * 0.55, wide * 0.35, length(c * vec2(0.6, 1.0))));
    }
    return all;
}

// thin white lines shot out of it
float lines(vec2 p, float f) {
    float all = 0.0;
    for (int i = 0; i < 16; i++) {
        float k = float(i), u = (f - 56.5 - 1.15 * k) / 4.5;
        if (u < 0.0 || u > 1.0) continue;
        float a = k * 1.93 + 0.45 + hash(vec2(k, 21.0));
        vec2 w = vec2(cos(a), sin(a));
        float x = dot(p, w), y = abs(p.x * w.y - p.y * w.x), head = 0.05 + 1.25 * u, tail = max(0.05, head - 0.30);
        all = max(all, smoothstep(0.0042, 0.0014, y) * smoothstep(tail, tail + 0.10, x) * smoothstep(head, head - 0.01, x));
    }
    return all;
}

float at27(float f) { float x = clamp(f, 0.0, 25.99); int i = int(x); return mix(ONE[i], ONE[i + 1], x - float(i)); }
float at31(float f) { float x = clamp(f - 10.0, 0.0, 29.99); int i = int(x); return mix(TWO[i], TWO[i + 1], x - float(i)); }
float at12(float f) { float x = clamp(f - 23.0, 0.0, 10.99); int i = int(x); return mix(THREE[i], THREE[i + 1], x - float(i)); }
float at17(float f) { float x = clamp(f - 38.0, 0.0, 15.99); int i = int(x); return mix(WHITE[i], WHITE[i + 1], x - float(i)); }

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
        float in1 = smoothstep(0.17 + 0.10 * cloud, 0.0, r - r1), rim = f < 10.0 ? 0.0 : smoothstep(r2 * 0.56, r2 * 0.86, r + (cloud - 0.5) * 0.06);
        pale = mix(pale, mix(red, red * (0.35 + 0.9 * l), 0.45), clamp(in1 * 0.92, 0.0, 1.0));
        pale = mix(pale, vec3(0.62, 0.0, 0.05) * (0.45 + 0.75 * l), rim * 0.95);
        c = mix(c, pale, smoothstep(px, -px, r - r2));
        // in the first of them: as he is, then rosy
        vec3 own = s.a < 0.25 ? vec3(1.0) : s.rgb;
        own = mix(own, two(l, vec3(0.80, 0.10, 0.17), vec3(0.99, 0.74, 0.72)), smoothstep(1.0, 7.0, f));
        c = mix(c, own, smoothstep(px, -px, r - r1));
        c = mix(c, vec3(0.10), scrap * 0.8);
        // once it is small: a ball of dark red glass
        float ball = smoothstep(18.5, 21.0, f) * smoothstep(px, -px, r - r2);
        float shine = smoothstep(0.60, 0.05, length((p - vec2(-0.03, 0.02) * r2 * 4.0) / r2)) * (0.6 + 0.6 * cloud);
        c = mix(c, mix(vec3(0.42, 0.0, 0.035) * (0.55 + 0.8 * l), vec3(0.86, 0.80, 0.78) * (0.35 + 0.65 * l), shine * 0.85), ball * 0.9);
    } else if (f < 47.0) {
        float r2 = at31(f), r3 = at12(f), wash = mix(1.15, 0.05, pow(clamp((f - 23.0) / 13.0, 0.0, 1.0), 0.55));
        c = sepia(l, s, r, f, near);
        vec3 bath = s.a < 0.25 ? vec3(0.05, 0.0, 0.01) : two(l, vec3(0.16, 0.0, 0.02), vec3(0.82, 0.16, 0.22));
        c = mix(c, bath, smoothstep(wash, wash * 0.45, r + (cloud - 0.5) * 0.22));
        vec3 cream = s.a < 0.25 ? vec3(0.16, 0.10, 0.10) : two(l, vec3(0.62, 0.06, 0.10), mix(vec3(0.97, 0.68, 0.68), vec3(0.97, 0.87, 0.81), smoothstep(23.0, 26.0, f)));
        c = mix(c, cream, smoothstep(px, -px, r - r3));
        if (r2 > 0.004) {
            float q = r / r2;
            vec3 ball = mix(vec3(0.52, 0.0, 0.04), vec3(0.24, 0.0, 0.025), smoothstep(0.2, 1.0, q)) * (0.7 + 0.6 * cloud);
            ball = mix(ball, vec3(0.80, 0.50, 0.48), smoothstep(0.55, 0.1, length(p / r2 - vec2(-0.25, 0.28))) * 0.65 * smoothstep(0.03, 0.12, r2));
            ball = mix(ball, vec3(0.95, 0.10, 0.14), smoothstep(0.10, 0.03, abs(q - 0.24)));
            c = mix(c, ball, smoothstep(px, -px, r - r2));
        }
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
    if (f < 54.0) c = mix(c, mix(red, vec3(0.70, 0.0, 0.05), 0.5), rays(p, r, f) * 0.92 * (1.0 - smoothstep(52.0, 54.0, f)));
    if (f > 38.0) {
        float w = at17(f), beat = 0.5 + 0.5 * sin(f * 1.1);
        if (f >= 53.0) {
            float d = drops(p, f);
            c = mix(c, mix(vec3(0.80, 0.0, 0.055), vec3(0.62, 0.0, 0.04), noise(p * 60.0)), d * 0.96);
            c = mix(c, vec3(1.0, 0.95, 0.93), lines(p, f) * 0.95);
        }
        // the light round it, the ring, the white of it
        float halo = exp(-max(0.0, r - w) / (w * mix(0.45, 0.62, beat) + 0.001));
        c = mix(c, vec3(0.90, 0.04, 0.09), clamp(halo * (f < 47.0 ? 0.55 : 0.95), 0.0, 1.0));
        vec3 heart = f >= 47.0 && f < 49.0 ? vec3(0.13, 0.05, 0.06) : f >= 51.0 && f < 53.0 ? vec3(0.50, 0.42, 0.40) : vec3(1.0, 0.97, 0.95);
        c = mix(c, heart, smoothstep(px, -px, r - w * (f >= 53.0 ? 0.80 : 1.0)));
    }
    fragColor = vec4(c, vertexColor.a);
}
