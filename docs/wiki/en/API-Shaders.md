# API: Shaders

An injection is a piece of mod GLSL that Avel inserts into every pack program of the chosen families (terrain, water, entities). The pack knows nothing about it, and the mod needs no pack code: it uses fixed `avel_*` variables, and Avel maps them onto whatever this pack does.

GLSL goes in files in the mod's resources (`assets/<namespace>/...`); strings through `hookSource` and `declarationSource` are for short snippets only.

## The minimum

Caustics on terrain and water while the camera is under water (`AvelExampleUnderwaterCaustics`):

```java
AvelShaderInjection caustics = AvelShaderInjection.builder("mymod_caustics")
        .uniformFloat("Strength", () -> strength)
        .varying("mymod_caustics_worldPosition", AvelVaryingType.VEC3)
        .declarations(id("shaders/caustics_functions.glsl"))
        .hook(AvelShaderHook.VERTEX_BEFORE, id("shaders/caustics_vertex.glsl"))
        .hook(AvelShaderHook.FRAGMENT_AFTER, id("shaders/caustics_fragment.glsl"))
        .build();

api.registerUniformProvider(caustics.uniformProvider());
api.registerInjectionProvider(new AvelInjectionProvider() {
    @Override
    public String id() {
        return "mymod:caustics";
    }

    @Override
    public Set<AvelProgramFamily> families() {
        return Set.of(AvelProgramFamily.TERRAIN, AvelProgramFamily.WATER);
    }

    @Override
    public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
        return isShadowPass ? AvelShaderInjection.none() : caustics;
    }
});
```

`caustics_vertex.glsl` holds statements only, no `main`:

```glsl
mymod_caustics_worldPosition = avel_position + cameraPosition;
```

`caustics_fragment.glsl`:

```glsl
if (isEyeInWater == 1) {
    float glint = mymod_caustics_light(mymod_caustics_worldPosition, frameTimeCounter);
    avel_gcolor.rgb *= 1.0 + glint * mymod_caustics_Strength;
}
```

`caustics_functions.glsl` holds `mymod_caustics_light(...)` and constants. Standard pack uniforms (`cameraPosition`, `frameTimeCounter`, `isEyeInWater`, matrices and the rest) are available as usual.

Rules:

- the injection's uniforms exist only after `api.registerUniformProvider(injection.uniformProvider())`;
- `uniformFloat("Strength", ...)` becomes `uniform float <modId>_Strength`, here `mymod_caustics_Strength`;
- everything is prefixed with the mod id (functions, constants, varyings), otherwise it clashes with the pack's own names;
- registering or unregistering a provider rebuilds the pack's programs in the background. A provider is registered once at startup, and the effect is switched with a uniform or `activeWhile`, not by registering again.

## Hooks

| Hook | Where | What is in scope |
| --- | --- | --- |
| `VERTEX_BEFORE` | vertex, before the pack | `inout vec3 avel_position` (model space, camera-relative), `avel_color`, `avel_uv0`, `avel_uv2` (lightmap, normalised), `avel_normal`; read-only `ivec2 avel_entity` (`x` is the block's pack id) and `vec2 avel_midTexCoord` |
| `VERTEX_AFTER` | vertex, after the pack | `inout vec4 gl_Position` |
| `FRAGMENT_BEFORE` | fragment, before the pack | `inout vec4 avel_albedo`, only with `.replaceAlbedo()` |
| `SURFACE` | fragment of gbuffers programs, after the pack | `inout AvelSurface avel_surface` |
| `FRAGMENT_AFTER` | fragment, after the pack | `inout vec4 avel_out_N` per output of the pack, `avel_gcolor` for the one going to colortex0 (in a native pack, the target declared `surface(color)`) |

A hook that names an `avel_out_N` or `avel_gcolor` the program does not write is skipped. Native (AvelSL) packs run hooks on OpenGL only (so never on 26.3, which is Vulkan only), and the fragment and surface hooks only in passes of exactly a vertex and a fragment entry; see [Native Packs](Native-Packs.md).

Common cases:

- moving vertices (wind, waves): `VERTEX_BEFORE` changes `avel_position`. The injection is also returned for `isShadowPass == true`, otherwise the shadow stays still while the plant moves (see `AvelExampleWindSway`);
- top vertices of a plant: `avel_uv0.y < avel_midTexCoord.y`;
- mod blocks by id: `avel_entity.x == <id>`, where the id comes from `api.materials().blockStateId(state)`. `AvelExampleBlockIds.glslCondition(...)` turns a list of states into a ready `#define` condition;
- replacing the texture colour before the pack sees it: `.replaceAlbedo()` plus `FRAGMENT_BEFORE`.

## SURFACE: one hook for every pack

Packs store their G-buffer however they like: normals in one target, specular in another, emission somewhere else or nowhere. `SURFACE` provides `avel_surface` with named fields and encodes whatever changes back into this pack's format.

```glsl
struct AvelSurface {
    vec4 albedo;     // what the pack wrote as albedo
    vec3 normal;     // world space
    vec4 specular;
    float emission;
    int materialId;  // pack id of the block / entity / item
    vec2 lightmap;
    vec4 baseColor;  // texture colour times vertex tint, before the pack touched it
    vec3 position;   // camera-relative, world orientation (add cameraPosition for world space)
};
```

Glowing ore specks (`AvelExampleGlowingOres`):

```glsl
if (mymod_ores_isOre != 0) {
    float glow = mymod_ores_mineralWeight(avel_surface.baseColor.rgb) * mymod_ores_Strength;
    avel_surface.emission = max(avel_surface.emission, glow);
}
```

Not every pack has every field. `api.gbuffer().describe()` reports what this pack has, for example whether it can store emission at all:

```java
AvelGbufferLayout layout = api.gbuffer().describe();
boolean hasEmission = layout.isForwardLit() || layout.channel(AvelSurfaceField.EMISSION) != null;
```

When it cannot, `avel_surface.albedo` is brightened instead. `SURFACE` is skipped in shadow, sky and fullscreen programs and in programs with a geometry stage. In a native pack the fields come from the targets the pass writes that declare `surface(...)`; a field no written target holds keeps its default and is not stored.

## Turning the effect on and off

`activeWhile` compiles both variants up front and picks one each frame, so a disabled effect costs nothing and needs no reload:

```java
AvelShaderInjection.builder("mymod_frost")
        .activeWhile(() -> frostLevel > 0.0f)
        ...
```

## Builder in short

| Method | What it does |
| --- | --- |
| `hook(hook, file)` / `hookSource(hook, glsl)` | runs a file or a string of statements at a hook |
| `declarations(file)` / `declarationSource(glsl)` | top-level functions and constants, must compile in every stage |
| `define(name[, value])` | `#define` before the declarations |
| `varying(name, type)` | value from vertex hooks to fragment hooks (integer types are `flat`) |
| `uniformFloat/Int/Vec2/Vec3/Vec4/Mat4(name, supplier)` | `uniform <type> <modId>_<name>`, read every frame |
| `sampler(name, textureId)` / `samplerBuffer(name, textureId)` | a mod texture or texture buffer, 0 binds nothing |
| `beforeUniformUpdate(runnable)` | runs once a frame before the uniforms are read, for values computed together |
| `replaceAlbedo()` | the pack's main-texture reads go through `avel_albedo` |
| `activeWhile(condition)` | see above |

A declaration file can also declare `uniform sampler2D avel_shaderTextureN`, which is `RenderSystem` shader texture `N` of the current draw.

Programs with a geometry stage skip injections that use varyings, because Avel cannot carry them through that stage. Native pack passes other than a plain vertex and fragment pair skip them too.

## Uniforms without an injection

For values needed only in the mod's own passes, or when the pack should read the mod's data, use an `AvelUniformProvider`. Every pack program sees it:

```java
api.registerUniformProvider(new AvelUniformProvider() {
    @Override
    public String id() {
        return "mymod";
    }

    @Override
    public void declare(Declarations declarations) {
        declarations.floatValue("Danger");
        declarations.vec3("PortalCenter");
    }

    @Override
    public void update(Writer writer, float partialTick) {
        writer.floatValue("Danger", danger());
        writer.vec3("PortalCenter", portalCenter);
    }
});
```

In GLSL these are `mymod_Danger` and `mymod_PortalCenter`. `prefix()` changes the prefix; an empty one publishes names some pack already expects (another mod's shader contract, for example). Besides `floatValue`, `intValue`, `vec2`, `vec3`, `vec4` and `mat4`, `Declarations` has `sampler2D` and `samplerBuffer`, and `Writer.sampler(name, textureId)` binds the texture.

## A shader per ShaderInstance

`AvelProgramProvider.injection(shader)` returns an injection for one specific `ShaderInstance` of the mod, on top of the family injections. Return the same instance every time; its `uniformProvider()` is registered once.

## Core shaders in AvelSL

A mod can ship a core shader as `assets/<modid>/shaders/core/<name>.avsl` instead of `.json`, `.vsh` and `.fsh`. Without a pack it runs as an ordinary vanilla shader; with a pack Avel merges it into the pack's program of its family. `api.coreShaders()` builds render types for it (`renderType(id)...build()`, every version) and sets its uniforms by name (`uniforms(id).set("Tint", r, g, b)`) with the std140 layout read from the file. See [AvelSL: Core Shaders](AvelSL-Core-Shaders.md).

See also: [API](API.md), [API: Passes](API-Passes.md), [API: Mod Support](API-Mod-Support.md), [AvelSL: Core Shaders](AvelSL-Core-Shaders.md)
