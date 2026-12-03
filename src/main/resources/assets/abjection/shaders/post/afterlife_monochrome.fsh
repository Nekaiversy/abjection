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
    float pixelSize=max(2.0,floor(InSize.y*5.0/720.0));
    vec2 pixelCenter=floor(texCoord*InSize/pixelSize)*pixelSize+vec2(pixelSize*0.5);
    pixelCenter=min(pixelCenter,InSize-vec2(0.5));
    vec3 color=texture(InSampler,pixelCenter/InSize).rgb;
    float gray=dot(color,vec3(0.2126,0.7152,0.0722));
    float edge=clamp(1.0-length(texCoord-vec2(0.5))*0.60,0.45,1.0);
    fragColor=vec4(vec3(gray*0.82*edge),1.0);
}
