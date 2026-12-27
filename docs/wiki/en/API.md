# API

`dev.elifian.avel.common.api.AvelApi` is the entry point for other mods. It lets a mod make itself look right under Avel shader packs, or change the picture: sky, fog, extra passes, glowing blocks, its own geometry. The pack itself stays untouched: the mod needs only Java and a few GLSL files in its resources.

The whole API lives in `dev.elifian.avel.common.api` and is documented in Javadoc. These pages cover what to use and when; exact method contracts are in the Javadoc.

## Pages

| Page | What it covers |
| --- | --- |
| [API: Mod Support](API-Mod-Support.md) | Checklist for making a mod work with packs: blocks, render types, glow, fluids, ships, LODs |
| [API: Scene](API-Scene.md) | Sky, fog, sun and moon, weather, lightmap, modded dimensions |
| [API: Shaders](API-Shaders.md) | Mod GLSL inside pack programs: injections, hooks, uniforms, G-buffer |
| [API: Passes](API-Passes.md) | Mod passes in the pack's graph and post effects over the frame |
| [API: Objects](API-Objects.md) | Dynamic lights, decals, glow and outline on entities, particles, shadows |
| [API: Geometry](API-Geometry.md) | Mod geometry in the pack pipeline, hands, extra cameras |
| [API: Temporal](API-Temporal.md) | Ghosting trails: motion for mod geometry, rejecting or resetting frame history |
| [API: Events](API-Events.md) | Frame and pack events, pack options from code |
| [API: Menu](API-Menu.md) | Styling the Avel menus from a mod or a pack |
| [API: Settings](API-Settings.md) | Mod pages in the Avel settings screen |

## Setup

Avel is a client-only mod for 1.20.1 (Fabric and Forge), 1.21.1 (Fabric and NeoForge) and 26.3 (Fabric and NeoForge, beta, Vulkan only), built on ChaosLib. On 1.20.1 Flywheel is not supported; on 26.3 Flywheel, Veil, Sable, Figura and Lodestone are not supported either.

If Avel is optional for the mod, as it usually is, keep all API code in a separate class and touch that class only after checking that Avel is loaded. Otherwise the game crashes with `NoClassDefFoundError`:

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

After Avel's client init the result is never null, so register everything in the mod's own client init. Calls run on the render thread unless the Javadoc says otherwise.

A pack may be absent. `api.isActive()` tells whether a pack is rendering right now, `api.currentPack()` returns its info or `null`. Registrations and overrides survive pack reloads and pack switches, so do not repeat them.

## Owners and overrides

Almost every change to the picture goes through an `AvelOverride`: a request that says who changes what, with which priority, for how long and how smoothly it fades in and out.

```java
static final String OWNER = "mymod:storm";

api.registerOwner(OWNER);

AvelOverride storm = AvelOverride.of(OWNER)
        .withPriority(50)
        .lasting(Duration.ofSeconds(30))
        .fading(Duration.ofSeconds(2), Duration.ofSeconds(3));

api.sceneControl().setFloat(storm, AvelSceneValue.RAIN_STRENGTH, 1.0f);
```

- `owner` is a string like `modid:something`. The player sees the changes under it in the Mod Overrides menu.
- Priority: the higher one wins per target, on a tie the latest one.
- `lasting` removes the override after that time. Without it the override stays until it is removed.
- `fading(in, out)` blends numbers and colours from and to whatever is below the override.
- `api.clearOverrides(OWNER)` removes every override of the owner at once, with the fade-out.

`registerOwner` is called at init, so the player can block the mod in the settings before it changes anything.

## What the player can switch off

In `config/avel/client.json5` and in the Mod Overrides menu the player can:

- `modOverrides: false` turns off every mod override at once;
- `blockedOwners` blocks one owner;
- `blockedOverrides` blocks single targets of an owner, such as `scene:MOON_COLOR` or `element:SUN`.

An override is not guaranteed to apply. `api.activeOverrides()` lists the active ones, and every entry has `isEffective()`.

## Examples inside the mod

`api/example/` holds a working example for almost every part of the API. The player switches them on in the Mod Overrides menu, Example API section. The code is deliberately simple; copy it as a starting point:

| id | Class | Shows |
| --- | --- | --- |
| `blood_moon` | `sky/AvelExampleBloodMoon` | sky and fog overrides, own moon instead of the pack's |
| `eclipse` | `sky/AvelExampleEclipse` | own sun covering the pack's sun |
| `aurora` | `sky/AvelExampleAurora` | own GL programs in the sky |
| `toxic_fog` | `weather/AvelExampleToxicFog` | biome fog through `levelTicked` |
| `low_health` | `screen/AvelExampleLowHealth` | screen pass and own uniforms |
| `thermal_vision` | `screen/AvelExampleThermalVision` | entity injection and screen pass |
| `heat_haze` | `screen/AvelExampleHeatHaze` | heat shimmer above lava |
| `glowing_ores` | `terrain/AvelExampleGlowingOres` | `SURFACE` hook, block ids in GLSL |
| `floating_section` | `terrain/AvelExampleFloatingSection` | chunk section that bobs and turns, like a ship mod |
| `wind_sway` | `terrain/AvelExampleWindSway` | moving plant vertices, shadows included |
| `underwater_caustics` | `terrain/AvelExampleUnderwaterCaustics` | values passed from the vertex stage to the fragment stage |
| `menu_style` | `menu/AvelExampleMenuStyle` | menu style |
| `soft_glow` | `screen/AvelExampleSoftGlow` | own quarter-resolution targets, blur passes before a post effect |

## API versions

`AvelApi.apiVersion()` returns the API version of the installed Avel. It goes up by one every time something is added. A mod checks it before using newer API, so it still runs on an older Avel instead of crashing with `NoSuchMethodError`:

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

- 0: everything before `apiVersion()` existed;
- 1: `apiVersion`, `materials.json`, `AvelModTarget` with `AvelModPass.intoTargets`, `AvelPostEffect.withPassesBefore`, `AvelModProgram`, `AvelLightShape`, `AvelDecalTexture`, `AvelOptionRole`, `uniform4f`, `uniform1i` and `uniformMatrix4` in geometry draws, chunk section transforms under Sodium, string menu options, registering providers without a reload freeze, `depthState`, `clearDepth` and `setSceneDepthMode` for geometry depth, `hookSource` and `declarationSource` in shader injections, `.avsl` core shaders for mods (see [AvelSL: Core Shaders](AvelSL-Core-Shaders.md)), `regions()` with `AvelRegionView` (see [API: Geometry](API-Geometry.md#second-world-in-a-window-of-the-frame)), `temporal()` (see [API: Temporal](API-Temporal.md)), `settingsIntegrations()` (see [API: Settings](API-Settings.md)).

### Release markers

Every API type also carries `@ChaosApi.Since("<Avel release>")`; the annotation comes from ChaosLib. The marker is for the build, not for runtime:

- a mod built with the nexa Gradle plugin gets `nexaApiCheck`: it reads the markers, works out the oldest Avel the code can run on and fails the build when `fabric.mod.json` or `mods.toml` lets an older one in. The loader then shows a proper "needs Avel x.y" screen instead of a `NoSuchMethodError` mid-game;
- `@ChaosApi.Experimental` API may change without warning; the check prints a warning when the mod uses it;
- when a method is renamed or its parameter types change, the old signature stays in the jar as a bridge (`@ChaosApi.Formerly`), and removed methods come back as stubs (`@ChaosApi.Removed`), so a mod built against an older Avel keeps linking.

A marker on a type covers its members and nested types; members added later get their own `@Since`. Without the plugin the markers can still be read in the Javadoc to pick the dependency range by hand.

See also: [API: Mod Support](API-Mod-Support.md), [API: Scene](API-Scene.md), [API: Events](API-Events.md), [Native Packs](Native-Packs.md)
