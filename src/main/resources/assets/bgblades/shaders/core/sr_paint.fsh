#version 150

// 0.102: the drawings of client/fx/SrPaintFx, their colours already multiplied by their cover (the light round them only adds)
uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, texCoord0) * vertexColor.a;
    c.rgb *= vertexColor.rgb;
    if (c.r + c.g + c.b + c.a < 0.004) discard;
    fragColor = c;
}
