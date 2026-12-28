#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;
void main() {
    // Preserve edges and depth cues while walking. The peripheral image falls
    // away into a cold, desaturated echo of the warm central exposure.
    vec2 d = texCoord - vec2(0.5);
    float edge = smoothstep(0.18, 0.69, length(d));
    vec2 shift = d * edge * 5.5 / InSize;
    vec3 face = texture(InSampler, texCoord).rgb;
    vec3 ghost = texture(InSampler, clamp(texCoord - shift, 0.0, 1.0)).rgb;
    vec3 rgb = mix(face, ghost, 0.50 * edge);
    float gray = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 shadows = vec3(0.023, 0.034, 0.049);
    vec3 silver = mix(shadows, vec3(0.90, 0.93, 0.95), smoothstep(0.01, 0.88, gray));
    float grain = fract(sin(dot(floor(texCoord*InSize),vec2(12.9898,78.233))) * 43758.5453) - 0.5;
    fragColor = vec4(silver * (1.0 - 0.58 * edge) + 0.024 * grain, 1.0);
}
