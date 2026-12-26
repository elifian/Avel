# AvelSL: Stages

A pass holds stage blocks in this order: `vertex`, `tessControl`, `tessEvaluation`, `geometry`, `fragment`. A `compute` block stands alone. Tessellation needs `tessEvaluation`; tessellation and geometry both need `vertex`.

A block is a function body with no parameters and no return value. It reads host uniforms and built-ins and calls any function.

## Interpolants

A value travels from one stage to the next through `out`, declared at the top level of the block:

```avelsl fragment
pass tinted draws(terrain_solid) {
    vertex {
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        out flat int material = vertex.entity.x;
        out noperspective float height = vertex.position.y;
        position = projectionMatrix * modelViewMatrix * vertex.position;
    }
    fragment {
        vec4 color = texture(gtexture, uv);
        if (material == 10001) color.rgb *= 0.5 + height * 0.01;
        sceneTex = color;
    }
}
```

The next stage reads the name as a value. Qualifiers are `flat`, `smooth` (the default), `noperspective` and, in `tessControl`, `patch`. Integer interpolants must be `flat`. There are no `in`, `varying` or `layout` declarations: the previous stage supplies the value, or the pass fails the check.

## Built-ins

There are no `gl_*` names; each stage has its own namespaces.

| Stage | Reads | Writes |
|---|---|---|
| scene `vertex` | `vertex.position` (`vec4`), `vertex.color`, `vertex.uv0`, `vertex.uv2`, `vertex.normal`, `vertex.entity` (`ivec2`), `vertex.midTex`, `vertex.midBlock`, `vertex.tangent` (`vec4`), `vertex.id`, `vertex.instance`, `vertex.dhMaterial` | `position` |
| `tessControl` | `tess.invocation`, `tess.vertices`, `tess.primitive`, `position.in[i]` | `tess.outer[i]`, `tess.inner[i]`, `position[i]` |
| `tessEvaluation` | the same, `tess.coord` (`vec3`), `tess.outer`, `tess.inner` | `position` |
| `geometry` | `position.in[i]`, `geometry.primitive`, `geometry.invocation` | `position` |
| `fragment` | `fragment.coord`, `fragment.front`, `fragment.alphaTested`; in a fullscreen pass also `screen.uv` and `screen.color` | `fragment.depth`, targets, images; `discard` |
| `compute` | `compute.id`, `compute.local`, `compute.group`, `compute.index` (`uvec3`/`uint`), `compute.groups` | images, buffers |

`vertex.uv2` is the lightmap coordinate. `vertex.entity` is the block or entity id pair that Iris calls `mc_Entity`; its `x` is a `blocks` group (see [AvelSL: Worlds](AvelSL-Worlds.md#blocks-items-and-entities)). `vertex.midTex` and `vertex.midBlock` are the `mc_midTexCoord` and `at_midBlock` attributes. `fragment.alphaTested` is a `bool`: whether the host's alpha test applies to the draw. The pack writes the test itself with `discard`.

A scene pass is linked separately for each vertex format it draws. An attribute the format lacks reads as a constant, folded like a plain option, so a branch on it costs nothing:

| Attribute | Without it |
|-------|------------|
| `vertex.position` | `vec4(0.0, 0.0, 0.0, 1.0)` |
| `vertex.color` | `vec4(1.0)` |
| `vertex.uv0` | `vec2(0.0)` |
| `vertex.uv2` | `vec2(248.0 / 256.0)`, full light |
| `vertex.normal` | `vec3(0.0, 1.0, 0.0)` |
| `vertex.tangent` | `vec4(1.0, 0.0, 0.0, 1.0)` |
| `vertex.entity`, `vertex.midTex`, `vertex.midBlock`, `vertex.dhMaterial` | zero |

The `vertex.*` attributes are decoded per host layout by AvelSL modules in `assets/avel/shaders/layout/`: `vanilla.avsl`, `sodium_0.8.avsl`, `sodium_0.5.avsl`, `sodium_0.9.avsl` (26.3), `prelude.avsl` (Flywheel, ChaosLib and addon layouts that read the Iris prelude's `avel_vertex_*()`, GL only), and for Distant Horizons `assets/avel/shaders/compat/distant_horizons/vertex.avsl`. Each module has overloads `vertexPosition`, `vertexColor`, `vertexUv0`, `vertexUv2`, `vertexNormal`, `vertexEntity`, `vertexMidTex`, `vertexMidBlock`, `vertexTangent` and `vertexDhMaterial`, and the parameters are named after the raw attributes of the layout. An attribute no module decodes gets its default from the table, so a layout with no module reads defaults only. Distant Horizons entities are decoded through `avel_dhMaterialBlocks`.

Host modules under `@avel/` have two more declarations that a pack cannot use; both are check errors there. `extern uniform T name[N];` declares a numeric uniform or sized numeric array: it keeps its exact GLSL name, and the host writes it. `extern T name(params);` declares a function with no body, defined by the host GLSL of the layout. That GLSL goes in front of the stage, its `#extension` lines are hoisted, and an optional init function runs first in `main`. This is how Sodium 0.9 reads `gl_BaseInstanceARB`, through `extern avel_baseInstance`.

A built-in exists only in its own stages. Reading `fragment.coord` in a vertex block gives "fragment.coord is not available in the vertex block of a pass".

## Statements and types

The type system is GLSL 4.5 without double precision and atomic counters. `if`, `for`, `while`, `do`, `switch`, `break`, `continue`, `return`, ternaries, swizzles, arrays and struct constructors work as in GLSL, with the same implicit conversions (`int` to `uint` to `float`). Built-in functions follow GLSL 4.5:

- `texture`, `textureLod`, `texelFetch`, `textureGather`, `textureSize` and the rest exist per sampler type, `imageLoad`, `imageStore` and `imageAtomic*` per image type.
- `dFdx`, `dFdy`, `fwidth` and `interpolateAt*` work in fragment blocks only.
- `EmitVertex` and `EndPrimitive` work in geometry blocks only.
- `barrier` works in compute and `tessControl` blocks; `memoryBarrierShared` and `groupMemoryBarrier` in compute blocks.

Constants and functions:

```avelsl
const float PI = 3.14159265;
const vec3 CORNERS[2] = vec3[](vec3(0.0), vec3(1.0));

float wave(vec2 p, float time) {
    float sum = 0.0;
    for (int i = 0; i < 2; i++) sum += sin(dot(p, CORNERS[i].xy) + time);
    return sum;
}
```

The size of an array may be an `int` option, or a constant computed from options, as long as it is at least 1 for every value of the option. Such an array has no constructor.

```avelsl fragment
float spread() {
    float weights[BLOOM_TAPS];
    for (int i = 0; i < BLOOM_TAPS; i++) weights[i] = 1.0 / float(BLOOM_TAPS);
    return weights[0];
}
```

Parameters may be `in`, `out` or `inout`. There are no prototypes and no recursion ("recursion is not allowed in shaders: a(float) -> b(float) -> a(float)"). A function cannot take the name of a built-in. It may read host uniforms but not stage built-ins like `fragment.coord` ("fragment.coord is only available in stage blocks"), so pass those in as arguments. A function that writes a target can be called only from fragment blocks of passes ("paint() writes target t, which only fragment blocks of passes can write"). A constant is folded at check time from literals, other constants and built-in functions, never from a function of the pack ("a call of f is not a constant").

A module-level `shared` variable (`shared vec4 tile[10][10];`) is work group memory. Only compute blocks may use it, directly or through the functions they call; any other stage gives "shared X, which pass/P/STAGE cannot use".

## Interfaces and generics

Interfaces give a pack material types at no runtime cost: a generic function is instantiated once per struct it is called with, so every call compiles to plain GLSL.

```avelsl
interface Surface {
    vec3 albedo();
    float roughness();
}

struct Stone : Surface {
    vec3 tint;
    vec3 albedo() { return tint; }
    float roughness() { return 0.9; }
};

struct Metal : Surface {
    vec3 tint;
    float polish;
    vec3 albedo() { return tint * 0.15; }
    float roughness() { return 1.0 - polish; }
};

private float highlight(float roughness, float facing) {
    return pow(facing, 2.0 / max(roughness, 0.05));
}

vec3 shade<T : Surface>(T surface, float facing) {
    return surface.albedo() * (0.3 + facing) + vec3(highlight(surface.roughness(), facing));
}

vec3 sample() {
    return shade(Stone(vec3(0.5)), 0.7) + shade(Metal(vec3(0.8), 0.9), 0.7);
}
```

- An interface lists methods with no body. Methods cannot be overloaded, and their parameters cannot be `out` or `inout`.
- A struct names the interfaces it implements after `:`; the checker verifies every method and its signature.
- A type parameter has a bound, `T : Surface`, or several, `T : Surface & Tinted`. The parameter must be the type of at least one parameter of the function, so the call can infer it. A call whose argument does not implement the bound reports "no overload of X takes (...)".
- Interfaces and structs are exported like everything else unless `private`.

See also: [AvelSL](AvelSL.md), [AvelSL: Passes](AvelSL-Passes.md), [AvelSL: Uniforms](AvelSL-Uniforms.md), [AvelSL: Errors](AvelSL-Errors.md)
