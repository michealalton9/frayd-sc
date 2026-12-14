#version 330

uniform sampler2D InSampler;
uniform sampler2D PrevSampler;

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

float noise(vec2 point) {
    return fract(sin(dot(point + Params.z, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(InSampler, 0) - 1;
    vec4 previous = texelFetch(PrevSampler, pixel, 0);
    float alpha = max(previous.a - Params.w * TrailColor.a + (noise(gl_FragCoord.xy) - 0.5) / 255.0, 0.0);
    vec3 rgb = previous.rgb;
    bool inside = texelFetch(InSampler, pixel, 0).r > 0.0;
    if (!inside) {
        float near = 0.0;
        int radius = int(ceil(Params.x));
        for (int y = -radius; y <= radius; y++) {
            float weight = 1.0 - abs(float(y)) / float(radius + 1);
            near = max(near, texelFetch(InSampler, clamp(pixel + ivec2(0, y), ivec2(0), last), 0).a * weight);
        }
        float fresh = near * TrailColor.a;
        if (fresh > alpha) {
            alpha = fresh;
            rgb = Params.y > 0.5 ? hue(Params.z * 0.4) : TrailColor.rgb;
        }
    }
    fragColor = vec4(rgb, alpha);
}
