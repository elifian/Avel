# Events and pack options

## Listener

One interface, every method has a default, override only what you need:

```java
api.registerListener(new LumenListener() {
    @Override
    public void dayPhaseChanged(LumenDayPhase previous, LumenDayPhase current) {
        if (current == LumenDayPhase.NIGHT && isBloodMoonNight()) {
            startBloodMoon();
        } else if (previous == LumenDayPhase.NIGHT) {
            api.clearOverrides(OWNER);
        }
    }

    @Override
    public void levelTicked(ClientLevel level) {
        updateBiomeFog(level);   // world queries go here, not into frameBegin
    }
});
```

Everything runs on the render thread unless said otherwise, and an exception in your callback is reported and doesn't
break rendering.

| Group | Methods |
| --- | --- |
| Frame | `frameBegin(partialTick)`, `frameEnd()`, `phaseBegin/phaseEnd(LumenPhase)` |
| Pack passes | `beforePass(pass, stage)` (return false to skip the pass this frame), `afterPass`, `passSkipped(pass, stage, reason)` |
| Shadows | `shadowPassBegin(modelView, projection)`, `shadowPassEnd()` |
| Pack | `packLoaded(pack, isReload)`, `packUnloaded(pack)`, `packFailed(name, problems)`, `shadersToggled(enabled)` |
| Options | `optionChanging(option, old, new)` (return false to reject), `optionsChanged(changed)` |
| World | `dimensionChanged(dimension, packFolder)`, `dayPhaseChanged`, `weatherChanged`, `levelTicked(level)` |
| Sky | `skyElementModeChanged(element, previous, current)`, `elementVariantSwitched(...)` |
| Other | `targetsResized(width, height)`, `rainSplash(level, particle, x, y, z)` |

A few notes:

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
    LumenPackInfo pack = api.currentPack();
    pack.name();          // folder/zip name
    pack.profile();       // active profile
    pack.hasShadows();
    pack.isNative();      // ChaosLumen native pack (lumen.json5)
}
api.availablePacks();     // what's in the shaderpacks folder
api.passes();             // passes of the current dimension, in execution order
api.targets();            // allocated render targets with format and size
```

`api.selectPack(name)` switches the pack (null turns shaders off), `api.reload()` reloads the current one.

## Pack options from code

```java
LumenPackOptions options = api.packOptions();
options.value("SHADOW_DISTANCE");          // staged value if changed, else applied
options.allowedValues("SHADOW_DISTANCE");
options.set("SHADOW_DISTANCE", "128.0");   // false = unknown option, value not allowed, or a listener vetoed it
options.setProfile("LOW");
if (options.hasPendingChanges()) {
    options.apply();                       // stores and reloads, like Apply in the menu
}
```

Toggles are `"true"`/`"false"`. Don't change the player's settings behind their back; this is for things like "your
modpack ships a preset".

Option names are the pack's own. To touch a common setting of any pack, ask for its role (API version 1):

```java
String shadows = options.option(LumenOptionRole.SHADOW_RESOLUTION);   // null: this pack has no such option
if (shadows != null && options.allowedValues(shadows).contains("1024")) {
    options.set(shadows, "1024");
}
```

Roles: `SHADOWS`, `SHADOW_RESOLUTION`, `SHADOW_DISTANCE`, `SUN_PATH_ROTATION`, `AMBIENT_OCCLUSION`,
`VOLUMETRIC_LIGHT`, `BLOOM`, `DEPTH_OF_FIELD`, `MOTION_BLUR`, `REFLECTIONS`, `CLOUDS`, `ANTI_ALIASING`. A native
pack names them in the `roles` section of `lumen.json5`. Other packs are matched by the OptiFine standard names
(`shadowMapResolution`, `shadowDistance`, `sunPathRotation`, `ambientOcclusionLevel`) or by a `role.<key>` line in
`shaders.properties`, aka `role.bloom=BLOOM_ENABLED`.
