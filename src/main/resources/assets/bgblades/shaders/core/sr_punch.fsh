#version 150

#moj_import <bgblades:sr_light.glsl>

// 0.103: the energy of Seiran's Z (client/fx/SrPunchFx), after the user's picture: a wide brush stroke of light, thin at its tail and white at its head,
// in flat tones with clean edges, and where it lands a jagged burst with thin blue and violet rays. No pictures: worked out for the moment of the frame.
// colour = (seed, life 0..1, kind / 16, strength); kind + 0.5: the ultimate runs, the outline is red; + 0.75: red all through; uv.x along the piece, uv.y = v + 0.5 + 2 * (length / width * 8). Ult.x = the time in ticks.
// Colours go out premultiplied: alpha 0 = pure light.
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;

out vec4 fragColor;

float heat = 0.0; // 0, 1 = a red outline, 2 = red all through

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

float ss(float a, float b, float x) {
    float t = clamp((x - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

// the flat tones, one laid on the other with a clean edge: indigo, blue (violet here and there), azure, cyan, pale, white
vec4 cel(float h, float violet, float aa) {
    float e = clamp(aa, 0.006, 0.12);
    vec3 c = vec3(0.045, 0.03, 0.50);
    c = mix(c, mix(vec3(0.06, 0.13, 0.93), vec3(0.27, 0.17, 0.92), violet), ss(-e, e, h - 0.15));
    c = mix(c, vec3(0.03, 0.44, 1.00), ss(-e, e, h - 0.32));
    c = mix(c, vec3(0.05, 0.80, 1.00), ss(-e, e, h - 0.48));
    c = mix(c, vec3(0.45, 0.98, 1.00), ss(-e, e, h - 0.68));
    c = mix(c, vec3(0.97, 1.00, 1.00), ss(-e, e, h - 0.84));
    if (heat > 0.5) {
        // the edge red, a little wider than the dark one was
        vec3 d = mix(vec3(0.62, 0.0, 0.05), vec3(1.0, 0.06, 0.12), ss(-e, e, h - 0.09));
        c = mix(d, c, ss(-e, e, h - (heat > 1.5 ? 9.0 : 0.27)));
        if (heat > 1.5) {
            c = mix(c, vec3(1.0, 0.20, 0.14), ss(-e, e, h - 0.36));
            c = mix(c, vec3(1.0, 0.52, 0.40), ss(-e, e, h - 0.60));
            c = mix(c, vec3(1.0, 0.98, 0.95), ss(-e, e, h - 0.84));
        }
    }
    float a = ss(-e, e, h - 0.02);
    return vec4(c * a, a);
}

// blue or violet -> red where the ultimate asks for it
vec3 warm(vec3 c, float violet) {
    if (heat > 1.5) return mix(vec3(1.0, 0.08, 0.10), vec3(1.0, 0.45, 0.35), c.g);
    return heat > 0.5 && violet > 0.5 ? vec3(1.0, 0.07, 0.14) : c;
}

vec4 over(vec4 a, vec4 b) {
    return a + b * (1.0 - a.a);
}

// the hairs of the brush: x along, q across, both in half widths
float hairs(float x, float q, float seed) {
    float sway = 0.55 * (noise(vec2(x * 0.45, seed * 31.0)) - 0.5) + 0.22 * (noise(vec2(x * 1.1, q * 1.5 + seed * 17.0)) - 0.5);
    q += sway;
    return 0.50 * noise(vec2(x * 0.75 + seed * 57.0, q * 3.6 + seed * 13.0))
         + 0.32 * noise(vec2(x * 1.25 + seed * 91.0, q * 8.5 + seed * 29.0))
         + 0.18 * noise(vec2(x * 2.10 + seed * 23.0, q * 19.0 + seed * 41.0));
}

// a torn edge, 0..1: tongues of all sizes, each with a sharp point
float torn(float x, float side) {
    float a = abs(fract(x * 0.62 + 1.7 * noise(vec2(x * 0.5, side))) * 2.0 - 1.0), b = abs(fract(x * 1.55 + 1.3 * noise(vec2(x * 1.1, side + 3.0))) * 2.0 - 1.0);
    float c = abs(fract(x * 3.70 + 1.1 * noise(vec2(x * 2.3, side + 7.0))) * 2.0 - 1.0);
    return pow(a, 1.6) * 0.42 * (0.4 + 1.2 * noise(vec2(x * 0.4, side + 11.0))) + pow(b, 1.5) * 0.34 + pow(c, 1.4) * 0.24;
}

// the stroke: X = where its head is, tail = how far it reaches back
vec4 stroke(float x, float v, float X, float tail, float l, float seed, float t) {
    float gone = ss(0.38, 1.0, l), s = X - x - 0.34 * noise(vec2(v * 7.0, seed * 50.0 + l * 2.0)) - 0.30 * v * v, k = clamp(1.0 - s / tail, 0.0, 1.0);
    // thin like a needle at its tail, wide and round at its head
    float round_ = s < 0.55 ? sqrt(max(0.0, 1.0 - pow((0.55 - s) / 0.62, 2.0))) : 1.0;
    float w = 0.90 * pow(k, 0.72) * round_;
    if (w < 0.004) w = 0.004;
    float q = v / w, n = hairs(x - t * 0.35, v * 1.25, seed), a = abs(q);
    // the edges are torn: tongues that lean back along the way it came
    a /= 0.58 + 0.72 * torn(x - t * 0.35 + abs(v) * 2.6 + seed * 37.0, step(0.0, v) * 23.0 + seed * 60.0);
    // full in the middle, only single hairs towards its edges and its tail; at the end it goes out hair by hair from the tail
    float body = 1.0 - pow(a, 2.0), hot = pow(k, 1.8);
    // loose hairs along both edges, with nothing between them
    float loose = ss(0.30, 0.80, a), comb = noise(vec2(x * 0.55 + seed * 19.0, v * 15.0 + 2.2 * noise(vec2(x * 0.5, seed * 8.0))));
    float h = body * (0.66 + 0.56 * hot) + (n - 0.50) * mix(1.50, 1.10, hot) - 0.10 + loose * ((comb - 0.50) * 2.1 - 0.10);
    h -= gone * (0.45 + 1.7 * (1.0 - n) * (1.25 - 0.6 * k) + 0.6 * (1.0 - k));
    h = mix(-1.0, h, ss(1.06, 0.92, a));
    if (s < -0.07) h = -1.0;
    float aa = fwidth(n) * 1.1 + fwidth(v) / w * 0.6;
    vec4 c = cel(h, ss(0.44, 0.56, noise(vec2(x * 0.5, v * 5.0 + seed * 70.0))), aa);
    // the light round it
    float out_ = max(abs(v) - w * 0.8, 0.0), front = max(-s, 0.0);
    float g = exp(-(out_ + front) * 6.5) * pow(k, 0.6) * ss(1.0, 0.75, abs(v)) * (1.0 - gone) * ss(-0.9, -0.1, s);
    c.rgb += warm(vec3(0.02, 0.16, 0.95), 0.0) * g * 0.55 * (1.0 - c.a);
    c.a += 0.10 * g * (1.0 - c.a);
    return c;
}

// one crown of spikes; the value falls from the middle to their edges
float spikes(float r, float th, float n, float seed, float lo, float hi, float wide) {
    float a = th / FULL * n, best = -1.0;
    for (int o = -1; o <= 1; o++) {
        float c = floor(a) + float(o), id = mod(c, n);
        float h1 = hash(vec2(id + 1.0, seed * 97.0 + 1.0)), h2 = hash(vec2(id + 5.0, seed * 61.0 + 2.0));
        float at = (c + 0.5 + 0.8 * (h1 - 0.5)) / n * FULL, L = mix(lo, hi, h2 * h2);
        float d = abs(sin(th - at)) * r, room = wide * max(1.0 - r / L, 0.0);
        best = max(best, r < L ? 1.0 - r / L * 0.65 - d / max(room, 0.0005) * 0.35 - step(room, d) * 9.0 : -1.0);
    }
    return best;
}

// thin lines on their way out, sharp at both ends. x = how much of a line, y = its number
vec2 rays(float r, float th, float n, float seed, float l, float lo, float hi, float wide, float px) {
    float a = th / FULL * n;
    vec2 best = vec2(0.0);
    for (int o = -1; o <= 1; o++) {
        float c = floor(a) + float(o), id = mod(c, n);
        float h1 = hash(vec2(id + 2.0, seed * 47.0 + 3.0)), h2 = hash(vec2(id + 7.0, seed * 83.0 + 5.0)), h3 = hash(vec2(id + 11.0, seed * 29.0 + 7.0));
        if (h3 < 0.25) continue;
        float at = (c + 0.5 + 0.9 * (h1 - 0.5)) / n * FULL, go = 1.0 - exp(-(l + 0.02) * (4.0 + 4.0 * h3));
        float to = mix(lo, hi, h2) * go, from = to * mix(0.30, 0.72, h1) + (to * 0.98 - to * mix(0.30, 0.72, h1)) * ss(0.35, 1.0, l);
        float k = (r - from) / max(to - from, 0.001);
        if (k <= 0.0 || k >= 1.0) continue;
        float d = abs(sin(th - at)) * r, w = wide * (0.5 + h3) * (1.0 - 0.6 * l);
        w *= wide > 0.02 ? (1.0 - k) * ss(0.0, 0.10 + 0.25 * noise(vec2(d * 120.0, h1 * 90.0)), k) * 1.3 : pow(k, 0.7) * pow(1.0 - k, 0.7) * 2.2;
        float on = clamp((w - d) / px + 0.5, 0.0, 1.0) * min(1.0, w / px + 0.25);
        if (on > best.x) best = vec2(on, h2 * 0.5 + h1 * 0.5);
    }
    return best;
}

vec4 burst(vec2 p, float l, float seed, float t) {
    float r = length(p), th = atan(p.y, p.x) + 3.14159265, px = max(length(vec2(dFdx(p.x), dFdy(p.x))), 0.0005);
    float grow = 1.0 - exp(-(l + 0.03) * 13.0), gone = ss(0.22, 0.80, l);
    // the star: jagged, its tones broken by streaks that run outward
    float R = r / (0.35 + 0.65 * grow) / (1.0 + 0.15 * l);
    float wob = th + 0.10 * (noise(vec2(r * 9.0, seed * 60.0)) - 0.5);
    float h = max(spikes(R, wob, 53.0, seed, 0.26, 0.52, 0.030), spikes(R, wob, 31.0, seed + 0.37, 0.28, 0.66, 0.046));
    h = max(h, spikes(R, wob, 13.0, seed + 0.71, 0.22, 0.50, 0.075));
    // bites out of the points
    if (h > 0.0) h -= 0.55 * ss(0.45, 0.85, noise(vec2(th * 26.0 + seed * 11.0, r * 24.0 - l * 10.0))) * ss(0.10, 0.30, R);
    float ang = noise(vec2(th * 14.0 / FULL * 6.0, r * 5.0 - l * 5.0 + seed * 40.0)), fine = noise(vec2(th * 40.0 / FULL * 6.0, r * 9.0 - l * 8.0 + seed * 9.0));
    if (h > 0.0) h = (h - 0.34) * 1.30 + 0.60 * (ang - 0.5) + 0.34 * (fine - 0.5) + 0.55 * exp(-R * R * 45.0);
    // it opens from the middle, eaten out in streaks
    h -= gone * (0.75 + 1.1 * (1.0 - ang)) * (1.25 - 0.9 * min(R * 1.6, 1.0));
    vec4 c = cel(h, ss(0.45, 0.6, ang), px * 9.0);
    // pale splinters and thin rays
    vec2 a = rays(r, th, 9.0, seed + 0.13, l, 0.45, 0.74, 0.030, px);
    vec4 pale = vec4(warm(mix(vec3(0.05, 0.62, 1.0), vec3(0.50, 1.0, 0.98), step(0.45, a.y)), 0.0), 1.0) * a.x;
    vec2 b = rays(r, th, 44.0, seed + 0.53, l, 0.50, 0.98, 0.0085, px);
    vec2 d = rays(r, th, 27.0, seed + 0.83, l, 0.40, 0.90, 0.0075, px);
    if (d.x > b.x) b = d;
    vec3 bc = b.y > 0.62 ? vec3(0.42, 0.16, 1.0) : b.y > 0.36 ? vec3(0.08, 0.30, 1.0) : vec3(0.10, 0.68, 1.0);
    bc = warm(bc, step(0.62, b.y));
    float left = 1.0 - ss(0.65, 1.0, l);
    c = over(c, over(pale * left, vec4(bc, 1.0) * b.x * left));
    float g = exp(-r * 5.0) * ss(1.0, 0.6, r) * (1.0 - ss(0.05, 0.7, l));
    c.rgb += warm(vec3(0.02, 0.17, 0.95), 0.0) * g * 0.9 * (1.0 - c.a);
    c.a += 0.12 * g * (1.0 - c.a);
    return c * ss(1.0, 0.96, r);
}

// dark blue wisps curling on where the stroke has passed
vec4 smoke(float x, float u, float v, float l, float seed, float t) {
    float wx = 0.9 * (noise(vec2(x * 0.7 - t * 0.12, v * 1.6 + seed * 9.0)) - 0.5), wy = 0.9 * (noise(vec2(x * 0.9 + 7.0, v * 1.3 - t * 0.10 + seed * 5.0)) - 0.5);
    float n1 = 1.0 - abs(noise(vec2(x * 0.75 + wx - t * 0.10 + seed * 33.0, (v + wy) * 2.6 + seed * 21.0)) * 2.0 - 1.0);
    float n2 = 1.0 - abs(noise(vec2(x * 1.5 + wx * 2.0 - t * 0.15, (v + wy) * 5.0 + seed * 3.0)) * 2.0 - 1.0);
    float n = pow(n1, 3.0) * 0.70 + pow(n2, 3.0) * 0.45;
    float at = 1.0 - pow(abs(v) / 0.85, 2.0), ends = ss(0.0, 0.25, u) * ss(1.0, 0.72, u);
    float h = 0.62 * n * (0.5 + 0.5 * at) + 0.14 * at * ends - 0.40 - 0.40 * ss(0.30, 1.0, l) - 0.5 * (1.0 - ss(0.0, 0.16, l)) - (1.0 - ends) * 0.35;
    float e = 0.008 + fwidth(n) * 0.8;
    vec3 c = mix(vec3(0.04, 0.05, 0.50), vec3(0.06, 0.18, 0.90), ss(-e, e, h - 0.07));
    c = mix(c, vec3(0.05, 0.50, 1.0), ss(-e, e, h - 0.16));
    if (heat > 0.5) c = mix(vec3(0.80, 0.02, 0.08), warm(c, 0.0), ss(-e, e, h - 0.05));
    float a = ss(-e, e, h) * 0.70 * ss(1.0, 0.8, abs(v));
    return vec4(c * a, a);
}

void main() {
    // (the very same number in every pixel, or everything drawn from it breaks into dots)
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0, l = vertexColor.g, force = vertexColor.a, t = Ult.x;
    float what = vertexColor.b * 16.0 + 0.03;
    int kind = int(what);
    heat = fract(what) > 0.68 ? 2.0 : fract(what) > 0.35 ? 1.0 : 0.0;
    float code = floor(texCoord0.y * 0.5), ar = code / 8.0, u = texCoord0.x, v = (texCoord0.y - code * 2.0 - 0.5) * 2.0;
    float len = 2.0 * ar, x = u * len;
    vec4 c = vec4(0.0);
    if (kind == 0) {
        float go = 1.0 - pow(1.0 - clamp(l / 0.28, 0.0, 1.0), 2.0), end = len - 0.45;
        float X = mix(min(1.2, end * 0.4), end, go) + 0.25 * ss(0.28, 1.0, l);
        c = stroke(x, v, X, max(1.0, X - 0.05), l, seed, t);
    } else if (kind == 1) {
        c = burst(vec2(u * 2.0 - 1.0, v), l, seed, t);
    } else if (kind == 2) {
        c = smoke(x, u, v, l, seed, t);
    } else if (kind == 3) {
        // a splinter on its way: a thin leaf, sharp at both ends
        float w = 0.9 * pow(max(u * (1.0 - u) * 4.0, 0.0), 0.8), a = clamp((w - abs(v)) / max(fwidth(v), 0.01) + 0.5, 0.0, 1.0) * (1.0 - ss(0.6, 1.0, l));
        vec3 k = seed > 0.80 ? vec3(0.95, 0.55, 1.0) : seed > 0.42 ? vec3(0.44, 0.18, 1.0) : seed > 0.2 ? vec3(0.10, 0.45, 1.0) : vec3(0.35, 0.95, 1.0);
        c = vec4(warm(k, step(0.42, seed)) * a, a);
    } else {
        // the light it throws on what is round
        float r = length(vec2(u * 2.0 - 1.0, v));
        c = vec4(warm(vec3(0.04, 0.20, 1.0), 0.0), 0.05) * pow(max(1.0 - r, 0.0), 2.0) * (1.0 - l);
    }
    c *= force;
    if (c.r + c.g + c.b + c.a < 0.004) discard;
    fragColor = vec4(lighter(c.rgb), c.a);
}
