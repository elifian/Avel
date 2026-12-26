# AvelSL: библиотека

`avel` - модуль из обычных функций AvelSL, он импортирован в каждый модуль, а его функции вызываются как `avel.name(...)`.

| Функция | Сигнатура |
|---|---|
| `avel.toLinear` | `vec3 toLinear(vec3 color)` |
| `avel.luminance` | `float luminance(vec3 color)` |
| `avel.drawsElement` | `bool drawsElement(int element)` |
| `avel.encodeNormal` | `vec4 encodeNormal(vec3 worldNormal)` |
| `avel.decodeNormal` | `vec3 decodeNormal(vec4 normalData)` |
| `avel.encodeSurface` | `vec4 encodeSurface(vec2 lightmap, int materialId)` |
| `avel.decodeLightmap` | `vec2 decodeLightmap(vec4 surfaceData)` |
| `avel.decodeMaterial` | `int decodeMaterial(vec4 surfaceData)` |
| `avel.lightLevels` | `vec2 lightLevels(vec2 lightmapCoord)` |
| `avel.blockLightCurve` | `float blockLightCurve(float level, bool unsmoothed, float brightness)` |
| `avel.specularHighlight` | `float specularHighlight(vec3 normal, vec3 viewDir, vec3 lightDir, float NdotL, float smoothness)` |
| `avel.hash12` | `float hash12(vec2 p)` |
| `avel.valueNoise` | `float valueNoise(vec2 p)` |
| `avel.distortShadow` | `vec3 distortShadow(vec3 position, float distortion)` |
| `avel.interleavedNoise` | `float interleavedNoise(float noise)` |
| `avel.screenNoise` | `float screenNoise(vec2 fragCoord)` |
| `avel.sunHeight` | `float sunHeight()` |
| `avel.daylight` | `float daylight()` |
| `avel.sunsetAmount` | `float sunsetAmount()` |
| `avel.moonBrightness` | `float moonBrightness()` |
| `avel.caveFactor` | `float caveFactor()` |
| `avel.toView` | `vec3 toView(vec2 uv, float depth)` |
| `avel.toScreen` | `vec3 toScreen(vec3 view)` |
| `avel.toWorld` | `vec3 toWorld(vec3 viewPosition)` |
| `avel.pixelSnap` | `vec3 pixelSnap(vec3 world, vec3 normal)` |
| `avel.waterFresnel` | `float waterFresnel(float facing)` |
| `avel.waterHeight` | `float waterHeight(vec2 position, float time)` |
| `avel.waterNormal` | `vec3 waterNormal(vec3 world, vec3 worldNormal, float time, float strength)` |
| `avel.waterOpacity` | `float waterOpacity(float surfaceAlpha, float thickness, float facing, float baseAlpha)` |
| `avel.sunGlint` | `float sunGlint(vec3 reflected, vec3 lightDir, float pathRotationDegrees)` |
| `avel.waveOffset` | `vec3 waveOffset(vec3 world, float time)` |

См. также: [AvelSL](AvelSL.md), [AvelSL: uniform](AvelSL-Uniforms.md), [AvelSL: стадии](AvelSL-Stages.md)
