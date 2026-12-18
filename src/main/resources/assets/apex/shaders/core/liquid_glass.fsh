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

vec3 sampleFrost(vec2 uv, vec2 texel, float reach) {
    vec3 center = texture(Sampler0, uv).rgb;
    vec2 ox = vec2(texel.x * reach, 0.0);
    vec2 oy = vec2(0.0, texel.y * reach);
    return center * 0.40
         + texture(Sampler0, uv + ox).rgb * 0.15
         + texture(Sampler0, uv - ox).rgb * 0.15
         + texture(Sampler0, uv + oy).rgb * 0.15
         + texture(Sampler0, uv - oy).rgb * 0.15;
}

void main() {
    vec2 rectSize = vec2(
        1.0 / max(abs(dFdx(texCoord0.x)), 0.0001),
        1.0 / max(abs(dFdy(texCoord0.y)), 0.0001)
    );
    rectSize = max(rectSize, vec2(1.0));
    vec2 halfSize = rectSize * 0.5;
    vec2 local = (texCoord0 - vec2(0.5)) * rectSize;
    float radius = clamp(min(rectSize.x, rectSize.y) * 0.085, 6.0, 18.0);
    float distanceToEdge = sdRoundRect(local, halfSize, radius);
    float aa = max(fwidth(distanceToEdge), 0.65);
    float mask = 1.0 - smoothstep(-aa, aa, distanceToEdge);
    if (mask <= 0.001) discard;

    vec2 gradient = vec2(dFdx(distanceToEdge), dFdy(distanceToEdge));
    vec2 normal = length(gradient) > 0.0001 ? normalize(gradient) : vec2(0.0, 1.0);
    float insideDepth = max(-distanceToEdge, 0.0);
    float strength = clamp(vertexColor.a, 0.0, 1.0);

    vec2 screenSize = vec2(textureSize(Sampler0, 0));
    vec2 texel = 1.0 / max(screenSize, vec2(1.0));
    vec2 screenUv = gl_FragCoord.xy * texel;
    float rimBand = clamp(min(halfSize.x, halfSize.y) * 0.42, 5.0, 22.0);
    float rim = 1.0 - clamp(insideDepth / rimBand, 0.0, 1.0);
    float lens = rim * rim * rim;

    // Refract the copied scene inward near the rounded edge.
    vec2 refractedUv = clamp(
        screenUv - normal * (lens * rimBand * 0.30 * strength) * texel,
        texel * 0.5, vec2(1.0) - texel * 0.5
    );

    // Five taps add a compact frost layer without a costly fullscreen blur.
    float frostReach = mix(0.9, 3.8, strength);
    vec3 sharp = texture(Sampler0, refractedUv).rgb;
    vec3 color = mix(sharp, sampleFrost(refractedUv, texel, frostReach), 0.44 * strength);

    // Restrained chromatic separation only appears in the lens rim.
    float dispersion = lens * 1.25 * strength;
    vec2 redUv = clamp(refractedUv - normal * texel * dispersion, texel * 0.5, vec2(1.0) - texel * 0.5);
    vec2 blueUv = clamp(refractedUv + normal * texel * dispersion, texel * 0.5, vec2(1.0) - texel * 0.5);
    color.r = mix(color.r, texture(Sampler0, redUv).r, 0.20 * dispersion);
    color.b = mix(color.b, texture(Sampler0, blueUv).b, 0.20 * dispersion);

    float luminance = dot(color, vec3(0.2126, 0.7152, 0.0722));
    color = mix(vec3(luminance), color, 1.08);
    color = mix(color, vec3(0.018, 0.032, 0.052), 0.42 * strength);

    float innerBand = smoothstep(rimBand * 0.22, rimBand * 0.42, insideDepth)
                    * (1.0 - smoothstep(rimBand * 0.58, rimBand * 0.92, insideDepth));
    color *= 1.0 - innerBand * 0.13 * strength;

    vec2 lightDirection = normalize(vec2(-0.58, 0.82));
    float facing = dot(normal, lightDirection);
    float frontGlint = pow(max(facing, 0.0), 3.0) * pow(rim, 2.8);
    float backGlint = pow(max(-facing, 0.0), 3.0) * pow(rim, 3.2);
    color += vec3(1.0) * frontGlint * 0.42 * strength;
    color += vec3(0.82, 0.91, 1.0) * backGlint * 0.17 * strength;

    float hairline = 1.0 - smoothstep(0.0, aa * 1.6, insideDepth);
    color = mix(color, vec3(0.94, 0.985, 1.0),
            hairline * (0.19 + 0.18 * max(facing, 0.0)) * strength);
    float topSheen = 1.0 - smoothstep(-halfSize.y, halfSize.y, local.y);
    color += vec3(1.0) * topSheen * 0.028 * strength;

    fragColor = vec4(clamp(color * vertexColor.rgb, 0.0, 1.0),
                     mask * min(0.985, 0.86 + 0.10 * strength));
}
