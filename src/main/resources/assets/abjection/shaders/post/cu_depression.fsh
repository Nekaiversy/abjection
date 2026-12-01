#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D OverlaySampler;

layout(std140) uniform Globals {
    ivec3 CameraBlockPos;
    float GlintAlpha;
    vec3 CameraOffset;
    float GameTime;
    vec2 ScreenSize;
    int MenuBlurRadius;
    int UseRgss;
};

layout(std140) uniform DepressionConfig {
    float Strength;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    float time = GameTime * 6.2831853;
    vec2 drift = sin(time * vec2(317.0, 239.0) + vec2(1.7, 0.0)) * 0.036;
    vec2 overlayUV = texCoord * (0.30 + 0.95 * Strength) + (0.333 - 0.458 * Strength) + drift;
    vec4 overlay = texture(OverlaySampler, clamp(overlayUV, 0.0, 1.0));
    vec3 scene = texture(InSampler, texCoord).rgb;
    scene = mix(scene, overlay.rgb, overlay.a * (1.0 - pow(1.0 - Strength, 3.0)));
    vec3 graded = vec3(dot(scene, vec3(0.98, -0.01, 0.17)), dot(scene, vec3(0.24, 0.79, -0.01)),
                       dot(scene, vec3(0.29, 0.09, 0.66)));
    fragColor = vec4(clamp(mix(scene, graded, 2.0 * Strength), 0.0, 1.0), 1.0);
}
