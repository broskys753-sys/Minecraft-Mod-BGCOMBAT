#version 150

// 0.235: see gojo_column.fsh. Position = blocks from the foot of the column; Clip = all the matrices at once.
in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 Clip;

out vec2 texCoord0;
out vec4 vertexColor;
out vec3 spot;

void main() {
    gl_Position = Clip * vec4(Position, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
    spot = Position;
}
