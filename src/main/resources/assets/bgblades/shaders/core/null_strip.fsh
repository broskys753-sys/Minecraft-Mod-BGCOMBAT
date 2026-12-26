#version 150

// 0.146: the strip that crosses the screen as Null calls up his domain (client/fx/NullVoidFx), after the user's first video. texCoord0 = the screen, 0..1 (y up);
// Sampler0 = Null, as large as the screen; Ult = ticks since it began, width / height of the screen, ticks it lasts, height of the screen in points.
in vec2 texCoord0;
in vec4 vertexColor;

uniform sampler2D Sampler0;
uniform vec4 Ult;

out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    // (0.151: slopes, not heights, at the corners: with heights every speck was a small square)
    vec2 i = floor(p), f = fract(p), u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    vec4 a = vec4(hash(i), hash(i + vec2(1, 0)), hash(i + vec2(0, 1)), hash(i + vec2(1, 1))) * 6.2831853;
    float x0 = mix(dot(vec2(cos(a.x), sin(a.x)), f), dot(vec2(cos(a.y), sin(a.y)), f - vec2(1, 0)), u.x), x1 = mix(dot(vec2(cos(a.z), sin(a.z)), f - vec2(0, 1)), dot(vec2(cos(a.w), sin(a.w)), f - vec2(1, 1)), u.x);
    return clamp(0.5 + 0.78 * mix(x0, x1, u.y), 0.0, 1.0);
}

float fbm(vec2 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        s += a * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 7.3;
        a *= 0.5;
    }
    return s;
}

void main() {
    float f = Ult.x * 1.5, end = Ult.z * 1.5, asp = Ult.y;
    vec2 p = vec2((texCoord0.x - 0.5) * asp, texCoord0.y);
    // along it, across it (its middle: a third of the way down, rising by seven degrees to the right)
    const vec2 on = vec2(0.99232, 0.12370);
    vec2 q = p - vec2(0.0, 0.665 - 0.125 * (1.0 - smoothstep(1.5, 9.0, f)));
    float x = dot(q, on), y = dot(q, vec2(-on.y, on.x));
    float open = 0.07 + 0.11 * smoothstep(2.0, 6.5, f), shut = smoothstep(end - 4.5, end, f);
    open *= 1.0 - shut;
    float mid = 0.05 * shut, come = smoothstep(0.0, 0.8, f), d = open - abs(y - mid);
    // (it shoots in from the left)
    float px = 1.0 / Ult.w, cover = smoothstep(-0.012 - px, -0.012 + px, d); // (px = one point of the screen)
    if (cover <= 0.0 || x > -asp * 0.55 + asp * 1.2 * come || open < 0.002) discard;
    vec3 col = vec3(1.0);
    if (d > -px) {
        float deep = smoothstep(2.4, 3.6, f), slow = f * 0.0035;
        // the deep, as in the video: a black hole behind his head, light wound round it in fine arcs, navy cloud, a white moon and a white torn cloud on the left.
        // u = across the screen 0..1, y = up from the strip's middle (1 = the screen's height)
        float u = x / asp + 0.5;
        vec2 c = vec2((u - 0.47) * 1.78 - 0.01, y - 0.045);
        float r = length(c), an = abs(atan(c.y, c.x)), cloud = fbm(vec2(x * 3.0 + slow, y * 4.0) + 4.0), fine = noise(vec2(r * 95.0, an * 2.2 + slow * 4.0)) * 0.55 + noise(vec2(r * 38.0, an * 1.5 - slow * 3.0)) * 0.6;
        float mist = fbm(vec2(an * 2.4, r * 5.0) + slow);
        col = mix(vec3(0.012, 0.022, 0.065), vec3(0.17, 0.26, 0.43), smoothstep(0.30, 0.75, cloud));
        col += vec3(0.10, 0.16, 0.30) * smoothstep(0.45, 0.80, fbm(vec2(x, y) * 8.0 + 9.0));
        float arcs = exp(-pow((r - 0.37) / 0.13, 2.0));
        col += arcs * (vec3(0.40, 0.54, 0.68) * (0.35 + 1.1 * mist) + vec3(0.62, 0.72, 0.78) * smoothstep(0.35, 1.1, fine) * (0.5 + mist));
        col += vec3(0.75, 0.92, 1.0) * exp(-pow((r - 0.40) / 0.035, 2.0)) * smoothstep(0.35, 0.8, mist) * 0.6;
        col += vec3(0.55, 0.65, 0.85) * exp(-pow((r - 0.235) / 0.03, 2.0)) * (0.3 + 0.6 * mist);
        col *= smoothstep(0.185, 0.215, r) * mix(1.0, 0.25, smoothstep(0.80, 1.0, u));
        vec2 k = vec2(x, y);
        float tear = 1.35 * (fbm(k * 11.0 + 2.0) - 0.48) + 0.50 * (fbm(k * 31.0) - 0.48);
        // the moon and its two drops
        vec2 m = (k - vec2((0.091 - 0.5) * asp, 0.045)) * vec2(1.0, 0.86);
        float white = 0.046 - length(m) + 0.018 * (noise(k * 38.0) - 0.5);
        white = max(white, 0.013 - length(k - vec2((0.133 - 0.5) * asp, 0.105)));
        white = max(white, 0.009 - length(k - vec2((0.130 - 0.5) * asp, 0.080)));
        // the torn cloud, and the bank along the lower edge that it runs into
        vec2 g = (k - vec2((0.272 - 0.5) * asp, -0.055)) / vec2(0.150, 0.125);
        white = max(white, 0.10 * (1.0 - length(g)) + 0.24 * tear);
        float bank = -0.118 - y + 0.035 * sin(x * 9.0 + 1.0);
        white = max(white, min(bank, (0.33 - u) * 0.5) + 0.24 * tear);
        vec2 lump = (k - vec2((0.082 - 0.5) * asp, -0.155)) / vec2(0.055, 0.040);
        white = min(white, 0.05 * (length(lump) - 1.0) + 0.14 * tear);
        // (light round what is torn, as soft as in the video)
        col += vec3(0.30, 0.44, 0.66) * exp(min(0.0, white) * 34.0) * 0.75 * smoothstep(0.20, 0.29, r);
        col = mix(col, vec3(0.62, 0.78, 0.98), 0.55 * smoothstep(-0.018, 0.0, white));
        col = mix(col, vec3(0.99, 1.0, 1.0), smoothstep(-0.003, 0.012, white));
        vec4 him = texture(Sampler0, texCoord0);
        // (at the very start he is a dark shape in the white)
        col = mix(mix(vec3(1.0), col, deep), him.rgb / max(him.a, 1e-3) * mix(0.12, 1.0, deep), him.a);
        col = mix(col, vec3(0.01), smoothstep(0.0055 + px, 0.0055 - px, d));
        col = mix(vec3(1.0), col, smoothstep(-px, px, d));
    }
    fragColor = vec4(col, 1.0) * cover;
}
