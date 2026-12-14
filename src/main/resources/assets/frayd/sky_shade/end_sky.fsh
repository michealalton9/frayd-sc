float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float a = mix(hash13(i), hash13(i + vec3(1.0, 0.0, 0.0)), u.x);
    float b = mix(hash13(i + vec3(0.0, 1.0, 0.0)), hash13(i + vec3(1.0, 1.0, 0.0)), u.x);
    float c = mix(hash13(i + vec3(0.0, 0.0, 1.0)), hash13(i + vec3(1.0, 0.0, 1.0)), u.x);
    float d = mix(hash13(i + vec3(0.0, 1.0, 1.0)), hash13(i + vec3(1.0, 1.0, 1.0)), u.x);
    return mix(mix(a, b, u.y), mix(c, d, u.y), u.z);
}

float fbm(vec3 p) {
    float total = 0.0;
    float amplitude = 0.5;
    for (int i = 0; i < 6; i++) {
        total += noise(p) * amplitude;
        p = p * 2.03 + vec3(1.7, 9.2, 4.1);
        amplitude *= 0.5;
    }
    return total;
}

vec3 spin(vec3 d, float angle) {
    float c = cos(angle);
    float s = sin(angle);
    return vec3(c * d.x - s * d.z, d.y, s * d.x + c * d.z);
}

float stars(vec3 dir, float scale, float threshold, out vec3 tint) {
    vec3 p = dir * scale;
    vec3 id = floor(p);
    vec3 rnd = hash33(id);
    tint = vec3(0.0);
    if (rnd.x < threshold) {
        return 0.0;
    }
    vec3 star = id + 0.25 + 0.5 * hash33(id + 17.0);
    float dist = length(p - star);
    float twinkle = 0.65 + 0.35 * sin(iTime * (1.5 + rnd.y * 3.0) + rnd.z * 40.0);
    float point = exp(-dist * dist * 260.0) * twinkle * (0.5 + rnd.y);
    tint = point * mix(vec3(0.85, 0.75, 1.0), vec3(0.6, 1.0, 0.9), step(0.85, rnd.z));
    return point;
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    vec3 dir = iDirection;
    float height = dir.y;
    float t = iTime;

    vec3 voidTop = vec3(0.020, 0.008, 0.035);
    vec3 voidHorizon = vec3(0.090, 0.035, 0.120);
    vec3 voidBelow = vec3(0.004, 0.002, 0.008);
    vec3 color = height > 0.0 ? mix(voidHorizon, voidTop, pow(height, 0.45)) : mix(voidHorizon, voidBelow, pow(-height, 0.35));

    vec3 drift = spin(dir, t * 0.004);
    vec3 warp = vec3(fbm(drift * 2.0 + t * 0.010), fbm(drift * 2.0 + 7.3 - t * 0.008), fbm(drift * 2.0 + 13.1));
    float cloud = fbm(drift * 3.0 + warp * 1.6);
    float dust = fbm(drift * 7.0 - warp * 0.8 + t * 0.006);

    float band = exp(-pow(dot(dir, normalize(vec3(0.35, 0.55, -0.75))), 2.0) * 5.0);
    float density = smoothstep(0.38, 0.85, cloud) * (0.35 + 0.65 * band);
    vec3 violet = vec3(0.42, 0.12, 0.62);
    vec3 magenta = vec3(0.78, 0.22, 0.66);
    vec3 teal = vec3(0.10, 0.48, 0.52);
    vec3 nebula = mix(violet, magenta, smoothstep(0.45, 0.8, dust));
    nebula = mix(nebula, teal, smoothstep(0.62, 0.9, warp.x) * 0.55);
    color += nebula * density * 0.55;
    color -= vec3(0.03, 0.02, 0.03) * smoothstep(0.55, 0.75, dust) * band;

    vec3 tintA;
    vec3 tintB;
    float near = stars(dir, 60.0, 0.3, tintA);
    float far = stars(spin(dir, 1.3), 140.0, 0.2, tintB);
    float starFade = smoothstep(-0.25, 0.1, height);
    color += (tintA * 1.4 + tintB * 0.6) * starFade * (1.0 - density * 0.6);

    vec3 eyeDir = normalize(vec3(-0.45, 0.62, 0.64));
    float eye = acos(clamp(dot(dir, eyeDir), -1.0, 1.0));
    float disc = 1.0 - smoothstep(0.075, 0.08, eye);
    float pulse = 0.85 + 0.15 * sin(t * 0.7);
    float ring = exp(-pow((eye - 0.085) * 55.0, 2.0)) * pulse;
    float halo = exp(-eye * 9.0) * 0.6 + exp(-eye * 3.0) * 0.15;
    vec3 eyeGlow = mix(vec3(0.55, 0.20, 0.85), vec3(0.30, 0.95, 0.75), 0.25 + 0.25 * sin(t * 0.3));
    color += eyeGlow * (ring * 1.6 + halo * pulse);
    color = mix(color, vec3(0.0), disc * 0.97);

    float horizonGlow = exp(-abs(height) * 14.0);
    color += vec3(0.20, 0.07, 0.26) * horizonGlow * (0.6 + 0.4 * fbm(spin(dir, -t * 0.01) * 5.0));

    color = color / (1.0 + color * 0.6);
    color = pow(color, vec3(0.92));
    fragColor = vec4(color, 1.0);
}
