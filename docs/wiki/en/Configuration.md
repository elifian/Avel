# Configuration

Every key of Avel's config file, grouped by section. Most also have a row on the Avel Settings screens.

## Files and the settings screen

Avel keeps its settings in `config/avel/client.json5`. Changes apply without a restart, from the settings screens or from editing the file: Avel watches the file and re-applies it on save. Comments are not kept. An unknown key is logged and dropped on the next save. If the file cannot be parsed, the settings in use stay as they are; a value out of range is logged and the file is not rewritten.

An older flat `config/avel-client.json5` is moved into the new file once and kept as `.bak`.

Other files: pack options in `shaderpacks/<pack>.txt` ([Shader Packs](Shader-Packs.md)), profile recordings in `config/avel/profiles/` ([Profiler](Profiler.md)).

## shaders

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `enabled` | `true` | | shaders on or off |
| `pack` | `null` | file or folder name in `shaderpacks` | the selected pack, `null` for none |
| `showLoadingProgress` | `true` | | Smooth Shader Loading: compile in short steps between frames. `false` loads at once with a short freeze and no progress bar |
| `warmupOnWorldLoad` | `true` | | compile the selected pack on the world loading screen |
| `watchPack` | `true` | | reload the selected pack when its files or its option file change on disk |
| `dumpShaders` | `false` | | write every compiled shader to `shaderpacks/avsl_dump/<pack>/`, for pack authors |
| `fullBarriers` | `false` | | wait for all earlier GPU work before every pack pass; slow, for pack authors chasing a synchronisation bug |

## rendering

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `renderScale` | `0.77` | `0`, or 0.5 to 1 | Render Scale; `0` takes it from the GPU tier |
| `adaptiveRenderScale` | `false` | | Adaptive render scale: lower the scale below the frame pacing target, raise it back up to `renderScale` |
| `upscalerSharpness` | `100` | 0 to 100 | Upscaler Sharpness, `0` turns sharpening off |
| `renderScaleWithoutShaders` | `false` | | Scale Without Shaders, 1.21.1 only |
| `gpuTier` | `null` | `INTEGRATED`, `MAINSTREAM`, `HIGH` | force a GPU tier, `null` detects it |
| `textMeshCache` | `true` | | Text Mesh Cache, 1.21.1 only |
| `terrainAxisShortcuts` | `true` | | skip square roots and divisions for normals of axis-aligned terrain faces; the result is identical |
| `farOpaqueLeaves` | `false` | | Solid Far Leaves, 1.21.1 with Sodium only |
| `farLeavesDistance` | `32` | 8 to 256 | distance in blocks from which leaves are drawn solid |

## shadows

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `shadowCadence` | `2` | `0`, or 1 and more | Shadow Updates: redraw shadows every N frames, your own player's every frame while you move; `0` takes N from the GPU tier. The slider goes up to 4 |
| `shadowDistance` | `0` | `0`, or chunks | Max Shadow Distance, `0` takes it from the GPU tier |
| `shadowReuse` | `true` | | Shadow Reuse |
| `shadowReuseFrames` | `8` | 1 to 30 | most shadow frames in a row the terrain shadow cache is kept |
| `shadowBlockEntityDistance` | `32` | 0 to 64 | Block Entity Shadows in blocks, `0` = none |
| `shadowEntityDistance` | `64` | 0 to 128 | Entity Shadows in blocks, players included, `0` = none |
| `shadowEntityCadence` | `1` | 1 to 4 | Entity Shadow Updates: every N shadow frames; needs `shadowReuse` |
| `shadowCheapPlayers` | `true` | | players cast shadows from the body, cape and elytra only; a Figura avatar is kept |
| `shadowSectionCache` | `true` | | with Sodium, reuse the list of terrain sections in the shadow view |

## framePacing

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `framePacingWithoutShaders` | `true` | | Frame Limits Without Shaders |
| `adaptiveFramePacing` | `true` | | Adaptive Frame Pacing: cap FPS at the target |
| `framePacingTargetFps` | `-1` | `-1`, `0`, or 30 to 240 | Frame Pacing Target; `0` = monitor refresh rate, `-1` = monitor refresh rate ×1.5 |
| `throttleInMenus` | `true` | | Limit Menu FPS, on pause and while loading |
| `menuFps` | `30` | 10 to 120 | Menu FPS |
| `throttleInBackground` | `true` | | Limit Background FPS; a minimized window skips drawing the world |
| `backgroundFps` | `10` | 5 to 60 | Background FPS |
| `spreadEntityTicks` | `false` | | Spread Mob Ticks |

## compat

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `distantHorizonsShadows` | `true` | | LOD Shadows |
| `distantHorizonsTranslucent` | `true` | | Translucent LODs |
| `flywheelBackendReselect` | `true` | | re-apply the Flywheel backend `avel:flywheel_instancing` once the pack is ready, as `/flywheel backend` does |

## profiler

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `profilerOverlay` | `false` | | Profiler Overlay |
| `profilerOverlayMode` | `2` | 0 to 2 | 0 FPS Only, 1 Compact, 2 Detailed |

## overrides

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `modOverrides` | `true` | | Allow Mod Overrides |
| `blockedOwners` | `[]` | owner ids | owners whose overrides are ignored completely |
| `blockedOverrides` | `{}` | `{"owner": ["kind:target"]}` | single blocked targets per owner |
| `examples` | `[]` | example ids | enabled API examples |
| `collapsedOverrideSections` | `[]` | mod ids, `example_api` | folded sections of the Mod Overrides screen |

## accessibility

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `colorBlindness` | `null` | `protan`, `deutan`, `null` | red-green type of the correction |
| `colorBlindnessSeverity` | `0` | 0 to 1 | red-green loss, 1 = dichromacy |
| `colorBlindnessBlueYellow` | `0` | 0 to 1 | blue-yellow loss, 1 = tritanopia |
| `colorCorrectionStrength` | `1` | 0 to 2 | strength of the correction |
| `colorCorrectionEnabled` | `true` | | the correction is applied |
| `flashProtection` | `false` | | Flash Protection |
| `brightnessLimit` | `100` | 40 to 100 | Brightness Limit in percent, 100 = no limit |

## menu

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `menuFollowsCursor` | `true` | | the cursor in the pack options menu moves the background animations |
| `menuButton` | `true` | | without Sodium, show the Avel button on the pause and title screens |
| `pauseButtonAnchor` | `null` | translation key of a widget, `screen` | what the pause screen button is placed against; `screen` = the screen centre, `null` = automatic |
| `pauseButtonOffsetX` | `0` | GUI pixels | horizontal offset from the anchor's edge |
| `pauseButtonOffsetY` | `0` | GUI pixels | vertical offset from the anchor's edge |
| `titleButtonAnchor` | `null` | translation key of a widget, `screen` | the same for the title screen button |
| `titleButtonOffsetX` | `0` | GUI pixels | horizontal offset on the title screen |
| `titleButtonOffsetY` | `0` | GUI pixels | vertical offset on the title screen |

The Menu Button Position screen writes the button keys; you rarely need to edit them by hand.

See also: [Performance](Performance.md), [Colour Vision](Colour-Vision.md), [Mod Overrides](Mod-Overrides.md), [Getting Started](Getting-Started.md).
