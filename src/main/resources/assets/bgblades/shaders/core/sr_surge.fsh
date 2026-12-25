#version 150

#moj_import <bgblades:sr_light.glsl>

// 0.143: the energy of what comes after Seiran's Z (client/fx/SrSurgeFx), after the user's video: the blue that charges on his
// fist, the thin line of light behind the target with the torn water-like sheet beside it.
// colour = (seed, life 0..1, kind / 16, strength). Ult.x = the time in ticks. Colours go out premultiplied: alpha 0 = pure light.
// kinds: 0 the charge round the fist, 1 the flame along the forearm, 2 the line, 3 the sheet beside it, 4 a fleck, 5 the light it throws, 6 the curtain
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;

out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float value(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float ss(float a, float b, float x) {
    float t = clamp((x - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

float cloud(vec2 p) {
    return 0.55 * value(p) + 0.29 * value(p * 2.1 + 7.3) + 0.16 * value(p * 4.3 + 3.1);
}

// a net of thin bright threads
float threads(vec2 p, float t) {
    vec2 w = vec2(cloud(p * 0.8 + vec2(0.0, t * 0.05)), cloud(p * 0.8 + vec2(5.2, 1.3 - t * 0.05))) - 0.5;
    p += w * 1.9;
    float a = 1.0 - abs(value(p) * 2.0 - 1.0), b = 1.0 - abs(value(p * 1.9 + 11.0) * 2.0 - 1.0);
    return max(pow(a, 9.0), pow(b, 8.0) * 0.75);
}

vec4 over(vec4 a, vec4 b) {
    return a + b * (1.0 - a.a);
}

// what streams outward for ever: two layers growing, one fading as the other comes
vec2 stream(vec2 p, float seed, float t) {
    vec2 s = vec2(0.0);
    for (int i = 0; i < 2; i++) {
        float f = t / 11.0 + 0.5 * float(i), k = floor(f), part = f - k;
        vec2 q = p * (3.3 - 1.7 * part) + vec2(k * 3.7 + seed * 40.0, float(i) * 9.0 + k * 1.9);
        float w = 1.0 - abs(part * 2.0 - 1.0);
        s += w * vec2(cloud(q * 1.1), threads(q * 0.95, t));
    }
    return s;
}

// the charge: a white heart that blinds, azure and cyan flames round it with threads of light in them
vec4 charge(vec2 p, float seed, float t) {
    float r = length(p);
    // the flames lean up and away, their edge torn
    vec2 q = p + vec2(0.0, -0.10 * r);
    vec2 s = stream(q, seed, t);
    float edge = 0.30 + 0.72 * s.x, d = 1.0 - r / edge;
    float body = ss(0.0, 0.28, d), deep = ss(0.12, 0.62, d + 0.35 * (s.x - 0.5));
    vec3 c = mix(vec3(0.05, 0.26, 1.0), vec3(0.06, 0.62, 1.0), deep);
    c = mix(c, vec3(0.32, 0.92, 1.0), ss(0.45, 0.85, d + 0.5 * (s.x - 0.5)));
    float a = body * mix(0.42, 0.80, deep);
    vec4 o = vec4(c * a, a);
    float th = s.y * ss(1.0, 0.55, r) * ss(-0.35, 0.10, d);
    o = over(vec4(mix(vec3(0.25, 0.80, 1.0), vec3(0.90, 1.0, 1.0), th), 1.0) * ss(0.22, 0.62, th) * 0.92, o);
    // the heart
    // (ragged: tongues of white reach out of it, along the threads)
    float rough = cloud(q * 4.2 + vec2(seed * 9.0, -t * 0.16)), fine = value(q * 15.0 + vec2(t * 0.35, seed * 21.0));
    float h = r / (0.10 + 0.44 * rough + 0.07 * (fine - 0.5) + 0.10 * s.y);
    o = over(vec4(mix(vec3(0.55, 0.96, 1.0), vec3(1.0), ss(1.0, 0.72, h)), 1.0) * ss(1.12, 0.86, h), o);
    float g = pow(max(1.0 - r, 0.0), 2.2);
    o.rgb += vec3(0.05, 0.34, 1.0) * g * 0.75 * (1.0 - o.a * 0.8);
    return o * ss(1.0, 0.86, r);
}

// the flame that clings to the forearm: u from behind the elbow to the fist
vec4 sleeve(vec2 uv, float seed, float l, float t) {
    float u = uv.x, v = uv.y * 2.0 - 1.0;
    float n = cloud(vec2(u * 5.0 + t * 0.30, v * 1.6 + seed * 30.0)), fine = value(vec2(u * 13.0 + t * 0.55, v * 4.0 + seed * 11.0));
    float w = 0.62 * pow(u, 0.45) * ss(1.0, 0.90, u);
    float h = 1.0 - abs(v + 0.25 * (n - 0.5)) / max(w, 0.01) + 0.95 * (n - 0.55) + 0.45 * (fine - 0.5) - 0.55 * l;
    float e = 0.03 + fwidth(h);
    vec3 c = mix(vec3(0.05, 0.28, 1.0), vec3(0.08, 0.60, 1.0), ss(0.10 - e, 0.10 + e, h));
    c = mix(c, vec3(0.35, 0.92, 1.0), ss(0.42 - e, 0.42 + e, h));
    c = mix(c, vec3(1.0), ss(0.70 - e, 0.70 + e, h));
    float a = ss(-e, e, h) * 0.94;
    float g = exp(-abs(v) * 3.2) * u * ss(1.0, 0.8, abs(v)) * ss(1.0, 0.85, u) * (1.0 - l);
    return vec4(c * a + vec3(0.03, 0.22, 1.0) * g * 0.7 * (1.0 - a), a);
}

// the line: a blade of light, white, its edges blue, widest at the back of the target, a needle at its end; it gets thin and blue as it goes
vec4 line(vec2 uv, float seed, float l, float t) {
    float u = uv.x, v = uv.y * 2.0 - 1.0;
    float on = ss(0.0, 0.07, l), to = mix(0.30, 1.0, on), k = u / to;
    if (k > 1.0) return vec4(0.0);
    float shape = ss(0.0, 0.07, k) * pow(1.0 - k, 0.5), thin = mix(1.0, 0.24, ss(0.12, 0.80, l));
    float w = 0.30 * shape * thin * (0.86 + 0.28 * value(vec2(u * 26.0 - t * 1.3, seed * 7.0)));
    float px = max(fwidth(v), 0.004), a = abs(v);
    float white = clamp((w * 0.56 - a) / px + 0.5, 0.0, 1.0) * (1.0 - 0.75 * ss(0.55, 0.95, l)), full = clamp((w - a) / px + 0.5, 0.0, 1.0) * min(1.0, w / px + 0.3);
    vec4 o = vec4(vec3(0.16, 0.58, 1.0), 1.0) * full;
    o = over(vec4(0.93, 1.0, 1.0, 1.0) * white, o);
    float g = exp(-max(a - w, 0.0) * 6.5) * shape * ss(1.0, 0.7, a);
    o.rgb += vec3(0.04, 0.30, 1.0) * g * 0.85 * (1.0 - o.a);
    o.a += 0.22 * g * (1.0 - o.a);
    return o * (1.0 - ss(0.78, 1.0, l));
}

// the sheet: water torn off beside the line (v = 0 at the line), patches at first, then one smooth veil that goes
vec4 sheet(vec2 uv, float seed, float l, float t) {
    float u = uv.x, v = uv.y;
    vec2 p = vec2(u * 3.4 - v * 1.2 - t * 0.035, v * 2.6 + u * 0.9 + t * 0.02) + seed * 31.0;
    vec2 bend = vec2(cloud(p * 0.9), cloud(p * 0.9 + 4.7)) - 0.5;
    float n = cloud(p + bend * 1.6), net = threads(p * 1.25 + bend, t * 0.5), tear = cloud(vec2(u * 13.0 + bend.x * 2.0, v * 2.4 - u * 5.0 + seed * 9.0));
    // how far down it hangs: long points
    float hang = (0.40 + 0.72 * tear) * (0.10 + 0.90 * pow(u, 0.8));
    float h = 1.0 - v / max(hang, 0.01), holes = ss(0.30, 0.0, l) * 0.55;
    float body = ss(0.0, 0.10, h) * ss(holes - 0.05, holes + 0.05, n - 0.02 + (1.0 - holes) * 0.3);
    vec3 c = mix(vec3(0.03, 0.36, 0.62), vec3(0.04, 0.74, 0.96), ss(0.36, 0.60, n + 0.20 * h));
    c = mix(c, vec3(0.30, 0.95, 1.0), ss(0.56, 0.74, n + 0.16 * h));
    float a = body * mix(0.86, 0.34, ss(0.15, 0.70, l)) * (0.62 + 0.38 * ss(0.35, 0.60, n));
    vec4 o = vec4(c * a, a);
    float th = ss(0.35, 0.75, net) * body * (1.0 - ss(0.25, 0.75, l));
    o = over(vec4(0.80, 1.0, 1.0, 1.0) * th * 0.85, o);
    // (its far end is torn too, and thins out)
    o *= ss(0.0, 0.05, 1.0 - u - 0.42 * cloud(vec2(v * 6.0 + seed * 5.0, u * 3.0)) * (0.4 + v)) * ss(1.0, 0.62, u);
    return o * (1.0 - ss(0.50, 1.0, l)) * ss(0.0, 0.05, l);
}

// the curtain: pale blue light standing up in folds (v = 0 on the ground), lit from below, thinner and thinner upward
vec4 curtain(vec2 uv, float seed, float l, float t) {
    float x = uv.x * 2.0 - 1.0, v = uv.y, rise = ss(0.0, 0.16, l);
    float bend = 0.35 * (cloud(vec2(v * 1.7 - t * 0.04, seed * 20.0)) - 0.5);
    float f = (x + bend) * 3.2 + seed * 40.0, a = value(vec2(f, v * 0.7 - t * 0.05)), b = value(vec2(f * 3.1, v * 1.1 - t * 0.09)), c = value(vec2(f * 8.0, v * 1.6 - t * 0.12));
    float folds = 0.50 * a + 0.32 * b + 0.18 * c;
    float sides = ss(1.0, 0.45, abs(x + 0.4 * bend) + 0.25 * (b - 0.5)), top = ss(rise * 1.02, rise * 0.25, v + 0.30 * (b - 0.5)) * ss(0.0, 0.06, v);
    float body = sides * top;
    vec3 k = mix(vec3(0.06, 0.42, 0.98), vec3(0.45, 0.88, 1.0), ss(0.36, 0.66, folds));
    float al = body * (0.16 + 0.58 * ss(0.34, 0.70, folds)) * mix(1.0, 0.6, v);
    vec4 o = vec4(k * al, al);
    float edge = ss(0.70, 0.86, folds + 0.12 * c) * body;
    o = over(vec4(0.86, 1.0, 1.0, 1.0) * edge * 0.75, o);
    return o * (1.0 - ss(0.40, 1.0, l));
}

void main() {
    // (the very same number in every pixel, or everything drawn from it breaks into dots)
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0, l = vertexColor.g, force = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec2 uv = texCoord0, p = uv * 2.0 - 1.0;
    vec4 c;
    if (kind == 0) c = charge(p, seed, t);
    else if (kind == 1) c = sleeve(uv, seed, l, t);
    else if (kind == 2) c = line(uv, seed, l, t);
    else if (kind == 3) c = sheet(uv, seed, l, t);
    else if (kind == 4) {
        float d = abs(p.x) + abs(p.y), a = ss(1.0, 0.7, d) * (1.0 - ss(0.6, 1.0, l));
        c = vec4(mix(vec3(0.35, 0.85, 1.0), vec3(0.95, 1.0, 1.0), step(0.4, seed)), 1.0) * a;
    } else if (kind == 6) c = curtain(vec2(uv.x, uv.y), seed, l, t);
    else c = vec4(vec3(0.03, 0.26, 1.0), 0.10) * pow(max(1.0 - length(p), 0.0), 2.0);
    c *= force;
    if (c.r + c.g + c.b + c.a < 0.004) discard;
    fragColor = vec4(lighter(c.rgb), c.a);
}
