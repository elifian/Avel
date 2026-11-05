# Native packs: `avel.json5`

A native pack is a shader pack with a `shaders/avel.json5` file. That file is the whole contract: options, menus,
render targets and the list of passes. Avel sees the file and loads the pack as native. No file, and the pack
loads the classic way, from `shaders.properties` and file names.

A native pack doesn't need the `shaders/` folder: with `avel.json5` at the root of the folder or zip, the root
takes its place, and every path in these docs that starts at `shaders/` starts at the root instead. Packs that keep
the folder work as before. `examples/AvelSL` uses the short layout.

Classic packs spread one idea over five places: `const` lines hidden in comments, `RENDERTARGETS` comments,
`composite3.fsh`, `program.composite3.enabled`, `#define` lines with the allowed values in a comment. You have to know
all of them to read a pack. A manifest is one file you read top to bottom to learn what runs, in what order, and
what it writes.

Two working examples live in the repo:

- `examples/AvelReference` is the smallest useful pack. Start here.
- `examples/Avel` is the full one: shadows, water, reflections, fog, god rays, bloom, profiles, menus.

[AvelSL](avelsl.md) describes the same packs as one source file instead of a manifest plus shader files.
`examples/AvelReferenceSL` is the reference pack written that way, and `examples/AvelSL` is the builtin pack in
AvelSL. The mod carries both builtin packs as `Avel <version>` and `AvelSL <version>`.

You don't need to restart the game while you work on a pack. Avel watches the selected pack (folder or zip) and
its `<pack>.txt` option file and reloads the pack a moment after you save, with the world still loaded. Same for
`R` (the "Reload Shader Pack" key). Turn the watching off with `watchPack: false` in
`config/avel/avel-client.json5`. `dumpShaders: true` in the same file writes every shader as compiled to
`shaderpacks/avsl_dump/<pack>/`, handy when a line number in an error makes no sense.

## The file

JSON5, so comments, unquoted keys and trailing commas are fine. This is the whole reference pack:

```json5
{
    format: 1,

    options: {
        VIGNETTE: true,
        SATURATION: { value: 1.00, range: [0.00, 2.00, 0.05], slider: true },
    },

    screens: {
        main: ["VIGNETTE", "SATURATION"],
    },

    targets: {
        sceneTex: { format: "RGBA16F", clear: [0.0, 0.0, 0.0, 1.0] },
    },

    passes: [
        { type: "gbuffers/basic", shader: "gbuffers/basic", writes: ["sceneTex"] },
        { type: "gbuffers/textured", shader: "gbuffers/textured", writes: ["sceneTex"] },
        { type: "composite", shader: "composite/grade", reads: ["sceneTex"], writes: ["sceneTex"] },
        { type: "final", shader: "final/main", reads: ["sceneTex"] },
    ],
}
```

Top level keys:

| Key | Required | What it is |
|---|---|---|
| `format` | yes | `1`, or `2` for an [AvelSL](avelsl.md) pack. A newer format fails with a clear message instead of half working. |
| `options` | no | Settings the player can change. Each one becomes a `#define`. |
| `profiles` | no | Named presets, like LOW and HIGH. |
| `screens` | no | The option menu layout. |
| `menu` | no | Colours and background or overlay layers of the option menu. |
| `world` | no | What vanilla still draws: sun, moon, clouds and so on. |
| `shadow` | no | Shadow map settings. |
| `uniforms` | no | Custom uniforms computed every frame from expressions. |
| `variables` | no | Helper values for those expressions. |
| `targets` | no | Render targets the passes read and write. |
| `images` | no | Textures compute passes write and any pass reads. |
| `buffers` | no | Storage buffers passes read and write. |
| `textures` | no | Textures loaded from files in the pack. |
| `dimensions` | no | Folders with shaders for other dimensions. |
| `passes` | yes | What runs, in order. |

Any other key is an error. So is a typo inside a section. Avel collects every problem it finds, shows all of
them on the pack screen and keeps vanilla rendering. Each problem names its path, like
`avel.json5: passes[2].writes names bloomTex, which is not a target`, so you fix everything in one go.

## Options

```json5
options: {
    SHADOWS: true,
    PIXEL_SHADOWS: { value: 32, values: [0, 16, 32, 64] },
    SHADOW_DISTANCE: { value: 128.0, range: [64.0, 256.0, 32.0], slider: true },
},
```

- `true` or `false` makes a toggle. When it is on, shaders get `#define SHADOWS`. When it is off, nothing is defined,
  so test it with `#ifdef`.
- A number needs `value` plus either `values` (the exact list) or `range` (`[min, max, step]`). Never both. Shaders
  get `#define SHADOW_DISTANCE 128.0`.
- The type comes from how you write the number. `128.0` is a float, `128` is an int, and every entry in the list must
  match. This is on purpose: `float(SHADOW_DISTANCE)` and `SHADOW_DISTANCE * 0.5` both work and nobody gets an int
  division by surprise.
- A range keeps the decimals you wrote. `[0.50, 2.00, 0.25]` gives `0.50, 0.75, ..., 2.00`. A range must stay under
  1000 values.
- `slider: true` shows the option as a slider instead of a button that cycles values.

Option names are GLSL names: letters, digits and `_`, not starting with a digit. Labels and tooltips come from
`shaders/lang/<language>.lang`, same keys as in classic packs: `option.SHADOWS=Shadows`,
`option.SHADOWS.comment=Sun and moon shadows.`, `value.PIXEL_SHADOWS.0=Off`.

### Roles

Mods can't know that your shadow toggle is called `SHADOWS` and not `SHADOWS_ENABLED`. `roles` tells them which
option plays which common part, so a modpack preset or a performance mod can turn down shadows in any pack:

```json5
roles: {
    shadows: "SHADOWS", shadow_resolution: "SHADOW_RESOLUTION", shadow_distance: "SHADOW_DISTANCE",
    bloom: "BLOOM", clouds: "CLOUDS",
},
```

Keys: `shadows`, `shadow_resolution`, `shadow_distance`, `sun_path_rotation`, `ambient_occlusion`,
`volumetric_light`, `bloom`, `depth_of_field`, `motion_blur`, `reflections`, `clouds`, `anti_aliasing`. Values are
your option names. All optional, leave out what your pack doesn't have.

## Profiles

```json5
profiles: {
    LOW: { SHADOWS: true, SHADOW_DISTANCE: 64.0, BLOOM: false },
    HIGH: { SHADOWS: true, SHADOW_DISTANCE: 128.0, BLOOM: true },
},
```

A profile sets some options and leaves the rest alone. Every name must be an option and every value must be one the
option accepts, so a profile can't drift out of sync after you rename something. Label: `profile.LOW=Low` in the
lang file.

## Screens

```json5
screens: {
    main: ["<profile>", "<empty>", "[SHADOWS_MENU]", "BLOOM"],
    SHADOWS_MENU: { items: ["SHADOWS", "SHADOW_DISTANCE", "PIXEL_SHADOWS"], columns: 1 },
},
```

`main` is the first screen. Other keys are sub screens. A screen is a list of items, or `{ items, columns }` when you
want a different column count. An item is one of:

- an option name;
- `[NAME]`, a button that opens screen `NAME`;
- `<profile>`, the profile switcher;
- `<empty>`, a blank cell to line things up.

Without `screens` the player still sees every option in one list. With `screens`, `main` is required and an item that
names nothing is an error. Screen titles come from `screen.SHADOWS_MENU=Shadows` in the lang file.

## Menu

`menu` dresses up the option screen of your pack: theme colours plus layers drawn over the screen background or
over everything.

```json5
menu: {
    colors: { accent: "#9FD8FF", accentLight: "#E2F4FF", accentDark: "#6F8FA8" },
    layers: [
        { shader: "menu/sky" },
        { texture: "menu/frame.png", fit: "cover", place: "overlay", opacity: 0.5 },
        { color: ["#00000000", "#60200800"], pages: ["LAVA"] },
    ],
},
```

`colors` takes `#RRGGBB` or `#AARRGGBB`. The names are `accent` (markers, checked boxes, section titles),
`accentLight` (hovered titles, slider tracks), `accentDark` (closed pages in the page list), `text`, `muted`
(disabled and secondary text), `error`, `row`, `header`, `hover`, `highlight`, `focus`, `title`, `tooltip`,
`scrollTrack` and `scrollThumb`. A colour you leave out keeps its default.

Each layer has exactly one source:

- `color`: one colour, or a list of two for a gradient from the top edge to the bottom edge.
- `texture`: a PNG in the `shaders` folder. `fit` is `stretch` (default), `cover` (keeps the aspect and crops) or
  `tile` (one image pixel per GUI pixel).
- `shader`: `shaders/<name>.fsh`, a complete fragment shader. It goes through the same preprocessor as your passes, so
  `#include` and your options work. It gets `layout(location = 0) in vec2 texcoord` (0 to 1, origin bottom left) and
  writes `layout(location = 0) out vec4`. Uniforms: `float menuTime` in seconds, `vec2 menuResolution` and
  `vec2 menuMouse` in framebuffer pixels with the origin bottom left, and `vec4 menuAccent`, the resolved accent
  colour. Declare `uniform float menuOption_<NAME>` to read option `<NAME>` live: it follows the value shown in the
  menu, before Apply, so the layer can show what a setting does while the player drags it. Toggles read 1 or 0,
  numbers read their value, other values read their index in the option's list, from 0. `#define`s keep the applied
  values and change only on reload. `uniform float menuHover_<NAME>` goes from 0 to 1 over a quarter second while
  the player hovers option `<NAME>` and back when they leave it, handy for showing an effect only while it's pointed
  at.

The rest is optional:

- `place`: `background` (default) draws over the screen background and under the controls, `overlay` over everything.
- `blend`: `alpha` (default), `add` adds the colour weighted by its alpha, `multiply` darkens the menu by it.
- `opacity`: 0 to 1, default 1.
- `pages`: only show the layer on these screens, `main` or keys of `screens`.

Layers draw in order. The menu shows the world instead of these layers while you preview settings live. Mods can
add their own styles on top through the API; they draw after yours and win colour conflicts.

### A layer that shows its settings

A good menu layer lets the player read the settings off the picture without looking at the numbers. This one is a
torch with blocky vanilla-style light for a `BLOCKLIGHT` page: the radius follows `BLOCK_LIGHT`, the colour follows
`BLOCKLIGHT_R/G/B`, and the edge jumps by one level when `BLOCKLIGHT_FLICKER` is on. Dragging a slider changes the
picture at once, before Apply.

```glsl
#version 410 core

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 color;

uniform vec2 menuResolution;
uniform float menuTime;
uniform float menuOption_BLOCK_LIGHT;
uniform float menuOption_BLOCKLIGHT_R;
uniform float menuOption_BLOCKLIGHT_G;
uniform float menuOption_BLOCKLIGHT_B;
uniform float menuOption_BLOCKLIGHT_FLICKER;

const float BLOCKS_PER_SCREEN = 16.0;

void main() {
    float aspect = menuResolution.x / menuResolution.y;
    vec2 block = floor(texcoord * vec2(aspect, 1.0) * BLOCKS_PER_SCREEN);
    vec2 torch = floor(vec2(aspect * 0.7, 0.1) * BLOCKS_PER_SCREEN);
    float flicker = menuOption_BLOCKLIGHT_FLICKER * step(0.5, fract(sin(floor(menuTime * 8.0)) * 43758.5));
    float level = 14.0 * menuOption_BLOCK_LIGHT - flicker - (abs(block.x - torch.x) + abs(block.y - torch.y));
    float light = clamp(level, 0.0, 15.0) / 15.0;
    vec3 tint = vec3(1.0, 0.72, 0.42) * vec3(menuOption_BLOCKLIGHT_R, menuOption_BLOCKLIGHT_G, menuOption_BLOCKLIGHT_B);
    color = vec4(tint * light / (4.0 - 3.0 * light), 1.0);
}
```

```json5
layers: [{ shader: "menu/block_light", blend: "add", pages: ["BLOCKLIGHT"] }],
```

Keep each option on its own visual channel (size, colour, motion, on/off) so two settings never look alike.
`examples/Avel/shaders/menu/` has layers like this for most pages of the example pack.

## World and shadow

These tell Avel what to draw and how to set up the shadow pass. Any value can also be the name of an option, in
quotes, and then the option's current value is used. That's how a shadow distance slider works:

```json5
world: { clouds: "off", sunPathRotation: "SUN_PATH_ROTATION" },
shadow: { resolution: "SHADOW_RESOLUTION", distance: "SHADOW_DISTANCE", hardwareFiltering: true },
```

`world`:

| Key | Value | Meaning |
|---|---|---|
| `sun`, `moon`, `stars`, `sky` | bool | Let vanilla draw it. Turn off what your pack draws itself. |
| `clouds` | `"off"`, `"fast"`, `"fancy"` | Vanilla clouds. |
| `weather` | bool | Vanilla rain and snow. |
| `weatherParticles` | bool | Rain splashes on the ground. |
| `vignette` | bool | Vanilla vignette. |
| `underwaterOverlay` | bool | The vanilla underwater texture overlay. |
| `separateAo` | bool | Vertex AO goes to the alpha of `avel_vertex_color()` instead of being baked into the colour. |
| `oldLighting` | bool | Vanilla directional shading on blocks. |
| `separateEntityDraws` | bool | Translucent entities (spectator and invisible players, ghosts, translucent items) draw after the deferred passes, so they don't overwrite the gbuffers of the surfaces behind them. |
| `sunPathRotation` | number | Tilt of the sun path, in degrees. |
| `dynamicHandLight` | bool | Light from the item in your hand. Turn it off if your pack lights the hand itself. |

`shadow`:

| Key | Value | Meaning |
|---|---|---|
| `resolution` | number | Shadow map size in pixels. |
| `distance` | number | How far shadows reach, in blocks. |
| `renderDistanceMul` | number | Shadow render distance as a multiple of `distance`. |
| `entityDistanceMul` | number | Entity shadow distance as a multiple of `distance`. |
| `distortion` | number | The strength the shadow vertex stage passes to `avel_distortShadow`, in `[0, 1)`. Lets Avel copy back only the region entities drew into on cached shadow frames. Omit it for any other shadow projection. |
| `hardwareFiltering` | bool | Depth compare sampling, so `sampler2DShadow` works. |
| `terrain`, `translucent`, `entities`, `player`, `blockEntities` | bool | What goes into the shadow map. |
| `distant` | bool | Whether Distant Horizons LODs go into the shadow map. |

There is no shadow pass at all unless `passes` has one.

## Uniforms and variables

```json5
uniforms: {
    biomeHumid: {
        type: "float",
        value: "smooth(12, if(in(biome_category, CAT_SWAMP, CAT_JUNGLE), 1.0, 0.0), 8, 8)",
    },
},
```

Same expression language as classic custom uniforms, same functions and built-in names. `type` is one of `bool`, `int`,
`float`, `vec2`, `vec3`, `vec4`, `ivec2`, `ivec3`, `ivec4`. Uniforms are visible in every shader. Variables are only
visible to other expressions, so use them for shared pieces you don't need on the GPU.

### Player comfort

Avel tells packs about the player's accessibility settings, so a pack can adapt instead of being filtered
afterwards. Declare the ones you use like any uniform:

| Uniform | Type | Meaning |
| --- | --- | --- |
| `avelColorBlindness` | `int` | 0 typical, 1 protan, 2 deutan, 3 tritan: the axis with the larger loss (from the calibration or a doctor's diagnosis) |
| `avelColorBlindnessSeverity` | `float` | 0..1 loss of that axis, 1 = the cone type is missing |
| `avelColorBlindnessRedGreen` | `float` | 0..1 red-green loss (L or M cones, type in `avelColorBlindness` when it dominates) |
| `avelColorBlindnessBlueYellow` | `float` | 0..1 blue-yellow loss (S cones); both can be set at once |
| `avelColorCorrection` | `int` | 1 when Avel corrects colors after your final pass |
| `avelFlashProtection` | `int` | 1 when the player turned on Flash Protection: skip strobes, lightning flashes, sudden bloom |
| `avelBrightnessLimit` | `float` | 0.4..1 in display (sRGB) units, 1 = no limit |
| `avelScreenEffectScale` | `float` | vanilla Distortion Effects slider, 0..1: scale wobble, warping, camera shake |
| `avelFovEffectScale` | `float` | vanilla FOV Effects slider, 0..1: scale zoom pulses and motion blur |

Flash Protection and the brightness limit are applied to the world view anyway, so reading them is optional.

## Targets

```json5
targets: {
    sceneTex: { format: "RGBA16F" },
    historyTex: { format: "RGBA16F", clear: false },
    glowTex: { format: "RGBA16F", scale: [{ when: "GLOW_QUALITY == 1", scale: [0.5, 0.5] }, { scale: [0.25, 0.25] }] },
    shadowTint: { format: "RGBA8", shadow: true, clear: [1, 1, 1, 1] },
},
```

A target is a screen-sized texture that passes write and read. Shaders see it under the name you give it.

- `format` is a GPU texture format: `RGBA8`, `RGBA16`, `RGBA16F`, `RGBA32F`, `R11F_G11F_B10F`, `R32UI` and the rest.
  Default `RGBA8`. Integer formats are read as `isampler2D` or `usampler2D` automatically.
- `clear` is `true` (default), `false` to keep last frame's content, or four numbers for the clear colour.
- `shadow: true` makes a shadow target: the size of the shadow map, written by `shadow` and `shadowcomp` passes,
  sampled by any pass. Up to 8 of them.
- `scale` sizes a screen target relative to the render size: `[0.5, 0.5]`, or a list of `{ when, scale }` where the
  first entry whose `when` holds (or has none) wins. No match keeps the render size.
- `size` is a fixed size in pixels instead: `[192, 108]`. Not together with `scale`, not on shadow targets.
- Up to 16 screen targets.
- Names that clash with built-in samplers are taken: anything starting with `colortex`, `depthtex`, `shadowtex`,
  `shadowcolor`, `gaux`, `avel` or `gl_`, plus `gtexture`, `lightmap`, `noisetex`, `normals`, `specular` and a few
  more. You get an error if you hit one.

## Images

```json5
images: {
    cloudMap: { format: "R8", size: [512, 512], clear: false },
    lightTex: { format: "RGBA16F", scale: [0.5, 0.5] },
},
```

An image is a texture that compute passes write with `imageStore`. Any pass can read it.

- `format` works like a target's, but it needs 1, 2 or 4 channels: `RGB8` and depth formats can't be written by a
  shader. `RGB10_A2` is fine.
- `size` is a fixed size, two numbers for a 2D image or three for a 3D one. `scale` instead follows the render size,
  `[0.5, 0.5]` is half the screen. Set exactly one of them.
- `clear` is `true` (default) to zero the image every frame, or `false` when your compute pass overwrites all of it
  or keeps history.
- Same name rules as targets, and an image can't share a name with a target.

## Buffers

```json5
buffers: {
    exposure: { size: 16 },
    tileLights: { size: 64, scale: [0.0625, 0.0625] },
},
```

A buffer is GPU memory your shaders read and write as a `buffer` block. Any pass can use one, compute or not.

- `size` is in bytes. With `scale` it's bytes per pixel instead, and the buffer follows the render size:
  `[0.0625, 0.0625]` is one entry per 16x16 tile.
- Buffers start zeroed and keep their content between frames. Nothing clears them, so a buffer can carry state, like
  an exposure that eases toward the scene brightness. A buffer with `scale` starts over when the window size changes.
- Up to 16 buffers. Same name rules as targets.

A pass lists a buffer in `reads` when it only reads it, in `writes` when it writes it. Not both: writing passes read
too. The shader declares the block with the buffer's name and Avel fills in the layout:

```glsl
buffer exposure {
    float average;
    float target;
};
```

The layout is `std430` unless you write `layout(std140)` yourself. A pass can't use a buffer it doesn't list.

## Textures

```json5
textures: {
    grain: "textures/grain.png",
    lut: {
        file: "textures/lut.bin", format: "RGBA8", size: [32, 32, 32],
        pixelFormat: "RGBA", pixelType: "UNSIGNED_BYTE",
    },
},
```

A texture is an image file from your pack that passes read. Paths are relative to `shaders/`. A path with a `:` is a
resource location instead, like `minecraft:textures/block/stone.png`.

- A plain path loads a PNG as a `sampler2D`. A `grain.png.mcmeta` next to it turns on `blur` and `clamp`, as in
  resource packs.
- Raw files need `format`, `size` (one to three numbers, which also picks 1D, 2D or 3D), `pixelFormat` and
  `pixelType`, the same words OpenGL uses: `RED`, `RG`, `RGB`, `RGBA`, `RED_INTEGER` and so on, `UNSIGNED_BYTE`,
  `HALF_FLOAT`, `FLOAT` and so on. An integer `format` gives an `isampler` or `usampler`. Raw files must be in the
  pack.
- Put a texture in a pass's `reads` and it shows up under its name, like targets.

`examples/Avel` dithers the final image with a small noise texture to hide banding in the sky.

## Dimensions

```json5
dimensions: {
    nether: ["minecraft:the_nether"],
    caves: ["mymod:caves", "mymod:deep_caves"],
},
```

Each key is a folder in `shaders/` and lists the dimensions that use it. A folder holds replacements for some
shader files, at the same paths: `shaders/nether/composite/fog.fsh` replaces `composite/fog.fsh` in the nether.
Everything you don't replace comes from `shaders/`. The passes, targets and options stay the same everywhere, so a
folder only changes what a shader does, not what runs.

Dimensions no folder lists use `shaders/`. A `"*"` entry catches every dimension no other folder names. A file in a
folder that no pass uses is an error, so a typo in a path doesn't silently do nothing.

## Passes

Passes run in the order you list them, within their stage. Stages always run in this order: `setup`, `begin`,
`shadow`, `shadowcomp`, `prepare`, gbuffers, `deferred`, `composite`, `final`. So it doesn't matter where in the
list you put the shadow pass, but two `composite` passes run in the order they're written.

```json5
{
    type: "composite",
    shader: "composite/bloom",
    when: "BLOOM",
    reads: ["sceneTex"],
    mipmaps: ["sceneTex"],
    writes: ["sceneTex"],
},
```

| Key | Required | What it is |
|---|---|---|
| `type` | yes | Where it runs, see below. |
| `shader` | yes | File path inside `shaders/`, without the extension. |
| `name` | no | Unique pass name. Defaults to `shader`. Only needed when two passes share a shader. |
| `when` | no | Condition. The pass only exists when it's true. |
| `reads` | no | Targets, images, textures and buffers this pass uses. |
| `writes` | depends | Targets this pass renders into, in output order. Images on compute passes. Buffers anywhere. |
| `mipmaps` | no | Targets to build mipmaps for right before this pass. |
| `blend` | no | Blend mode for the whole pass, or per target. |
| `dispatch` | compute only | Work group count. |

### Types

- Screen stages: `setup`, `begin`, `shadowcomp`, `prepare`, `deferred`, `composite`. Run as many as you want.
  `shadowcomp` passes write shadow targets, the others screen targets.
- `final`: draws to the screen. One at most. `writes` takes buffers only.
- `shadow`: renders the shadow map. One at most. It writes depth, plus the shadow targets in `writes`. Shadow variants
  work too: `shadow/cutout`, `shadow/solid` and so on.
- Geometry: `gbuffers/<what>`, like `gbuffers/terrain`, `gbuffers/water`, `gbuffers/entities`, `gbuffers/skybasic`,
  `gbuffers/textured`, `gbuffers/basic`. One pass per type. If a type is missing, Avel falls back the same way
  classic packs do: `gbuffers/terrain` falls back to `gbuffers/textured_lit`, then `gbuffers/textured`, then
  `gbuffers/basic`. So a small pack can cover everything with `basic` and `textured`.
- Distant Horizons LODs: `gbuffers/dh_terrain`, `gbuffers/dh_water` and `shadow/dh`. Without them LODs draw with
  `gbuffers/terrain`, `gbuffers/water` and `shadow`. Avel skips these passes when the mod isn't installed. LOD depth
  is in the scene depth unless the pack has `gbuffers/dh_terrain` or `gbuffers/dh_water` and a screen pass declares
  `dhProjection`: such a pack composes the LODs itself (opaque and translucent) from
  `dhDepthTex`, as Iris packs do. Screen passes read `gbufferProjection`, `gbufferProjectionInverse` and `far` of the
  scene depth, and LODs drawn through `gbuffers/terrain` or `gbuffers/water` read the LOD projection under those names.
  The vertex shader reads the LOD material as `dhMaterialId`, the LOD water transparency is in the vertex color alpha.

### Shader files

`shader: "composite/bloom"` means `shaders/composite/bloom.vsh` plus `shaders/composite/bloom.fsh`. Screen passes
can skip the `.vsh`, Avel then uses its own fullscreen triangle. If `shaders/composite/bloom.csh` exists
instead, the pass is a compute pass. `setup` passes must be compute, geometry, `shadow` and `final` passes can't be.

### when

A preprocessor expression over your options, the same thing you'd write after `#if`:
`"BLOOM"`, `"GODRAYS && SHADOWS"`, `"PIXEL_SHADOWS > 0"`. A pass that is off is not in the list. The next
`composite` takes its slot, so turning bloom off costs nothing, not even an empty draw.

### reads, writes, mipmaps

`reads` is the list of targets and images the shader samples. Each one shows up in the shader under its own name, with
the right sampler type, so you don't declare it yourself.

`writes` maps fragment outputs to targets by position: `layout(location = 0) out` goes to the first target,
`location = 1` to the second. Geometry and screen passes need at least one. `final` takes no targets, `shadow` takes
shadow targets or none.

On a compute pass `writes` lists images instead. Each one shows up as an `image2D` (or `uimage2D`, `image3D` and so on)
with its format already set, so `imageStore(cloudMap, texel, value)` works as written, and so does `imageLoad` for
read-modify-write. Don't put the same image in `reads` too. Compute passes can't write targets.

`mipmaps` builds the mip chain of a target before the pass runs, for `textureLod` blurs like bloom.

### blend

Same blend syntax as classic packs: `"off"`, or four factors like
`"SRC_ALPHA ONE_MINUS_SRC_ALPHA ONE ONE_MINUS_SRC_ALPHA"`.

```json5
blend: "off",                     // the whole pass
blend: { waterTex: "off" },       // only this target, the others keep the default
```

### dispatch

Compute passes say how many work groups to launch. Either fixed: `dispatch: { groups: [64, 64, 1] }`, or as a scale
of the screen size: `dispatch: { scale: [0.5, 0.5] }`. `local_size` stays in the shader as usual.

`examples/Avel` uses this for clouds: `prepare/clouds` writes the cloud shape of every cell around the
player into `cloudMap`, and `composite/fog` reads it while ray marching instead of computing noise per step.

## GLSL

Native shaders are `#version 450 core`. No compatibility profile, no `gl_Vertex`, no `gl_FragData`.

What Avel gives you without any include:

- Vertex inputs as functions: `avel_vertex_position()`, `avel_vertex_color()`, `avel_vertex_uv0()`,
  `avel_vertex_uv2()` (lightmap), `avel_vertex_normal()`, `avel_vertex_entity()` (block or entity id),
  `avel_vertex_mid_tex()`. They hide the difference between vanilla, Sodium and Distant Horizons vertex formats.
- The matrices of the current draw: `modelViewMatrix`, `projectionMatrix`, `normalMatrix`, `textureMatrix`.
- All standard shader-pack uniforms: `gbufferModelView`, `cameraPosition`, `frameTimeCounter`, `viewWidth`,
  `shadowModelView`, `sunPosition`, `rainStrength` and the rest.
- Your options as `#define`s and your custom uniforms.
- In screen passes, `texcoord` from the built-in vertex shader. Declare it as `layout(location = 0) in vec2 texcoord;`.
- In fragment shaders, `avel_isAlphaTested`: `false` when the draw can't have see-through texels (solid terrain,
  Distant Horizons LODs). Guard your alpha `discard` with it: `if (avel_isAlphaTested && albedo.a < 0.1)`.
  When it's `false` in a terrain pass, depth is tested before your shader runs, so hidden fragments cost nothing;
  `discard` and `gl_FragDepth` don't change depth there.

The Avel GLSL library has the helpers most packs end up writing anyway. Include what you need:
`#include "/avel/space.glsl"` for view and world space conversions, `/avel/gbuffer.glsl` for normal packing,
`/avel/shadow.glsl` for shadow distortion, `/avel/sky.glsl`, `/avel/water.glsl`, `/avel/noise.glsl` and more.
These paths always point to the mod's copy, so a pack can't shadow them by accident.

### Bindings

Don't write `binding =` yourself. Avel generates every binding from the manifest:

- binding 0 is the frame uniform block, binding 1 your custom uniforms;
- samplers start at binding 2, in the order the shader declares them: your `reads` first, then built-ins
  like `gtexture`, `lightmap`, `depthtex0` or `shadowtex0` that you declare as plain `uniform sampler2D gtexture;`;
- images written by a compute pass start at image binding 0, in `writes` order;
- buffers get the storage binding of their position in `buffers`, the same in every pass.

Explicit bindings are what SPIR-V needs. Avel still renders through OpenGL today, but every native shader
already compiles to SPIR-V, and the test suite checks that for both example packs. Two rules keep that true:

- one sampler per `uniform` line;
- no names that are keywords in GLSL 450. `sample` is the usual one: fine in old 330 code, an error here.

`uniform sampler3D avel_movedBlocks;` (`movedBlocks` in AvelSL) holds the world blocks covered by moving block
spaces such as Sable ships this frame: a 128³ ring indexed by world block coordinates `& 127`, read it with
`texelFetch`. A texel's `.a` is 1 where a moving block is and 0 elsewhere, `.rgb` is that block's sRGB map color.

## Block ids

`shaders/block.properties` works as in classic packs: `block.10002 = short_grass tall_grass fern`. The number shows
up in `avel_vertex_entity().x`.

## Not in format 1

- Writing targets from compute passes. Write an image or a buffer instead.
- Passes that only exist in one dimension. Branch on the `dimension` uniform, or make the pass's `when` an option.
