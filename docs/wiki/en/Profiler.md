# Profiler

The frame time overlay and profile recordings from the Tools page. Both work with or without a shader pack, so they also show what Avel costs by itself.

## Overlay

**Profiler Overlay** shows frame timing in the corner of the screen. The **Toggle Shader Profiler** key, unbound by default, switches it on and off.

![The detailed overlay: GPU and CPU time and draw calls per scope](../images/profiler/overlay_en.png)

| Mode | What it shows |
| --- | --- |
| FPS Only | the frame rate |
| Compact | the frame rate, GPU time (how long the graphics card works on one frame) and CPU time (how long the render thread prepares and submits one frame) |
| Detailed | a table of GPU and CPU time per frame stage, world phase and shader pass. The default |

The Detailed table splits a frame into stages: client tick and input, world, GUI and frame setup, and present (copy to the window and buffer swap). The world splits further into vanilla phases (sky, terrain, entities, particles, clouds, weather and others), the shadow map with its parts, and the passes of the pack. The bar behind a name is its share of the frame's GPU time. Values under 1% of the frame are dimmed, and rows with only such values are hidden. With the chat open the table lists every row, a click on a column header sorts by it, and hovering a row explains it.

Frame time counts from the start of the client tick to the buffer swap. The frame limiter's wait after the swap is not counted, so 1000 / FPS can be longer than the frame time. A large CPU time in present means the processor waits for the graphics card or for VSync.

## Recording

**Record Profile**, or the **Record profile** key, starts a recording; the same toggle stops it. While it runs, every frame's CPU and GPU time per profiler scope, garbage collector pauses and render thread stacks are written to `config/avel/profiles/<date and time>.clprof`. Frames over twice the median and over 8 ms are marked as lags. A line under the overlay, or alone when the overlay is off, shows the recording time and the number of lags. After the stop it tells whether the profile was saved.

When the recording stops, Avel also saves a Perfetto trace next to it, `<date and time>.trace.json.gz`. It opens at [ui.perfetto.dev](https://ui.perfetto.dev) and shows every frame on a timeline. A recording plus the pack name and the moment of the stutter is the most useful thing to attach to a performance report.

## Settings screen status

Below the page list, the Avel Settings screen shows the graphics card, the graphics API, the driver version, the pack state and the video memory in use when the driver reports it. On NVIDIA and AMD cards it also shows GPU load, temperature and hot spot temperature.

See also: [Performance](Performance.md), [FAQ](FAQ.md), [Configuration](Configuration.md).
