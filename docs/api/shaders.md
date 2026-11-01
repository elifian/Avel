# Your GLSL inside pack programs

An injection is a piece of your GLSL that Avel puts into every pack program of the families you pick (terrain,
water, entities...). The pack doesn't know about it and you don't need to know the pack's code: you work with fixed
`avel_*` variables, and Avel maps them onto whatever this pack does.

GLSL never lives in Java strings. It goes in files in your resources (`assets/<namespace>/...`).

## The minimum

Caustics on terrain and water while the camera is under water (that's `AvelExampleUnderwaterCaustics`):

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

`caustics_vertex.glsl` - just statements, no `main`:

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

`caustics_functions.glsl` holds `mymod_caustics_light(...)` and constants. Standard pack uniforms
(`cameraPosition`, `frameTimeCounter`, `isEyeInWater`, matrices and the rest) are available as usual.

Things to know:

- the injection's uniforms only exist after `api.registerUniformProvider(injection.uniformProvider())`;
- `uniformFloat("Strength", ...)` becomes `uniform float <modId>_Strength`, i.e. `mymod_caustics_Strength`;
- prefix everything with your mod id (functions, constants, varyings), otherwise it will clash with the pack's own
  names;
- registering or unregistering a provider reloads the pack. Register once at startup and switch the effect with a
  uniform or `activeWhile`, not by re-registering every time.

## Hooks

| Hook | Where | What's in scope |
| --- | --- | --- |
| `VERTEX_BEFORE` | vertex, before the pack | `inout vec3 avel_position` (model space, camera-relative), `avel_color`, `avel_uv0`, `avel_uv2` (lightmap, normalised), `avel_normal`; read-only `ivec2 avel_entity` (`x` is the block's pack id) and `vec2 avel_midTexCoord` |
| `VERTEX_AFTER` | vertex, after the pack | `inout vec4 gl_Position` |
| `FRAGMENT_BEFORE` | fragment, before the pack | `inout vec4 avel_albedo`, only with `.replaceAlbedo()` |
| `SURFACE` | fragment of gbuffers programs, after the pack | `inout AvelSurface avel_surface` |
| `FRAGMENT_AFTER` | fragment, after the pack | `inout vec4 avel_out_N` per output of the pack, `avel_gcolor` for the one going to colortex0 |

Common cases:

- moving vertices (wind, waves): `VERTEX_BEFORE` and change `avel_position`. Also return the injection for
  `isShadowPass == true`, otherwise the shadow stays still while the plant moves (see `AvelExampleWindSway`);
- top vertices of a plant: `avel_uv0.y < avel_midTexCoord.y`;
- your blocks by id: `avel_entity.x == <id>`, and you get the id from
  `api.materials().blockStateId(state)`. `AvelExampleBlockIds.glslCondition(...)` turns a list of states into a ready
  `#define` condition;
- replace the texture colour before the pack sees it: `.replaceAlbedo()` plus `FRAGMENT_BEFORE`.

## SURFACE: one hook for every pack

Packs store their G-buffer however they like: normals in one target, specular in another, emission somewhere else or
nowhere. `SURFACE` gives you `avel_surface` with named fields and encodes whatever you change back into this pack's
format.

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

Not every pack has every field. `api.gbuffer().describe()` tells you what this pack has, e.g. whether it can store
emission at all:

```java
AvelGbufferLayout layout = api.gbuffer().describe();
boolean hasEmission = layout.isForwardLit() || layout.channel(AvelSurfaceField.EMISSION) != null;
```

When it can't, brighten `avel_surface.albedo` instead. `SURFACE` is skipped in shadow, sky, fullscreen programs and
programs with a geometry stage.

## Turning the effect on and off

`activeWhile` compiles both variants up front and picks one each frame, so a disabled effect costs nothing and needs
no reload:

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
| `define(name[, value])` | `#define` before your declarations |
| `varying(name, type)` | value from vertex hooks to fragment hooks (integer types are `flat`) |
| `uniformFloat/Int/Vec2/Vec3/Vec4/Mat4(name, supplier)` | `uniform <type> <modId>_<name>`, read every frame |
| `sampler(name, textureId)` / `samplerBuffer(name, textureId)` | your texture or texture buffer, 0 binds nothing |
| `beforeUniformUpdate(runnable)` | runs once a frame before the uniforms are read, for values computed together |
| `replaceAlbedo()` | the pack's main-texture reads go through `avel_albedo` |
| `activeWhile(condition)` | see above |

A declaration file can also declare `uniform sampler2D avel_shaderTextureN`, which is `RenderSystem` shader texture
`N` of the current draw.

Programs with a geometry stage skip injections that use varyings, because Avel can't carry them through that stage.

## Uniforms without an injection

If you only need values in your own passes, or the pack should read your data, use an `AvelUniformProvider`. It's
visible to every pack program:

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

In GLSL these are `mymod_Danger` and `mymod_PortalCenter`. `prefix()` changes the prefix; an empty one publishes names
some pack already expects (another mod's shader contract, for example).

## Your shader per ShaderInstance

`AvelProgramProvider.injection(shader)` returns an injection for one specific `ShaderInstance` of your mod, on top of
the family injections. Return the same instance every time and register its `uniformProvider()` once.

## Core shaders in AvelSL

A mod can ship a core shader as `assets/<modid>/shaders/core/<name>.avsl` instead of `.json`/`.vsh`/`.fsh`. Without
a pack it runs as an ordinary vanilla shader; with a pack Avel merges it into the pack's program of its family.
`api.coreShaders()` builds render types for it (`renderType(id)...build()`, every version) and sets its uniforms by name
(`uniforms(id).set("Tint", r, g, b)`) with the std140 layout read from the file. See
[AvelSL core shaders](../avelsl.md#core-shaders-for-mods).
