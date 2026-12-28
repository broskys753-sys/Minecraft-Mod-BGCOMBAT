#version 150

// 0.223: the fire of Genos' thrusters (client/fx/GenosFire): deep orange, orange, yellow, white where it is hottest, in flat tones with torn edges.
// colour = (seed, how far burnt 0..1, kind / 16, strength). Ult.x = the time in ticks. Premultiplied: alpha 0 = pure light.
// kinds: 0 glow, 2 jet (u 0 = the nozzle, 1 = the point), 3 burst, 4 smoke, 5 spark (u 1 = its head), 6 ring of pressure, 7 trail (u 1 = the fist, 0 = its end), 8 white smoke, 9 white trail (as 7), 10 ball at the end of a punch of the flurry, 11 the hoop it opens into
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

// h = how hot: 0 = the very edge, 1 = white
vec3 fire(float h) {
    vec3 c = mix(vec3(0.74, 0.13, 0.02), vec3(0.98, 0.36, 0.04), smoothstep(0.10, 0.20, h));
    c = mix(c, vec3(1.00, 0.58, 0.10), smoothstep(0.28, 0.38, h));
    c = mix(c, vec3(1.00, 0.82, 0.34), smoothstep(0.50, 0.60, h));
    return mix(c, vec3(1.00, 0.97, 0.84), smoothstep(0.76, 0.90, h));
}

void main() {
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0 * 37.0, k = vertexColor.g, s = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec2 uv = texCoord0, p = uv * 2.0 - 1.0;
    float d = length(p);
    vec4 o = vec4(0.0);
    if (kind == 0) {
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
