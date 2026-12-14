#version 330

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D HistorySampler;

layout(std140) uniform BlurConfig {
    mat4 InvViewProj;
    mat4 PrevViewProj;
    vec4 CamDelta;
    vec4 Params;
};

out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec2 size = vec2(textureSize(InSampler, 0));
    vec2 uv = gl_FragCoord.xy / size;
    vec4 scene = texture(InSampler, uv);

    if (Params.w > 0.5) {
        vec3 history = texelFetch(HistorySampler, pixel, 0).rgb;
        fragColor = vec4(mix(scene.rgb, history, Params.x), scene.a);
        return;
    }

    float depth = texelFetch(DepthSampler, pixel, 0).r;
    vec4 ndc = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 world = InvViewProj * ndc;
    world /= world.w;
    vec4 previous = PrevViewProj * vec4(world.xyz + CamDelta.xyz * CamDelta.w, 1.0);
    if (previous.w <= 0.0001) {
        fragColor = scene;
        return;
    }
    vec2 velocity = (ndc.xy - previous.xy / previous.w) * 0.5 * Params.x;
    float speed = length(velocity * size / size.y);
    if (speed > Params.z) {
        velocity *= Params.z / speed;
    }
    if (length(velocity * size) < 0.5) {
        fragColor = scene;
        return;
    }
    int samples = int(Params.y);
    vec3 sum = vec3(0.0);
    for (int i = 0; i < samples; i++) {
        float t = float(i) / float(samples - 1) - 0.5;
        sum += texture(InSampler, uv + velocity * t).rgb;
    }
    fragColor = vec4(sum / float(samples), scene.a);
}
