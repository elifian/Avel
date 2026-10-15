#ifndef LIB_COMMON
#define LIB_COMMON

#include "/lumen/uniforms.glsl"
#include "/lumen/elements.glsl"
#include "/lumen/space.glsl"
#include "/lumen/color.glsl"
#include "/lumen/noise.glsl"
#include "/lumen/gbuffer.glsl"
#include "/lumen/sky.glsl"
#include "/lumen/water.glsl"

uniform float biomeDry;
uniform float biomeHumid;
uniform float biomeCold;
uniform float waterExit;
uniform float lavaExit;
uniform float inNetherWastes;
uniform float inCrimsonForest;
uniform float inWarpedForest;
uniform float inBasaltDeltas;
uniform float inSoulValley;

const int MATERIAL_SOLID = 0;
const int MATERIAL_PLANT = 1;
const int MATERIAL_LEAVES = 2;
const int MATERIAL_LAVA = 3;
const int MATERIAL_EMISSIVE = 4;
const int MATERIAL_WATER = 5;
const int MATERIAL_DETAIL = 6;
const int MATERIAL_END_STONE = 7;

const float WATER_SKY_REFLECTION = 2.4;

#endif
