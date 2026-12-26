#version 150

// 0.150: the inside of Null's domain (client/fx/NullVoidFx), made anew after the user's third video: a great black hole low over the horizon in a swirl of torn light, white
// clouds that lie along the horizon and are drawn out towards the zenith, blots and slivers of light in them, falling stars, black water that mirrors it all.
// The whole screen: DirO + x DirX + y DirY = the way each point looks (as long as one block of depth); Eye = the camera from the middle, over the floor;
// Ult = time in ticks, the way the hole lies (radians), radius, what is drawn: 0 = the void as it is seen; 1 = a piece of the painted sky.
// 0.151: the clouds are painted once, large and fine, into a picture of the whole sky (Sampler0: across = round the horizon, the hole's way at 0; up = from the
// horizon to the zenith; alpha = where no star shows); the picture turns slowly, against the clock seen from above (Turn, radians); the hole stays where it is.
// ClipZ, ClipW = two rows of the game's own matrix, with the sway of whoever walks in it: the depth of the water is exactly that of what lies on it.
in vec2 texCoord0;
in vec4 vertexColor;

uniform sampler2D Sampler0;
uniform vec4 ClipZ;
uniform vec4 ClipW;
uniform float Turn;
uniform vec4 Ult;
uniform vec3 DirO;
uniform vec3 DirX;
uniform vec3 DirY;
uniform vec3 Eye;

out vec4 fragColor;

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

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(mix(mix(hash3(i), hash3(i + vec3(1, 0, 0)), f.x), mix(hash3(i + vec3(0, 1, 0)), hash3(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash3(i + vec3(0, 0, 1)), hash3(i + vec3(1, 0, 1)), f.x), mix(hash3(i + vec3(0, 1, 1)), hash3(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p, int n) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < n; i++) {
        s += a * noise(p);
        p = vec3(0.8 * p.x - 0.6 * p.z, p.y, 0.6 * p.x + 0.8 * p.z) * 2.03 + 3.1;
        a *= 0.5;
    }
    return s / (1.0 - 2.0 * a) * 0.97; // (as bright with few as with many)
}

const float SIZE = 4.3; // blocks from the hole's middle to its rim

// what is painted: all but the hole, whose way is 0 here
vec3 paint(vec3 d, out float bright) {
    float flat_ = max(1e-3, length(d.xz)), up = max(0.0, d.y);
    vec2 az = d.xz / flat_;
    // a drum round the eye: what is on it is drawn out more and more towards the zenith
    float h = min(up / flat_, 9.0), hh = log(1.0 + h * 1.6), turn = 0.2, side = atan(d.z, d.x);
    // everything leans up and away from the hole, to both sides
    float lean = 0.5 - 0.5 * cos(side), off = sqrt(lean);
    float y = hh - 0.62 * off * smoothstep(0.0, 0.25, lean) * (1.0 - 0.55 * lean);
    vec3 q = vec3(az * 1.45, y * 1.55 - turn);
    float w1 = fbm(q * 1.4 + 7.0, 2), w2 = fbm(q * 1.4 + vec3(19.0, 3.0, 11.0), 2);
    vec3 e = q + vec3((w1 - 0.5) * 1.5, (w2 - 0.5) * 1.5, (w1 - w2) * 0.9);
    float big = fbm(e * 1.25 + 1.7, 3), mid = fbm(e * vec3(3.8, 3.8, 5.2) + 5.0, 6), fine = fbm(vec3(az * 12.0, y * 10.0) + (w1 - 0.5) * 6.0, 6);
    float bank = exp(-pow(abs(y - 0.02) / (0.16 + 0.22 * off), 2.0)), low = exp(-hh * 1.1);
    float body = big * 0.80 + (mid - 0.47) * 0.80 + 0.40 * bank * (0.55 + 0.9 * noise(vec3(az * 1.3, 2.0))) - 0.17 - 0.30 * smoothstep(0.75, 1.5, hh) + 0.07 * smoothstep(0.1, 0.5, lean) * low;
    // smoke, everywhere a little of it
    vec3 col = vec3(0.010, 0.016, 0.021) + vec3(0.085, 0.120, 0.146) * smoothstep(0.25, 0.75, mid) * (0.4 + 1.2 * fine) * (0.35 + 0.65 * low);
    col += vec3(0.20, 0.265, 0.31) * smoothstep(0.24, 0.80, body) * (0.10 + 1.45 * fine * fine * 1.6) * (0.30 + 0.70 * low);
    col += vec3(0.075, 0.11, 0.135) * smoothstep(0.38, 0.75, fbm(vec3(az * 4.0, hh * 0.8 + 3.0), 3)) * smoothstep(0.3, 1.6, hh) * smoothstep(8.5, 3.0, h);
    // light behind it that burns through: hard edged, with a blue grey rim
    float thin = body + (fine - 0.47) * 0.50;
    float white = smoothstep(0.585, 0.665, thin) * smoothstep(1.9, 0.9, hh);
    col += vec3(0.19, 0.27, 0.32) * smoothstep(0.45, 0.60, thin) * (1.0 - white) * (0.3 + 1.2 * fine);
    col = mix(col, vec3(0.94, 0.985, 1.0) * (0.70 + 0.55 * mid), white);
    // slivers and blots, crowded in some parts of the bank, small near the hole, long along the horizon: grey to white
    float small = mix(1.55, 0.95, off);
    vec3 s = vec3(az * 17.0 * small, y * 34.0 * small) + vec3(w1, w2, w1) * 6.0;
    float where = smoothstep(0.44, 0.60, noise(vec3(az * 1.9, 9.0)) + 0.16 * bank), blot = noise(s) * 0.62 + noise(s * 2.2 + 4.0) * 0.27 + noise(s * 5.1 + 8.0) * 0.11, in_ = smoothstep(0.03, 0.30, bank) * smoothstep(1.4, 0.7, hh);
    float bits = smoothstep(0.565, 0.625, blot) * where * in_;
    col = mix(col, vec3(0.66, 0.76, 0.81) * clamp(0.12 + 1.5 * (mid - 0.25) * (0.35 + bank) + 0.4 * (blot - 0.55), 0.06, 1.0), bits * (1.0 - white) * 0.9);
    col = mix(col, vec3(0.045, 0.065, 0.08) * (0.5 + 1.5 * fine), smoothstep(0.60, 0.74, noise(s * vec3(0.6, 0.6, 1.1) + 21.0) * 0.55 + 0.75 * fine) * where * smoothstep(0.03, 0.12, hh) * white * 0.80);
    bright = white;
    return col;
}

// the painted sky, turned; 'soft' = how much coarser than sharp (what the water mirrors)
vec3 sky(vec3 d, float t, float soft, out float bright) {
    vec2 g = vec2(cos(Turn - Ult.y), sin(Turn - Ult.y));
    vec3 p = vec3(d.x * g.x - d.z * g.y, max(d.y, 0.0), d.x * g.y + d.z * g.x), px = dFdx(p), py = dFdy(p);
    float flat2 = max(1e-5, dot(p.xz, p.xz)), flat_ = sqrt(flat2);
    // (how fast the place in the picture changes, found by hand: across the seam behind him it would jump. The picture is mirrored under the horizon: no wider step than this)
    vec2 k = vec2(0.1591549, 0.6366198);
    vec2 gx = vec2((p.x * px.z - p.z * px.x) / flat2, px.y / max(flat_, 0.02)) * k * soft, gy = vec2((p.x * py.z - p.z * py.x) / flat2, py.y / max(flat_, 0.02)) * k * soft;
    vec4 was = textureGrad(Sampler0, vec2(atan(p.z, p.x) * k.x, clamp(atan(p.y, flat_) * k.y, 0.0003, 0.9997)), clamp(gx, -0.02, 0.02), clamp(gy, -0.02, 0.02));
    vec3 col = was.rgb;
    bright = was.a;
    // the hole: near enough to grow as one walks up to it
    vec3 to = vec3(cos(Ult.y) * 44.0, 7.3, sin(Ult.y) * 44.0) - Eye, w = normalize(to), sx = normalize(cross(w, vec3(0, 1, 0))), sy = cross(sx, w);
    float ahead = dot(d, w);
    if (ahead > 0.05) {
        vec2 m = vec2(dot(d, sx), dot(d, sy)) / ahead * length(to) / SIZE;
        float r = length(m), an = atan(m.y, m.x);
        if (r < 5.5) {
            // light wound round it; it streams off to the right, along the horizon
            float spin = an + 1.5 / (r + 0.35) - t * 0.0035;
            vec2 o = vec2(cos(spin), sin(spin));
            float tu = fbm(vec3(o * 1.7, r * 2.6), 3), hair = fbm(vec3(o * 2.2, r * 12.0), 4), tear = fbm(vec3(o * 4.2, r * 8.0 + 4.0), 5);
            float right = max(0.0, cos(an + 0.35)), out_ = 1.62 + 0.75 * right * right + 0.55 * (tu - 0.5);
            float disc = smoothstep(out_ + 0.55, out_ - 0.15, r);
            float burn = 0.42 + 0.9 * hair + 0.85 * (tu - 0.45) + 0.5 * smoothstep(1.45, 1.0, r) + 0.25 * right;
            vec3 light = mix(vec3(0.10, 0.15, 0.19), vec3(0.97, 1.0, 1.0), smoothstep(0.55, 1.05, burn));
            light = mix(light, vec3(0.03, 0.05, 0.065), smoothstep(0.54, 0.62, tear + 0.10 * (tu - 0.5) - 0.10 * right) * smoothstep(1.15, 1.4, r) * 0.85);
            col = mix(col, light, disc * 0.96);
            // haze, and the thin blue rings: one whole, one farther out that is open below and wavers
            col += vec3(0.21, 0.29, 0.34) * exp(-max(0.0, r - 1.5) * 0.95) * (0.1 + 1.2 * hair) * (1.0 - disc);
            float a1 = 2.32 + 0.05 * sin(an * 3.0 + t * 0.012) + 0.10 * (noise(vec3(o * 1.6, 3.0)) - 0.5), a2 = 3.35 + 0.16 * sin(an * 2.0 - t * 0.009) + 0.35 * (noise(vec3(cos(an) * 1.3, sin(an) * 1.3, t * 0.006)) - 0.5);
            float l1 = exp(-pow((r - a1) / 0.050, 2.0)) + 0.35 * exp(-pow((r - a1 + 0.17) / 0.035, 2.0)) + 0.22 * exp(-pow((r - a1) / 0.28, 2.0));
            float l2 = exp(-pow((r - a2) / 0.050, 2.0)) * smoothstep(-0.65, 0.35, sin(an)) + 0.12 * exp(-pow((r - a2) / 0.35, 2.0));
            col += vec3(0.40, 0.56, 0.66) * (l1 * (0.55 + 0.7 * tu) + l2 * (0.25 + 0.7 * noise(vec3(an * 2.0, 5.0, 1.0))));
            col += vec3(0.85, 0.95, 1.0) * exp(-pow((r - 1.035) / 0.030, 2.0)) * 0.9;
            col *= smoothstep(0.985, 1.015, r);
            bright = max(bright, max(disc, step(r, 1.02)));
        }
    }
    return col;
}

vec3 stars(vec3 d, float t) {
    vec3 col = vec3(0.0);
    // stars; short strokes that fall
    vec3 g = d * 60.0, c = floor(g);
    float k = hash3(c + 0.5), soft = length(fwidth(d)) * 45.0;
    col += vec3(0.80, 0.92, 1.0) * step(0.972, k) * smoothstep(0.05 + 0.13 * fract(k * 977.0) + soft, max(0.0, 0.02 - soft), length(g - c - 0.5)) * (0.55 + 0.45 * sin(t * 0.13 + k * 900.0));
    float el = asin(clamp(d.y, 0.0, 1.0));
    for (int i = 0; i < 2; i++) {
        // (each layer aslant its own way)
        float lane = (atan(d.z, d.x) + el * (i == 0 ? 0.35 : -0.22)) * (i == 0 ? 26.0 : 43.0), id = floor(lane), row = el * 2.6 + t * 0.012 * (0.5 + hash(vec2(id, 2.0))) + hash(vec2(id, 5.0 + float(i))), run = fract(row);
        float long_ = 0.03 + 0.09 * hash(vec2(id, floor(row)));
        col += vec3(0.60, 0.76, 0.86) * step(0.66, hash(vec2(id + 0.5, floor(row) + 8.0 * float(i)))) * smoothstep(0.036, 0.010, abs(lane - id - 0.5) * cos(el)) * smoothstep(0.0, 0.010, run) * smoothstep(long_, 0.01, run) * smoothstep(0.08, 0.3, el) * smoothstep(1.4, 1.1, el) * 0.65;
    }
    return col;
}

// specks adrift in the air: small lozenges and round ones
vec3 specks(vec3 d, float t) {
    vec3 col = vec3(0.0);
    for (int i = 0; i < 22; i++) {
        float k = float(i), a = k * 2.399 + t * 0.0018 * (0.6 + hash(vec2(k, 1.0))), e = -0.25 + 1.25 * hash(vec2(k, 3.0)) + 0.04 * sin(t * 0.02 + k);
        vec3 c = vec3(cos(a) * cos(e), sin(e), sin(a) * cos(e));
        if (dot(d, c) < 0.99) continue;
        vec3 sx = normalize(cross(c, vec3(0, 1, 0))), sy = cross(sx, c);
        vec2 q = vec2(dot(d, sx), dot(d, sy)) / (0.0035 + 0.0060 * pow(hash(vec2(k, 6.0)), 2.0));
        float w = min(0.6, length(fwidth(d)) / (0.0035 + 0.0060 * pow(hash(vec2(k, 6.0)), 2.0)) * 0.8), r = i % 2 == 0 ? abs(q.x) + abs(q.y) : length(q);
        col += vec3(0.72, 0.88, 1.0) * smoothstep(1.0 + w, 0.7 - w, r) * 0.95;
    }
    return col;
}

vec3 turned(vec3 d) {
    vec2 g = vec2(cos(Turn), sin(Turn));
    return vec3(d.x * g.x - d.z * g.y, d.y, d.x * g.y + d.z * g.x);
}

void main() {
    if (Ult.w > 0.5) { // (each point from four, so that no edge is a staircase)
        vec4 sum = vec4(0.0);
        vec2 dx = dFdx(texCoord0), dy = dFdy(texCoord0);
        for (int i = 0; i < 4; i++) {
            vec2 q = texCoord0 + (float(i % 2) * 0.5 - 0.25) * dx + (float(i / 2) * 0.5 - 0.25) * dy;
            float a = q.x * 6.2831853, e = clamp(q.y, 0.0, 1.0) * 1.5707963, b;
            vec3 c = paint(vec3(cos(a) * cos(e), sin(e), sin(a) * cos(e)), b);
            sum += vec4(clamp(c, 0.0, 1.0), b);
        }
        fragColor = sum * 0.25;
        gl_FragDepth = 0.0;
        return;
    }
    vec3 ray = DirO + DirX * texCoord0.x + DirY * texCoord0.y, d = normalize(ray);
    // (no deeper than the wall: what stands beyond it, chests, signs, whoever walks there, must not show through)
    float t = Ult.x, R = Ult.z + 0.7, qa = dot(ray, ray), qb = dot(Eye, ray), qd = qb * qb - qa * (dot(Eye, Eye) - R * R), depth = qd > 0.0 ? max(0.5, (sqrt(qd) - qb) / qa) : 46.0;
    vec3 col = vec3(0.0);
    float bright = 0.0;
    if (d.y < 0.0) {
        float s = Eye.y / max(1e-5, -ray.y), steep = clamp(-d.y, 0.0, 1.0);
        depth = min(depth, s);
        vec2 at = Eye.xz + ray.xz * s, x = d.xz / max(1e-3, length(d.xz));
        // a mirror that trembles: in level strokes far off, in slow swells near by
        float far = smoothstep(4.0, 30.0, s), u = dot(at, x), v = dot(at, vec2(-x.y, x.x));
        float level = (noise(vec3(u * 1.3 / (1.0 + s * 0.12), v * 0.16, t * 0.05)) - 0.5) * smoothstep(0.0, 0.05, steep) * smoothstep(0.55, 0.15, fwidth(u) * 1.3 / (1.0 + s * 0.12)), swell = noise(vec3(at * 0.42, t * 0.02)) - 0.5, swell2 = noise(vec3(at * 0.42 + 9.0, t * 0.02)) - 0.5;
        vec3 r = normalize(vec3(d.x + swell * 0.035, abs(-d.y + level * mix(0.030, 0.050, far) + swell2 * 0.03) + 0.002, d.z + swell2 * 0.035));
        col = sky(r, t, 1.0 + 1.5 * far, bright) * mix(0.88, 0.10, pow(steep, 0.60)) + vec3(0.004, 0.007, 0.010);
        // the shore: a dark line
        col *= 0.45 + 0.55 * smoothstep(0.0, 0.022, steep);
        // old rings, hardly to be seen, that go on widening by themselves
        for (int i = 0; i < 5; i++) {
            float k = float(i), age = fract(t * 0.0022 + k * 0.2), id = floor(t * 0.0022 + k * 0.2) * 7.0 + k;
            vec2 c = (vec2(hash(vec2(id, 1.0)), hash(vec2(id, 2.0))) - 0.5) * 24.0, m = at - c;
            float a = atan(m.y, m.x), wide = 1.0 + 11.0 * age, wob = 0.05 * sin(a * 2.0 + id) + 0.035 * sin(a * 5.0 + id * 2.0) + 0.018 * sin(a * 9.0 - id), w = 0.035 + 0.0045 * s;
            col += vec3(0.24, 0.36, 0.42) * exp(-pow((length(m) - wide * (1.0 + wob)) / w, 2.0)) * sin(age * 3.14159) * 0.42 * exp(-s * 0.05);
        }
    } else {
        col = sky(d, t, 1.0, bright);
        col += stars(turned(d), t) * (1.0 - clamp(bright, 0.0, 1.0));
    }
    col += specks(turned(d), t);
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
    vec4 there = vec4(ray * depth, 1.0);
    gl_FragDepth = clamp(0.5 + 0.5 * dot(ClipZ, there) / max(1e-4, dot(ClipW, there)), 0.0, 1.0);
}
