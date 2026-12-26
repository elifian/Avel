# API: Scene

Everything the pack reads about the scene (sky colour, fog, sun, moon, rain, time) goes through Avel, so a mod can change it for any pack, and vanilla stays in step with the pack. Overrides and fades are covered in [API](API.md#owners-and-overrides).

## Scene values

```java
AvelSceneControl scene = api.sceneControl();
AvelOverride night = AvelOverride.of(OWNER).fading(Duration.ofSeconds(3), Duration.ofSeconds(3));

scene.setVec3(night, AvelSceneValue.SKY_COLOR, new Vector3f(0.45f, 0.04f, 0.04f));
scene.setVec3(night, AvelSceneValue.FOG_COLOR, new Vector3f(0.30f, 0.03f, 0.03f));
scene.setFloat(night, AvelSceneValue.FOG_DENSITY, 3.0f);
scene.setInt(night, AvelSceneValue.MOON_PHASE, 0);
scene.setTexture(night, AvelSceneValue.MOON_TEXTURE, MY_MOON_PHASES);
```

The setter must match the value's type (`value.type()`): floats and vec3s blend smoothly by fade, ints and textures switch while the override's weight is above zero.

Commonly used values:

| Value | Type | What it does |
| --- | --- | --- |
| `SKY_COLOR`, `FOG_COLOR`, `CLOUD_COLOR` | vec3 | colours, in vanilla and the pack |
| `FOG_DENSITY` | float | multiplier on the pack's fog density |
| `FOG_START`, `FOG_END`, `FOG_SHAPE` | float/int | fog distance in blocks, sphere or cylinder |
| `CELESTIAL_ANGLE`, `WORLD_TIME` | float/int | time of day the pack sees (sun position, shadows) |
| `SUN_DIRECTION`, `MOON_DIRECTION` | vec3 | normalised view-space direction towards the sun or moon, pack only |
| `SUN_COLOR`, `MOON_COLOR` | vec3 | tint on the sun and moon sprites |
| `SUN_GLOW` | float | 0..1, how much the pack's sun shines (glare, shafts, daylight sky) |
| `SUN_TEXTURE`, `MOON_TEXTURE` | texture | replace the sprites (vanilla layout) |
| `MOON_PHASE`, `STAR_BRIGHTNESS` | int/float | moon phase 0..7, star brightness |
| `CLOUD_HEIGHT` | float | height of the cloud layer in blocks |
| `RAIN_STRENGTH`, `THUNDER_STRENGTH` | float | weather strength, only visually |
| `WETNESS`, `PUDDLE_WETNESS` | float | wet surfaces and puddles, independent of the rain |
| `CAVE_FOG` | float | 0 open sky, 1 underground |
| `NIGHT_VISION`, `BLINDNESS`, `AMBIENT_LIGHT` | float | the values of these effects the pack sees |
| `BLOCK_LIGHT_TINT` | float | strength of coloured block light, 0 turns it off |
| `EXPOSURE` | float | 0..2, brightness of the final image |

The full list and the exact meaning of each value are in `AvelSceneValue`.

A value that follows something every frame (a boss's health, distance to a portal) uses `setDynamic`. Avel calls the supplier once a frame; returning `null` means "leave what is below":

```java
scene.setDynamic(AvelOverride.of(OWNER), AvelSceneValue.FOG_DENSITY,
        (value, partialTick) -> boss == null ? null : 1.0f + boss.rage() * 4.0f);
```

`scene.clear(owner, value)` removes one value, `api.clearOverrides(owner)` removes everything. `currentFloat`, `currentVec3` and the other `current*` methods return the effective value after all overrides.

## Only in certain places

`within(scope)` limits the override to where the camera is. The scope fades in and out on its own, so walking into a biome blends gradually:

```java
AvelScope swamp = AvelScope.biomeTag(MyTags.TOXIC_BIOMES).blending(Duration.ofSeconds(4));
api.sceneControl().within(swamp)
        .setVec3(AvelOverride.of(OWNER), AvelSceneValue.FOG_COLOR, new Vector3f(0.3f, 0.42f, 0.12f));
```

Scopes: `dimension`, `biome`, `biomeTag`, `region(AABB)`, `cameraFluid(FogType)`, `cameraFluid(TagKey<Fluid>)`, combined with `and`. A custom scope implements `AvelScope` and needs a stable `equals`; a record provides one.

## Who draws the sky, sun, moon, stars, clouds, weather

Each `AvelSkyElement` has a mode:

- `PACK`: the pack draws it (default);
- `VANILLA`: vanilla draws it, on top of the pack;
- `HIDDEN`: nobody draws it;
- `MOD`: the mod draws it.

```java
AvelElementControl elements = api.elementControl();
elements.setMode(eclipse, AvelSkyElement.SUN, AvelElementMode.HIDDEN);
elements.setMode(eclipse, AvelSkyElement.CLOUDS, AvelElementMode.VANILLA);
elements.setRenderer(eclipse, AvelSkyElement.MOON, MyMoon::draw, false);
```

`setRenderer(..., packShaded)`:

- `false`: the mod draws with its own shading, the result goes into a separate sky buffer and is composited over the pack's sky. Alpha is premultiplied: alpha the renderer writes covers the pack's sky, colour with alpha 0 adds to it. With additive blending the destination alpha stays untouched (`colorMask(true, true, true, false)`) and vanilla blending is restored afterwards;
- `true`: the draw goes through the pack's program for that element, as if vanilla drew it.

The renderer's `Context` provides `weight()` (the fade, multiplied into the alpha), the camera, `modelView()` without translation, `projection()` and `sunPathRotation()`, so objects can follow the same path as the sun. Working examples: `api/example/sky/AvelExampleBloodMoon` (own moon) and `AvelExampleEclipse` (own sun covering the pack's sun).

Avel also reports hidden elements to the pack (`avelFlags`), so a pack with procedural clouds, say, can skip them. Not every pack reads the flag; compat mappings cover the rest, see [API: Mod Support](API-Mod-Support.md).

## Lightmap

The 16x16 lightmap (block light by sky light) is what vanilla and every pack sample for lighting. A mod can recompute it:

```java
api.lightmap().set(AvelOverride.of(OWNER).fading(Duration.ofSeconds(1), Duration.ofSeconds(1)),
        (blockLight, skyLight, vanillaColor, context) -> {
            int red = Math.min(255, ((vanillaColor >> 16) & 0xFF) + blockLight * 6);
            return red << 16 | (vanillaColor & 0x00FFFF);
        });
```

Avel calls the generator after vanilla has computed its colour; several generators blend by weight. It works with and without a pack.

## Modded dimensions

See [API: Mod Support](API-Mod-Support.md#your-own-dimension): `api.renderDimensionAs(dimension, Level.OVERWORLD)`.

See also: [API](API.md), [API: Mod Support](API-Mod-Support.md), [API: Events](API-Events.md)
