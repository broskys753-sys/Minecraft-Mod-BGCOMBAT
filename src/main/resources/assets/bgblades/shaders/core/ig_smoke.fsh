#version 150

// 0.148: the smoke round Igris' greatsword while its blade is red (client/fx/IgrisSmoke), after the user's picture: torn clouds of bright red,
// like ink in water, and black smoke with thin curling lines in it. colour = (seed, age 0..1, kind, strength).
// kind 0 = round the whole sword: uv = (pixels along it from the pommel, pixels across it); 0.5 = a red puff come loose, 1 = a black one: uv = -1..1.
// Ult.x = the time in ticks. Premultiplied.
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

float fbm(vec2 p) {
    return noise(p) * 0.50 + noise(p * 2.1 + 17.0) * 0.27 + noise(p * 4.3 + 41.0) * 0.15 + noise(p * 8.7 + 73.0) * 0.08;
}

float bump(float x, float c, float w) {
    x = (x - c) / w;
    return exp(-x * x);
}

// p = where, in clouds; much = how much of it there is here (0..1): the smaller, the more torn
vec4 red(vec2 p, float much, float seed, float t) {
    vec2 bend = vec2(fbm(p * 0.9 + seed + t * 0.021), fbm(p * 0.9 + seed + 31.0 - t * 0.017)) - 0.5;
    float n = fbm(p * 1.25 + bend * 2.6 + seed * 1.7), fine = fbm(p * 3.4 + bend * 5.0 + seed);
    float body = smoothstep(0.74, 0.92, n + much * 0.62 + (fine - 0.5) * 0.42);
    float veins = 1.0 - smoothstep(0.0, 0.05, abs(fine - 0.5)); // (dark threads through it)
    float heat = smoothstep(0.86, 1.22, n + much * 0.62 + (fine - 0.5) * 0.5);
    vec3 c = mix(vec3(0.42, 0.005, 0.02), vec3(0.98, 0.07, 0.07), heat) * (1.0 - 0.55 * veins * body);
    float a = body * (0.82 + 0.16 * heat);
    return vec4(c * a, a);
}

vec4 black(vec2 p, float much, float seed, float t) {
    vec2 bend = vec2(fbm(p * 0.7 + seed + 7.0 - t * 0.019), fbm(p * 0.7 + seed + 53.0 + t * 0.016)) - 0.5;
    vec2 q = p + bend * 3.2;
    float n = fbm(q * 0.95 + seed * 2.3), k = n + much * 0.60;
    float body = smoothstep(0.76, 1.10, k);
    float line = 1.0 - smoothstep(0.02, 0.10, abs(fract(n * 11.0) - 0.5)); // (the curls)
    float a = clamp(body * 0.72 + line * smoothstep(0.70, 0.86, k) * 0.45, 0.0, 0.92);
    return vec4(vec3(0.020, 0.012, 0.016) * a, a);
}

vec4 over(vec4 a, vec4 b) {
    return a + b * (1.0 - a.a);
}

void main() {
    float seed = floor(vertexColor.r * 255.0 + 0.5) * 0.37, k = vertexColor.g, kind = vertexColor.b, al = vertexColor.a, t = Ult.x;
    vec2 u = texCoord0;
    vec4 c = vec4(0.0);
    if (kind < 0.25) {
        float s = u.x, w = u.y, x = abs(w), side = w > 0.0 ? 1.0 : 0.0;
        float edge = mix(1.2, mix(4.2, 1.9, clamp((s - 19.3) / 29.0, 0.0, 1.0)), smoothstep(13.0, 22.0, s)) * clamp((56.0 - s) / 7.0, 0.0, 1.0);
        float off = max(0.0, x - edge), ends = smoothstep(-3.0, 3.0, s) * smoothstep(61.0, 54.0, s) * smoothstep(12.0, 9.0, x);
        // red: thick beside the lower half of the blade, further out on one side; wisps at the handle
        float far = mix(5.2, 3.4, side) * (0.55 + 0.9 * noise(vec2(s * 0.22 - t * 0.05, side * 9.0 + seed)));
        float r = (bump(s, mix(28.0, 24.0, side), 7.5) + 0.62 * bump(s, 16.0, 4.5) + 0.50 * bump(s, 7.5, 3.5) + 0.42 * bump(s, 43.0, 8.0)) * exp(-off * off / (far * far));
        vec4 a = red(vec2(s * 0.26 + t * 0.012, (w - sign(w) * t * 0.055) * 0.26), min(r, 1.0) * ends, seed + side * 13.0, t);
        // black: along the whole blade, out beyond the red
        float wide = 5.6 * (0.5 + noise(vec2(s * 0.17 + 40.0 - t * 0.04, side * 5.0 + seed)));
        float b = (0.95 * bump(s, mix(36.0, 40.0, side), 10.0) + 0.75 * bump(s, 21.0, 7.0) + 0.55 * bump(s, 9.0, 5.0)) * exp(-off * off / (wide * wide));
        vec4 d = black(vec2(s * 0.21 - t * 0.010, (w - sign(w) * t * 0.045) * 0.21), min(b, 1.0) * ends, seed + 71.0 + side * 17.0, t);
        // a red haze close to the blade, sparks
        float haze = 0.30 * exp(-off * 0.75) * smoothstep(17.0, 23.0, s) * smoothstep(58.0, 50.0, s);
        vec2 g = vec2(s * 0.8 + t * 0.06, (w - sign(w) * t * 0.10) * 0.8), i = floor(g), f = fract(g) - 0.5;
        float h = hash(i + seed), spark = step(0.90, h) * smoothstep(0.16, 0.05, length(f - (vec2(hash(i + 3.0), hash(i + 9.0)) - 0.5) * 0.6)) * exp(-off * 0.28) * ends * (0.5 + 0.5 * sin(t * 0.9 + h * 90.0));
        c = over(a, d) + vec4(vec3(0.85, 0.03, 0.03) * haze * (1.0 - 0.6 * d.a), 0.0) + vec4(1.0, 0.32, 0.20, 0.3) * spark;
    } else {
        float r = length(u), much = (1.0 - smoothstep(0.15, 1.0, r)) * (1.0 - k * 0.75);
        much *= smoothstep(1.0, 0.75, r);
        c = kind < 0.75 ? red(u * 1.5, much, seed, t) : black(u * 1.3, much, seed, t);
        c *= smoothstep(1.0, 0.7, r) * (1.0 - smoothstep(0.55, 1.0, k));
    }
    c *= al;
    if (c.a + c.r < 0.004) discard;
    fragColor = c;
}
