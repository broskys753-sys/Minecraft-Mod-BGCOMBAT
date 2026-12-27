#version 150

// 0.188: everything of the second ability of Gojo's ultimate, the blue sphere (client/fx/GojoBlueFx): the look of the user's "HandsAnimation.mp4"
// and "Blue.mp4": flat tints with torn edges, as if cut out. colour = (seed, l, kind / 16, strength); Ult = (time in ticks, how white hot it all is, 0, 0). Premultiplied.
// 0 the sphere (three-dimensional), 1 bands (l: 0 pale, 1/3 azure stream, 2/3 black strand, 1 white), 2 the white star, 3 light (l: 0 blue, 1 white), 4 specks, 5 thin black arms round what is born,
// 6 the wave: its rings on the ground (uv.x round it, uv.y across), 7 the wave: its bubble (l: how much one looks along it). Bands: uv.x = along (0 tail, 1 head), uv.y = across.
in vec2 texCoord0;
in vec4 vertexColor;

in vec3 sight;

uniform mat4 ProjMat;
// (time, how white hot, the radius of the sphere in blocks, 0)
uniform vec4 Ult;
// where the eye is, from the middle of the sphere, in its radii; w: 1 = seen from outside, less = from within it
uniform vec4 Eye;

out vec4 fragColor;

const float TAU = 6.2831853;
const vec3 ULTRA = vec3(0.02, 0.07, 0.86), AZURE = vec3(0.04, 0.42, 1.0), CYAN = vec3(0.10, 0.88, 0.98), WHITE = vec3(0.95, 1.0, 1.0);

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

float plain(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float solid(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec2 e = vec2(0, 1);
    return mix(mix(mix(hash3(i), hash3(i + e.yxx), f.x), mix(hash3(i + e.xyx), hash3(i + e.yyx), f.x), f.y),
               mix(mix(hash3(i + e.xxy), hash3(i + e.yxy), f.x), mix(hash3(i + e.xyy), hash3(i + e.yyy), f.x), f.y), f.z);
}

// a hard edge, one pixel soft
float cut(float d) {
    return clamp(d / max(fwidth(d), 1e-4) + 0.5, 0.0, 1.0);
}

vec4 over(vec4 a, vec3 c, float k) {
    return mix(a, vec4(c, 1.0), k);
}

float cloud(vec3 p) {
    return solid(p) * 0.52 + solid(p * 2.1 + 7.3) * 0.28 + solid(p * 4.3 + 3.1) * 0.20;
}

vec3 turned(vec3 n, float a) {
    float c = cos(a), s = sin(a);
    return vec3(n.x * c - n.z * s, n.y, n.x * s + n.z * c);
}

// 0.194 (the user: the purple sphere in place of the blue one, as big as that was, its white core larger, in the blue one's colours, not see-through):
// gojo_purple.fsh's "purple" in azure. The one before it: git tag sfera-blu-prima.
const float CORE = 0.44;

vec4 sphere(float seed, float t) {
    vec3 d = normalize(sight);
    float b = dot(Eye.xyz, d), oo = dot(Eye.xyz, Eye.xyz), h = b * b - oo + 1.0, least = b > 0.0 ? length(Eye.xyz) : sqrt(max(oo - b * b, 0.0));
    float at = max(-b - sqrt(max(h, 0.0)), 0.0), px = max(fwidth(least), 1e-4);
    // its light on the air
    float glow = pow(clamp(1.0 - (least - 0.98) / 0.80, 0.0, 1.0), 2.4) * step(0.98, least);
    vec4 o = vec4(mix(vec3(0.0, 0.35, 1.0), CYAN, glow * 0.6) * glow * 0.80, glow * 0.35);
    if (h > 0.0 && b < 0.0 || oo < 1.0) {
        vec3 n = Eye.xyz + d * at, m = Eye.xyz + d * (-b - 0.5 * sqrt(max(1.0 - least * least, 0.0)));
        float c1 = cloud(turned(n, t * 0.030) * 1.9 + seed * 9.0), c2 = cloud(turned(m, -t * 0.045) * 2.7 + seed * 23.0), c3 = cloud(turned(n, t * 0.018) * 1.6 + 31.0);
        // (its layers are not quite round: the clouds push them about)
        float r = least + (c2 - 0.5) * 0.22 * smoothstep(0.1, 0.5, least);
        vec3 c = mix(vec3(0.12, 0.68, 1.0), vec3(0.09, 0.58, 1.0), smoothstep(0.50, 0.78, r));
        c = mix(c, vec3(0.06, 0.45, 1.0), smoothstep(0.74, 0.98, r));
        // the clouds near the outline
        float out1 = smoothstep(0.52, 0.82, least);
        c = mix(c, vec3(0.03, 0.27, 0.92), smoothstep(0.56, 0.74, c1) * out1 * 0.65);
        c = mix(c, vec3(0.20, 0.86, 1.0), smoothstep(0.55, 0.72, c3) * out1 * 0.55);
        c *= 1.0 - 0.22 * smoothstep(0.46, 0.28, c2) * smoothstep(0.45, 0.72, least);
        c += vec3(0.08, 0.24, 0.14) * smoothstep(0.55, 0.75, c2) * 0.6;
        c *= 0.93 + 0.14 * n.y;
        // the light from its heart
        c = mix(c, vec3(0.36, 0.90, 1.0), pow(clamp(1.0 - (r - CORE) / 0.42, 0.0, 1.0), 1.5) * 0.92);
        c = mix(c, vec3(1.0), smoothstep(CORE + 0.14, CORE - 0.03, r));
        // the stars
        for (int i = 0; i < 2; i++) {
            vec3 q = turned(i == 0 ? n : m, t * (i == 0 ? 0.030 : -0.02)) * (i == 0 ? 13.0 : 17.0), g = floor(q);
            float k = hash3(g + 5.0 * float(i)), far = length(fract(q) - 0.5 - 0.25 * (vec3(k, fract(k * 7.0), fract(k * 13.0)) - 0.5));
            c += vec3(0.85, 1.0, 1.0) * step(0.955, k) * smoothstep(0.26, 0.05, far) * (0.6 + 0.4 * sin(t * 0.5 + k * 90.0));
        }
        float edge = 1.2 * exp(-pow((least - 0.968) / 0.022, 2.0)) + 0.40 * pow(smoothstep(0.84, 0.985, least), 2.0);
        c = mix(c, vec3(0.62, 0.96, 1.0), clamp(edge, 0.0, 1.0));
        o = mix(o, vec4(min(c, vec3(1.0)), 1.0), smoothstep(0.0, px * 1.5, 1.0 - least));
    }
    o = mix(o, vec4(WHITE, 1.0) * o.a, clamp(Ult.y, 0.0, 1.0));
    return o * mix(0.16, 1.0, Eye.w);
}

// 0.188 (the user: "the azure and black ones look too much like Akaza's"): no torn flat strokes for these two. Azure = a stream of light, fine
// threads winding round each other in a soft glow, light running along them to the head; black = a smooth thin strand with an azure sheen at its edges.
vec4 stream(vec2 uv, float seed, float t) {
    float x = uv.x, v = uv.y * 2.0 - 1.0, ends = smoothstep(0.0, 0.40, x) * smoothstep(1.0, 0.86, x), wide = 0.62 * (1.0 - 0.45 * x) * smoothstep(0.0, 0.25, x);
    float glow = 0.0, line = 0.0;
    for (int i = 0; i < 4; i++) {
        float k = float(i), c = sin(x * (4.0 + 1.7 * k) + seed * 40.0 + k * 1.9 - t * 0.16) * wide * (0.45 + 0.18 * k), d = abs(v - c);
        float run = 0.45 + 0.75 * smoothstep(0.35, 0.75, plain(vec2(x * 5.0 - t * 0.42 + k * 7.0, seed * 60.0 + k * 3.0)));
        float thin = i == 0 ? 0.085 : 0.045;
        line += exp(-d * d / (thin * thin)) * run * (i == 0 ? 1.0 : 0.75);
        glow += exp(-d * d / 0.075) * run * 0.42;
    }
    // (nothing left at the edges of the ribbon)
    float in1 = smoothstep(1.0, 0.70, abs(v)) * ends;
    glow = min(glow, 1.0) * in1;
    line = min(line, 1.4) * in1;
    vec3 c = vec3(0.02, 0.38, 1.0) * glow * 0.85 + vec3(0.30, 0.86, 1.0) * line * 0.75 + vec3(0.65, 0.40, 0.25) * line * line * 0.35;
    return vec4(min(c, vec3(1.0)), clamp(glow * 0.42 + line * 0.62, 0.0, 1.0));
}

vec4 strand(vec2 uv, float seed, float t) {
    float x = uv.x, v = uv.y * 2.0 - 1.0, taper = pow(max(0.0, sin(3.14159 * pow(clamp(x, 0.0, 1.0), 1.4))), 0.8), k = 0.0, sheen = 0.0;
    // two of them, one by the head
    for (int i = 0; i < 2; i++) {
        float s = i == 0 ? 1.0 : -1.0, c = s * 0.34 * (1.0 - x) * (1.0 - x) + 0.10 * sin(x * 7.0 + seed * 50.0 + s - t * 0.18), d = abs(v - c), w = (i == 0 ? 0.25 : 0.15) * taper;
        k = max(k, smoothstep(w, w * 0.55, d) * step(0.001, w));
        sheen = max(sheen, exp(-pow(max(d - w, 0.0) / 0.13, 2.0)) * taper);
    }
    float in1 = smoothstep(1.0, 0.75, abs(v));
    vec4 o = vec4(vec3(0.04, 0.42, 1.0) * sheen * 0.75, sheen * 0.40) * in1;
    return mix(o, vec4(0.0, 0.005, 0.03, 1.0), k * 0.97);
}

vec4 band(vec2 uv, float seed, float l, float t) {
    if (l > 0.17 && l < 0.5) return stream(uv, seed, t);
    if (l >= 0.5 && l < 0.84) return strand(uv, seed, t);
    float x = uv.x, v = uv.y * 2.0 - 1.0, side = v < 0.0 ? 3.0 : 11.0;
    // drawn together at both ends, torn along both edges, slit lengthwise towards the tail
    float body = pow(max(0.0, sin(3.14159 * pow(clamp(x, 0.0, 1.0), 1.5))), 0.75);
    float tear = plain(vec2(x * 7.0 + seed * 40.0, side + seed * 9.0)) * 0.6 + plain(vec2(x * 19.0 + seed * 70.0, side + 5.0)) * 0.4;
    float a = cut(body * (0.42 + 0.62 * tear) - abs(v));
    float slit = plain(vec2(x * 4.5 + seed * 30.0, v * 4.2 + seed * 17.0));
    a *= 1.0 - cut(slit - 0.60 - 0.25 * x);
    if (l < 0.17) {
        vec3 c = mix(vec3(0.74, 0.78, 0.84), vec3(0.97, 0.98, 1.0), step(0.45, plain(vec2(x * 5.0 + seed * 11.0, v * 2.0 + 3.0))));
        return vec4(c, 1.0) * a * 0.74;
    }
    return vec4(WHITE, 1.0) * a * 0.92;
}

vec4 star(vec2 uv, float seed, float l) {
    vec2 s = uv * 2.0 - 1.0;
    float r = length(s), a = atan(s.y, s.x) + seed * 9.0;
    float n = plain(vec2(a * 3.5, seed * 50.0)) * 0.55 + plain(vec2(a * 9.0, seed * 90.0)) * 0.45, ray = pow(abs(cos(a * 3.0 + seed * 20.0)), 14.0) * 0.30;
    float b = cut(0.24 + 0.34 * n + ray - r), g = pow(clamp(1.0 - r, 0.0, 1.0), 2.4);
    return over(vec4(vec3(0.55, 0.80, 1.0) * g * 0.8, g * 0.35), vec3(1.0), b);
}

vec4 claws(vec2 uv, float seed, float l, float t) {
    // thin smooth arms winding in, black with an azure sheen; l = how far they have closed
    vec2 s = uv * 2.0 - 1.0;
    float r = length(s), a = atan(s.y, s.x) + 2.6 * log(r + 0.08) - t * 0.17 + seed * 9.0, w = (a / TAU + 4.0) * 4.0, f = abs(fract(w) - 0.5);
    float h = hash(vec2(mod(floor(w), 4.0), floor(seed * 97.0))), out1 = mix(0.95, 0.72, l) * (0.70 + 0.30 * h), in1 = 0.30;
    float along = clamp((r - in1) / (out1 - in1), 0.0, 1.0), wide = 0.17 * sin(3.14159 * pow(along, 0.8));
    float k = smoothstep(wide, wide * 0.5, f) * step(0.004, wide), sheen = exp(-pow(max(f - wide, 0.0) / 0.07, 2.0)) * smoothstep(0.0, 0.05, wide);
    return mix(vec4(vec3(0.04, 0.42, 1.0) * sheen * 0.75, sheen * 0.35), vec4(0.0, 0.005, 0.03, 1.0), k * 0.95);
}

vec4 wave(vec2 uv, float seed, float l, float t) {
    // a line of light at the front, its glow behind it, two weaker ripples following
    float y = uv.y + 0.015 * (plain(vec2(uv.x * 1.3 + seed * 31.0, t * 0.2)) - 0.5);
    float line = exp(-pow((y - 0.93) / 0.022, 2.0)), more = exp(-pow((y - 0.74) / 0.018, 2.0)) * 0.55 + exp(-pow((y - 0.54) / 0.015, 2.0)) * 0.30;
    float glow = pow(clamp(y / 0.93, 0.0, 1.0), 3.5) * smoothstep(1.0, 0.93, y), all = line + more;
    return vec4(min(vec3(0.03, 0.42, 1.0) * glow * 0.65 + vec3(0.60, 0.95, 1.0) * all, vec3(1.0)), clamp(glow * 0.30 + all * 0.70, 0.0, 1.0));
}

vec4 dome(vec2 uv, float seed, float l, float t) {
    // clear air pressed outwards: nearly nothing where one looks through it, light along its outline, faint ripples over it
    float n = plain(uv * vec2(0.9, 1.5) + vec2(seed * 40.0, -t * 0.10)), m = plain(uv * vec2(2.1, 3.2) + vec2(-t * 0.08, seed * 60.0));
    float ripple = pow(1.0 - abs(2.0 * (n * 0.6 + m * 0.4) - 1.0), 7.0) * (0.10 + 0.40 * l), f = l * l * l;
    vec3 c = vec3(0.03, 0.40, 1.0) * (0.08 + 0.75 * l * l) + vec3(0.70, 0.98, 1.0) * (f * f * 0.95 + ripple);
    return vec4(min(c, vec3(1.0)), clamp(0.05 + 0.30 * l * l + 0.55 * f * f + ripple * 0.5, 0.0, 1.0));
}

void main() {
    float seed = floor(vertexColor.r * 255.0 + 0.5) / 255.0, l = vertexColor.g, force = vertexColor.a, t = Ult.x;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec2 uv = texCoord0;
    vec4 o;
    gl_FragDepth = gl_FragCoord.z;
    if (kind == 0) {
        o = sphere(seed * 20.0, t);
        // as deep as the ball really is there (its near side), or the ground would cut the flat card along a straight line;
        // what is right in the core is still drawn over it: hence no nearer than half a radius before the middle
        vec3 d = normalize(sight);
        float b = dot(Eye.xyz, d), h = b * b - dot(Eye.xyz, Eye.xyz) + 1.0, at = -b - min(sqrt(max(h, 0.0)), 0.80);
        if (Eye.w >= 1.0 && at > 0.0) {
            float z = -at * Ult.z / length(sight) / gl_FragCoord.w;
            gl_FragDepth = clamp((ProjMat[2][2] * z + ProjMat[3][2]) / -z * 0.5 + 0.5, 0.0, 1.0);
        }
    }
    else if (kind == 1) o = band(uv, seed, l, t);
    else if (kind == 2) o = star(uv, seed, l);
    else if (kind == 3) {
        float g = pow(clamp(1.0 - length(uv * 2.0 - 1.0), 0.0, 1.0), 2.0);
        o = vec4(mix(vec3(0.03, 0.42, 1.0), vec3(0.85, 0.96, 1.0), l) * g, g * 0.25);
    } else if (kind == 4) {
        float r = length(uv * 2.0 - 1.0), g = pow(clamp(1.0 - r, 0.0, 1.0), 2.0);
        o = over(vec4(vec3(0.2, 0.5, 1.0) * g, g * 0.3), mix(vec3(1.0), vec3(0.35, 0.75, 1.0), l), cut(0.36 - r));
    } else if (kind == 5) o = claws(uv, seed, l, t);
    else if (kind == 6) o = wave(uv, seed, l, t);
    else o = dome(uv, seed, l, t);
    fragColor = o * force;
    if (fragColor.a < 0.002 && max(fragColor.r, max(fragColor.g, fragColor.b)) < 0.002) discard;
}
