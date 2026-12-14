#version 330

uniform sampler2D InSampler;
uniform sampler2D PrevSampler;

layout(std140) uniform AmbientConfig {
    vec4 Fog;
    vec4 Proj;
    vec4 Tint;
    vec4 Grade;
    vec4 Extra;
};

out vec4 fragColor;

void main() {
    ivec2 size = textureSize(InSampler, 0);
    vec3 sum = vec3(0.0);
    for (int y = 0; y < 8; y++) {
        for (int x = 0; x < 8; x++) {
            ivec2 at = ivec2((vec2(x, y) + 0.5) / 8.0 * vec2(size));
            sum += texelFetch(InSampler, at, 0).rgb;
        }
    }
    vec3 average = sum / 64.0;
    vec3 previous = texelFetch(PrevSampler, ivec2(0), 0).rgb;
    fragColor = vec4(mix(previous, average, Extra.z), 1.0);
}
