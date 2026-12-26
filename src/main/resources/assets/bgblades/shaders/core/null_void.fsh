#version 150

// 0.146: the inside of Null's domain (client/fx/NullVoidFx), after the user's third video: a black hole on the horizon, white clouds torn towards the zenith, stars, black water
// that mirrors it all. The whole screen: DirO + x DirX + y DirY = the way each point looks (as long as one block of depth); Eye = the camera from the middle, over the floor;
// Ult = time in ticks, the way the hole lies (radians), radius, how much of it there is.
in vec2 texCoord0;
in vec4 vertexColor;

uniform vec4 Lens;
uniform vec4 Ult;
uniform vec3 DirO;
uniform vec3 DirX;
uniform vec3 DirY;
uniform vec3 Eye;

out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float hash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1130, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash3(i), hash3(i + vec3(1, 0, 0)), f.x), mix(hash3(i + vec3(0, 1, 0)), hash3(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash3(i + vec3(0, 0, 1)), hash3(i + vec3(1, 0, 1)), f.x), mix(hash3(i + vec3(0, 1, 1)), hash3(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        s += a * noise(p);
        p = p * 2.07 + 3.1;
        a *= 0.5;
    }
    return s;
}

vec3 sky(vec3 d, float t) {
    float up = clamp(d.y, 0.0, 1.0), el = asin(up);
    vec2 az = normalize(d.xz + 1e-5);
    // clouds: rough round the horizon, drawn out long towards the zenith
    vec3 q = vec3(az * 3.4, el * 1.5 - t * 0.0012);
    float warp = fbm(q * 0.8 + 5.0), n = fbm(q + warp * 1.3), fine = fbm(vec3(az * 15.0, el * 4.6) + warp * 3.0), hair = noise(vec3(az * 74.0, el * 13.0) + warp * 6.0);
    float where = smoothstep(0.36, 0.62, noise(vec3(az * 1.25, 4.0))), low = smoothstep(1.15, 0.10, el);
    float body = n * 0.80 + (fine - 0.47) * 0.95 + (hair - 0.5) * 0.10 + 0.30 * (where - 0.5) + 0.30 * low - 0.10 - 0.25 * (1.0 - low);
    float white = smoothstep(0.60, 0.645, body) * smoothstep(0.0, 0.2, low), grey = smoothstep(0.30, 0.66, body);
    vec3 col = vec3(0.006, 0.010, 0.014) + vec3(0.115, 0.155, 0.185) * smoothstep(0.12, 0.62, body) * (0.15 + 1.3 * fine) + vec3(0.17, 0.25, 0.31) * smoothstep(0.50, 0.61, body) * low * (0.3 + hair);
    col = mix(col, vec3(0.93, 0.98, 1.0), white * (0.30 + 0.70 * smoothstep(0.62, 0.74, body + 0.08 * (hair - 0.5))));
    // stars, and short strokes that fall away from the zenith
    vec3 g = d * 62.0, c = floor(g);
    float h = hash3(c);
    if (h > 0.985) col += vec3(0.8, 0.92, 1.0) * smoothstep(0.16, 0.03, length(g - c - 0.5)) * (0.5 + 0.5 * sin(t * 0.13 + h * 900.0));
    float lane = atan(d.z, d.x) * 28.0, id = floor(lane), run = fract(el * 1.1 + t * 0.010 * (0.5 + hash(vec2(id, 2.0))) + hash(vec2(id, 5.0)));
    col += vec3(0.6, 0.85, 1.0) * step(0.62, hash(vec2(id, 8.0))) * smoothstep(0.10, 0.02, abs(lane - id - 0.5)) * smoothstep(0.0, 0.01, run) * smoothstep(0.045, 0.02, run) * smoothstep(1.35, 1.0, el) * 0.7;
    // the hole: far off, but not so far that it does not shift as one walks
    vec3 to = vec3(cos(Ult.y) * 62.0, 9.5, sin(Ult.y) * 62.0) - Eye, w = normalize(to), sx = normalize(cross(w, vec3(0, 1, 0))), sy = cross(sx, w);
    float ahead = dot(d, w);
    if (ahead > 0.0) {
        vec2 m = vec2(dot(d, sx), dot(d, sy)) / ahead * length(to) / 6.6;
        float r = length(m), an = atan(m.y, m.x);
        vec3 rq = vec3(cos(an + 0.7 / (r + 0.2)) * 3.0, sin(an + 0.7 / (r + 0.2)) * 3.0, r * 1.7 - t * 0.012);
        float tu = fbm(rq), sp = fbm(rq * vec3(3.2, 3.2, 0.9));
        float band = smoothstep(1.0, 1.12, r) * smoothstep(2.05, 1.30, r + 1.1 * (tu - 0.5));
        vec3 ring = mix(vec3(0.05, 0.08, 0.11), vec3(0.95, 0.99, 1.0), smoothstep(0.44, 0.56, tu * 0.45 + sp * 0.60 + 0.10 * smoothstep(1.6, 1.0, r)));
        col = mix(col, ring, band);
        col += vec3(0.55, 0.80, 1.0) * exp(-pow((r - 1.10) / 0.055, 2.0)) * 0.8;
        // the thin blue circle round it, not quite round
        float R = 2.72 + 0.05 * sin(an * 7.0 + t * 0.03) + 0.10 * (noise(vec3(an * 4.0, t * 0.01, 2.0)) - 0.5);
        col += vec3(0.42, 0.72, 0.95) * (exp(-pow((r - R) / 0.045, 2.0)) * 0.75 + exp(-pow((r - R) / 0.25, 2.0)) * 0.12);
        col += vec3(0.10, 0.17, 0.22) * exp(-r * 0.55) * smoothstep(1.0, 1.3, r);
        col *= smoothstep(0.985, 1.03, r);
    }
    return col;
}

// small pale blue lozenges adrift in the air
vec3 lozenges(vec3 d, float t) {
    vec3 col = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float k = float(i), a = k * 2.399 + t * 0.0016 * (1.0 + hash(vec2(k, 1.0))), e = 0.05 + 0.85 * hash(vec2(k, 3.0)) + 0.03 * sin(t * 0.02 + k);
        vec3 c = vec3(cos(a) * cos(e), sin(e), sin(a) * cos(e)), sx = normalize(cross(c, vec3(0, 1, 0))), sy = cross(sx, c);
        if (dot(d, c) < 0.95) continue;
        vec2 q = vec2(dot(d, sx), dot(d, sy)) / (0.0045 + 0.006 * hash(vec2(k, 6.0)));
        col += mix(vec3(0.45, 0.75, 1.0), vec3(1.0), 0.4 * hash(vec2(k, 9.0))) * smoothstep(1.0, 0.75, abs(q.x) + abs(q.y)) * 0.9;
    }
    return col;
}

void main() {
    vec3 ray = DirO + DirX * texCoord0.x + DirY * texCoord0.y, d = normalize(ray);
    float t = Ult.x, depth = 46.0;
    vec3 col;
    if (d.y < 0.0) {
        float s = Eye.y / max(1e-5, -ray.y);
        depth = min(depth, s);
        vec2 at = Eye.xz + ray.xz * s;
        float near = exp(-s * 0.035);
        // the water hardly moves: long slow swells and a tremble that breaks the picture in it
        vec2 bend = vec2(noise(vec3(at * 0.55, t * 0.022)) - 0.5, noise(vec3(at * 0.55 + 9.0, t * 0.022)) - 0.5) * 0.10 * near
                  + vec2(0.0, 1.0) * (noise(vec3(at * vec2(2.2, 2.2), t * 0.04)) - 0.5) * 0.035;
        vec3 r = normalize(vec3(d.x + bend.x, -d.y + abs(bend.y) + 0.004, d.z + bend.x));
        float steep = clamp(-d.y, 0.0, 1.0);
        col = sky(r, t) * mix(0.80, 0.16, pow(steep, 0.55)) + vec3(0.004, 0.007, 0.010);
        col *= smoothstep(-0.0005, -0.012, d.y) * 0.75 + 0.25;
    } else col = sky(d, t) + lozenges(d, t);
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
    gl_FragDepth = clamp(0.5 + 0.5 * (Lens.x * -depth + Lens.y) / depth, 0.0, 1.0);
}
