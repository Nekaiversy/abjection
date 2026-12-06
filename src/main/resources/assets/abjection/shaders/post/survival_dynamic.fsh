#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform VisionConfig {
    vec4 Lens;
    vec4 Air;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 sampleDynamic(vec2 uv, float cell, float amount) {
    vec2 lowerCell = vec2(floor(cell));
    vec2 upperCell = lowerCell + 1.0;
    vec2 lowerUv = min((floor(uv * InSize / lowerCell) + 0.5) * lowerCell, InSize - 0.5) / InSize;
    vec2 upperUv = min((floor(uv * InSize / upperCell) + 0.5) * upperCell, InSize - 0.5) / InSize;
    vec3 pixels = mix(texture(InSampler, lowerUv).rgb, texture(InSampler, upperUv).rgb, fract(cell));
    return mix(texture(InSampler, uv).rgb, pixels, amount);
}

void main() {
    vec2 uv = texCoord;
    float edge = smoothstep(0.19, 0.70, length(uv - 0.5));
    float phase = clamp(-Lens.w - 1.0, 0.0, 1.0);
    float breathPulse = smoothstep(0.0, 0.18, phase) * (1.0 - smoothstep(0.78, 1.0, phase));
    float pixelScale = max(Lens.x, 2.0) * (1.0 + breathPulse * 0.05);
    // Crossfade adjacent grids, retaining the existing continuous breath lens.
    float cell = max(2.0, InSize.y * pixelScale / 720.0);
    float amount = clamp(Lens.y, 0.0, 1.0);
    float blur = max(Lens.z, 0.0) * (1.0 + breathPulse * 0.08);
    vec2 offset = vec2((0.35 + edge * 0.65) * blur) / InSize;
    vec3 color = sampleDynamic(uv, cell, amount);
    if (blur > 0.001) {
        color = color * 0.24 + 0.19 * (
            sampleDynamic(uv + offset, cell, amount) + sampleDynamic(uv - offset, cell, amount)
            + sampleDynamic(uv + vec2(offset.x, -offset.y), cell, amount)
            + sampleDynamic(uv + vec2(-offset.x, offset.y), cell, amount));
    }
    // At zero air the outer edge is black; the central view stays readable.
    float airEdge = smoothstep(0.30, 1.0, length((uv - 0.5) * 2.0));
    fragColor = vec4(color * (1.0 - clamp(Air.x, 0.0, 1.0) * airEdge), 1.0);
}
