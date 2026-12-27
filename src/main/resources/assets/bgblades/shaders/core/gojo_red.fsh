#version 150

// 0.126: everything red of Gojo's third ability (client/fx/GojoShotFx), after the user's picture. colour = (seed, l = how far it
// has gone 0..1, kind / 16, strength); Ult = (time in ticks, the middle of the screen effect x, y, 0). Premultiplied.
// 0 the sphere, 1 strokes of light, 2 red glass, 3 pale glass (the strands), 4 red light, 5 amber light, 6 smoke, 7 behind everybody,
// 8 the burst, 9 the way it has flown, 10 the threads of flecks out of the sphere, 11 the sphere of the red variant's third part, 12 its blots, 13 its blades of light, 14 the sphere of the third ability. Ribbons: uv.x = along (0 tail, 1 head), uv.y = across.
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
    return noise(p) * 0.52 + noise(p * 2.1 + 17.0) * 0.28 + noise(p * 4.3 + 41.0) * 0.20;
}

const vec3 RED = vec3(0.98, 0.07, 0.08), HOT = vec3(1.0, 0.80, 0.74), DEEP = vec3(0.20, 0.0, 0.015);

float solid(vec3 p) {
    float i = floor(p.z), f = p.z - i;
    return mix(noise(p.xy + i * vec2(17.3, 9.1)), noise(p.xy + (i + 1.0) * vec2(17.3, 9.1)), f * f * (3.0 - 2.0 * f));
}

// 0.130: the i-th place the sun of it breaks out: xyz = the point of the ball (z to the eye), w = how far it has gone (< 0 = quiet this time)
vec4 outbreak(float i, float seed, float t) {
    float turn = 34.0 + 9.0 * i, at = t / turn + i * 0.37, n = floor(at);
    vec2 h = vec2(n + seed, i * 5.0 + 1.0);
    float a = hash(h) * 6.2831853, z = 0.05 + 0.50 * hash(h + 11.0), flat1 = sqrt(1.0 - z * z);
    return vec4(cos(a) * flat1, sin(a) * flat1, z, hash(h + 23.0) < 0.30 ? -1.0 : fract(at) * 1.5);
}

vec4 sphere(vec2 s, float seed, float l, float t) {
    // 0.128, after the user's second picture: a crimson ball, no glass and no window of light; round it a frayed ring of pale
    // pink light, broken into flecks, and a soft white pink glow
    float r = length(s), d = r / 0.42, an = atan(s.y, s.x);
    vec2 on = vec2(cos(an), sin(an));
    // 0.129: the ball keeps its size; only the light that wraps it breathes, from close about it to a little wider (once in 1.2 seconds)
    float breath = 0.5 - 0.5 * cos(t * 6.2831853 / 24.094), out1 = mix(0.95, 1.20, breath), da = d / out1;
    float glow = pow(clamp(1.0 - (r / out1 - 0.36) / 0.64, 0.0, 1.0), 2.2) * smoothstep(1.0, 0.85, r) * mix(0.85, 1.15, breath);
    vec4 o = vec4(vec3(1.0, 0.50, 0.54) * glow * 0.80, glow * 0.42);
    // the ring: its line wanders in and out, thick here and thin there
    float way = 1.13 + 0.16 * (noise(on * 2.2 + vec2(seed, t * 0.05)) - 0.5) + 0.12 * (noise(on * 6.0 - vec2(t * 0.07, seed)) - 0.5);
    float wide = 0.05 + 0.10 * noise(on * 3.0 + vec2(t * 0.06, seed + 8.0)), line = smoothstep(wide, wide * 0.35, abs(da - way));
    float fleck = noise(s * 21.0 + on * t * 0.05 + seed), torn = smoothstep(0.30, 0.46, fleck);
    float loose = smoothstep(0.66, 0.76, noise(s * 24.0 - on * t * 0.10 + seed + 5.0)) * smoothstep(1.02, 1.12, da) * smoothstep(1.62, 1.25, da);
    float ring = clamp(line * torn + loose * 0.85, 0.0, 1.0);
    // 0.130: the ball turns without rest (once in 1.1 seconds) about a leaning axis: what is on it goes round with it. Its size never changes
    vec2 q = s / 0.42;
    float z = sqrt(max(0.0, 1.0 - min(1.0, dot(q, q)))), g = t * 6.2831853 / 22.0215, cg = cos(g), sg = sin(g);
    vec3 nrm = vec3(q, z), m = vec3(0.94 * nrm.x + 0.34 * nrm.y, 0.94 * nrm.y - 0.34 * nrm.x, nrm.z);
    m = vec3(cg * m.x - sg * m.z, m.y, sg * m.x + cg * m.z);
    float land = solid(m * vec3(2.3, 3.2, 2.3) + 7.0), vein = 1.0 - abs(solid(m * vec3(3.0, 4.6, 3.0) + land * 1.5 + 20.0) * 2.0 - 1.0);
    vec3 b = mix(vec3(0.50, 0.0, 0.045), vec3(0.88, 0.035, 0.09), smoothstep(0.28, 0.68, land));
    b = mix(b, vec3(1.0, 0.24, 0.20), pow(vein, 9.0) * 0.75) * mix(0.72, 1.0, smoothstep(0.0, 0.6, z));
    // the little white ball in the middle of it, seen through the red
    float c = length(q);
    b = mix(b, vec3(1.0, 0.45, 0.42), pow(clamp(1.0 - c / 0.72, 0.0, 1.0), 1.5) * 0.85);
    b = mix(b, vec3(1.0, 0.97, 0.95) - vec3(0.0, 0.14, 0.14) * smoothstep(0.15, 0.36, c), smoothstep(0.36, 0.29, c));
    // the breaking out: a wave that runs over the ball from that point, and a loop of red fire that rises from it and is torn off
    float loop1 = 0.0, hot1 = 0.0;
    for (int k = 0; k < 3; k++) {
        vec4 e = outbreak(float(k), seed, t);
        if (e.w < 0.0 || e.w >= 1.0) continue;
        float u = e.w, gone = 1.0 - smoothstep(0.55, 1.0, u), far = acos(clamp(dot(nrm, e.xyz), -1.0, 1.0));
        float wave = exp(-pow((far - 1.7 * u) / 0.13, 2.0)) + 0.5 * exp(-pow((far - 1.7 * u + 0.38) / 0.10, 2.0));
        b = mix(b, vec3(1.0, 0.36, 0.28), clamp(wave, 0.0, 1.0) * gone * 0.85 * smoothstep(0.30, 0.42, c));
        vec2 up = normalize(e.xy), v = q - up * length(e.xy) * 0.96;
        float x = v.x * up.y - v.y * up.x, y = dot(v, up), rise = 1.0 - pow(1.0 - u, 2.2);
        float w = 0.24 + 0.30 * rise, h = 0.15 + 0.98 * rise, lean = (hash(vec2(e.x, 3.0)) - 0.5) * 0.9;
        x -= lean * y * 0.6;
        float ring1 = length(vec2(x / w, y / h)), tear = noise(vec2(x * 7.0 + seed, y * 6.0 - t * 0.16));
        float foot = smoothstep(-0.04, 0.06, y), off1 = abs(ring1 - 0.80 + (tear - 0.5) * 0.26);
        float band = smoothstep(0.24, 0.13, off1) * foot, core1 = smoothstep(0.10, 0.02, off1) * foot;
        // thin tongues torn off outward
        band = max(band, smoothstep(0.62, 0.74, noise(vec2(atan(x / w, y / h) * 5.0 + seed, ring1 * 3.0 - t * 0.22))) * smoothstep(1.45, 0.95, ring1) * smoothstep(0.70, 0.85, ring1) * foot);
        float on1 = smoothstep(0.0, 0.10, u) * smoothstep(-0.25, 0.10, 1.0 - u * 1.25 + (tear - 0.5) * 0.9 + 0.12);
        loop1 = max(loop1, band * on1);
        hot1 = max(hot1, core1 * on1 * (1.0 - 0.7 * u));
    }
    // while it fills it is all light
    b = mix(vec3(1.0, 0.80, 0.80), b, l);
    o = mix(o, vec4(mix(vec3(1.0, 0.62, 0.64), vec3(1.0, 0.96, 0.94), smoothstep(0.40, 0.62, fleck)), 1.0), ring);
    o = mix(o, vec4(b, 1.0), smoothstep(1.03, 0.96, d));
    loop1 *= l * smoothstep(1.0, 0.92, r);
    return mix(o, vec4(mix(vec3(0.78, 0.0, 0.03), vec3(1.0, 0.40, 0.26), hot1), 1.0), clamp(loop1, 0.0, 1.0));
}

vec4 flecks(vec2 uv, float seed, float l, float t) {
    // the crooked threads that run out of the ring: pale crumbs of light strung along a line, l = its length / its width / 64
    float x = uv.x * l * 64.0, v = uv.y * 2.0 - 1.0, thin = mix(0.75, 0.30, uv.x);
    float at = (noise(vec2(x * 0.45, seed)) - 0.5) * 0.7, crumb = noise(vec2(x * 1.7, v * 1.8 + seed * 3.0)), big = noise(vec2(x * 0.5 - t * 0.04, seed + 9.0));
    float a = smoothstep(thin * (0.35 + 0.8 * big), thin * 0.12, abs(v - at)) * smoothstep(0.34, 0.50, crumb);
    a = max(a, 0.9 * smoothstep(0.72, 0.82, noise(vec2(x * 1.9 + 40.0, v * 2.4 + seed))) * smoothstep(1.0, 0.7, abs(v)));
    float haze = exp(-v * v * 3.0) * 0.22;
    vec3 c = mix(vec3(1.0, 0.55, 0.57), vec3(1.0, 0.95, 0.92), smoothstep(0.42, 0.66, crumb));
    return mix(vec4(vec3(1.0, 0.25, 0.30) * haze, haze * 0.4), vec4(c, 1.0), a);
}

vec4 stroke(vec2 uv, float seed, float t) {
    // long exposures: a few fine threads side by side, drawn together at both ends
    float v = uv.y * 2.0 - 1.0, end = smoothstep(0.0, 0.40, uv.x) * smoothstep(1.0, 0.95, uv.x), sum = 0.0, core = 0.0;
    for (int i = 0; i < 6; i++) {
        float f = float(i), at = (hash(vec2(f, seed)) * 2.0 - 1.0) * 0.72 * (0.45 + 0.55 * sin(uv.x * 3.1)) + (noise(vec2(uv.x * 2.2 + f * 7.0, seed)) - 0.5) * 0.25;
        float w = 0.035 + 0.06 * hash(vec2(seed, f + 3.0)), d = (v - at) / w, on = 0.45 + 0.55 * noise(vec2(uv.x * 5.0 - t * 0.2, f + seed));
        sum += exp(-d * d * 0.22) * on * 0.55;
        core += exp(-d * d) * on;
    }
    float haze = exp(-v * v * 5.0) * 0.42, a = clamp(sum + haze, 0.0, 1.0) * end;
    vec3 c = mix(RED, HOT, clamp(core * 0.9 * (0.4 + 0.6 * uv.x), 0.0, 1.0));
    return vec4(c * a, a * 0.80);
}

vec4 glass(vec2 uv, float seed, float t, float pale) {
    float n = uv.y * 2.0 - 1.0, h = sqrt(max(0.0, 1.0 - n * n)), run = noise(vec2(uv.x * 7.0 + seed, t * 0.03)), lump = noise(vec2(uv.x * 16.0 + seed * 2.0, 4.0));
    vec3 body = mix(mix(DEEP, vec3(0.62, 0.02, 0.03), run), mix(vec3(0.46, 0.06, 0.06), vec3(0.86, 0.34, 0.31), run), pale);
    vec3 c = body + mix(vec3(0.85, 0.06, 0.05), vec3(0.60, 0.26, 0.24), pale) * pow(1.0 - h, 1.4);
    // the light runs along one side in a broken line, a thinner one along the other
    float line = exp(-pow((n + 0.38 + (lump - 0.5) * 0.22) / 0.13, 2.0)) * smoothstep(0.25, 0.60, run + 0.25 * lump);
    float other = exp(-pow((n - 0.52) / 0.09, 2.0)) * smoothstep(0.45, 0.70, lump);
    c = mix(c, vec3(1.0, 0.88, 0.85), clamp(line + other * 0.6, 0.0, 1.0));
    float a = smoothstep(1.0, 0.86, abs(n)) * mix(0.95, 0.62 + 0.35 * line + 0.25 * pow(1.0 - h, 1.5), pale);
    return vec4(c * a, a);
}

vec4 behind(vec2 p, float mode, float l, float t) {
    float wall = fbm(p * 1.7 + vec2(3.0, t * 0.010)), grain = fbm(p * vec2(5.0, 6.0) + 9.0), dark = length(p * vec2(0.55, 0.75));
    if (mode < 0.5) { // the sphere is on his hand: the light of the day sinks into a dark red
        vec3 c = mix(vec3(0.07, 0.004, 0.010), vec3(0.34, 0.025, 0.035), wall * 0.8 + grain * 0.35);
        float a = 0.86 + 0.14 * smoothstep(0.1, 1.2, dark);
        return vec4(c * a, a);
    }
    // the shot: everything rushes out of the point it flies to
    vec2 d = p - Ult.yz;
    float r = length(d) + 1e-4, an = atan(d.y, d.x), fade = 1.0 - smoothstep(0.30, 1.0, l);
    float rays = 0.0, hot = 0.0;
    for (int i = 0; i < 3; i++) {
        float f = float(i), k = 26.0 + 22.0 * f, u = (an / 6.2831853 + 0.5) * k, cell = floor(u), x = fract(u) - 0.5, h = hash(vec2(cell, f * 3.0 + 1.0));
        float from = fract(h * 7.0 + log(r) * 0.42 - t * (0.16 + 0.10 * h)), on = step(0.58, h);
        float w = 0.10 + 0.32 * hash(vec2(cell, f + 9.0)), s = smoothstep(w, w * 0.2, abs(x)) * smoothstep(0.0, 0.5, from) * smoothstep(1.0, 0.85, from) * on;
        rays += s;
        hot += s * smoothstep(w * 0.5, 0.0, abs(x));
    }
    float away = smoothstep(0.03, 0.40, r);
    // broad brushed curves of red turning round it
    float curl = noise(vec2(an * 1.27323954 * 1.5 + log(r) * 3.2 - t * 0.10, log(r) * 1.6 - t * 0.12)), band = smoothstep(0.52, 0.74, curl) * (0.6 + 0.6 * grain);
    vec3 c = mix(vec3(0.12, 0.0, 0.012), vec3(0.50, 0.012, 0.03), wall) + vec3(0.62, 0.02, 0.03) * band * away;
    c = mix(c, RED, clamp(rays * 0.75, 0.0, 1.0) * away);
    c = mix(c, HOT, clamp(hot * 0.8, 0.0, 1.0) * away * 0.60);
    c += vec3(1.0, 0.45, 0.38) * exp(-r * 5.0) * (1.0 - l);
    c = mix(c, vec3(1.0, 0.35, 0.30), 0.75 * smoothstep(0.10, 0.0, l));
    float a = 0.94 * mix(fade, fade * clamp(0.35 + rays + band, 0.0, 1.0), smoothstep(0.25, 0.7, l));
    return vec4(min(c, vec3(1.0)) * a, a);
}

vec4 burst(vec2 s, float seed, float l) {
    float an = atan(s.y, s.x), r = length(s), out1 = 0.24 + 0.62 * (1.0 - pow(1.0 - l, 3.0));
    float spikes = noise(vec2(an * 5.0 + 20.0, seed)) * 0.6 + noise(vec2(an * 13.0 + 60.0, seed + 5.0)) * 0.4;
    float d = r / (out1 * (0.62 + 0.62 * pow(spikes, 1.6))), fill = fbm(s * 5.0 + seed - l * 2.0);
    float hole = smoothstep(0.15, 1.0, l) * 1.05, a = smoothstep(1.0, 0.82, d) * smoothstep(hole - 0.25, hole + 0.10, d + (fill - 0.5) * 0.9 + 0.12);
    vec3 c = mix(HOT, RED, smoothstep(0.15, 0.55, d + l * 0.8 + (fill - 0.5) * 0.4));
    // torn along the way it flies apart: dark cracks, hot threads
    float along = fbm(vec2(an * 6.0 + 30.0, r * 3.0 - l * 4.0 + seed));
    c = mix(c, vec3(0.34, 0.0, 0.015), smoothstep(0.42, 0.62, along + 0.35 * d - 0.12) * 0.9);
    c = mix(c, vec3(1.0, 0.62, 0.55), smoothstep(0.60, 0.72, 1.0 - along) * (1.0 - 0.6 * l));
    float glow = pow(clamp(1.0 - r, 0.0, 1.0), 2.0) * (1.0 - l) * 0.7;
    a *= 1.0 - smoothstep(0.75, 1.0, l);
    return vec4(c * a + RED * glow * (1.0 - a), max(a, glow * 0.4));
}

// 0.136: the sphere of his bare face (gojo_face), as a thing one could walk round: a white heart whose fur stands out of it on all
// sides, in a shell of red one sees through in the middle and not at its edge. Marched through; it turns about a leaning axis.
vec4 twin(vec2 s, float seed, float t) {
    float g = t * 0.21, cg = cos(g), sg = sin(g), drawing = floor(t * 0.75) * 3.1;
    vec2 q = s / 0.34;
    float r = length(q), an = atan(q.y, q.x);
    // (its outline is not quite round)
    float edge = 1.0 + 0.05 * (noise(vec2(cos(an), sin(an)) * 1.6 + vec2(3.0, g)) - 0.5) * 2.0;
    r /= edge;
    float glow = exp(-max(0.0, r - 1.0) / 0.42) * smoothstep(1.0, 0.62, length(s)) * 0.80;
    vec4 o = vec4(vec3(0.95, 0.13, 0.15) * glow, glow * 0.80);
    if (r > 1.04) return o;
    float z0 = sqrt(max(0.0, 1.0 - min(1.0, r * r))), thick = 0.0;
    vec3 c = vec3(0.0), sun = normalize(vec3(-0.45, 0.65, 0.62));
    float hit = 0.0;
    for (int i = 0; i < 40; i++) {
        vec3 p = vec3(q / edge, z0 - 2.0 * z0 * (float(i) + 0.5) / 40.0);
        float d = length(p);
        vec3 n = p / max(d, 0.001), m = vec3(0.94 * n.x + 0.34 * n.y, 0.94 * n.y - 0.34 * n.x, n.z);
        m = vec3(cg * m.x - sg * m.z, m.y, sg * m.x + cg * m.z);
        float hair = solid(m * 9.0 + 30.0 + drawing) * 0.6 + solid(m * 19.0 + 60.0 - drawing) * 0.4;
        hair = smoothstep(0.34, 0.80, hair);
        float out1 = 0.60 + 0.27 * hair;
        if (d < out1) {
            // white, rosy where it turns from the light and deep between the hairs
            float lit = 0.5 + 0.5 * dot(n, sun), deep = smoothstep(0.58, 0.80, d);
            c = mix(vec3(0.95, 0.72, 0.72), vec3(1.0, 0.99, 0.975), smoothstep(0.05, 0.50, lit + 0.25 * n.z));
            c = mix(c, vec3(1.0, 0.82, 0.82), deep * 0.30);
            hit = 1.0;
            break;
        }
        thick += (2.0 * z0 / 40.0) * smoothstep(0.55, 1.0, d);
    }
    vec3 n = vec3(q / edge, z0);
    float shade = 0.5 + 0.5 * dot(n, sun);
    vec3 red = mix(vec3(0.50, 0.0, 0.05), vec3(0.90, 0.17, 0.22), smoothstep(0.15, 0.95, shade));
    float veil = hit > 0.5 ? clamp(1.0 - exp(-max(0.0, thick - 0.20) * 2.8), 0.0, 1.0) : 1.0;
    c = mix(c, red, veil);
    // the dark line of its edge, the light sliding over the shell
    c = mix(c, vec3(0.62, 0.02, 0.09), smoothstep(0.90, 0.985, r) * 0.75);
    c += vec3(1.0, 0.86, 0.84) * pow(max(0.0, dot(n, normalize(sun + vec3(0.0, 0.0, 1.0)))), 60.0) * 0.35;
    return mix(o, vec4(min(c, vec3(1.0)), 1.0), smoothstep(1.03, 0.98, r));
}

// 0.161: the sphere of the third ability, after the user's "Red.mp4", as a solid ball: coral red, dark red patches crowding to its
// edge and heavier below, a thin dark line round it, right outside a bright red glow. The patches lie on the round of it and go
// round with it (three times a second), slowly changing; a side to the light, a side in the shade, the glow behind catching its
// dark edge. No glassy spot on it, and every edge is one pixel wide however near it is (the user: never blurred)
vec3 slope(vec3 c) {
    c = fract(c * vec3(0.1031, 0.1030, 0.0973));
    c += dot(c, c.yzx + 33.33);
    float w = fract((c.x + c.y) * c.z) * 2.0 - 1.0, a = fract((c.x + c.z) * c.y) * 6.2831853;
    return vec3(sqrt(max(0.0, 1.0 - w * w)) * vec2(cos(a), sin(a)), w);
}

float leaning3(vec3 p) {
    vec3 i = floor(p), f = p - i, u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    vec2 e = vec2(0.0, 1.0);
    vec4 near = vec4(dot(slope(i), f), dot(slope(i + e.yxx), f - e.yxx), dot(slope(i + e.xyx), f - e.xyx), dot(slope(i + e.yyx), f - e.yyx));
    vec4 off = vec4(dot(slope(i + e.xxy), f - e.xxy), dot(slope(i + e.yxy), f - e.yxy), dot(slope(i + e.xyy), f - e.xyy), dot(slope(i + e.yyy), f - e.yyy));
    vec4 m = mix(near, off, u.z);
    return 1.5 * mix(mix(m.x, m.y, u.x), mix(m.z, m.w, u.x), u.y);
}

float cloud(vec3 p) {
    return 0.5 + 0.44 * leaning3(p) + 0.17 * leaning3(p * 2.1 + 7.3) + 0.07 * leaning3(p * 4.3 + 3.1);
}

// the leaning axis it turns about
vec3 turned(vec3 n, float g) {
    vec3 m = vec3(0.95 * n.x + 0.31 * n.y, 0.95 * n.y - 0.31 * n.x, n.z);
    float c = cos(g), k = sin(g);
    return vec3(c * m.x - k * m.z, m.y, k * m.x + c * m.z);
}

// 0.195 (the user: the purple sphere in place of the red one, as big as that was, without its white core, in the red one's colours):
// gojo_purple.fsh's "purple" in red, turning as fast as the one before it (three times a second). That one: git tag sfera-rossa-prima.
vec4 ball(vec2 s, float seed, float t) {
    vec2 q = s / 0.34;
    float r = length(q), px = max(fwidth(r), 1e-4), out1 = max(0.0, r - 1.06) / 0.48;
    float glow = mix(0.20, 0.95, exp(-out1 * out1)) * smoothstep(2.6, 1.4, r);
    vec4 o = vec4(mix(vec3(0.86, 0.05, 0.14), vec3(0.90, 0.22, 0.28), smoothstep(1.5, 1.05, r)) * glow, glow * 0.78);
    float z = sqrt(max(0.0, 1.0 - r * r)), g = t * 0.9424778;
    // on it, and half as deep within it (slower)
    vec3 n = vec3(q, z), a = turned(n, g), m = turned(vec3(q, z * 0.5), g * 0.6);
    float c1 = cloud(a * 1.9 + seed), c2 = cloud(m * 2.7 + seed * 2.3), c3 = cloud(a * 1.6 + 31.0);
    float d = r + (c2 - 0.5) * 0.22 * smoothstep(0.1, 0.5, r), light = dot(n, vec3(-0.50, 0.62, 0.605));
    vec3 c = mix(vec3(0.91, 0.33, 0.33), vec3(0.78, 0.17, 0.20), smoothstep(0.10, 0.66, d));
    c = mix(c, vec3(0.55, 0.045, 0.085), smoothstep(0.66, 0.98, d));
    // the clouds: dark red and coral, most near the outline
    float rim = mix(0.30, 1.0, smoothstep(0.40, 0.82, r));
    c = mix(c, vec3(0.42, 0.0, 0.04), smoothstep(0.52, 0.74, c1) * rim * 0.85);
    c = mix(c, vec3(0.93, 0.36, 0.34), smoothstep(0.52, 0.72, c3) * rim * 0.60);
    c *= 1.0 - 0.20 * smoothstep(0.48, 0.26, c2);
    c += vec3(0.20, 0.09, 0.08) * smoothstep(0.54, 0.76, c2);
    // a ball: its side to the light, its side in the shade
    c *= mix(vec3(0.55, 0.42, 0.46), vec3(1.06), smoothstep(-0.60, 0.50, light));
    // the stars
    for (int i = 0; i < 2; i++) {
        vec3 w = (i == 0 ? a : m) * (i == 0 ? 13.0 : 17.0), e = floor(w);
        vec3 h = slope(e + 5.0 * float(i)) * 0.5 + 0.5;
        float far = length(fract(w) - 0.5 - 0.25 * (h - 0.5));
        c += vec3(1.0, 0.78, 0.70) * step(0.955, h.z) * smoothstep(0.26, 0.10, far) * (0.6 + 0.4 * sin(t * 0.5 + h.x * 90.0));
    }
    // the line of light round it
    float edge = 1.2 * exp(-pow((r - 0.968) / 0.022, 2.0)) + 0.40 * pow(smoothstep(0.84, 0.985, r), 2.0);
    c = mix(c, vec3(1.0, 0.62, 0.58), clamp(edge, 0.0, 1.0));
    return mix(o, vec4(min(c, vec3(1.0)), 1.0), clamp((1.0 - r) / px + 0.5, 0.0, 1.0));
}

// a blot of red torn off it, pointed at the near end, with a red blur round it
vec4 blot(vec2 uv, float seed) {
    float e = (uv.x * 2.0 - 1.0) * 1.35, y = (uv.y * 2.0 - 1.0) * 2.0 / (0.72 + 0.34 * clamp(e, -1.0, 1.0));
    float m = length(vec2(e, y)) - 1.0 + (noise(vec2(e * 2.6 + seed, y * 1.6)) - 0.5) * 0.30;
    float a = smoothstep(0.05, -0.05, m), h = exp(-max(0.0, m) / 0.24) * 0.6 * smoothstep(1.0, 0.72, max(abs(uv.x * 2.0 - 1.0), abs(uv.y * 2.0 - 1.0)));
    vec3 c = mix(vec3(0.84, 0.03, 0.12), vec3(0.66, 0.0, 0.06), noise(uv * vec2(7.0, 3.0) + seed)) + vec3(0.22, 0.10, 0.10) * smoothstep(0.35, 0.0, length(vec2(e - 0.35, y + 0.35)));
    return mix(vec4(vec3(0.90, 0.10, 0.12) * h, h * 0.8), vec4(c, 1.0), a);
}

// a blade of white light: narrow where it comes out, opening and fading
vec4 blade(vec2 uv) {
    float y = abs(uv.y * 2.0 - 1.0) / (0.10 + 0.90 * uv.x), a = smoothstep(1.0, 0.08, y) * smoothstep(0.0, 0.05, uv.x) * (1.0 - uv.x * uv.x) * 0.9;
    return vec4(vec3(1.0, 0.97, 0.94) * a, a * 0.85);
}

void main() {
    float seed = vertexColor.r * 37.0, l = vertexColor.g, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec2 s = texCoord0 * 2.0 - 1.0;
    vec4 o = vec4(0.0);
    if (kind == 0) o = sphere(s, seed, l, t);
    else if (kind == 1) o = stroke(texCoord0, seed, t);
    else if (kind == 2) o = glass(texCoord0, seed, t, 0.0);
    else if (kind == 3) o = glass(texCoord0, seed, t, 1.0);
    else if (kind == 4) { float g = pow(max(0.0, 1.0 - length(s)), 2.2); o = vec4(RED * g, g * 0.35); }
    else if (kind == 5) { float g = pow(max(0.0, 1.0 - length(s)), 2.4); o = vec4(mix(vec3(1.0, 0.42, 0.06), vec3(1.0, 0.86, 0.55), g) * g, g * 0.25); }
    else if (kind == 6) {
        float g = smoothstep(1.0, 0.15, length(s) + (fbm(s * 1.8 + seed + t * 0.012) - 0.5) * 0.9), f = fbm(s * 2.6 - seed + vec2(0.0, -t * 0.015));
        float a = g * smoothstep(0.22, 0.72, f) * 0.62;
        o = vec4(mix(vec3(0.13, 0.08, 0.085), vec3(0.50, 0.40, 0.40), f) * a, a);
    }
    else if (kind == 7) o = behind(texCoord0, vertexColor.r, l, t);
    else if (kind == 8) o = burst(s, seed, l);
    else if (kind == 10) o = flecks(texCoord0, seed, l, t);
    else if (kind == 11) o = twin(s, seed, t);
    else if (kind == 12) o = blot(texCoord0, seed);
    else if (kind == 13) o = blade(texCoord0);
    else if (kind == 14) o = ball(s, seed, t);
    else {
        // the way it has flown: a white hot line, red torn off it to both sides
        float v = abs(s.y), torn = fbm(vec2(texCoord0.x * 26.0 - t * 0.9, s.y * 2.5 + seed)), w = mix(0.95, 0.35, l);
        float a = smoothstep(w, w * 0.25, v + (torn - 0.5) * 0.9) * smoothstep(0.0, 0.06, texCoord0.x), core = smoothstep(0.24 * (1.0 - l), 0.0, v);
        vec3 c = mix(mix(vec3(0.60, 0.0, 0.02), RED, smoothstep(0.35, 0.65, torn)), vec3(1.0, 0.92, 0.88), core);
        a *= 1.0 - smoothstep(0.35, 1.0, l + (torn - 0.5) * 0.5);
        o = vec4(c * a, a * 0.9);
    }
    o *= vertexColor.a;
    if (o.r + o.g + o.b + o.a < 0.004) discard;
    fragColor = o;
}
