# AvelSL: native packs in one language

AvelSL is a small language on top of GLSL for native packs. You declare options, targets and passes in it, and write
the code of each pass as plain GLSL statements. Avel works out the rest: which targets a pass reads and writes, the
order of fragment outputs, varyings between the vertex and fragment stage, sampler declarations and bindings.

It compiles to the same thing a [format 1 manifest](native-packs.md) describes, so everything there still holds:
pass stages, fallbacks, `when`, compute dispatch, buffers. AvelSL only changes how you write it down.

`examples/AvelReferenceSL` is `examples/AvelReference` written in AvelSL, and `examples/AvelSL` is the builtin
`examples/Avel` pack, menu included.

## Files

`avel.json5` (in `shaders/`, or at the pack root, see [native packs](native-packs.md)) switches the pack to AvelSL
and keeps the parts that are data, not code:

```json5
{
    format: 2,
    source: "pack.avsl",
    profiles: { LOW: { VIGNETTE: false } },
    screens: { main: ["VIGNETTE", "SATURATION"] },
}
```

With `format: 2` only `format`, `source`, `profiles` and `screens` may be in the manifest. Options, world and
shadow settings, uniforms, targets, images, buffers, textures and passes go in the AvelSL source; you get an error
if one is left in the manifest. `lang/` files and `block.properties` work as before.

`source` is a path inside `shaders/`, or inside the pack root without that folder. More files join with `import`:

```
import "lib/sky.avsl";      // relative to this file
import "/lib/noise.avsl";   // relative to shaders/
```

An imported file can hold anything a source can. Each file is read once, however often it is imported.

## A whole pack

```
option bool VIGNETTE = true;
option float SATURATION = 1.00 range(0.00, 2.00, 0.05) slider;

target sceneTex : RGBA16F clear(0.0, 0.0, 0.0, 1.0);

float luminance(vec3 color) {
    return dot(color, vec3(0.2126, 0.7152, 0.0722));
}

pass gbuffers.textured {
    vertex {
        position = projectionMatrix * modelViewMatrix * vertex.position;
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        out vec4 tint = vertex.color;
    }
    fragment {
        vec4 albedo = texture(gtexture, uv) * tint;
        if (fragment.alphaTested && albedo.a < 0.1) discard;
        sceneTex = albedo;
    }
}

pass composite.grade {
    fragment {
        vec4 color = texture(sceneTex, screen.uv);
        color.rgb = mix(vec3(luminance(color.rgb)), color.rgb, SATURATION);
        if (VIGNETTE) {
            vec2 centered = screen.uv - 0.5;
            color.rgb *= 1.0 - dot(centered, centered);
        }
        sceneTex = color;
    }
}

pass final {
    fragment {
        screen.color = vec4(texture(sceneTex, screen.uv).rgb, 1.0);
    }
}
```

## Declarations

### Options

```
option bool SHADOWS = true role(shadows);
option int SHADOW_RESOLUTION = 2048 values(1024, 2048, 4096);
option float EXPOSURE = 1.00 range(0.50, 2.00, 0.25) slider;
```

- `bool` options are `true` or `false` in shader code, so `if (SHADOWS)` works and the branch that is off costs nothing.
- `int` and `float` options need `values(...)` or `range(min, max, step)`. `slider` shows them as a slider.
- `role(...)` is the same as the manifest's `roles` section.
- Option names work in `when(...)` and in `world` and `shadow` settings.

### Targets, images, buffers, textures

```
target sceneTex : RGBA16F;                       // cleared every frame
target historyTex : RGBA16F keep;                // keeps last frame's content
target skyTex : RGBA16F clear(0.0, 0.0, 0.0, 1.0);
target shadowTint : RGBA8 shadow clear(1.0, 1.0, 1.0, 1.0);  // shadow map size
target glowTex : RGBA16F scale(0.5, 0.5) when(GLOW_QUALITY == 1) scale(0.25, 0.25) when(GLOW_QUALITY == 0);
target skyMap : RGBA16F size(192, 108);          // fixed size in pixels

image cloudMap : R8 size(512, 512) keep;         // fixed size, 2 or 3 numbers
image lightTex : RGBA16F scale(0.5, 0.5);        // follows the render size

buffer exposure size(16) {                       // bytes; with scale(...) bytes per pixel
    float average;
    float target;
};

texture grain = "textures/grain.png";
texture lut = "textures/lut.bin" format(RGBA8) size(32, 32, 32) pixel(RGBA, UNSIGNED_BYTE);
```

A target is the render size unless a `scale(x, y)` or `size(w, h)` says otherwise. The first `scale` whose `when`
holds, or that has none, picks the size; with none matching, the target stays at the render size. `size` is a fixed
size in pixels and can't be combined with `scale`. Shadow targets take neither.

Formats, limits, name rules and file lookup are those of the manifest sections of the same name. The members of a
buffer are global names in every pass, so `average = 0.5;` writes the buffer. Member arrays may be sized by top-level
`const` values.

A `shadow` target has the size of the shadow map. `shadow` and `shadowcomp` passes write shadow targets and nothing
else; every other pass writes screen targets. Any pass can sample both. Up to 8 shadow targets, besides the 16 screen
targets.

### Uniforms and variables

```
variable float dark = smooth(if(is_hurt, 1.0, 0.0), 0.0, 2.0);
uniform float screenDark = max(dark, 0.0);
```

The part after `=` is the custom uniform expression language from classic packs, evaluated on the CPU. Built-in
uniforms (`frameTimeCounter`, `sunPosition`, `gbufferModelView` and the rest) need no declaration.

### World and shadow

```
world {
    clouds = off;
    sunPathRotation = 30.0;
}

shadow {
    resolution = SHADOW_RESOLUTION;   // an option name
    distance = 128.0;
    hardwareFiltering = true;
}
```

The keys are those of the manifest's `world` and `shadow` sections. `shadowtex0/1` always read raw depth; with
`hardwareFiltering = true`, `shadowtex0HW/1HW` are the same depth as `sampler2DShadow`, for
`texture(shadowtex0HW, vec3(uv, depth))` comparisons.

`distortion` is the `d` your shadow vertex stage passes to `avel.distortShadow(position, d)`, from 0 up to but not
including 1. Declaring it lets Avel restore only the part of the cached shadow depth that entities touched, instead
of the whole map, on frames that reuse cached terrain. Leave it out if the distortion is anything else.

### Shared code

Structs, `const` values, global variables and functions at the top level are shared by every pass. Each stage gets
only the ones it uses, so a helper that samples a target doesn't make every pass read that target. A global variable
like `vec3 viewDir;` is a plain GLSL global: every stage that mentions it has its own copy, nothing carries between
stages. All files share one namespace: functions may be overloaded, but a `const`, struct or variable name declared
twice is an error, unless the two sit in different branches of a top-level `#if`. Declarations and imports may come in
any order: a stage gets each declaration after the ones it uses.

The Avel GLSL library needs no import: call it as `avel.toWorld(viewPos)`, `avel.valueNoise(p)`,
`avel.luminance(color)`, the format 1 `avel_` names without the prefix. Like your own functions, a stage gets only the
library functions it calls and the ones those call. `#define` lines at the top level go into every stage.

### Preprocessor

`#if`, `#ifdef`, `#ifndef`, `#elif`, `#else` and `#endif` work inside blocks and function bodies, and at the top level
around functions, `const`, structs and `#define`. A block's `#if` must end in the same block. Each top-level
declaration keeps its branch, so a stage that calls `getFog()` gets whichever `getFog` the options select.

```
#if FOG_QUALITY >= 2
vec3 getFog(vec3 color, float dist) { ... }
#else
vec3 getFog(vec3 color, float dist) { ... }
#endif

pass composite.fog {
    fragment {
    #ifdef VOLUMETRIC_FOG
        sceneTex.rgb = volumetricFog(sceneTex.rgb);
    #endif
        if (HEIGHT_FOG) sceneTex.rgb = heightFog(sceneTex.rgb);
    }
}
```

A name in a condition must be an option, a dimension, a `#define` of the pack or a macro Avel defines
(`MC_VERSION`, `MC_GL_*`, `MC_RENDER_STAGE_*`, `IRIS_FEATURE_*`, `AVEL`, `AVEL_ELEMENT_*`); anything else is an error,
so a typo doesn't silently drop code. A bool option is defined or not for `#ifdef` and `true` or `false` in code.
`pass`, `target`, `option` and the other pack declarations can't sit inside `#if`: a pass that depends on options uses
`when(...)`. Menu layers see live option values, so they test options with `if`, never `#if`.

### Dimensions

```
dimension NETHER = "minecraft:the_nether";
dimension CAVES = "mymod:caves", "mymod:deep_caves";
```

A dimension name works like a bool option that is on only in those dimensions: `#ifdef NETHER` in blocks, functions
and around top-level declarations, `if (NETHER)` and `NETHER ? a : b` in code. Each pass that tests a dimension gets
its own stages for it, the format 1 dimension folder; the rest share one shader. `"*"` catches every dimension no other
declaration names. Passes, targets and options are the same in every dimension, so `when(NETHER)` is an error, and a
dimension no pass tests is an error too. Menu layers are drawn outside any world and can't test one.

| Classic packs | AvelSL |
|---|---|
| `world-1/composite.fsh` with `#define NETHER` and `#include "/program/composite.glsl"` | `dimension NETHER = "minecraft:the_nether";`, then `#ifdef NETHER` in the pass |
| `dimension.properties` `dimension.world2=mymod:caves` | `dimension CAVES = "mymod:caves";` |

## Passes

```
pass <stage>[.<name>] [when(...)] [blend(...)] [mipmaps(...)] [groups(...) | scale(...)] {
    vertex { ... }
    tessControl(3) { ... }                                   // optional
    tessEvaluation(triangles, equal_spacing, ccw) { ... }    // optional
    geometry(triangles, triangle_strip, 3) { ... }           // optional
    fragment { ... }
}
```

| Written as | Runs as | Notes |
|---|---|---|
| `pass gbuffers.terrain` | `gbuffers/terrain` | Needs `vertex` and `fragment`. Same fallbacks as format 1. |
| `pass shadow`, `pass shadow.cutout` | `shadow`, `shadow/cutout` | Writes depth, and shadow targets if it assigns any. |
| `pass gbuffers.dh_terrain`, `gbuffers.dh_water`, `shadow.dh` | `gbuffers/dh_terrain`, `gbuffers/dh_water`, `shadow/dh` | Distant Horizons LODs. Skipped without the mod; LOD depth joins the scene depth unless a screen pass reads `dhProjection` from `raw { }` and either `dh_terrain` or `dh_water` exists (then opaque and translucent LODs are both composed by the pack). |
| `pass setup.x`, `begin.x`, `shadowcomp.x`, `prepare.x`, `deferred.x`, `composite.x` | screen stage | `fragment`, or `compute`. `setup` must be compute. `shadowcomp` writes shadow targets. |
| `pass final` | `final` | Writes `screen.color`. |

Two screen passes of the same stage need different names. They run in the order they are written.

- `when(BLOOM && SHADOW_RESOLUTION > 1024)` is the format 1 `when`. A name in it that is not an option is an error.
- `blend(off)`, `blend(SRC_ALPHA ONE_MINUS_SRC_ALPHA ONE ONE)` for the whole pass,
  `blend(waterTex: off, glowTex: ONE ONE ONE ONE)` per target, or `blend(off, glowTex: ONE ONE ONE ONE)` for the
  whole pass with per-target exceptions.
- `mipmaps(sceneTex)` builds the mip chain of the targets before the pass runs.
- Compute passes set the work group count with `groups(64, 64, 1)` or `scale(0.5, 0.5)` and the local size in the
  block: `compute(8, 8) { ... }`.
- gbuffers and shadow passes can add tessellation and geometry blocks between `vertex` and `fragment`.
  `tessControl(n)` takes the vertices per patch, `tessEvaluation(...)` the GLSL input layout, and
  `geometry(input, output, most vertices)` the primitive types. `tessControl` needs `tessEvaluation`.

Avel sees every read and write, so it trims what the selected options don't need. A target that no running pass
reads stops being written: passes keep their code, but the write goes nowhere, and the target is never allocated or
cleared. With `REFLECTIONS` off in `examples/AvelSL`, water stops writing `waterTex` and `historyTex` is never made:
two full-size RGBA16F targets fewer. A screen pass left writing nothing doesn't run. The first target declared is the
scene colour and always stays.

### What the blocks see

A block is the body of `main`. Plain GLSL, plus these names:

| Name | Where | What |
|---|---|---|
| `position = ...` | vertex, tessEvaluation, geometry | the clip space position |
| `out vec2 uv = ...;` | vertex, tessellation, geometry | declares an output the next block reads as `uv`. `flat`, `patch` and other qualifiers go before the type. |
| `uv[i]`, `position[i]` | tessellation, geometry | output `uv` and the position of input vertex `i`; the outputs of the block after need names of their own |
| `position[tess.invocation] = ...`, `out vec2 uv[];` | tessControl | per-vertex outputs |
| `tess.invocation`, `.vertices`, `.primitive`, `.outer`, `.inner` | tessControl | invocation, patch size, primitive id, tessellation levels |
| `tess.coord`, `.vertices`, `.primitive`, `.outer`, `.inner` | tessEvaluation | position in the patch and the rest as above |
| `geometry.primitive`, `.invocation` | geometry | primitive id and invocation; `EmitVertex()` and `EndPrimitive()` as in GLSL |
| `vertex.position`, `.color`, `.uv0`, `.uv2`, `.normal`, `.entity`, `.midTex`, `.midBlock` | vertex | the draw's vertex data, whatever the vertex format |
| `vertex.id`, `vertex.instance` | vertex | vertex and instance index |
| `vertex.dhMaterial` | vertex of a Distant Horizons pass | the LOD's material id, as `DH_BLOCK_*` numbers it |
| `target = ...`, `target.rgb = ...` | fragment | writes a target. Outputs are ordered by first write. |
| `texture(target, uv)` | any | reads a target, image or texture |
| `screen.uv` | fragment of a screen pass | the fullscreen coordinate |
| `screen.color = ...` | fragment of `final` | the pixel on screen |
| `fragment.coord`, `.depth`, `.front` | fragment | window position, written depth, front facing |
| `fragment.alphaTested` | fragment | `false` when the draw has no see-through texels; guard alpha `discard` with it |
| `compute.id`, `.local`, `.group`, `.index`, `.groups` | compute | invocation ids |
| `imageStore(image, ...)`, `imageLoad(image, ...)` | compute | writes an image |
| `gtexture`, `lightmap`, `normals`, `specular`, `noisetex`, `depthtex0..2`, `shadowtex0/1`, `shadowtex0HW/1HW`, `shadowcolor0/1` | any | built-in samplers |
| `movedBlocks` | any | `sampler3D` of world blocks covered by moving block spaces, see [native packs](native-packs.md#bindings) |
| `projectionMatrix`, `modelViewMatrix`, `normalMatrix`, `textureMatrix` | any | matrices of the current draw |
| `entityColor` | gbuffers entity passes | the entity's overlay as a mix colour, hurt red or creeper white, strength in `.a` |
| `avel.toWorld(...)`, `avel.hash12(...)`, ... | any | the Avel GLSL library, see [native packs](native-packs.md) |

A pass reads every target, image, texture and buffer its blocks and the functions they call mention, and writes
the ones it assigns. There is no `reads` or `writes` list to keep in sync.

### Not allowed

These are errors with a file and line, because AvelSL generates them:

- `#version`, `#include`, `#undef`, `#extension` and other directives outside the `#if` family and `#define`; use
  `import`, `avel.` and `raw { }` instead. `#define` only at the top level.
- `uniform`, `in`, `out`, `layout` declarations at the top level.
- `gl_` names; use the AvelSL name from the table above.
- Writing a target in a function, outside a fragment block or in `final`, a screen target from `shadow` or
  `shadowcomp`, or a shadow target from any other pass.

`raw { ... }` at the top level is the way out: its text goes into every stage as written.

Mistakes AvelSL can't see, like a type mismatch, come from the GPU driver. The problem then names the AvelSL line
first, for code in blocks and shared functions: `... [avel:block]: pack.avsl:42: 0(57) : error C1008: ...`. The
driver's own line refers to the generated stage, which `dumpShaders: true` writes with the rest of the pack's shaders.

## Menu

The option menu's colours and backdrop layers are declared in the source too:

```
menu {
    accent = "#9FD8FF";
    accentLight = "#E2F4FF";
    accentDark = "#6F8FA8";
}

layer sky {
    float stars = step(0.997, fract(sin(dot(screen.uv, vec2(12.9, 78.2))) * 43758.5)) * float(STARS);
    screen.color = vec4(vec3(0.02, 0.03, 0.08) + stars * STAR_BRIGHTNESS, 1.0);
}
layer embers blend(add) opacity(0.8) pages(LAVA) { ... }
layer shade color("#90000000", "#F0000000") pages(SHADOW_SETTINGS);
layer backdrop texture("menu/bg.png") fit(cover);
```

Layers draw in the order they are written, the first at the bottom. A layer is one of a `{ }` shader body,
`color("#AARRGGBB")` (or a top and bottom colour) and `texture("file")`, with the format 1 attributes `place(...)`,
`blend(...)`, `fit(...)`, `opacity(...)` and `pages(...)`. A page is `main` or a key of `screens`; anything else is
an error.

A layer body is the `main` of a fragment shader and can call the pack's functions. It sees:

| Name | What |
|---|---|
| `screen.uv` | position on screen, 0 to 1 |
| `screen.color = ...` | the layer's pixel |
| `menu.time`, `menu.resolution`, `menu.mouse`, `menu.accent` | seconds, framebuffer size and cursor in pixels (origin bottom left), the accent colour |
| `hover.OPTION` | 0 to 1 while the cursor is over that option |
| an option name | the value the player is choosing right now, also inside the functions the layer calls |

Options keep their types: `if (STARS)`, `AURORA == 2`, `STAR_BRIGHTNESS * 0.5`. Targets, images, textures, buffers
and the built-in samplers belong to the world passes and are errors in a layer.

## Compared with OptiFine and Iris

| Classic packs | AvelSL |
|---|---|
| `#define SSAO // [comment]`, `#define X 0.5 // [0.25 0.5]`, `sliders=` | `option` |
| `shaders.properties` `profile.*`, `screen.*` | `avel.json5` `profiles`, `screens` |
| `colortex0..15`, `<buf>Format`, `<buf>Clear`, `<buf>ClearColor` | `target name : FORMAT`, then `keep` or `clear(...)` |
| `size.buffer.<buf> = 0.5 0.5` | `scale(0.5, 0.5)` on the target, with `when` for each `#if` around it |
| `size.buffer.<buf> = 192 108` | `size(192, 108)` on the target; not under an `#if` |
| `dh_terrain`, `dh_water`, `dh_shadow`, `dhMaterialId` | `gbuffers.dh_terrain`, `gbuffers.dh_water`, `shadow.dh`, `vertex.dhMaterial` |
| `/* RENDERTARGETS: 0,3 */`, `outColorN` | assign the target; outputs follow |
| ping-pong `flip.<program>.<buffer>` | read and write the same target |
| `program.<p>.enabled=EXPR`, `!program.x` in profiles | `when(...)` |
| `gbuffers_*`, `shadow`, `deferredN`, `compositeN`, `final`, Iris `begin`, `setup` | `pass` with a stage |
| `composite_a.csh`, `workGroups`, `workGroupsRender` | `compute(...)`, `groups(...)`, `scale(...)` |
| `blend.<program>[.<buffer>]` | `blend(...)` |
| `<buf>MipmapEnabled` | `mipmaps(...)` |
| Iris `image.<name>`, `imageStore` | `image`, `imageStore` in compute |
| Iris `bufferObject.<n>` with a matching `layout(std430)` block | `buffer` with members, declared once |
| `texture.<stage>.<unit>`, Iris `customTexture.<name>` | `texture` |
| `uniform.<type>.<name>`, `variable.<type>.<name>` | `uniform`, `variable` |
| `const int shadowMapResolution`, `shadowDistance`, `shadowTerrain`, ... | `shadow { }` |
| `sun`, `moon`, `clouds`, `vignette`, `sunPathRotation`, ... | `world { }` |
| `vaPosition`, `vaColor`, `vaUV0`, `vaUV2`, `vaNormal`, `mc_Entity`, `mc_midTexCoord`, `at_midBlock` | `vertex.*` |
| `#include` | `import` for pack files, `avel.` for the `/avel/` GLSL library |

### Converting a classic pack

**Convert to AVSL** in the shader pack screen turns the selected classic pack into a new folder,
`<pack> AVSL`, and switches to it. The result is a starting point, not a rewrite:

- each program's `main` becomes a function like `composite1_fsh()`; varyings, `gl_FragData` and `out` variables become
  globals, and the pass blocks copy them between stages and into targets;
- `#include` files become modules under `avsl/`, one per classic file, that `pack.avsl` imports; a program's `main`
  goes to the module of its program, like `avsl/world0/composite1.avsl`. `#if` lines on options stay, the rest is
  settled for the Minecraft that converted the pack, so options keep working;
- `colortexN` becomes target `ctexN`, `shadowcolorN` becomes `scolorN`, `gl_*` names become their AvelSL names;
- `world-1/` and other dimension folders become `dimension` declarations and `#if defined(NETHER)` in the passes;
- `texture.<stage>.<sampler>` (also with a trailing `.<n>`), `texture.noise` and `customTexture.<name>` become
  `texture` declarations that the programs of that stage read instead of the sampler, where they declare it with the
  texture's dimensions: Photon's 3D `texture.composite.colortex0` leaves its 2D `colortex0` reads on the target.

What has no AvelSL form is listed in `CONVERSION.md` in the new folder: compute and geometry programs, Minecraft and
1D textures, `size.buffer` in pixels, `flip`, uniforms Avel doesn't provide (they read zero) and the like.

## Core shaders for mods

A mod can write a vanilla core shader in AvelSL: `assets/<modid>/shaders/core/<name>.avsl`, with no `.json`, `.vsh` or
`.fsh` next to it. Without an Avel pack the file compiles into an ordinary vanilla shader, so the mod works the same with
Avel installed and no pack loaded. With a pack the draw goes through the pack's gbuffer program of the shader's family,
and the `.avsl` code runs inside it, so the result gets the pack's lighting, shadows and fog.

```glsl
uniform float Speed = 1.0;
uniform vec3 Tint = vec3(1.0, 0.4, 1.0);
texture noise = 3;

shader lighting(entity) family(entities) {
    vertex {
        out float height = vertex.position.y;
    }
    fragment {
        float wave = texture(noise, vec2(height, GameTime * Speed)).r;
        color.rgb = mix(color.rgb, color.rgb * Tint, wave);
        emission = wave * 0.5;
    }
}
```

- One `shader` block per file. `lighting` is `entity` (directional light, lightmap, overlay; the default), `lightmap` or
  `none` (full bright, emission defaults to 1). `family` picks the pack program, the default is `entities`.
- `vertex` sees `vertex.position`, `.color`, `.uv0`, `.uv2` (lightmap UV), `.normal`, `.id`. `out [flat] type name = ...;`
  passes a value to `fragment`.
- `fragment` starts with `color` (the main texture at the draw's UV) and `emission`, and sees `fragment.coord` and
  `fragment.front`. Tint, lighting, overlay and fog are applied after the block.
- `texture name = N;` reads vanilla shader texture `N` (0-11; on 26.3 the pipeline must declare `SamplerN`).
  `gtexture`, `overlay` and `lightmap` are 0, 1 and 2.
- `uniform type Name = default;` (`float`, `vec2`-`vec4`, `int`, `ivec2`, `ivec3`) declares a uniform the mod sets.
  Vanilla uniforms such as `GameTime`, `ScreenSize`, `ColorModulator` or `FogColor` need no declaration.
- Functions, constants and `import` work as in packs. Pack-only items (options, targets, passes, the `avel.` library)
  are errors.

Errors are logged once per shader with file and line. A `.json` (1.20.1, 1.21.1) or `.vsh`/`.fsh` (26.3) with the same
name wins over the `.avsl`.

**Uniforms and render types from code.** `AvelApi.get().coreShaders()` works on every version, with and without a pack:

```java
ResourceLocation glow = ResourceLocation.fromNamespaceAndPath("mymod", "glow");
RenderType type = AvelApi.get().coreShaders().renderType(glow).texture(MY_TEXTURE).blend(AvelCoreBlend.TRANSLUCENT).build();
AvelCoreUniforms uniforms = AvelApi.get().coreShaders().uniforms(glow);
uniforms.set("Tint", 1.0f, 0.4f, 1.0f);
uniforms.setInt("Mode", 2);
```

- `renderType` builds a quad render type (entity vertex format by default, `format(...)` changes it) with the overlay
  and lightmap bound; `texture(unit, location)` binds `SamplerN` for `texture name = N;`. Build it once and keep it.
- `uniforms` holds the values of one shader. Every draw of the shader uses the current values; unset members keep the
  defaults from the file. `set` throws on an unknown name or a wrong component count.
- `layout()` and `size()` give the std140 offsets of `AvslUniforms`, and `write(ByteBuffer)` fills a block for your own
  buffer, so you never pack std140 by hand.

**1.20.1 and 1.21.1 by hand.** `new ShaderInstance(provider, "<modid>:<name>", format)` also works. Uniforms set
through `AvelCoreUniforms` win over `safeGetUniform("Tint").set(...)`; Avel copies both into the pack program.

**26.3 by hand.** `renderType(...).pipeline()` returns the `RenderPipeline` for your own render pass; bind
`uniforms.slice()` as `AvslUniforms`. Render types from `build()` bind it themselves. A pipeline of your own points at
the shader with `withVertexShader("<modid>:core/<name>")` and the same `withFragmentShader`, and uses only what its
bind group layouts declare: without `Lighting`, `Sampler1`, `Sampler2` or `Fog` it skips directional light, overlay,
lightmap or fog. If it doesn't declare the `AvslUniforms` uniform buffer, the uniforms are constants with their
defaults. With a pack Avel binds the same buffers to the pack program.

## Not in AvelSL yet

- Editor support: no language server or syntax highlighting yet.
