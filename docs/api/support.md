# Supporting your mod

Shader packs are written for vanilla: they know vanilla block ids, vanilla render types and vanilla shaders.
Whatever your mod adds on top, the pack sees as "something unknown" and draws with defaults. That's where the usual
problems come from: leaves don't sway, lamps don't glow, your fluid looks like stone, a ship or contraption smears
while it moves.

Below it's problem → fix. Usually a couple of lines in your client init is enough.

```java
LumenApi api = ChaosLumenApi.get();
LumenMaterialRegistry materials = api.materials();
```

## Blocks don't behave like the vanilla blocks they look like

The pack recognises leaves, grass, glass and so on by ids from its `block.properties`. Your blocks aren't there, so
the easiest fix is "treat this block like that one":

```java
materials.treatBlockLike(MyBlocks.CRYSTAL_LEAVES.get(), Blocks.OAK_LEAVES);
materials.treatBlockLike(MyBlocks.TALL_REED.get(), Blocks.SHORT_GRASS);
materials.treatItemLike(MyItems.LANTERN.get(), Items.LANTERN);
materials.treatEntityLike(MyEntities.WISP.get(), EntityType.ALLAY);
```

This works with any pack, because the id is taken from the vanilla block in whatever pack is loaded.

If you know the ids of a specific pack and want to be exact, pin them directly:

```java
materials.assignBlockId(MyBlocks.GLOW_MOSS.get(), 10005);
materials.assignBlockStateId(MyBlocks.LAMP.get().defaultBlockState().setValue(LIT, true), 10005);
```

Precedence: state id > block id > `treat*Like` > `materials.json` > the pack's own entries. `forgetBlock` drops
everything assigned from code.

### Without code: materials.json

The same mappings can live in resources, aka `assets/<namespace>/chaoslumen/materials.json`. Handy for mods that
don't want a hard dependency, and resource packs can add or fix entries for any mod:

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

Keys: `like`, `id`, `emission`, `emission_threshold` (fluids take no emission). Ids that aren't registered are
skipped, i.e. one file can list optional mods. Every file of every namespace is read, a higher resource pack wins over
a lower one, and anything set from code wins over all files. Files are re-read on F3+T.

## Something should glow

```java
// the whole block glows
materials.setEmission(MyBlocks.MAGMA_BRICKS.get(), LumenEmission.uniform(0.8f));
// only bright texels of the texture glow (runes, eyes, veins)
materials.setEmission(MyBlocks.RUNE_STONE.get(), LumenEmission.brightTexels(1.0f, 0.7f));
materials.setEmission(MyItems.FIRE_SWORD.get(), LumenEmission.brightTexels(1.0f, 0.6f));
materials.setEmission(MyEntities.BLAZE_KNIGHT.get(), LumenEmission.brightTexels(1.0f, 0.8f));
// a separate glow layer your renderer draws over the model
materials.setEmission(MyRenderTypes.GLOW_LAYER, LumenEmission.uniform(1.0f));
```

Emission goes into the pack's emission channel (and its bloom); a pack without one just gets a brighter colour.
For blocks the terrain is rebuilt, and there are at most 15 distinct block emissions, the rest snap to the closest.

## Your own fluid

```java
materials.treatFluidLike(MyFluids.ACID.get(), Fluids.WATER);
materials.treatFluidLike(MyFluids.MOLTEN_IRON.get(), Fluids.LAVA);
```

The fluid gets the water/lava id, goes into the same chunk layer, and a camera inside it counts as "in water", i.e.
the pack's underwater fog and distortion work too.

## Your own render types and shaders

If your mod draws with its own `ShaderInstance`s (Create, Botania, Flywheel and the like), ChaosLumen doesn't know
which pack program should replace them. Tell it through a `LumenProgramProvider`:

```java
api.registerProgramProvider(new LumenProgramProvider() {
    @Override
    public String id() {
        return "mymod:programs";
    }

    @Override
    public LumenProgramFamily familyFor(ShaderInstance shader) {
        if (shader == MyShaders.hologram()) {
            return LumenProgramFamily.ENTITIES_TRANSLUCENT;
        }
        return shader == MyShaders.machine() ? LumenProgramFamily.BLOCK : null;
    }
});
```

`null` means "not mine", the next provider is asked. Render types without a shader (instancing) go through
`familyFor(RenderType)`, particles through `familyFor(ParticleRenderType)`.

Registering doesn't reload the pack: its programs are rebuilt in the background while the old ones keep drawing, then
swapped in one frame. Same for injection and uniform providers and for unregistering.

### Letting packs special-case your geometry

A family is a fallback. If a pack wants to draw your hologram its own way, give the shader a program name:

```java
static final LumenModProgram HOLOGRAM =
        new LumenModProgram("gbuffers_mymod_hologram", LumenProgramFamily.ENTITIES_TRANSLUCENT);

@Override
public LumenModProgram programFor(ShaderInstance shader) {
    return shader == MyShaders.hologram() ? HOLOGRAM : null;
}

@Override
public List<LumenModProgram> programs() {
    return List.of(HOLOGRAM);
}
```

A pack that ships `gbuffers_mymod_hologram.vsh/.fsh` draws it with that, every other pack with the family's program.
Shadows always use the family. A provider with `programs()` does reload the pack once on registration (the pack
has to look for the new files), so register it at startup.

`api.activeProgram(family)` tells you which pack program actually draws a family.

## Particles

```java
api.particles().setFlags(MyParticles.SPARK_RENDER_TYPE,
        LumenParticleFlags.NONE.emissive(LumenEmission.uniform(1.0f)).unlit());
api.particles().setFlags(MyParticles.SMOKE_RENDER_TYPE,
        LumenParticleFlags.NONE.translucentSorted().castingShadow());
```

- `emissive` - glows and feeds bloom;
- `unlit` - always full bright, ignores light;
- `translucentSorted` - drawn after lighting and sorted, so overlapping translucent particles blend right;
- `castingShadow` - casts a shadow (smoke columns, big debris).

## Moving blocks (ships, contraptions)

If your mod moves chunks of the world with a matrix, the pack doesn't know about it: positions in shaders are off and
motion vectors (TAA, motion blur) are zero, hence the smearing. Wrap the draw in a scope with the current and last
frame's matrix:

```java
LumenChunkTransform transform = LumenChunkTransform.moving(shipModel, shipModelLastFrame);
try (LumenChunkTransforms.Scope scope = api.chunkTransforms().push(transform)) {
    renderShip(poseStack, buffers);
    buffers.endBatch(); // batched buffers must be flushed inside the scope
}
```

Matrices are in absolute level space (double): "where it's stored" → "where it's shown". If your mod already moved
the vertices itself, use `alreadyMoved(...)`, then ChaosLumen only supplies the motion history.

If Minecraft draws the sections itself and your mod only shifts them, register a
`LumenChunkSectionTransformProvider`: it returns a transform per `SectionPos`, or null for a section that stands
still. Works with vanilla, Sodium and Embeddium; with Sodium a region that has moved sections is drawn in a few
runs instead of one, so keep the number of moving sections small. Example: `floating_section`.

## Models with a custom renderer

If your mod draws something in `RenderLevelStageEvent` or similar, with a pack it usually looks like a sticker on
top of the frame: no shadows, no fog, not in the G-buffer. The right way is to draw inside a pack phase, see
[geometry.md](geometry.md#drawing-inside-a-pack-phase).

## Your own LOD renderer or terrain meshes

For mods like Distant Horizons (own meshes, own VAOs) there's `api.geometry()`, see
[geometry.md](geometry.md#foreign-geometry-lods). DH itself is hooked up through exactly this API.

## Your own dimension

Packs ship programs for overworld/nether/end. By default your dimension goes by its `dimension_type` effects (sky
like overworld/nether/end), then the overworld folder. You can say it explicitly:

```java
api.renderDimensionAs(MyDimensions.SKY_ISLANDS, Level.OVERWORLD);
api.renderDimensionAs(MyDimensions.VOID, Level.END);
```

If the pack names your dimension in its own `dimension.properties`, the pack wins.

## Shadows

Something shouldn't cast a shadow (shields, holograms, effects), or the other way around:

```java
api.shadows().setCastsShadow("mymod:shadows", MyEntities.GHOST.get(), false);
api.shadows().setCastsShadow("mymod:shadows", MyRenderTypes.SHIELD, false);
api.shadows().setEntityFilter("mymod:shadows",
        LumenShadowControl.EntityFilter.skippingWhen(Entity::isInvisible));
```

## A specific pack draws your stuff wrong and you don't want to touch code

For one pack you can ship a support folder in your mod's resources: `assets/<namespace>/shaderpacks/<packKey>/`
with `compat.json` (pack option mappings, `find`/`replace` patches of pack sources, the pack's G-buffer layout) and
`lang/` with translations of the pack's options. That's a targeted fix for one pack, the format is described in
`DESIGN.md`, section *Pack compat mappings*.
