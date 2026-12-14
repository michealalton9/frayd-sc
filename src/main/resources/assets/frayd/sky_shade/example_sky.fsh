float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

float clouds(vec2 p) {
    float total = 0.0;
    float amplitude = 0.5;
    for (int i = 0; i < 5; i++) {
        total += noise(p) * amplitude;
        p *= 2.0;
        amplitude *= 0.5;
    }
    return total;
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    float height = iDirection.y;
    vec3 top = vec3(0.10, 0.18, 0.45);
    vec3 horizon = vec3(0.85, 0.45, 0.55);
    vec3 below = vec3(0.05, 0.04, 0.10);
    vec3 color = height > 0.0 ? mix(horizon, top, pow(height, 0.6)) : mix(horizon, below, pow(-height, 0.5));
    if (height > 0.0) {
        vec2 sky = iDirection.xz / (iDirection.y + 0.2) * 1.5 + vec2(iTime * 0.03, 0.0);
        float cover = smoothstep(0.45, 0.8, clouds(sky));
        color = mix(color, vec3(1.0, 0.92, 0.95), cover * smoothstep(0.0, 0.25, height));
    }
    fragColor = vec4(color, 1.0);
}
