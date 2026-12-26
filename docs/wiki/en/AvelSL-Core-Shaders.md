# AvelSL: Core Shaders

## Core shader blocks

A `shader` block replaces a vanilla shader of the game: the menu, the GUI, entities the pack does not draw and similar. A module may hold one.

```avelsl
texture mask = 3;

shader {
    vertex {
        out float height = vertex.position.y;
    }
    fragment {
        color.rgb *= 0.5 + 0.5 * clamp(height, 0.0, 1.0);
        emission = color.a;
    }
}
```

The `vertex` block sees `vertex.position`, `color`, `uv0`, `uv2`, `normal` and `id`, and writes `position`. The `fragment` block reads and writes `color`, writes `emission`, and reads `fragment.coord` and `fragment.front`. Only the two blocks exist. Textures bind to the vanilla texture units 0 to 11 with `texture name = N;`. The block takes two attributes. `lighting(entity | lightmap | none)` defaults to entity lighting. `family(...)` names one of the program families of the mod API (`entities` by default) and decides which pack programs the shader is merged with.

## Core shaders for mods

A mod ships a core shader as `assets/<namespace>/shaders/core/<name>.avsl`. It replaces the vanilla shader `<namespace>:<name>`. Without a pack it runs as an ordinary vanilla shader; with a pack Avel merges it with the pack's program of the same family. The file holds `uniform` declarations, `texture name = N;` units, functions and exactly one `shader` block. It sees the host uniforms of the game version and the textures `gtexture`, `overlay` and `lightmap` (units 0 to 2) without importing anything.

A `uniform` here is a value the mod sets: `float`, `vec2`, `vec3`, `vec4`, `int`, `ivec2` or `ivec3`, optionally with a default. The default is an expression evaluated on the CPU, and it may read the defaults of uniforms declared before it. All uniforms go into one std140 block, `AvslUniforms`, and the mod fills it by name through `api.coreShaders().uniforms(id)`. A name may not match a host uniform or a `SamplerN`. Options, passes, layers, menus, materials and any other pack declaration in a core shader file are errors. A file with errors goes to the log once, and the shader stays vanilla. The mod side is in [API: Shaders](API-Shaders.md).

See also: [AvelSL](AvelSL.md), [AvelSL: Uniforms](AvelSL-Uniforms.md), [API: Shaders](API-Shaders.md)
