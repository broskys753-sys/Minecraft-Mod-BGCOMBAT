#version 150

// 0.87: Null's fire (client/fx/NullFlame): light blue, white where it is hottest. colour = (seed, how far burnt 0..1, 0 = over a
// hand / 0.3 = a ball / 1 = a lick come loose; 0.4 = the white sphere with the red rim, strength); uv.y = 0 at its foot. Ult.x = the time in ticks. Premultiplied: alpha 0 = pure light.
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
    return noise(p) * 0.55 + noise(p * 2.1 + 17.0) * 0.30 + noise(p * 4.3 + 41.0) * 0.15;
}

void main() {
    float seed = vertexColor.r * 37.0, k = vertexColor.g, lick = step(0.5, vertexColor.b), t = Ult.x;
    // x -1..1, y in the same measure; the fist sits at the origin
    vec2 p = vec2(texCoord0.x * 2.0 - 1.0, texCoord0.y * 2.88 - 0.92);
    if (lick > 0.5) p.y = texCoord0.y * 2.6 - 0.8;
    if (vertexColor.b > 0.35 && vertexColor.b < 0.45) {
        // 0.99: the sphere of the user's picture: white, a red rim (its inner edge a little frayed), a soft red light round it
        vec2 s = texCoord0 * 2.0 - 1.0;
        float d = length(s) / 0.40, an = atan(s.y, s.x), fray = (noise(vec2(an * 9.0 + 40.0, t * 0.12)) - 0.5) * 0.10;
        float body = smoothstep(1.03, 0.97, d), rim = smoothstep(0.70, 0.84, d + fray);
        vec3 b = mix(vec3(1.0), vec3(0.93, 0.10, 0.22), rim);
        b = mix(b, vec3(1.0, 0.74, 0.76), smoothstep(0.52, 0.76, d + fray) * (1.0 - rim));
        if (vertexColor.r > 0.5) {
            // the blast: red energy, a small white heart
            b = mix(vec3(1.0, 0.92, 0.90), vec3(1.0, 0.30, 0.30), smoothstep(0.10, 0.38, d + fray));
            b = mix(b, vec3(0.93, 0.07, 0.14), smoothstep(0.34, 0.78, d + fray));
        }
        float glow = pow(clamp(1.0 - (d - 1.0) / 1.5, 0.0, 1.0), 2.4) * (1.0 - body);
        vec4 w = vec4(b * body + vec3(0.95, 0.10, 0.20) * glow * 0.75, max(body, glow * 0.45)) * vertexColor.a;
        if (w.a < 0.004) discard;
        fragColor = w;
        return;
    }
    if (vertexColor.b > 0.15 && vertexColor.b < 0.45) {
        // the ball: a hot heart a little up from the middle, light blue turning round it, a deep rim, its glare
        vec2 s = texCoord0 * 2.0 - 1.0;
        float d = length(s) / 0.46, z = sqrt(max(0.0, 1.0 - d * d)), an = atan(s.y, s.x);
        float swirl = fbm(vec2(an * 1.6 + d * 3.0 - t * 0.12, d * 2.6 - t * 0.10 + seed)), e = 1.0 + (noise(vec2(an * 2.5 + 9.0, t * 0.25)) - 0.5) * 0.14;
        float heart = 1.0 - length(s / 0.46 - vec2(-0.16, 0.20));
        vec3 b = mix(vec3(0.02, 0.26, 0.86), vec3(0.10, 0.62, 1.00), smoothstep(0.05, 0.55, z + (swirl - 0.5) * 0.7));
        b = mix(b, vec3(0.46, 0.92, 1.00), smoothstep(0.30, 0.62, heart + (swirl - 0.5) * 0.5));
        b = mix(b, vec3(1.0), smoothstep(0.62, 0.84, heart));
        float al = smoothstep(e, e - 0.10, d), glare = pow(max(0.0, 1.0 - length(s)), 1.8);
        vec4 w = vec4(b * al + vec3(0.06, 0.45, 1.0) * glare * (1.0 - al), max(al, glare * 0.35)) * vertexColor.a;
        if (w.a < 0.004) discard;
        fragColor = w;
        return;
    }
    float up = max(0.0, p.y);
    // it sways more the higher it is
    vec2 q = p;
    q.x += (fbm(vec2(p.y * 1.1 - t * 0.17, seed)) - 0.5) * 1.1 * up;
    // round below, drawn out into a point above
    float r = length(vec2(q.x * (1.55 + 0.85 * up), q.y * (q.y > 0.0 ? 0.56 : 1.45)));
    float tongues = fbm(vec2(q.x * 3.0 + seed, q.y * 1.5 - t * 0.27)), fine = noise(vec2(q.x * 8.0 - seed, q.y * 3.6 - t * 0.42));
    float h = 1.02 - r * 1.12 + (tongues - 0.5) * (0.75 + 0.95 * up) + (fine - 0.5) * 0.35;
    h -= lick * (0.10 + 1.25 * smoothstep(0.25, 1.0, k));
    h -= (1.0 - vertexColor.a) * 0.6;
    // flat tones: deep azure edge, azure, light blue, white
    vec3 c = mix(vec3(0.04, 0.40, 0.95), vec3(0.12, 0.66, 1.00), smoothstep(0.12, 0.20, h));
    c = mix(c, vec3(0.38, 0.88, 1.00), smoothstep(0.28, 0.38, h));
    c = mix(c, vec3(0.76, 0.98, 1.00), smoothstep(0.50, 0.60, h));
    c = mix(c, vec3(1.0), smoothstep(0.78, 0.92, h));
    float a = smoothstep(0.03, 0.13, h);
    vec3 light = vec3(0.03, 0.34, 0.95) * smoothstep(-0.50, 0.06, h) * 0.42;
    vec4 o = vec4(c * a + light * (1.0 - a), a * 0.90);
    // nothing cut off at the sides of the card
    o *= smoothstep(1.0, 0.82, abs(p.x)) * smoothstep(0.0, 0.10, texCoord0.y) * smoothstep(1.0, 0.86, texCoord0.y) * vertexColor.a;
    if (o.r + o.g + o.b + o.a < 0.004) discard;
    fragColor = o;
}
