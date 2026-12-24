#version 150

// 0.131: the light in the film of Null's ultimate (client/fx/NullHonoredFx). colour = (seed, l, kind / 16, strength); Ult.x = time in ticks.
// Premultiplied. 0 the rays that fall on him (uv.x across -1..1, uv.y 0 the ground .. 1; l = 1 by night), 1 the light they make on the
// ground, 2 the light round the column (uv.x = across, 1 = its edge; uv.y = blocks over the ground), 7 its blue cylinder, 8 the white one in it, 3 the clouds that turn over
// it, 4 its foot, 5 lightning (uv.x along, uv.y across), 6 the glint of an eye.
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

// goes round without a seam: x and x + n are the same
float ring(vec2 p, float n) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float x0 = mod(i.x, n), x1 = mod(i.x + 1.0, n);
    return mix(mix(hash(vec2(x0, i.y)), hash(vec2(x1, i.y)), f.x), mix(hash(vec2(x0, i.y + 1.0)), hash(vec2(x1, i.y + 1.0)), f.x), f.y);
}

const vec3 SUN = vec3(1.0, 0.82, 0.46), MOON = vec3(0.62, 0.78, 1.0);
const vec3 DEEP = vec3(0.02, 0.30, 0.86), CYAN = vec3(0.16, 0.74, 1.0), PALE = vec3(0.70, 0.96, 1.0);

void main() {
    float seed = vertexColor.r * 37.0, l = vertexColor.g, a = vertexColor.a, t = Ult.x;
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
    } else if (kind == 2) {
        // the light round it, and what the white one gives through the blue
        float d = abs(s.x), core = exp(-pow(d / 0.42, 4.0)) * 0.30, halo = exp(-max(0.0, d - 0.95) * 2.6) * smoothstep(0.93, 1.0, d) * smoothstep(2.9, 1.6, d);
        o = vec4(vec3(0.92, 0.99, 1.0) * core + CYAN * halo * 0.62, clamp(core * 0.5 + halo * 0.24, 0.0, 1.0)) * smoothstep(68.0, 40.0, s.y);
    } else if (kind == 7 || kind == 8) {
        // two real cylinders, one in the other, turning together: 7 the blue one, shading into a darker blue; 8 the white one in the middle.
        // s.x = once round, l = how far this side is turned to the eye, seed = how far it has closed
        float y = s.y, a1 = s.x - t / 18.0 + y * 0.004;
        float soft = ring(vec2(a1 * 7.0, y * 0.035 + t * 0.02), 7.0) * 0.6 + ring(vec2(a1 * 19.0, y * 0.05 + t * 0.03), 19.0) * 0.4;
        float fine = ring(vec2(a1 * 64.0, y * 0.06 + t * 0.05), 64.0);
        if (kind == 7) {
            vec3 c = mix(vec3(0.0, 0.10, 0.44), vec3(0.04, 0.42, 0.90), smoothstep(0.32, 0.64, soft));
            c = mix(c, vec3(0.30, 0.72, 1.0), smoothstep(0.66, 0.95, fine) * 0.40);
            c = mix(vec3(0.0, 0.11, 0.46), c, smoothstep(0.05, 0.70, l)); // darker towards its sides
            c += CYAN * smoothstep(0.16, 0.02, l) * 0.45;
            c = mix(c, vec3(1.0), vertexColor.r * 0.7);
            o = vec4(c, 1.0) * 0.985;
        } else {
            vec3 c = mix(vec3(0.93, 0.98, 1.0), vec3(1.0), smoothstep(0.25, 0.60, soft * 0.7 + fine * 0.3));
            c = mix(vec3(0.80, 0.94, 1.0), c, smoothstep(0.0, 0.40, l));
            o = vec4(c, 1.0);
        }
        o *= smoothstep(68.0, 40.0, y);
    } else if (kind == 3) {
        float r = length(s), an = atan(s.y, s.x), turn = an + 2.6 * log(r + 0.12) + t * 0.13;
        vec2 on = vec2(cos(turn), sin(turn));
        float arms = fbm(on * 2.1 + vec2(r * 3.0, seed)), thin = fbm(on * 5.5 + r * 6.0 + seed);
        float k = smoothstep(0.34, 0.72, arms * 0.72 + thin * 0.42) * smoothstep(1.0, 0.45, r);
        float hot = exp(-r * r * 9.0);
        vec3 c = mix(mix(DEEP * 0.8, CYAN, arms), vec3(0.93, 0.99, 1.0), clamp(thin * 0.9 + hot, 0.0, 1.0));
        o = vec4(c * k, k * 0.80) + vec4(PALE * hot * 0.9, hot * 0.5);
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
        o = vec4(mix(CYAN, vec3(1.0), clamp(glow * 0.9 + wave * 0.4, 0.0, 1.0)) * k, clamp(k, 0.0, 1.0) * 0.45);
    } else if (kind == 5) {
        float d = abs(s.y), k = smoothstep(0.30, 0.10, d), g = exp(-d * d * 6.0) * smoothstep(1.0, 0.7, d);
        o = vec4(vec3(1.0) * k + CYAN * g * 0.8, clamp(k + g * 0.35, 0.0, 1.0));
    } else {
        // a star with four points
        vec2 p = abs(s);
        float r = length(s), star = 0.010 / (p.x * p.y * 9.0 + 0.010) * smoothstep(1.0, 0.1, r), glow = exp(-r * r * 26.0);
        float k = clamp(star * 1.1 + glow, 0.0, 1.0);
        o = vec4(mix(CYAN, vec3(1.0), clamp(glow * 1.5 + star * 0.6, 0.0, 1.0)) * k, k * 0.5);
    }
    o *= a;
    if (o.a < 0.002 && max(o.r, max(o.g, o.b)) < 0.002) discard;
    fragColor = o;
}
