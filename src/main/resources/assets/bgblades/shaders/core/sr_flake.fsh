#version 150

#moj_import <bgblades:sr_light.glsl>

// 0.113: Seiran's snow crystal (client/fx/SrFlakeFx), its shape after the user's picture, its birth after their "Video Project 28", frame by frame
// (Ult.y = the frame of the video, 30 a second): a violet flash with a flare across it (0-1), a white and red one (2-4), red smoke thrown open as a star (2-5)
// that comes apart from the middle (5-15), the crimson lines left behind it (5-17), the hexagons lit, the inner ones, then the outer ones (12-14), their signs
// (17-20), red light welling up (20-25), the lines torn white (26), then all of it blue, splinters of light hanging over it (28-).
// colour = (seed, 0, kind / 16, strength). Kinds: 0 the crystal on the ground (uv = the place, 1 = the tips of its arms), 1 the flash, 2 the flare, 3 the light in the
// air, 4 a splinter (x along it), 5 a little prism standing (y up). Colours go out premultiplied: alpha 0 = pure light.
in vec2 texCoord0;
in vec4 vertexColor;

uniform sampler2D Sampler0;
uniform vec4 Ult;

out vec4 fragColor;

const float DEG = 0.017453293;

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
    return 0.45 * noise(p) + 0.28 * noise(p * 2.1 + 7.0) + 0.17 * noise(p * 4.3 + 19.0) + 0.10 * noise(p * 8.9 + 3.0);
}

float ss(float a, float b, float x) {
    float t = clamp((x - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

float seg(vec2 p, vec2 a, vec2 b) {
    vec2 d = b - a;
    return length(p - a - d * clamp(dot(p - a, d) / dot(d, d), 0.0, 1.0));
}

// a hexagon with a corner along x
float hexagon(vec2 p, float size) {
    p = abs(p);
    return max(p.y, p.x * 0.8660254 + p.y * 0.5) - size * 0.8660254;
}

// the place seen from the nearest of the six long arms (30, 90...) / short arms (0, 60...): x along it
vec2 longArm(vec2 p) {
    float a = abs(mod(atan(p.y, p.x), 60.0 * DEG) - 30.0 * DEG);
    return length(p) * vec2(cos(a), sin(a));
}

vec2 shortArm(vec2 p) {
    float a = abs(mod(atan(p.y, p.x) + 30.0 * DEG, 60.0 * DEG) - 30.0 * DEG);
    return length(p) * vec2(cos(a), sin(a));
}

const float FAR = 0.771, NEAR = 0.461;

// how far from the lines of the crystal (below 0: on one)
float crystal(vec2 p) {
    vec2 q = longArm(p);
    float d = abs(length(p) - 0.072) - 0.012;
    d = min(d, seg(q, vec2(0.080, 0), vec2(FAR - 0.094, 0)) - 0.0140);
    d = min(d, seg(q, vec2(0.384, 0), vec2(0.572, 0.188)) - 0.0080);
    d = min(d, seg(q, vec2(0.513, 0), vec2(0.637, 0.124)) - 0.0080);
    d = min(d, abs(hexagon(q - vec2(FAR, 0), 0.092)) - 0.0068);
    d = min(d, seg(q, vec2(FAR + 0.092, 0), vec2(0.926, 0)) - 0.0060);
    d = min(d, abs(length(q - vec2(0.952, 0)) - 0.026) - 0.0062);
    q = shortArm(p);
    d = min(d, seg(q, vec2(0.080, 0), vec2(NEAR - 0.094, 0)) - 0.0115);
    d = min(d, seg(q, vec2(0.187, 0), vec2(0.260, 0.100)) - 0.0062);
    d = min(d, seg(q, vec2(0.268, 0), vec2(0.312, 0.073)) - 0.0055);
    d = min(d, abs(hexagon(q - vec2(NEAR, 0), 0.092)) - 0.0068);
    d = min(d, seg(q, vec2(NEAR + 0.092, 0), vec2(0.634, 0)) - 0.0060);
    return min(d, abs(length(q - vec2(0.660, 0)) - 0.026) - 0.0062);
}

// the sign in the hexagon p lies in (the hours of a clock, their heads outwards): how deep in its strokes, 0 = the edge
float sign12(vec2 p) {
    float k = floor(mod((90.0 * DEG - atan(p.y, p.x)) / (30.0 * DEG) + 0.5, 12.0)), a = 90.0 * DEG - k * 30.0 * DEG;
    vec2 up = vec2(cos(a), sin(a)), right = vec2(up.y, -up.x), o = p - up * (mod(k, 2.0) < 0.5 ? FAR : NEAR);
    vec2 g = vec2(dot(o, right), dot(o, up)) / 0.061;
    if (max(abs(g.x), abs(g.y)) > 0.98) return -1.0;
    float cell = mod(k + 11.0, 12.0);
    vec2 uv = (vec2(mod(cell, 4.0), floor(cell / 4.0)) + vec2(0.5 + 0.5 * g.x, 0.5 - 0.5 * g.y)) / vec2(4.0, 3.0);
    return textureLod(Sampler0, uv, 0.0).r - 0.5;
}

float redLight(float f) {
    return ss(20.0, 25.0, f) * (1.0 - ss(28.0, 31.0, f));
}

void over(inout vec4 c, vec3 rgb, float a) {
    c = vec4(rgb * a, a) + c * (1.0 - a);
}

vec4 flash(vec2 p, float f) {
    float r = length(p), first = 1.0 - ss(0.4, 1.0, f), second = ss(1.1, 2.0, f) * (1.0 - ss(3.8, 5.0, f));
    vec3 tint = f < 1.1 ? vec3(0.60, 0.16, 1.0) : mix(mix(vec3(1.0, 0.18, 0.36), vec3(1.0, 0.16, 0.10), ss(2.0, 3.0, f)), vec3(1.0, 0.20, 0.0), ss(3.0, 4.0, f));
    float k = max(first, second) + 0.22 * ss(1.4, 0.9, f), fade = ss(1.0, 0.55, r), core = ss(0.62, 0.10, r) * mix(1.0, 0.45, ss(2.5, 4.0, f));
    vec3 c = tint * fade * (0.35 + 0.65 * ss(1.0, 0.25, r)) + vec3(1.0) * core * core;
    return vec4(c * k, 0.75 * k * core);
}

vec4 ground(vec2 p, float f, float seed, float t) {
    float r = length(p), white = ss(25.0, 26.2, f), blue = ss(28.0, 31.0, f), red = redLight(f);
    vec2 s = vec2(seed * 37.0, seed * 91.0);
    // the dark it lies in, the light over the ground
    float haze = fbm(p * 3.0 + s + vec2(0.0, t * 0.01));
    vec3 base = vec3(0.012, 0.004, 0.016) + red * vec3(0.50, 0.0, 0.035) * (1.15 - 0.75 * r) + red * white * vec3(0.35, 0.10, 0.16) * exp(-r * r / 0.12);
    base += blue * (mix(vec3(0.010, 0.050, 0.22), vec3(0.03, 0.22, 0.66), ss(0.35, 0.7, haze)) + vec3(0.20, 0.42, 0.62) * exp(-r * r / 0.05));
    float dark = ss(1.30, 0.62, r + 0.22 * (haze - 0.5)) * ss(0.0, 2.5, f) * mix(0.90, 0.72, blue);
    vec4 c = vec4(base * dark, dark);

    // the lines: they come out of the middle, bits of them first
    float beat = floor(f * 0.5), rough = white * mix(1.0, 0.45, ss(29.0, 34.0, f));
    vec2 w = vec2(noise(p * 17.0 + beat * 13.0 + s), noise(p * 17.0 + beat * 29.0 + 50.0 + s)) - 0.5;
    vec2 q = p + (w * 0.013 + 0.007 * (vec2(noise(p * 47.0 + beat * 3.0), noise(p * 47.0 + 80.0 + beat * 3.0)) - 0.5)) * rough;
    float d = crystal(q), grow = 0.0105 * white * (1.0 - 0.62 * ss(27.5, 32.0, f)) * (0.55 + 0.9 * noise(p * 21.0 + beat * 7.0)), e = d - grow;
    float px = max(fwidth(d), 0.0004);
    float grain = fbm(p * 9.0 + s), front = 0.10 + 0.20 * ss(4.5, 8.0, f) + 0.16 * ss(8.0, 10.2, f) + 0.34 * ss(10.0, 11.6, f) + 0.12 * ss(11.6, 14.0, f) + 0.25 * ss(14.0, 19.0, f);
    float there = ss(front + 0.05, front - 0.05, r + 0.22 * (grain - 0.5)) * ss(4.0, 6.0, f);
    float bits = ss(0.66, 0.74, noise(p * 46.0 + s + floor(f) * 3.0)) * ss(2.5, 4.5, f) * (1.0 - there);
    float on = clamp(0.5 - e / px, 0.0, 1.0);
    vec3 line = mix(vec3(0.70, 0.0, 0.17), vec3(0.95, 0.16, 0.50), ss(20.5, 23.5, f));
    line = mix(line, vec3(0.88, 0.50, 0.94), ss(23.0, 25.0, f)) * mix(mix(0.55, 1.0, ss(0.30, 0.58, fbm(p * 21.0 + s))), 1.0, white);
    vec3 rim = mix(vec3(0.62, 0.70, 1.0), vec3(0.20, 0.78, 1.0), blue);
    line = mix(line, mix(rim, vec3(1.0), ss(-0.001, 0.0045, -e)), white);
    vec3 shine = mix(mix(vec3(0.45, 0.0, 0.10), vec3(0.95, 0.35, 0.60), ss(21.0, 26.0, f)), vec3(0.10, 0.52, 1.0), blue);
    c.rgb += shine * exp(-max(e, 0.0) / 0.020) * there * mix(0.28, 0.42, white) * (1.0 + 0.08 * sin(t * 0.35));
    // drawn over and over with a dry brush: scratches in the white
    float dry = white * ss(0.66, 0.76, noise(vec2(q.x * 33.0 + q.y * 19.0, q.y * 33.0 - q.x * 19.0) + beat * 5.0)) * ss(0.001, -0.004, e);
    line = mix(line, mix(vec3(0.62, 0.45, 0.80), vec3(0.16, 0.55, 0.95), blue), 0.38 * dry);
    // a thin second line drawn round every one, broken
    float twin = clamp(0.5 - (abs(e - 0.0125) - 0.0011) / px, 0.0, 1.0) * ss(mix(0.42, 0.30, white), 0.56, noise(p * 15.0 + beat * 5.0 * white + s));
    twin = max(twin, white * clamp(0.5 - (abs(crystal(p - w * 0.016) - grow - 0.0070) - 0.0012) / px, 0.0, 1.0) * ss(0.48, 0.58, noise(p * 12.0 - beat * 3.0)));
    over(c, mix(line * 0.9, rim, white), twin * there * mix(0.55, 0.85, white));
    over(c, mix(line, vec3(0.62, 0.10, 0.60), 0.6 * (1.0 - there)), on * max(there, bits * 0.8));

    // the hexagons light up, the inner ones, then the outer ones
    float inner = ss(10.8, 12.0, f) * (1.0 - ss(12.2, 15.0, f)), outer = ss(11.8, 13.0, f) * (1.0 - ss(13.2, 16.5, f));
    float fill = inner * ss(0.003, -0.003, hexagon(shortArm(p) - vec2(NEAR, 0), 0.078)) + outer * ss(0.003, -0.003, hexagon(longArm(p) - vec2(FAR, 0), 0.078));
    over(c, vec3(1.0, 0.07, 0.17) * (0.55 + 0.75 * fbm(p * 24.0)), 0.95 * fill);
    // the signs
    float ink = sign12(p + w * 0.004 * rough), ipx = max(fwidth(ink), 0.01);
    if (ipx > 0.5) ipx = 0.05;
    float sg = clamp(0.5 + (ink - 0.02 + 0.10 * white * noise(p * 60.0 + beat)) / ipx, 0.0, 1.0) * ss(16.5, 20.0, f);
    over(c, mix(mix(vec3(0.60, 0.02, 0.10), vec3(1.0, 0.72, 0.86), ss(21.0, 25.0, f)), mix(vec3(1.0), vec3(0.86, 0.98, 1.0), blue), white), sg * mix(0.8, 1.0, white));

    // the smoke: a star of six points, thrown open, then eaten away from the middle
    float smoke = 1.0 - ss(13.0, 18.0, f);
    if (smoke > 0.0) {
        float a = abs(mod(atan(p.y, p.x), 60.0 * DEG) - 30.0 * DEG) / (30.0 * DEG);
        float size = 0.10 + 0.26 * ss(0.5, 2.0, f) + 0.10 * ss(2.0, 3.0, f) + 0.44 * ss(3.0, 4.2, f) + 0.12 * ss(4.0, 7.0, f);
        float star = mix(0.70, 1.14, pow(1.0 - a, 1.5)) * size, puff = fbm(p * 8.0 + s + vec2(0.0, f * 0.05)), wisp = fbm(p * 17.0 - s + f * 0.03);
        float body = ss(1.04, 0.80, r / star + 0.75 * (puff - 0.5) + 0.25 * (wisp - 0.5));
        float gone = -0.35 + 0.55 * ss(3.8, 6.0, f) + 0.30 * ss(6.0, 9.5, f) + 0.30 * ss(9.5, 13.0, f) + 0.45 * ss(13.0, 18.0, f);
        body *= ss(gone - 0.04, gone + 0.12, r + 0.62 * (puff - 0.5) + 0.35 * (wisp - 0.5)) * mix(1.0, ss(0.36, 0.55, 0.5 * puff + 0.5 * wisp), ss(4.0, 7.0, f));
        vec3 rgb = mix(vec3(0.16, 0.0, 0.004), vec3(0.74, 0.012, 0.006), ss(0.30, 0.66, 0.55 * puff + 0.45 * wisp));
        rgb += vec3(1.0, 0.34, 0.02) * exp(-r * r / 0.07) * ss(2.0, 3.6, f) * (1.0 - ss(4.0, 5.2, f));
        over(c, rgb, body * smoke * 0.94);
    }
    // the flash falls on the ground too
    vec4 lit = flash(p / 0.50, f) * 0.85;
    c = lit + c * (1.0 - lit.a);
    return c;
}

vec4 flare(vec2 p, float f) {
    float k = (1.0 - ss(1.2, 2.6, f)), x = 1.0 - abs(p.x), l = x * x * (exp(-abs(p.y) * 22.0 / (0.25 + x)) + 0.35 * exp(-abs(p.y) * 6.0));
    return vec4(mix(vec3(0.62, 0.18, 1.0), vec3(1.0, 0.9, 1.0), clamp(l * 1.3, 0.0, 1.0)) * l * 1.5 * k, 0.0);
}

// the light in the air: red all round while it wells up, then blue off the ground
vec4 light(vec2 p, float f, float t) {
    float r = length(p), red = redLight(f), blue = ss(28.0, 31.0, f) * mix(1.0, 0.45, ss(34.0, 60.0, f));
    float soft = ss(1.0, 0.0, r), low = ss(1.0, -0.45, p.y) * 1.25;
    float beams = 0.75 + 0.5 * noise(vec2(p.x * 9.0, t * 0.05));
    vec3 c = red * soft * vec3(0.62, 0.02, 0.07) + red * ss(25.0, 26.5, f) * soft * soft * vec3(0.40, 0.18, 0.26) + blue * low * beams * vec3(0.12, 0.36, 0.72) * soft;
    return vec4(c, 0.55 * red * soft + 0.12 * blue * low * soft);
}

vec4 splinter(vec2 p, float f) {
    float edge = min(1.0 - abs(p.y) / clamp((1.0 - abs(p.x)) * 5.0, 0.001, 1.0), 1.0);
    if (edge <= 0.0) return vec4(0.0);
    float blue = ss(28.0, 31.0, f), rim = ss(0.55, 0.25, edge) * ss(0.0, 0.12, edge), side = ss(0.0, 0.1, p.y);
    vec3 c = mix(vec3(1.0, 0.82, 0.88), vec3(0.62, 0.93, 1.0), blue) * (0.55 + 0.30 * side) + rim * 0.45;
    float a = 0.50 + 0.45 * rim;
    return vec4(c * a, a);
}

vec4 prism(vec2 p, float f) {
    float x = abs(p.x), bars = ss(0.16, 0.05, abs(x - 0.90)) + ss(0.12, 0.03, abs(x - 0.42)), up = 1.0 - p.y, top = ss(0.10, 0.02, abs(p.y - 0.92));
    float a = clamp(0.25 + 0.75 * bars * up + 0.55 * up * up + top, 0.0, 1.0) * ss(1.0, 0.96, x);
    vec3 c = mix(vec3(1.0, 0.90, 0.94), vec3(0.80, 0.97, 1.0), ss(28.0, 31.0, f));
    return vec4(c * a, a * 0.8);
}

void main() {
    float t = Ult.x, f = Ult.y, seed = vertexColor.r;
    int kind = int(vertexColor.b * 16.0 + 0.5);
    vec4 c = kind == 0 ? ground(texCoord0, f, floor(seed * 255.0 + 0.5) / 255.0, t) : kind == 1 ? flash(texCoord0, f) : kind == 2 ? flare(texCoord0, f) : kind == 3 ? light(texCoord0, f, t)
            : kind == 4 ? splinter(texCoord0, f) : prism(texCoord0, f);
    c *= vertexColor.a;
    if (max(max(c.r, c.g), max(c.b, c.a)) < 0.003) discard;
    fragColor = vec4(lighter(c.rgb), c.a);
}
