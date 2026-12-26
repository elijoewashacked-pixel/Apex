#version 150

uniform sampler2D CurrentSampler;
uniform sampler2D HistorySampler;

in vec2 texCoord;
in vec2 oneTexel;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 HistorySize;
};

layout(std140) uniform ApexMotionBlurSettings {
    vec4 MotionBlur;
};

out vec4 fragColor;

void main() {
    vec4 currentFrame = texture(CurrentSampler, texCoord);
    vec4 previousFrame = texture(HistorySampler, texCoord);

    // A transparent history target means this is the first frame after a reset.
    float historyValid = step(0.001, previousFrame.a);
    float strength = clamp(MotionBlur.x, 0.0, 0.88) * historyValid;
    vec3 accumulated = mix(currentFrame.rgb, previousFrame.rgb, strength);

    fragColor = vec4(accumulated, 1.0);
}