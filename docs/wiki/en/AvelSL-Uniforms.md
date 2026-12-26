# AvelSL: Uniforms

## Custom uniforms

```avelsl
uniform float dryBiome = smooth(1, if(in(biome_category, CAT_DESERT, CAT_MESA), 1.0, 0.0), 8, 8);
uniform vec3 horizon = mix(vec3(0.1, 0.2, 0.4), vec3(0.8, 0.5, 0.3), clamp(sunAngle * 2.0, 0.0, 1.0));
variable float nightness = 1.0 - clamp(sunAngle * 2.0, 0.0, 1.0);
```

A `uniform` with an expression is evaluated on the CPU once per frame, and every shader that reads it gets the result as a uniform. A `uniform` without one declares a value the host provides (the prelude does this for the frame). The type is numeric: `float`, `int`, vectors and matrices. A computed uniform has one owner: declaring the same name in two modules, or a name the host already provides, is an error. A `variable` is an intermediate for other expressions and is not visible to shaders.

The expression language is its own, not AvelSL. It has numbers, `pi`, `true`, `false`, names of other uniforms, variables and constants (host frame uniforms, `CAT_*` and `BIOME_*`), the operators `+ - * / % < > <= >= == != && || !`, swizzles (`.x`, `.rg`, `.0`) and the functions below. A value is a vector of one to four numbers; a function applies to each component and a scalar is broadcast to the vector's length.

| Function | Arguments | Result |
|---|---|---|
| `sin`, `cos`, `tan`, `asin`, `acos` | 1 | angle functions in radians |
| `atan` | 1 or 2 | arctangent; with two arguments `atan(y, x)` |
| `atan2` | 2 | `atan2(y, x)` |
| `torad`, `radians` | 1 | degrees to radians |
| `todeg`, `degrees` | 1 | radians to degrees |
| `min`, `max` | 2 or more | smallest or largest |
| `clamp` | 3 | `clamp(x, low, high)` |
| `abs`, `floor`, `ceil`, `round` | 1 | as in GLSL, `round` to nearest |
| `frac` | 1 | `x - floor(x)` |
| `signum`, `sign` | 1 | -1, 0 or 1 |
| `fmod` | 2 | modulo with the sign of the divisor |
| `pow` | 2 | power |
| `exp`, `exp2`, `exp10` | 1 | exponentials |
| `log` | 1 or 2 | natural log; `log(base, x)` with two |
| `log2`, `log10` | 1 | logarithms |
| `sqrt` | 1 | square root |
| `mix` | 3 | `mix(a, b, t)` |
| `step`, `edge` | 2 | `0` when the second is below the first, else `1` |
| `smoothstep` | 3 | as in GLSL |
| `between` | 3 | `1` when the first lies in the closed range of the other two |
| `equals` | 2 or 3 | `1` when equal, within the third as tolerance |
| `in` | 2 or more | `1` when the first equals any of the others |
| `random` | 0, 1 or 2 | a new random float per evaluation; `random(low, high)` |
| `randomInt` | 0, 1 or 2 | a random integer; `randomInt(n)` or `randomInt(low, high)` |
| `toInt`, `toFloat` | 1 | conversion |
| `vec2`, `vec3`, `vec4` | 1 to N | vector constructors |
| `ivec2`, `ivec3`, `ivec4` | 1 to N | integer vector constructors |
| `bvec2`, `bvec3`, `bvec4` | 1 to N | boolean vector constructors |
| `length`, `distance`, `dot` | 1, 2, 2 | vector functions |
| `if` | 3 or more, odd | `if(c1, v1, c2, v2, ..., else)` |
| `smooth` | 1 to 4 | `smooth([id,] target[, up[, down]])` |
| `negate`, `not` | 1 | the operators as calls |
| `add`, `subtract`, `multiply`, `divide`, `remainder` | 2 | the arithmetic operators as calls |
| `notEquals`, `lessThan`, `lessThanOrEquals`, `moreThan`, `moreThanOrEquals` | 2 | the comparisons as calls |
| `and`, `or` | 2 | the logical operators as calls |

`smooth` eases a value over time. The optional first constant numbers the call so that two `smooth` calls with the same arguments stay apart; each call needs its own. `up` is the fade in seconds while the value rises, `down` while it falls (defaults to `up`, and `up` defaults to 1). A fade of `n` seconds has a half-life of `0.1 * n`.

Expressions can use every frame uniform (see [Host textures and flags](#host-textures-and-flags)), the constants, and uniforms and variables declared earlier. An unknown name, a wrong argument count or vectors of different sizes is a check error with the position in the expression.

## Host textures and flags

The prelude is built from the same tables the host writes its uniforms from. A name exists in AvelSL exactly when the host provides it.

### Textures

| Name | Type | Is |
|---|---|---|
| `gtexture` | `sampler2D` | the texture of the current draw: block atlas, entity skin, particle atlas |
| `lightmap` | `sampler2D` | the game's lightmap |
| `normals` | `sampler2D` | the normal map of the draw, when the draw has one |
| `specular` | `sampler2D` | the specular map of the draw, when the draw has one |
| `noisetex` | `sampler2D` | the pack's noise texture |
| `depthtex0` | `sampler2D` | depth with everything drawn so far |
| `depthtex1` | `sampler2D` | depth without translucents |
| `depthtex2` | `sampler2D` | depth without the hand |
| `shadowtex0` | `sampler2D` | shadow depth |
| `shadowtex1` | `sampler2D` | shadow depth without translucents |
| `shadowtex0HW` | `sampler2DShadow` | `shadowtex0` with hardware comparison |
| `shadowtex1HW` | `sampler2DShadow` | `shadowtex1` with hardware comparison |
| `movedBlocks` | `sampler3D` | blocks moved by pistons and the like |

A pass that samples `depthtex1`, `depthtex2` or `shadowtex1` makes the host take that snapshot where the frame takes it: before the translucents, before the hand and between the opaque and translucent shadow draws.

Textures of the pack are declared by the pack:

```avelsl
texture ditherNoise = "textures/dither.png";
texture lavaStill = "minecraft:textures/block/lava_still.png";
texture stormNoise = "textures/storm_noise.bin" format(R8) size(64, 64, 64) pixel(RED, UNSIGNED_BYTE);
texture sampler2DShadow customShadow;
```

A path loads an image, or with `format`, `size` and `pixel` a raw array of texels. A declaration with only a type and a name asks the host to bind it. In a core shader, `texture mask = 3;` sets a texture unit from 0 to 11 (see [AvelSL: Core Shaders](AvelSL-Core-Shaders.md)).

### Render stages and constants

`renderStage` holds the render stage being drawn, and the constants name the stages:

| Constant | Value |
|---|---|
| `MC_RENDER_STAGE_NONE` | 0 |
| `MC_RENDER_STAGE_SKY` | 1 |
| `MC_RENDER_STAGE_SUNSET` | 2 |
| `MC_RENDER_STAGE_CUSTOM_SKY` | 3 |
| `MC_RENDER_STAGE_SUN` | 4 |
| `MC_RENDER_STAGE_MOON` | 5 |
| `MC_RENDER_STAGE_STARS` | 6 |
| `MC_RENDER_STAGE_VOID` | 7 |
| `MC_RENDER_STAGE_TERRAIN_SOLID` | 8 |
| `MC_RENDER_STAGE_TERRAIN_CUTOUT_MIPPED` | 9 |
| `MC_RENDER_STAGE_TERRAIN_CUTOUT` | 10 |
| `MC_RENDER_STAGE_ENTITIES` | 11 |
| `MC_RENDER_STAGE_BLOCK_ENTITIES` | 12 |
| `MC_RENDER_STAGE_DESTROY` | 13 |
| `MC_RENDER_STAGE_OUTLINE` | 14 |
| `MC_RENDER_STAGE_DEBUG` | 15 |
| `MC_RENDER_STAGE_HAND_SOLID` | 16 |
| `MC_RENDER_STAGE_TERRAIN_TRANSLUCENT` | 17 |
| `MC_RENDER_STAGE_TRIPWIRE` | 18 |
| `MC_RENDER_STAGE_PARTICLES` | 19 |
| `MC_RENDER_STAGE_CLOUDS` | 20 |
| `MC_RENDER_STAGE_RAIN_SNOW` | 21 |
| `MC_RENDER_STAGE_WORLD_BORDER` | 22 |
| `MC_RENDER_STAGE_HAND_TRANSLUCENT` | 23 |

`MC_HAND_DEPTH` is `0.125`. `DISTANT_HORIZONS` is a `bool` constant, true when the mod is present. `AVEL_ELEMENT_<NAME>` is `1 << i` for the i-th sky element the pack can control (`SKY`, `SUN`, `MOON`, `STARS`, `CLOUDS`, `WEATHER`), and `avel.drawsElement(...)` tests one. `BIOME_<NAME>` constants are built from the loaded biome registry. `PPT_NONE`, `PPT_RAIN` and `PPT_SNOW` are the values of `biome_precipitation`.

Biome categories, the values of `biome_category`:

`CAT_NONE`, `CAT_TAIGA`, `CAT_EXTREME_HILLS`, `CAT_JUNGLE`, `CAT_MESA`, `CAT_PLAINS`, `CAT_SAVANNA`, `CAT_ICY`, `CAT_THE_END`, `CAT_BEACH`, `CAT_FOREST`, `CAT_OCEAN`, `CAT_DESERT`, `CAT_RIVER`, `CAT_SWAMP`, `CAT_MUSHROOM`, `CAT_NETHER`, `CAT_MOUNTAIN`, `CAT_UNDERGROUND`

### Frame and draw uniforms

Every one is available unqualified in every module. Flags that Iris has as an `int` of 0 or 1 (`isSpectator`, `hideGUI` and the like) are `bool` here. Compare them as booleans; `isSpectator == 1` does not compile. `normalMatrix` is a `mat3`. Arrays of the frame block are not open to packs.

The flags: `avelShadowPass`, `avelChunkTransformed`, `is_invisible`, `hideGUI`, `avelColorCorrection`, `avelFlashProtection`, `isSpectator`, `isRightHanded`, `hasSkylight`, `hasCeiling`, `firstPersonCamera`, `isSleeping`, `isHurt`, `isInvisible`, `isBurning`, `isOnGround`, `is_burning`, `is_hurt`, `is_on_ground`, `is_sneaking`, `is_sprinting`, `is_alive`.

By type:

| Type | Names |
|---|---|
| `bool` | `avelShadowPass`, `is_invisible`, `avelChunkTransformed`, `hideGUI`, `avelColorCorrection`, `avelFlashProtection`, `isSpectator`, `isRightHanded`, `hasSkylight`, `hasCeiling`, `firstPersonCamera`, `isSleeping`, `isHurt`, `isInvisible`, `isBurning`, `isOnGround`, `is_burning`, `is_hurt`, `is_on_ground`, `is_sneaking`, `is_sprinting`, `is_alive` |
| `int` | `renderStage`, `avelSkyObject`, `avelAlphaFunc`, `entityId`, `blockEntityId`, `currentRenderedItemId`, `avelDrawFlags`, `worldTime`, `worldDay`, `moonPhase`, `frameCounter`, `isEyeInWater`, `heldItemId`, `heldBlockLightValue`, `heldItemId2`, `heldBlockLightValue2`, `fogMode`, `fogShape`, `avelColorBlindness`, `bedrockLevel`, `heightLimit`, `logicalHeightLimit`, `avelBakedShade`, `colorSpace`, `currentColorSpace`, `biome`, `biome_category`, `biome_precipitation`, `currentSelectedBlockId`, `dimension`, `terrainIconSize`, `avelFlags`, `avelPackElements`, `avelSkyOverride`, `avelDynamicLightCount`, `avelDynamicLightFirstOccluded` |
| `float` | `avelProjectionNear`, `avelProjectionFar`, `alphaTestRef`, `viewWidth`, `viewHeight`, `aspectRatio`, `near`, `far`, `avelSceneFar`, `avelVanillaFadeStart`, `avelVanillaFadeEnd`, `avelWorldReach`, `sunAngle`, `shadowAngle`, `rainStrength`, `wetness`, `frameTime`, `frameTimeCounter`, `avel_previousFrameTimeCounter`, `nightVision`, `blindness`, `darknessFactor`, `darknessLightFactor`, `screenBrightness`, `centerDepthSmooth`, `eyeAltitude`, `fogStart`, `fogEnd`, `fogDensity`, `thunderStrength`, `endFlashIntensity`, `playerMood`, `constantMood`, `currentPlayerHealth`, `maxPlayerHealth`, `currentPlayerHunger`, `maxPlayerHunger`, `currentPlayerAir`, `maxPlayerAir`, `currentPlayerArmor`, `maxPlayerArmor`, `cloudTime`, `cloudHeight`, `ambientLight`, `avelRenderScale`, `avelBlockLightTint`, `avelExposure`, `avelSunGlow`, `avelSkySunAngle`, `temperature`, `rainfall`, `avelVelocity`, `avelEyeBrightnessM`, `avelPuddleWetness`, `avelPostWeight`, `avelColorBlindnessSeverity`, `avelColorBlindnessRedGreen`, `avelColorBlindnessBlueYellow`, `avelBrightnessLimit`, `avelScreenEffectScale`, `avelFovEffectScale` |
| `vec2` | `texelSize` |
| `vec3` | `chunkOffset`, `avelEntityMotion`, `cameraPosition`, `previousCameraPosition`, `sunPosition`, `moonPosition`, `shadowLightPosition`, `upPosition`, `skyColor`, `fogColor`, `eyePosition`, `relativeEyePosition`, `playerLookVector`, `playerBodyVector`, `cameraPositionFract`, `previousCameraPositionFract`, `avelSunColor`, `avelMoonColor`, `avelSkySunPosition`, `heldBlockLightColor`, `heldBlockLightColor2`, `currentSelectedBlockPos` |
| `vec4` | `avelColorModulator`, `avelDrawEmission`, `avelObjectGlow`, `avelObjectOutline`, `avelObjectDissolve`, `avelObjectDissolveEdge`, `entityColor`, `lightningBoltPosition`, `avelSkyTint`, `avelSceneDepthPlanes` |
| `ivec2` | `gtextureSize`, `atlasSize`, `eyeBrightness`, `eyeBrightnessSmooth`, `currentYearTime` |
| `ivec3` | `cameraPositionInt`, `previousCameraPositionInt`, `currentDate`, `currentTime` |
| `ivec4` | `blendFunc` |
| `mat3` | `normalMatrix` |
| `mat4` | `modelViewMatrix`, `modelViewMatrixInverse`, `projectionMatrix`, `projectionMatrixInverse`, `textureMatrix`, `avelChunkModel`, `avelChunkMotion`, `avelHandMotion`, `gbufferModelView`, `gbufferModelViewInverse`, `gbufferPreviousModelView`, `gbufferProjection`, `gbufferProjectionInverse`, `gbufferPreviousProjection`, `avelSceneProjection`, `avelSceneProjectionInverse`, `avelScenePreviousProjection`, `shadowProjection`, `shadowProjectionInverse`, `shadowModelView`, `shadowModelViewInverse` |

`avelWorldReach` is the horizontal distance in blocks from the camera to which the drawn world extends in every direction; fog uses it to hide the edge. Normally it is the render distance. It shrinks while a chunk inside that radius is missing (past a server's view distance, or still loading), together with the ring of chunks around it that cannot be meshed yet. While far geometry such as Distant Horizons draws, it is the distance that geometry already covers, as its mod reports it: for Distant Horizons the configured LOD distance, or less while the LOD sections around the camera are still generating. A lone hole does not count. The value jumps as chunks load, so ease it with `smooth` while it rises and follow it at once while it falls, as in `smooth(1, avelWorldReach, 10, 0)`.

These are declared whether or not Distant Horizons is installed: `dhProjection`, `dhProjectionInverse`, `dhPreviousProjection` (`mat4`), `dhNearPlane`, `dhFarPlane` (`float`), `dhRenderDistance` (`int`) and the textures `dhDepthTex`, `dhDepthTex0`, `dhDepthTex1` and `avel_dhBlockAtlas`. Without the mod they hold nothing useful, so test `DISTANT_HORIZONS` first.

Uniforms that other mods register during play join the prelude under their own names.

See also: [AvelSL](AvelSL.md), [AvelSL: Stages](AvelSL-Stages.md), [AvelSL: Library](AvelSL-Library.md), [AvelSL: Core Shaders](AvelSL-Core-Shaders.md)
