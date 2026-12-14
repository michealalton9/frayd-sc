#version 330

uniform sampler2D InSampler;

layout(std140) uniform HandConfig {
    vec4 OutlineColor;
    vec4 FillColor;
    vec4 TrailColor;
    vec4 Params;
    vec4 Flags;
};

out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(InSampler, 0) - 1;
    float inside = texelFetch(InSampler, pixel, 0).a;
    float near = inside;
    int radius = int(ceil(Params.x));
    for (int x = -radius; x <= radius; x++) {
        near = max(near, texelFetch(InSampler, clamp(pixel + ivec2(x, 0), ivec2(0), last), 0).a);
    }
    fragColor = vec4(inside, 0.0, 0.0, near);
}
