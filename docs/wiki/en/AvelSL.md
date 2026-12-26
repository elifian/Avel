# AvelSL

AvelSL is the language native Avel packs are written in. Where an Iris pack is a pile of preprocessed GLSL files, an AvelSL pack is a set of typed modules. Options, targets, passes and the code of every stage live in one language, and the whole pack is checked before the first line of GLSL exists. These pages assume you already know GLSL and Iris packs.

`AvelSlDocsTest` runs every code block marked `avelsl` on the AvelSL pages and on [Native Packs](Native-Packs.md) through the same checker the pack loader uses. Messages on [AvelSL: Errors](AvelSL-Errors.md) are quoted word for word.

| Page | Covers |
| --- | --- |
| [Native Packs](Native-Packs.md) | The marker file, a first pack, the two example packs, mods and native packs |
| [AvelSL: Options](AvelSL-Options.md) | Options, live options, `world` and `shadow` settings, menu screens, profiles, texts, layers |
| [AvelSL: Worlds](AvelSL-Worlds.md) | Dimensions, blocks, items and entities |
| [AvelSL: Resources](AvelSL-Resources.md) | Targets, surface fields, images, buffers, history |
| [AvelSL: Passes](AvelSL-Passes.md) | Scene, fullscreen and compute passes, `draws`, conditions |
| [AvelSL: Stages](AvelSL-Stages.md) | Stage blocks, interpolants, built-ins, types, interfaces and generics |
| [AvelSL: Uniforms](AvelSL-Uniforms.md) | Custom uniforms, host textures, render stages, frame and draw uniforms |
| [AvelSL: Library](AvelSL-Library.md) | The `avel` function library |
| [AvelSL: Core Shaders](AvelSL-Core-Shaders.md) | `shader` blocks and core shaders for mods |
| [AvelSL: Errors](AvelSL-Errors.md) | The exact messages of the checker |
| [AvelSL: Levels and Limits](AvelSL-Levels-and-Limits.md) | Capability levels, limits |
| [Moving from Iris](Moving-from-Iris.md) | Iris constructs and their AvelSL form |

## A complete small pack

Terrain, one lighting pass, bloom and the frame output. Copy the four modules below, together with the `avel.json5` from [Native Packs](Native-Packs.md), as they are.

`options.avsl`:

```avelsl path=options.avsl
option bool BLOOM = true role(bloom);
option float BLOOM_STRENGTH = 0.6 range(0.0, 2.0, 0.1) slider;
option int BLOOM_TAPS = 4 range(1, 8, 1);
option bool SHADOWS = true role(shadows);
option int SHADOW_RESOLUTION = 2048 values(1024, 2048, 4096) role(shadow_resolution);
option live float EXPOSURE = 1.0 range(0.25, 4.0, 0.25);
option live bool VIGNETTE = true;
```

`resources.avsl`:

```avelsl path=resources.avsl
uniform float dryBiome = smooth(1, if(in(biome_category, CAT_DESERT, CAT_MESA), 1.0, 0.0), 8, 8);

target sceneTex : RGBA16F clear(fog) mipmaps;
target normalTex : RGBA16;
target historyTex : RGBA16F;
target hazeTex : RGBA16F scale(0.5, 0.5);
target frameTex : RGBA8 output;
```

`passes/light.avsl`:

```avelsl path=passes/light.avsl
import "/options.avsl";
import "/resources.avsl";

pass lighting {
    fragment {
        vec4 color = texture(sceneTex, screen.uv);
        if (texture(depthtex0, screen.uv).r < 1.0) {
            vec3 normal = avel.decodeNormal(texture(normalTex, screen.uv));
            vec3 sunDirection = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
            float sun = max(dot(normal, sunDirection), 0.0);
            color.rgb *= 0.35 + sun * avel.daylight() * (1.0 + dryBiome * 0.2);
        }
        sceneTex = color;
    }
}
```

`pack.avsl`, the root:

```avelsl path=pack.avsl
import "options.avsl";
import "resources.avsl";

world {
    clouds = fast;
    sunPathRotation = 20.0;
}

shadow {
    resolution = SHADOW_RESOLUTION;
    distance = 128.0;
    hardwareFiltering = true;
}

profile LOW {
    BLOOM = false;
    SHADOWS = false;
    SHADOW_RESOLUTION = 1024;
}

profile HIGH : LOW {
    BLOOM = true;
    SHADOWS = true;
    SHADOW_RESOLUTION = 4096;
}

screen main { profile, empty, BLOOM, BLOOM_STRENGTH, SHADOWS, SHADOW_RESOLUTION, EXPOSURE, VIGNETTE }

pass shadow when(SHADOWS) view(shadow) draws(default) {
    vertex {
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        position = projectionMatrix * modelViewMatrix * vertex.position;
    }
    fragment {
        if (texture(gtexture, uv).a < 0.1) discard;
    }
}

pass terrain draws(terrain_solid, terrain_cutout_mipped, terrain_cutout) {
    vertex {
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        out vec2 lightUv = vertex.uv2;
        out vec4 tint = vertex.color;
        out vec3 viewNormal = normalize(mat3(normalMatrix) * vertex.normal);
        position = projectionMatrix * modelViewMatrix * vertex.position;
    }
    fragment {
        vec4 albedo = texture(gtexture, uv) * tint;
        if (fragment.alphaTested && albedo.a < 0.1) discard;
        vec3 light = texture(lightmap, lightUv).rgb;
        sceneTex = vec4(avel.toLinear(albedo.rgb) * light, albedo.a);
        normalTex = avel.encodeNormal(mat3(gbufferModelViewInverse) * viewNormal);
    }
}

import "passes/light.avsl";

vec3 brightPart(vec3 color) {
    return max(color - 1.0, vec3(0.0));
}

pass bloom when(BLOOM) mipmaps(sceneTex) {
    fragment {
        vec4 color = texture(sceneTex, screen.uv);
        vec3 glow = vec3(0.0);
        for (int level = 2; level <= 6; level++) {
            glow += brightPart(textureLod(sceneTex, screen.uv, float(level)).rgb);
        }
        color.rgb += glow * (BLOOM_STRENGTH / 5.0);
        sceneTex = color;
    }
}

pass final {
    fragment {
        vec3 color = texture(sceneTex, screen.uv).rgb * EXPOSURE;
        if (VIGNETTE) color *= 1.0 - 0.4 * dot(screen.uv - 0.5, screen.uv - 0.5);
        frameTex = vec4(pow(color / (color + 1.0), vec3(1.0 / 2.2)), 1.0);
    }
}
```

Passes run in the order they are written, and an `import` puts the imported module's passes where the import stands. That is why `lighting` sits between `terrain` and `bloom`. The snippets on the other AvelSL pages are checked as modules that import this pack's `options.avsl` and `resources.avsl`, so they can use `sceneTex`, `BLOOM` and the rest without declaring them.

## Pack layout

A native pack is a folder of `.avsl` modules. The root module is `pack.avsl`, the others are reached through `import`, so the folder layout is up to you:

```text
pack.avsl            root: world and shadow settings, passes, imports
options.avsl         option declarations
resources.avsl       targets, images, textures, custom uniforms
passes/light.avsl    a module that holds passes
lib/                 functions and structs
menu/                menu layers
```

Textures named by a `texture name = "path"` declaration are read from the pack: `"textures/dither.png"` is a file of the pack, and `"minecraft:textures/block/lava_still.png"` is a resource of the game. AvelSL does not use `.properties` files, `shaders.properties` keys or `#include`.

## Modules and imports

```avelsl fragment
import "passes/light.avsl" as light;
```

A path starting with `/` is relative to the pack root. Any other path is relative to the folder of the importing module, and `..` works. Without `as`, every exported name of the module comes into scope unqualified. With `as alias`, the names are reached as `alias.name`, for functions as well as constants and resources.

Rules:

- Imports are not transitive. A module sees what it imports itself, never what its imports import. That is why `passes/light.avsl` above imports `options.avsl` and `resources.avsl` again.
- When two imports export the same name, the first use of the name is an error; import one of the modules with `as`. Functions are the exception: overloads from several modules merge.
- A module's own name wins over an imported one.
- Importing a module twice in one file is an error, and so is an import cycle; the message prints the whole chain.
- Everything is exported unless it is `private`. `private` applies to structs, interfaces, constants and functions.
- Declarations may come in any order and functions need no prototypes.

Two modules are imported into every module without an `import` line:

| Module | Name in code | Holds |
|---|---|---|
| the host prelude | none, names are unqualified | frame and draw uniforms, host textures, environment constants (see [AvelSL: Uniforms](AvelSL-Uniforms.md#host-textures-and-flags)) |
| the library | `avel` | helper functions such as `avel.toLinear(...)` (see [AvelSL: Library](AvelSL-Library.md)) |

An implicit module sees only the implicit modules above it in the table. Importing either by path is an error ("@avel/avel.avsl is already imported").

See also: [Native Packs](Native-Packs.md), [AvelSL: Options](AvelSL-Options.md), [AvelSL: Passes](AvelSL-Passes.md), [Moving from Iris](Moving-from-Iris.md)
