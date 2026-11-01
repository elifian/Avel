# Ghosting and temporal history

With a pack, Avel renders below the window size (`renderScale` under 100%) and rebuilds the full frame from several
jittered frames; at 100% it runs TAA over the same history. Each output pixel is the history of the pixel moved by its
motion vector, kept inside the colour range of the neighbours, plus a little of the new frame. Anything that changes
without the vector knowing leaves a trail: your own moving geometry, shadows, screen overlays, a window onto another
world.

## What Avel does itself

- Terrain and Minecraft entities carry exact vectors from the camera and from the entity's movement; vertex sway is
  subtracted.
- Entity-phase geometry, translucent surfaces and hands are treated as moving: the history is clamped hard and lasts a
  few frames only.
- The history is dropped at teleports (more than 16 blocks in a frame) and on resize.
- The history is at most one jitter cycle long (14 frames at 77%), and its allowed colour range does not widen with the
  frame rate.

## Your own moving geometry

Give it motion instead of rejecting it: a rejected pixel loses the sub-pixel detail the accumulation builds.

- Moved sections, ships and contraptions in terrain or `chaoslib` engine programs:
  `api.chunkTransforms().push(AvelChunkTransform.moving(model, previousModel))`, see
  [support.md](support.md#moving-blocks-ships-contraptions).
- Retained models of the ChaosLib engine export their previous skinned position (`avel_previousPosition`), so they
  have exact vectors without any call.

## Rejecting history

When there is no vector to give (a screen overlay, a procedural effect, a region whose content jumps), reject the area:

```java
AvelTemporal temporal = api.temporal();

temporal.rejectHistory(portalX, portalY, portalWidth, portalHeight);
temporal.rejectHistory(ship.getBoundingBox());
```

- The rectangle is in framebuffer pixels with the origin at the bottom left, the same as `AvelRegionView`.
- A box is in absolute level coordinates; Avel projects it, and also where it was last frame, so the pixels the object
  leaves are rejected too.
- A zone lasts this frame and the next. Call it every frame while the content changes, and stop when it stands still.
- Rejected pixels show the current frame alone and converge again within a few frames. Keep the zones tight: the cost
  is aliasing and shimmer inside them. At most 16 zones count per frame, the extra ones merge into one.

## Resetting history

```java
api.temporal().resetHistory();
```

The next frame is shown without any history. Use it for camera cuts and when you swap the whole picture, such as
entering a mirror or a screen. Do not call it every frame, that turns the upscaler into plain spatial scaling.

## From ChaosLib or FallenLib code

Keep the call in the separate Avel compat class described in the [README](README.md#setup). An effect that draws a
screen rectangle or a world volume, such as a portal, a force field or a hologram, rejects its bounds every frame it is
visible:

```java
AvelApi.get().temporal().rejectHistory(effectBounds);
```
