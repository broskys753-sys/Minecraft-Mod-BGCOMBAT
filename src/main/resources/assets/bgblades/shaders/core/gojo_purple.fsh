#version 150

// 0.190: everything of the last ability of Gojo's ultimate, the purple sphere (client/fx/GojoPurpleFx): the look of the user's "Purple.mp4".
// colour = (seed, l, kind / 16, strength). Premultiplied.
// 0 the red (l 0) or the blue (l 1) ball, 1 the purple one, 2 the swirl round it (l: how white a pulse has made it), 3 the rays as they fuse (l: how far it is), 4 a soft white ring (l: how purple),
// 5 the haze a ball trails (l as 0), 6 needles of light (l: 0 cream, 1 azure), 7 specks (l: 0 blurred, 1 sharp), 8 lightning, 9 light (l: 0 red, 1/3 blue, 2/3 violet, 1 white pink),
// 10 the little wave at the end: its bubble (l: how much one looks along it). Bands: uv.x = along (0 at the ball), uv.y = across.
in vec2 texCoord0;
in vec4 vertexColor;
in vec3 sight;

uniform mat4 ProjMat;
// (time, how white hot its core is, the radius of the ball in blocks, 0)
uniform vec4 Ult;
// where the eye is, from the middle of the ball, in its radii; w: 1 = seen from outside, less = from within it
uniform vec4 Eye;

out vec4 fragColor;

const float TAU = 6.2831853;
// how much wider than the ball the swirl's card is (SWIRL in GojoPurpleFx)
const float SWIRL = 2.35;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float hash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1130, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float plain(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

// the same after so many cells, both ways
float again(vec2 p, vec2 n, float s) {
    vec2 i = floor(p), f = fract(p), a = mod(i, n), b = mod(i + 1.0, n);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(a + s), hash(vec2(b.x, a.y) + s), f.x), mix(hash(vec2(a.x, b.y) + s), hash(b + s), f.x), f.y);
}

float solid(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec2 e = vec2(0, 1);
    return mix(mix(mix(hash3(i), hash3(i + e.yxx), f.x), mix(hash3(i + e.xyx), hash3(i + e.yyx), f.x), f.y),
               mix(mix(hash3(i + e.xxy), hash3(i + e.yxy), f.x), mix(hash3(i + e.xyy), hash3(i + e.yyy), f.x), f.y), f.z);
}

float cloud(vec3 p) {
    return solid(p) * 0.52 + solid(p * 2.1 + 7.3) * 0.28 + solid(p * 4.3 + 3.1) * 0.20;
}

vec3 turned(vec3 n, float a) {
    float c = cos(a), s = sin(a);
    return vec3(n.x * c - n.z * s, n.y, n.x * s + n.z * c);
}

// the line of sight through the ball: least = how near its middle it comes, at = how far its near side is
bool meets(out vec3 d, out float b, out float least, out float at) {
    d = normalize(sight);
    b = dot(Eye.xyz, d);
    float oo = dot(Eye.xyz, Eye.xyz), h = b * b - oo + 1.0;
    least = b > 0.0 ? length(Eye.xyz) : sqrt(max(oo - b * b, 0.0));
    at = -b - sqrt(max(h, 0.0));
    if (at < 0.0) at = 0.0;
    return h > 0.0 && b < 0.0 || oo < 1.0;
}

// a ball of coloured glass with clouds of light in it, a thin bright outline
vec4 twin(float seed, float l, float t) {
    vec3 d;
    float b, least, at;
    bool hit = meets(d, b, least, at);
    float px = max(fwidth(least), 1e-4);
    vec3 line = l < 0.5 ? vec3(1.0, 0.52, 0.56) : vec3(0.62, 0.82, 1.0), base = l < 0.5 ? vec3(0.93, 0.05, 0.07) : vec3(0.05, 0.26, 0.95);
    // its light on the air
    float glow = pow(clamp(1.0 - (least - 0.97) / 0.42, 0.0, 1.0), 2.6) * step(0.97, least);
    vec4 o = vec4(mix(base, line, glow * 0.55) * glow * 0.85, glow * 0.45);
    if (hit) {
        vec3 n = Eye.xyz + d * at;
        float slant = clamp(-dot(n, d), 0.0, 1.0), deep = 1.0 - least;
        // the clouds: on it and, slower, farther in
        vec3 q = turned(n, t * 0.035), w = turned(Eye.xyz + d * (-b - 0.45 * sqrt(max(1.0 - least * least, 0.0))), -t * 0.022);
        float c1 = cloud(q * 1.6 + seed * 9.0), c2 = cloud(w * 1.9 + seed * 17.0 + 4.0);
        float bright = smoothstep(0.36, 0.78, c1) * 0.50 + smoothstep(0.34, 0.76, c2) * 0.70, dark = smoothstep(0.54, 0.22, c1) * 0.55 + smoothstep(0.50, 0.22, c2) * 0.35;
        vec3 c = base * mix(0.52, 1.0, smoothstep(0.0, 0.62, deep)) * (0.92 + 0.16 * n.y);
        c = mix(c, l < 0.5 ? vec3(0.50, 0.0, 0.04) : vec3(0.02, 0.08, 0.52), dark * 0.75);
        vec3 lit = l < 0.5 ? vec3(1.0, 0.33, 0.32) : vec3(0.42, 0.70, 1.0);
        c = mix(c, lit, bright * (0.25 + 0.65 * smoothstep(0.0, 0.7, deep)));
        c += (l < 0.5 ? vec3(0.22, 0.05, 0.05) : vec3(0.10, 0.17, 0.12)) * smoothstep(0.35, 1.0, deep);
        // the outline: a line of light, soft towards the inside
        float edge = 1.15 * exp(-pow((least - 0.965) / 0.026, 2.0)) + 0.42 * pow(smoothstep(0.80, 0.98, least), 2.0);
        c = mix(c, line, clamp(edge, 0.0, 1.0));
        float in1 = smoothstep(0.0, px * 1.5, 1.0 - least);
        o = mix(o, vec4(c, 1.0) * 0.97, in1);
    }
    return o * mix(0.25, 1.0, Eye.w);
}

// the purple one: white in its heart, pink, magenta, violet towards the outline; clouds of blue and hot pink near it, small stars, a thin line of light round it
vec4 purple(float seed, float t) {
    vec3 d;
    float b, least, at;
    bool hit = meets(d, b, least, at);
    float px = max(fwidth(least), 1e-4), hot = clamp(Ult.y, 0.0, 1.0);
    float glow = pow(clamp(1.0 - (least - 0.98) / 0.50, 0.0, 1.0), 2.4) * step(0.98, least);
    vec4 o = vec4(mix(vec3(0.42, 0.10, 0.85), vec3(1.0, 0.62, 1.0), glow * 0.6) * glow * 0.70, glow * 0.30);
    if (hit) {
        vec3 n = Eye.xyz + d * at, m = Eye.xyz + d * (-b - 0.5 * sqrt(max(1.0 - least * least, 0.0)));
        float c1 = cloud(turned(n, t * 0.030) * 1.9 + seed * 9.0), c2 = cloud(turned(m, -t * 0.045) * 2.7 + seed * 23.0), c3 = cloud(turned(n, t * 0.018) * 1.6 + 31.0);
        // (its layers are not quite round: the clouds push them about)
        float r = least + (c2 - 0.5) * 0.22 * smoothstep(0.1, 0.5, least), core = mix(0.20, 0.36, hot);
        vec3 c = mix(vec3(0.84, 0.28, 1.0), vec3(0.55, 0.13, 0.94), smoothstep(0.42, 0.74, r));
        c = mix(c, vec3(0.36, 0.08, 0.72), smoothstep(0.72, 0.98, r));
        // the clouds near the outline
        float out1 = smoothstep(0.48, 0.80, least);
        c = mix(c, vec3(0.16, 0.24, 0.95), smoothstep(0.56, 0.74, c1) * out1 * 0.62);
        c = mix(c, vec3(1.0, 0.16, 0.74), smoothstep(0.55, 0.72, c3) * out1 * 0.50);
        c *= 1.0 - 0.22 * smoothstep(0.46, 0.28, c2) * smoothstep(0.35, 0.65, least);
        c += vec3(0.30, 0.12, 0.34) * smoothstep(0.55, 0.75, c2) * 0.6;
        c *= 0.93 + 0.14 * n.y;
        // the light from its heart
        c = mix(c, vec3(1.0, 0.46, 1.0), pow(clamp(1.0 - (r - core) / 0.50, 0.0, 1.0), 1.5) * 0.92);
        c = mix(c, vec3(1.0, 0.95, 1.0), smoothstep(core + 0.17, core - 0.03, r));
        // the stars
        for (int i = 0; i < 2; i++) {
            vec3 q = turned(i == 0 ? n : m, t * (i == 0 ? 0.030 : -0.02)) * (i == 0 ? 13.0 : 17.0), g = floor(q);
            float h = hash3(g + 5.0 * float(i)), far = length(fract(q) - 0.5 - 0.25 * (vec3(h, fract(h * 7.0), fract(h * 13.0)) - 0.5));
            c += vec3(1.0, 0.90, 1.0) * step(0.955, h) * smoothstep(0.26, 0.05, far) * (0.6 + 0.4 * sin(t * 0.5 + h * 90.0));
        }
        float edge = 1.2 * exp(-pow((least - 0.968) / 0.022, 2.0)) + 0.40 * pow(smoothstep(0.84, 0.985, least), 2.0);
        c = mix(c, vec3(1.0, 0.70, 1.0), clamp(edge, 0.0, 1.0));
        o = mix(o, vec4(min(c, vec3(1.0)), 1.0), smoothstep(0.0, px * 1.5, 1.0 - least));
    }
    return o * mix(0.22, 1.0, Eye.w);
}

// many fine arcs winding out from it, dark violet and lilac, turning, torn off at their outer ends
vec4 swirl(vec2 uv, float seed, float l, float t) {
    vec2 s = (uv * 2.0 - 1.0) * SWIRL;
    float r = length(s), a = atan(s.y, s.x) / TAU;
    if (r < 0.55 || r > SWIRL) return vec4(0.0);
    // (1.5 times round a second)
    float g = log(r), turn = fract(t * 0.075), turn2 = fract(t * 0.094), turn3 = fract(t * 0.083);
    // across the arcs, along them (each octave whole round it)
    float f1 = again(vec2(g * 13.0 + a * 13.0 + t * 0.02, (a + turn) * 5.0), vec2(13.0, 5.0), 3.0);
    float f2 = again(vec2(g * 34.0 + a * 34.0, (a + turn2) * 7.0), vec2(34.0, 7.0), 11.0);
    float f3 = again(vec2(g * 76.0 + a * 76.0, (a + turn3) * 9.0), vec2(76.0, 9.0), 29.0);
    float light = f1 * 0.38 + f2 * 0.44 + f3 * 0.18, there = again(vec2(g * 9.0 + a * 9.0, (a + turn) * 6.0), vec2(9.0, 6.0), 51.0) * 0.55 + f2 * 0.45;
    // thick at the ball, single arcs at last
    float far = (r - 1.0) / (SWIRL - 1.0) + 0.16 * (f1 - 0.5), need = mix(-0.15, 0.86, pow(clamp(far, 0.0, 1.0), 0.75)), k = smoothstep(need, need + 0.17, there) * smoothstep(1.0, 0.72, far);
    vec3 c = mix(vec3(0.10, 0.04, 0.21), vec3(0.38, 0.20, 0.66), smoothstep(0.34, 0.54, light));
    c = mix(c, vec3(0.70, 0.52, 0.96), smoothstep(0.56, 0.72, light));
    c = mix(c, vec3(0.62, 0.20, 0.95), 0.45 * smoothstep(0.35, 0.0, far));
    // a pulse of light runs out through it
    float white = l * smoothstep(0.40, 0.62, light) * smoothstep(0.75, 0.15, far);
    c = mix(c, vec3(1.0, 0.84, 1.0), white);
    return vec4(c, 1.0) * k * mix(0.86, 0.50, clamp(far, 0.0, 1.0));
}

// rays and broken rings of white and pink, the moment the two are one
vec4 rays(vec2 uv, float seed, float l, float t) {
    vec2 s = uv * 2.0 - 1.0;
    float r = length(s), a = atan(s.y, s.x) / TAU, k = floor(t);
    float ray = pow(again(vec2(a * 26.0, k * 3.0), vec2(26.0, 997.0), 1.0), 5.0) * 1.3 + pow(again(vec2(a * 61.0, k * 5.0), vec2(61.0, 997.0), 5.0), 7.0);
    float ring = again(vec2(r * 17.0 - t * 1.1, a * 7.0), vec2(400.0, 7.0), 9.0) * 0.6 + again(vec2(r * 43.0 - t * 1.9, a * 9.0), vec2(400.0, 9.0), 17.0) * 0.4;
    float disc = smoothstep(1.0, 0.90, r), heart = pow(clamp(1.0 - r / 0.42, 0.0, 1.0), 0.8);
    float w = clamp(ray * smoothstep(0.05, 0.30, r) + smoothstep(0.52, 0.76, ring) * 0.55 + heart * 1.3, 0.0, 1.0);
    vec3 c = mix(mix(vec3(0.62, 0.30, 0.92), vec3(0.93, 0.62, 1.0), ring), vec3(1.0, 0.96, 1.0), w);
    return vec4(c, 1.0) * disc * clamp(0.35 + 0.30 * ring + w, 0.0, 1.0);
}

vec4 ringOf(vec2 uv, float seed, float l) {
    float r = length(uv * 2.0 - 1.0), k = 0.85 * exp(-pow((r - 0.82) / 0.085, 2.0)) + 0.38 * exp(-pow((r - 0.62) / 0.12, 2.0));
    return vec4(mix(vec3(1.0), vec3(0.78, 0.42, 1.0), l), 0.8) * k * smoothstep(1.0, 0.93, r);
}

vec4 haze(vec2 uv, float seed, float l, float t) {
    float x = uv.x, v = uv.y * 2.0 - 1.0, wide = mix(0.62, 0.92, x);
    float n = plain(vec2(x * 4.0 - t * 0.10, v * 1.8 + seed * 40.0)) * 0.55 + plain(vec2(x * 9.0 - t * 0.17, v * 4.0 + seed * 70.0)) * 0.30 + plain(vec2(x * 21.0 - t * 0.25, v * 9.0 + seed * 20.0)) * 0.15;
    float body = pow(clamp(1.0 - abs(v) / wide, 0.0, 1.0), 0.9) * pow(1.0 - x, 1.25), k = body * smoothstep(0.18, 0.72, n + 0.32 * (1.0 - x)) * smoothstep(1.0, 0.8, abs(v));
    vec3 c = l < 0.5 ? mix(vec3(0.80, 0.03, 0.04), vec3(1.0, 0.30, 0.26), n * (1.0 - x)) : mix(vec3(0.05, 0.16, 0.72), vec3(0.32, 0.58, 1.0), n * (1.0 - x));
    return vec4(c, 0.88) * min(k * 1.35, 1.0);
}

vec4 needle(vec2 uv, float l) {
    float x = uv.x, v = abs(uv.y * 2.0 - 1.0), w = 0.42 * pow(max(0.0, sin(3.14159 * pow(x, 0.7))), 0.8), k = smoothstep(w, w * 0.4, v) * step(0.002, w), g = exp(-v * v * 6.0) * w * 1.1;
    vec3 c = l < 0.5 ? vec3(1.0, 0.93, 0.82) : vec3(0.84, 0.95, 1.0), h = l < 0.5 ? vec3(1.0, 0.35, 0.25) : vec3(0.25, 0.55, 1.0);
    return mix(vec4(h * g, g * 0.4), vec4(c, 1.0), k);
}

vec4 bolt(vec2 uv, float l) {
    float v = abs(uv.y * 2.0 - 1.0), k = smoothstep(0.30, 0.16, v), g = pow(1.0 - v, 2.2);
    return mix(vec4(vec3(0.95, 0.30, 1.0) * g * 0.75, g * 0.35), vec4(1.0, 0.93, 1.0, 1.0), k);
}

vec4 dome(vec2 uv, float seed, float l, float t) {
    float n = plain(uv * vec2(1.1, 1.7) + vec2(seed * 40.0, -t * 0.12)), ripple = pow(1.0 - abs(2.0 * n - 1.0), 7.0) * (0.10 + 0.35 * l), f = l * l * l;
    vec3 c = vec3(0.50, 0.12, 0.95) * (0.10 + 0.75 * l * l) + vec3(1.0, 0.78, 1.0) * (f * f * 0.95 + ripple);
    return vec4(min(c, vec3(1.0)), clamp(0.06 + 0.35 * l * l + 0.5 * f * f + ripple * 0.5, 0.0, 1.0));
}

void main() {
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0, l = vertexColor.g, force = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec2 uv = texCoord0;
    vec4 o;
    gl_FragDepth = gl_FragCoord.z;
    if (kind <= 1) {
        o = kind == 0 ? twin(seed * 20.0, l, t) : purple(seed * 20.0, t);
        // as deep as its near side really is, or the ground would cut the flat card along a straight line
        vec3 d;
        float b, least, at;
        if (Eye.w >= 1.0 && meets(d, b, least, at) && at > 0.0) {
            float z = -at * Ult.z / length(sight) / gl_FragCoord.w;
            gl_FragDepth = clamp((ProjMat[2][2] * z + ProjMat[3][2]) / -z * 0.5 + 0.5, 0.0, 1.0);
        }
    }
    else if (kind == 2) o = swirl(uv, seed, l, t);
    else if (kind == 3) o = rays(uv, seed, l, t);
    else if (kind == 4) o = ringOf(uv, seed, l);
    else if (kind == 5) o = haze(uv, seed, l, t);
    else if (kind == 6) o = needle(uv, l);
    else if (kind == 7) {
        float r = length(uv * 2.0 - 1.0), g = pow(clamp(1.0 - r, 0.0, 1.0), 2.0);
        o = l < 0.5 ? vec4(0.90, 0.95, 1.0, 0.8) * smoothstep(1.0, 0.35, r) * 0.42 : mix(vec4(vec3(0.95, 0.75, 1.0) * g, g * 0.4), vec4(1.0), smoothstep(0.42, 0.30, r));
    } else if (kind == 8) o = bolt(uv, l);
    else if (kind == 9) {
        float g = pow(clamp(1.0 - length(uv * 2.0 - 1.0), 0.0, 1.0), 2.0);
        o = vec4(l < 0.17 ? vec3(1.0, 0.10, 0.08) : l < 0.5 ? vec3(0.08, 0.30, 1.0) : l < 0.84 ? vec3(0.62, 0.18, 1.0) : vec3(1.0, 0.90, 1.0), 0.25) * g;
    } else o = dome(uv, seed, l, t);
    fragColor = o * force;
    if (fragColor.a < 0.002 && max(fragColor.r, max(fragColor.g, fragColor.b)) < 0.002) discard;
}
