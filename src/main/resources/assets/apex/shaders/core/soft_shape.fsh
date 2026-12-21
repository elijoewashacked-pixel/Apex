#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    // u0 carries the corner radius; u0->u1 remains exactly one unit wide.
    float radius = floor(texCoord0.x + 0.0001);
    float localU = fract(texCoord0.x);

    float width = 1.0 / max(abs(dFdx(texCoord0.x)), 0.00001);
    float height = 1.0 / max(abs(dFdy(texCoord0.y)), 0.00001);
    vec2 size = max(vec2(width, height), vec2(1.0));
    float safeRadius = clamp(radius, 0.0, min(size.x, size.y) * 0.5);

    vec2 p = (vec2(localU, texCoord0.y) - vec2(0.5)) * size;
    vec2 q = abs(p) - size * 0.5 + vec2(safeRadius);
    float distanceToEdge = length(max(q, vec2(0.0)))
                         + min(max(q.x, q.y), 0.0)
                         - safeRadius;

    float antialiasWidth = max(fwidth(distanceToEdge), 0.55);
    float coverage = 1.0 - smoothstep(-antialiasWidth, antialiasWidth, distanceToEdge);
    if (coverage <= 0.001) discard;

    // The bound mask texture is deliberately not sampled; all edge coverage comes
    // from the analytical SDF, avoiding filtering artifacts and backdrop reads.
    fragColor = vec4(vertexColor.rgb, vertexColor.a * coverage);
}
