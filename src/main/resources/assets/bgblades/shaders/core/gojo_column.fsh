#version 150

// 0.235: the column of Gojo's ultimate as the user described it, a solid cylinder of energy (client/fx/GojoColumnFx). The one before it (kind 7 of
// gojo_honored): git tag colonna-0.234. colour = (seed, l, kind / 16, strength). Premultiplied; every kind writes its true depth.
// Drawn on the back faces of a box a little larger than what is seen: for every pixel the line of sight is cut with the cylinder.
// 0 the column and its light on the air, 1 the near half of one shell of the whirl, 2 its far half (seed = which shell), 3 a floating speck,
// 4 the light on the ground (l = how far the ring of the last pulse has run).
in vec2 texCoord0;
in vec4 vertexColor;
in vec3 spot;

uniform mat4 Clip;
// where the eye is: blocks from the foot; w = how wide the column is now (1 = whole)
uniform vec4 Eye;
// (ticks since it struck, its lower end, its upper end in blocks, how near the eye is to being within it: 1 = outside)
uniform vec4 Ult;

out vec4 fragColor;

const float TAU = 6.2831853;
// (the same as in Java: blocks from the axis to the edge, the blocks at the top in which it fades, ticks from pulse to pulse, shells)
const float R = 8.0, FADES = 8.0, PULSE = 34.0, SHELLS = 9.0;

const vec3 HEART = vec3(0.95, 0.99, 1.0), INNER = vec3(0.55, 0.90, 1.0), BRIGHT = vec3(0.25, 0.72, 1.0), STRONG = vec3(0.10, 0.50, 0.95);
const vec3 DEEP = vec3(0.05, 0.26, 0.72), RIM = vec3(0.75, 0.95, 1.0), STAIN = vec3(0.06, 0.20, 0.80), CYAN = vec3(0.20, 0.95, 1.0);

float hash(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    return fract(p * (p + p));
}

float hash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1130, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float solid(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    vec2 e = vec2(0, 1);
    return mix(mix(mix(hash3(i), hash3(i + e.yxx), f.x), mix(hash3(i + e.xyx), hash3(i + e.yyx), f.x), f.y),
               mix(mix(hash3(i + e.xxy), hash3(i + e.yxy), f.x), mix(hash3(i + e.xyy), hash3(i + e.yyy), f.x), f.y), f.z);
}

float cloud(vec3 p) {
    return solid(p) * 0.50 + solid(p * 2.1 + 7.3) * 0.27 + solid(p * 4.3 + 3.1) * 0.15 + solid(p * 8.7 + 1.7) * 0.08;
}

vec3 turned(vec3 n, float a) {
    float c = cos(a), s = sin(a);
    return vec3(n.x * c - n.z * s, n.y, n.x * s + n.z * c);
}

// the depth of a place (blocks from the foot)
float deep(vec3 p) {
    vec4 q = Clip * vec4(p, 1.0);
    return clamp(q.z / max(q.w, 1e-4) * 0.5 + 0.5, 0.0, 1.0);
}

// how much of the column there is at a height: it goes out over its last blocks, raggedly
float whole(float y, float ragged) {
    float over = clamp((y - Ult.z + FADES) / FADES, 0.0, 1.0);
    return pow(clamp(1.0 - over * (1.0 + ragged * 1.5), 0.0, 1.0), 1.7) * smoothstep(1.0, 0.80, over);
}

// how white the pulse makes this height: one leaves the foot every PULSE ticks and runs up to the top in 24
float pulse(float y, float ragged) {
    float run = mod(Ult.x - 2.0, PULSE), at = run / 24.0 * (Ult.z + 6.0) - 2.0, d = y + ragged - at;
    return (d > 0.0 ? exp(-d * d * 0.9) : exp(d * 0.24)) * step(2.0, Ult.x) * (1.0 - smoothstep(24.0, 30.0, run));
}

// the stars: {how bright}. n in radii, on a wall that turns
float stars(vec3 n, float many, float s, float t, float px) {
    vec3 q = n * many, g = floor(q);
    float h = hash3(g + s);
    if (h < 0.90) return 0.0;
    vec3 off = 0.55 * (vec3(fract(h * 71.0), fract(h * 137.0), fract(h * 211.0)) - 0.5);
    float far = length(fract(q) - 0.5 - off), size = max(0.20, px * many * 1.2);
    return smoothstep(size, size * 0.35, far) * pow(0.5 + 0.5 * sin(t * (0.25 + 0.35 * fract(h * 53.0)) + h * 900.0), 2.0);
}

void main() {
    float seed = vertexColor.r, l = vertexColor.g, a = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec4 o = vec4(0.0);
    vec3 d = normalize(spot - Eye.xyz), e = Eye.xyz;
    // how much of a radian a pixel is
    float fine = max(length(fwidth(d)) * 0.7, 1e-5);
    float flat2 = max(dot(d.xz, d.xz), 1e-6), b = dot(e.xz, d.xz), wide = R * max(Eye.w, 0.01), low = Ult.y, top = Ult.z, neck = top - FADES;

    if (kind == 0) {
        if (gl_FrontFacing) discard;
        // the cylinder, and above it the same line cut with its narrowing end (r^2 = R^2 (1 - 0.80 u - 0.10 u^2))
        float c = dot(e.xz, e.xz) - wide * wide, near = 1e9, far = -1e9;
        float h = b * b - flat2 * c;
        float ylow = (low - e.y) / (abs(d.y) < 1e-5 ? 1e-5 : d.y), yneck = (neck - e.y) / (abs(d.y) < 1e-5 ? 1e-5 : d.y), ytop = (top - e.y) / (abs(d.y) < 1e-5 ? 1e-5 : d.y);
        if (h > 0.0) {
            float q = sqrt(h), s0 = max((-b - q) / flat2, min(ylow, yneck)), s1 = min((-b + q) / flat2, max(ylow, yneck));
            if (s1 > s0) { near = s0; far = s1; }
        }
        float m = wide * wide * 0.80 / FADES, j = wide * wide * 0.10 / (FADES * FADES), rise = e.y - neck;
        float a2 = flat2 + j * d.y * d.y, b2 = b + (0.5 * m + j * rise) * d.y, c2 = c + (m + j * rise) * rise, h2 = b2 * b2 - a2 * c2;
        if (h2 > 0.0) {
            float q = sqrt(h2), s0 = max((-b2 - q) / a2, min(yneck, ytop)), s1 = min((-b2 + q) / a2, max(yneck, ytop));
            if (s1 > s0) { near = min(near, s0); far = max(far, s1); }
        }
        // where the line comes nearest to the axis: how far from it, in radii of that height
        float mid = max(-b / flat2, 0.0);
        bool hit = far > 0.0 && far > near;
        if (hit) mid = clamp(mid, max(near, 0.0), far);
        vec3 pm = e + d * mid;
        float up1 = clamp((pm.y - neck) / FADES, 0.0, 1.0), here = wide * sqrt(1.0 - 0.80 * up1 - 0.10 * up1 * up1), least = length(pm.xz) / here, px = max(mid, 0.5) * fine / here;
        // its light on the air
        float up = smoothstep(low - 1.0, low + 3.0, pm.y) * (1.0 - smoothstep(neck - 5.0, top - 2.5, pm.y));
        float glow = least >= 1.0 || !hit ? pow(clamp(1.0 - (max(least, 1.0) - 1.0) / 0.85, 0.0, 1.0), 3.0) * up * Ult.w : 0.0;
        o = vec4(mix(STRONG, INNER, glow * 0.6) * glow * 0.62, glow * 0.26);
        gl_FragDepth = deep(pm);
        if (hit) {
            bool within = near <= 0.0;
            float s = within ? far : near;
            vec3 p = e + d * s, n = p / R, w = (e + d * mix(max(near, 0.0), mid, 0.62)) / R;
            // two depths of clouds, the wall and farther in: round the axis against each other, both of them upwards
            vec3 q1 = turned(n, t * 0.055) - vec3(0.0, t * 0.040, 0.0), q2 = turned(w, -t * 0.075) - vec3(0.0, t * 0.062, 0.0);
            vec3 tall = vec3(1.0, 0.68, 1.0);
            float c1 = cloud(q1 * tall * 2.3 + 5.0), c2 = cloud(q2 * tall * 2.9 + 19.0), c3 = cloud(q1 * tall * 3.4 + 41.0);
            // the layers: pushed in and out by the clouds, never straight stripes
            float r = clamp(least + ((c2 - 0.5) * 0.46 + (c1 - 0.5) * 0.24) * smoothstep(1.0, 0.72, least), 0.0, 1.0);
            float core = mix(0.20, 0.36, smoothstep(0.32, 0.68, c1));
            vec3 col = mix(INNER, BRIGHT, smoothstep(core + 0.13, core + 0.20, r));
            col = mix(col, STRONG, smoothstep(0.61, 0.67, r));
            col = mix(col, DEEP, smoothstep(0.80, 0.87, r));
            // the light and the shade of the clouds
            float round1 = smoothstep(0.30, 0.60, least);
            col = mix(col, mix(BRIGHT, INNER, 0.65), smoothstep(0.545, 0.585, c2) * 0.62);
            col = mix(col, INNER, smoothstep(0.585, 0.62, c1) * 0.55);
            col *= 1.0 - 0.34 * smoothstep(0.43, 0.39, c1) * round1;
            // the stains near the edge
            float rim = smoothstep(0.52, 0.76, least);
            col = mix(col, STAIN, smoothstep(0.535, 0.570, c3) * rim * 0.80);
            col = mix(col, CYAN, smoothstep(0.425, 0.395, c3) * rim * 0.72);
            // the heart
            col = mix(col, INNER, smoothstep(core + 0.16, core + 0.02, r) * 0.85);
            col = mix(col, HEART, smoothstep(core + 0.022, core - 0.008, r));
            // stars on the wall and farther in, slowly upwards
            float far1 = s * fine / R;
            col = mix(col, vec3(1.0), clamp(stars(turned(n, t * 0.030) - vec3(0.0, t * 0.012, 0.0), 9.0, 3.0, t, far1) + stars(turned(w, -t * 0.022) - vec3(0.0, t * 0.016, 0.0), 7.0, 11.0, t, far1) * 0.8, 0.0, 1.0));
            // the pulse
            float white = pulse(p.y, (c1 - 0.5) * 9.0 - least * least * 2.0) * mix(0.25, 1.0, smoothstep(3.0, 13.0, s)); // (from close by it would fill the screen with white)
            // (by way of azure: white straight over the dark blue looks violet)
            col = mix(col, INNER, clamp(white * 1.5, 0.0, 1.0));
            col = mix(col, vec3(1.0), smoothstep(0.30, 0.85, white) * 0.92);
            // the line of light along its edge
            float line = max(0.016, px * 1.4);
            if (!within) col = mix(col, RIM, smoothstep(line * 1.6, line * 0.7, 1.0 - least) * 0.95 + 0.28 * smoothstep(0.90, 1.0, least));
            // its end in the sky, a ragged one; its head while it comes down
            // (seen from below the line goes in through the wall and comes to the axis higher up, where it is fading already)
            float body = whole(p.y, c1 - 0.5) * (within ? 1.0 : smoothstep(0.0, 0.70, whole(mix(p.y, pm.y, 0.55), (c2 - 0.5) * 0.6)));
            if (low > 0.0) body *= smoothstep(low, low + 5.0, p.y);
            float in1 = within ? 1.0 : clamp((1.0 - least) / px, 0.0, 1.0);
            // from within: a dim one, one still sees through it
            float dim = mix(0.52, 1.0, Ult.w);
            if (within) col = min(col, vec3(0.62, 0.86, 1.0)) * 0.80;
            // (as it fades its white turns to azure light, or it would look grey)
            float gone = 1.0 - body, k = in1 * body * dim, thin = k * mix(1.0, 0.45, gone) * mix(0.55, 1.0, Ult.w);
            col = mix(col, BRIGHT, smoothstep(0.0, 0.7, gone) * 0.85);
            o = vec4(col * k, thin) + o * (1.0 - k);
            gl_FragDepth = deep(p);
        }
    } else if (kind == 1 || kind == 2) {
        if (gl_FrontFacing) discard;
        // one shell of the whirl: thin arcs that climb round it
        float i = floor(seed * 16.0 + 0.5), u = i / (SHELLS - 1.0), size = (1.07 + 1.28 * pow(u, 1.35)) * R * mix(0.35, 1.0, Eye.w);
        float h = b * b - flat2 * (dot(e.xz, e.xz) - size * size);
        if (h <= 0.0) discard;
        float s = (-b + (kind == 1 ? -1.0 : 1.0) * sqrt(h)) / flat2;
        if (s <= 0.2) discard;
        vec3 p = e + d * s, n = p / size;
        if (p.y < -0.5 || p.y > top) discard;
        // (1.5 turns a second, the outer ones a little slower)
        float turn = t * 0.471 * (1.08 - 0.20 * u);
        vec3 q = turned(vec3(n.x, p.y / R, n.z), turn);
        float an = atan(q.z, q.x) / TAU, strands = 6.0, y = p.y / R;
        float bend = (solid(vec3(q.x, y * 0.9, q.z) * 1.3 + i * 7.7) - 0.5) * 1.1 + (solid(vec3(q.x, y, q.z) * 4.0 + i * 3.3) - 0.5) * 0.16 * (0.3 + u);
        float climb = 2.0 + 0.9 * hash(i + 3.0), v = an * strands + y * climb + bend, id = mod(floor(v), strands), off = (fract(v) - 0.5) / climb;
        float k = hash(id * 13.7 + i * 57.3 + 1.0), k2 = hash(id * 31.1 + i * 17.9 + 5.0);
        // each strand is cut into arcs, pointed at both ends, the farther out the more torn
        float along = fract(y * mix(0.50, 0.85, u) + k * 7.0 - t * 0.012), have = mix(0.80, 0.42, u), at = along / have;
        if (at < 1.0) {
            float shape = pow(sin(at * 3.14159), 0.6), rip = smoothstep(0.30 + 0.16 * u, 0.42 + 0.16 * u, solid(vec3(q.x, y * 1.4, q.z) * mix(3.0, 7.0, u) + i * 11.0));
            float thick = mix(0.010, 0.030, k2 * k2) * shape * mix(0.55, 1.0, rip), px = s * fine / R / max(sqrt(h) / (sqrt(flat2) * size), 0.25);
            float seen = smoothstep(thick + px * 0.6, max(thick - px * 0.6, 0.0), abs(off)) * min(1.0, thick / px * 1.6) * rip;
            float light = step(0.45, k);
            vec3 col = mix(mix(STAIN, STRONG, 0.45), mix(INNER, RIM, k2 * 0.6), light);
            seen *= mix(0.95, 0.55, u) * smoothstep(-0.5, 1.5, p.y) * (1.0 - smoothstep(neck - 6.0, top - 2.0, p.y));
            // (never across the lens; before the column fewer and fainter ones, so that it is not covered)
            seen *= smoothstep(1.0, 7.0, s);
            float before = kind == 1 ? smoothstep(1.05, 0.80, sqrt(max(dot(e.xz, e.xz) - b * b / flat2, 0.0)) / wide) : 0.0;
            seen *= mix(1.0, step(0.42, k2) * 0.92, before);
            // (half seen over the white heart a dark blue would look lilac)
            o = vec4(mix(BRIGHT, col, smoothstep(0.35, 0.90, seen)), 1.0) * seen;
        }
        gl_FragDepth = deep(p);
    } else if (kind == 3) {
        float r = length(texCoord0), k = smoothstep(0.34, 0.22, r) + 0.45 * pow(clamp(1.0 - r, 0.0, 1.0), 2.5);
        o = vec4(mix(BRIGHT, vec3(1.0), smoothstep(0.45, 0.15, r)) * k, k * 0.5);
        gl_FragDepth = gl_FragCoord.z;
    } else {
        // azure light on the ground (texCoord0 = radii of the column), the ring of the last pulse
        float r = length(texCoord0), torn = solid(vec3(texCoord0 * 2.2, 4.0)) - 0.5;
        float k = exp(-max(r - 1.0, 0.0) * 1.7) * smoothstep(3.0, 1.8, r) * (0.80 + 0.5 * (cloud(vec3(texCoord0 * 1.6, t * 0.03)) - 0.5));
        o = vec4(mix(STRONG, BRIGHT, k) * k * 0.80, k * 0.30);
        float at = 1.0 + 1.9 * (1.0 - (1.0 - l) * (1.0 - l)), w = 0.05 + 0.05 * l, off = abs(r - at - torn * 0.10 * l);
        float ring = l > 0.0 && l < 1.0 ? (smoothstep(w, w * 0.4, off) + 0.5 * exp(-off * 7.0)) * pow(1.0 - l, 1.2) : 0.0;
        ring *= smoothstep(3.0, 2.7, r);
        o += vec4(mix(INNER, RIM, 0.5), 0.6) * ring * (1.0 - o.a);
        gl_FragDepth = gl_FragCoord.z;
    }
    o *= a;
    if (o.a < 0.002 && max(o.r, max(o.g, o.b)) < 0.002) discard;
    fragColor = o;
}
