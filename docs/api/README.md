# Avel API

Use this API to make your mod look right with Avel shader packs, or to change the picture yourself: sky, fog, your
own passes, glowing blocks, your own geometry. None of it touches the pack; you write Java plus a couple of GLSL files
in your mod's resources.

The whole API lives in `dev.elifian.avel.common.api` and every class has Javadoc. These pages are about what to
use and when; for the exact contract of a method read its Javadoc.

## Pages

| File | What's inside |
| --- | --- |
| [support.md](support.md) | Checklist: making your mod work with packs (blocks, render types, glow, fluids, ships, LODs) |
| [scene.md](scene.md) | Sky, fog, sun/moon, weather, lightmap, modded dimensions |
| [shaders.md](shaders.md) | Your GLSL inside pack programs: injections, hooks, uniforms, G-buffer |
| [passes.md](passes.md) | Your own passes in the pack's graph and post effects over the frame |
| [objects.md](objects.md) | Dynamic lights, decals, glow/outline on entities, particles, shadows |
| [geometry.md](geometry.md) | Your own geometry in the pack pipeline, hands, extra cameras |
| [temporal.md](temporal.md) | Ghosting trails: motion for your geometry, rejecting or resetting temporal history |
| [events.md](events.md) | Frame and pack events, pack options from code |
| [menu.md](menu.md) | Styling the Avel menus from a mod or a pack |
| [settings.md](settings.md) | Your own pages in the Avel settings screen |

## Setup

Avel is a client-only mod for 1.20.1 (Fabric/Forge) and 1.21.1 (Fabric/NeoForge), built on ChaosLib.

If Avel is optional for your mod (usually it is), keep all API code in a separate class and only touch it
when the mod is loaded, otherwise you get a `NoClassDefFoundError`:

```java
// NeoForge
if (ModList.get().isLoaded("avel")) {
    MyAvelCompat.init();
}
// Fabric
if (FabricLoader.getInstance().isModLoaded("avel")) {
    MyAvelCompat.init();
}
```

## Getting the API

```java
AvelApi api = AvelApi.get();
```

It's non-null once Avel's client init ran, so you can register everything right in your own client init.
Call it from the render thread unless the Javadoc says otherwise.

There may be no pack at all. `api.isActive()` tells you whether a pack is rendering right now, `api.currentPack()`
gives its info or null. Registrations and overrides survive pack reloads and pack switches, you don't redo them.

## Owners and overrides

Almost every change to the picture goes through an `AvelOverride`, a request that says who changes what, with which
priority, for how long and how smoothly it fades in and out.

```java
static final String OWNER = "mymod:storm";

api.registerOwner(OWNER);

AvelOverride storm = AvelOverride.of(OWNER)
        .withPriority(50)
        .lasting(Duration.ofSeconds(30))
        .fading(Duration.ofSeconds(2), Duration.ofSeconds(3));

api.sceneControl().setFloat(storm, AvelSceneValue.RAIN_STRENGTH, 1.0f);
```

- `owner` is a string like `modid:something`. The player sees your changes under it in the *Mod Overrides* menu.
- Priority: the higher one wins per target, on a tie the latest one.
- `lasting` removes itself after that time. Without it, it stays until you remove it.
- `fading(in, out)` blends numbers and colours from/to whatever is below yours.
- `api.clearOverrides(OWNER)` removes all of yours at once (with the fade-out).

Call `registerOwner` right at init, so the player can block your mod in the settings before you change anything.

## What the player can switch off

In `config/avel/avel-client.json5` and in the *Mod Overrides* menu the player can:

- `modOverrides: false` - turn off every mod override at once;
- `blockedOwners` - block one owner;
- `blockedOverrides` - block single targets of an owner, like `scene:MOON_COLOR` or `element:SUN`.

Don't count on your override being applied. To find out, check `api.activeOverrides()`; every entry has
`isEffective()`.

## Examples inside the mod

`api/example/` has a working example for almost every part of the API. Players switch them on in
*Mod Overrides* → *API Examples*. The code there is kept simple on purpose, copy it as a starting point:

| id | Class | Shows |
| --- | --- | --- |
| `blood_moon` | `sky/AvelExampleBloodMoon` | sky and fog overrides, own moon instead of the pack's |
| `eclipse` | `sky/AvelExampleEclipse` | own sun covering the pack's sun |
| `aurora` | `sky/AvelExampleAurora` | own GL programs in the sky |
| `toxic_fog` | `weather/AvelExampleToxicFog` | biome fog through `levelTicked` |
| `low_health` | `screen/AvelExampleLowHealth` | screen pass + own uniforms |
| `thermal_vision` | `screen/AvelExampleThermalVision` | entity injection + screen pass |
| `heat_haze` | `screen/AvelExampleHeatHaze` | heat shimmer above lava |
| `glowing_ores` | `terrain/AvelExampleGlowingOres` | `SURFACE` hook, block ids in GLSL |
| `floating_section` | `terrain/AvelExampleFloatingSection` | chunk section that bobs and turns, like a ship mod |
| `wind_sway` | `terrain/AvelExampleWindSway` | moving plant vertices, shadows included |
| `underwater_caustics` | `terrain/AvelExampleUnderwaterCaustics` | varyings from vertex to fragment |
| `menu_style` | `menu/AvelExampleMenuStyle` | menu style |
| `soft_glow` | `screen/AvelExampleSoftGlow` | own quarter-res targets, blur passes before a post effect |

## API versions

`AvelApi.apiVersion()` returns the API version of the installed Avel. It goes up by one every time something is
added. Check it before using newer API, so your mod still runs on an older Avel instead of crashing with
`NoSuchMethodError`:

```java
static int avelApiVersion() {
    try {
        return AvelApi.apiVersion();
    } catch (NoSuchMethodError oldAvel) {
        return 0;
    }
}

if (avelApiVersion() >= 1) {
    api.lights().add(OWNER, light.shaped(AvelLightShape.spot(direction, 20, 35)));
}
```

What each version added:

- 0 - everything before `apiVersion()` existed;
- 1 - `apiVersion`, `materials.json`, `AvelModTarget` with `AvelModPass.intoTargets`,
  `AvelPostEffect.withPassesBefore`, `AvelModProgram`, `AvelLightShape`, `AvelDecalTexture`, `AvelOptionRole`,
  `uniform4f`/`uniform1i`/`uniformMatrix4` in geometry draws, chunk section transforms under Sodium, string menu
  options, registering providers without a reload freeze, `depthState`/`clearDepth`/`setSceneDepthMode` for geometry
  depth, `hookSource`/`declarationSource` in shader injections, `.avsl` core shaders for mods (see
  [AvelSL](../avelsl.md#core-shaders-for-mods)), `regions()` with `AvelRegionView` (see
  [geometry](geometry.md#second-world-in-a-window-of-the-frame)), `temporal()` (see [temporal.md](temporal.md)),
  `settingsIntegrations()` (see [settings.md](settings.md)).

### Release markers

Every API type also carries `@ChaosApi.Since("<Avel release>")` (the annotation comes from ChaosLib). The marker is
for the build, not for runtime:

- if your mod builds with the nexa Gradle plugin, its `nexaApiCheck` reads these markers, works out the
  oldest Avel your code can run on and fails the build when `fabric.mod.json`/`mods.toml` lets an older one in.
  The loader then shows a proper "needs Avel x.y" screen instead of a `NoSuchMethodError` mid-game;
- `@ChaosApi.Experimental` API may change without warning; the check prints a warning when you use it;
- when a method gets renamed or its parameter types change, the old signature stays in the jar as a bridge
  (`@ChaosApi.Formerly`), and removed methods come back as stubs (`@ChaosApi.Removed`), so a mod built against an
  older Avel keeps linking.

A marker on a type covers its members and nested types; members added later get their own `@Since`. Without the
plugin you can still read the markers in the Javadoc and pick the dependency range yourself.
