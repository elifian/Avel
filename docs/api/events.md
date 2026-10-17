# Events and pack options

## Listener

Every method of `AvelListener` has a default, so override only what you need:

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

Callbacks run on the render thread unless noted otherwise. An exception in your callback is reported and doesn't
break rendering.

| Group | Methods |
| --- | --- |
| Frame | `frameBegin(partialTick)`, `frameEnd()`, `phaseBegin/phaseEnd(AvelPhase)` |
| Pack passes | `beforePass(pass, stage)` (return false to skip the pass this frame), `afterPass`, `passSkipped(pass, stage, reason)` |
| Shadows | `shadowPassBegin(modelView, projection)`, `shadowPassEnd()` |
| Pack | `packLoaded(pack, isReload)`, `packUnloaded(pack)`, `packFailed(name, problems)`, `shadersToggled(enabled)` |
| Options | `optionChanging(option, old, new)` (return false to reject), `optionsChanged(changed)` |
| World | `dimensionChanged(dimension, packFolder)`, `dayPhaseChanged`, `weatherChanged`, `levelTicked(level)` |
| Sky | `skyElementModeChanged(element, previous, current)`, `elementVariantSwitched(...)` |
| Other | `targetsResized(width, height)`, `rainSplash(level, particle, x, y, z)` |

Notes:

- overrides you set in `frameBegin` apply from that same frame;
- `levelTicked` is once per client tick (and not while single player is paused), that's where biome checks,
  block scans and the like belong. `frameBegin` runs every frame, keep it light;
- `dayPhaseChanged` and `weatherChanged` get `previous == null` on the first tick of a level;
- `rainSplash` is called for every vanilla rain splash and smoke puff near the player, up to ~100 times a tick in heavy
  rain, return false to drop it (when your mod draws its own splashes);
- `passSkipped` tells you why a pack pass didn't run: `DISABLED` by an override or `CANCELLED` by a listener.

## Pack info

```java
if (api.isActive()) {
    AvelPackInfo pack = api.currentPack();
    pack.name();          // folder/zip name
    pack.profile();       // active profile
    pack.hasShadows();
    pack.isNative();      // Avel native pack (avel.json5)
}
api.availablePacks();     // what's in the shaderpacks folder
api.passes();             // passes of the current dimension, in execution order
api.targets();            // allocated render targets with format and size
```

`api.selectPack(name)` switches the pack (null turns shaders off), `api.reload()` reloads the current one.

## Pack options from code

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

Toggles are `"true"`/`"false"`. Don't change the player's settings behind their back; this is meant for cases like
a modpack shipping a preset.

Option names are the pack's own. To touch a common setting of any pack, ask for its role (API version 1):

```java
String shadows = options.option(AvelOptionRole.SHADOW_RESOLUTION);   // null: this pack has no such option
if (shadows != null && options.allowedValues(shadows).contains("1024")) {
    options.set(shadows, "1024");
}
```

Roles: `SHADOWS`, `SHADOW_RESOLUTION`, `SHADOW_DISTANCE`, `SUN_PATH_ROTATION`, `AMBIENT_OCCLUSION`,
`VOLUMETRIC_LIGHT`, `BLOOM`, `DEPTH_OF_FIELD`, `MOTION_BLUR`, `REFLECTIONS`, `CLOUDS`, `ANTI_ALIASING`. A native
pack names them in the `roles` section of `avel.json5`. Other packs are matched by the OptiFine standard names
(`shadowMapResolution`, `shadowDistance`, `sunPathRotation`, `ambientOcclusionLevel`) or by a `role.<key>` line in
`shaders.properties`, such as `role.bloom=BLOOM_ENABLED`.
