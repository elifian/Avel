# Getting Started

## Installing

Avel is client-only; a server does not need it. Put the jar for your loader and Minecraft version into `mods`.

| Minecraft | Loaders | Status |
| --- | --- | --- |
| 1.21.1 | NeoForge, Fabric | main version |
| 1.20.1 | Forge, Fabric | without Flywheel support |
| 26.3 | NeoForge, Fabric | beta, shader packs need the Vulkan renderer |

Avel bundles the parts of ChaosLib it needs, so NeoForge and Forge need nothing else; Fabric needs Fabric API. You can also install the full ChaosLib next to it, as long as it is not older than the version Avel was built with. Avel replaces Iris (Oculus on Forge), and the loader refuses to start with both.

Optional mods it works with are listed on [Compatibility](Compatibility.md).

## First launch

After the first start no shader pack is selected and the world looks like vanilla. Shader packs go into the `shaderpacks` folder of the game directory, as zip files or folders. Avel also ships a pack of its own, listed first as `Avel <version>`, see [Built-in Pack](Built-in-Pack.md).

The quickest way to see a pack is **Toggle Shaders** (`K`). It turns on the pack set in the config, or the first one in the list, the built-in pack, when none is set; after shaders are turned off, it brings the previous pack back. Other packs: [Shader Packs](Shader-Packs.md).

On 26.3 shader packs run only with the Vulkan renderer. With OpenGL selected the pack list says so, and the shader keys show the same message.

## Settings screens

Avel's settings sit on one screen, **Avel Settings**, split into pages:

![The Shaders and Rendering pages of Avel Settings](../images/getting-started/settings_en.png)

| Page | What is there |
| --- | --- |
| Shaders | the shader pack, its quality profile and options, Smooth Shader Loading |
| Rendering | render scale, upscaler, shadows, frame limits, see [Performance](Performance.md) |
| Tools | Profiler Overlay, Record Profile, Mod Overrides |
| Special Features | Menu Follows Cursor, Menu Button Position, Color Blindness, Flash Protection, Brightness Limit |
| Experimental | Spread Mob Ticks, and on 1.21.1 Text Mesh Cache and Solid Far Leaves |
| Distant Horizons | LOD shadows and translucency, shown only with Distant Horizons installed |
| Integrations | pages other mods add through the API |

Rows that cost frame rate carry a label such as "Performance: medium, GPU", which tells how much the setting costs and whether the graphics card or the processor pays for it.

The screen opens in three ways:

- the **Avel Settings** button on the pause and title screens. Holding the right mouse button drags it, Shift shows the details, `End` hides or shows it. **Menu Button Position** on Special Features opens a screen where the button is dragged into place;
- the **Avel Settings** key, unbound by default;
- with Sodium, or Embeddium on Forge 1.20.1, the same pages are in its video settings screen, and the button on the pause and title screens is not shown.

The vanilla Video Settings screen also gets a **Shader Packs...** button that opens the pack list.

Everything on these screens is saved to `config/avel/client.json5` and applies without a restart, see [Configuration](Configuration.md).

## Keys

All keys are in the Avel category of the Controls screen.

| Key | Default | What it does |
| --- | --- | --- |
| Toggle Shaders | `K` | turns shaders off and back on; turns on the pack set in the config, or the first pack in the list when none is set |
| Reload Shader Pack | `R` | reloads the selected pack from disk |
| Next Shader Pack | `Alt` + `Down`, unbound on Fabric | switches to the next pack in the list |
| Previous Shader Pack | `Alt` + `Up`, unbound on Fabric | switches to the previous pack |
| Avel Settings | unbound | opens Avel Settings |
| Toggle Shader Profiler | unbound | shows or hides the profiler overlay |
| Record profile | unbound | starts or stops a profile recording |
| Pipeline editor | unbound | opens the pipeline editor of the loaded pack |
| Preview in Shader Screens | `Q` | in Avel's screens, hides the screen to show the world |
| Show/Hide Menu Button | `End` | on the pause and title screens, hides or shows the Avel button |

See also: [Shader Packs](Shader-Packs.md), [Performance](Performance.md), [Configuration](Configuration.md), [FAQ](FAQ.md).
