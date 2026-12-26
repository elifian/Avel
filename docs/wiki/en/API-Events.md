# API: Events

Listening to frame, pack and world events, reading pack info, and changing pack settings from code.

## Listener

Every method of `AvelListener` has a default, so a mod overrides only what it needs:

```java
api.registerListener(new AvelListener() {
    @Override
    public void dayPhaseChanged(AvelDayPhase previous, AvelDayPhase current) {
        if (current == AvelDayPhase.NIGHT && isBloodMoonNight()) {
            startBloodMoon();
        } else if (previous == AvelDayPhase.NIGHT) {
            api.clearOverrides(OWNER);
        }
    }

    @Override
    public void levelTicked(ClientLevel level) {
        updateBiomeFog(level);   // world queries go here, not into frameBegin
    }
});
```

Callbacks run on the render thread unless noted otherwise. An exception in a callback is reported and does not break rendering.

| Group | Methods |
| --- | --- |
| Frame | `frameBegin(partialTick)`, `frameEnd()`, `phaseBegin/phaseEnd(AvelPhase)` |
| Pack passes | `beforePass(pass, stage)` (return false to skip the pass this frame), `afterPass`, `passSkipped(pass, stage, reason)` |
| Shadows | `shadowPassBegin(modelView, projection)`, `shadowPassEnd()` |
| Pack | `packLoaded(pack, isReload)`, `packUnloaded(pack)`, `packFailed(name, problems)`, `shadersToggled(enabled)` |
| Settings | `optionChanging(option, old, new)` (return false to reject), `optionsChanged(changed)` |
| World | `dimensionChanged(dimension, packFolder)`, `dayPhaseChanged`, `weatherChanged`, `levelTicked(level)` |
| Sky | `skyElementModeChanged(element, previous, current)`, `elementVariantSwitched(...)` |
| Other | `targetsResized(width, height)`, `rainSplash(level, particle, x, y, z)` |

Notes:

- overrides set in `frameBegin` apply from that same frame;
- `levelTicked` runs once per client tick, not while single player is paused. Put biome checks, block scans and the like there; `frameBegin` runs every frame and has to stay light;
- `dayPhaseChanged` and `weatherChanged` get `previous == null` on the first tick of a level;
- `rainSplash` is called for every vanilla rain splash and smoke puff near the player, which in heavy rain means many calls a tick; returning false drops it (for a mod that draws its own splashes);
- `passSkipped` tells why a pack pass did not run: `DISABLED` by an override or `CANCELLED` by a listener.

## Pack info

```java
if (api.isActive()) {
    AvelPackInfo pack = api.currentPack();
    pack.name();          // folder/zip name
    pack.profile();       // active profile
    pack.hasShadows();
    pack.isNative();      // AvelSL pack
}
api.availablePacks();     // what's in the shaderpacks folder
api.passes();             // passes of the current dimension, in execution order
api.targets();            // allocated render targets with format and size
```

`api.selectPack(name)` switches the pack (`null` turns shaders off), `api.reload()` reloads the current one.

## Pack settings from code

```java
AvelPackOptions options = api.packOptions();
options.value("SHADOW_DISTANCE");          // staged value if changed, else applied
options.allowedValues("SHADOW_DISTANCE");
options.set("SHADOW_DISTANCE", "128.0");   // false = unknown option, value not allowed, or a listener vetoed it
options.setProfile("LOW");
if (options.hasPendingChanges()) {
    options.apply();                       // stores and reloads, like Apply in the menu
}
```

Toggles are `"true"` and `"false"`. Do not change the player's settings behind their back; this is for cases like a modpack that ships a preset.

Option names are the pack's own. To change a common setting of any pack, the mod asks for its role (API version 1):

```java
String shadows = options.option(AvelOptionRole.SHADOW_RESOLUTION);   // null: this pack has no such option
if (shadows != null && options.allowedValues(shadows).contains("1024")) {
    options.set(shadows, "1024");
}
```

Roles: `SHADOWS`, `SHADOW_RESOLUTION`, `SHADOW_DISTANCE`, `SUN_PATH_ROTATION`, `AMBIENT_OCCLUSION`, `VOLUMETRIC_LIGHT`, `BLOOM`, `DEPTH_OF_FIELD`, `MOTION_BLUR`, `REFLECTIONS`, `CLOUDS`, `ANTI_ALIASING`. A native pack names them with `role(...)` on an AvelSL option; see [AvelSL: Options](AvelSL-Options.md). Other packs are matched by the OptiFine standard names (`shadowMapResolution`, `shadowDistance`, `sunPathRotation`, `ambientOcclusionLevel`) or by a `role.<key>` line in `shaders.properties`, such as `role.bloom=BLOOM_ENABLED`.

See also: [API](API.md), [API: Passes](API-Passes.md), [API: Scene](API-Scene.md)
