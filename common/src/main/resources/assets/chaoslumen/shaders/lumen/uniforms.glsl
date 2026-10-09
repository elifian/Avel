#ifndef LUMEN_UNIFORMS
#define LUMEN_UNIFORMS

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform mat4 gbufferProjection;
uniform mat4 gbufferProjectionInverse;
uniform mat4 shadowModelView;
uniform mat4 shadowModelViewInverse;
uniform mat4 shadowProjection;
uniform vec3 cameraPosition;
uniform vec3 sunPosition;
uniform vec3 moonPosition;
uniform vec3 upPosition;
uniform vec3 shadowLightPosition;
uniform vec3 skyColor;
uniform vec3 fogColor;
uniform float frameTimeCounter;
uniform float rainStrength;
uniform float wetness;
uniform float far;
uniform float nightVision;
uniform float blindness;
uniform float darknessFactor;
uniform float viewWidth;
uniform float viewHeight;
uniform int isEyeInWater;
uniform int moonPhase;
uniform int worldDay;
uniform int frameCounter;
uniform int dimension;
uniform int heldBlockLightValue;
uniform int heldBlockLightValue2;
uniform ivec2 eyeBrightnessSmooth;

#endif
