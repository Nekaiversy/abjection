#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform Globals {
    ivec3 CameraBlockPos;
    float GlintAlpha;
    vec3 CameraOffset;
    float GameTime;
    vec2 ScreenSize;
    int MenuBlurRadius;
    int UseRgss;
};

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform VisionConfig {
    vec4 Lens;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 uv = texCoord;
    float edge = smoothstep(0.19, 0.70, length(uv - 0.5));
    if (Lens.x > 0.0) {
        float cell = max(2.0, floor(InSize.y * Lens.x / 720.0));
        vec2 center = (floor(uv * InSize / cell) + 0.5) * cell;
        uv = min(center, InSize - 0.5) / InSize;
    }
    if (Lens.x < 0.0) {
        float time = GameTime * 6.2831853;
        vec2 flow = vec2(sin(time * 237.0 + uv.y * 5.0), cos(time * 173.0 + uv.x * 4.0));
        uv = clamp(uv + flow * (-Lens.x) * (0.35 + edge * 0.65), 0.0, 1.0);
    }
    vec3 color = texture(InSampler, uv).rgb;
    if (Lens.y > 0.0) {
        float radius = (0.35 + edge * 0.65) * Lens.y * InSize.y / 720.0;
        vec2 offset = vec2(radius) / InSize;
        color = color * 0.24 + 0.19 * (
            texture(InSampler, uv + offset).rgb + texture(InSampler, uv - offset).rgb
            + texture(InSampler, uv + vec2(offset.x, -offset.y)).rgb
            + texture(InSampler, uv + vec2(-offset.x, offset.y)).rgb);
    }
    float gray = dot(color, vec3(0.2126, 0.7152, 0.0722));
    if (Lens.z > 0.15) {
        vec2 fringe = (uv - 0.5) * Lens.z * 0.011 * edge;
        color.r = mix(color.r, texture(InSampler, uv + fringe).r, 0.6);
        color.b = mix(color.b, texture(InSampler, uv - fringe).b, 0.6);
    }
    color = mix(color, gray * vec3(0.91, 0.97, 1.04), Lens.z);
    fragColor = vec4(color * (1.0 - Lens.w * edge), 1.0);
}
