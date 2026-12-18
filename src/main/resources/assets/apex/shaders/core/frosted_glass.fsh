#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

float sdRoundRect(vec2 p, vec2 halfSize, float radius) {
    radius = min(radius, min(halfSize.x, halfSize.y));
    vec2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

// Thirteen taps with a broad, soft kernel. Sampling stays entirely on the GPU.
vec3 broadFrostBlur(vec2 uv, vec2 texel, float radius) {
    vec2 x = vec2(texel.x * radius, 0.0);
    vec2 y = vec2(0.0, texel.y * radius);
    vec2 d0 = vec2(texel.x, texel.y) * radius * 0.7071;
    vec3 color = texture(Sampler0, uv).rgb * 0.12;
    color += (texture(Sampler0, uv + x).rgb + texture(Sampler0, uv - x).rgb
           + texture(Sampler0, uv + y).rgb + texture(Sampler0, uv - y).rgb) * 0.12;
    color += (texture(Sampler0, uv + d0).rgb
           + texture(Sampler0, uv + vec2(d0.x, -d0.y)).rgb
           + texture(Sampler0, uv - d0).rgb
           + texture(Sampler0, uv + vec2(-d0.x, d0.y)).rgb) * 0.08;
    vec2 farX = x * 2.05;
    vec2 farY = y * 2.05;
    color += (texture(Sampler0, uv + farX).rgb + texture(Sampler0, uv - farX).rgb
           + texture(Sampler0, uv + farY).rgb + texture(Sampler0, uv - farY).rgb) * 0.02;
    return color;
}

void main() {
    vec2 rectSize = vec2(
        1.0 / max(abs(dFdx(texCoord0.x)), 0.0001),
        1.0 / max(abs(dFdy(texCoord0.y)), 0.0001)
    );
    rectSize = max(rectSize, vec2(1.0));
    vec2 halfSize = rectSize * 0.5;
    vec2 local = (texCoord0 - vec2(0.5)) * rectSize;
    float radius = clamp(min(rectSize.x, rectSize.y) * 0.085, 6.0, 20.0);
    float edgeDistance = sdRoundRect(local, halfSize, radius);
    float aa = max(fwidth(edgeDistance), 0.7);
    float mask = 1.0 - smoothstep(-aa, aa, edgeDistance);
    if (mask <= 0.001) discard;

    vec2 screenSize = vec2(textureSize(Sampler0, 0));
    vec2 texel = 1.0 / max(screenSize, vec2(1.0));
    vec2 uv = clamp(gl_FragCoord.xy * texel, texel * 0.5, vec2(1.0) - texel * 0.5);
    float strength = clamp(vertexColor.a, 0.0, 1.0);
    float radiusPx = mix(5.5, 19.0, strength);
    vec3 blurred = broadFrostBlur(uv, texel, radiusPx);

    // Stronger milk-glass diffusion: soften scene detail without washing the whole panel white.
    vec3 haze = vec3(0.91, 0.94, 0.98);
    vec3 color = mix(blurred, haze, 0.44);

    float rimWidth = clamp(min(halfSize.x, halfSize.y) * 0.18, 2.0, 9.0);
    float inside = max(-edgeDistance, 0.0);
    float rim = 1.0 - smoothstep(0.0, rimWidth, inside);
    color = mix(color, vec3(1.0), rim * 0.15);
    color = mix(color, vec3(0.58, 0.69, 0.81), rim * 0.065);
    float topSheen = 1.0 - smoothstep(-halfSize.y, halfSize.y, local.y);
    color += vec3(1.0) * topSheen * 0.032;
    float lowerShade = smoothstep(0.18, 1.0, local.y / max(halfSize.y, 1.0));
    color = mix(color, vec3(0.69, 0.78, 0.88), lowerShade * 0.045);

    fragColor = vec4(clamp(color * vertexColor.rgb, 0.0, 1.0), mask * 0.94);
}
