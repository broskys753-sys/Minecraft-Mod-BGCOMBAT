#version 150

#moj_import <bgblades:sr_light.glsl>

// 0.75: Seiran's blue fire (client/fx/SrFlame). Everything is one batch, so each piece carries what it is in its vertices:
// colour = (seed, how far burnt 0..1, (kind + half if its outline is red) / 16, strength); uv.y = v + 0.5 + 2 * (length / width * 8).
// Ult.x = the time in ticks. Colours go out premultiplied: alpha 0 = pure light.
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;

out vec4 fragColor;

// 0.77: 1 = the fire of his ultimate: a red outline, a red light round it
float hot = 0.0;
const vec3 RED = vec3(1.0, 0.02, 0.09);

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
    for (int i = 0; i < 4; i++) {
        s += a * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p;
        a *= 0.5;
    }
    return s / 0.9375;
}

// streaks: the octaves stay stretched along x
float streaks(vec2 p) {
    return noise(p) * 0.5 + noise(p * vec2(1.7, 2.3) + 11.0) * 0.3 + noise(p * vec2(2.9, 5.1) + 23.0) * 0.2;
}

float ramp(float a, float b, float t) {
    return clamp((t - a) / (b - a), 0.0, 1.0);
}

float round_(float a, float n, float seed) {
    return noise(vec2(cos(a), sin(a)) * n + vec2(seed * 7.3 + 40.0, seed * 3.1 + 40.0));
}

// flat tones with soft edges, as painted: indigo rim, blue, azure, cyan, almost white
vec4 fire(float h, float pale) {
    vec3 c = mix(vec3(0.10, 0.02, 0.62), RED, hot);
    c = mix(c, vec3(0.05, 0.11, 0.98), smoothstep(mix(0.10, 0.17, hot), mix(0.20, 0.24, hot), h));
    c = mix(c, vec3(0.00, 0.42, 1.00), smoothstep(0.30, 0.38, h));
    c = mix(c, vec3(0.06, 0.80, 1.00), smoothstep(0.48, 0.56, h));
    c = mix(c, vec3(0.45, 0.98, 1.00), smoothstep(0.86, 0.98, h + pale * 0.15));
    c = mix(c, vec3(0.90, 1.00, 1.00), smoothstep(1.16, 1.34, h + pale * 0.35));
    float a = smoothstep(0.02, 0.10, h);
    // the violet light round it
    vec3 glow = mix(vec3(0.16, 0.07, 0.85), vec3(0.50, 0.005, 0.05), hot) * smoothstep(-0.55, 0.05, h) * 0.50;
    return vec4(c * a + glow * (1.0 - a), a * (0.80 + 0.18 * smoothstep(0.25, 0.5, h)));
}

// a stroke: u 0 = its tail .. 1 = its head, v 0 = inside .. 1 = outside of the bend
vec4 stroke(float u, float v, float len, float k, float seed, float t, float thin) {
    float x = u * len, s = seed * 61.0;
    float bend = fbm(vec2(x * 0.55 + t * 0.10 + s, v * 1.3 + s)) - 0.5;
    float y = v + bend * 0.26;
    float lead = clamp((u - 0.80) / 0.20, 0.0, 1.0);
    float w = pow(clamp(u, 0.0, 1.0), 0.62) * sqrt(max(0.0, 1.0 - lead * lead)) * (1.0 - 0.15 * k);
    float e = y - 0.60, q = e < 0.0 ? -e / (0.50 * w + 0.004) : e / (0.27 * w + 0.004);
    float run = streaks(vec2(x * 0.62 + t * 0.20 + s, y * 8.5 - x * 0.35 + s));
    // tongues leaning back off the edges
    float lick = fbm(vec2(x * 1.5 + t * 0.30 + s + abs(e) * 2.6, y * 3.4 + s));
    float h = 1.06 - q * (e < 0.0 ? 0.92 : 1.0) + (run - 0.5) * (e < 0.0 ? 1.55 : 0.85) + (lick - 0.5) * 1.75;
    h -= 0.45 * smoothstep(0.45, 0.0, u);
    // it burns away from the tail, into shreds
    float burn = ramp(0.30, 1.0, k);
    h -= burn * (1.45 - 0.70 * u) + thin * 0.18;
    h = min(h, 1.20 - 0.9 * burn);
    vec4 o = fire(h, (1.0 - k) * u);
    // dark blue streaks inside the flat light
    o.rgb *= 1.0 - 0.55 * smoothstep(0.60, 0.74, streaks(vec2(x * 0.5 + t * 0.2 + s + 7.0, y * 13.0))) * smoothstep(1.1, 0.5, h);
    return o * smoothstep(0.0, 0.07, v) * smoothstep(1.0, 0.93, v) * smoothstep(0.0, 0.02, u);
}

// the air it drags along: thin blue threads, see-through
vec4 veil(float u, float v, float len, float k, float seed, float t) {
    float x = u * len, s = seed * 47.0;
    float y = v + (fbm(vec2(x * 0.4 + s, v + t * 0.05)) - 0.5) * 0.3;
    float n = streaks(vec2(x * 0.38 + t * 0.12 + s, y * 11.0)), m = fbm(vec2(x * 0.9 + t * 0.2 + s, y * 3.0));
    float shape = smoothstep(0.0, 0.35, v) * smoothstep(1.0, 0.65, v) * smoothstep(0.0, 0.3, u) * smoothstep(1.0, 0.85, u);
    float h = (n * 0.75 + m * 0.5 - 0.42) * shape - 0.30 * k;
    vec3 c = mix(mix(vec3(0.14, 0.06, 0.85), RED, hot * 0.9), vec3(0.05, 0.45, 1.0), smoothstep(0.10, 0.26, h));
    c = mix(c, vec3(0.55, 0.95, 1.0), smoothstep(0.30, 0.42, h));
    float a = smoothstep(0.05, 0.22, h);
    return vec4(c * a * 0.85, a * 0.42);
}

// a flame come loose: p -1 .. 1, its root below
vec4 tuft(vec2 p, float k, float seed, float t) {
    float s = seed * 91.0;
    vec2 q = p;
    q.x += (fbm(vec2(p.y * 1.3 - t * 0.16 + s, s)) - 0.5) * 1.3 * (p.y + 1.0) * 0.6;
    q += 0.42 * (vec2(fbm(p * 1.9 + s - vec2(0.0, t * 0.14)), fbm(p * 1.9 + s + 31.0)) - 0.5);
    float n = fbm(vec2(q.x * 3.2 + s, q.y * 2.0 - t * 0.28)), g = noise(vec2(q.x * 7.0 + s, q.y * 4.0 - t * 0.4));
    float r = length(vec2(q.x * (1.45 + 0.75 * (q.y + 0.4)), (q.y + 0.18) * (q.y > -0.18 ? 0.95 : 1.7)));
    float h = 0.98 - r * 1.10 + (n - 0.5) * 2.0 + (g - 0.5) * 0.45 - 1.10 * ramp(0.35, 1.0, k);
    return fire(h, 0.0) * smoothstep(1.0, 0.75, length(p));
}

// a jet of tongues: u across 0..1, v 0 = root .. 1 = tips
vec4 jet(float u, float v, float k, float seed, float t) {
    float x = (u - 0.5) * 2.0, s = seed * 73.0, y = v;
    float a = x / (0.30 + 0.85 * y);
    float n = streaks(vec2(y * 1.5 - t * 0.30 + s, a * 3.4 + s)), m = fbm(vec2(a * 2.2 + s, y * 2.4 - t * 0.34));
    float reach = (0.42 + 0.75 * noise(vec2(a * 3.1 + s, 3.0 + s))) * (1.0 - 0.25 * k);
    float h = 1.05 - 1.0 * y / reach - abs(a) * 0.75 + (n - 0.5) * 1.1 + (m - 0.5) * 1.0;
    h -= ramp(0.30, 1.0, k) * (1.9 - 1.1 * y);
    return fire(h, 0.4 * (1.0 - k)) * smoothstep(1.0, 0.88, v) * smoothstep(0.0, 0.10, v) * smoothstep(1.0, 0.85, abs(x));
}

// the blow: a white heart, broad blades of cyan light, long thin violet rays
vec4 star(vec2 p, float k, float seed) {
    float a = atan(p.y, p.x), r = length(p), s = floor(seed * 255.0 + 0.5);
    float open = 0.55 + 0.45 * (1.0 - pow(1.0 - min(1.0, k * 3.0), 2.0)), out_ = ramp(0.35, 1.0, k);
    vec3 c = vec3(0.0);
    float al = 0.0;
    for (int i = 0; i < 26; i++) {
        float f = float(i), g = 6.2832 * (f + 0.8 * hash(vec2(f, s))) / 26.0, big = step(0.62, hash(vec2(f + 4.0, s)));
        float l = (mix(0.62, 0.50, big) + 0.36 * hash(vec2(f + 9.0, s))) * open, d = a - g;
        d = abs(mod(d + 3.14159, 6.28318) - 3.14159);
        float along = r / l, wide = mix(0.014, 0.062 + 0.085 * hash(vec2(f + 2.0, s)), big) * (1.0 - 0.6 * out_), from = mix(0.25, 0.06, big) + out_ * 0.75;
        float across = sin(min(d, 1.5)) * r;
        // a blade: widest a third of the way out
        float shape = wide * min(along * 3.0, (1.0 - along) * 1.5) * (0.85 + 0.3 * noise(vec2(r * 14.0, f)));
        float in_ = smoothstep(shape, shape * 0.55, across) * step(along, 1.0) * smoothstep(from, from + 0.12, along) * step(d, 1.5);
        vec3 q = big > 0.5 ? mix(vec3(0.02, 0.42, 1.0), vec3(0.25, 0.97, 1.0), smoothstep(shape, shape * 0.2, across)) : mix(mix(vec3(0.42, 0.22, 1.0), vec3(1.0, 0.25, 0.35), hot), mix(vec3(0.22, 0.10, 0.95), RED, hot), along);
        q = mix(q, RED, hot * big * smoothstep(shape * 0.50, shape * 0.80, across));
        c = mix(c, q, in_);
        al = max(al, in_);
    }
    // the heart: ragged, hollowing out
    float e = (0.15 + 0.20 * pow(round_(a, 4.5, s), 1.5) + 0.12 * round_(a, 15.0, s + 2.0)) * open * (1.0 - 0.5 * out_);
    float h = 1.25 * (1.0 - r / e) + 0.35 - 1.1 * out_ + 0.5 * (fbm(p * 7.0 + s) - 0.5);
    vec4 f = fire(h, 1.0 - k);
    float heart = smoothstep(0.02, 0.10, h);
    c = mix(c * al, f.rgb, heart);
    al = max(al, f.a * heart);
    c += vec3(0.10, 0.28, 1.0) * exp(-r * 4.2) * (1.0 - out_) * 0.7 * (1.0 - al) + vec3(0.9, 1.0, 1.0) * exp(-r * 17.0) * (1.0 - k);
    float last = 1.0 - ramp(0.75, 1.0, k);
    return vec4(c, al) * smoothstep(1.0, 0.9, r) * last;
}

// a ring of fire running outwards
vec4 hoop(vec2 p, float k, float seed, float t) {
    float a = atan(p.y, p.x), r = length(p), s = seed * 57.0;
    float turn = a + (1.0 - r) * 1.6 + t * 0.05;
    vec2 q = vec2(cos(turn), sin(turn)) * r;
    float n = round_(turn, 3.2, s + r * 0.5), m = fbm(q * 6.5 + s) * 0.6 + round_(turn + r * 1.2, 13.0, s + r * 0.35) * 0.4;
    float R = 0.40 + 0.26 * k, w = 0.24 * (1.0 - 0.45 * k), e = (r - R) / w;
    float h = 0.95 - abs(e) * (e < 0.0 ? 1.1 : 0.62) + (n - 0.5) * 1.1 + (m - 0.5) * 2.5 - 1.40 * ramp(0.25, 1.0, k);
    return fire(h, 0.2) * smoothstep(1.0, 0.82, r) * smoothstep(0.02, 0.18, r);
}

// a spark: a hair of violet and blue light
vec4 spark(float u, float v, float k) {
    float w = u * smoothstep(1.0, 0.85, u), d = abs(v - 0.5) * 2.0, in_ = smoothstep(w, w * 0.35, d);
    vec3 c = mix(mix(vec3(0.30, 0.12, 1.0), RED, hot), vec3(0.25, 0.80, 1.0), smoothstep(0.55, 1.0, u) * (1.0 - d));
    return vec4(c * in_, in_ * 0.6) * (1.0 - k * k);
}

// ---- 0.76: the spheres of his fourth ability, and what goes with them
// a sphere: p -1 .. 1, +x = where it flies on the screen; ahead 0..1 = how far off the middle its eye is
vec4 orb(vec2 p, float ahead, float k, float seed, float t) {
    float s = seed * 83.0, R = 0.54;
    vec2 eye = vec2(R * 0.62 * ahead, 0.0), q = p - eye;
    float r = length(p), a = atan(q.y, q.x), d = length(q);
    // how far from the eye to the rim that way: 0 at the eye .. 1 on the rim
    vec2 u = d > 1e-4 ? q / d : vec2(1, 0);
    float b = dot(eye, u), rim = -b + sqrt(max(0.0, b * b - dot(eye, eye) + R * R)), x = d / rim;
    // threads of light running from the eye over the ball
    float twist = a + 0.12 * sin(x * 4.0 + s);
    float n = round_(twist, 9.0, s + x * 0.35 - t * 0.10) * 0.55 + round_(twist, 23.0, s + 5.0 + x * 0.6 - t * 0.16) * 0.45;
    float e = r + (fbm(p * 4.0 + s - vec2(-t * 0.25, 0.0)) - 0.5) * 0.14;
    float in_ = smoothstep(R + 0.02, R - 0.05, e);
    vec3 c = mix(vec3(0.00, 0.42, 1.00), vec3(0.05, 0.88, 1.00), smoothstep(0.30, 0.48, n + 0.18 * (1.0 - x)));
    c = mix(c, vec3(0.50, 1.00, 1.00), smoothstep(0.62, 0.70, n + 0.10 * (1.0 - x)) * 0.8);
    c = mix(c, mix(vec3(0.03, 0.10, 0.75), RED, hot), smoothstep(R - mix(0.14, 0.09, hot), R, e) * 0.65 * (1.0 - 0.6 * ahead * max(0.0, u.x)));
    // the fur of fire round it, streaming back
    float fa = atan(p.y, p.x), back = 0.5 - 0.5 * cos(fa);
    float f = round_(fa, 5.0, s + 9.0 + r * 1.8 - t * 0.2) * 0.6 + fbm(vec2(p.x * 2.6 + t * 0.34, p.y * 5.5) + s) * 0.8;
    float h = 0.62 - (r - R) / (0.10 + 0.34 * back) * 0.80 + (f - 0.7) * 1.5;
    vec4 o = fire(min(h, 0.43), 0.0) * smoothstep(1.0, 0.80, r) * 0.85;
    o = mix(o, vec4(c, 0.97), in_);
    // the eye: white, with short rays
    float ray = 0.6 + 0.9 * pow(round_(a, 12.0, s + floor(t * 0.5)), 2.0);
    float w = smoothstep(0.125 * ray, 0.05 * ray, d);
    o.rgb = mix(o.rgb, vec3(1.0), w) + vec3(0.25, 0.75, 0.85) * exp(-d * 9.0) * 0.8;
    o.a = max(o.a, w);
    return o * (1.0 - ramp(0.6, 1.0, k));
}

// its wake: u 0 = the end .. 1 = the ball
vec4 wake(float u, float v, float len, float k, float seed, float t) {
    float y = (v - 0.5) * 2.0, s = seed * 37.0, x = u * len;
    float n = fbm(vec2(x * 0.7 + t * 0.30 + s, y * 2.4 + s)), m = streaks(vec2(x * 0.5 + t * 0.36 + s, y * 5.0));
    float h = 0.15 + 0.80 * u - abs(y) * (1.15 - 0.25 * u) + (n - 0.5) * 1.7 + (m - 0.5) * 0.8;
    return fire(min(h, 0.72), 0.0) * smoothstep(0.0, 0.25, u) * smoothstep(1.0, 0.75, abs(y)) * 0.85;
}

// a thin ring of light left hanging, broken, thicker on one side
vec4 ringlet(vec2 p, float k, float seed) {
    float a = atan(p.y, p.x) + seed * 6.28, r = length(p) + 0.03 * (round_(a, 2.0, seed) - 0.5);
    float w = 0.014 + 0.075 * pow(0.5 + 0.5 * cos(a), 2.0), e = abs(r - 0.78);
    float gap = smoothstep(0.30, 0.42, round_(a, 1.6, seed + 3.0) + 0.35 * (1.0 - k));
    float l = smoothstep(w, w * 0.3, e) * gap * (1.0 - k * k);
    vec3 c = mix(mix(vec3(0.02, 0.45, 1.0), RED, hot), vec3(0.45, 0.98, 1.0), smoothstep(w * 0.8, 0.0, e));
    float g = exp(-e * 16.0) * gap * (1.0 - k) * 0.35;
    return vec4(c * l + mix(vec3(0.02, 0.20, 1.0), RED, hot) * g, l * 0.7);
}

// a wall of fire standing on the ground: v 0 = the ground; black splinters of earth at its foot
vec4 column(float u, float v, float k, float seed, float t) {
    float x = (u - 0.5) * 2.0, s = seed * 67.0;
    float up = 1.0 - pow(1.0 - min(1.0, k * 5.0), 2.0), out_ = ramp(0.55, 1.0, k);
    // its top: tall tongues, each of its own height
    float top = (0.50 + 0.42 * noise(vec2(x * 5.0 + s, 1.0 + t * 0.06)) + 0.20 * noise(vec2(x * 13.0 + s, 4.0 + t * 0.12))) * up * (1.0 - 0.45 * x * x);
    float side = 1.0 - smoothstep(0.50, 0.66, abs(x) + 0.16 * (noise(vec2(v * 7.0 - t * 0.2, s + sign(x) * 5.0)) - 0.5) - 0.10 * v);
    float run = streaks(vec2(v * 1.6 - t * 0.20 + s, x * 7.0 + s)), m = fbm(vec2(x * 5.0 + s, v * 3.0 - t * 0.26));
    float in_ = smoothstep(top + 0.03, top - 0.05, v + (m - 0.5) * 0.12) * side;
    // it thins into holes as it dies
    in_ *= smoothstep(out_ * 1.1 - 0.12, out_ * 1.1 + 0.05, m * 0.7 + run * 0.4 + 0.001);
    float lit = 1.15 - v / max(0.05, top) * 0.75 + (run - 0.5) * 1.3 - 0.34 * smoothstep(0.05, 0.40, k) + (m - 0.5) * 0.9;
    vec3 c = mix(vec3(0.10, 0.16, 0.85), vec3(0.12, 0.46, 1.0), smoothstep(0.12, 0.30, lit));
    c = mix(c, vec3(0.28, 0.72, 1.0), smoothstep(0.42, 0.54, lit));
    c = mix(c, vec3(0.35, 0.97, 1.0), smoothstep(0.72, 0.84, lit));
    c = mix(c, vec3(0.92, 1.0, 1.0), smoothstep(1.02, 1.2, lit));
    c = mix(c, vec3(0.32, 0.26, 0.62), out_ * 0.8);
    c = mix(c, RED, hot * max(smoothstep(0.07, 0.02, top - v), smoothstep(0.75, 0.35, side)));
    vec4 o = vec4(c, 0.92) * in_ * mix(1.0, 0.75, out_);
    o.rgb += mix(vec3(0.10, 0.12, 0.95), vec3(0.95, 0.02, 0.12), hot) * 0.5 * smoothstep(1.0, 0.3, abs(x)) * smoothstep(0.75, 0.0, v) * (1.0 - in_) * (1.0 - out_);
    // the splinters
    float spike = 0.0;
    for (int i = 0; i < 9; i++) {
        float f = float(i), g = (hash(vec2(f, s)) * 2.0 - 1.0) * 0.85, hh = (0.09 + 0.17 * hash(vec2(f + 3.0, s))) * up, lean = g * 0.9;
        float q = v / hh;
        spike = max(spike, step(q, 1.0) * smoothstep(0.0, 0.02, 0.075 * (1.0 - q) - abs(x - g - lean * v)));
    }
    spike *= 1.0 - ramp(0.75, 1.0, k);
    o = mix(o, vec4(0.015, 0.02, 0.06, 0.96), spike);
    return o * smoothstep(0.0, 0.015, v);
}

// the bubble he strikes out of: threads of light on a see-through skin
vec4 shell(vec2 p, float k, float seed, float t) {
    float s = seed * 41.0, a = atan(p.y, p.x), r = length(p);
    vec2 w = vec2(fbm(p * 1.7 + s + t * 0.03), fbm(p * 1.7 + s + 17.0)) - 0.5;
    float R = 0.70 + 0.12 * k + 0.22 * (round_(a, 1.6, s) - 0.5);
    float l = 0.0;
    for (int i = 0; i < 3; i++) {
        float f = float(i), e = abs(r + 0.10 * (round_(a, 5.0, s + f * 9.0 + t * 0.05) - 0.5) - R + 0.055 * f);
        l = max(l, smoothstep(0.016, 0.003, e) * (0.35 + 0.9 * round_(a, 3.0, s + f * 4.0)) * (1.0 - 0.2 * f));
    }
    // threads across the skin
    float n = abs(fbm(p * 2.6 + w * 1.6 + s) - 0.5);
    l = max(l, smoothstep(0.030, 0.004, n) * 0.55 * smoothstep(R, R - 0.25, r) * smoothstep(0.1, 0.5, r));
    float skin = smoothstep(R, R - 0.06, r) * (0.10 + 0.30 * smoothstep(R - 0.5, R, r)) * (1.0 - k);
    float h = fbm(p * 3.0 + w + s - vec2(t * 0.1, 0.0));
    vec3 c = vec3(0.06, 0.28, 1.0) * skin * (0.6 + 1.2 * h) + mix(mix(vec3(0.20, 0.35, 1.0), RED, hot), vec3(0.55, 0.95, 1.0), l) * l;
    return vec4(c, l * 0.55 + skin * 0.35) * (1.0 - ramp(0.35, 1.0, k)) * smoothstep(1.0, 0.92, r);
}

// the drop thrown off his fist: u 0 = its tail .. 1 = its tip, glass, petals of light at the tip
vec4 drop(float u, float v, float k, float seed, float t) {
    float y = (v - 0.5) * 2.0, s = seed * 29.0;
    float w = 0.92 * pow(clamp(u * 1.15, 0.0, 1.0), 0.45) * sqrt(max(0.0, 1.0 - pow(u, 3.2)));
    float e = abs(y) / max(0.02, w), in_ = smoothstep(1.0, 0.93, e);
    // ribs running together on the tip
    float g = asin(clamp(y / max(0.02, w), -1.0, 1.0)), tip = smoothstep(0.45, 0.95, u);
    float bend = (fbm(vec2(u * 3.0 - t * 0.18 + s, g * 1.3 + s)) - 0.5) * 1.8 * (1.0 - tip);
    float rib = abs(sin((g + bend) * 5.0 + s)), n = fbm(vec2(u * 4.0 - t * 0.30 + s, g * 2.2));
    float l = smoothstep(0.66, 0.98, rib * 0.75 + n * 0.5) * (0.55 + 0.45 * tip);
    vec3 c = mix(vec3(0.02, 0.10, 0.62), vec3(0.04, 0.62, 1.0), smoothstep(0.28, 0.55, n + 0.15 * tip));
    c = mix(c, vec3(0.25, 0.88, 1.0), l);
    c = mix(c, vec3(0.92, 1.0, 1.0), smoothstep(0.85, 1.0, l) * 0.8);
    float edge = smoothstep(0.80, 0.97, e);
    c = mix(c, mix(vec3(0.45, 0.92, 1.0), RED, hot), edge * 0.8);
    float a = (0.50 + 0.30 * l + 0.30 * edge + 0.15 * tip) * smoothstep(0.0, 0.35, u) * in_;
    vec3 glow = mix(vec3(0.05, 0.22, 1.0), RED, hot) * 0.45 * smoothstep(1.45, 0.95, e) * (1.0 - in_) * smoothstep(0.1, 0.5, u) * smoothstep(1.0, 0.9, abs(y)) * smoothstep(1.0, 0.94, u);
    return vec4(c * a + glow, min(a, 0.95)) * (1.0 - ramp(0.5, 1.0, k));
}

// the fire his body burns with: along a limb, u across, v 0 = under it .. 1 = above
vec4 aura(vec2 p, float k, float seed, float t) {
    float s = seed * 59.0;
    vec2 q = p;
    q.x += (fbm(vec2(p.y * 1.8 - t * 0.20 + s, s)) - 0.5) * 0.9 * (p.y + 1.0) * 0.6;
    float r = length(vec2(q.x * 1.25, q.y * (q.y > 0.0 ? 0.80 : 1.35)));
    float n = fbm(vec2(q.x * 3.4 + s, q.y * 2.0 - t * 0.30)), m = fbm(vec2(q.x * 7.0 - s, q.y * 4.0 - t * 0.44));
    float h = 0.70 - r * 1.05 + (n - 0.5) * 1.5 + (m - 0.5) * 0.7 - k;
    vec3 c = mix(mix(vec3(0.22, 0.10, 0.95), RED, hot), vec3(0.14, 0.30, 1.0), smoothstep(0.05 + 0.10 * hot, 0.28, h));
    c = mix(c, vec3(0.22, 0.62, 1.0), smoothstep(0.34, 0.48, h));
    c = mix(c, vec3(0.62, 0.92, 1.0), smoothstep(0.66, 0.80, h));
    float a = smoothstep(0.0, 0.16, h) * smoothstep(1.0, 0.7, length(p));
    return vec4(c * a, a * 0.45);
}

// the painted white of the air he tears: a thin crescent, dry brush at its tail
vec4 gale(float u, float v, float len, float k, float seed) {
    float s = seed * 53.0, x = u * len, lead = clamp((u - 0.86) / 0.14, 0.0, 1.0);
    float w = pow(u, 0.7) * sqrt(max(0.0, 1.0 - lead * lead)), e = abs(v - 0.5) * 2.0 / (0.86 * w + 0.01);
    float n = streaks(vec2(x * 0.16 + s, v * 13.0 + s)), dry = n + 0.55 * u - 0.30 * e + 0.35 * (1.0 - k) - 0.75 * ramp(0.25, 1.0, k);
    float in_ = smoothstep(1.0, 0.88, e) * smoothstep(0.42, 0.56, dry);
    vec3 c = mix(vec3(0.62, 0.66, 0.74), vec3(0.97, 0.98, 1.0), smoothstep(0.50, 0.80, n + 0.2 * (1.0 - k)));
    float a = in_ * 0.80 * (1.0 - k * k);
    return vec4(c * a, a);
}

void main() {
    float n = floor(texCoord0.y * 0.5), v = texCoord0.y - 2.0 * n - 0.5, u = texCoord0.x, len = n / 8.0;
    float seed = vertexColor.r, k = vertexColor.g, t = Ult.x;
    float code = vertexColor.b * 16.0 + 0.25;
    int kind = int(code);
    // 0.79: 0.5 = red edges, 0.65 = red all through
    float red = step(0.825, fract(code));
    hot = step(0.5, fract(code)) * (1.0 - red);
    vec2 p = vec2(u, v) * 2.0 - 1.0;
    vec4 o;
    if (kind == 0) o = stroke(u, v, len, k, seed, t, 0.0);
    else if (kind == 1) o = stroke(u, v, len, k, seed, t, 1.0);
    else if (kind == 2) o = veil(u, v, len, k, seed, t);
    else if (kind == 3) o = tuft(p, k, seed, t);
    else if (kind == 4) o = jet(u, v, k, seed, t);
    else if (kind == 5) o = star(p, k, seed);
    else if (kind == 6) o = hoop(p, k, seed, t);
    else if (kind == 7) o = spark(u, v, k);
    else if (kind == 8) o = orb(p, len, k, seed, t);
    else if (kind == 9) o = wake(u, v, len, k, seed, t);
    else if (kind == 10) o = ringlet(p, k, seed);
    else if (kind == 11) o = column(u, v, k, seed, t);
    else if (kind == 12) o = shell(p, k, seed, t);
    else if (kind == 13) o = drop(u, v, k, seed, t);
    else if (kind == 14) o = aura(p, k, seed, t);
    else o = gale(u, v, len, k, seed);
    // blue to crimson, cyan to scarlet; only the white of the heart stays white
    if (red > 0.5) o.rgb = vec3(o.b, max(o.r * 0.95, o.g * o.g / max(o.b, 0.001) * 0.30), max(o.r * 0.80, o.g * o.g / max(o.b, 0.001) * 0.10));
    o *= vertexColor.a;
    if (o.r + o.g + o.b + o.a < 0.004) discard;
    fragColor = vec4(lighter(o.rgb), o.a);
}
