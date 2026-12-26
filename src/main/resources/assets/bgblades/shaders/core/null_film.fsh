#version 150

// 0.146: behind the two in the fourth part of Null's domain (client/fx/NullVoidFx), after the user's second video. The whole screen: texCoord0 = -1..1 (y up) with
// x already as wide as the screen; Ult.x = the video's frame (30 a second). Places in the video: at(across 0..1, down 0..1). Premultiplied: before the ink covers all, the world is seen.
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
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        s += a * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 7.3;
        a *= 0.5;
    }
    return s;
}

// drops: how deep inside the nearest of many round blots (sizes differ), one scale
float drops(vec2 p) {
    vec2 i = floor(p);
    float best = -1.0;
    for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) {
        vec2 c = i + vec2(x, y), o = vec2(hash(c), hash(c + 17.0));
        best = max(best, 0.10 + 0.52 * hash(c + 31.0) - length(p - c - o));
    }
    return best;
}

vec2 at(float x, float y) {
    return vec2((x - 0.5) * 3.5556, 1.0 - 2.0 * y);
}

float lobe(float a, float to, float wide) {
    float d = abs(mod(a - to + 3.14159, 6.28318) - 3.14159) / wide;
    return exp(-d * d);
}

// the bands of light that run out of the point v (or, when it is far away, side by side), drawn as with a dry brush: crowded where the video has them
// crowded (part 0: down and to the right of him; 1: to the left; 2: straight down), few and thin elsewhere
vec3 rays(vec2 p, vec2 v, float f, float thick, int part) {
    vec2 d = p - v;
    float far = max(1.0, length(v)), side = v.x > 0.0 ? -1.0 : 1.0, r = length(d), a = atan(d.y, d.x);
    float s = atan(d.y, d.x * side) * far, q = r - (far > 3.0 ? far : 0.0);
    float full = part == 0 ? 0.22 + 0.85 * lobe(a, -1.25, 0.65) + 0.60 * lobe(a, -0.35, 0.30) + 0.45 * lobe(a, 0.35, 0.25) + 0.35 * lobe(a, 2.2, 0.5)
            : part == 1 ? 0.20 + 0.95 * lobe(a, 3.1416, 0.75) + 0.25 * lobe(a, -1.2, 0.5) : 0.20 + 1.0 * lobe(a, -1.45, 0.42) + 0.40 * lobe(a, -0.55, 0.35) + 0.30 * lobe(a, 0.35, 0.4);
    if (far > 3.0) full = 0.9;
    full = min(full, 1.0);
    vec3 sum = vec3(0.0);
    for (int k = 0; k < 4; k++) {
        float n = k == 0 ? 8.0 : k == 1 ? 15.0 : k == 2 ? 26.0 : 41.0, fk = float(k);
        float c = s * n + fk * 3.7, id = floor(c), h = hash(vec2(id, fk + 1.0)), h2 = hash(vec2(id, fk + 9.0)), h3 = hash(vec2(id, fk + 21.0)), x = abs(c - id - 0.5);
        float on = step(h, (0.24 + 0.46 * full * (0.55 + 0.45 * thick)) * (0.4 + 0.6 * full));
        // two edges that waver by themselves
        float rough = noise(vec2(q * 13.0 - f * 1.1, id * 5.0 + sign(c - id - 0.5) * 2.0)), w = (0.07 + 0.25 * h2 * h2) * (0.75 + 0.55 * thick) * (0.55 + 0.9 * rough);
        w = min(w, (0.0035 + 0.013 * h2 * h2 + 0.005 * h2 * thick) * (0.5 + rough) * n * far / max(r, 0.05)); // (no wider on the screen than a brush)
        float line = clamp((w - x) / max(fwidth(s) * n * 1.3, 0.03) + 0.5, 0.0, 1.0);
        line *= 0.70 + 0.30 * noise(vec2(q * 5.0 - f * 0.5, c * 9.0));
        float run = fract(q * (0.14 + 0.24 * h3) - f * (0.022 + 0.03 * h2) + h * 7.0), len = 0.45 + 0.50 * hash(vec2(id, fk + 33.0));
        float seg = smoothstep(0.0, 0.03, run) * smoothstep(len, len - 0.05, run);
        vec3 col = h3 < 0.24 ? vec3(0.74, 0.07, 0.30) : h3 < 0.52 ? vec3(0.40, 0.13, 0.78) : h3 < 0.80 ? vec3(0.74, 0.19, 0.58) : vec3(1.0, 0.68, 0.94);
        float glow = exp(-x * 3.0) * (0.10 + 0.14 * thick) * min(1.0, 1.4 * far / max(r, 0.05));
        sum += col * on * seg * (0.45 + 0.55 * full) * (line * (k < 2 ? 1.0 : 0.85) + glow);
    }
    return sum * mix(1.0, 0.66, thick) * smoothstep(0.05, 0.75, far > 3.0 ? 1.0 : r);
}

// torn lights adrift in the dark: slivers and sparks crowded round their middle (c), long along 'dir', in a rosy mist
vec3 patch_(vec2 p, vec2 c, vec2 size, vec2 dir, float seed) {
    vec2 e = p - c, q = vec2(dot(e, dir), dot(e, vec2(-dir.y, dir.x)));
    vec2 z = q / size;
    float far = dot(z, z);
    if (far > 9.0) return vec3(0.0);
    float body = fbm(q * vec2(9.0, 19.0) + seed), bits = noise(q * vec2(30.0, 62.0) + seed * 3.0);
    float k = smoothstep(0.0, 0.05, body + 0.42 * (bits - 0.5) - 0.40 - 0.13 * far);
    k = max(k, smoothstep(0.74, 0.80, bits) * smoothstep(0.36, 0.50, body) * smoothstep(5.0, 2.0, far));
    float mist = exp(-far * 0.45) * fbm(q * 6.0 + seed + 5.0);
    return vec3(1.0, 0.94, 1.0) * k + vec3(0.56, 0.30, 0.58) * mist * 1.1;
}

vec3 hole(vec2 p, float f) {
    vec2 c = at(0.28, 0.485), d = p - c;
    float r = length(d), an = atan(d.y, d.x), R = 0.385, up = sin(an), left = -cos(an);
    vec3 col = vec3(0.001, 0.003, 0.014);
    // inside the ring: navy dark, violet and pale mist under the ring itself, grey wisps that are torn towards the hole
    float w = an + 0.55 / (r + 0.15) + f * 0.003;
    vec2 q = vec2(cos(w), sin(w)), o = d / max(r, 0.001);
    float n = fbm(q * 2.3 + r * 2.2 + 3.0), fine = fbm(q * 9.0 + r * 2.5), hair = noise(q * 34.0 + r * 6.0), in_ = smoothstep(0.75, 0.68, r);
    col += in_ * vec3(0.22, 0.21, 0.46) * smoothstep(0.35, 0.80, n) * (0.6 + 0.8 * max(0.0, left));
    float near = r - R + 0.16 * (fine - 0.5) + 0.05 * (hair - 0.5);
    col += in_ * (smoothstep(0.17, 0.02, near) * (0.40 + 0.5 * fine) + 0.35 * smoothstep(0.26, 0.08, near) * smoothstep(0.45, 0.65, fine)) * vec3(0.62, 0.61, 0.64) * (0.65 + 0.35 * hair);
    col += in_ * mix(vec3(0.44, 0.44, 0.72), vec3(0.80, 0.80, 0.84), smoothstep(0.62, 0.72, r)) * smoothstep(0.50, 0.73, r + 0.12 * (n - 0.5)) * smoothstep(0.28, 0.75, n) * 0.85;
    // the ring: a fine bright edge; outside it bands of cream, orange, sea green, that thin out, widest above
    float ring = 0.715 + 0.010 * sin(an * 2.0 + 0.6), x = r - ring, bright = 0.60 + 0.40 * noise(o * 3.0 + 2.0);
    col += vec3(1.0, 0.97, 0.90) * exp(-pow(x / 0.020, 2.0)) * bright * 1.25;
    float wide = 0.185 + 0.06 * up + 0.03 * left, k = x / wide;
    if (k > 0.0) {
        float bands = 0.50 + 0.60 * noise(vec2(x * 75.0, 3.0) + o * 1.5) * (0.6 + 0.8 * noise(vec2(x * 32.0 + 7.0, 1.0) + o * 2.5));
        vec3 hue = mix(vec3(0.98, 0.90, 0.72), vec3(0.88, 0.66, 0.44), smoothstep(0.0, 0.30, k));
        hue = mix(hue, vec3(0.50, 0.70, 0.62), smoothstep(0.28, 0.60, k));
        hue = mix(hue, vec3(0.20, 0.42, 0.56), smoothstep(0.55, 1.05, k));
        col += hue * bands * (exp(-k * 1.5) + 0.12) * (0.80 + 0.35 * up) * (1.0 + 1.6 * smoothstep(204.0, 184.0, f)) * smoothstep(1.5, 0.8, k + 0.2 * noise(o * 4.0));
    }
    // to the right a pale cloud that hangs from the ring, and stars and mist along a band that goes away level
    float away = smoothstep(0.78, 1.00, r), smoke = fbm(p * vec2(2.6, 3.0) + 11.0), fibre = fbm(vec2(p.x * 5.0 + p.y * 7.0, p.y * 3.0 - p.x * 2.0) * 1.7);
    vec2 g = (p - at(0.655, 0.32)) / vec2(0.42, 0.42), g2 = (p - at(0.625, 0.47)) / vec2(0.40, 0.26);
    float body = max(1.0 - dot(g, g), 0.85 - dot(g2, g2));
    col += away * vec3(0.52, 0.57, 0.70) * smoothstep(0.05, 0.95, body * 0.75 + (smoke - 0.5) * 3.2) * (0.10 + 1.15 * fibre * fibre * 1.6);
    vec2 b = (p - at(0.80, 0.52)) / vec2(0.85, 0.17);
    float lit = fbm(p * vec2(6.0, 8.0) + 5.0), grain = noise(p * vec2(46.0, 60.0)), dim = mix(1.0, 0.55, smoothstep(0.0, 1.5, p.x));
    col += away * vec3(0.24, 0.40, 0.52) * smoothstep(0.42, 0.95, lit + 0.34 - 0.42 * dot(b, b)) * (0.35 + 0.65 * grain) * dim;
    col += away * vec3(0.70, 0.92, 0.98) * smoothstep(0.60, 0.80, lit + 0.16 * grain - 0.14 * dot(b, b)) * smoothstep(0.35, 0.7, grain) * dim;
    col += away * vec3(0.05, 0.10, 0.17) * fbm(p * 2.0 + 2.0) * exp(-abs(p.y + 0.15) * 2.2) * 1.3;
    return col * smoothstep(R - 0.006, R + 0.014, r);
}

void main() {
    float f = Ult.x;
    vec2 p = texCoord0;
    vec3 col;
    float a = 1.0;
    if (f < 137.0) {
        // where the bands come from: his head, then away to the left; from the right after the cut across
        float u = smoothstep(30.0, 41.0, f), w = smoothstep(41.0, 57.0, f);
        vec2 v = mix(mix(at(0.50, 0.41), at(0.265, 0.47), u), at(0.0, 0.52), w);
        float thick = smoothstep(44.0, 66.0, f) * (1.0 - 0.6 * smoothstep(90.0, 112.0, f));
        if (f > 57.0) v.x = -1.78 - pow(max(0.0, f - 57.0) / 5.0, 3.0);
        if (f > 73.0) {
            float b = clamp((f - 73.0) / 21.0, 0.0, 1.0);
            v = at(0.885, 0.42);
            v.x += 60.0 * (1.0 - b) * (1.0 - b);
        }
        float cloud = fbm(p * 1.9 + vec2(-f * 0.02, 2.0)), dense = smoothstep(66.0, 74.0, f) * (1.0 - smoothstep(96.0, 122.0, f));
        col = vec3(0.012, 0.004, 0.024) + vec3(0.24, 0.17, 0.29) * smoothstep(0.48, 0.90, cloud);
        col += rays(p, v, f, thick, f < 73.0 ? 0 : 1);
        // (as they thicken a magenta haze fills the dark between them)
        col += vec3(0.34, 0.06, 0.32) * smoothstep(0.1, 1.3, length(p - v)) * smoothstep(0.40, 0.80, fbm(vec2(p.x * 0.8 - f * 0.03, p.y * 4.2))) * dense;
        // the torn lights go by: up and out to the right as it turns from him, new ones once it has arrived
        float go = smoothstep(38.0, 58.0, f), here = smoothstep(24.0, 27.0, f);
        const vec2 slant = vec2(0.80, 0.60), high = vec2(0.10, 0.995), flat_ = vec2(0.97, 0.24);
        if (f < 73.0) {
            col += here * (patch_(p, at(mix(0.45, 1.02, go), mix(0.235, 0.02, go)), vec2(0.23, 0.085), slant, 1.0) + patch_(p, at(mix(0.21, 0.30, smoothstep(36.0, 60.0, f)), 0.60), vec2(0.26, 0.07), high, 4.0)
                + patch_(p, at(mix(0.66, 0.99, go), 0.37), vec2(0.15, 0.06), high, 6.0) + patch_(p, at(mix(0.77, 0.62, go), 0.78), vec2(0.13, 0.05), flat_, 8.0));
        } else {
            float slide = (f - 73.0) * 0.0035;
            col += patch_(p, at(0.44 - slide, 0.24), vec2(0.19, 0.075), slant, 3.0) + patch_(p, at(0.62 - slide * 1.4, 0.43 + slide * 0.2), vec2(0.17 + 0.14 * smoothstep(95.0, 128.0, f), 0.07 + 0.04 * smoothstep(95.0, 128.0, f)), high, 5.0)
                + patch_(p, at(0.16 - slide * 0.3, 0.62), vec2(0.18, 0.05), high, 4.0) * (1.0 - smoothstep(84.0, 92.0, f)) + patch_(p, at(0.56, 0.85), vec2(0.15, 0.05), flat_, 9.0);
        }
        // the white the other one stands in, as long as it lasts
        // (a new drawing of it every few frames, as in the video: all the right side, low, high again, round him, a spot over his shoulder)
        float g = smoothstep(73.0, 75.5, f) * (1.0 - smoothstep(93.0, 97.5, f)), n = floor((f - 73.0) / 3.0);
        if (g > 0.0) {
            vec2 c = f < 79.0 ? vec2(0.99, 0.45) : f < 81.5 ? vec2(0.95, 0.68) : f < 84.5 ? vec2(0.98, 0.50) : vec2(mix(0.96, 0.87, smoothstep(84.5, 91.0, f)), 0.43);
            vec2 size = f < 79.0 ? vec2(1.75, 1.75) : f < 81.5 ? vec2(0.80, 0.70) : f < 84.5 ? vec2(0.85, 1.30) : vec2(0.64, 1.02);
            vec2 e = (p - at(c.x, c.y)) / size / max(0.05, g);
            float torn = 0.60 - length(e) + 0.95 * (fbm(p * 3.0 + 3.0 + n * 5.3) - 0.5) + 0.16 * (noise(p * 20.0 + n) - 0.5);
            col = mix(col, vec3(0.60, 0.20, 0.72), 0.7 * smoothstep(-0.10, 0.0, torn));
            col = mix(col, vec3(1.0, 0.985, 1.0), smoothstep(0.0, 0.05, torn));
        }
        float dot_ = smoothstep(95.0, 97.0, f) * (1.0 - smoothstep(104.0, 108.0, f)) * mix(1.5, 1.0, smoothstep(98.0, 104.0, f));
        col = mix(col, vec3(1.0), dot_ * smoothstep(0.02, 0.05, 0.10 * dot_ - length((p - at(0.865, mix(0.34, 0.44, smoothstep(98.0, 104.0, f)))) * vec2(1.0, 1.3)) + 0.12 * (fbm(p * 9.0) - 0.5)));
        // the ink: a torn blot that opens behind his head till it is everywhere
        if (f < 46.0) {
            float grow = f < 26.0 ? 0.72 * smoothstep(21.5, 26.0, f) : 0.72 + 3.4 * pow((f - 26.0) / 18.0, 1.6);
            vec2 d = p - v;
            float an = atan(d.y, d.x), torn = 1.1 * (fbm(vec2(an * 4.2, 1.0)) - 0.5) + 0.7 * (noise(vec2(an * 12.0, 4.0)) - 0.5) * noise(vec2(an * 5.0, 8.0)) + 0.40 * (fbm(d * 6.0 + 9.0) - 0.5);
            float edge = grow * (1.0 + torn) - length(d * vec2(0.80, 1.05));
            a = f < 21.5 ? 0.0 : smoothstep(0.0, 0.035, edge);
            float bits = drops(vec2(an * 6.0, log(max(0.01, length(d))) * 5.0)) * step(-0.30 * grow, edge) * step(0.3, grow) * (0.6 + 0.8 * noise(d * 5.0));
            a = max(a, smoothstep(0.05, 0.10, bits - 0.16));
        }
    } else if (f < 181.0) {
        vec2 v = at(mix(0.115, 0.20, smoothstep(140.0, 172.0, f)), 0.35);
        float cloud = fbm(p * 1.6 + 5.0);
        col = vec3(0.010, 0.004, 0.020) + vec3(0.22, 0.13, 0.26) * smoothstep(0.50, 0.90, cloud) + rays(p, v, f, 0.25, 2);
        col += patch_(p, at(0.475 + 0.02 * smoothstep(137.0, 176.0, f), 0.33), vec2(0.34, 0.10), vec2(0.10, 0.995), 2.0) * 1.1 + patch_(p, at(0.36, 0.17), vec2(0.13, 0.06), vec2(0.3, 0.954), 6.0)
            + patch_(p, at(0.47, 0.12), vec2(0.14, 0.07), vec2(0.97, 0.24), 3.0) + patch_(p, at(0.89, 0.84), vec2(0.20, 0.055), vec2(0.97, -0.24), 7.0) + patch_(p, at(0.10, 0.03), vec2(0.25, 0.10), vec2(1.0, 0.0), 9.0) * 0.7;
        // white light that breaks out of the middle
        float fl = smoothstep(175.8, 178.6, f);
        if (fl > 0.0) {
            vec2 d = p - at(0.50, 0.48);
            float an = atan(d.y, d.x), r = length(d);
            float st = max(0.8 * smoothstep(0.60, 0.88, noise(vec2(an * 34.0, r * 0.8 - f * 0.4))), smoothstep(0.60, 0.85, noise(vec2(an * 61.0, r * 1.2 + 9.0)))) * smoothstep(0.30, 1.1, r + 0.5 * (noise(vec2(an * 9.0, 1.0)) - 0.5)) * (1.0 - smoothstep(178.0, 180.0, f));
            vec3 white = mix(vec3(1.0), vec3(0.62, 0.62, 0.66), smoothstep(0.45, 0.75, fbm(p * 2.2 + 3.0)) * smoothstep(0.7, 1.7, r) * (1.0 - smoothstep(178.4, 180.0, f)));
            white = mix(white, vec3(0.86, 0.42, 0.86), st);
            col = mix(col, white, clamp(fl * 1.4 - 0.25 * r * (1.0 - fl), 0.0, 1.0));
        }
        if (f >= 180.0) col = vec3(1.0);
    } else {
        col = hole(p, f);
        // (far too bright at first: all but the hole burnt out, then the dark comes back)
        float left = 1.0 - smoothstep(181.0, 191.0, f), hot = left * left;
        float disc = smoothstep(0.379, 0.397, length(p - at(0.28, 0.485)));
        col = mix(col, vec3(1.0) - exp(-(mix(col, vec3(dot(col, vec3(0.33))), 0.4) * 9.0 + vec3(0.52, 0.56, 0.56) + 1.3 * exp(-max(0.0, length(p - at(0.30, 0.45)) - 0.75) * 2.6)) * mix(0.75, 1.5, hot)), left * disc);
        col = mix(col, vec3(0.40, 0.42, 0.43), left * (1.0 - disc) * 0.9);
        col = mix(col, vec3(1.0), smoothstep(182.4, 180.8, f));
        // the white blots that eat it: a slanting band from the left, the corner, one under his legs, a few at the bottom right
        vec2 q = vec2(p.x / 3.5556 + 0.5, 0.5 - p.y * 0.5);
        float mid = 0.665 - 0.44 * q.x, wide = 0.078 + 0.13 * smoothstep(0.45, 1.0, q.x);
        float come = clamp((f - 230.0) / 11.0, 0.0, 1.0) * 1.35;
        float d1 = drops(p * 5.0 + 3.0), d2 = drops(p * 11.0 + 8.0), d3 = drops(p * 26.0);
        float rough = 0.11 * d1 + 0.06 * d2 + 0.02 * d3;
        float m = min(wide - abs(q.y - mid), (come - q.x) * 0.5) - 0.02;
        m = max(m, 0.10 * smoothstep(245.0, 249.0, f) - length((q - vec2(0.0, 0.05)) * vec2(0.75, 0.42)) + 0.02);
        m = max(m, 0.062 * smoothstep(254.0, 258.0, f) - length((q - vec2(0.50, 0.83)) * vec2(1.2, 0.8)));
        vec2 e = q - vec2(0.955, 0.87);
        float few = smoothstep(251.0, 257.0, f) * step(length(e * vec2(1.0, 0.6)), 0.085);
        m = max(m, mix(-1.0, 0.10 * drops(p * 4.0 + 1.0) - 0.012, few));
        float in_ = f < 230.0 ? 0.0 : smoothstep(0.000, 0.005, m + rough * step(-0.06, m) - 0.012);
        float rim = f < 230.0 ? 0.0 : smoothstep(-0.012, 0.004, m + rough * step(-0.06, m) - 0.012);
        col = mix(col, vec3(0.03, 0.02, 0.06), rim);
        col = mix(col, vec3(0.90, 0.89, 0.93) - 0.10 * fbm(p * 2.0), in_);
    }
    fragColor = vec4(clamp(col, 0.0, 1.0) * a, a);
}
