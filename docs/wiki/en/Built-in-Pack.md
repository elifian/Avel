# Built-in Pack

The shader pack inside the Avel jar: what it draws, its quality profiles and option screens. It is a native AvelSL pack, and its source in `examples/Avel` of the Avel repository doubles as an example for pack authors.

![Sunset over water with the built-in pack](../images/built-in-pack/sunset.png)

## What it draws

The pack is listed first on the Shader Packs screen as `Avel <version>`. It draws shadows, water with reflections and a sun reflection, fog with biome haze, light shafts, clouds, stars, an aurora, bloom, waving plants and leaves, glowing blocks, and lava with bubbles, cooling shores and sparks. The Nether gets an ash storm, the End a nebula and floating particles. Heat haze over deserts, badlands and savannas is off by default.

**Border Fog** (Atmosphere, Fog) fades the land into the sky where the drawn world ends. It works in the Overworld, the Nether, the End and in water reflections, and the reach is measured across the ground from the camera. Terrain stays clear up to three quarters of the reach, and fog passes 5 % at about 78 % of it: 75 blocks at 6 chunks, 150 at 12, 300 at 24. Far water loses its biome tint on the way, so the ocean meets the sky without a blue rim. The reach shrinks at once to a missing chunk (past a server's view distance or still loading) and grows back over a few seconds, so new chunks rise out of the fog. With Distant Horizons it is the LOD distance from its settings, or less while the LOD sections around the camera are still generating.

Its options are stored in `shaderpacks/Avel.txt`, and the file survives Avel updates.

## Profiles

The **Quality** row switches between five profiles. The defaults of the pack match High.

| Profile | Shadows | Shadow Resolution | Shadow Distance | Light Shafts | Reflections | Bloom | Clouds |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Potato | off | | | off | off | off | off |
| Low | on | 1024 | 64 | off | off | off | on, 600 |
| Medium | on | 1024 | 96 | on, Low | on | on | on, 850 |
| High | on | 2048 | 128 | on, Medium | on | on | on, 1100 |
| Ultra | on | 4096 | 192 | on, High | on | on | on, 1500 |

The cloud number is **Cloud Distance**. Potato and Low also turn off lava sparks, Potato turns off waving plants. The shadow map never gets larger than the limit of the GPU tier, see [Performance](Performance.md).

## Option screens

| Screen | Options |
| --- | --- |
| Performance | profile, Shadows, Shadow Resolution, Shadow Distance, Light Shaft Quality, Cloud Distance, Reflections |
| Camera | Tonemap (Exposure, Contrast, Saturation, Vibrance), Bloom, Bloom Strength, Vignette, Chromatic Aberration, Underwater Distortion, Heat Haze, Wet Screen |
| Lighting | Light Color per time of day, Block Light, Shadows, Sunlight, Sky Light, Ambient Occlusion, Cave Brightness, Sun Angle |
| Atmosphere | Atmosphere Color per time of day, Fog, Light Shafts, Clouds, Sky, Nether, The End, Biome Atmosphere |
| Materials | Water (opacity, depth darkening, underwater fog, reflections, waves, colours), Waving, Lava |

Sunlight, Sky Light, Fog Density, Cloud Brightness, Exposure, Contrast, Saturation, Vibrance, Bloom Strength and Vignette are live options: they change at once, without reloading the pack.

Options with a non-obvious default:

| Option | Default |
| --- | --- |
| Heat Haze | off |
| Water Waves | off |
| Flickering (block light) | off |
| Chromatic Aberration | off |
| Aurora | some nights, more often in cold biomes |
| Pixel Shadows | 32 |
| Sun Angle | -25 |

See also: [Shader Packs](Shader-Packs.md), [Performance](Performance.md), [Native Packs](Native-Packs.md), [AvelSL: Options](AvelSL-Options.md).
