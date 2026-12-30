#version 150

// 0.242: the fire of Genos' fourth ultimate (client/fx/GenosFurnaceFx), after the user's video: a cone 70 blocks long: red and torn at its edge (no skin: the user had it taken off), orange inside, clouds of yellow fire
// racing along its middle; hard-edged rays of red light over the ground all round him. For every pixel the line of sight is followed through it as far as what is seen there (the depth of the
// picture), so that everything in it stands in it. Blocks from its mouth: x across, y up, z ahead. Premultiplied.
in vec2 texCoord0;
in vec4 vertexColor;

// the depth of the picture; noise (two layers of it side by side); how far the fire gets each way (GenosFurnaceSystem.flow)
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
// from the screen back to its own blocks
uniform mat4 Inv;
// where the eye is; w = seed
uniform vec4 Eye;
// (ticks since it broke out, how far it has got, how strong 0..1, how bright its foot is)
uniform vec4 Ult;
// (how torn 0..1, the rays on the ground, the red round an eye in the midst of it, half as wide as it is at its end)
uniform vec4 More;

out vec4 fragColor;

const float REACH = 70.0, MOUTH = 7.0, OPEN = 0.05;

const vec3 RED = vec3(0.93, 0.13, 0.05), ORANGE = vec3(1.0, 0.42, 0.05), YELLOW = vec3(1.0, 0.74, 0.06);

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec2 uv = i.xy + vec2(37.0, 17.0) * i.z + f.xy;
    vec2 n = textureLod(Sampler1, (uv + 0.5) / 256.0, 0.0).rg;
    return mix(n.r, n.g, f.z);
}

float hash(float n) {
    return fract(sin(n * 91.7 + Eye.w * 13.0) * 43758.5453);
}

float wide(float z) {
    // (GenosFurnaceSystem.wide: opens fast at first, then goes on straight)
    return sqrt(MOUTH * MOUTH + z * (OPEN * z + (More.w * More.w - MOUTH * MOUTH) / REACH - OPEN * REACH));
}

// how far it gets on the way through this point
float reach(vec3 p) {
    vec2 a = p.xy / wide(max(p.z, 0.0));
    return texture(Sampler2, clamp(a * 0.5 + 0.5, 0.02, 0.98)).r * REACH * 1.02;
}

// flames that whirl round him, rising, hollow in the middle (vertexColor.g = how strong)
vec4 whirl(vec3 e, vec3 d, float seen, float t, float pow_) {
    const float R = 5.4, TOP = 6.5;
    vec4 sum = vec4(0.0);
    vec3 o = e - vec3(0.0, -1.2, -0.45);
    float a = max(dot(d.xz, d.xz), 1e-6), b = dot(o.xz, d.xz), h = b * b - a * (dot(o.xz, o.xz) - R * R);
    if (h <= 0.0) return sum;
    h = sqrt(h);
    float dy = abs(d.y) < 1e-5 ? 1e-5 : d.y, y0 = -o.y / dy, y1 = (TOP - o.y) / dy;
    float from = max(max((-b - h) / a, min(y0, y1)), 0.15), till = min(min((-b + h) / a, max(y0, y1)), seen);
    if (till <= from) return sum;
    float ds = (till - from) / 52.0, dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    for (int i = 0; i < 52; i++) {
        vec3 p = o + d * (from + ds * (float(i) + dither));
        float r = length(p.xz), g = atan(p.z, p.x) + t * 0.34 - p.y * 0.55 - r * 0.5;
        // (round it without a seam)
        vec3 q = vec3(cos(g) * 3.0, sin(g) * 3.0, r * 1.5 + p.y * 0.85 - t * 0.26);
        float n = noise(q + 3.0) * 0.62 + noise(q * 2.4 + 17.0) * 0.38;
        float ring = smoothstep(0.95, 1.6, r) * smoothstep(4.2, 2.6, r), high = p.y / (TOP * (0.35 + 0.65 * pow_));
        float fire = ring * smoothstep(0.46 + 0.36 * high, 0.60 + 0.36 * high, n);
        // the blast that is thrown out behind him: streams of it from his feet outwards and up, like the spokes of a fan
        if (p.z < 1.0) {
            float ga = atan(p.x, -p.z), m = noise(vec3(ga * 6.5 + 40.0, r * 0.55 - t * 0.42, p.y * 0.35 + 3.0)) * 0.7 + noise(vec3(ga * 15.0 + 60.0, r * 1.2 - t * 0.75, p.y * 0.9)) * 0.3;
            float up = (p.y - 0.25) / (0.5 + 0.95 * r * pow_);
            float fan = smoothstep(0.47 + 0.20 * up, 0.62 + 0.20 * up, m) * smoothstep(1.0, 0.75, up) * smoothstep(1.0, 1.7, r) * smoothstep(R, R - 2.2, r + 1.4 * (0.5 - m)) * smoothstep(1.0, -0.4, p.z) * smoothstep(0.6, 1.0, pow_);
            fan *= smoothstep(2.5, 5.5, length(p - o)); // (not a blur right before the eyes)
            if (fan > fire) { fire = fan; n = m + 0.10; }
        }
        // (thinner on this side of him: he has to be seen in it)
        float al = 1.0 - exp(-fire * (dot(p.xz, d.xz) < 0.0 ? 1.0 : 3.0) * pow_ * ds);
        vec3 c = mix(RED, ORANGE, smoothstep(0.42, 0.56, n - 0.12 * high));
        c = mix(c, YELLOW, smoothstep(0.58, 0.74, n - 0.12 * high));
        sum += vec4(c, 1.0) * al * (1.0 - sum.a);
    }
    return sum;
}

vec4 over(vec4 front, vec3 c, float a) {
    return front + vec4(c, 1.0) * a * (1.0 - front.a);
}


void main() {
    float t = Ult.x, depth = texture(Sampler0, texCoord0).r;
    vec4 q = Inv * vec4(texCoord0 * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 e = Eye.xyz, spot = q.xyz / q.w, d = spot - e;
    float seen = length(d);
    d /= max(seen, 1e-4);
    vec4 sum = vec4(0.0), round_ = vertexColor.g > 0.004 ? whirl(e, d, seen, t, vertexColor.g) : vec4(0.0);
    if (e.z < 0.0) sum = round_;

    // where the line is inside the cone
    float k = (More.w * More.w - MOUTH * MOUTH) / REACH - OPEN * REACH, a = d.x * d.x + d.y * d.y - OPEN * d.z * d.z;
    float b = e.x * d.x + e.y * d.y - (OPEN * e.z + 0.5 * k) * d.z, c = e.x * e.x + e.y * e.y - MOUTH * MOUTH - e.z * (OPEN * e.z + k), h = b * b - a * c;
    float from = 1.0, till = -1.0;
    float dz = abs(d.z) < 1e-5 ? 1e-5 : d.z, z0 = -e.z / dz, z1 = (REACH - e.z) / dz, za = min(z0, z1), zb = max(z0, z1);
    if (abs(a) < 1e-6) a = 1e-6;
    if (h > 0.0) {
        h = sqrt(h);
        float s0 = (-b - h) / a, s1 = (-b + h) / a, lo = min(s0, s1), hi = max(s0, s1);
        // (steeper than the wall: between the two; flatter: from the one that lies on this side of its point, on and on)
        if (a > 0.0) { from = lo; till = hi; }
        else if (d.z > 0.0) { from = hi; till = 1e6; }
        else { from = -1e6; till = lo; }
    } else if (a < 0.0) { from = -1e6; till = 1e6; }
    from = max(max(from, za), 0.05);
    till = min(min(till, zb), 400.0);
    float enter = from, leave = till, stop = min(till, seen);

    float front = Ult.y, torn = More.x;
    if (stop > from && Ult.z > 0.003) {
        vec3 p;
        // the eye in the midst of it: all of it red, before the fire is there
        if (enter <= 0.06) sum = over(sum, mix(RED, ORANGE, 0.25 + 0.5 * Ult.z), (0.60 - 0.40 * Ult.z) * More.z);
        const int STEPS = 52;
        float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
        float len = stop - from, last = 0.0;
        for (int i = 0; i < STEPS; i++) {
            // (short steps near the eye, long ones far away)
            float u = (float(i) + 1.0) / float(STEPS), next = len * mix(u, u * u, 0.55), ds = next - last, s = from + mix(last, next, 0.25 + 0.5 * dither);
            last = next;
            p = e + d * s;
            float r = wide(p.z), rho = length(p.xy) / r;
            if (p.z > front || rho > 1.0) continue;
            float far = reach(p);
            if (p.z > far) continue;
            float big = 1.5 + 0.075 * p.z;
            // (its own measure along the way, coarser and coarser: one speed for all of it, else it is torn into stripes)
            float way = log(1.0 + 0.05 * p.z) / 0.075;
            vec3 g = vec3(p.xy / big, way * 0.80 - t * 0.52);
            // great billows: how far out the fire gets just here; no edge of it is ever a cone's
            float lump = noise(vec3(p.xy / (0.42 * r + 1.0), way * 0.42 - t * 0.17) + Eye.w * 5.0) * 0.68 + noise(vec3(p.xy / (0.17 * r + 0.6), way * 0.95 - t * 0.33) + 9.0) * 0.32;
            rho /= 0.40 + 0.60 * smoothstep(0.16, 0.74, lump);
            if (rho > 1.0) continue;
            float n = noise(g + Eye.w * 7.0) * 0.58 + noise(g * 2.3 + vec3(3.7, t * 0.09, 1.9)) * 0.28 + noise(g * 5.1 + 11.0) * 0.14;
            float edge = 1.0 - rho, heart = min(edge * 1.9, 0.95) + (n - 0.5) * 2.3 - 0.10;
            // the shreds it falls into at the end, the high ones first
            float low = torn * (1.10 + 0.018 * max(p.y, 0.0));
            float left = smoothstep(low - 0.22, low + 0.06, n * 0.75 + 0.25 * edge + 0.10);
            float thick = (0.30 * smoothstep(-0.25, 0.10, heart) * smoothstep(0.0, 0.25, edge) + 3.2 * smoothstep(0.05, 0.55, heart)) * left;
            thick *= smoothstep(0.0, 0.8, far - p.z + 0.3) * smoothstep(0.0, 3.0, front - p.z) * smoothstep(REACH, REACH - 9.0, p.z + 24.0 * (lump - 0.5)) * smoothstep(0.0, 1.6, p.z - 4.5 * rho * rho + 4.0 * (n - 0.4));
            // seen through (near the eye less: he has to be made out in it)
            float al = 1.0 - exp(-thick * Ult.z * ds / (0.42 * r + 1.0) * smoothstep(0.0, 2.5, s));
            float hot = heart * (1.0 - 0.55 * torn) + Ult.w * smoothstep(12.0, 0.0, p.z) * 0.6;
            vec3 col = mix(RED, ORANGE, smoothstep(0.02, 0.55, hot));
            col = mix(col, YELLOW, smoothstep(0.55, 1.15, hot));
            col = mix(col, vec3(1.0, 0.93, 0.42), Ult.w * smoothstep(9.0, 0.0, p.z) * smoothstep(0.5, 1.2, hot));
            col *= 0.90 + 0.22 * n;
            sum = over(sum, min(col, vec3(1.0)), al);
            if (sum.a > 0.985) break;
        }
    }

    // the ground in it: glowing, in patches; still long after the fire
    float warm = vertexColor.r;
    if (depth < 0.99999 && warm > 0.004 && spot.z > 0.2 && spot.z < REACH) {
        float rho = length(spot.xy) / wide(spot.z), n = noise(vec3(spot.x, spot.y - t * 0.06, spot.z) * 0.55) * 0.62 + noise(vec3(spot.x, spot.y - t * 0.04, spot.z) * 1.9 + 5.0) * 0.38;
        if (rho < 1.0 && spot.z < reach(spot * vec3(0.98, 0.98, 1.0)) + 0.4) {
            float g = warm * smoothstep(1.0, 0.86, rho + 0.10 * (n - 0.5)) * smoothstep(REACH, REACH * 0.55 + 12.0 * warm, spot.z) * smoothstep(0.2, 1.4, spot.z);
            float al = smoothstep(1.0 - g, 1.25 - g, n + 0.25);
            vec3 c2 = mix(RED * 0.85, ORANGE, smoothstep(0.35, 0.60, n));
            c2 = mix(c2, YELLOW, smoothstep(0.60, 0.80, n) * g);
            sum = over(sum, c2, al * 0.92);
        }
    }

    // the rays that fall on the ground (and on whatever stands there), each a while, with sharp edges
    if (depth < 0.99999 && More.y > 0.003) {
        float far = length(spot.xz), g = atan(spot.x, spot.z), lit = 0.0;
        for (int i = 0; i < 9; i++) {
            float n = float(i), age = t / (9.0 + 7.0 * hash(n)) + hash(n + 20.0), turn = floor(age), u = fract(age);
            float at = (hash(n * 7.0 + turn * 3.1 + 40.0) * 2.0 - 1.0) * 3.14159 + (u - 0.5) * 0.35 * (hash(n + turn + 60.0) - 0.5), half_ = 0.10 + 0.26 * hash(n + turn * 5.0 + 80.0);
            float off = abs(mod(g - at + 3.14159, 6.28318) - 3.14159), px = max(fwidth(g), 0.002);
            if (px > 1.0) px = 0.01;
            lit += smoothstep(half_ + px, half_ - px, off) * smoothstep(0.0, 0.15, u) * smoothstep(1.0, 0.8, u) * (0.45 + 0.4 * hash(n + turn + 90.0));
        }
        float al = min(lit, 0.75) * More.y * exp(-far / 26.0) * smoothstep(0.8, 2.5, far) * smoothstep(9.0, 3.0, abs(spot.y + 1.2));
        sum = over(sum, mix(RED, ORANGE, 0.35 * exp(-far / 9.0) + 0.1), al * 0.78);
    }
    if (e.z >= 0.0) sum += round_ * (1.0 - sum.a);
    if (sum.a < 0.003) discard;
    fragColor = sum;
}
