#ifndef LUMEN_LIGHTING
#define LUMEN_LIGHTING

vec2 lumen_lightLevels(vec2 lightmapCoord) {
    return clamp((lightmapCoord - 1.0 / 32.0) * 16.0 / 15.0, 0.0, 1.0);
}

float lumen_blockLightCurve(float level, bool unsmoothed, float brightness) {
    if (unsmoothed) {
        return pow(level, 3.0) * 10.0;
    }
    float steep = level * level;
    steep *= steep;
    return pow(steep * steep * (3.8 - 0.6 * brightness) + level * (1.8 + 0.6 * brightness), 2.25);
}

float lumen_specularHighlight(vec3 normal, vec3 viewDir, vec3 lightDir, float NdotL, float smoothness) {
    smoothness = smoothness * 0.9 + 0.1;
    smoothness *= 2.0 - smoothness;
    float roughness = pow(1.35 - smoothness, 4.0);
    vec3 halfVector = normalize(lightDir - viewDir);
    float LdotH = clamp(dot(halfVector, lightDir), 0.0, 1.0);
    float NdotV = dot(normal, -viewDir);
    float NdotH = min(2.0 * NdotL * NdotV * length(halfVector) - dot(-viewDir, lightDir), 1.0);
    NdotH *= NdotH;
    float denom = NdotH * roughness - NdotH + 1.0;
    float distribution = roughness / (3.1415927 * denom * denom);
    float fresnel = exp2((-5.55473 * LdotH - 6.98316) * LdotH) * 0.95 + 0.05;
    float falloff = 1.0 - NdotL * NdotL;
    falloff *= falloff;
    float specular = max((1.0 - falloff * falloff) * distribution * fresnel / (LdotH * LdotH), 0.0);
    return specular / (0.125 * specular + 1.0);
}

#endif
