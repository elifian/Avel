# Native Packs

A native pack is a shader pack written in [AvelSL](AvelSL.md): a folder (or zip) of `.avsl` modules and a two-line `avel.json5` that marks it as native and names the root module. Avel loads a pack with the marker as native; without it the pack loads the classic way, from `shaders.properties` and file names. AvelSL is the only native format: `format` must be `2`, and any other value is reported as a problem on the pack screen.

```json5
{
    format: 2,
    source: "pack.avsl",
}
```

The marker sits in `shaders/` or, when the pack has no `shaders/` folder, at its root. The root then stands in for `shaders/`, so paths on these pages that start at `shaders/` start at the root. Both examples use this layout.

Classic packs spread one idea over five places: `const` lines hidden in comments, `RENDERTARGETS` comments, `composite3.fsh`, `program.composite3.enabled`, `#define` lines with the allowed values in a comment. An AvelSL pack declares each thing once, with a type: an option with its values, a target with its format, a pass with what it draws and where it writes. The checker reads the whole pack before it reaches the game and reports every mistake with its file and line.

Two working examples live in the repo:

- `examples/AvelReference` is the smallest useful pack, the place to start.
- `examples/Avel` is the full one: shadows, water, reflections, fog, light shafts, bloom, lava, profiles and menus. It is the [Built-in Pack](Built-in-Pack.md) `Avel <version>`, named after the mod version.

## Reloading while working

You can edit a pack without restarting the game. Avel watches the selected pack (folder or zip) and its `<pack>.txt` option file and reloads the pack a moment after a save, with the world still loaded. The `R` key (the "Reload Shader Pack" key) does the same. `watchPack: false` in `config/avel/client.json5` turns the watching off. `dumpShaders: true` in the same file writes every shader as compiled to `shaderpacks/avsl_dump/<pack>/`, handy when a line number in an error makes no sense.

## A first pack

The `avel.json5` above plus this `pack.avsl` is a working pack. It draws the world with the vanilla lightmap and turns it grey on demand:

```avelsl
option bool GREY = false;

target sceneTex : RGBA16F;

pass world draws(default) {
    vertex {
        position = projectionMatrix * modelViewMatrix * vertex.position;
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        out vec2 lightUv = vertex.uv2;
        out vec4 tint = vertex.color;
    }
    fragment {
        vec4 albedo = texture(gtexture, uv) * tint;
        if (albedo.a < 0.1) discard;
        sceneTex = vec4(albedo.rgb * texture(lightmap, lightUv).rgb, albedo.a);
    }
}

pass final {
    fragment {
        vec3 color = texture(sceneTex, screen.uv).rgb;
        screen.color = vec4(GREY ? vec3(avel.luminance(color)) : color, 1.0);
    }
}
```

`draws(default)` takes every kind of geometry no other pass claims, except the far classes of mod geometry sources (`far_terrain`, `far_water`), which draw as terrain unless a pass lists them. A pass with only a `fragment` block is a fullscreen pass; passes run in the order they are declared. The frame result is the pass that writes `screen.color`. `GREY` goes into the program as a constant, so flipping it relinks `final` alone.

## The reference pack

`examples/AvelReference` is the same pack grown to what a real pack usually starts with:

```text
avel.json5          marker
pack.avsl           target and passes
options.avsl        VIGNETTE, SATURATION and the main screen
lang/en_us.avsl     menu texts, one text block per language
lang/ru_ru.avsl
```

- `options.avsl` declares `option bool VIGNETTE = true;` and `option float SATURATION = 1.00 range(0.00, 2.00, 0.05) slider;`, and `screen main { VIGNETTE, SATURATION }` lays out the menu. Without screens the menu lists every option.
- `lang/*.avsl` give the options their names for players: `text en_us { option.VIGNETTE = "Vignette"; ... }`. Each file imports `/options.avsl`, so the checker can tell that every key names an option that exists.
- `pass sky draws(sky)` draws the sky plane and, like vanilla, fogs it towards the horizon when `renderStage == MC_RENDER_STAGE_SKY`.
- `pass lines draws(lines)` draws block outlines and other lines in their vertex colour.
- `pass basic draws(basic)` draws leashes and debug shapes, the geometry drawn without a texture, in their vertex colour.
- `pass textured draws(default)` draws everything else with the vanilla lightmap.
- `pass grade` reads and writes `sceneTex`: saturation, then a vignette under `if (VIGNETTE)`. A pass may sample the target it writes; the graph accounts for it.
- `pass final` copies `sceneTex` to the screen.

## The full pack

`examples/Avel` shows how a large pack stays readable:

```text
avel.json5
pack.avsl            world and shadow settings, the scene passes, imports in the order passes run
options.avsl         every option, grouped by screen, with the roles the host reads
resources.avsl       targets, the cloud map image, textures and the CPU uniforms biome fades use
screens.avsl         profiles POTATO to ULTRA and every screen
menu.avsl            menu colours, then the layers in draw order
lang/en_us.avsl      menu texts
lang/ru_ru.avsl
lib/                 shared functions: lighting, sky, clouds, fog, water, lava, materials
passes/              fullscreen passes: reflections, lava sparks and heat, fog, light shafts, final
menu/                one module per menu layer
textures/            dither, storm noise
```

- Scene passes sit in `pack.avsl`, and each fullscreen pass has its own module in `passes/`, imported where the pass runs. Shared code lives in `lib/`, and a module imports only what it uses.
- `shadow when(SHADOWS) view(shadow) draws(default)` is the shadow map. The `shadow` block takes its resolution, distance and distortion from the pack's options, and `role(...)` ties Avel's own settings to them.
- `terrain` writes colour, normal and surface data with `blend(surfaceTex: off)`. Solid terrain leaves lighting to the fullscreen `lighting` pass; everything else is lit where it is drawn.
- `clouds when(CLOUDS) groups(cloudMap)` is a compute pass that fills a `keep` image once per frame. On GL 3.30 and 4.10, which lack compute shaders, Avel turns the pass off and says so in the pack's warnings.
- `reflections` reads last frame's picture with `previous(historyTex)`. Fog, the Nether storm and the End nebula are split by `dimension` declarations, so the frame of each dimension holds only its own code.
- Each menu layer is a module in `menu/` with `pages(...)`, so the water screen shows water and the night light screen the moon.

## Block ids

Block, item and entity ids are declared in the source: `blocks BLOCK_WATER("minecraft:water", "minecraft:flowing_water");` in `lib/common.avsl` of `examples/Avel`. `BLOCK_WATER` is an `int` that vertex blocks compare with `vertex.entity.x`. The loader picks the numbers and hands them to the host itself, so the pack needs no `block.properties`. See [AvelSL: Worlds](AvelSL-Worlds.md#blocks-items-and-entities).

## Mods and native packs

Mods reach a native pack through the same graph edits as any other. Their shader hooks wrap the entry points of the scene passes, but only on OpenGL: Vulkan, and so Minecraft 26.3, runs none of them. An injection a mod toggles with `activeWhile` costs nothing while it is off. A pass with exactly one vertex and one fragment entry point takes every hook: `FRAGMENT_AFTER` sees each output of the entry point as `avel_out_<location>` and the output of the target with `surface(color)` as `avel_gcolor`, and `SURFACE` reads and writes the fields the pass's targets declare with `surface(...)`. Other passes take only injections that touch the vertex stage alone (no varyings, fragment hooks or `replaceAlbedo`). Shadow and sky draws skip `SURFACE`, as in a classic pack. Mod screen passes go to the same stages as in a classic pack (`AvelPassStages.ofNative`).

## Classic packs

Classic packs load as they are. The pack screen can convert one to AvelSL (the "Convert to AvelSL" button on a pack that is not native yet), and the pipeline editor saves its changes into the `shaderpacks` folder. The converted pack goes to the folder `<pack> AVSL` next to the original, and its `CONVERSION.md` lists what was left out and why. Converting again replaces that folder; when the current Avel made it, the screen asks first, since it may hold your edits. A folder an older Avel converted does not load: the pack list asks to convert the original again, and doing so replaces the folder. A mod learns whether the loaded pack is native from `AvelPackInfo.isNative()`.

See also: [AvelSL](AvelSL.md), [AvelSL: Options](AvelSL-Options.md), [Moving from Iris](Moving-from-Iris.md), [API: Shaders](API-Shaders.md)
