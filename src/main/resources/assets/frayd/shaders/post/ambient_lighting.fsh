#version 330

uniform sampler2D InSampler;
uniform sampler2D SkySampler;
uniform sampler2D DepthSampler;
uniform sampler2D AvgSampler;

layout(std140) uniform AmbientConfig {
    vec4 Fog;
    vec4 Proj;
    vec4 Tint;
    vec4 Grade;
    vec4 Extra;
};

out vec4 fragColor;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

vec3 keepLuma(vec3 c, float target) {
    float l = luma(c);
    return l > 0.0001 ? c * min(target / l, 1.6) : c;
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec2 size = vec2(textureSize(InSampler, 0));
    vec4 scene = texelFetch(InSampler, pixel, 0);
    vec3 color = scene.rgb;

    if (Fog.x > 0.5) {
        float depth = texelFetch(DepthSampler, pixel, 0).r;
        if (depth < 1.0) {
            float near = Fog.w;
            float far = Proj.x;
            float ndcZ = depth * 2.0 - 1.0;
            float viewZ = 2.0 * near * far / (far + near - ndcZ * (far - near));
            vec2 ndc = gl_FragCoord.xy / size * 2.0 - 1.0;
            float dist = viewZ * length(vec3(ndc.x * Proj.y, ndc.y * Proj.z, 1.0));
            float amount = smoothstep(Fog.y, Fog.z, dist);
            color = mix(color, texelFetch(SkySampler, pixel, 0).rgb, amount);
        }
    }

    float base = luma(color);
    if (Tint.w > 0.0) {
        vec3 tint = Extra.y > 0.5 ? texelFetch(AvgSampler, ivec2(0), 0).rgb : Tint.rgb;
        float peak = max(max(tint.r, tint.g), tint.b);
        if (peak > 0.0001) {
            vec3 tinted = keepLuma(color * (tint / peak), base);
            color = mix(color, tinted, Tint.w);
        }
    }
    if (Grade.x != 0.0) {
        color = keepLuma(color * vec3(1.0 + Grade.x, 1.0, 1.0 - Grade.x), luma(color));
    }
    color = mix(vec3(luma(color)), color, 1.0 + Grade.y);
    color = (color - 0.5) * (1.0 + Grade.z) + 0.5;
    color *= 1.0 + Grade.w;
    if (Extra.x > 0.0) {
        vec2 uv = gl_FragCoord.xy / size - 0.5;
        color *= 1.0 - Extra.x * smoothstep(0.35, 0.95, length(uv) * 1.414);
    }
    fragColor = vec4(clamp(color, 0.0, 1.0), scene.a);
}
