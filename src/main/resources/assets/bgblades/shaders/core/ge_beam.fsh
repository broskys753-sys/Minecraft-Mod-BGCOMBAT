#version 150

// 0.241: the beam of Genos' cannon as a solid body (client/fx/GenosBeamFx): for every pixel the line of sight is followed until it meets the beam's own
// surface: a smooth tube of plasma (the user: a laser, not fire), a white core in it, arcs of light and rings running on it. It writes its true depth: what is behind it is hidden, what is
// before it is seen before it. Blocks from the mouth, z = along the beam. Kind 0 (blue = 0) its light on the air, 1 the body. Premultiplied.
in vec2 texCoord0;
in vec4 vertexColor;
in vec3 spot;

uniform mat4 Clip;
// where the eye is; w = seed
uniform vec4 Eye;
// (ticks since it was fired, how long it is, how strong, how wide the mouth is)
uniform vec4 Ult;
// (how hot 0..1, how much of it is seen, 1 = it ends in the open air, its flicker)
uniform vec4 More;

out vec4 fragColor;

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

vec2 turned(vec2 n, float a) {
    float c = cos(a), s = sin(a);
    return vec2(n.x * c - n.y * s, n.x * s + n.y * c);
}

// half its width there (the same as GenosCannonFx.half); it narrows to nothing where it ends in the open air
float wide(float d) {
    d = max(d, 0.0);
    float w = (0.42 * Ult.w + 1.2 * (1.0 - exp(-d / 3.0)) + 0.036 * d) * min(3.0, 0.08 + 0.92 * Ult.z) * More.w;
    // (never quite straight: swells run along it)
    w *= 1.0 + (0.045 * sin(d * 1.15 - Ult.x * 1.9) + 0.030 * sin(d * 2.7 - Ult.x * 3.1 + 1.0)) * smoothstep(0.5, 3.0, d);
    return w * mix(1.0, sqrt(clamp((Ult.y - d) / 7.0, 0.0, 1.0)), More.z);
}

// how fast it widens
float slope(float d) {
    d = max(d, 0.0);
    return (0.40 * exp(-d / 3.0) + 0.036) * min(3.0, 0.08 + 0.92 * Ult.z) * More.w;
}

// how far along the line d from e the tube (some part k of its width) begins; -1 = missed; near = by how many pixels
float meets(vec3 e, vec3 d, float s, float till, float k, float sin1, float fine, out float near) {
    near = 1e9;
    for (int i = 0; i < 40; i++) {
        vec3 p = e + d * s;
        float f = length(p.xy) - wide(p.z) * k;
        near = min(near, f / (s * fine));
        if (f < 0.0015 * s + 0.001) return s;
        s += f / (sin1 + abs(d.z) * (slope(p.z) + 0.14 * wide(p.z)) * k + 0.02);
        if (s > till) return -1.0;
    }
    return s;
}

// thin arcs of light wound round a tube: x = how bright
float arcs(vec3 p, float turns, float runs, float many, float thin) {
    float t = Ult.x;
    vec2 a = turned(p.xy / max(length(p.xy), 1e-4), p.z * turns - t * 0.24);
    vec3 q = vec3(a * many + Eye.w * 9.0, p.z * 0.42 - t * runs);
    q += (grain3(q * 2.7 + 9.0) - 0.5) * 0.50 + (grain3(q * 7.0 + 3.0) - 0.5) * 0.22; // (they flicker and bend like lightning)
    float g = abs(2.0 * grain3(q) - 1.0);
    return smoothstep(thin, thin * 0.3, g) + 0.25 * smoothstep(thin * 3.0, 0.0, g);
}

float deep(vec3 p) {
    vec4 q = Clip * vec4(p, 1.0);
    return clamp(q.z / max(q.w, 1e-4) * 0.5 + 0.5, 0.0, 1.0);
}

void main() {
    if (gl_FrontFacing) discard;
    vec3 e = Eye.xyz, d = normalize(spot - e);
    float t = Ult.x, far = Ult.y, across = max(dot(d.xy, d.xy), 1e-6), b = dot(e.xy, d.xy);
    float fine = max(length(fwidth(d)) * 0.7, 1e-5);
    // the stretch of the line between the two ends
    float dz = abs(d.z) < 1e-5 ? 1e-5 : d.z, za = (-0.1 - e.z) / dz, zb = (far - e.z) / dz, from = max(min(za, zb), 0.0), till = max(za, zb);
    if (till <= from) discard;

    if (vertexColor.b < 0.5) {
        // its light on the air, by how near the line comes to it
        float s = clamp(-b / across, from, till);
        vec3 p = e + d * s;
        float w = wide(p.z), k = clamp(1.0 - (length(p.xy) - w * 0.7) / (w * 1.15 + 0.05), 0.0, 1.0), g = k * k * k * smoothstep(-0.1, 0.6, p.z) * More.y;
        g *= smoothstep(0.3, 1.6, s);
        fragColor = vec4(mix(vec3(1.0, 0.26, 0.03), vec3(1.0, 0.56, 0.12), g) * g * 0.75, g * 0.22);
        gl_FragDepth = deep(p);
        if (g < 0.004) discard;
        return;
    }

    // only where it can be: within its largest radius
    float most = wide(far * (1.0 - 0.12 * More.z)) * 1.16 + 0.05, h = b * b - across * (dot(e.xy, e.xy) - most * most);
    if (h <= 0.0) discard;
    h = sqrt(h);
    from = max(from, (-b - h) / across);
    till = min(till, (-b + h) / across);
    if (till <= from) discard;

    float sin1 = max(sqrt(across), 0.001), near, s0 = max(from, 0.02);
    vec3 at = e + d * max(s0, 0.3);
    bool within = from <= 0.0 && length(at.xy) < wide(at.z);
    float s = within ? min(till, 0.35 + 0.6 * max(till, 0.0)) : meets(e, d, s0, till, 1.0, sin1, fine, near);
    float a = 1.0;
    if (s < 0.0) {
        a = clamp(1.0 - near, 0.0, 1.0); // (a soft edge, one pixel wide)
        if (a <= 0.01) discard;
        s = clamp(-b / across, from, till);
    }
    vec3 p = e + d * s;
    float w = max(wide(p.z), 0.02);
    // where the line comes nearest to the axis, in widths: 0 = through its heart, 1 = along its edge
    float mid = clamp(-b / across, s, max(till, s));
    vec3 pm = e + d * mid;
    float least = clamp(length(pm.xy) / max(wide(pm.z), 0.02), 0.0, 1.0);
    float wave = 0.5 + 0.5 * sin(pm.z * 0.55 - t * 1.6), hum = 0.02 * sin(t * 3.7) + 0.03 * More.x;

    // the plasma: amber, deeper towards its sides, in slow clouds that stream along it
    float cl = grain3(vec3(turned(p.xy / w, p.z * 0.16 - t * 0.12) * 1.8, p.z * 0.22 - t * 0.75));
    vec3 c = mix(vec3(1.0, 0.70, 0.12), vec3(1.0, 0.36, 0.03), smoothstep(0.50, 0.95, least + (cl - 0.5) * 0.30));
    // a second wall farther in: seen through the first, it slides against it
    float n2, s2 = within ? -1.0 : meets(e, d, s, till, 0.80, sin1, fine, n2);
    if (s2 > 0.0) c = mix(c, vec3(1.0, 0.86, 0.34), clamp(arcs(e + d * s2, -0.34, 0.62, 1.9, 0.06), 0.0, 1.0) * 0.75);
    // the core: a white bar with a sharp edge, light round it
    float core = 0.43 + 0.05 * wave + hum, px = fwidth(least) + 0.012;
    c = mix(c, vec3(1.0, 0.90, 0.42), smoothstep(core + 0.20, core, least));
    float white = smoothstep(core + px, core - px, least);
    c = mix(c, vec3(1.0, 1.0, 0.95), white);
    // on the outer wall: arcs, and rings that race away from the mouth (they show how round it is)
    float arc = clamp(arcs(p, 0.46, 0.95, 1.7, 0.045), 0.0, 1.0);
    c = mix(c, mix(vec3(1.0, 0.98, 0.82), vec3(1.0, 0.66, 0.12), white), arc * mix(0.95, 0.60, white));
    float run = fract((p.z - t * 2.3) / 6.0), ring = smoothstep(0.80, 0.985, run) * (1.0 - smoothstep(0.985, 1.0, run));
    c = mix(c, mix(vec3(1.0, 0.94, 0.62), vec3(1.0, 0.76, 0.22), white), ring * 0.70);
    // it is round: a little darker below, a gleam along the shoulder turned to the light, a thin bright rim
    float high = p.y / w;
    c *= mix(1.0, 0.80 + 0.20 * smoothstep(-0.9, 0.5, high), 1.0 - white);
    c = mix(c, vec3(1.0, 0.80, 0.34), smoothstep(0.90, 0.97, least) * 0.85);
    a *= More.y;
    if (within) a *= 0.45;
    else a *= smoothstep(0.25, 0.9, s); // (gone before it reaches the eye)
    fragColor = vec4(c * a, a);
    gl_FragDepth = deep(p);
}
