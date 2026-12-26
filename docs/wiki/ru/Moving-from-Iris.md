# Переход с Iris

Конструкции Iris, которые встречаются в паках, и чем они заменены в AvelSL; что исчезло и что только выглядит так же.

| Iris | AvelSL |
|---|---|
| `#define NAME`, `#ifdef`, `#if` | `option NAME = ...;` и `if (NAME)` или `when(NAME)`; препроцессора нет |
| `sliders`, `profile.*`, `screen.*` в `shaders.properties`, файлы `.lang` | `option` с `values`, `range`, `slider`; блоки `profile`, `screen` и `text` |
| `#include "x.glsl"` | `import "x.avsl";` (нетранзитивный) |
| `composite.fsh`, `deferred1.fsh`, `final.fsh` | `pass name { fragment { ... } }`, в порядке выполнения |
| `gbuffers_terrain.vsh/.fsh` | `pass terrain draws(terrain_solid, terrain_cutout_mipped, terrain_cutout) { vertex {} fragment {} }` |
| `shadow.vsh/.fsh` | `pass shadow view(shadow) draws(default) { ... }` |
| `shadowcomp`, `prepare`, `begin`, `setup` | обычные проходы в нужном месте кадра; `setup` становится `compute` |
| `/* RENDERTARGETS: 0,1 */`, `layout(location = n) out` | `sceneTex = ...; normalTex = ...;` присваиванием в фрагментном блоке |
| `colortex0..15` и форматы `buffer.*` | `target name : FORMAT` |
| `gl_FragCoord`, `gl_Position`, `gl_VertexID` | `fragment.coord`, `position`, `vertex.id` |
| `in vec2 texcoord;` / `out vec2 texcoord;` | `out vec2 uv = ...;` в вершинном блоке, `uv` во фрагментном блоке |
| `mc_Entity`, `mc_midTexCoord`, `at_midBlock` | `vertex.entity`, `vertex.midTex`, `vertex.midBlock` |
| `block.properties`, `item.properties`, `entity.properties` | `blocks NAME("id", ...);`, `items NAME(...);`, `entities NAME(...);` |
| `gbuffers_basic` | `draws(basic)` |
| `gl_Color`, `gl_Normal`, `gl_Vertex` | `vertex.color`, `vertex.normal`, `vertex.position` |
| `gl_ModelViewMatrix`, `gl_ProjectionMatrix` | `modelViewMatrix`, `projectionMatrix` |
| `renderStage`, `MC_RENDER_STAGE_*` | те же имена |
| `texture2D(...)`, `texture(...)` | только `texture(...)` |
| `shadow2D(shadowtex0, p)` | `texture(shadowtex0HW, p)` |
| `if (isSpectator == 1)` с `uniform int` | `if (isSpectator)`; флаги - `bool` |
| `uniform.float.x = ...` в `shaders.properties` | `uniform float x = ...;` |
| `variable.float.x = ...` | `variable float x = ...;` |
| `size.buffer.colortex1`, `scale.composite` | `size(w, h)` или `scale(x, y)` у `target`; `scale(...)` у прохода |
| `mipmap.colortex0` / `generateMipmap` | `mipmaps` у цели и `mipmaps(target)` у прохода |
| `bufferObject`, SSBO, `image` | `buffer`, `image` |
| `colortexN`, прочитанный с прошлого кадра | `previous(target)` |
| `shadowcolor0` и форматы `shadowtex` | `target name : FORMAT shadow;` |
| `blend.gbuffers_water = SRC_ALPHA ...` | `blend(...)` у прохода |
| `alphaTest.gbuffers_terrain = ...` | проверка `fragment.alphaTested` и `discard` |
| `dimension.properties` и папки измерений | `dimension NAME = "id";` |
| `clouds=off`, `sun=false` и остальные флаги | блок `world { ... }` |
| `shadowDistance`, `shadowMapResolution` | блок `shadow { ... }` |

Что исчезло: `#version`, `precision`, `layout`, объявления `in`/`out` на уровне файла, `varying`, `attribute`, объявления `uniform` для значений хоста, `gl_*`, блок GLSL `raw` и все строки препроцессора.

Что выглядит так же, но работает иначе: целочисленное деление и преобразования `int` в `float` в точности следуют GLSL 4.5. Значение `int`, которое уходит из вершинной стадии во фрагментную, должно быть `flat`, а функция не читает встроенные имена стадий.

См. также: [AvelSL](AvelSL.md), [Нативные паки](Native-Packs.md), [AvelSL: проходы](AvelSL-Passes.md), [AvelSL: ошибки](AvelSL-Errors.md)
