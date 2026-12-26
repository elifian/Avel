# API: Objects

Changing how specific objects in the world look without writing GLSL: dynamic lights, decals, and glow, outline or dissolve on one entity.

## Dynamic lights

A point light adds block light around it without remeshing chunks: a torch in hand, a glowing projectile, a flash from a spell.

```java
AvelLights lights = api.lights();

// fixed position
AvelLightHandle flash = lights.add(OWNER, AvelLight.ofLevel(hitPos, 0xFFAA55, 15));
// follows an entity, disappears when it leaves the level
AvelLightHandle wisp = lights.attach(OWNER, wispEntity, new AvelLight(new Vec3(0, 0.5, 0), 0x66CCFF, 8.0f, 0.8f));

flash.update(flash.light().at(newPos));
flash.remove();
lights.removeAll(OWNER);
```

- `AvelLight(position, color, radius, intensity)`: colour `0xRRGGBB`, radius in blocks where it fades out, intensity 0..1 of the brightest block light (15). For attached lights `position` is the offset from the entity;
- `AvelLight.ofLevel(pos, color, level)` is as bright and as far as a block emitting `level`;
- each frame the nearest 64 lights are uploaded (`MAX_VISIBLE_LIGHTS`), farther ones are skipped;
- terrain, entities, items and particles get the light automatically, and the colour shows where coloured block light works.

By default a light shines from a point in every direction. `shaped` changes that (API version 1):

```java
// flashlight: full light 20° around the look direction, gone at 35°
AvelLight beam = new AvelLight(eyeOffset, 0xFFF2D0, 24.0f, 1.0f)
        .shaped(AvelLightShape.spot(new Vector3f(look.x, look.y, look.z), 20, 35));
// glowing panel 3x2 blocks, 0.1 thick: radius counts from the box surface, not from the center
AvelLight panel = AvelLight.ofLevel(panelCenter, 0x88CCFF, 10).shaped(AvelLightShape.box(1.5f, 1.0f, 0.05f));
```

- `spot(direction, inner, outer)`: direction in world space, angles are half-angles in degrees, the light fades between inner and outer;
- `box(halfX, halfY, halfZ)`: half sizes in blocks, axis-aligned. Use it for lava lakes, windows, light panels.

Dynamic lights normally shine through walls. `occluded(true)` makes blocks stop the light: where ChaosLib coloured light is on, the light is capped by the block light that really reaches each point, so a lamp under a floor does not light whoever stands on it. Without that volume the flag has no effect. Lights of blocks on moving structures are occluded.

A mod's own injection can read the lights too: it adds `.declarations(AvelLights.GLSL_FUNCTIONS)` and calls `avel_dynamicLight(avel_dynamicLightPlayerPosition(avel_position))` in a `VERTEX_BEFORE` hook. The call returns the mixed colour in `rgb` and the strongest level 0..1 in `a`; it reaches the fragment hook through a `varying`.

## Decals

A texture projected onto terrain inside a box: blood, scorch marks, footprints, cracks, oil. Decals go through the `SURFACE` hook, so every pack lights, fogs and shadows them like the terrain under them.

```java
AvelDecal scorch = AvelDecal.builder(ResourceLocation.fromNamespaceAndPath("mymod", "block/scorch"))
        .at(hit.getLocation())
        .facing(hit.getDirection(), Direction.NORTH)
        .size(2.0f, 2.0f)
        .tint(0xCC202020)
        .emission(0.2f)
        .lasting(30_000)
        .fadingOut(2_000)
        .build();

AvelDecalHandle handle = api.decals().add(OWNER, scorch);
handle.remove(); // fades out
```

- the texture is a block atlas sprite, so it is added like a block texture (`textures/block/` or an atlas source). Any other texture works through `AvelDecal.builder(AvelDecalTexture.image(...))` (API version 1): `image(location)` takes the whole file, `image(location, minU, minV, maxU, maxV)` one part of it in 0..1 with the origin top left, for example one frame of a sprite sheet. All image decals share one 2048x2048 texture;
- `facing(face, up)` fits axis-aligned surfaces, `oriented(normal, up)` anything else;
- `depth` is how thick the box is along the normal (0.25 by default), surfaces outside it are not covered;
- the first decal rebuilds the pack's programs once, after that adding and removing needs no rebuild;
- up to 4096 decals live at once, the nearest 1024 are drawn.

## Glow, outline, dissolve on one entity

Per-object effects that work in every pack: highlighting a target, showing that a boss is enraged, dissolving a dying mob.

```java
AvelObjectEffects effects = api.objects();
AvelObjectTarget target = AvelObjectTarget.entity(boss);

effects.apply(AvelOverride.of(OWNER), target, AvelObjectEffect.outline(0xFF3030, 0.3f));
effects.apply(AvelOverride.of(OWNER).fading(Duration.ZERO, Duration.ofMillis(500)), target,
        AvelObjectEffect.glow(0xFFAA00, 0.6f));

// dissolve over 2 seconds: the fade-in animates progress from 0 to 1
effects.apply(AvelOverride.of(OWNER).fading(Duration.ofSeconds(2), Duration.ZERO), target,
        AvelObjectEffect.dissolve(1.0f, 0xFF6600, 0.1f));

effects.remove(OWNER, target, AvelObjectEffect.Kind.OUTLINE);
```

- `glow(rgb, strength)` washes the object towards the colour and makes it self-lit;
- `outline(rgb, width)` is a rim along the silhouette, around 0.3 reads as an outline;
- `dissolve(progress, edgeRgb, edgeWidth)` makes the object disappear in a noise pattern with a burning edge, the shadow too;
- block entities: `AvelObjectTarget.blockEntity(level, pos)`;
- one effect per kind per object, different kinds combine; the fade weight scales the effect, so `fading` animates it;
- the first effect installs a shared injection and rebuilds the pack's programs once.

## Particles and shadows

See [API: Mod Support](API-Mod-Support.md#particles) for particle flags (emissive, unlit, sorted, casting shadows) and [API: Mod Support](API-Mod-Support.md#shadows) for what casts shadows.

See also: [API](API.md), [API: Shaders](API-Shaders.md), [API: Mod Support](API-Mod-Support.md)
