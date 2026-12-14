#version 330

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform GroundFogConfig {
    vec4 Proj;
    vec4 Ray;
    vec4 Density;
    vec4 FogColor;
    vec4 Extra;
};

out vec4 fragColor;

float layer(float h) {
    return exp(-Density.y * max(h, -Extra.y));
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec2 size = vec2(textureSize(InSampler, 0));
    vec4 scene = texelFetch(InSampler, pixel, 0);
    float depth = texelFetch(DepthSampler, pixel, 0).r;
    vec2 ndc = gl_FragCoord.xy / size * 2.0 - 1.0;
    float stretch = length(vec3(ndc.x * Proj.z, ndc.y * Proj.w, 1.0));
    float viewZ;
    if (depth < 1.0) {
        float near = Proj.x;
        float far = Proj.y;
        float ndcZ = depth * 2.0 - 1.0;
        viewZ = 2.0 * near * far / (far + near - ndcZ * (far - near));
    } else if (Extra.x > 0.5) {
        viewZ = Density.w / stretch;
    } else {
        fragColor = scene;
        return;
    }
    float dist = viewZ * stretch;
    float clear = Density.z;
    if (dist <= clear) {
        fragColor = scene;
        return;
    }
    float slope = Ray.x + ndc.x * Ray.y + ndc.y * Ray.z;
    float start = Ray.w + viewZ * slope * (clear / dist);
    float end = Ray.w + viewZ * slope;
    float sum = 0.0;
    for (int i = 0; i < 8; i++) {
        sum += layer(mix(start, end, (float(i) + 0.5) / 8.0));
    }
    float depthAmount = Density.x * (dist - clear) * sum / 8.0;
    float amount = (1.0 - exp(-depthAmount)) * FogColor.w;
    fragColor = vec4(mix(scene.rgb, FogColor.rgb, clamp(amount, 0.0, 1.0)), scene.a);
}
