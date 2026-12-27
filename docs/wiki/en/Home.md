# Avel

Avel is a shader mod for Minecraft. It loads OptiFine and Iris shader packs, native packs written in AvelSL and a pack of its own. It also draws the world at a lower internal resolution and upscales it, limits the frame rate, corrects colours for colour blindness, and lets other mods change the picture through an API. Avel is client-side and runs on Minecraft 1.21.1 with NeoForge or Fabric, on 1.20.1 with Forge or Fabric, and as a beta on 26.3 with NeoForge or Fabric. License: CC BY-NC-SA 4.0 with additional terms.

## Players

- [Getting Started](Getting-Started.md): installing, the settings screens, the keys.
- [Shader Packs](Shader-Packs.md): choosing and reloading a pack, the options screen, quality profiles, pack problems, conversion to AvelSL.
- [Built-in Pack](Built-in-Pack.md): the pack that ships with Avel, its profiles and option screens.
- [Performance](Performance.md): render scale and the upscaler, GPU tiers, shadows, frame pacing.
- [Colour Vision](Colour-Vision.md): the colour blindness test and correction, flash protection, the brightness limit.
- [Distant Horizons](Distant-Horizons.md): LODs under a shader pack, their shadows and translucent water.
- [Profiler](Profiler.md): the frame time overlay and profile recordings.
- [Mod Overrides](Mod-Overrides.md): what mods change through the API, blocking them, the API examples.
- [Configuration](Configuration.md): every key of `config/avel/client.json5` with its default and range.
- [Compatibility](Compatibility.md): Sodium, Embeddium, Flywheel, Distant Horizons and other mods, by version.

## Pack authors

- [Native Packs](Native-Packs.md): what makes a pack native and how Avel loads it.
- [AvelSL](AvelSL.md): the language, a complete small pack, the layout of modules.
- [AvelSL: Options](AvelSL-Options.md): options, settings, menu screens, profiles, texts, layers.
- [AvelSL: Worlds](AvelSL-Worlds.md): dimensions and the groups of blocks, items and entities.
- [AvelSL: Resources](AvelSL-Resources.md): targets, surface fields, images, buffers, history.
- [AvelSL: Passes](AvelSL-Passes.md): the kinds of pass and what each one draws.
- [AvelSL: Stages](AvelSL-Stages.md): stage blocks, built-ins, interfaces, generics.
- [AvelSL: Uniforms](AvelSL-Uniforms.md): uniforms, custom uniforms, host textures, flags.
- [AvelSL: Library](AvelSL-Library.md): the `avel` module of shared functions.
- [AvelSL: Core Shaders](AvelSL-Core-Shaders.md): replacing vanilla shaders.
- [AvelSL: Errors](AvelSL-Errors.md): compiler messages and their fixes.
- [AvelSL: Levels and Limits](AvelSL-Levels-and-Limits.md): what the GPU has to provide, fixed limits of the language.
- [Moving from Iris](Moving-from-Iris.md): Iris constructs and their AvelSL form.

## Mod authors

- [API](API.md): setup, owners, overrides, versions.
- [API: Mod Support](API-Mod-Support.md): making a mod's blocks, render types and shaders look right under packs.
- [API: Scene](API-Scene.md): sky, fog, sun, moon, weather and time for any pack.
- [API: Shaders](API-Shaders.md): GLSL injections into pack programs.
- [API: Passes](API-Passes.md): full screen passes and post effects.
- [API: Objects](API-Objects.md): lights, decals and effects on objects.
- [API: Geometry](API-Geometry.md): a mod's own geometry under a pack.
- [API: Temporal](API-Temporal.md): ghosting trails and the frame history.
- [API: Events](API-Events.md): listeners and pack settings.
- [API: Menu](API-Menu.md): styles of the Avel screens.
- [API: Settings](API-Settings.md): a mod's own pages in the Avel settings.

[Translating](Translating.md): putting Avel's interface into another language.

Short questions and answers: [FAQ](FAQ.md).
