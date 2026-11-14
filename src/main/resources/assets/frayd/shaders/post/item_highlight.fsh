#version 330

// ItemLocator's highlight, pass 2 of 2, blended over the world. InSampler is pass 1's output. Fill draws the items'
// solid silhouettes; otherwise only the ring of pixels within Radius of an item (vertically too) but not on it, so
// the outline hugs the item's real shape.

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
    bool inside = texelFetch(InSampler, pixel, 0).r > 0.0;
    if (Fill > 0.5) {
        if (!inside) {
            discard;
        }
        fragColor = Color;
        return;
    }
    if (inside) {
        discard;
    }
    float near = 0.0;
    int radius = int(ceil(Radius));
    for (int y = -radius; y <= radius; y++) {
        near = max(near, texelFetch(InSampler, clamp(pixel + ivec2(0, y), ivec2(0), last), 0).a);
    }
    if (near <= 0.0) {
        discard;
    }
    fragColor = Color;
}
