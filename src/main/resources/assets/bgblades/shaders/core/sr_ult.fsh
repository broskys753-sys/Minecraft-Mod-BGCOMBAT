#version 150

// 0.72: everything Seiran's ultimate draws (client/fx/SrUltFx). Colours go out premultiplied: alpha 0 = pure light.
// Ult = (what to draw, the tick of the film, two knobs); the vertex colour is a tint, its alpha the strength.
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Ult;

out vec4 fragColor;

const float PI = 3.14159265;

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
        p = mat2(1.6, 1.2, -1.2, 1.6) * p;
        a *= 0.5;
    }
    return s;
}

float seg(vec2 p, vec2 a, vec2 b) {
    vec2 d = b - a, q = p - a;
    return length(q - d * clamp(dot(q, d) / dot(d, d), 0.0, 1.0));
}

// a hexagon, a corner along x
float hexa(vec2 p, float size) {
    p = abs(p);
    return max(p.y, p.x * 0.8660254 + p.y * 0.5) - size * 0.8660254;
}

// the nearest of the six directions starting at 'off': x along it, y across; z = which one
vec3 fold(vec2 p, float off) {
    float a = atan(p.y, p.x) - off, k = floor(a / (PI / 3.0) + 0.5);
    float f = a - k * PI / 3.0, r = length(p);
    return vec3(r * cos(f), r * sin(f), mod(k + 6.0, 6.0));
}

// the crystal: distance to the edge of the nearest line (negative inside)
float crystal(vec3 u, vec3 v, float r) {
    vec2 m = vec2(u.x, abs(u.y)), n = vec2(v.x, abs(v.y));
    float e = 9.0;
    // the six arms, a hexagon on the tip of each and a ring on that
    e = min(e, seg(m, vec2(0.085, 0), vec2(0.745, 0)) - 0.0125);
    e = min(e, abs(hexa(vec2(u.x - 0.825, u.y), 0.080)) - 0.0062);
    e = min(e, seg(m, vec2(0.905, 0), vec2(0.938, 0)) - 0.0062);
    e = min(e, abs(length(m - vec2(0.960, 0)) - 0.020) - 0.0055);
    vec2 w = vec2(0.6018, 0.7986);
    e = min(e, seg(m, vec2(0.150, 0), vec2(0.150, 0) + w * 0.060) - 0.0060);
    e = min(e, seg(m, vec2(0.205, 0), vec2(0.205, 0) + w * 0.085) - 0.0065);
    e = min(e, seg(m, vec2(0.265, 0), vec2(0.265, 0) + w * 0.100) - 0.0070);
    e = min(e, seg(m, vec2(0.390, 0), vec2(0.390, 0) + w * 0.205) - 0.0085);
    e = min(e, seg(m, vec2(0.465, 0), vec2(0.465, 0) + w * 0.200) - 0.0085);
    e = min(e, seg(m, vec2(0.540, 0), vec2(0.540, 0) + w * 0.170) - 0.0080);
    e = min(e, seg(m, vec2(0.615, 0), vec2(0.615, 0) + w * 0.115) - 0.0075);
    // between them: a stem, a hexagon, a ring
    e = min(e, seg(n, vec2(0.085, 0), vec2(0.400, 0)) - 0.0080);
    e = min(e, seg(n, vec2(0.190, 0), vec2(0.190, 0) + w * 0.070) - 0.0060);
    e = min(e, seg(n, vec2(0.255, 0), vec2(0.255, 0) + w * 0.080) - 0.0060);
    e = min(e, seg(n, vec2(0.320, 0), vec2(0.320, 0) + w * 0.070) - 0.0060);
    e = min(e, abs(hexa(vec2(v.x - 0.485, v.y), 0.085)) - 0.0062);
    e = min(e, seg(n, vec2(0.570, 0), vec2(0.625, 0)) - 0.0062);
    e = min(e, abs(length(n - vec2(0.647, 0)) - 0.020) - 0.0055);
    e = min(e, abs(r - 0.085) - 0.0075);
    return e;
}

float ramp(float a, float b, float t) {
    return clamp((t - a) / (b - a), 0.0, 1.0);
}

// signs scratched in a hexagon, another in each
float signs(vec2 q, float seed, float inside) {
    vec2 s = q * 40.0 + vec2(seed * 17.3, seed * 9.1);
    float n = noise(s + 1.6 * vec2(noise(s * 0.7 + 8.0), noise(s * 0.7 + 31.0)));
    float line = smoothstep(0.13, 0.05, abs(n - 0.5)) * smoothstep(0.18, 0.34, noise(s * 0.55 + 50.0));
    return line * smoothstep(-0.012, -0.024, inside);
}

vec4 drawCrystal(vec2 p, float t, float world) {
    float r = length(p);
    vec3 u = fold(p, PI / 2.0), v = fold(p, PI / 2.0 + PI / 6.0);
    float wob = (noise(p * 46.0) - 0.5) * 0.0045 + (noise(p * 130.0) - 0.5) * 0.0018;
    float e = crystal(u, v, r) + wob * ramp(98.0, 104.0, t);
    float aa = max(fwidth(e), 0.0004);
    if (aa > 0.02) aa = 0.002;
    float line = smoothstep(aa, -aa, e);
    float hu = hexa(vec2(u.x - 0.825, u.y), 0.080), hv = hexa(vec2(v.x - 0.485, v.y), 0.085);
    float in6 = min(hu, hv);
    float sign = signs(hu < hv ? vec2(u.x - 0.825, u.y) : vec2(v.x - 0.485, v.y), hu < hv ? u.z : v.z + 7.0, in6);
    vec3 c = vec3(0.0);
    float a = 0.0;

    // ---- the red film: fire runs out from the middle, leaves a shadow of the lines, the hexagons light one by one
    float red = 1.0 - ramp(98.0, 101.5, t);
    if (t < 102.0) {
        float n = fbm(p * 9.0 + vec2(t * 0.05, -t * 0.09)), n2 = noise(p * 60.0);
        float rad = 0.10 + 0.95 * ramp(35.0, 40.7, t), wide = 0.115 * ramp(34.5, 38.0, t) * (1.0 - ramp(41.0, 46.5, t));
        float fire = smoothstep(0.012, -0.012, e - wide + (n - 0.36) * 0.34 * ramp(0.0, 0.03, wide)) * smoothstep(0.05, -0.05, r - rad + (n - 0.5) * 0.35) * step(0.002, wide);
        fire *= 0.62 + 0.38 * step(0.50, n2 * 0.55 + n * 0.55);
        c += fire * vec3(0.95, 0.02, 0.015);
        float worn = smoothstep(0.42, 0.60, noise(p * 95.0) * 0.7 + noise(p * 33.0) * 0.4);
        float ghost = line * worn * ramp(36.0, 41.0, t) * smoothstep(0.04, 0.0, r - rad) * (1.0 - ramp(66.0, 71.0, t));
        c += ghost * vec3(0.44, 0.05, 0.40) * 0.85;
        // the hexagons: those on the tips, then those inside
        for (int i = 0; i < 12; i++) {
            bool tip = i < 6;
            float order = tip ? mod(float(i) * 5.0 + 4.0, 6.0) : mod(float(i) * 4.0 + floor(float(i) / 3.0) + 2.0, 6.0);
            float at = tip ? 49.5 + float(i) * 0.85 : 55.0 + float(i - 6) * 0.65;
            float on = ramp(at, at + 0.7, t) * (1.0 - ramp(at + 1.8, at + 5.5, t));
            if (on <= 0.0) continue;
            float g = order * PI / 3.0 + (tip ? PI / 2.0 : PI / 2.0 + PI / 6.0), R = tip ? 0.825 : 0.485;
            vec2 q = p - R * vec2(cos(g), sin(g));
            vec2 qr = vec2(q.x * cos(g) + q.y * sin(g), -q.x * sin(g) + q.y * cos(g));
            c += on * (smoothstep(0.004, -0.004, hexa(qr, 0.062)) * vec3(0.95, 0.05, 0.03) + vec3(0.8, 0.0, 0.0) * exp(-length(q) * 22.0) * 0.6
                + vec3(1.0, 0.05, 0.03) * exp(-abs(q.y) * 150.0) * exp(-abs(q.x) * 5.5) * 0.75);
            c += on * vec3(1.0, 0.7, 0.6) * exp(-length(q) * 120.0);
        }
        // the lines for good, from the middle to the tips
        float front = 1.12 * ramp(59.5, 69.5, t);
        float lit = line * smoothstep(0.03, -0.03, r - front + (noise(p * 14.0) - 0.5) * 0.12) * step(0.001, front);
        float halo = exp(-max(e, 0.0) / 0.012) * smoothstep(0.03, -0.03, r - front) * step(0.001, front);
        c += lit * vec3(0.90, 0.025, 0.02) + halo * vec3(0.30, 0.0, 0.0) + sign * vec3(0.55, 0.01, 0.01) * ramp(80.0, 88.0, t);
        // and all of it blazes up
        float blaze = ramp(94.0, 98.2, t);
        float disc = smoothstep(1.35, 0.55, r - 0.35 * blaze) * blaze;
        c = mix(c, vec3(0.94, 0.0, 0.0), disc * blaze * 0.97);
        c += line * blaze * vec3(0.5, 0.05, 0.55);
        c *= red;
        a = max(clamp(max(c.r, c.b) * 1.2, 0.0, 1.0), 0.0);
    }

    // ---- white, then the blue light of it: lines of milk, a black rim, light lying on the stone between
    float blue = ramp(98.0, 101.0, t);
    if (blue > 0.0) {
        float hot = 1.0 - ramp(101.0, 112.0, t);
        float breath = 0.93 + 0.07 * sin(t * 0.16 - r * 9.0);
        float edge = smoothstep(0.0, 0.0035, e) * smoothstep(0.0125, 0.0065, e);
        float near = exp(-max(e - 0.008, 0.0) / 0.034), mist = fbm(p * 6.0 + vec2(t * 0.006, 3.0)), drift = fbm(p * 21.0 - vec2(t * 0.010, 0.0));
        vec3 stone = vec3(0.030, 0.032, 0.026) * (0.4 + 1.6 * fbm(p * 70.0));
        float fall = smoothstep(1.16, 0.45, r);
        float pool = clamp(0.16 + 0.9 * (mist - 0.34) + 0.35 * exp(-r * r * 7.0), 0.0, 1.0) * fall;
        vec3 ground = stone * (0.6 + fall) + vec3(0.0, 0.20, 0.62) * pool + vec3(0.01, 0.62, 1.0) * near * smoothstep(0.30, 0.66, fbm(p * 15.0 + vec2(5.0, t * 0.008))) * (0.75 + 0.6 * drift) * smoothstep(1.2, 0.9, r);
        ground *= 1.0 - 0.80 * edge;
        float milk = 0.25 + 0.85 * smoothstep(0.35, 0.70, fbm(p * 17.0 + 9.0)) * (0.6 + 0.8 * drift);
        vec3 body = mix(vec3(0.03, 0.74, 1.0), vec3(0.86, 1.0, 1.0), clamp(milk * smoothstep(0.002, -0.006, e) + 0.35 * exp(-r * 5.0), 0.0, 1.0));
        vec3 b = mix(ground, body * breath, line);
        b = mix(b, vec3(0.30, 0.86, 1.0) * breath, sign * 0.88);
        b = mix(b, line * vec3(1.0) + (1.0 - line) * (vec3(0.80, 0.0, 0.50) * near + vec3(0.85, 0.0, 0.04) * smoothstep(1.5, 0.4, r)), hot * (1.0 - 0.5 * ramp(103.0, 110.0, t)));
        b += hot * vec3(1.0, 0.55, 0.95) * exp(-r * r * 10.0);
        float ba = world > 0.5 ? max(max(line, 0.85 * edge * smoothstep(1.2, 1.0, r)), max(sign, fall * (0.50 + 0.30 * near))) : 1.0;
        c = mix(c, b * ba, blue);
        a = mix(a, ba, blue);
    }
    if (world < 0.5) a = 1.0;
    return vec4(c, a);
}

void main() {
    int mode = int(Ult.x + 0.5);
    float t = Ult.y;
    vec2 uv = texCoord0;
    vec3 tint = vertexColor.rgb;
    float k = vertexColor.a;
    if (mode == 0) {
        vec4 c = drawCrystal(uv, t, Ult.z);
        fragColor = vec4(c.rgb * tint, c.a) * k;
    } else if (mode == 1) {
        // light standing up out of the ground in columns: x round, y up
        float x = uv.x, y = uv.y;
        float tall = 0.25 + 0.95 * noise(vec2(x * 1.7, t * 0.035 + Ult.z)) * (0.55 + 0.75 * noise(vec2(x * 6.0 + 20.0, t * 0.06)));
        float streak = 0.35 + 0.65 * noise(vec2(x * 13.0 + 0.35 * noise(vec2(x * 3.0, y * 2.0 - t * 0.05)), t * 0.05 + 7.0));
        streak *= 0.7 + 0.5 * noise(vec2(x * 41.0, t * 0.09));
        float h = y / max(tall, 0.05), body = pow(clamp(1.0 - h, 0.0, 1.0), 1.15) * streak;
        vec3 c = tint * body * 2.1 + vec3(0.55, 0.95, 1.0) * pow(body, 2.6) * Ult.w;
        fragColor = vec4(c * k, 0.0);
    } else if (mode == 2) {
        // a light: a core, a halo, a streak across (z = size of the core, w = of the streak)
        float d = length(uv);
        float edge = smoothstep(1.0, 0.55, d);
        float halo = exp(-d * 3.4) * 1.25, core = exp(-pow(d / max(Ult.z, 0.001), 2.0));
        float streak = exp(-abs(uv.y) * 46.0) * pow(max(0.0, 1.0 - abs(uv.x)), 2.0) * Ult.w;
        vec3 c = tint * (halo * edge + streak) + vec3(1.0) * (core * edge + 0.7 * streak * exp(-abs(uv.x) * 5.0));
        fragColor = vec4(c * k, 0.0);
    } else if (mode == 3) {
        // what is torn up behind the foot: rays of violet fire fanning up from the middle of the lower edge
        vec2 q = vec2(uv.x, uv.y + 0.10);
        float g = atan(q.x, q.y), d = length(q);
        float ray = fbm(vec2(g * 4.2, d * 0.9 - t * 0.10)), fine = noise(vec2(g * 19.0, d * 2.0 - t * 0.22));
        float lit = smoothstep(0.22, 0.60, ray) * (0.65 + 0.55 * fine);
        float dark = smoothstep(0.47, 0.62, fbm(uv * 3.1 + vec2(4.0, -t * 0.03)));
        float fall = smoothstep(1.55, 0.25, d) * smoothstep(-0.02, 0.10, uv.y);
        vec3 c = (vec3(0.90, 0.03, 0.88) * lit + vec3(1.0, 0.45, 1.0) * pow(lit, 4.0) * 0.6 + vec3(0.42, 0.0, 0.44)) * fall * (1.0 - 0.75 * dark);
        fragColor = vec4(c * k, 0.0);
    } else if (mode == 4) {
        // bare ground, in blocks; z = the violet light in its cracks, w = how far it is lit
        float d = length(uv);
        float rock = fbm(uv * 3.0) * 0.6 + fbm(uv * 11.0) * 0.5;
        float g = atan(uv.y, uv.x), n = 11.0;
        float bend = (noise(uv * 2.3 + 3.0) - 0.5) * 0.9 + (noise(uv * 8.0) - 0.5) * 0.25;
        float s = fract((g + bend / (0.5 + d)) * n / (2.0 * PI)) - 0.5;
        float crack = smoothstep(0.030, 0.0, abs(s) * d * 2.0 * PI / n - 0.006) * smoothstep(2.6, 0.2, d);
        vec3 c = tint * rock * rock * smoothstep(Ult.w, 0.0, d);
        c *= 1.0 - crack;
        c += Ult.z * (vec3(1.0, 0.55, 1.0) * crack + vec3(0.42, 0.0, 0.42) * rock * smoothstep(2.4, 0.0, d) + vec3(0.5, 0.02, 0.5) * smoothstep(0.16, 0.0, abs(s) * d) * smoothstep(1.8, 0.1, d) * 0.8);
        fragColor = vec4(c * k, 1.0);
    } else {
        // the dark behind his portrait: deep blue, soft bars standing in it, torn cloud above
        float bars = 0.5 + 0.5 * noise(vec2(uv.x * 7.0, 1.0)) * noise(vec2(uv.x * 19.0 + 4.0, 2.0));
        float cloud = smoothstep(0.55, 0.80, fbm(vec2(uv.x * 2.2 + t * 0.004, uv.y * 8.0))) * smoothstep(0.45, 0.8, uv.y);
        vec3 c = vec3(0.0, 0.004, 0.030) + vec3(0.0, 0.012, 0.085) * bars * smoothstep(1.2, 0.0, abs(uv.x - 0.5) * 1.6) + vec3(0.02, 0.10, 0.34) * cloud;
        fragColor = vec4(c * k, k);
    }
}
