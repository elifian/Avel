# Moving from Iris

Iris constructs that packs use and what replaces them in AvelSL, what is gone and what only looks the same.

| Iris | AvelSL |
|---|---|
| `#define NAME`, `#ifdef`, `#if` | `option NAME = ...;` and `if (NAME)` or `when(NAME)`; no preprocessor |
| `shaders.properties` `sliders`, `profile.*`, `screen.*`, `.lang` files | `option` with `values`, `range`, `slider`; `profile`, `screen` and `text` blocks |
| `#include "x.glsl"` | `import "x.avsl";` (non-transitive) |
| `composite.fsh`, `deferred1.fsh`, `final.fsh` | `pass name { fragment { ... } }`, written in the order they should run |
| `gbuffers_terrain.vsh/.fsh` | `pass terrain draws(terrain_solid, terrain_cutout_mipped, terrain_cutout) { vertex {} fragment {} }` |
| `shadow.vsh/.fsh` | `pass shadow view(shadow) draws(default) { ... }` |
| `shadowcomp`, `prepare`, `begin`, `setup` | plain passes at the right place in the frame; `setup` becomes `compute` |
| `/* RENDERTARGETS: 0,1 */`, `layout(location = n) out` | `sceneTex = ...; normalTex = ...;` assigned in the fragment block |
| `colortex0..15` and `buffer.*` formats | `target name : FORMAT` |
| `gl_FragCoord`, `gl_Position`, `gl_VertexID` | `fragment.coord`, `position`, `vertex.id` |
| `in vec2 texcoord;` / `out vec2 texcoord;` | `out vec2 uv = ...;` in the vertex block, `uv` in the fragment block |
| `mc_Entity`, `mc_midTexCoord`, `at_midBlock` | `vertex.entity`, `vertex.midTex`, `vertex.midBlock` |
| `block.properties`, `item.properties`, `entity.properties` | `blocks NAME("id", ...);`, `items NAME(...);`, `entities NAME(...);` |
| `gbuffers_basic` | `draws(basic)` |
| `gl_Color`, `gl_Normal`, `gl_Vertex` | `vertex.color`, `vertex.normal`, `vertex.position` |
| `gl_ModelViewMatrix`, `gl_ProjectionMatrix` | `modelViewMatrix`, `projectionMatrix` |
| `renderStage`, `MC_RENDER_STAGE_*` | the same names |
| `texture2D(...)`, `texture(...)` | `texture(...)` only |
| `shadow2D(shadowtex0, p)` | `texture(shadowtex0HW, p)` |
| `if (isSpectator == 1)` with `uniform int` | `if (isSpectator)`; flags are `bool` |
| `uniform.float.x = ...` in `shaders.properties` | `uniform float x = ...;` |
| `variable.float.x = ...` | `variable float x = ...;` |
| `size.buffer.colortex1`, `scale.composite` | `size(w, h)` or `scale(x, y)` on a `target`; `scale(...)` on a pass |
| `mipmap.colortex0` / `generateMipmap` | `mipmaps` on the target and `mipmaps(target)` on the pass |
| `bufferObject`, SSBO, `image` | `buffer`, `image` |
| `colortexN` read from last frame | `previous(target)` |
| `shadowcolor0` and `shadowtex` formats | `target name : FORMAT shadow;` |
| `blend.gbuffers_water = SRC_ALPHA ...` | `blend(...)` on the pass |
| `alphaTest.gbuffers_terrain = ...` | test `fragment.alphaTested` and `discard` |
| `dimension.properties` and dimension folders | `dimension NAME = "id";` |
| `clouds=off`, `sun=false` and the other flags | the `world { ... }` block |
| `shadowDistance`, `shadowMapResolution` | the `shadow { ... }` block |

Gone: `#version`, `precision`, `layout`, `in`/`out` declarations at file scope, `varying`, `attribute`, `uniform` declarations of host values, `gl_*`, the `raw` GLSL block and every preprocessor line.

What looks the same but works differently: integer division and `int`-to-`float` conversions follow GLSL 4.5 exactly. A value passed from vertex to fragment as an `int` must be `flat`, and a function cannot read stage built-ins.

See also: [AvelSL](AvelSL.md), [Native Packs](Native-Packs.md), [AvelSL: Passes](AvelSL-Passes.md), [AvelSL: Errors](AvelSL-Errors.md)
