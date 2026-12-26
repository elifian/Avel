# Performance

Everything on the Rendering page of Avel Settings, plus the GPU tier behind its automatic values. Each setting has a key in `config/avel/client.json5`, listed on [Configuration](Configuration.md).

## Render scale

**Render Scale** sets the internal resolution of the world; the interface always stays at full resolution. With a shader pack the pack's buffers shrink. Without a pack the world is drawn at full resolution unless **Scale Without Shaders** is on.

| Slider | Scale |
| --- | --- |
| Adaptive | picked between 50% and 100% to hold the frame pacing target |
| Performance | 50% |
| Balanced | 58% |
| Quality | 67% |
| Ultra Quality | 77%, the default |
| Native | 100% |

The slider takes any value from 50% to 100% in 1% steps; the names mark the presets. A lower scale helps only while the graphics card holds the frame rate back. Shadows, entity and chunk geometry, the processor and the upscaler itself do not shrink with the scale, so a frame limited by the processor gains nothing.

Adaptive lowers the scale when the frame rate falls below **Frame Pacing Target** (or the monitor refresh rate) and raises it back when there is headroom.

### Why Avel is faster than Iris

Avel draws the same pack but skips work the frame does not show:

- the shadow map is redrawn every other frame by default, and terrain shadows come from a cache while the sun, the camera and the blocks stay put; only moving objects are redrawn every frame;
- shadow distance follows the graphics card class, so a weaker card does not draw shadows out to the pack's full range;
- the world is drawn at a lower scale and the upscaler rebuilds the full picture from several frames.

## Upscaler

With a shader pack, Avel's temporal upscaler rebuilds the full-resolution image from several frames using motion vectors and keeps thin details such as wires and grass stable. It borrows techniques from AMD FSR 3.1. Packs without temporal support, and the world without a pack, use AMD FSR 1.

**Upscaler Sharpness** (0 to 100, default 100) applies AMD FSR RCAS sharpening after upscaling. At Render Scale 100% it applies only to packs with temporal anti-aliasing, at 30% of the strength. High values restore detail lost to upscaling and add halos on edges; 0 turns sharpening off and, with FSR 1, skips its pass.

**Scale Without Shaders** (1.21.1 only) draws the world without a pack at the Render Scale and upscales it with FSR 1 before the interface is drawn. The held item is drawn at the reduced scale too. It stays off while Fabulous graphics is selected.

## GPU tiers

At start Avel sorts the graphics card into a tier by its renderer name. The tier caps the shadow map resolution of every pack and gives the values that automatic settings use.

| Tier | Graphics cards | Render scale | Shadow updates | Shadow map limit | Shadow distance |
| --- | --- | --- | --- | --- | --- |
| `INTEGRATED` | Intel, Apple M, Mali, Adreno, AMD integrated Radeon, software renderers | 75% | every 2 frames | 1024 | 4 chunks |
| `MAINSTREAM` | GeForce GTX 900 and 1000, GT, Radeon RX 400 and 500, Vega, R9, HD, Quadro K | 100% | every frame | 2048 | 8 chunks |
| `HIGH` | everything else | 100% | every frame | none | no limit |

Discrete Intel Arc cards (A and B series) are `HIGH`; Arc graphics built into a processor are `INTEGRATED`. `gpuTier` in the config file forces a tier: `"gpuTier": "HIGH"`.

The render scale, shadow updates and shadow distance follow the tier when their key is `0`. Out of the box only the shadow distance does: the render scale starts at 77% and shadow updates at every 2 frames.

## Shadows

These settings work with any pack that has a shadow pass.

| Setting | Default | What it does |
| --- | --- | --- |
| Shadow Updates | every 2 frames | redraws the shadow map every N frames, from 1 to 4, or Auto by tier. Fewer updates are faster, moving shadows lag behind |
| Shadow Reuse | on, 8 frames | keeps terrain shadows and redraws only moving casters while the sun, the camera cell and the blocks stay the same. Max Reused Frames (1 to 30) is how many shadow frames in a row the cache is kept |
| Max Shadow Distance | Auto | how far terrain and entities still cast shadows, from 1 to 32 chunks or Unlimited. The shadow area set by the pack stays the same |
| Block Entity Shadows | 32 blocks | block entities cast shadows within this distance, 0 to 64, 0 turns them off. Flywheel instances beyond it are skipped on the GPU |
| Entity Shadows | 64 blocks | entities, players included, cast shadows within this distance, 0 to 128 |
| Entity Shadow Updates | every update | redraws entity, block entity and Flywheel shadows every N shadow updates, 1 to 4. The player's own shadow is drawn every frame. Needs Shadow Reuse |

Terrain of sections that are not compiled yet casts no shadow until they are.

Two more keys exist only in the config file: `shadowCheapPlayers` (on) draws player shadows from the body, cape and elytra only, without armour, held items, Curios and other layers, and keeps a Figura avatar; `shadowSectionCache` (on) reuses the list of shadow terrain sections with Sodium.

## Frame limits

| Setting | Default | What it does |
| --- | --- | --- |
| Adaptive Frame Pacing | on | frames are not drawn faster than the Frame Pacing Target, or Max Framerate if lower, so the graphics card idles instead of drawing frames nobody sees |
| Frame Pacing Target | Monitor ×1.5 | 30 to 240 FPS in steps of 10, Monitor (the refresh rate of the monitor the window is on), or Monitor ×1.5 |
| Limit Menu FPS | on, 30 | caps the frame rate on the pause screen and while loading, 10 to 120 |
| Limit Background FPS | on, 10 | caps the frame rate while the window is not focused, 5 to 60; a minimized window does not draw the world |
| Frame Limits Without Shaders | on | applies the three limits above without a shader pack too |

## Experimental

| Setting | Default | What it does |
| --- | --- | --- |
| Spread Mob Ticks | off | ticks each mob on the client at its own moment between two game ticks instead of all at once. Covers every mob, not only ChaosLib mobs; the player and what the player rides are left alone. Mobs from mods that expect vanilla timing may twitch |
| Text Mesh Cache | on | 1.21.1 only. Keeps the glyph geometry of sign text, name tags and text displays instead of laying the text out every frame |
| Solid Far Leaves | off | 1.21.1 with Sodium only. Leaves beyond the set distance (8 to 256 blocks, default 32) are drawn as solid blocks |

`terrainAxisShortcuts` (on, config file only) skips square roots and divisions for the normals of axis-aligned terrain faces; the result is the same bit for bit.

See also: [Distant Horizons](Distant-Horizons.md), [Profiler](Profiler.md), [Configuration](Configuration.md), [Compatibility](Compatibility.md).
