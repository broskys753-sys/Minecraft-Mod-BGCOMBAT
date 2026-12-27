#version 150

// 0.150: behind the two in the fourth part of Gojo's domain (client/fx/GojoVoidFx), made anew after the user's second video. The whole screen: texCoord0 = -1..1 (y up) with
// x already as wide as the screen; Ult = the video's frame (30 a second), width / height, how far the picture is shaken just now (across, up). Places in the video: at(across 0..1, down 0..1). Premultiplied: before the ink covers all, the world is seen.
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

// lines of light that run out of the point v, straight, each as wide as it is near; when v is far away: side by side. dense = how many (0..1); part = where they crowd
// (0: under him and to the right; 1: to the left; 2: straight down).
vec3 rays(vec2 p, vec2 v, float f, float dense, int part) {
    vec2 d = p - v;
    float far = max(1.0, length(v)), side = v.x > 0.0 ? -1.0 : 1.0, r = length(d), a = atan(d.y, d.x), s = atan(d.y, d.x * side) * far;
    bool level = far > 3.0;
    float q = level ? r - far : r, near = level ? 1.0 : clamp(r / 1.5, 0.0, 1.25);
    float full = part == 0 ? 0.16 + 0.95 * lobe(a, -1.45, 0.60) + 0.75 * lobe(a, -0.38, 0.33) + 0.30 * lobe(a, 0.35, 0.28)
            : part == 1 ? 0.24 + 0.95 * lobe(a, 3.1416, 0.85) + 0.30 * lobe(a, -1.5, 0.5) : 0.20 + 1.0 * lobe(a, -1.50, 0.40) + 0.45 * lobe(a, -0.45, 0.35) + 0.40 * lobe(a, 0.35, 0.35);
    full = level ? 1.0 : min(1.0, full);
    vec3 sum = vec3(0.0);
    // broad beams, soft: the violet between the lines
    float beam = noise(vec2(s * 7.0, 3.0 + q * 0.25 - f * 0.02)) * 0.6 + noise(vec2(s * 19.0, 9.0 + q * 0.5 - f * 0.04)) * 0.4;
    sum += mix(vec3(0.20, 0.05, 0.62), vec3(0.58, 0.05, 0.55), noise(vec2(s * 5.0, 21.0))) * smoothstep(0.48, 0.80, beam) * full * (0.06 + 1.05 * dense) * smoothstep(0.1, 0.9, near);
    for (int k = 0; k < 5; k++) {
        float fk = float(k), n = k == 0 ? 5.0 : k == 1 ? 11.0 : k == 2 ? 21.0 : k == 3 ? 37.0 : 61.0, c = s * n + fk * 3.7, id = floor(c);
        float h = hash(vec2(id, fk + 1.0)), h2 = hash(vec2(id, fk + 9.0)), h3 = hash(vec2(id, fk + 21.0)), h4 = hash(vec2(id, fk + 47.0));
        if (h > (0.09 + 0.40 * dense) * (0.22 + 0.78 * full) * (k > 2 ? 0.75 : 1.0) + 0.05 * full) continue;
        float x = abs(c - id - 0.5 - 0.5 * (h4 - 0.5)), wide = (0.0016 + (0.0035 + 0.0070 * dense) * h2 * h2 * (k < 2 ? 1.6 : 1.0)) * (0.25 + 0.95 * near); // (half of it, on the screen)
        // a dry brush: here and there it lets the dark through, its edge is not quite clean
        float dry = noise(vec2(q * 9.0 - f * 0.9, id * 7.0 + 2.0)), grain = noise(vec2(q * 26.0 - f * 1.4, c * 14.0));
        float dist = x * r / (n * far), line = smoothstep(wide + 0.0038, wide * 0.55, dist * (level ? far / max(r, 0.1) : 1.0) + 0.0022 * (grain - 0.5) * near);
        line *= 0.72 + 0.38 * dry;
        float run = fract(q * (0.12 + 0.22 * h3) - f * (0.018 + 0.030 * h2) + h * 57.0), len = 0.40 + 0.58 * hash(vec2(id, fk + 33.0));
        float seg = smoothstep(0.0, 0.05, run) * smoothstep(len, len - 0.10, run);
        vec3 col = h3 < 0.22 ? vec3(0.86, 0.07, 0.30) : h3 < 0.42 ? vec3(0.34, 0.12, 0.95) : h3 < 0.64 ? vec3(0.66, 0.16, 0.92) : h3 < 0.86 ? vec3(0.90, 0.20, 0.74) : vec3(1.0, 0.74, 0.98);
        float glow = exp(-dist * 70.0) * 0.20;
        sum += col * seg * (0.40 + 0.60 * full) * (line + glow) * (k == 4 ? 0.75 : 1.0);
    }
    return sum * smoothstep(0.03, 0.60, level ? 1.0 : r);
}

// 0.183: how far the camera has turned from him towards the other one (radians): off gently, evenly, and it dies away; F = how far the picture is from the eye
const float F = 2.0, PAN = 2.5333;

float pan_(float f) {
    float t = clamp(f - 32.0, 0.0, 67.0), rest = 67.0 - t;
    return PAN / 51.0 * (t < 6.0 ? t * t / 12.0 : t < 41.0 ? t - 3.0 : 51.0 - rest * rest / 52.0);
}

// where something is now that is at (x, y) in the picture when the camera has turned by 'when'
vec2 seat(float x, float y, float when, float pan) {
    float a = atan((x - 0.5) * 3.5556, F) + when - pan;
    return abs(a) > 1.25 ? vec2(99.0) : vec2(F * tan(a), 1.0 - 2.0 * y);
}

// the lines of rays(), but in space: each keeps its place round the way they all run, wherever the camera looks
vec3 streaks(vec2 p, float f, float dense, float pan, float come) {
    float th = -0.0266 - pan, co = cos(th), si = sin(th);
    // seen from the eye: across the way they run (h, p.y) and along it, towards where they come from (z)
    float h = p.x * co - F * si, z = p.x * si + F * co, rho = max(1e-4, length(vec2(h, p.y))), s = atan(p.y, h), slope = length(vec2(p.y * co, h)) / (rho * rho);
    float q = F * atan(rho, z), level = smoothstep(0.55, 0.95, abs(si)), r = rho / max(abs(co), 0.05), near = mix(clamp(r / 1.5, 0.0, 1.25), 1.0, level);
    float full = mix(0.16 + 0.95 * lobe(s, -1.45, 0.60) + 0.75 * lobe(s, -0.38, 0.33) + 0.30 * lobe(s, 0.35, 0.28), 0.24 + 0.95 * lobe(s, 0.0, 0.85) + 0.30 * lobe(s, -1.64, 0.5), come);
    full = mix(min(1.0, full), 1.0, level);
    // (the light in them runs out of the point that is in the picture: it turns about on the way)
    float t = f < 60.0 ? f : f < 90.0 ? f - (f - 60.0) * (f - 60.0) / 30.0 : 150.0 - f;
    vec3 sum = vec3(0.0);
    float beam = noise(vec2(s * 7.0, 3.0 + q * 0.25 - t * 0.02)) * 0.6 + noise(vec2(s * 19.0, 9.0 + q * 0.5 - t * 0.04)) * 0.4;
    sum += mix(vec3(0.20, 0.05, 0.62), vec3(0.58, 0.05, 0.55), noise(vec2(s * 5.0, 21.0))) * smoothstep(0.48, 0.80, beam) * full * (0.06 + 1.05 * dense) * smoothstep(0.1, 0.9, near);
    for (int k = 0; k < 7; k++) {
        // (the last two only where the picture shows a small part of the round)
        if (k > 4 && level <= 0.0) break;
        float fk = float(k), n = k == 0 ? 5.0 : k == 1 ? 11.0 : k == 2 ? 21.0 : k == 3 ? 37.0 : k == 4 ? 61.0 : k == 5 ? 97.0 : 149.0, c = s * n + fk * 3.7, id = floor(c);
        float h1 = hash(vec2(id, fk + 1.0)), h2 = hash(vec2(id, fk + 9.0)), h3 = hash(vec2(id, fk + 21.0)), h4 = hash(vec2(id, fk + 47.0));
        float there = smoothstep(0.0, 0.05, (0.09 + 0.40 * dense) * (0.22 + 0.78 * full) * (k > 2 ? 0.75 : 1.0) + 0.05 * full - h1) * (k > 4 ? level : 1.0);
        if (there <= 0.0) continue;
        float x = abs(c - id - 0.5 - 0.5 * (h4 - 0.5)), wide = (0.0016 + (0.0035 + 0.0070 * dense) * h2 * h2 * (k < 2 ? 1.6 : 1.0)) * (0.25 + 0.95 * near);
        float dry = noise(vec2(q * 9.0 - t * 0.9, id * 7.0 + 2.0)), grain = noise(vec2(q * 26.0 - t * 1.4, c * 14.0));
        float dist = x / (n * max(slope, 1e-3)), line = smoothstep(wide + 0.0038, wide * 0.55, dist + 0.0022 * (grain - 0.5) * near) * (0.72 + 0.38 * dry);
        float run = fract(q * (0.12 + 0.22 * h3) - t * (0.018 + 0.030 * h2) + h1 * 57.0), len = 0.40 + 0.58 * hash(vec2(id, fk + 33.0));
        float seg = smoothstep(0.0, 0.05, run) * smoothstep(len, len - 0.10, run);
        vec3 col = h3 < 0.22 ? vec3(0.86, 0.07, 0.30) : h3 < 0.42 ? vec3(0.34, 0.12, 0.95) : h3 < 0.64 ? vec3(0.66, 0.16, 0.92) : h3 < 0.86 ? vec3(0.90, 0.20, 0.74) : vec3(1.0, 0.74, 0.98);
        sum += col * seg * there * (0.40 + 0.60 * full) * (line + exp(-dist * 70.0) * 0.20) * (k > 3 ? 0.75 : 1.0);
    }
    return sum * mix(smoothstep(0.03, 0.60, r), 1.0, level);
}

// dust: sparks far away
vec3 dust(vec2 p, float f) {
    vec2 g = p * 17.0 + vec2(f * 0.03, 0.0), c = floor(g);
    float h = hash(c + 3.0);
    vec2 o = vec2(hash(c + 11.0), hash(c + 23.0)) * 0.7 + 0.15;
    return vec3(1.0, 0.72, 0.98) * step(0.82, h) * smoothstep(0.02 + 0.09 * fract(h * 37.0), 0.0, length(g - c - o)) * 0.9;
}

// clouds in the dark, rosy grey
vec3 clouds(vec2 p, float seed) {
    float n = fbm(p * 1.5 + seed), m = fbm(p * 4.2 + n * 2.0 + seed);
    return vec3(0.014, 0.006, 0.026) + vec3(0.27, 0.20, 0.33) * smoothstep(0.46, 0.85, n) * (0.15 + 1.1 * m) + vec3(0.12, 0.05, 0.20) * smoothstep(0.35, 0.8, m) * 0.35;
}

// a torn light adrift: a burnt out heart that crumbles into sparks round it, long along 'dir', in a violet glow
vec3 patch_(vec2 p, vec2 c, vec2 size, vec2 dir, float seed) {
    vec2 e = p - c, q = vec2(dot(e, dir), dot(e, vec2(-dir.y, dir.x))), z = q / size;
    z.y += 0.55 * (noise(vec2(z.x * 1.4, seed)) - 0.5);
    float far = dot(z, z);
    if (far > 12.0) return vec3(0.0);
    // (the video's are cut level by level, whichever way they lie)
    float body = fbm(e * vec2(8.0, 13.0) + seed), bits = noise(e * vec2(26.0, 62.0) + seed * 3.0), fine = noise(e * vec2(60.0, 95.0) + seed);
    float k = body + 0.34 * (bits - 0.5) + 0.12 * (fine - 0.5) - 0.47 - 0.085 * far;
    float heart = smoothstep(0.0, 0.07, k), spark = smoothstep(0.66, 0.80, bits * 0.6 + fine * 0.4) * smoothstep(8.0, 0.5, far) * smoothstep(0.34, 0.52, body);
    vec3 glow = vec3(0.60, 0.22, 0.78) * (exp(-far * 0.55) * (0.16 + 0.55 * body) + 0.45 * smoothstep(-0.14, 0.05, k));
    return glow + mix(vec3(0.98, 0.72, 1.0), vec3(1.0, 0.97, 1.0), smoothstep(0.03, 0.14, k)) * max(heart, spark);
}

// f goes on past the last frame: it never stops turning
vec3 hole(vec2 p, float f) {
    vec2 c = at(0.28, 0.485), d = p - c;
    float r = length(d), an = atan(d.y, d.x), up = sin(an), right = cos(an);
    const float R = 0.385;
    vec2 o = d / max(r, 1e-3);
    vec3 col = vec3(0.004, 0.007, 0.020) + vec3(0.02, 0.04, 0.075) * smoothstep(0.35, 0.8, fbm(p * 1.8 + 2.0)) * smoothstep(-1.1, -0.1, p.y) ;
    // light bent round it: the farther in, the more it is wound
    float w = an + 0.60 / (r + 0.10) + f * 0.0022;
    vec2 q = vec2(cos(w), sin(w));
    float soft = fbm(q * 1.8 + vec2(r * 3.0, 3.0)), wisp = fbm(vec2(q.x * 4.0 + r * 5.0, q.y * 4.0 - r * 3.0)), hair = noise(q * 21.0 + r * 4.0) * 0.6 + noise(q * 47.0 + r * 6.0) * 0.4;
    // inside the ring: a violet haze, pale towards the ring, torn into fine wisps just before the hole
    float in_ = smoothstep(0.765, 0.715, r), span = clamp((r - R) / (0.72 - R), 0.0, 1.0);
    vec3 haze = mix(vec3(0.27, 0.26, 0.46), vec3(0.60, 0.59, 0.72), smoothstep(0.35, 0.70, soft)) * (0.30 + 1.05 * smoothstep(0.25, 0.75, wisp));
    haze *= 0.30 + 0.85 * smoothstep(0.30, 0.95, span) * (0.75 + 0.4 * -right) + 0.35 * smoothstep(0.40, 0.65, soft);
    haze += vec3(0.62, 0.59, 0.60) * smoothstep(0.42, 0.10, span + 0.55 * (hair - 0.5) + 0.35 * (soft - 0.5)) * (0.35 + 0.65 * hair) * (0.55 + 0.45 * abs(up));
    col = mix(col, haze, in_);
    // the ring: burnt out, soft inwards, and round it bands of light, wide above and thin below, cream, rust, sea green, that turn to blue threads on the right
    float ring = 0.735 + 0.006 * sin(an * 2.0 + 0.6), x = r - ring, lit = 0.72 + 0.35 * noise(o * 2.2 + 2.0);
    float wide = 0.255 + 0.050 * up + 0.05 * max(0.0, right), k = x / wide;
    if (k > -0.05) {
        float fine = noise(vec2(x * 90.0, 3.0) + o * 2.0) * 0.55 + noise(vec2(x * 41.0 + 7.0, 1.0) + o * 1.3) * 0.45;
        vec3 hue = mix(vec3(1.0, 0.93, 0.78), vec3(0.86, 0.62, 0.42), smoothstep(0.02, 0.24, k));
        hue = mix(hue, vec3(0.80, 0.78, 0.56), smoothstep(0.24, 0.42, k));
        hue = mix(hue, vec3(0.38, 0.60, 0.56), smoothstep(0.42, 0.66, k));
        hue = mix(hue, vec3(0.13, 0.25, 0.38), smoothstep(0.62, 1.0, k));
        hue = mix(hue, vec3(0.32, 0.50, 0.66), smoothstep(0.35, 0.95, right) * 0.75);
        float strength = (0.30 + 0.95 * fine) * smoothstep(1.12, 0.15, k + 0.22 * (soft - 0.5)) * (0.62 + 0.38 * up + 0.10 * abs(right));
        col += hue * strength * smoothstep(-0.05, 0.02, k);
    }
    col += vec3(1.0, 0.95, 0.86) * (exp(-pow(x / 0.019, 2.0)) * lit * 1.1 + exp(-pow(x / 0.060, 2.0)) * 0.42 * lit);
    col += vec3(0.10, 0.09, 0.22) * exp(-max(0.0, x) * 4.5) * smoothstep(0.02, 0.3, x) * (0.6 + 0.8 * soft);
    // to the right: a cloud with fingers that reach back to the ring, and a level band of glinting mist; blue smoke that sinks under it
    float away = smoothstep(0.80, 1.05, r);
    vec2 m = p + 0.16 * (vec2(fbm(p * 2.2 + 4.0), fbm(p * 2.2 + 17.0)) - 0.5);
    float puff = fbm(m * vec2(3.0, 4.2) + 11.0), thread = fbm(vec2(m.x * 2.2 + m.y * 1.5, m.y * 10.0 - m.x * 3.0));
    vec2 g = (m - at(0.665, 0.31)) / vec2(0.36, 0.36), g2 = (m - at(0.635, 0.45)) / vec2(0.44, 0.24);
    float body = max(1.0 - dot(g, g), 0.92 - dot(g2, g2));
    col += away * vec3(0.55, 0.60, 0.76) * smoothstep(0.0, 1.0, body * 0.95 + (puff - 0.5) * 1.5) * (0.20 + 1.9 * thread * smoothstep(0.22, 0.65, puff)) * 1.15;
    float y = p.y - at(0.0, 0.475).y - 0.03 * sin(p.x * 3.0), mist = fbm(p * vec2(5.0, 8.0) + 5.0), glint = fbm(p * vec2(17.0, 24.0) + 3.0), run = smoothstep(0.0, 0.5, p.x - at(0.57, 0.0).x);
    float band = exp(-y * y * 95.0) * run;
    col += away * vec3(0.20, 0.34, 0.44) * band * smoothstep(0.30, 0.75, mist) * 1.2;
    col += away * vec3(0.72, 0.95, 0.97) * band * smoothstep(0.50, 0.68, 0.55 * mist + 0.50 * glint) * (1.15 - 0.45 * smoothstep(0.6, 1.7, p.x));
    col += away * vec3(0.07, 0.13, 0.22) * smoothstep(0.35, 0.8, fbm(m * 2.4 + 8.0)) * exp(-pow(p.y + 0.18, 2.0) * 5.0) * 1.5;
    return col * smoothstep(R - 0.008, R + 0.016, r);
}

void main() {
    float f = min(Ult.x, 259.0); // (the video's last frame stays, 0.150)
    vec2 p = texCoord0 - Ult.zw;
    vec3 col;
    float a = 1.0;
    if (f < 136.0) {
        // 0.183: all that is behind them is one space, and the camera turns round in it once, from him to the other one (GojoVoidFx.pan: the same times): the lines all run
        // the same way, out of a point to the left behind his head into the one across from it, to the right behind the other one; lights, clouds, dust go by with them
        float u = smoothstep(33.0, 41.0, f), pan = pan_(f), come = smoothstep(0.35, 1.0, pan / PAN);
        float dense = 0.10 + 0.12 * smoothstep(30.0, 42.0, f) + 0.62 * smoothstep(52.0, 68.0, f) - 0.25 * smoothstep(96.0, 112.0, f);
        vec2 wide_ = vec2(F * (atan(p.x, F) + pan), p.y * F / length(vec2(p.x, F)));
        float high_ = 1.0 - 2.0 * mix(mix(0.37, 0.485, u), 0.42, smoothstep(41.0, 95.0, f));
        col = clouds(wide_ + 2.0, 2.0) * mix(1.0, smoothstep(0.0, 1.0, length(p - at(0.87, 0.42))), smoothstep(0.85, 1.0, pan / PAN)) + dust(wide_, f) * mix(1.0, 0.6, come);
        col += streaks(vec2(p.x, p.y - high_), f, dense, pan, come);
        float here = smoothstep(24.0, 28.0, f), big = smoothstep(100.0, 128.0, f);
        const vec2 slant = vec2(0.80, 0.60), high = vec2(0.10, 0.995), flat_ = vec2(0.97, 0.24);
        // the torn lights: those round him, some on the way, those round the other one
        if (f < 80.0) col += here * (patch_(p, seat(0.45, 0.25, 0.0, pan), vec2(0.13, 0.048), slant, 1.0) + patch_(p, seat(0.215, 0.58, 0.0, pan), vec2(0.13, 0.040), high, 4.0)
                + patch_(p, seat(0.66, 0.42, 0.0, pan), vec2(0.075, 0.034), high, 6.0) * 0.9 + patch_(p, seat(0.79, 0.62, 0.0, pan), vec2(0.055, 0.025), flat_, 8.0) * 0.7
                + patch_(p, seat(0.33, 0.02, 0.0, pan), vec2(0.08, 0.030), high, 3.0) * 0.6);
        if (f > 34.0 && f < 99.0) col += patch_(p, seat(0.40, 0.70, 0.95, pan), vec2(0.15, 0.050), flat_, 11.0) + patch_(p, seat(0.55, 0.22, 1.25, pan), vec2(0.13, 0.055), slant, 12.0) * 0.9
                + patch_(p, seat(0.50, 0.55, 1.60, pan), vec2(0.09, 0.036), high, 13.0) * 0.8;
        if (f > 48.0) col += patch_(p, seat(0.35, 0.27, PAN, pan), vec2(0.13, 0.055), slant, 3.0) * 0.9 * (1.0 - 0.5 * big) + patch_(p, seat(0.43, 0.485, PAN, pan), vec2(0.10 + 0.08 * big, 0.035 + 0.035 * big), high, 5.0) * (0.8 + 0.4 * big)
                + patch_(p, seat(0.57, 0.86, PAN, pan), vec2(0.075, 0.032), flat_, 9.0) * (0.5 + 0.5 * big) + patch_(p, seat(0.03, 0.24, PAN, pan), vec2(0.08, 0.05), high, 7.0) * 0.6 * big;
        // the white the other one stands in, as long as it lasts: a new drawing of it every few frames, as in the video
        float g = smoothstep(71.0, 74.0, f) * (1.0 - smoothstep(93.0, 97.5, f)), n = floor((f - 71.0) / 2.5);
        if (g > 0.0) {
            vec2 c = vec2(0.0, 0.44);
            vec2 size = f < 74.5 ? vec2(0.95, 1.45) : f < 79.0 ? vec2(1.15, 1.50) : f < 81.5 ? vec2(0.78, 1.55) : f < 84.5 ? vec2(0.80, 1.35) : vec2(0.72, 1.05);
            vec2 stand = seat(0.70, c.y, PAN, pan), e = (p - stand) / size / max(0.05, g), own = p - vec2(stand.x - 0.71, 0.0); // (it goes with them)
            float torn = 0.56 - length(e) + 0.85 * (fbm(own * 2.6 + 3.0 + n * 5.3) - 0.5) + 0.10 * (noise(own * 17.0 + n) - 0.5) - 0.30 * smoothstep(0.02, 0.12, drops(own * 3.4 + n) - 0.36 + 0.5 * (fbm(own * 7.0 + n) - 0.5));
            col = mix(col, vec3(0.62, 0.22, 0.78), 0.75 * smoothstep(-0.09, 0.0, torn));
            col = mix(col, vec3(1.0, 0.99, 1.0), smoothstep(0.0, 0.035, torn));
        }
        float dot_ = smoothstep(94.0, 97.0, f) * (1.0 - smoothstep(104.0, 108.0, f));
        col = mix(col, vec3(1.0), dot_ * smoothstep(0.0, 0.03, 0.115 * dot_ - length((p - seat(0.69, 0.435, PAN, pan)) * vec2(1.0, 1.25)) + 0.12 * (fbm(p * 9.0) - 0.5)));
        // the ink: a blot torn by a dry brush, outwards, that opens behind his head till it is everywhere
        if (f < 46.0) {
            float grow = f < 26.0 ? 0.80 * pow(clamp((f - 20.6) / 5.4, 0.0, 1.0), 0.4) : 0.80 + 0.55 * smoothstep(25.5, 33.0, f) + 2.4 * pow(max(0.0, f - 33.0) / 12.0, 1.7);
            vec2 d = p - at(mix(0.50, 0.36, u), 0.40);
            float an = atan(d.y, d.x), r = length(d * vec2(mix(1.15, 0.70, smoothstep(24.0, 29.0, f)), mix(0.86, 1.12, smoothstep(24.0, 29.0, f))));
            // (long tongues, each frayed into hairs along the way it was drawn)
            float tongue = 0.60 * (noise(vec2(an * 2.6, 1.0 + floor(f / 3.0) * 0.17)) - 0.5) + 0.34 * (noise(vec2(an * 8.0, 4.0)) - 0.5) + 0.42 * (fbm(d * 4.5 + 3.0) - 0.5), hair = noise(vec2(an * 46.0, r * 2.2)) * 0.6 + noise(vec2(an * 95.0, r * 5.0)) * 0.4;
            float edge = grow * (1.0 + tongue) - r;
            a = f < 21.0 ? 0.0 : smoothstep(-0.045, 0.055, edge + 0.20 * grow * (hair - 0.55) * smoothstep(0.45 * grow, 0.0, edge));
            // splashes thrown out past it, drawn long
            float bits = drops(vec2(an * 5.0, log(max(0.01, r)) * 3.2)) + 0.30 * (hair - 0.5);
            a = max(a, smoothstep(0.02, 0.14, bits - 0.24) * step(-0.36 * grow, edge) * step(0.25, grow) * 0.95);
            col = mix(vec3(0.035, 0.05, 0.05), col, clamp(0.25 + edge * 2.2, 0.0, 1.0));
        }
    } else if (f < 180.0) {
        vec2 v = at(mix(0.115, 0.20, smoothstep(138.0, 174.0, f)), 0.35);
        float slide = smoothstep(136.0, 176.0, f), fl = smoothstep(174.6, 176.0, f);
        if (fl > 0.0) v = at(0.505, 0.40);
        vec3 lines = rays(p, v, f, mix(0.34, 0.66, fl), fl > 0.0 ? 1 : 2);
        if (fl <= 0.0) lines = lines * vec3(1.25, 0.95, 0.80) + vec3(0.30, 0.02, 0.10) * lines.b;
        if (fl > 0.0) lines = max(lines, max(rays(p * vec2(-1.0, 1.0), v * vec2(-1.0, 1.0), f + 9.0, 0.55, 1), rays(p.yx, v.yx, f + 5.0, 0.55, 1)));
        const vec2 high = vec2(0.10, 0.995);
        vec3 torn = patch_(p, at(0.480 + 0.02 * slide, 0.33), vec2(0.25, 0.092), high, 2.0) * 1.2 + patch_(p, at(0.365 + 0.04 * slide, 0.17), vec2(0.105, 0.048), vec2(-0.5, 0.866), 6.0) + patch_(p, at(0.47 + 0.02 * slide, 0.12), vec2(0.075, 0.034), high, 3.0)
                + patch_(p, at(0.885, 0.84), vec2(0.115, 0.040), vec2(0.95, -0.31), 7.0) + patch_(p, at(0.10, 0.02), vec2(0.17, 0.075), vec2(1.0, 0.0), 9.0) * 0.45 * slide;
        col = clouds(p, 5.0) * (0.65 + 0.6 * smoothstep(0.7, -1.0, p.x)) + dust(p, f) + lines + torn;
        // white light breaks out of the middle behind him: grey clouds, the lines run through it, then nothing but white
        if (fl > 0.0) {
            float r = length((p - v) * vec2(0.85, 1.0)), an = atan(p.y - v.y, p.x - v.x), all = smoothstep(176.6, 178.6, f), cloud = fbm(p * 1.9 + 3.0) * 0.65 + fbm(p * 5.0 + 1.0) * 0.35;
            float reach = 0.42 + 0.35 * (f - 175.0) + 0.45 * (noise(vec2(an * 7.0, 2.0)) - 0.5) + 0.30 * (noise(vec2(an * 23.0, 5.0)) - 0.5);
            vec3 grey = mix(vec3(0.34, 0.33, 0.37), vec3(0.90, 0.92, 1.0), smoothstep(0.34, 0.66, cloud));
            grey = mix(grey, vec3(0.94, 0.62, 0.96), 0.22 * smoothstep(0.3, 1.6, r));
            vec3 on = min(lines * 1.25, vec3(1.0)), lit = mix(grey, on * 0.85 + vec3(0.26, 0.14, 0.26), smoothstep(0.18, 0.70, max(on.r, on.b))) + torn * 0.5;
            lit = mix(lit, vec3(1.0), smoothstep(0.35, -0.45, r - reach));
            col = mix(mix(col, lit, fl), vec3(1.0), all);
        }
    } else {
        col = hole(p, Ult.x);
        // (far too bright at first: all but the hole burnt out, then the dark comes back)
        float left = 1.0 - smoothstep(181.0, 191.0, f), hot = left * left;
        float disc = smoothstep(0.379, 0.397, length(p - at(0.28, 0.485)));
        col = mix(col, vec3(1.0) - exp(-(mix(col, vec3(dot(col, vec3(0.33))), 0.1) * 7.0 + vec3(0.36, 0.41, 0.43) + 1.3 * exp(-max(0.0, length(p - at(0.30, 0.45)) - 0.75) * 2.6)) * mix(0.75, 1.5, hot)), left * disc);
        col = mix(col, vec3(0.40, 0.42, 0.43), left * (1.0 - disc) * 0.9);
        col = mix(col, vec3(1.0), 0.62 * smoothstep(183.0, 181.0, f));
        // the white blots that eat it: a slanting band shot in from the left, the corner, one under his legs, a few at the bottom right
        if (f > 231.0) {
            vec2 q = vec2(p.x / 3.5556 + 0.5, 0.5 - p.y * 0.5);
            float mid = 0.700 - 0.335 * q.x - 0.06 * q.x * q.x, wide = 0.045 + 0.050 * smoothstep(0.05, 0.40, q.x) + 0.15 * smoothstep(0.55, 1.0, q.x), come = (f - 231.5) / 7.0 * 1.15;
            // (first a thin double tongue, a moment later the whole)
            wide *= 0.80 + 0.45 * smoothstep(240.0, 236.0, f);
            // the rim: blots of every size, crowded, and a few that have flown off
            float d1 = drops(p * 4.2 + 3.0), d2 = drops(p * 9.0 + 8.0), d3 = drops(p * 21.0 + 1.0), rough = max(0.150 * d1, max(0.085 * d2, 0.036 * d3)) + 0.22 * (fbm(p * vec2(3.2, 4.0) + 6.0) - 0.5) + 0.07 * (fbm(p * 14.0 + 2.0) - 0.5);
            float m = min(wide - abs(q.y - mid), (come - q.x) * 0.45);
            m = max(m, 0.088 * smoothstep(243.0, 247.0, f) - length((q - vec2(0.0, 0.05)) * vec2(0.95, 0.36)));
            float in_ = m + rough * smoothstep(-0.075, -0.02, m);
            // round ones, with a rough rim
            float r1 = 0.075 * (fbm(p * 9.0) - 0.5) + 0.030 * max(d3, 0.0), grown = smoothstep(254.0, 257.5, f), late = smoothstep(253.0, 257.0, f);
            in_ = max(in_, 0.098 * grown + r1 - length((q - vec2(0.500, 0.835)) * vec2(1.7778, 1.0)));
            in_ = max(in_, 0.050 * late + 0.4 * r1 - length((q - vec2(0.905, 0.800)) * vec2(1.7778, 1.0)));
            in_ = max(in_, 0.058 * late + 0.4 * r1 - length((q - vec2(0.955, 0.905)) * vec2(1.7778, 1.0)));
            in_ = max(in_, 0.045 * late + 0.4 * r1 - length((q - vec2(0.880, 0.970)) * vec2(1.7778, 1.0)));
            col = mix(col, vec3(0.02, 0.02, 0.05), 0.75 * smoothstep(-0.022, 0.0, in_));
            col = mix(col, vec3(0.62, 0.62, 0.72), smoothstep(-0.001, 0.003, in_));
            col = mix(col, vec3(0.93, 0.93, 0.955) - 0.12 * fbm(p * 2.0) - 0.10 * smoothstep(0.65, 1.0, q.x), smoothstep(0.002, 0.016, in_));
        }
    }
    fragColor = vec4(clamp(col, 0.0, 1.0) * a, a);
}
