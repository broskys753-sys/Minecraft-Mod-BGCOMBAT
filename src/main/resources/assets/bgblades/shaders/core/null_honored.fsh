#version 150

// 0.131: the light in the film of Null's ultimate (client/fx/NullHonoredFx). colour = (seed, l, kind / 16, strength); Ult.x = time in ticks.
// Premultiplied. 0 the rays that fall on him (uv.x across -1..1, uv.y 0 the ground .. 1; l = 1 by night), 1 the light they make on the
// ground, 4 the light at the foot of the column, 5 lightning (uv.x along, uv.y across), 6 the glint of an eye.
// 0.132, the ray of the user's video: 7 the column (uv.x = across, 1 = its edge; uv.y = blocks over the ground; l = how far it has closed): white,
// cyan round it (0.134: a round one, not flat; the flat one: git tag colonna-0.133), white lightning along both edges, cyan cracks aslant; 8 the burst where it begins and where it strikes; 9 the
// ball it is loaded in (l > 0.5 = the picture with the splashes, or the one with the needles); 10 the thin arcs round it as it goes off (l = 0..1).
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

// between numbers at whole steps, in straight lines: the zigzag of lightning
float zig(float x, float k) {
    float i = floor(x);
    return mix(hash(vec2(i, k)), hash(vec2(i + 1.0, k)), x - i);
}

// how far out a ring of sharp points reaches at the angle 'an': n of them, each with its own length and lean
float spikes(float an, float n, float k, float sharp) {
    float a = (an / 6.2831853 + 0.5) * n, i = floor(a), f = a - i, h = hash(vec2(i, k)), top = 0.30 + 0.40 * hash(vec2(i, k + 3.0));
    float up = f < top ? f / top : (1.0 - f) / (1.0 - top);
    return pow(up, sharp) * (0.25 + 0.75 * h * h);
}

// lightning wound round a wall 8 blocks from its middle: u = round it, y = up it; {the bolt, the light at its sides}
vec2 wound(float u, float y, float st) {
    float q = (y - u * 8.0 * 0.85 + (zig(u * 3.0, st + 0.3) - 0.5) * 3.4 + (zig(u * 9.0, st + 1.3) - 0.5) * 1.2) / 13.0, id = floor(q), d = abs(q - id - 0.5) * 13.0 / 1.31;
    float w = 0.10 + 0.42 * zig(u * 2.0 + id * 3.0, st + 2.3);
    return vec2(smoothstep(w, w * 0.55, d), exp(-max(0.0, d - w) * 2.2));
}

const vec3 SUN = vec3(1.0, 0.82, 0.46), MOON = vec3(0.62, 0.78, 1.0);
const vec3 CYAN = vec3(0.16, 0.74, 1.0), PALE = vec3(0.70, 0.96, 1.0);
const vec3 RAY = vec3(0.13, 0.97, 1.0), RIM = vec3(0.16, 0.80, 1.0), HALO = vec3(0.12, 0.50, 1.0); // (measured in the video)

void main() {
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0 * 37.0, l = vertexColor.g, a = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec2 s = texCoord0;
    vec4 o = vec4(0.0);
    vec3 warm = mix(SUN, MOON, l);
    if (kind == 0) {
        float x = s.x, edge = smoothstep(1.0, 0.72, abs(x));
        // single rays side by side, slowly changing; dust in them
        float rays = 0.45 + 0.75 * noise(vec2(x * 5.0 + seed, t * 0.020)) * noise(vec2(x * 13.0 - seed, 4.0 - t * 0.03)) + 0.35 * noise(vec2(x * 2.2, seed + t * 0.012));
        float tall = smoothstep(1.0, 0.55, s.y) * mix(1.0, 0.72, smoothstep(0.0, 0.3, s.y)) * smoothstep(0.0, 0.02, s.y);
        float dust = smoothstep(0.86, 0.95, noise(vec2(x * 46.0 + seed, s.y * 900.0 + t * 0.20))) * 0.30;
        float k = edge * tall * (rays + dust * edge);
        o = vec4(warm * k * 0.62, k * 0.20);
    } else if (kind == 1) {
        float r = length(s), k = smoothstep(0.72, 0.50, r) * (0.85 + 0.25 * noise(s * 3.0 + t * 0.02)) + 0.35 * exp(-r * r * 5.0) + 0.16 * smoothstep(1.0, 0.5, r);
        o = vec4(warm * k * 0.58, k * 0.12);
    } else if (kind == 7) {
        const float R = 8.0; // (blocks from its middle to its edge)
        float x = s.x, ax = abs(x), y = s.y, side = x < 0.0 ? 3.0 : 11.0, st = mod(floor(t / 1.5), 97.0), flow = y + mod(t, 240.0) * 2.5;
        float edge = 1.0 + (zig(flow * 0.22, side) - 0.5) * 0.12 + (zig(flow * 0.9, side + 1.0) - 0.5) * 0.05;
        float core = 0.47 + 0.012 * sin(t * 2.1);
        float in1 = smoothstep(edge + 0.02, edge - 0.02, ax);
        // 0.134: a real cylinder. ca = how far this spot of its wall stands out towards the eye; Ult.y = where round it the eye is, Ult.z = how
        // high the eye is, Ult.w = how far away: from them the place on its near wall (uf, yf), on its far one (ub, yb) and on the white one in it (uc, yc)
        float cx = clamp(x, -1.0, 1.0), ca = sqrt(1.0 - cx * cx), th = asin(cx), lift = clamp((Ult.z - y) / max(Ult.w, 10.0), -1.5, 1.5) * R, turn = Ult.y + mod(t, 240.0) * 0.11;
        float uf = turn - th, yf = y + lift * ca, ub = turn + th + 3.1416, yb = y - lift * ca, run = mod(t, 240.0) * 2.5;
        float xc = clamp(x / core, -1.0, 1.0), cc = sqrt(1.0 - xc * xc), uc = turn - asin(xc), yc = y + lift * core * cc;
        float open = smoothstep(9.0, 16.0, Ult.w); // (no near wall for an eye that is in it)
        float wh = smoothstep(core + 0.012, core - 0.012, ax);
        // the far wall, blue, through the cyan: deep between the white one and its edge, bright again where the wall is seen along itself
        vec3 c = mix(vec3(0.02, 0.50, 0.92), RAY, smoothstep(0.55, 0.05, ca) * 0.9);
        c = mix(c, RAY, exp(-max(0.0, ax - core) * 7.0));
        c = mix(c, vec3(0.03, 0.36, 0.85), 0.50 * smoothstep(0.45, 0.80, noise(vec2(ub * 4.0, (yb + run) * 0.10))));
        vec2 back = wound(ub, yb, st + 40.0);
        c = mix(c, vec3(0.62, 0.95, 1.0), clamp(back.x * 0.75 + back.y * 0.25, 0.0, 1.0));
        // the white one in the middle, round too: cyan towards its sides, faint streaks that go round with it
        vec3 w0 = mix(vec3(0.42, 0.93, 1.0), vec3(1.0), smoothstep(0.0, 0.50, cc));
        w0 = mix(w0, vec3(0.70, 0.97, 1.0), 0.35 * smoothstep(0.55, 0.85, noise(vec2(uc * 5.0, (yc + run * 1.3) * 0.07))));
        vec3 body = mix(c, vec3(1.0), 0.55 * exp(-max(0.0, ax - core) * 22.0));
        body = mix(body, w0, wh);
        // the near wall over it all: thin in the middle, thicker towards the edge, streaks and cracks running round it
        float veil = smoothstep(0.50, 0.85, noise(vec2(uf * 4.0 + 7.0, (yf + run) * 0.09)));
        body = mix(body, RAY, open * mix(1.0, 0.45, wh) * (0.10 + 0.30 * veil + 0.30 * smoothstep(0.7, 0.2, ca)));
        body = mix(body, PALE, open * 0.45 * smoothstep(0.74, 0.95, noise(vec2(uf * 15.0, (yf + run) * 0.12))));
        float q = (yf + uf * R * 0.70 + (zig(uf * 4.0, st) - 0.5) * 2.2) / 9.0, id = floor(q), off = abs(q - id - 0.2 - 0.6 * hash(vec2(id, 5.0))) * 9.0 / 1.22;
        float thick = step(0.45, hash(vec2(id, floor(st / 5.0) + 0.5))) * (0.05 + 0.40 * zig(uf * 2.5 + id, st + 2.0));
        float crack = smoothstep(thick, thick * 0.55, off) * step(0.01, thick);
        body = mix(body, mix(RIM, vec3(0.03, 0.52, 0.88), smoothstep(core - 0.1, core + 0.1, ax)), crack);
        // lightning wound round it: white, with a cyan edge that shows on the white too
        vec2 front = wound(uf, yf, st) * mix(0.0, 1.0, open);
        body = mix(body, RIM, clamp(front.y * 0.85, 0.0, 1.0));
        body = mix(body, vec3(1.0), front.x);
        float k = in1 * mix(1.0, 0.93, smoothstep(0.7, 1.0, ax));
        // the light round it
        float halo = exp(-max(0.0, ax - 0.95) * 3.4) * smoothstep(2.9, 1.8, ax) * (0.75 + 0.25 * noise(vec2(flow * 0.10, side)));
        o = vec4(HALO * halo * 0.85, halo * 0.42);
        o = vec4(body * k, k) + o * (1.0 - k);
        // the lightning along the edge: long, thick and thin by turns, new every tick and a half
        for (int i = 0; i < 5; i++) {
            float n = side + float(i) * 7.0 + st * 0.37, out1 = i == 4 ? 0.34 : 0.10;
            float yy = flow * (i == 4 ? 1.4 : 1.0) + float(i) * 13.0, e = 0.25;
            float p0 = (zig(yy * 0.13, n) - 0.5) * 0.36 + (zig(yy * 0.60, n + 1.0) - 0.5) * 0.09, p1 = (zig((yy + e) * 0.13, n) - 0.5) * 0.36 + (zig((yy + e) * 0.60, n + 1.0) - 0.5) * 0.09;
            float slope = (p1 - p0) * R / e, d = abs(ax - 0.96 - out1 * zig(yy * 0.05, n + 2.0) - p0) * R / sqrt(1.0 + slope * slope);
            float big = smoothstep(i == 4 ? 0.55 : 0.30, 0.95, zig(yy * 0.17, n + 3.0)), w = big * (i < 2 ? 0.62 : 0.34);
            float bolt = smoothstep(w, w * 0.6, d) * step(0.01, big), g = exp(-max(0.0, d - w) * 1.7) * smoothstep(0.0, 0.25, big) * 0.75;
            o = vec4(RAY * g, g * 0.6) + o * (1.0 - g * 0.6);
            o = vec4(vec3(1.0) * bolt, bolt) + o * (1.0 - bolt);
        }
        o = clamp(o, 0.0, 1.0);
        o.rgb = mix(o.rgb, vec3(o.a), l * 0.7);
    } else if (kind == 8) {
        // new points every tick; the white star in the torn cyan one
        float r = length(s), an = atan(s.y, s.x), st = mod(floor(t), 89.0) + seed, big = 0.85 + 0.3 * hash(vec2(st, 8.0));
        float far = 0.36 + 0.60 * spikes(an, 15.0, st, 1.7) + 0.05 * zig(an * 9.0, st), near = (0.30 + 0.38 * spikes(an + 0.3, 13.0, st + 20.0, 1.5)) * big;
        float holes = smoothstep(0.30, 0.36, noise(s * 9.0 + st * 3.0) + 0.5 * smoothstep(0.62, 0.40, r));
        float cy = smoothstep(far, far - 0.015, r) * holes, wh = smoothstep(near, near - 0.02, r);
        float g = exp(-max(0.0, r - 0.28) * 5.0) * smoothstep(1.0, 0.7, r);
        o = vec4(mix(HALO, RAY, 0.5) * g * 0.8, g * 0.4);
        o = vec4(RAY * cy, cy) * 0.95 + o * (1.0 - cy * 0.95);
        float soft = clamp(wh + 0.8 * exp(-max(0.0, r - near) * 20.0) * step(r, 0.95), 0.0, 1.0);
        o = vec4(vec3(1.0) * soft, soft) + o * (1.0 - soft);
    } else if (kind == 9) {
        // a flat white ball with a cyan rim (white = 0.42 of the square)
        float r = length(s), an = atan(s.y, s.x), st = mod(floor(t), 89.0) + seed;
        float g = exp(-max(0.0, r - 0.42) * 6.5) * smoothstep(1.0, 0.75, r);
        o = vec4(mix(HALO, RAY, 0.6) * g * 0.85, g * 0.35);
        if (l > 0.5) {
            float far = 0.50 + 0.46 * spikes(an, 17.0, st, 2.0) + 0.05 * zig(an * 8.0, st);
            float holes = smoothstep(0.29, 0.33, noise(s * 8.0 + st * 3.0) + smoothstep(0.50, 0.44, r) + 0.6 * smoothstep(0.62, 0.75, r));
            float cy = smoothstep(far, far - 0.012, r) * holes;
            o = vec4(RAY * cy, cy) + o * (1.0 - cy);
        } else {
            float far = 0.44 + 0.34 * spikes(an, 23.0, st, 2.6), nd = smoothstep(far, far - 0.010, r) * smoothstep(0.45, 0.47, r);
            o = vec4(vec3(0.02, 0.50, 0.62) * nd, nd) + o * (1.0 - nd);
        }
        float rim = smoothstep(0.500, 0.465, r), wh = smoothstep(0.428, 0.412, r);
        o = vec4(mix(RIM, RAY, smoothstep(0.50, 0.43, r)) * rim, rim) + o * (1.0 - rim);
        wh = clamp(wh + 0.7 * exp(-max(0.0, r - 0.42) * 60.0), 0.0, 1.0);
        o = vec4(vec3(1.0) * wh, wh) + o * (1.0 - wh);
    } else if (kind == 10) {
        // two crescents that open and fade; round them the faint skin of a bubble
        float r = length(s), an = atan(s.y, s.x);
        float a1 = pow(max(0.0, sin(an * 0.5 + seed + l * 0.8)), 3.0), a2 = pow(max(0.0, cos(an * 0.5 + seed * 1.7 - l)), 4.0);
        float w1 = 0.035 * a1 * (1.0 - l), w2 = 0.022 * a2 * (1.0 - l);
        float k = smoothstep(w1, w1 * 0.5, abs(r - 0.62)) * step(0.002, w1) + smoothstep(w2, w2 * 0.5, abs(r - 0.47)) * step(0.002, w2);
        float skin = smoothstep(0.80, 0.97, r) * smoothstep(0.985, 0.97, r) * 0.30 * (1.0 - l);
        k = clamp(k, 0.0, 1.0);
        o = vec4(vec3(0.94, 1.0, 1.0) * k, k) + vec4(PALE, 0.6) * skin * (1.0 - k);
    } else if (kind == 4) {
        float r = length(s), an = atan(s.y, s.x);
        vec2 on = vec2(cos(an), sin(an));
        float spokes = noise(on * 9.0 + seed) * noise(on * 21.0 - seed + t * 0.05), glow = exp(-r * r * 6.0);
        float wave = 0.0;
        for (int i = 0; i < 3; i++) {
            float w = fract(t * 0.055 + float(i) / 3.0);
            wave += smoothstep(0.05, 0.0, abs(r - 0.25 - 0.72 * w - 0.05 * (noise(on * 4.0 + float(i)) - 0.5))) * (1.0 - w);
        }
        float k = glow + (spokes * 1.6 * exp(-r * 2.4) + wave * 0.8) * smoothstep(1.0, 0.8, r);
        o = vec4(mix(RAY, vec3(1.0), clamp(glow * 0.9 + wave * 0.4, 0.0, 1.0)) * k, clamp(k, 0.0, 1.0) * 0.45);
    } else if (kind == 5) {
        float d = abs(s.y), k = smoothstep(0.30, 0.10, d), g = exp(-d * d * 6.0) * smoothstep(1.0, 0.7, d);
        o = vec4(vec3(1.0) * k + mix(HALO, RAY, 0.6) * g * 0.8, clamp(k + g * 0.35, 0.0, 1.0));
    } else {
        // a star with four points
        vec2 p = abs(s);
        float r = length(s), star = 0.010 / (p.x * p.y * 9.0 + 0.010) * smoothstep(1.0, 0.1, r), glow = exp(-r * r * 26.0);
        float k = clamp(star * 1.1 + glow, 0.0, 1.0);
        o = vec4(mix(CYAN, vec3(1.0), clamp(glow * 1.5 + star * 0.6, 0.0, 1.0)) * k, k * 0.5);
        // (l = 1: azure to its heart, over what is behind it: the domain's)
        if (l > 0.5) o = vec4(mix(vec3(0.04, 0.46, 1.0), vec3(0.34, 0.84, 1.0), clamp(glow * 1.2 + star * 0.5, 0.0, 1.0)), 1.0) * min(1.0, k * 1.25);
    }
    o *= a;
    if (o.a < 0.002 && max(o.r, max(o.g, o.b)) < 0.002) discard;
    fragColor = o;
}
