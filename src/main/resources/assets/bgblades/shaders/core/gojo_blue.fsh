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

// 0.188 (the user: "the sphere must be three-dimensional", then "the white core and the azure must both be plain to see, with a Fresnel shader"):
// no drawing on a card: the line of sight is followed through it. A full white core; a clear azure ball round it, see-through in the middle and
// lighting up towards its outline (Fresnel); torn bands on shells one inside the other, each turning by itself, near side and far side.
const int SHELLS = 4;
const vec3 LAMP = vec3(0.42, 0.80, 0.43);
const vec3 AXIS = vec3(0.30, 0.93, -0.21);

float shellSize(int i) {
    return i == 0 ? 0.985 : i == 1 ? 0.90 : i == 2 ? 0.80 : 0.70;
}

// how far the shell is there in this direction: above 0 = it is
float torn(vec3 n, int i, float seed, float t) {
    float k = float(i), high = dot(n, AXIS), g = 1.9 * high * (1.0 + 0.2 * k) - t * (0.10 + 0.035 * k) + k * 2.1;
    vec3 u = normalize(cross(AXIS, vec3(0.0, 0.0, 1.0))), w = cross(AXIS, u);
    float x = dot(n, u), z = dot(n, w), c = cos(g), s = sin(g);
    // long along the way it turns, narrow across it
    vec3 q = vec3((x * c - z * s) * 1.7, high * 4.2, (x * s + z * c) * 1.7) + seed + k * 13.0;
    float f = solid(q) * 0.66 + solid(q * 2.3 + t * 0.03) * 0.34;
    return f - (i == 0 ? 0.62 : i == 1 ? 0.56 : i == 2 ? 0.56 : 0.60);
}

vec4 shell(vec3 o, vec3 d, float at, int i, bool near, float seed, float t, float px) {
    float size = shellSize(i);
    vec3 n = (o + d * at) / size;
    float f = torn(n, i, seed, t), slant = abs(dot(n, d)), soft = 0.012 + px * 3.0 / (0.15 + slant);
    float a = smoothstep(-soft, soft, f) * smoothstep(0.0, 0.10, slant);
    if (a < 0.004) return vec4(0.0);
    vec3 c = i == 0 ? vec3(0.02, 0.24, 1.0) : i == 1 ? vec3(0.04, 0.44, 1.0) : i == 2 ? vec3(0.10, 0.70, 1.0) : vec3(0.50, 0.95, 1.0);
    if (near) {
        float lit = dot(n, LAMP) * 0.5 + 0.5, shade = 1.0;
        // the shadow of the shell above it
        if (i > 0) shade = 1.0 - 0.25 * smoothstep(-0.02, 0.05, torn(normalize(n * size + LAMP * 0.20), i - 1, seed, t));
        c *= mix((0.55 + 0.60 * lit * lit) * shade * (0.75 + 0.25 * slant), 1.0, i == 0 ? 0.0 : 0.16 * float(i));
        // lit through from within, most where the core is right behind it
        c += vec3(0.02, 0.30, 0.42) * pow(slant, 5.0) * (0.35 + 0.35 * float(i));
        // the thickness of its torn edge catches the light of the core
        c = mix(c, mix(CYAN, WHITE, 0.35 + 0.2 * float(i)), (1.0 - smoothstep(0.012, 0.045, f)) * 0.75);
    } else c = mix(c * 0.55, CYAN * 0.8, 0.25 * float(i) / 3.0);
    return vec4(c, 1.0) * a * (near ? 0.97 : 0.85);
}

vec4 sphere(float seed, float t) {
    vec3 o = Eye.xyz, d = normalize(sight);
    float b = dot(o, d), oo = dot(o, o), least = sqrt(max(oo - b * b, 0.0)), px = fwidth(least), inside = 1.0 - Eye.w;
    if (b > 0.0) least = length(o);
    // the bands draw aside before the core, so that it is always plain to see
    float r = 0.50, aside = mix(0.16, 1.0, smoothstep(r - 0.12, r + 0.16, least)) * smoothstep(0.99, 0.86, least);
    vec4 sum = vec4(0.0);
    // Fresnel, on the ball's own surface: nothing where one looks straight at it, all where one looks along it
    float hs = b * b - oo + 1.0;
    vec3 rim = vec3(0.0);
    if (hs > 0.0) {
        float at = -b - sqrt(hs);
        if (at <= 0.0) at = -b + sqrt(hs);
        vec3 n = o + d * at;
        float f = pow(1.0 - clamp(abs(dot(n, d)), 0.0, 1.0), 1.6), up = 0.80 + 0.30 * dot(n, LAMP);
        rim = mix(vec3(0.04, 0.55, 1.0), vec3(0.85, 1.0, 1.0), f * f) * f * up * 1.25;
        sum = vec4(rim, f * 0.70) * smoothstep(0.0, px * 3.0 + 0.001, 1.0 - least) * Eye.w;
    }
    for (int i = 0; i < SHELLS; i++) {
        float h = b * b - oo + shellSize(i) * shellSize(i);
        if (h <= 0.0) continue;
        float at = -b - sqrt(h);
        if (at > 0.05) sum += shell(o, d, at, i, true, seed, t, px) * aside * (1.0 - sum.a);
    }
    // the azure in between: the thicker the longer the way through it, brighter towards the core
    float hc = b * b - oo + r * r;
    bool core = hc > 0.0 && -b - sqrt(max(hc, 0.0)) > 0.0;
    float way = hs <= 0.0 ? 0.0 : (core ? -b - sqrt(hc) : -b + sqrt(hs)) - max(0.0, -b - sqrt(hs));
    float thick = 1.0 - exp(-max(way, 0.0) * mix(core ? 0.35 : 1.5, 0.0, inside)), warm = pow(clamp(1.0 - (least - r) / 0.50, 0.0, 1.0), 1.4);
    sum += vec4(mix(vec3(0.02, 0.36, 1.0), vec3(0.45, 0.95, 1.0), warm), 1.0) * thick * (1.0 - sum.a);
    if (core) {
        vec3 n = (o + d * (-b - sqrt(hc))) / r;
        float slant = -dot(n, d), curl = solid(n * 3.0 + vec3(0.0, t * 0.05, t * 0.08) + seed);
        // white, a ball as well: azure only at its very edge
        vec3 c = mix(vec3(0.42, 0.90, 1.0), vec3(1.0), smoothstep(0.05, 0.50, slant + 0.25 * (curl - 0.5)));
        sum += vec4(c, 1.0) * smoothstep(0.0, 0.10, slant) * (1.0 - sum.a);
    }
    for (int i = SHELLS - 1; i >= 0; i--) {
        float h = b * b - oo + shellSize(i) * shellSize(i);
        if (h <= 0.0) continue;
        float at = -b + sqrt(h);
        if (at > 0.05) sum += shell(o, d, at, i, false, seed, t, px) * (1.0 - sum.a);
    }
    // the core outshines what lies before it, and the air round the ball
    float heart = pow(clamp(1.0 - least / 0.72, 0.0, 1.0), 0.8) * Eye.w;
    sum.rgb = mix(sum.rgb, vec3(sum.a), heart * 0.75);
    float glow = pow(clamp(1.0 - (least - 0.85) / 0.95, 0.0, 1.0), 2.4) * Eye.w;
    sum += vec4(mix(vec3(0.0, 0.35, 1.0), CYAN, glow * 0.6) * glow * 0.80, glow * 0.35) * (1.0 - sum.a);
    sum = mix(sum, vec4(WHITE, 1.0) * sum.a, clamp(Ult.y, 0.0, 1.0));
    return sum * mix(0.16, 1.0, Eye.w);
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
