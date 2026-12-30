#version 150

// 0.223: the fire of Genos' thrusters (client/fx/GenosFire): deep orange, orange, yellow, white where it is hottest, in flat tones with torn edges.
// colour = (seed, how far burnt 0..1, kind / 32, strength). Ult.x = the time in ticks. Premultiplied: alpha 0 = pure light.
// kinds: 0 glow, 2 jet (u 0 = the nozzle, 1 = the point), 3 burst, 4 smoke, 5 spark (u 1 = its head), 6 ring of pressure, 7 trail (u 1 = the fist, 0 = its end), 8 white smoke, 9 white trail (as 7), 10 ball at the end of a punch of the flurry, 11 the hoop it opens into, 12 the ball of fire of his third ability (0.228), 13 what it leaves on a block: soot (k = how far its embers have cooled), 14 a stream of fire drawn into his palm (u 1 = its head), 15 a ball of the great flame (0.229), 16 reddish haze, 17 a thin bright ribbon (u 1 = its head)
// 0.230: 18 a ball of the blast: white, yellow, orange, red, black smoke; 19 a great ring of white-hot gas, torn on its inner side; 20 the air it drives before it; 21 lightning; 22 a column of light (u 0 = the ground); 23 cracks in the ground, glowing
// 0.234: 24 lightning of the ultimate, white with a violet rim, forked (along u); 25 melted ground: black crust, fire between its plates (k = how much of it is melted); 26 black smoke; 27 the reddish mist along the ground
// 0.243, second meanings: 0 a glint, blue-white; 8 wind winding over the ground; 17 a flat flash (k: white, yellow); 19 the great arch of light; 20 a ring of white air; 23 the ground on fire, in rays; 25 its cracks aglow
// 0.240, the cannon: (the beam itself: ge_beam) 29 a four-pointed star (k > 0.5: cream-coloured light lying on the ground, 1: burnt ground); 30 a thin ring of light; 31 a tongue of flame, bent (u 1 = its point)
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;

out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float grain(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float cloud(vec2 p) {
    return grain(p) * 0.55 + grain(p * 2.1 + 17.0) * 0.30 + grain(p * 4.3 + 41.0) * 0.15;
}

float hash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1130, 0.1377));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float grain3(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash3(i), hash3(i + vec3(1, 0, 0)), f.x), mix(hash3(i + vec3(0, 1, 0)), hash3(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash3(i + vec3(0, 0, 1)), hash3(i + vec3(1, 0, 1)), f.x), mix(hash3(i + vec3(0, 1, 1)), hash3(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

// h = how hot: 0 = the very edge, 1 = white
vec3 fire(float h) {
    vec3 c = mix(vec3(0.74, 0.13, 0.02), vec3(0.98, 0.36, 0.04), smoothstep(0.10, 0.20, h));
    c = mix(c, vec3(1.00, 0.58, 0.10), smoothstep(0.28, 0.38, h));
    c = mix(c, vec3(1.00, 0.82, 0.34), smoothstep(0.50, 0.60, h));
    return mix(c, vec3(1.00, 0.97, 0.84), smoothstep(0.76, 0.90, h));
}

// straight pieces between points at random: the corners of a flash
float zig(float x, float s) {
    float i = floor(x);
    return mix(hash(vec2(i, s)), hash(vec2(i + 1.0, s)), x - i) - 0.5;
}

// how far p is from the nearest seam between plates (0 = on it)
float seams(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    float a = 8.0, b = 8.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 g = vec2(x, y), c = g + 0.15 + 0.7 * vec2(hash(i + g), hash(i + g + 31.7)) - f;
        float q = length(c);
        if (q < a) { b = a; a = q; } else if (q < b) b = q;
    }
    return b - a;
}

void main() {
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0 * 37.0, k = vertexColor.g, s = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 32.0 + 0.5);
    bool second = vertexColor.b * 32.0 - float(kind) > 0.12; // (0.240: 28 a strand round the beam, 29 fire turning on a wall, 30 a wave of fire running out on it)
    vec2 uv = texCoord0, p = uv * 2.0 - 1.0;
    float d = length(p);
    vec4 o = vec4(0.0);
    if (second && kind == 0) {
        vec2 q = abs(p);
        float ray = max(exp(-q.y * 34.0 / (1.05 - q.x)) * pow(max(0.0, 1.0 - q.x), 1.6), exp(-q.x * 34.0 / (1.05 - q.y)) * pow(max(0.0, 1.0 - q.y), 1.6));
        float core = pow(max(0.0, 1.0 - d * 2.6), 1.6), a = min(1.0, ray + core) * s;
        o = vec4(mix(vec3(0.35, 0.80, 1.0), vec3(1.0), smoothstep(0.30, 0.75, ray + core)) * a + vec3(0.20, 0.62, 1.0) * pow(max(0.0, 1.0 - d), 2.5) * 0.5 * s, a * 0.6);
    } else if (second && kind == 8) {
        // strands that wind inwards, turning, thin and torn
        float an = atan(p.y, p.x), run = an + 2.6 * log(d + 0.08) + t * 0.34, sum = 0.0;
        for (int i = 0; i < 3; i++) {
            float g = float(i), m = g + 2.0, q = abs(sin(0.5 * m * run + g * 1.9 + seed + d * 1.4 * g));
            float torn = grain(vec2(cos(run), sin(run)) * 1.6 + d * 4.0 + g * 7.0 + seed);
            sum += (1.0 - smoothstep(0.0, 0.10 + 0.05 * g, q)) * smoothstep(0.30, 0.62, torn) * (0.9 - 0.2 * g);
        }
        float a = min(1.0, sum) * smoothstep(1.0, 0.72, d) * smoothstep(0.10, 0.32, d) * smoothstep(0.0, 0.08, k) * (1.0 - smoothstep(0.35, 1.0, k)) * s * 0.85;
        o = vec4(vec3(0.97, 0.96, 0.95) * a, a * 0.75);
    } else if (second && kind == 17) {
        float y = abs(p.y), core = 1.0 - smoothstep(0.42, 0.55, y), halo = pow(max(0.0, 1.0 - y), 1.6);
        vec3 c = k > 0.5 ? vec3(1.0, 0.90, 0.28) : vec3(1.0), g = k > 0.5 ? vec3(1.0, 0.46, 0.02) : vec3(0.30, 0.72, 1.0);
        float ends = smoothstep(0.0, 0.03, uv.x) * smoothstep(1.0, 0.97, uv.x);
        o = vec4((c * core + g * halo * 0.75 * (1.0 - core)) * s * ends, core * s * ends * 0.85);
    } else if (second && kind == 19) {
        // white, its inner side violet and rose, its outer one blue: more and more as it goes
        float an = atan(p.y, p.x), e = d - 0.84, w = (0.020 + 0.028 * abs(sin(an * 2.0))) * (1.0 - 0.45 * k), late = smoothstep(0.0, 0.5, k), shift = 0.022 + 0.05 * late;
        float white = exp(-e * e / (w * w)), rose = exp(-pow(e + shift, 2.0) / (w * w * 2.2)), blue = exp(-pow(e - shift, 2.0) / (w * w * 2.2)), a = (1.0 - smoothstep(0.45, 1.0, k)) * s;
        vec3 c = vec3(1.0, 0.98, 0.92) * white * (1.0 - 0.35 * late) + vec3(0.92, 0.42, 1.0) * rose * (0.35 + 0.55 * late) + vec3(0.32, 0.48, 1.0) * blue * (0.35 + 0.55 * late) + vec3(1.0, 0.85, 0.65) * exp(-abs(e) * 9.0) * 0.22;
        o = vec4(c * a * smoothstep(1.0, 0.95, d), white * a * 0.5);
    } else if (second && kind == 20) {
        float an = atan(p.y, p.x), n = mix(0.5, grain(vec2(an * 2.2 + seed, seed)), smoothstep(3.14159, 2.7, abs(an))), e = abs(d - 0.88) / ((0.012 + 0.050 * n) * (1.0 - 0.6 * k));
        float inner = smoothstep(0.45, 0.88, d) * smoothstep(0.90, 0.87, d) * 0.16;
        float a = (max(1.0 - smoothstep(0.4, 1.0, e), 0.0) * (0.45 + 0.55 * n) + inner) * (1.0 - smoothstep(0.25, 1.0, k)) * s;
        o = vec4(vec3(1.0, 0.99, 0.97) * a, a * 0.65);
    } else if (second && kind == 23) {
        // tongues of fire lying on the ground, all away from the middle, a net of them farther in
        vec2 dir = p / max(d, 0.001);
        float r1 = grain(dir * 5.0 + dir * d * 1.7 + seed), r2 = grain(dir * 11.0 - dir * d * 2.3 - seed), n = cloud(p * 5.0 + seed - dir * t * 0.02);
        float ridge = 1.0 - abs(2.0 * (r1 * 0.62 + r2 * 0.38 + (n - 0.5) * 0.38) - 1.0);
        float net = 1.0 - smoothstep(0.0, 0.34, seams(p * 6.5 + seed + (n - 0.5) * 0.8));
        float h = max(smoothstep(0.62, 1.0, ridge), net * 0.75 * smoothstep(0.75, 0.25, d)) + (n - 0.5) * 0.35;
        h -= 1.05 * smoothstep(0.12, 1.0, k) + 0.9 * smoothstep(0.62, 1.0, d + (r2 - 0.5) * 0.35) + 0.25 * smoothstep(0.30, 0.0, d);
        float a = smoothstep(0.0, 0.45, h) * s * smoothstep(1.0, 0.92, d);
        vec3 c = mix(vec3(0.80, 0.16, 0.03), vec3(1.0, 0.44, 0.05), smoothstep(0.08, 0.40, h));
        c = mix(c, vec3(1.0, 0.80, 0.30), smoothstep(0.45, 0.85, h) * (1.0 - 0.7 * k));
        o = vec4(c * a, a * 0.62);
    } else if (second && kind == 25) {
        float n = cloud(p * 4.0 + seed), e = d + (n - 0.5) * 0.5, gap = seams(p * 5.2 + seed + (n - 0.5) * 0.5), here = smoothstep(0.95, 0.35, e) * (1.0 - smoothstep(0.45, 1.0, k));
        float line = 1.0 - smoothstep(0.02, 0.05 + 0.13 * here, gap), glow = exp(-gap * 6.0) * 0.55, a = here * s;
        vec3 c = mix(vec3(0.85, 0.20, 0.03), vec3(1.0, 0.56, 0.10), here);
        c = mix(c, vec3(1.0, 0.90, 0.62), line * (1.0 - smoothstep(0.0, 0.6, k)));
        o = vec4(c * (line + glow) * a, line * a * 0.8);
    } else if (kind == 0) {
        float g = pow(max(0.0, 1.0 - d), 2.2);
        o = vec4(vec3(1.0, 0.42, 0.08) * g * s, 0.0);
    } else if (kind == 2) {
        // the gas comes out narrow, swells, runs to a torn point; bright knots along its heart
        float x = uv.x, y = abs(p.y + (grain(vec2(x * 3.0 - t * 1.1, seed)) - 0.5) * 0.5 * x);
        float wide = (0.30 + 0.55 * smoothstep(0.0, 0.25, x)) * (1.0 - smoothstep(0.22, 1.0, x)) + 0.02;
        float torn = (cloud(vec2(x * 5.0 - t * 1.5 + seed, p.y * 2.5 + seed)) - 0.5) * (0.5 + 1.3 * x);
        float h = 1.0 - y / wide * 0.80 + torn - (1.0 - s) * 0.7 - 0.25 * x;
        float knots = (0.5 + 0.5 * cos(x * 26.0 - t * 0.4)) * smoothstep(0.62, 0.1, x);
        h = max(h, (1.0 - y / (wide * 0.42)) * (0.55 + 0.55 * knots) * step(0.02, wide));
        float a = smoothstep(0.02, 0.14, h) * smoothstep(1.0, 0.92, x);
        o = vec4(fire(h) * a + vec3(1.0, 0.34, 0.04) * pow(max(0.0, 1.0 - abs(p.y)), 2.0) * (1.0 - x) * 0.35 * (1.0 - a), a * 0.75) * min(1.0, s * 1.4);
    } else if (kind == 3) {
        // tongues thrown out from the middle, hollow as it burns out, dark at the end
        float an = atan(p.y, p.x), ray = grain(vec2(an * 3.2 + seed, seed)) * 0.55 + grain(vec2(an * 7.6 - seed, 3.0)) * 0.45;
        float seam = smoothstep(3.14159, 2.6, abs(an));
        ray = mix(0.5, ray, seam);
        float reach = 0.50 + 0.52 * ray, n = cloud(p * 3.4 + seed + vec2(0.0, -t * 0.12));
        float h = (1.0 - d / reach) * 1.35 + (n - 0.5) * 0.9 - 1.15 * smoothstep(0.35, 1.0, k) - (1.0 - smoothstep(0.0, 0.8, d + 0.45 - k * 0.8)) * 0.5 * smoothstep(0.25, 0.7, k);
        h += 0.45 * (1.0 - smoothstep(0.0, 0.35, k));
        float a = smoothstep(0.02, 0.12, h);
        vec3 c = mix(fire(h), vec3(0.16, 0.12, 0.11), smoothstep(0.55, 0.95, k) * smoothstep(0.45, 0.10, h));
        o = vec4(c * a + vec3(1.0, 0.40, 0.06) * pow(max(0.0, 1.0 - d), 2.0) * 0.6 * (1.0 - k) * (1.0 - a), a * 0.92) * s;
        o *= smoothstep(1.0, 0.92, d);
    } else if (kind == 4 || kind == 8) {
        vec2 q = p + (vec2(cloud(p * 1.6 + seed), cloud(p * 1.6 - seed)) - 0.5) * 0.7;
        float n = cloud(q * 2.2 + vec2(seed, seed - t * 0.03)), h = 1.0 - length(q) * 1.25 + (n - 0.5) * 0.9 - 0.85 * smoothstep(0.30, 1.0, k);
        float a = smoothstep(0.02, 0.35, h) * s * smoothstep(0.0, 0.12, k) * smoothstep(1.0, 0.85, d);
        float tone = mix(0.20, 0.42, smoothstep(0.3, 0.75, n + p.y * 0.25)) + 0.10 * k;
        // (still glowing from below just after it has left the metal)
        vec3 c = vec3(tone, tone * 0.97, tone * 0.95) + vec3(0.55, 0.16, 0.02) * smoothstep(0.22, 0.0, k) * smoothstep(0.5, -0.6, p.y);
        if (kind == 8) c = vec3(0.86, 0.88, 0.90) + 0.14 * smoothstep(0.3, 0.75, n + p.y * 0.25);
        o = vec4(c * a, a);
    } else if (kind == 5) {
        float y = abs(p.y), w = 0.75 * uv.x * smoothstep(1.0, 0.90, uv.x) + 0.02, h = 1.0 - y / w;
        float a = smoothstep(0.0, 0.3, h) * (1.0 - smoothstep(0.6, 1.0, k)) * s;
        o = vec4(mix(vec3(1.0, 0.36, 0.05), vec3(1.0, 0.92, 0.66), smoothstep(0.25, 0.8, h) * uv.x * (1.0 - 0.7 * k)) * a, a * 0.3);
    } else if (kind == 6) {
        float an = atan(p.y, p.x), n = mix(0.5, grain(vec2(an * 4.0 + seed, k * 3.0)), smoothstep(3.14159, 2.7, abs(an)));
        float w = 0.17 * (1.0 - k) + 0.015, r = 0.90 - w - 0.05 * n, h = 1.0 - abs(d - r) / (w * (0.55 + 0.9 * n));
        float a = smoothstep(0.0, 0.5, h) * (1.0 - smoothstep(0.35, 1.0, k)) * s;
        o = vec4(mix(vec3(1.0, 0.45, 0.10), vec3(1.0, 0.93, 0.78), smoothstep(0.3, 0.9, h)) * a, a * 0.45);
    } else if (kind == 10) {
        // flat orange, as in the user's video; a hole opens in it at the end
        float n = cloud(p * 2.6 + seed), e = d + (n - 0.5) * 0.22;
        float a = smoothstep(0.88, 0.78, e) * smoothstep(0.0, 0.12, e - 0.85 * smoothstep(0.45, 1.0, k) + 0.12) * s;
        o = vec4(mix(vec3(1.0, 0.70, 0.20), vec3(1.0, 0.44, 0.05), smoothstep(0.15, 0.75, e + 0.35 * k)) * a, a * 0.85);
    } else if (kind == 11) {
        float an = atan(p.y, p.x), n = mix(0.5, grain(vec2(an * 2.6 + seed, k * 2.0)), smoothstep(3.14159, 2.7, abs(an)));
        float w = 0.26 * (1.0 - k) + 0.05, h = 1.0 - abs(d - (0.92 - w)) / (w * (0.6 + 0.7 * n));
        float a = smoothstep(0.0, 0.35, h) * (1.0 - smoothstep(0.45, 1.0, k)) * s;
        o = vec4(mix(vec3(1.0, 0.36, 0.05), vec3(1.0, 0.60, 0.16), smoothstep(0.4, 1.0, h) * (1.0 - k)) * a, a * 0.7);
    } else if (kind == 12) {
        // a round body (its radius: BODY in GenosShotFx) turning, veined with darker fire, white where it bulges to the eye; tongues all round, drawn upwards
        float body = 0.62, an = atan(p.y, p.x), r = d / body;
        vec3 n = vec3(p / body, sqrt(max(0.0, 1.0 - r * r)));
        float w = t * 0.11 + seed, c1 = cos(w), s1 = sin(w);
        vec3 q = vec3(n.x * c1 + n.z * s1, n.y * 0.94 - n.x * 0.2, n.z * c1 - n.x * s1) * 2.7 + seed * 40.0;
        q += (vec3(grain3(q + t * 0.05), grain3(q + 9.0), grain3(q - t * 0.05 + 21.0)) - 0.5) * 1.3;
        float flow = grain3(q) * 0.62 + grain3(q * 2.3 + 5.0) * 0.38;
        float veins = 1.0 - smoothstep(0.0, 0.16, abs(flow - 0.5));
        float h = 0.34 + 0.62 * n.z * n.z + (flow - 0.5) * 0.55 - 0.42 * veins * (1.0 - 0.75 * n.z);
        float solid = smoothstep(1.0, 0.965, r);
        vec2 up = vec2(p.x, p.y - 0.10 * smoothstep(0.4, 1.0, d));
        float lick = cloud(vec2(p.x * 4.2 + seed * 9.0, p.y * 3.0 - t * 0.16)) * 0.6 + grain(vec2(p.x * 9.0 - seed, p.y * 6.0 - t * 0.27)) * 0.4;
        float tongue = 1.0 - (length(up) - body * 0.92) / (0.10 + 0.34 * lick * (0.75 + 0.35 * p.y)) ;
        float flame = smoothstep(0.02, 0.18, tongue) * smoothstep(1.0, 0.93, d);
        vec3 c = mix(fire(clamp(tongue * 0.42, 0.0, 0.62)) * flame, fire(clamp(h, 0.06, 1.0)), solid);
        float a = max(flame * 0.72, solid);
        o = vec4(c + vec3(1.0, 0.38, 0.06) * pow(max(0.0, 1.0 - d), 1.6) * 0.45 * (1.0 - a), a) * s;
    } else if (kind == 13) {
        // black in the middle, thrown out in rays, thinner and thinner; for a while embers in its cracks
        float an = atan(p.y, p.x), seam = smoothstep(3.14159, 2.8, abs(an));
        float ray = mix(0.5, grain(vec2(an * 4.5 + seed, seed)) * 0.6 + grain(vec2(an * 11.0 - seed, 7.0)) * 0.4, seam);
        vec2 cell = floor(p * 26.0) / 26.0; // (in little squares, as the blocks under it)
        float n = cloud(cell * 4.0 + seed), e = length(cell) / (0.56 + 0.46 * ray) + (n - 0.5) * 0.55;
        float a = (1.0 - smoothstep(0.30, 1.0, e)) * smoothstep(1.0, 0.94, d);
        a = floor(a * 6.0 + 0.5) / 6.0 * 0.94;
        float crack = 1.0 - smoothstep(0.0, 0.07, abs(cloud(cell * 6.5 - seed) - 0.5));
        float hot = crack * smoothstep(0.75, 0.15, e) * (1.0 - smoothstep(0.0, 1.0, k)) * (0.75 + 0.25 * sin(t * 0.35 + n * 20.0));
        o = vec4((vec3(0.028, 0.024, 0.022) * a + fire(0.12 + 0.45 * hot) * hot) , a) * s;
    } else if (kind == 14) {
        // strands twisting round each other, running towards the head; thin at both ends, white along the heart
        float x = uv.x, w = smoothstep(0.0, 0.55, x) * (1.0 - 0.55 * smoothstep(0.7, 1.0, x)), run = x * 5.0 - t * 0.55;
        float y = p.y + (grain(vec2(run, seed * 31.0)) - 0.5) * 0.5;
        float body = 1.0 - abs(y) / (0.62 * w + 0.02) + (cloud(vec2(run * 1.4, p.y * 2.0 + seed * 17.0)) - 0.5) * 0.9;
        float strand = 1.0 - smoothstep(0.0, 0.22, abs(y - 0.42 * w * sin(run * 2.2 + seed * 6.3)));
        float h = body * 0.72 + strand * 0.35 * w;
        float a = smoothstep(0.03, 0.22, h) * smoothstep(0.0, 0.12, x) * s;
        o = vec4(fire(clamp(h, 0.0, 1.0)) * a, a * 0.6);
    } else if (kind == 15) {
        // soft, many over each other: white-yellow where they are thick, only light at the edge, torn into tongues as it goes
        float n = cloud(p * 1.9 + vec2(seed, seed - t * 0.09)), m = grain(p * 4.6 - vec2(seed, t * 0.16));
        float h = 1.12 - d * 1.30 + (n - 0.5) * (0.95 + 0.5 * k) + (m - 0.5) * 0.30 - 0.75 * smoothstep(0.60, 1.0, k);
        float a = smoothstep(0.0, 0.42, h) * smoothstep(1.0, 0.86, d) * smoothstep(0.0, 0.03, k) * s;
        float hot = h + 0.02 + 0.42 * (1.0 - k);
        vec3 c = mix(vec3(1.0, 0.34, 0.04), vec3(1.0, 0.62, 0.12), smoothstep(0.05, 0.40, hot));
        c = mix(c, vec3(1.0, 0.86, 0.38), smoothstep(0.35, 0.75, hot));
        c = mix(c, vec3(1.0, 0.97, 0.80), smoothstep(0.92, 1.30, hot));
        o = vec4(c * a * 0.60, a * mix(0.22, 0.60, smoothstep(0.05, 0.60, h)));
    } else if (kind == 16) {
        float n = cloud(p * 1.7 + seed + t * 0.02), a = smoothstep(1.0, 0.1, d + (n - 0.5) * 0.7) * smoothstep(0.0, 0.15, k) * (1.0 - smoothstep(0.35, 1.0, k)) * s;
        o = vec4(vec3(0.95, 0.24, 0.20) * a * 0.42, a * 0.14);
    } else if (kind == 17) {
        float x = uv.x, w = (0.25 + 0.75 * x), h = 1.0 - abs(p.y) / w, a = smoothstep(0.0, 0.40, h) * smoothstep(0.0, 0.30, x) * smoothstep(1.0, 0.94, x) * s;
        o = vec4(mix(vec3(1.0, 0.56, 0.08), vec3(1.0, 0.97, 0.78), smoothstep(0.25, 0.65, h)) * a, a * 0.55);
    } else if (kind == 18) {
        float n = cloud(p * 1.8 + vec2(seed, seed - t * 0.05)), m = cloud(p * 4.2 - vec2(seed, t * 0.09));
        float h = 1.08 - d * 1.22 + (n - 0.5) * 1.05 + (m - 0.5) * 0.45 - 1.2 * smoothstep(0.62, 1.0, k) * (0.6 + 0.8 * m);
        float a = smoothstep(0.02, 0.30, h) * smoothstep(1.0, 0.88, d) * s;
        float hot = 1.30 - 1.75 * k + 0.45 * h + (m - 0.5) * 0.5;
        vec3 c = mix(vec3(0.075, 0.062, 0.058), vec3(0.62, 0.09, 0.02), smoothstep(0.06, 0.30, hot));
        c = mix(c, vec3(1.00, 0.38, 0.05), smoothstep(0.28, 0.56, hot));
        c = mix(c, vec3(1.00, 0.72, 0.18), smoothstep(0.62, 0.92, hot));
        c = mix(c, vec3(1.00, 0.95, 0.72), smoothstep(1.10, 1.45, hot));
        o = vec4(c * a * 0.86, a * mix(0.80, 0.66, smoothstep(0.2, 0.7, hot)));
    } else if (kind == 19) {
        float an = atan(p.y, p.x), seam = smoothstep(3.14159, 2.7, abs(an));
        float n = mix(0.5, grain(vec2(an * 2.4 + seed, seed)), seam), f = mix(0.5, grain(vec2(an * 15.0 + seed, d * 3.0 - t * 0.05)), seam), thin = 1.0 - smoothstep(0.25, 1.0, k);
        float outer = 0.90 - 0.05 * n, w = (0.05 + 0.13 * n) * (0.35 + 0.65 * thin);
        float h = smoothstep(outer + 0.03, outer, d) * smoothstep(outer - w - 0.26 * f, outer - w * 0.4, d);
        float strand = 1.0 - smoothstep(0.0, 0.016 + 0.02 * thin, abs(d - (outer - w - 0.07 - 0.06 * n)));
        h = max(h, strand * 0.75);
        float a = h * (1.0 - smoothstep(0.55, 1.0, k)) * s, hot = h * (1.15 - 1.1 * k);
        vec3 c = mix(vec3(0.70, 0.08, 0.03), vec3(1.00, 0.42, 0.08), smoothstep(0.15, 0.45, hot));
        c = mix(c, vec3(1.00, 0.95, 0.84), smoothstep(0.50, 0.85, hot));
        o = vec4(c * a, a * 0.55);
    } else if (kind == 20) {
        float an = atan(p.y, p.x), seam = smoothstep(3.14159, 2.8, abs(an));
        float rim = smoothstep(0.80, 0.965, d) * smoothstep(1.0, 0.975, d), lines = smoothstep(0.70, 0.95, mix(0.0, grain(vec2(an * 22.0 + seed, d * 1.5 - t * 0.2)), seam)) * smoothstep(0.25, 0.8, d) * smoothstep(1.0, 0.9, d);
        float a = (rim * 0.55 + lines * 0.30 + 0.05 * step(d, 0.98)) * (1.0 - k) * s;
        o = vec4(vec3(1.0, 0.96, 0.93) * a, a * 0.5);
    } else if (kind == 21) {
        float x = uv.x, beat = floor(t * 0.7) * 3.7 + seed;
        float y = p.y - ((grain(vec2(x * 7.0 + beat, beat)) - 0.5) * 1.3 + (grain(vec2(x * 21.0 - beat, 3.0)) - 0.5) * 0.5) * smoothstep(0.0, 0.15, x) * smoothstep(1.0, 0.85, x);
        float core = 1.0 - smoothstep(0.0, 0.07, abs(y)), halo = pow(max(0.0, 1.0 - abs(y) * 1.7), 3.0), a = smoothstep(0.0, 0.08, x) * smoothstep(1.0, 0.85, x) * (1.0 - smoothstep(0.6, 1.0, k)) * s;
        o = vec4(((second ? vec3(1.0, 0.98, 0.86) : vec3(0.92, 1.0, 1.0)) * core + (second ? vec3(1.0, 0.46, 0.05) : vec3(0.18, 0.62, 1.0)) * halo * 0.7) * a, core * a * 0.6);
    } else if (kind == 22) {
        float x = uv.x, y = abs(p.y), n = cloud(vec2(x * 3.0 - t * 0.35 + seed, p.y * 1.7 + seed)), w = (0.90 - 0.45 * x) * (1.0 - 0.75 * smoothstep(0.3, 1.0, k));
        float h = 1.0 - y / max(0.02, w) + (n - 0.5) * 0.35, a = smoothstep(0.0, 0.35, h) * smoothstep(1.0, 0.45, x) * (1.0 - smoothstep(0.45, 1.0, k)) * s;
        vec3 c = mix(vec3(0.95, 0.18, 0.05), vec3(1.00, 0.56, 0.12), smoothstep(0.10, 0.38, h));
        c = mix(c, vec3(1.00, 0.96, 0.86), smoothstep(0.42, 0.72, h));
        o = vec4(c * a, a * 0.60);
    } else if (kind == 23) {
        // a dozen of them from the middle out, crooked, forking, thinner and thinner; a dark edge on both sides
        float an = atan(p.y, p.x), q = 0.0, dark = 0.0;
        for (int i = 0; i < 12; i++) {
            float g = float(i), at = (g + 0.75 * hash(vec2(g, seed))) / 12.0 * 6.28318, len = 0.50 + 0.48 * hash(vec2(seed, g + 3.0));
            float bend = (grain(vec2(d * 7.0 + g * 5.0, seed)) - 0.5) * 0.55 + (grain(vec2(d * 21.0 - g, seed)) - 0.5) * 0.18, off = an - at - bend;
            off = abs(atan(sin(off), cos(off))) * d;
            float w = 0.028 * (1.0 - d / len);
            q = max(q, 1.0 - smoothstep(w * 0.35, w, off) - step(len, d));
            dark = max(dark, (1.0 - smoothstep(w, w * 2.6 + 0.004, off)) * step(d, len));
        }
        q = max(q, 0.0);
        float hot = (1.05 - 1.15 * k) * (0.80 + 0.20 * sin(t * 0.3 + d * 14.0 + seed));
        float a = max(q, dark * 0.75) * s * (1.0 - smoothstep(0.85, 1.0, k));
        o = vec4(fire(clamp(hot, 0.0, 1.0)) * q * smoothstep(0.02, 0.25, hot) * s * (1.0 - smoothstep(0.85, 1.0, k)), a);
    } else if (kind == 24) {
        float x = uv.x, beat = floor(t * 0.8) * 5.3 + seed, tied = smoothstep(0.0, 0.12, x) * smoothstep(1.0, 0.88, x);
        float way = (zig(x * 6.0, beat) * 1.05 + zig(x * 17.0, beat + 9.0) * 0.38) * tied;
        float core = 0.0, halo = 0.0, off = abs(p.y - way), thin = 0.055 + 0.05 * (1.0 - x);
        core = 1.0 - smoothstep(thin * 0.45, thin, off);
        halo = pow(max(0.0, 1.0 - off * 1.9), 3.0);
        for (int i = 0; i < 3; i++) {
            // the forks: out of the flash at a point of it, away to one side
            float g = float(i), at = 0.12 + 0.27 * g + 0.15 * hash(vec2(g, beat)), run = (x - at) / 0.32;
            if (run < 0.0 || run > 1.0) continue;
            float from = (zig(at * 6.0, beat) * 1.05 + zig(at * 17.0, beat + 9.0) * 0.38) * smoothstep(0.0, 0.12, at), side = hash(vec2(beat, g + 4.0)) > 0.5 ? 1.0 : -1.0;
            float o2 = abs(p.y - from - side * run * 0.62 - zig(x * 15.0, beat + g) * 0.30 * run), w = 0.045 * (1.0 - run);
            core = max(core, (1.0 - smoothstep(w * 0.4, w + 0.004, o2)) * 0.9);
            halo = max(halo, pow(max(0.0, 1.0 - o2 * 2.8), 3.0) * (1.0 - run) * 0.7);
        }
        float a = (1.0 - smoothstep(0.55, 1.0, k)) * s * smoothstep(1.0, 0.8, abs(p.y));
        o = vec4((vec3(1.0, 0.98, 1.0) * core + vec3(0.46, 0.34, 1.0) * halo * 0.85) * a, core * a * 0.7);
    } else if (second && kind == 31) {
        // a spike of plasma on the wall of the beam: light, not a thing: it grows out of the wall, bends back, ends in a white-hot point
        float x = uv.x, y = abs(p.y * 1.6 - 0.9 * (x * x - 0.35)) / max(0.75 * pow(1.0 - x, 1.15), 0.004);
        float body = smoothstep(1.0, 0.55, y), heart = smoothstep(0.55, 0.10, y), a = smoothstep(0.0, 0.22, x) * s;
        vec3 c = mix(vec3(1.0, 0.42, 0.04), vec3(1.0, 0.72, 0.20), body) * body + vec3(0.35, 0.55, 0.60) * heart * (0.45 + 0.55 * x);
        o = vec4(c * a, a * (0.45 * body + 0.35 * heart));
    } else if (second && kind == 28) {
        // a strand of light wound round the beam: white along its heart, amber, a clean edge
        float y = abs(p.y), h = exp(-y * y * 26.0), g = pow(max(0.0, 1.0 - y), 2.0), run = 0.75 + 0.25 * sin(uv.x * 1.3 - t * 2.4 + seed);
        vec3 c = mix(vec3(1.0, 0.45, 0.05), vec3(1.0, 0.98, 0.80), h);
        float a = max(h, g * 0.55) * s * run;
        o = vec4(c * a, h * s * run * 0.8);
    } else if (second && kind == 29) {
        // arcs of fire turning round the place it strikes, each ring its own way, flames thrown off them
        float an = atan(p.y, p.x), sum = 0.0, heat = 0.0;
        for (int i = 0; i < 4; i++) {
            float fi = float(i), way = mod(fi, 2.0) < 0.5 ? 1.0 : -1.0, r = 0.24 + 0.17 * fi, turn = an * way + t * (0.34 - 0.05 * fi) + fi * 2.1 + seed;
            float arc = 0.5 + 0.5 * sin(turn * (2.0 + mod(fi, 3.0)));
            float lick = (cloud(vec2(cos(turn), sin(turn)) * (4.0 + 2.0 * fi) + seed - t * 0.05) - 0.4) * 0.16;
            float e = (d - r - lick * arc) / (0.018 + 0.055 * arc);
            float g = exp(-e * e) * smoothstep(0.12, 0.6, arc);
            sum += g;
            heat += g * (1.05 - 0.2 * fi);
        }
        float a = min(1.0, sum) * s * smoothstep(1.0, 0.92, d);
        vec3 c = mix(vec3(0.90, 0.17, 0.03), vec3(1.0, 0.52, 0.06), smoothstep(0.15, 0.45, heat));
        c = mix(c, vec3(1.0, 0.86, 0.25), smoothstep(0.50, 0.75, heat));
        c = mix(c, vec3(1.0, 0.99, 0.82), smoothstep(0.85, 1.05, heat));
        o = vec4(c * a, a * 0.75);
    } else if (second && kind == 30) {
        // fire running out over the wall: a ball at first, then hollow, from yellow to dark red
        float an = atan(p.y, p.x), far = 1.0 - pow(1.0 - k, 2.6), rim = 0.20 + 0.66 * far, hollow = rim * smoothstep(0.10, 0.75, k) * 0.86;
        vec2 q = p * 3.4 / (0.5 + 0.7 * far);
        float n = cloud(q + vec2(seed, -t * 0.045)), m = cloud(q * 2.6 - vec2(t * 0.03, seed)), e = (n - 0.5) * 0.62 + (m - 0.5) * 0.30;
        float outer = (rim - d) / (0.10 + 0.20 * far) + e * 1.9, inner = (d - hollow) / 0.16 + e * 1.8 + (1.0 - smoothstep(0.08, 0.25, k)) * 4.0;
        float h = min(outer, inner), a = smoothstep(0.0, 0.30, h) * s * (1.0 - smoothstep(0.62, 1.0, k + (m - 0.5) * 0.3)) * smoothstep(1.0, 0.93, d);
        float hot = 1.25 - 1.15 * k + 0.55 * e + 0.16 * min(h, 1.5);
        vec3 c = mix(vec3(0.42, 0.035, 0.012), vec3(0.86, 0.14, 0.025), smoothstep(0.10, 0.32, hot));
        c = mix(c, vec3(1.0, 0.44, 0.04), smoothstep(0.36, 0.52, hot));
        c = mix(c, vec3(1.0, 0.78, 0.12), smoothstep(0.62, 0.78, hot));
        c = mix(c, vec3(1.0, 0.98, 0.70), smoothstep(0.98, 1.18, hot));
        o = vec4(c * a, a * 0.93);
    } else if (kind == 29 && k > 0.85) {
        // the ground the beam has gone over: soot in little squares, torn at its sides, embers in its cracks (seed = how hot they still are)
        vec2 q = floor(uv * 13.0) / 13.0;
        float n = cloud(q * 0.9), m = cloud(q * 3.1 + 7.0), a = smoothstep(0.10, 0.75, s * 1.25 + (n - 0.5) * 0.75 + (m - 0.5) * 0.35 - 0.12) * step(0.004, s);
        a = floor(a * 6.0 + 0.5) / 6.0 * 0.92;
        float crack = 1.0 - smoothstep(0.0, 0.045, abs(cloud(q * 1.7 + 3.0) - 0.5)), hot = crack * smoothstep(0.35, 0.9, a) * vertexColor.r * vertexColor.r * (0.45 + 0.55 * m) * (0.75 + 0.25 * sin(t * 0.35 + n * 20.0));
        o = vec4(vec3(0.028, 0.024, 0.022) * a + mix(vec3(0.55, 0.08, 0.02), vec3(1.0, 0.45, 0.08), hot) * hot, a);
    } else if (kind == 29 && k > 0.5) {
        float n = cloud(p * 2.2 + seed), an = atan(p.y, p.x), ray = mix(0.5, grain(vec2(an * 5.0 + seed, floor(t * 0.6))), smoothstep(3.14159, 2.7, abs(an)));
        float a = smoothstep(1.0, 0.15, d + (n - 0.5) * 0.35 + (ray - 0.5) * 0.16) * s;
        o = vec4(mix(vec3(1.0, 0.66, 0.26), vec3(1.0, 0.95, 0.74), smoothstep(0.15, 0.7, a)) * a, a * 0.90);
    } else if (kind == 29) {
        vec2 q = abs(p);
        float ray = max(exp(-q.y * 26.0 / (1.05 - q.x)) * pow(max(0.0, 1.0 - q.x), 1.4), exp(-q.x * 26.0 / (1.05 - q.y)) * pow(max(0.0, 1.0 - q.y), 1.4));
        float core = pow(max(0.0, 1.0 - d * 2.3), 2.0), halo = pow(max(0.0, 1.0 - d), 3.0), a = min(1.0, ray + core * 1.5) * s;
        o = vec4(mix(vec3(1.0, 0.68, 0.16), vec3(1.0, 0.98, 0.84), smoothstep(0.35, 0.8, ray + core)) * a + vec3(1.0, 0.52, 0.10) * halo * 0.45 * s, a * 0.55);
    } else if (kind == 30) {
        // (k small = still closing: sharp; as a thing left to itself it thins out)
        float r = 0.88, e = abs(d - r), a = (1.0 - smoothstep(0.0, 0.028, e)) + 0.55 * pow(max(0.0, 1.0 - e * 8.0), 2.0);
        a *= (0.80 + 0.20 * sin(atan(p.y, p.x) * 3.0 + seed)) * (1.0 - smoothstep(0.45, 1.0, k)) * s * smoothstep(1.0, 0.97, d);
        o = vec4(mix(vec3(1.0, 0.46, 0.09), vec3(1.0, 0.93, 0.66), smoothstep(0.35, 1.0, a)) * a, a * 0.75);
    } else if (kind == 31) {
        // flat tones: yellow at the root, orange, red at the point; bent to one side, split at its end
        float x = uv.x, bend = (hash(vec2(seed, 3.0)) - 0.5) * 1.5, y = p.y - bend * x * x;
        float wide = (0.16 + 0.62 * smoothstep(0.0, 0.35, x)) * (1.0 - smoothstep(0.30, 1.0, x)) + 0.01;
        float n = cloud(vec2(x * 3.0 - t * 0.35 + seed, y * 3.0 + seed)), f = grain(vec2(x * 1.6 - t * 0.2 + seed, y * 13.0));
        float h = 1.0 - abs(y) / wide + (n - 0.5) * 0.9 * x + (f - 0.5) * 0.9 * smoothstep(0.1, 0.8, x) - 1.3 * smoothstep(0.40, 1.0, k);
        float hot = 1.12 - 0.95 * x + 0.28 * min(1.0, h) - 0.75 * k;
        vec3 c = mix(vec3(0.82, 0.10, 0.03), vec3(0.98, 0.30, 0.05), smoothstep(0.08, 0.25, hot));
        c = mix(c, vec3(1.0, 0.60, 0.08), smoothstep(0.35, 0.52, hot));
        c = mix(c, vec3(1.0, 0.88, 0.22), smoothstep(0.62, 0.80, hot));
        c = mix(c, vec3(1.0, 0.99, 0.80), smoothstep(0.95, 1.15, hot));
        float a = smoothstep(0.0, mix(0.20, 0.55, x), h) * smoothstep(1.0, 0.85, abs(p.y)) * s * smoothstep(1.0, 0.45, k);
        o = vec4(c * a, a * 0.92);
    } else if (kind == 27) {
        vec2 q = p + (vec2(cloud(p * 1.3 + seed + t * 0.006), cloud(p * 1.3 - seed - t * 0.005)) - 0.5) * 0.8;
        float n = cloud(q * 1.8 + vec2(seed, seed + t * 0.010)), h = 1.0 - length(q) * 1.10 + (n - 0.5) * 0.8;
        float a = smoothstep(0.0, 0.65, h) * s * smoothstep(0.0, 0.10, k) * smoothstep(1.0, 0.60, k) * smoothstep(1.0, 0.80, d);
        vec3 c = mix(vec3(0.085, 0.040, 0.036), vec3(0.40, 0.115, 0.070), smoothstep(0.30, 0.72, n));
        o = vec4(c * a, a);
    } else if (kind == 26) {
        vec2 q = p + (vec2(cloud(p * 1.4 + seed), cloud(p * 1.4 - seed)) - 0.5) * 0.7;
        float n = cloud(q * 2.0 + vec2(seed, seed - t * 0.02)), h = 1.0 - length(q) * 1.20 + (n - 0.5) * 0.8 - 0.8 * smoothstep(0.55, 1.0, k);
        float a = smoothstep(0.02, 0.45, h) * s * smoothstep(0.0, 0.15, k) * smoothstep(1.0, 0.85, d), tone = mix(0.045, 0.17, smoothstep(0.35, 0.75, n));
        o = vec4((vec3(tone, tone * 0.93, tone * 0.92) + vec3(0.20, 0.036, 0.010) * smoothstep(0.42, 0.70, n) * smoothstep(0.7, 0.1, k)) * a, a);
    } else if (kind == 25) {
        // (in little squares, as the blocks under it)
        vec2 cell = floor(p * 74.0) / 74.0;
        float e = length(cell) + (cloud(cell * 3.0 + seed) - 0.5) * 0.45, n = cloud(cell * 5.0 - seed + vec2(t * 0.004, 0.0));
        float gap = seams(cell * 5.5 + seed + (n - 0.5) * 0.5), here = k * (1.25 - 0.75 * e) + (n - 0.5) * 0.45 * k;
        float w = 0.05 + 0.62 * max(0.0, here), melt = 1.0 - smoothstep(w * 0.35, w, gap);
        float hot = melt * (0.40 + 0.62 * here + 0.10 * sin(t * 0.16 + n * 22.0) + 0.22 * (1.0 - smoothstep(0.0, w * 0.6, gap))) * smoothstep(0.02, 0.14, k);
        hot = floor(hot * 9.0 + 0.5) / 9.0;
        float a = (1.0 - smoothstep(0.62, 0.98, e)) * smoothstep(1.0, 0.94, d) * s;
        float lit = smoothstep(0.08, 0.22, hot);
        o = vec4(mix(vec3(0.030, 0.022, 0.020) * (0.6 + n), fire(clamp(hot, 0.0, 1.0) * 0.66), lit) * a, a * 0.98);
    } else if (kind == 9) {
        float x = uv.x, y = abs(p.y), n = cloud(vec2(x * 5.0 + seed + t * 0.3, p.y * 1.5 + seed));
        float h = (1.0 - y / (0.10 + 0.70 * x)) * (0.45 + 0.55 * x) + (n - 0.5) * 0.55;
        float a = smoothstep(0.05, 0.22, h) * smoothstep(0.0, 0.65, x) * smoothstep(1.0, 0.82, x) * s;
        o = vec4(mix(vec3(0.86, 0.90, 0.96), vec3(1.0), smoothstep(0.2, 0.6, h)) * a, a * 0.75);
    } else {
        float x = uv.x, y = abs(p.y), n = cloud(vec2(x * 4.0 + seed + t * 0.25, p.y * 2.2 + seed)), lines = grain(vec2(x * 2.0 + seed, p.y * 9.0 + seed));
        float h = (1.0 - y / (0.08 + 0.62 * x)) * (0.35 + 0.65 * x) + (n - 0.5) * 0.7 + (lines - 0.5) * 0.45 * (1.2 - x);
        float a = smoothstep(0.03, 0.15, h) * smoothstep(0.0, 0.35, x) * smoothstep(1.0, 0.80, x + 0.12 * (n - 0.5)) * smoothstep(1.0, 0.75, y) * s;
        o = vec4(fire(h * 0.95) * a, a * 0.65);
    }
    if (o.r + o.g + o.b + o.a < 0.004) discard;
    fragColor = o;
}
