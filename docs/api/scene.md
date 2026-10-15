# Sky, fog, weather

Everything the pack reads about the scene (sky colour, fog, sun, moon, rain, time) goes through ChaosLumen, so a mod
can change it for any pack, and vanilla stays in sync with the pack too. Overrides and fades are explained in
[README.md](README.md#owners-and-overrides).

## Scene values

```java
LumenSceneControl scene = api.sceneControl();
LumenOverride night = LumenOverride.of(OWNER).fading(Duration.ofSeconds(3), Duration.ofSeconds(3));

scene.setVec3(night, LumenSceneValue.SKY_COLOR, new Vector3f(0.45f, 0.04f, 0.04f));
scene.setVec3(night, LumenSceneValue.FOG_COLOR, new Vector3f(0.30f, 0.03f, 0.03f));
scene.setFloat(night, LumenSceneValue.FOG_DENSITY, 3.0f);
scene.setInt(night, LumenSceneValue.MOON_PHASE, 0);
scene.setTexture(night, LumenSceneValue.MOON_TEXTURE, MY_MOON_PHASES);
```

The setter must match the value's type (`value.type()`): floats and vec3s blend smoothly by fade, ints and textures
switch while the override's weight is above zero.

The ones people use most:

| Value | Type | What it does |
| --- | --- | --- |
| `SKY_COLOR`, `FOG_COLOR`, `CLOUD_COLOR` | vec3 | colours, in vanilla and the pack |
| `FOG_DENSITY` | float | multiplier on the pack's fog density |
| `FOG_START`, `FOG_END`, `FOG_SHAPE` | float/int | fog distance in blocks, sphere/cylinder |
| `CELESTIAL_ANGLE`, `WORLD_TIME` | float/int | time of day the pack sees (sun position, shadows) |
| `SUN_COLOR`, `MOON_COLOR` | vec3 | tint on the sun/moon sprites |
| `SUN_GLOW` | float | 0..1, how much the pack's sun shines (glare, shafts, daylight sky) |
| `SUN_TEXTURE`, `MOON_TEXTURE` | texture | replace the sprites (vanilla layout) |
| `MOON_PHASE`, `STAR_BRIGHTNESS` | int/float | moon phase 0..7, star brightness |
| `RAIN_STRENGTH`, `THUNDER_STRENGTH` | float | weather strength, only visually |
| `WETNESS`, `PUDDLE_WETNESS` | float | wet surfaces and puddles, independent of the rain |
| `CAVE_FOG` | float | 0 open sky, 1 underground |
| `NIGHT_VISION`, `BLINDNESS`, `AMBIENT_LIGHT` | float | what the pack thinks of these effects |
| `BLOCK_LIGHT_TINT` | float | strength of coloured block light, 0 turns it off |
| `EXPOSURE` | float | 0..2, brightness of the final image |

The full list with the exact meaning is in `LumenSceneValue`.

If the value has to follow something every frame (a boss's health, distance to a portal), use `setDynamic`, it's
asked once a frame; returning null means "leave what's below me":

```java
scene.setDynamic(LumenOverride.of(OWNER), LumenSceneValue.FOG_DENSITY,
        (value, partialTick) -> boss == null ? null : 1.0f + boss.rage() * 4.0f);
```

`scene.clear(owner, value)` removes one value, `api.clearOverrides(owner)` removes everything.
`currentFloat/currentVec3/...` give you the effective value after all overrides.

## Only in certain places

`within(scope)` limits the override to where the camera is. The scope fades in and out on its own, so walking into a
biome blends nicely:

```java
LumenScope swamp = LumenScope.biomeTag(MyTags.TOXIC_BIOMES).blending(Duration.ofSeconds(4));
api.sceneControl().within(swamp)
        .setVec3(LumenOverride.of(OWNER), LumenSceneValue.FOG_COLOR, new Vector3f(0.3f, 0.42f, 0.12f));
```

Scopes: `dimension`, `biome`, `biomeTag`, `region(AABB)`, `cameraFluid(FogType)`, `cameraFluid(TagKey<Fluid>)`,
combined with `and`. Your own scope implements `LumenScope`, but it needs stable `equals`, records are perfect for that.

## Who draws the sky, sun, moon, stars, clouds, weather

Each `LumenSkyElement` has a mode:

- `PACK` - the pack draws it (default);
- `VANILLA` - vanilla draws it, on top of the pack;
- `HIDDEN` - nobody draws it;
- `MOD` - you draw it.

```java
LumenElementControl elements = api.elementControl();
elements.setMode(eclipse, LumenSkyElement.SUN, LumenElementMode.HIDDEN);
elements.setMode(eclipse, LumenSkyElement.CLOUDS, LumenElementMode.VANILLA);
elements.setRenderer(eclipse, LumenSkyElement.MOON, MyMoon::draw, false);
```

`setRenderer(..., packShaded)`:

- `false` - you draw with your own shading, the result goes into a separate sky buffer and is composited over the
  pack's sky. Premultiplied alpha: alpha you write covers the pack's sky, colour with alpha 0 adds to it. With
  additive blending keep destination alpha untouched (`colorMask(true, true, true, false)`) and restore vanilla
  blending afterwards;
- `true` - your draw goes through the pack's program for that element, as if vanilla drew it.

The renderer's `Context` gives `weight()` (multiply it into your alpha, that's the fade), the camera, `modelView()`
without translation, `projection()` and `sunPathRotation()`, so you can put things on the same path as the sun.
Working example: `api/example/sky/LumenExampleBloodMoon` (own moon) and `LumenExampleEclipse` (own sun covering the
pack's sun).

Hidden elements are also reported to the pack (`lumenFlags`), so a pack that draws, say, procedural clouds can skip
them. Not every pack listens, and for those there are compat mappings (see [support.md](support.md)).

## Lightmap

The 16×16 lightmap (block light × sky light) is what vanilla and every pack sample for lighting. You can recompute it:

```java
api.lightmap().set(LumenOverride.of(OWNER).fading(Duration.ofSeconds(1), Duration.ofSeconds(1)),
        (blockLight, skyLight, vanillaColor, context) -> {
            int red = Math.min(255, ((vanillaColor >> 16) & 0xFF) + blockLight * 6);
            return red << 16 | (vanillaColor & 0x00FFFF);
        });
```

Gets called after vanilla computed its colour; several generators blend by weight. Works with and without a pack.

## Modded dimensions

See [support.md](support.md#your-own-dimension): `api.renderDimensionAs(dimension, Level.OVERWORLD)`.
