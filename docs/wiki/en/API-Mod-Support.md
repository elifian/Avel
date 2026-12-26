# API: Mod Support

Checklist for making a mod work with shader packs. Packs are written for vanilla: they know vanilla block ids, render types and shaders, and treat anything a mod adds as unknown and draw it with defaults. Hence the usual problems: leaves do not sway, lamps do not glow, a fluid looks like stone, a ship or contraption leaves a trail while it moves.

Each section below is a problem and its fix, usually a couple of lines in the mod's client init.

```java
AvelApi api = AvelApi.get();
AvelMaterialRegistry materials = api.materials();
```

## Blocks do not behave like the vanilla blocks they look like

The pack finds leaves, grass, glass and the rest by the ids in its `block.properties`, and the mod's blocks are not in it. The easiest fix is to tell Avel which vanilla block yours behaves like:

```java
materials.treatBlockLike(MyBlocks.CRYSTAL_LEAVES.get(), Blocks.OAK_LEAVES);
materials.treatBlockLike(MyBlocks.TALL_REED.get(), Blocks.SHORT_GRASS);
materials.treatItemLike(MyItems.LANTERN.get(), Items.LANTERN);
materials.treatEntityLike(MyEntities.WISP.get(), EntityType.ALLAY);
```

This works with any pack: the id is read from the vanilla block in whichever pack is loaded.

If you know the ids of one specific pack, pin them directly:

```java
materials.assignBlockId(MyBlocks.GLOW_MOSS.get(), 10005);
materials.assignBlockStateId(MyBlocks.LAMP.get().defaultBlockState().setValue(LIT, true), 10005);
```

Precedence: state id, then block id, then `treat*Like`, then `materials.json`, then the pack's own entries. `forgetBlock` drops everything assigned from code.

### Without code: materials.json

The same mappings can go in resources, in `assets/<namespace>/avel/materials.json`. That suits mods without a hard dependency, and resource packs can add or fix entries for any mod:

```json
{
  "blocks": {
    "mymod:crystal_leaves": { "like": "minecraft:oak_leaves" },
    "mymod:glow_moss": { "id": 10005 },
    "mymod:rune_stone": { "emission": 1.0, "emission_threshold": 0.7 }
  },
  "items": { "mymod:lantern": { "like": "minecraft:lantern" } },
  "entities": { "mymod:wisp": { "like": "minecraft:allay" } },
  "fluids": { "mymod:acid": { "like": "minecraft:water" } }
}
```

Keys: `like`, `id`, `emission`, `emission_threshold`; fluids take no emission. Unregistered ids are skipped, so one file can list optional mods. All files of all namespaces are read; a higher resource pack beats a lower one, and anything set from code beats every file. F3+T reads them again.

## Something should glow

```java
// the whole block glows
materials.setEmission(MyBlocks.MAGMA_BRICKS.get(), AvelEmission.uniform(0.8f));
// only bright texels of the texture glow (runes, eyes, veins)
materials.setEmission(MyBlocks.RUNE_STONE.get(), AvelEmission.brightTexels(1.0f, 0.7f));
materials.setEmission(MyItems.FIRE_SWORD.get(), AvelEmission.brightTexels(1.0f, 0.6f));
materials.setEmission(MyEntities.BLAZE_KNIGHT.get(), AvelEmission.brightTexels(1.0f, 0.8f));
// a separate glow layer your renderer draws over the model
materials.setEmission(MyRenderTypes.GLOW_LAYER, AvelEmission.uniform(1.0f));
```

Emission feeds the pack's emission channel and its bloom; a pack without one gets a brighter colour instead. Setting it for blocks rebuilds the terrain. Blocks can have at most 15 distinct emissions; any further one gets the closest of them.

## Your own fluid

```java
materials.treatFluidLike(MyFluids.ACID.get(), Fluids.WATER);
materials.treatFluidLike(MyFluids.MOLTEN_IRON.get(), Fluids.LAVA);
```

The fluid gets the water or lava id and goes into the same chunk layer. A camera inside it counts as in water, so the pack's underwater fog and distortion work too.

## Your own render types and shaders

A mod that draws with its own `ShaderInstance`s (Create, Botania, Flywheel and the like) leaves Avel guessing which pack program should replace them. An `AvelProgramProvider` answers that:

```java
api.registerProgramProvider(new AvelProgramProvider() {
    @Override
    public String id() {
        return "mymod:programs";
    }

    @Override
    public AvelProgramFamily familyFor(ShaderInstance shader) {
        if (shader == MyShaders.hologram()) {
            return AvelProgramFamily.ENTITIES_TRANSLUCENT;
        }
        return shader == MyShaders.machine() ? AvelProgramFamily.BLOCK : null;
    }
});
```

`null` means "not mine" and the next provider is asked. Render types without a shader (instancing) go through `familyFor(RenderType)`, particles through `familyFor(ParticleRenderType)`.

Registering does not reload the pack: its programs are rebuilt in the background while the old ones keep drawing, then swapped in one frame. The same goes for injection and uniform providers and for unregistering.

### Letting packs special-case mod geometry

The family is only a fallback. To let a pack draw the hologram its own way, give the shader a program name:

```java
static final AvelModProgram HOLOGRAM =
        new AvelModProgram("gbuffers_mymod_hologram", AvelProgramFamily.ENTITIES_TRANSLUCENT);

@Override
public AvelModProgram programFor(ShaderInstance shader) {
    return shader == MyShaders.hologram() ? HOLOGRAM : null;
}

@Override
public List<AvelModProgram> programs() {
    return List.of(HOLOGRAM);
}
```

A pack that ships `gbuffers_mymod_hologram.vsh` and `.fsh` draws the shader with that program; every other pack uses the family's program. Shadows always use the family. A provider with `programs()` does reload the pack once on registration, because the pack has to look for the new files. Register it at startup.

`api.activeProgram(family)` returns the pack program that actually draws a family.

## Particles

```java
api.particles().setFlags(MyParticles.SPARK_RENDER_TYPE,
        AvelParticleFlags.NONE.emissive(AvelEmission.uniform(1.0f)).unlit());
api.particles().setFlags(MyParticles.SMOKE_RENDER_TYPE,
        AvelParticleFlags.NONE.translucentSorted().castingShadow());
```

- `emissive`: glows and adds to bloom;
- `unlit`: always full bright, ignores light;
- `translucentSorted`: drawn after lighting and sorted, so overlapping translucent particles blend right;
- `castingShadow`: casts a shadow (smoke columns, big debris).

## Moving blocks (ships, contraptions)

If a mod moves chunks of the world with a matrix, the pack never hears of it: positions in shaders are off and motion vectors (TAA, motion blur) are zero, and that is what causes the trails (see also [API: Temporal](API-Temporal.md)). Wrap the draw in a scope that holds this frame's and last frame's matrices:

```java
AvelChunkTransform transform = AvelChunkTransform.moving(shipModel, shipModelLastFrame);
try (AvelChunkTransforms.Scope scope = api.chunkTransforms().push(transform)) {
    renderShip(poseStack, buffers);
    buffers.endBatch(); // batched buffers must be flushed inside the scope
}
```

Matrices are in absolute level coordinates (double) and map where a block is stored to where it is seen. If the mod already moved the vertices itself, `alreadyMoved(...)` makes Avel add only the motion history.

If Minecraft draws the sections itself and the mod only shifts them, register an `AvelChunkSectionTransformProvider`. It returns a transform per `SectionPos`, or `null` for a section that stands still. It works with vanilla, Sodium and Embeddium. With Sodium, a region that holds moved sections is drawn in several runs instead of one, so keep the number of moving sections small. Example: `floating_section`.

## Models with a custom renderer

A mod that draws in `RenderLevelStageEvent` or similar usually looks like a sticker on top of the frame under a pack: no shadows, no fog, not in the G-buffer. Move the draw inside a pack phase; see [API: Geometry](API-Geometry.md#drawing-inside-a-pack-phase).

## Your own LOD renderer or terrain meshes

For mods like Distant Horizons (own meshes, own VAOs) there is `api.geometry()`; see [API: Geometry](API-Geometry.md#foreign-geometry-lods). Distant Horizons itself is hooked up through this API.

## Your own dimension

Packs ship programs for the overworld, the nether and the end. By default a dimension follows the effects of its `dimension_type` (sky like the overworld, nether or end); if the pack has no folder for it, the overworld one is used. To set it explicitly:

```java
api.renderDimensionAs(MyDimensions.SKY_ISLANDS, Level.OVERWORLD);
api.renderDimensionAs(MyDimensions.VOID, Level.END);
```

When the pack names the dimension in its own `dimension.properties`, the pack wins.

## Shadows

To stop something casting a shadow (shields, holograms, effects), or to make it cast one:

```java
api.shadows().setCastsShadow("mymod:shadows", MyEntities.GHOST.get(), false);
api.shadows().setCastsShadow("mymod:shadows", MyRenderTypes.SHIELD, false);
api.shadows().setEntityFilter("mymod:shadows",
        AvelShadowControl.EntityFilter.skippingWhen(Entity::isInvisible));
```

## A specific pack draws mod content wrong and the code stays untouched

A mod can ship a support folder for one pack in its resources: `assets/<namespace>/shaderpacks/<packKey>/` with `compat.json` (pack option mappings, `find` and `replace` patches of pack sources, the pack's G-buffer layout) and `lang/` with translations of the pack's options. The format is described in `DESIGN.md`, section Pack compat mappings.

See also: [API](API.md), [API: Scene](API-Scene.md), [API: Geometry](API-Geometry.md), [API: Temporal](API-Temporal.md)
