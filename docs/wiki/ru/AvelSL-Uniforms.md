# AvelSL: uniform

## Свои uniform

```avelsl
uniform float dryBiome = smooth(1, if(in(biome_category, CAT_DESERT, CAT_MESA), 1.0, 0.0), 8, 8);
uniform vec3 horizon = mix(vec3(0.1, 0.2, 0.4), vec3(0.8, 0.5, 0.3), clamp(sunAngle * 2.0, 0.0, 1.0));
variable float nightness = 1.0 - clamp(sunAngle * 2.0, 0.0, 1.0);
```

`uniform` с выражением вычисляется на CPU раз в кадр, и результат приходит как uniform в каждый шейдер, который его читает. `uniform` без выражения объявляет значение, которое даёт хост (так прелюдия объявляет uniform кадра). Тип числовой: `float`, `int`, векторы и матрицы. У вычисляемого uniform один владелец: если объявить одно имя в двух модулях или имя, которое хост уже даёт, будет ошибка. `variable` - промежуточное значение для других выражений, шейдерам оно не видно.

Язык выражений собственный, это не AvelSL. В нём есть числа, `pi`, `true`, `false`, имена других uniform, переменных и констант (uniform кадра хоста, `CAT_*` и `BIOME_*`), операторы `+ - * / % < > <= >= == != && || !`, свизлы (`.x`, `.rg`, `.0`) и функции ниже. Значение - вектор из одного-четырёх чисел; функция применяется к каждому компоненту, а скаляр растягивается до длины вектора.

| Функция | Аргументы | Результат |
|---|---|---|
| `sin`, `cos`, `tan`, `asin`, `acos` | 1 | угловые функции в радианах |
| `atan` | 1 или 2 | арктангенс; с двумя аргументами `atan(y, x)` |
| `atan2` | 2 | `atan2(y, x)` |
| `torad`, `radians` | 1 | градусы в радианы |
| `todeg`, `degrees` | 1 | радианы в градусы |
| `min`, `max` | 2 или больше | наименьшее или наибольшее |
| `clamp` | 3 | `clamp(x, low, high)` |
| `abs`, `floor`, `ceil`, `round` | 1 | как в GLSL, `round` до ближайшего |
| `frac` | 1 | `x - floor(x)` |
| `signum`, `sign` | 1 | -1, 0 или 1 |
| `fmod` | 2 | остаток со знаком делителя |
| `pow` | 2 | степень |
| `exp`, `exp2`, `exp10` | 1 | экспоненты |
| `log` | 1 или 2 | натуральный логарифм; с двумя аргументами `log(base, x)` |
| `log2`, `log10` | 1 | логарифмы |
| `sqrt` | 1 | квадратный корень |
| `mix` | 3 | `mix(a, b, t)` |
| `step`, `edge` | 2 | `0`, когда второе меньше первого, иначе `1` |
| `smoothstep` | 3 | как в GLSL |
| `between` | 3 | `1`, когда первое лежит в замкнутом диапазоне двух других |
| `equals` | 2 или 3 | `1` при равенстве, с третьим как допуском |
| `in` | 2 или больше | `1`, когда первое равно любому из остальных |
| `random` | 0, 1 или 2 | новое случайное число с плавающей точкой при каждом вычислении; `random(low, high)` |
| `randomInt` | 0, 1 или 2 | случайное целое; `randomInt(n)` или `randomInt(low, high)` |
| `toInt`, `toFloat` | 1 | преобразование |
| `vec2`, `vec3`, `vec4` | от 1 до N | конструкторы векторов |
| `ivec2`, `ivec3`, `ivec4` | от 1 до N | конструкторы целочисленных векторов |
| `bvec2`, `bvec3`, `bvec4` | от 1 до N | конструкторы булевых векторов |
| `length`, `distance`, `dot` | 1, 2, 2 | векторные функции |
| `if` | 3 или больше, нечётное число | `if(c1, v1, c2, v2, ..., else)` |
| `smooth` | от 1 до 4 | `smooth([id,] target[, up[, down]])` |
| `negate`, `not` | 1 | операторы как вызовы |
| `add`, `subtract`, `multiply`, `divide`, `remainder` | 2 | арифметические операторы как вызовы |
| `notEquals`, `lessThan`, `lessThanOrEquals`, `moreThan`, `moreThanOrEquals` | 2 | сравнения как вызовы |
| `and`, `or` | 2 | логические операторы как вызовы |

`smooth` плавно ведёт значение во времени. Необязательная первая константа - номер вызова: он отличает два `smooth` с одинаковыми аргументами, и у каждого вызова он свой. `up` - время сглаживания в секундах, пока значение растёт, `down` - пока падает (по умолчанию равно `up`, а `up` по умолчанию 1). У затухания в `n` секунд период полураспада равен `0.1 * n`.

В выражениях доступны все uniform кадра (см. [Текстуры хоста и флаги](#текстуры-хоста-и-флаги)), константы и объявленные выше uniform и переменные. Неизвестное имя, неверное число аргументов и векторы разной длины проверка отмечает ошибкой с позицией в выражении.

## Текстуры хоста и флаги

Прелюдия строится из тех же таблиц, по которым хост пишет свои uniform. Имя существует в AvelSL ровно тогда, когда его даёт хост.

### Текстуры

| Имя | Тип | Это |
|---|---|---|
| `gtexture` | `sampler2D` | текстура текущей отрисовки: атлас блоков, скин сущности, атлас частиц |
| `lightmap` | `sampler2D` | карта освещения игры |
| `normals` | `sampler2D` | карта нормалей отрисовки, если она есть |
| `specular` | `sampler2D` | карта бликов отрисовки, если она есть |
| `noisetex` | `sampler2D` | текстура шума пака |
| `depthtex0` | `sampler2D` | глубина со всем, что нарисовано к этому моменту |
| `depthtex1` | `sampler2D` | глубина без полупрозрачных |
| `depthtex2` | `sampler2D` | глубина без руки |
| `shadowtex0` | `sampler2D` | глубина теней |
| `shadowtex1` | `sampler2D` | глубина теней без полупрозрачных |
| `shadowtex0HW` | `sampler2DShadow` | `shadowtex0` с аппаратным сравнением |
| `shadowtex1HW` | `sampler2DShadow` | `shadowtex1` с аппаратным сравнением |
| `movedBlocks` | `sampler3D` | блоки, сдвинутые поршнями и подобным |

Проход, читающий `depthtex1`, `depthtex2` или `shadowtex1`, заставляет хост делать этот снимок там, где его делает кадр: перед полупрозрачными, перед рукой и между непрозрачной и полупрозрачной отрисовкой теней.

Текстуры пака объявляет сам пак:

```avelsl
texture ditherNoise = "textures/dither.png";
texture lavaStill = "minecraft:textures/block/lava_still.png";
texture stormNoise = "textures/storm_noise.bin" format(R8) size(64, 64, 64) pixel(RED, UNSIGNED_BYTE);
texture sampler2DShadow customShadow;
```

Путь загружает изображение, а с `format`, `size` и `pixel` - сырой массив текселей. Объявление только с типом и именем просит хост привязать текстуру. В core-шейдере `texture mask = 3;` задаёт текстурный юнит от 0 до 11 (см. [AvelSL: core-шейдеры](AvelSL-Core-Shaders.md)).

### Стадии отрисовки и константы

`renderStage` содержит текущую стадию отрисовки, а константы дают стадиям имена:

| Константа | Значение |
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

`MC_HAND_DEPTH` равна `0.125`. `DISTANT_HORIZONS` - константа `bool`, истинная при установленном моде. `AVEL_ELEMENT_<NAME>` равна `1 << i` для i-го элемента неба, которым пак может управлять (`SKY`, `SUN`, `MOON`, `STARS`, `CLOUDS`, `WEATHER`), а `avel.drawsElement(...)` проверяет один из них. Константы `BIOME_<NAME>` строятся по загруженному реестру биомов. `PPT_NONE`, `PPT_RAIN` и `PPT_SNOW` - значения `biome_precipitation`.

Категории биомов, значения `biome_category`:

`CAT_NONE`, `CAT_TAIGA`, `CAT_EXTREME_HILLS`, `CAT_JUNGLE`, `CAT_MESA`, `CAT_PLAINS`, `CAT_SAVANNA`, `CAT_ICY`, `CAT_THE_END`, `CAT_BEACH`, `CAT_FOREST`, `CAT_OCEAN`, `CAT_DESERT`, `CAT_RIVER`, `CAT_SWAMP`, `CAT_MUSHROOM`, `CAT_NETHER`, `CAT_MOUNTAIN`, `CAT_UNDERGROUND`

### Uniform кадра и отрисовки

Каждый из них доступен без префикса в каждом модуле. Флаги, которые в Iris были `int` со значениями 0 и 1 (`isSpectator`, `hideGUI` и подобные), здесь имеют тип `bool`. Сравнивать их нужно как булевы значения; `isSpectator == 1` не компилируется. `normalMatrix` - `mat3`. Массивы из блока кадра пакам недоступны.

Флаги: `avelShadowPass`, `avelChunkTransformed`, `is_invisible`, `hideGUI`, `avelColorCorrection`, `avelFlashProtection`, `isSpectator`, `isRightHanded`, `hasSkylight`, `hasCeiling`, `firstPersonCamera`, `isSleeping`, `isHurt`, `isInvisible`, `isBurning`, `isOnGround`, `is_burning`, `is_hurt`, `is_on_ground`, `is_sneaking`, `is_sprinting`, `is_alive`.

По типам:

| Тип | Имена |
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

`avelWorldReach` - расстояние в блоках по горизонтали от камеры, до которого нарисованный мир тянется во все стороны; по нему туман прячет край мира. Обычно это дальность прорисовки. Она сокращается, пока внутри не хватает чанка (за дальностью обзора сервера или ещё не загружен), вместе с кольцом чанков вокруг него, которые пока нельзя собрать в меш. Пока рисуется дальняя геометрия вроде Distant Horizons, это расстояние, на которое она уже нарисована, как его сообщает мод: у Distant Horizons - заданная дальность LOD или меньше, пока участки LOD вокруг камеры ещё генерируются. Одиночная дыра не в счёт. Значение скачет по мере загрузки чанков, поэтому на росте сглаживай его через `smooth`, а на спаде следуй за ним сразу, как в `smooth(1, avelWorldReach, 10, 0)`.

Эти имена объявлены независимо от того, установлен ли Distant Horizons: `dhProjection`, `dhProjectionInverse`, `dhPreviousProjection` (`mat4`), `dhNearPlane`, `dhFarPlane` (`float`), `dhRenderDistance` (`int`) и текстуры `dhDepthTex`, `dhDepthTex0`, `dhDepthTex1` и `avel_dhBlockAtlas`. Без мода в них нет ничего полезного, поэтому сначала проверяют `DISTANT_HORIZONS`.

Uniform, которые другие моды регистрируют во время игры, попадают в прелюдию под своими именами.

См. также: [AvelSL](AvelSL.md), [AvelSL: стадии](AvelSL-Stages.md), [AvelSL: библиотека](AvelSL-Library.md), [AvelSL: core-шейдеры](AvelSL-Core-Shaders.md)
