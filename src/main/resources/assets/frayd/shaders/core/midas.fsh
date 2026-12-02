#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler3;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexPerFaceColorBack;
in vec4 vertexPerFaceColorFront;
in vec4 lightMapColor;
in vec2 texCoord0;
in vec3 fillPosition;
flat in vec2 centerNdc;
flat in vec2 halfNdc;

out vec4 fragColor;

const float FILM = 0.035;

float surfaceOffset(float angle, float time) {
    float waves = 0.05 * sin(3.0 * angle + time * 2.1)
            + 0.03 * sin(5.0 * angle - time * 3.3 + 1.7)
            + 0.02 * sin(9.0 * angle + time * 5.2 + 0.6);
    float creep = 0.16 * pow(max(0.0, sin(7.0 * angle + 1.5 * sin(time * 0.7))), 6.0)
            + 0.10 * pow(max(0.0, sin(4.0 * angle - time * 0.9 + 2.0)), 10.0);
    return waves + creep;
}

vec4 goldColor(vec3 local, float angle, float depth, float time, float flow) {
    vec2 ndc = gl_FragCoord.xy / ScreenSize * 2.0 - 1.0;
    vec2 square = clamp((ndc - centerNdc) / halfNdc, -1.0, 1.0);
    vec2 window = vec2(square.x * 0.5 + 0.5, 0.5 - square.y * 0.5);
    vec2 ripple = vec2(sin(local.y * 18.0 - time * 5.0 + angle * 2.0), cos(local.y * 13.0 - time * 4.0 + angle)) * 0.006 * flow;
    vec3 gold = texture(Sampler3, TextureMat[1].yz + window * 0.5 + ripple).rgb;
    float rim = 1.0 - smoothstep(0.0, 0.06, depth);
    float wet = (1.0 - smoothstep(0.0, 0.5, depth)) * flow;
    float sheen = 0.5 + 0.5 * sin(local.y * 22.0 - time * 7.0 + angle * 3.0);
    gold = min(gold + rim * 0.35 + wet * sheen * 0.12, vec3(1.0));
    return vec4(gold * lightMapColor.rgb, 1.0);
}

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < 0.1) {
        discard;
    }
    vec3 local = fillPosition - TextureMat[0].xyz;
    float angle = atan(local.z, local.x);
    float time = TextureMat[2].y;
    float flow = TextureMat[2].z;
    float heightAboveFill = fillPosition.y - (TextureMat[1].x + surfaceOffset(angle, time) * flow);
    if (heightAboveFill < 0.0) {
        color = goldColor(local, angle, -heightAboveFill, time, flow);
    } else {
        float peak = max(color.r, max(color.g, color.b));
        vec3 tint = TextureMat[3].w > 0.0 ? TextureMat[3].rgb : vec3(1.0, 0.0, 0.0);
        color.rgb = mix(color.rgb, peak * tint, TextureMat[2].x);
        color *= (gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack) * ColorModulator;
        color *= lightMapColor;
        if (heightAboveFill < FILM) {
            float film = 1.0 - heightAboveFill / FILM;
            color.rgb = mix(color.rgb, goldColor(local, angle, 0.0, time, flow).rgb, film * film * 0.6);
        }
    }
    color.a *= TextureMat[1].w;
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
