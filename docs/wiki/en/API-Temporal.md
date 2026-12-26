# API: Temporal

Trails behind moving things come from the temporal history. With a pack, Avel renders below the window size (`renderScale` under 100%) and rebuilds the full frame from several jittered frames; at 100% it runs TAA over the same history. Each output pixel is the history of the pixel moved by its motion vector, clamped to the colour range of its neighbours, plus a little of the new frame. Anything that changes without the vector knowing about it leaves a trail: geometry a mod moves, shadows, screen overlays, a window onto another world.

## What Avel does itself

- Terrain and Minecraft entities carry exact vectors from the camera and from the entity's movement, in GLSL and AvelSL packs alike. Vertex code that moves a surface with `frameTimeCounter` (waving leaves, grass) runs again at the previous frame's time within 64 blocks, so the sway carries its own vector. Sway driven by `worldTime` or `frameCounter` is not tracked.
- The first-person hand carries exact vectors from its pose (view bobbing, swing, equip, look sway); a resting hand is still. Only animations inside the held model, such as a drawn bow, and hands drawn by a mod's own first-person renderer are not covered.
- Entity-phase geometry and translucent surfaces are treated as moving: the history is clamped hard and lasts a few frames only.
- The history is dropped at teleports (more than 16 blocks in a frame) and on resize.
- The history is at most one jitter cycle long: 8 to 24 frames depending on render scale, 14 at 77%, and its allowed colour range does not widen with the frame rate.

## Moving mod geometry

Giving the geometry motion vectors is better than rejecting its history: a rejected pixel loses the sub-pixel detail the accumulation builds.

- Moved sections, ships and contraptions in terrain or `chaoslib` engine programs: `api.chunkTransforms().push(AvelChunkTransform.moving(model, previousModel))`, see [API: Mod Support](API-Mod-Support.md#moving-blocks-ships-contraptions).
- Retained models of the ChaosLib engine export their previous skinned position (`avel_previousPosition`), so they have exact vectors without any call.

## Rejecting history

When there is no vector to give (a screen overlay, a procedural effect, a region whose content jumps), reject the area:

```java
AvelTemporal temporal = api.temporal();

temporal.rejectHistory(portalX, portalY, portalWidth, portalHeight);
temporal.rejectHistory(ship.getBoundingBox());
```

- The rectangle is in framebuffer pixels with the origin at the bottom left, the same as `AvelRegionView`.
- A box is in absolute level coordinates; Avel projects it, and also where it was last frame, so the pixels the object leaves are rejected too.
- A zone lasts this frame and the next. The call is repeated every frame while the content changes and stops when it stands still.
- Rejected pixels show the current frame alone and converge again within a few frames. Zones should stay tight: the cost is aliasing and shimmer inside them. At most 16 zones count per frame, the extra ones merge into one.

## Resetting history

```java
api.temporal().resetHistory();
```

The next frame is drawn without any history. Use it for camera cuts and when the whole picture is replaced, such as entering a mirror or a screen. Called every frame, it reduces the upscaler to plain spatial scaling.

## From ChaosLib or FallenLib code

Keep the call in the separate Avel compat class described in [API](API.md#setup). An effect that draws a screen rectangle or a world volume (a portal, a force field, a hologram) should reject its bounds every frame it is visible:

```java
AvelApi.get().temporal().rejectHistory(effectBounds);
```

See also: [API](API.md), [API: Mod Support](API-Mod-Support.md), [API: Geometry](API-Geometry.md)
