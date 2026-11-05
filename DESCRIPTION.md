<center>

# Avel

### A shader pack runtime built for speed, for mods and for weak hardware.

**Load your shader packs, keep your frame rate. Avel runs them on its own GPU-driven renderer and lets other mods take part in the picture.**

<img src="https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1-62B47A?style=for-the-badge" alt="Minecraft 1.20.1 and 1.21.1"/> <img src="https://img.shields.io/badge/Loaders-Forge%20%7C%20NeoForge%20%7C%20Fabric-DF8A3A?style=for-the-badge" alt="Forge, NeoForge and Fabric"/> <img src="https://img.shields.io/badge/License-CC%20BY--NC--SA%204.0-EF9421?style=for-the-badge" alt="CC BY-NC-SA 4.0"/>

</center>

---

Avel loads shader packs and draws the world with them, in place of Iris or OptiFine. Classic packs in the OptiFine and Iris format load as they are, and Avel ships with its own pack, so shaders work right after installing.

Every pack is turned into a render graph once, when it loads. After that, each frame runs the prepared passes with the frame state in a single GPU buffer, without rebuilding anything along the way. On top of that come the settings that make shaders playable on modest hardware: lower render scale with upscaling, shadows that are not redrawn every frame, and frame pacing.

## What you get

### Performance

- **Render scale with upscaling.** Render the world at a lower resolution and rebuild it with Avel's temporal upscaler (techniques from AMD FSR 3.1, AMD FSR 1 for packs without temporal support), from Performance to Native, with adjustable sharpness.
- **Cheaper shadows.** Update the shadow map every few frames, reuse it while nothing changes, and cap the shadow distance.
- **Adaptive frame pacing.** Keeps frame times even, targeting your monitor or a frame rate you choose.
- **Quieter menus.** Separate frame rate limits for menus and for the game in the background.
- **Smooth loading.** Shaders compile while the world loads, with progress shown instead of a frozen screen.

### Shader packs

- A built-in pack with shadows, water, reflections, fog, god rays and bloom.
- Pack selection and options screens with quality profiles, search, undo and live preview.
- Packs reload a moment after you save their files, with the world still loaded.
- A native pack format: one `avel.json5` file describes options, menus, render targets and passes, top to bottom.

### Distant Horizons

- LOD terrain is drawn by the shader pack, with LOD shadows and translucent LODs as separate options.

### Accessibility

- **Colour blindness correction.** A short test in game measures red-green and blue-yellow colour vision separately, so combined losses are covered too, then tunes a correction while you look at items and the world.

### For mod developers

- Mods can add their own passes, programs, uniforms and materials without editing the GLSL of a pack.
- Sky, sun, moon, clouds, fog, weather and time seen by any pack go through Avel, so a mod can override them for every pack at once.
- Models rendered by ChaosLib are shaded by the active pack.
- A built-in profiler shows the GPU and CPU cost of every pass, with a recording mode for frame spikes.

## FAQ

**What do I need?**
Avel alone; it carries the parts of ChaosLib it needs. On Fabric, also Fabric API.

**Does it work with Sodium?**
Yes. On Forge 1.20.1 it works with Embeddium.

**Can I use it together with Iris or OptiFine?**
No. All of them take over world rendering, so keep only one.

**Will my shader pack work?**
Packs made for OptiFine and Iris are the target. If a pack fails to load, Avel lists the problems on the pack screen.

**Client or server?**
Client only.

**Which versions?**
Minecraft 1.20.1 on Forge and Fabric, Minecraft 1.21.1 on NeoForge and Fabric.

## License

Avel is licensed under CC BY-NC-SA 4.0 with additional terms. Non-commercial use, modification and redistribution are allowed with attribution under the same license. Commercial use needs written permission. Parts of the upscaler are ported or adapted from AMD FidelityFX Super Resolution 1 and 3.1, under the MIT license (see NOTICE).
