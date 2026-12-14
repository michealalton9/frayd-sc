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

vec3 hue(float h) {
    return clamp(abs(mod(fract(h) * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0);
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 size = textureSize(InSampler, 0);
    ivec2 last = size - 1;
    bool inside = texelFetch(InSampler, pixel, 0).r > 0.0;
    if (inside) {
        if (Flags.y < 0.5) {
            fragColor = vec4(0.0);
            return;
        }
        vec4 color = FillColor;
        if (Params.y > 0.5) {
            vec2 uv = gl_FragCoord.xy / vec2(size);
            color.rgb = hue((uv.x - uv.y) * 1.5 - Params.z * 0.6);
        }
        fragColor = color;
        return;
    }
    if (Flags.x < 0.5) {
        fragColor = vec4(0.0);
        return;
    }
    float near = 0.0;
    int radius = int(ceil(Params.x));
    for (int y = -radius; y <= radius; y++) {
        near = max(near, texelFetch(InSampler, clamp(pixel + ivec2(0, y), ivec2(0), last), 0).a);
    }
    if (near <= 0.0) {
        fragColor = vec4(0.0);
        return;
    }
    vec4 color = OutlineColor;
    if (Params.y > 0.5) {
        color.rgb = hue(Params.z * 0.4);
    }
    fragColor = color;
}
