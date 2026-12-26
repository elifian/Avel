# AvelSL: Levels and Limits

## Capability levels

A linked entry can need more than the GPU's GLSL gives. AvelSL knows four targets:

| Target | GLSL | Bindings (`layout(binding)`) | Interpolant locations |
|---|---|---|---|
| `GLSL_330` | 3.30 | no | no |
| `GLSL_410` | 4.10 | no | no |
| `GLSL_450` | 4.50 | yes | no |
| `VULKAN_450` | Vulkan GLSL | yes | yes |

Features a shader can need, with the GLSL version that first has them:

| Feature | From | Used by |
|---|---|---|
| tessellation, cube map arrays, `SHADER5` | 4.00 | `tessControl`, `tessEvaluation`, `samplerCubeArray`, `textureGather`, bit operations, `fma`, `packUnorm4x8`, `interpolateAt*` |
| packing functions | 4.20 | `packHalf2x16`, `packSnorm2x16` and their unpack pairs |
| compute, storage buffers, images, arrays of arrays, `textureQueryLevels` | 4.30 | `compute(...)`, `buffer`, `image`, `imageLoad` |
| `textureSamples`, derivative control | 4.50 | `dFdxFine` and the like |
| specialization constants | never in GLSL | Vulkan only |
| image and buffer writes in vertex, geometry, tessellation and fragment stages | 4.30 | `imageStore`, `imageAtomic*`, buffer writes outside `compute`; on Vulkan the device features `vertexPipelineStoresAndAtomics` and `fragmentStoresAndAtomics` |

Avel lists the features each stage of a pass uses while it reads the pass. If the target lacks one, it cannot build that stage: the loader turns the pass off, keeps the rest of the frame running and records a warning, "pass X: STAGE needs FEATURES, which TARGET lacks". What the pass would have written is missing from the frame, so put such a pass behind an option with `when(...)` or accept the loss.

If the frame result is written only through that pass, the pack does not load and the warnings become errors. So a pack that needs compute for its final image refuses to load on 3.30, while one that uses compute for an optional effect loads.

On Vulkan Avel requests `vertexPipelineStoresAndAtomics` and `fragmentStoresAndAtomics` from the device. A device without them turns off each pass that writes an image or buffer outside `compute`, with the warning "..., which this GPU lacks".

## Limits

- 8 colour attachments per pass. Writing a ninth target in one pass fails in the graph.
- Core shader texture units: 0 to 11.
- Compute: one `compute` block per pass, nothing else in the pass.
- A buffer: only the last member may be unsized; a dispatch offset is a multiple of 4 bytes.
- Types: no `double`, no atomic counters.
- Option types are scalars.
- Two scene passes drawing one geometry class in one view need `when(...)` conditions that exclude each other.
- A frame has one result.
- A pass name and a layer name appear once in the pack.
- Sizes of targets, images and buffers follow plain options only; live options do not change a size.
- Specialization constants exist only on `VULKAN_450`.

See also: [AvelSL](AvelSL.md), [AvelSL: Passes](AvelSL-Passes.md), [AvelSL: Resources](AvelSL-Resources.md), [AvelSL: Errors](AvelSL-Errors.md)
