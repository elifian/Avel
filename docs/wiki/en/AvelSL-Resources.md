# AvelSL: Resources

Targets, the surface fields they store, images, buffers and the history of last frame.

## Targets

```avelsl
option bool HALF_RES = false;

target sceneTex : RGBA16F surface(color) clear(fog) mipmaps output;
target aoTex : R8 scale(0.5, 0.5) when(HALF_RES) scale(1.0, 1.0);
target lutTex : RGBA16F size(256, 128) keep;
target shadowColor : RGBA8 shadow;
```

A target is a colour texture the passes write and sample. Write it with an assignment in a fragment block of a pass (`sceneTex = color;`, a `vec4` or a `float`/`vec2`/`vec3` for narrower formats), sample it with `texture(sceneTex, uv)`. A pass may both sample and write one target; the graph accounts for it.

| Attribute | Meaning |
|---|---|
| `scale(x, y)` | size as a fraction of the render size (default `1, 1`) |
| `size(w, h)` | fixed size in pixels |
| `when(cond)` | after a `scale` or `size`: use that size when the condition holds, else the next one |
| `clear(r, g, b, a)` | clear colour each frame (default: transparent) |
| `clear(fog)` | clear to the fog colour |
| `keep` | do not clear; the contents survive from frame to frame |
| `shadow` | size of the shadow map; cannot be `output` |
| `mipmaps` | allocate a mip chain; fill it with `mipmaps(...)` on a pass |
| `output` | the target is the frame result |
| `surface(field, ...)` | the target holds these values of the drawn surface; see below |

`keep` and `clear` exclude each other. A size after an unconditional `scale` or `size` can never be picked, so it is an error. A `when(...)` belongs to the size right before it. A size condition is folded at load, so it cannot use a live option.

Formats are written as in OpenGL without `GL_`: `R8`, `RG16F`, `RGBA16F`, `RGBA32UI`, `R11F_G11F_B10F`, `RGB10_A2`, `SRGB8_ALPHA8`, and the rest of the colour-renderable internal formats. The suffix sets the sampler: `F` and plain formats sample as `float`, `UI` as `uint`, other `I` formats as `int`. A target of an `I` format is read through an `isampler2D`; the checker picks the sampler type itself.

A frame has exactly one result: either one target marked `output`, or one pass that writes `screen.color`. Two results or none is an error.

## Surface fields

```avelsl
target sceneTex : RGBA16F surface(color);
target normalTex : RGBA16 surface(normal);
target surfaceTex : RGBA8 surface(lightmap: rg, material: b);
```

`surface(...)` tells Avel which values of the drawn surface the target stores. Mods that change the surface (decals, shader effects, coloured light) then read and write it without knowing the pack. Each argument is a field, or `field: components` to choose the components of the format that hold it. Without components a field takes the first ones it needs.

| Field | Holds | Components |
|---|---|---|
| `color` | lit colour in linear light | 3 or 4 |
| `gamma_color` | lit colour, display encoded (what converted Iris packs write) | 3 or 4 |
| `albedo` | unlit colour, for packs that light in a later pass | 3 or 4 |
| `normal` | world-space normal as `normal * 0.5 + 0.5` | 3 |
| `lightmap` | raw block and sky light, `0..1` | 2 |
| `material` | material id, as `id / 255` in normalized formats and as the raw id in float ones | 1 |
| `emission` | self-lighting, `0..1` | 1 |
| `specular` | LabPBR-style specular data | 1 to 4 |

Each field is stored in one target only, and the colour (`color`, `gamma_color` or `albedo`) in one field of one target, whichever module declares it. The colour target is the one mods write their colour into, so a pack without one loads with a warning and mods cannot read or change its colour. A pack that declares `albedo` is deferred: its scene passes write unlit colour and light it later. `shadow` targets and integer formats cannot hold a surface, and every named component must exist in the format.

## Images and buffers

```avelsl
image cloudMap : R8 size(512, 512) keep;
image volume : RGBA16F size(64, 64, 64);
image halfRes : R16F scale(0.5, 0.5);

buffer args size(12) {
    uint counts[3];
};

buffer particles size(16) scale(1.0, 1.0) {
    vec4 value;
};
```

An image is read and written with `imageLoad` and `imageStore` from compute passes and fragments. It needs one of `size(w, h[, d])` or `scale(x, y)`, and takes `keep`. A buffer is a shader storage buffer; its members are reached by name (`counts[0] = 1u;`), and the buffer itself is not a value. Only the last member may be an array without a length. `size(bytes)` is the byte size, or with `scale(x, y)` the bytes per pixel.

Sizes of images and buffers follow the chain of targets: `image light : RGBA16F size(64, 64, 64) when(QUALITY == 2) size(32, 32, 32);`, `buffer hits size(4096) when(QUALITY == 2) size(512) { uint counts[]; };`. The last size has no `when`. A buffer with a size chain cannot take `scale`.

An image may be passed to a function parameter of a sampler type; the function then reads it through the image's sampler view (`texture`, `texelFetch`).

## History

```avelsl fragment
pass temporal {
    fragment {
        vec4 now = texture(sceneTex, screen.uv);
        vec4 before = texture(previous(historyTex), screen.uv);
        historyTex = mix(before, now, 0.1);
    }
}
```

`previous(target)` samples what the target held at the end of the last frame. The target gets one frame of history, and the graph copies it when needed. `previous(...)` is read-only: writing to it is an error, and its argument must be a target.

See also: [AvelSL](AvelSL.md), [AvelSL: Passes](AvelSL-Passes.md), [AvelSL: Uniforms](AvelSL-Uniforms.md), [AvelSL: Levels and Limits](AvelSL-Levels-and-Limits.md)
