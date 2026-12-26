# Shader Packs

Packs written for OptiFine and Iris load as they are; native AvelSL packs are on [Native Packs](Native-Packs.md).

## Choosing a pack

Packs go into the `shaderpacks` folder of the game directory, as zip files or folders. The **Shader Packs** screen lists them, with the built-in pack `Avel <version>` first. It opens from the **Shader Packs...** button on the vanilla Video Settings screen and from the Shader Pack row on the Shaders page of Avel Settings.

A click on a pack loads it; the **Off** row turns shaders off. The status next to the selected pack reads Active, Loading... or Failed to load. With no packs at all the screen says "No shader packs found. Put them into the shaderpacks folder."

| Button | What it does |
| --- | --- |
| Preview | hides the screen and shows the world; a click or any key returns. Key `Q` |
| Open Pack Folder | opens `shaderpacks` in the file manager |
| Shader Options... | opens the options of the loaded pack |
| Pipeline | opens the pipeline editor; active once a pack has loaded |
| Done | closes the screen |

**Next Shader Pack** and **Previous Shader Pack** switch packs without the screen: `Alt` + `Down` and `Alt` + `Up` on Forge and NeoForge, unbound on Fabric. The game shows the new pack name and its place in the list.

The choice is stored in `config/avel/client.json5` as `pack` and `enabled`. When Avel updates, a saved name of an older built-in pack moves to the current one, unless `shaderpacks` holds a folder of that name.

![The Shader Packs screen with the built-in pack selected](../images/shader-packs/packs_en.png)

## Loading and reloading

With **Smooth Shader Loading** on, a pack loads in short steps between frames, and the old picture stays until the new pack is ready. Off, the whole pack loads at once with a short freeze. On OpenGL the shaders are compiled in up to four separate processes named `java`, about 350 MB of memory each, which close by themselves after loading. If memory is tight, set `shaderCompileHelpers` to `false` in `config/chaoslib/chaoslib-core.json5`: loading takes longer and the game stutters meanwhile. A pack that was loaded before comes from the disk cache and needs no compilation. By default Avel also compiles the selected pack on the world loading screen (`warmupOnWorldLoad`).

**Reload Shader Pack** (`R`) reads the selected pack from disk again. With `watchPack` on (the default) Avel reloads by itself when the pack's files or its option file change.

Compiled programs are kept on disk under `cache/chaoslib/gl` or `cache/chaoslib/vulkan`, so the next start compiles less. Entries not used for 30 days are removed.

## Pack problems

When a pack loads with problems, the screen shows a panel "Shader pack problems" with one line per problem. Ctrl+A selects the text, Ctrl+C or the **Copy** button copies it; attach that text to a bug report for the pack or for Avel.

## Converting to AvelSL

For a pack that is not native, the screen shows a **Convert to AvelSL** link under the active pack. It writes a native copy of the pack into a folder next to it named `<pack> AVSL`, selects that copy and reports "Converted N of M programs, left out: ...". The folder holds `CONVERSION.md` with the details. Converting again asks whether to replace the earlier conversion and writes into the same folder; another folder of that name without `CONVERSION.md` is left alone, and the copy gets a number. What the converted pack looks like as code is on [Moving from Iris](Moving-from-Iris.md).

The Distant Horizons programs (`dh_terrain`, `dh_water`, `dh_shadow`) are converted too, and the pack's `#ifdef DISTANT_HORIZONS` code becomes a test of the `DISTANT_HORIZONS` constant, so one converted pack works with the mod installed and without it.

Known difference: under water, the light shafts of a converted pack can be darker than the original's, because its shadow pass blends translucent geometry into the shadow colour targets where the original draws it without blending.

## Shader Options

**Shader Options...** opens the options of the loaded pack: pages on the left, the options of the open page on the right. Hovering an option shows its description and default.

![Shader Options of the built-in pack with the description of Quality](../images/shader-packs/options_en.png)

| Control | What it does |
| --- | --- |
| Search options... | searches every page; Esc clears the search |
| Quality | the pack's quality profile; left click goes up, right click goes down. Custom when the values match no profile |
| Apply | applies the changes |
| Undo | drops the changes not yet applied |
| Reset | sets every option to its default |
| Done | applies the changes and closes the screen |

In a world the Preview key (`Q`), or the toggle next to the search field, opens the live preview: the options stay on the left, the world shows on the right, and every change applies a quarter of a second after the last edit. Dragging over the world turns the camera, the movement keys move the player. Esc closes the preview.

Options a pack marks as live change at once; other changes reload the pack. Values are stored next to the pack in `shaderpacks/<pack>.txt`, the profile as `avel.profile`. The built-in pack uses `shaderpacks/Avel.txt` for every version.

The Shaders page of Avel Settings has the same profile as **Shader Quality** and opens this screen with **Pack Settings**.

## Pipeline editor

The **Pipeline** button, or the **Pipeline editor** key, opens the passes of the loaded pack as a graph. Tabs Node, Parameters, Resources and Edits show and change a pass; undo, redo and reset work on the edits. **Export** saves a copy of the pack with the edits written in, as a new folder `<pack> edited` in `shaderpacks`; an Iris pack is converted to AvelSL first, and edits the source cannot express go to `edits.json` in that folder. The editor is a tool for pack authors; see [AvelSL: Passes](AvelSL-Passes.md).

See also: [Built-in Pack](Built-in-Pack.md), [Performance](Performance.md), [Native Packs](Native-Packs.md), [Configuration](Configuration.md).
