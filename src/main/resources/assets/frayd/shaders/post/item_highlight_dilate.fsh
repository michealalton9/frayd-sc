#version 330

// ItemLocator's highlight, pass 1 of 2. InSampler is the item mask (alpha > 0 where a found item is). Writes whether
// this pixel is on an item (r) and whether any item pixel is within Radius horizontally (a).

uniform sampler2D InSampler;

layout(std140) uniform HighlightConfig {
    vec4 Color;
    float Radius;
    float Fill;
};

out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(InSampler, 0) - 1;
    float inside = texelFetch(InSampler, pixel, 0).a;
    float near = inside;
    int radius = int(ceil(Radius));
    for (int x = -radius; x <= radius; x++) {
        near = max(near, texelFetch(InSampler, clamp(pixel + ivec2(x, 0), ivec2(0), last), 0).a);
    }
    fragColor = vec4(inside, 0.0, 0.0, near);
}
