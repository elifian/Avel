# AvelSL: Passes

The three kinds of pass, their attributes and what each one draws or dispatches.

## Kinds and attributes

```text
pass name attribute... { stage blocks }
```

The name is one word. `composite.bloom`, `gbuffers.terrain` and the other slot names of Iris do not exist here: passes run in the frame in the order their `pass` blocks are written. Names are unique across the pack.

The kind of a pass follows from its blocks:

| Blocks | Kind | Runs as |
|---|---|---|
| a `vertex` block, optionally tessellation, geometry and a `fragment` | scene | draw calls of the geometry classes it lists |
| only a `fragment` block | fullscreen | one triangle over the whole target (or a part of it) |
| `compute(x[, y[, z]]) { ... }` alone | compute | a dispatch |

Attributes by kind:

| Attribute | Scene | Fullscreen | Compute |
|---|---|---|---|
| `when(cond)` | yes | yes | yes |
| `mipmaps(target, ...)` | yes | yes | yes |
| `draws(...)` | required | no | no |
| `view(main \| shadow)` | yes | no | no |
| `depth(...)` | yes | no | no |
| `blend(...)` | yes | yes | no |
| `scale(...)` | no | yes | yes |
| `groups(...)` | no | no | required unless `scale` |
| `once` | no | no | yes |

Repeating an attribute is an error, and so is an unknown one.

## Scene passes: draws and geometry classes

`draws(class, ...)` lists what the pass draws. `draws(default)` takes every class of its view that no other pass draws, except the far ones, and accepts no other class beside it.

| Segment of the frame | Classes |
|---|---|
| opaque terrain | `sky`, `celestial`, `far_terrain`, `terrain_solid`, `terrain_cutout_mipped`, `terrain_cutout` |
| opaque objects | `entities`, `block_entities`, `lines`, `basic`, `destroy_overlay`, `opaque_particles`, `early_particles` |
| hand | `hand_solid` |
| translucent | `translucent_entities`, `far_water`, `terrain_translucent`, `tripwire`, `lightning`, `particles`, `clouds`, `weather`, `world_border` |
| after the translucents | `hand_translucent` |

The host draws the segments in this order, and a scene pass cannot reorder them. A pass with classes of several segments splits into one part per segment: the first part runs where the pass is written, each later part where the host draws its segment. A pass written after the one it depends on cannot run between earlier host segments; the loader refuses such a pack and names both passes.

`lines` covers the block outline and other textured lines; `basic` covers untextured geometry: leashes, debug shapes and what Iris sends to `gbuffers_basic`. Like every class but the far ones, `basic` goes to `draws(default)` when no pass lists it.

`far_terrain` and `far_water` are the opaque and translucent layers of geometry that mods add, such as Distant Horizons LODs. Only a pass that lists them draws them; without one, that geometry draws with the pass that draws `terrain_solid` or `terrain_translucent`.

The shadow view draws only the classes that cast shadows: `terrain_solid`, `terrain_cutout_mipped`, `terrain_cutout`, `entities`, `block_entities`, `terrain_translucent`, `tripwire`, `translucent_entities` and `lightning`. A shadow pass with `far_terrain` also draws the shadows of that geometry.

```avelsl fragment
pass water draws(terrain_translucent) depth(less_equal, readonly) blend(alpha, normalTex: off) {
    vertex {
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        position = projectionMatrix * modelViewMatrix * vertex.position;
    }
    fragment {
        vec4 water = texture(gtexture, uv) * vec4(0.4, 0.7, 1.0, 0.6);
        sceneTex = water;
        normalTex = vec4(0.0);
    }
}
```

- `view(main)` is the default. `view(shadow)` draws into the shadow map.
- `depth(off)` turns the depth test off. `depth(compare)` takes `never`, `less`, `equal`, `less_equal`, `greater`, `not_equal`, `greater_equal` or `always`, optionally followed by `readonly`. A scene pass defaults to the host's depth test; every other pass has none.
- `blend(off)`, `blend(alpha)`, `blend(add)`, `blend(src dst)` and `blend(srcColor dstColor srcAlpha dstAlpha)` set the blending, with OpenGL factor names (`ONE`, `SRC_ALPHA`, `ONE_MINUS_SRC_ALPHA`, ...) written bare. A target name with a colon sets the blending for that target alone: `blend(alpha, normalTex: off)`. It must be a target the pass writes, named once. A scene pass without `blend` keeps the host's blending for each geometry class; fullscreen passes default to `off`.

## Fullscreen passes

```avelsl fragment
pass corner when(BLOOM) scale(0.5, 0.0, 0.0) blend(add) {
    fragment {
        hazeTex = vec4(texture(sceneTex, screen.uv).rgb * 0.25, 1.0);
    }
}
```

`scale(f)` draws into a square part of the target, `scale(f, x, y)` sets where its corner sits. The rest of the target stays unchanged. `mipmaps(sceneTex)` rebuilds the mip chain of a target right before the pass runs, so a pass can read `textureLod` of what an earlier pass wrote. The target must be declared with `mipmaps`. The lower mip levels of a target are readable only after a pass with `mipmaps(target)` and until the next write to that target. The bloom pass of the pack in [A complete small pack](AvelSL.md#a-complete-small-pack) works this way.

## Compute passes

```avelsl fragment
image heat : R8 size(256, 256);

pass clearHeat groups(heat) {
    compute(8, 8) {
        imageStore(heat, ivec2(compute.id.xy), vec4(0.0));
    }
}

pass halfBlur scale(0.5, 0.5) {
    compute(8, 8) {
        vec2 uv = (vec2(compute.id.xy) + 0.5) / vec2(256.0);
        imageStore(heat, ivec2(compute.id.xy), vec4(texture(hazeTex, uv).r));
    }
}
```

`compute(x, y, z)` sets the local size. The group count comes from one of:

- `groups(x[, y[, z]])`: the group counts given as numbers.
- `groups(image)` or `groups(target)`: enough groups to cover every texel; the resource needs a single size.
- `groups(buffer[, byteOffset])`: an indirect dispatch; the offset is a multiple of 4.
- `scale(x, y)`: enough groups to cover the render size scaled by `x`, `y`, one invocation per texel.

Not both `groups` and `scale`.

`once` runs the pass on the first frame after the pack loads or an option changes, and skips it on the others: a table filled from constants, like the light colors of a voxel lighting pack, costs nothing afterwards. Everything the pass writes must be `keep` and have a fixed `size`: later frames read what the first frame stored, and a resource that follows the window is reallocated without the pass running again.

```avelsl fragment
image lightColors : RGBA16F size(32, 1) keep;

pass fillLightColors once groups(1) {
    compute(32) {
        imageStore(lightColors, ivec2(compute.id.x, 0), vec4(vec3(float(compute.id.x) / 31.0), 1.0));
    }
}
```

## Conditions

`when(expression)` takes a `bool` expression over options, dimensions and constants. When the condition is false, the pass and its draws leave the frame. The limits for live bool options are in [AvelSL: Options](AvelSL-Options.md#options-and-live-options).

See also: [AvelSL](AvelSL.md), [AvelSL: Stages](AvelSL-Stages.md), [AvelSL: Resources](AvelSL-Resources.md), [AvelSL: Options](AvelSL-Options.md)
