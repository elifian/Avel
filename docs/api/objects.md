# Lights, decals, effects on objects

Things that change how specific objects in the world look, without writing any GLSL.

## Dynamic lights

A point light that brightens block light around it without remeshing chunks: a torch in hand, a glowing projectile,
a flash from a spell.

```java
LumenLights lights = api.lights();

// fixed position
LumenLightHandle flash = lights.add(OWNER, LumenLight.ofLevel(hitPos, 0xFFAA55, 15));
// follows an entity, disappears when it leaves the level
LumenLightHandle wisp = lights.attach(OWNER, wispEntity, new LumenLight(new Vec3(0, 0.5, 0), 0x66CCFF, 8.0f, 0.8f));

flash.update(flash.light().at(newPos));
flash.remove();
lights.removeAll(OWNER);
```

- `LumenLight(position, color, radius, intensity)`: colour `0xRRGGBB`, radius in blocks where it fades out, intensity
  0..1 of the brightest block light (15). For attached lights `position` is the offset from the entity;
- `LumenLight.ofLevel(pos, color, level)` - as bright and as far as a block emitting `level`;
- each frame the nearest 64 lights are uploaded (`MAX_VISIBLE_LIGHTS`), farther ones are skipped;
- terrain, entities, items and particles get it automatically, the colour shows where coloured block light works.

By default a light shines from a point in every direction. `shaped` changes that (API version 1):

```java
// flashlight: full light 20° around the look direction, gone at 35°
LumenLight beam = new LumenLight(eyeOffset, 0xFFF2D0, 24.0f, 1.0f)
        .shaped(LumenLightShape.spot(new Vector3f(look.x, look.y, look.z), 20, 35));
// glowing panel 3x2 blocks, 0.1 thick: radius counts from the box surface, not from the center
LumenLight panel = LumenLight.ofLevel(panelCenter, 0x88CCFF, 10).shaped(LumenLightShape.box(1.5f, 1.0f, 0.05f));
```

- `spot(direction, inner, outer)` - direction in world space, angles are half-angles in degrees, light fades
  between inner and outer;
- `box(halfX, halfY, halfZ)` - half sizes in blocks, axis-aligned. Good for lava lakes, windows, light panels.

Dynamic lights normally shine through walls. `occluded(true)` makes blocks stop the light: where ChaosLib coloured
light is on, the light is capped by the block light that really reaches each point, so a lamp under a floor doesn't
light whoever stands on it. Without that volume the flag does nothing. Lights of blocks on moving structures are
occluded.

In your own injection you can read them too: add `.declarations(LumenLights.GLSL_FUNCTIONS)` and in a
`VERTEX_BEFORE` hook call `lumen_dynamicLight(lumen_dynamicLightPlayerPosition(lumen_position))`. It returns the mixed
colour in `rgb` and the strongest level 0..1 in `a`; pass it to the fragment hook through a `varying`.

## Decals

A texture projected onto terrain inside a box: blood, scorch marks, footprints, cracks, oil. They go through the
`SURFACE` hook, so every pack lights, fogs and shadows them like the terrain under them.

```java
LumenDecal scorch = LumenDecal.builder(ResourceLocation.fromNamespaceAndPath("mymod", "block/scorch"))
        .at(hit.getLocation())
        .facing(hit.getDirection(), Direction.NORTH)
        .size(2.0f, 2.0f)
        .tint(0xCC202020)
        .emission(0.2f)
        .lasting(30_000)
        .fadingOut(2_000)
        .build();

LumenDecalHandle handle = api.decals().add(OWNER, scorch);
handle.remove(); // fades out
```

- the texture is a **block atlas** sprite, i.e. you add it like a block texture (`textures/block/` or an atlas
  source). Any other texture works through `LumenDecal.builder(LumenDecalTexture.image(...))` (API version 1):
  `image(location)` takes the whole file, `image(location, minU, minV, maxU, maxV)` one part of it in 0..1 with the
  origin top left, aka one frame of a sprite sheet. All image decals share one 2048x2048 texture;
- `facing(face, up)` for axis-aligned surfaces, `oriented(normal, up)` for anything else;
- `depth` is how thick the box is along the normal (0.25 by default), surfaces outside it aren't covered;
- the first decal reloads the pack once, after that adding and removing costs no reload;
- up to 4096 decals live at once, the nearest 1024 are drawn.

## Glow, outline, dissolve on one entity

Per object effects that work in every pack: highlight a target, show a boss is enraged, dissolve a dying mob.

```java
LumenObjectEffects effects = api.objects();
LumenObjectTarget target = LumenObjectTarget.entity(boss);

effects.apply(LumenOverride.of(OWNER), target, LumenObjectEffect.outline(0xFF3030, 0.3f));
effects.apply(LumenOverride.of(OWNER).fading(Duration.ZERO, Duration.ofMillis(500)), target,
        LumenObjectEffect.glow(0xFFAA00, 0.6f));

// dissolve over 2 seconds: the fade-in animates progress from 0 to 1
effects.apply(LumenOverride.of(OWNER).fading(Duration.ofSeconds(2), Duration.ZERO), target,
        LumenObjectEffect.dissolve(1.0f, 0xFF6600, 0.1f));

effects.remove(OWNER, target, LumenObjectEffect.Kind.OUTLINE);
```

- `glow(rgb, strength)` - washes the object towards the colour and makes it self-lit;
- `outline(rgb, width)` - a rim along the silhouette, around 0.3 reads as an outline;
- `dissolve(progress, edgeRgb, edgeWidth)` - disappears in a noise pattern with a burning edge, the shadow too;
- block entities: `LumenObjectTarget.blockEntity(level, pos)`;
- one effect per kind per object, different kinds combine; the fade weight scales the effect, so `fading` animates
  it;
- the first effect installs a shared injection and reloads the pack once.

## Particles and shadows

See [support.md](support.md#particles) for particle flags (emissive, unlit, sorted, casting shadows) and
[support.md](support.md#shadows) for what casts shadows.
