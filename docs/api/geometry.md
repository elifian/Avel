# Your own geometry

Three cases, from simple to heavy:

1. you draw a few things with `MultiBufferSource` (beams, holograms, portals, debris) → phase renderer;
2. you have your own meshes and VAOs for a lot of terrain (LODs, custom terrain) → `api.geometry()`;
3. you move whole chunks with a matrix (ships, contraptions) → chunk transforms, see
   [support.md](support.md#moving-blocks-ships-contraptions).

Hands and extra cameras are at the end.

## Drawing inside a pack phase

If you draw in `RenderLevelStageEvent` or similar, with a pack it lands on top of the finished frame: no shadows,
no fog, not in the G-buffer, so the pack's lighting doesn't touch it. A phase renderer draws at the right point in the
frame through the pack program of the family you pick, so your geometry is lit like vanilla geometry of that family.

```java
AvelPhaseRenderer.Registration beams = api.registerPhaseRenderer(
        AvelPhaseRenderer.Registration.inPhase(OWNER, AvelPhase.BLOCK_ENTITIES, AvelProgramFamily.BLOCK,
                context -> {
                    PoseStack pose = context.poseStack();
                    Vec3 camera = context.camera().getPosition();
                    for (Beam beam : visibleBeams()) {
                        pose.pushPose();
                        pose.translate(beam.x() - camera.x, beam.y() - camera.y, beam.z() - camera.z);
                        beam.render(pose, context.bufferSource(), context.partialTick());
                        pose.popPose();
                    }
                })
                .castingShadow());

// later
api.unregisterPhaseRenderer(beams);
```

- `poseStack()` already has the view rotation, translate by `worldPos - camera`; in the shadow pass it holds the
  shadow view, so the same code draws the shadow;
- whatever you put into `bufferSource()` is flushed by Avel after your callback through the family's pack
  program, don't call `endBatch` yourself;
- `castingShadow()` also calls you in the shadow pass with `isShadowPass() == true`;
- a shadow caster is assumed to draw anywhere, so Avel redraws the whole cached shadow map every frame; `boundedBy(boxes -> ...)`
  lists the world boxes it draws into (`boxes.addBox(box, margin)`, `boxes.markUnbounded()` as an escape) and only those
  are redrawn, so the boxes must cover everything it draws, including where moving parts were last frame;
- phases: anything from `AvelPhase` that draws geometry (`TERRAIN_OPAQUE`, `ENTITIES`, `BLOCK_ENTITIES`, `PARTICLES`,
  `WEATHER` ...), not `DEFERRED`/`COMPOSITE`/`FINAL`;
- a renderer that throws gets unregistered and reported.

### Translucent stuff and water

Translucent geometry has to be ordered against the pack's water, otherwise it either vanishes behind it or draws over
it:

```java
api.registerPhaseRenderer(AvelPhaseRenderer.Registration.translucent(OWNER, AvelTranslucentLayer.AFTER_WATER,
                AvelProgramFamily.BLOCK_TRANSLUCENT, this::drawForceFields)
        .sortedBy(() -> distanceToNearestField())
        .readingTranslucentDepth());
```

- layers: `BEFORE_WATER`, `AFTER_WATER`, `LAST`;
- `sortedBy` orders your renderer against other mods in the same layer;
- `readingTranslucentDepth()` gives you `context.translucentDepthTexture()`, a copy of the depth with water already
  in it, for soft edges, refraction and depth fades.

## Foreign geometry (LODs)

For mods that have their own meshes, VAOs and draw calls; Avel's Distant Horizons support uses the same API. You
describe your vertex format once, Avel compiles pack programs for it, and you bind and draw.

```java
AvelVertexFormat format = new AvelVertexFormat("mylod",
        List.of("uvec4 mylod_position", "vec4 mylod_color"),          // attributes, locations in list order
        readText("shaders/mylod_declarations.glsl"),                  // uniforms, helpers (your own file reader)
        readText("shaders/mylod_init.glsl"),                          // fills avel_position, avel_color...
        "",                                                          // fragment code for packs without your programs
        true);                                                       // untextured: use the detail texture

api.geometry().register(new AvelGeometrySource("mylod", format,
        "dh_terrain", "dh_water",          // pack programs to compile it with
        "dhProjection",                    // projection uniform those programs use
        () -> lodDistanceInBlocks,
        new AvelGeometryShadow("dh_shadow", "dhShadow.enabled", this::drawShadow, () -> lodDistanceInBlocks),
        Map.of("MYLOD", "")));             // defines for every pack program
```

The init file fills the `avel_*` fields:

```glsl
avel_position = vec3(mylod_position.xyz) + mylod_offset;   // camera-relative
avel_color = mylod_color;
avel_uv2 = vec2(15.5 / 16.0, 15.5 / 16.0);                  // lightmap, normalised
avel_normal = MYLOD_NORMALS[mylod_position.w & 7u];
```

Drawing:

```java
AvelGeometryDraw draw = api.geometry().begin("mylod", AvelGeometryLayer.OPAQUE);
if (draw != null) {                          // null = no pack, not a world frame, or the pack lacks the program
    try (draw) {
        draw.setMatrices(modelView, projection);
        int offset = draw.uniform("mylod_offset");
        for (LodChunk chunk : visible) {
            draw.uniform3f(offset, chunk.x, chunk.y, chunk.z);
            chunk.bindVaoAndDraw();
        }
    }
}
```

- besides `uniform1f`/`uniform3f` there are `uniform4f`, `uniform1i` and `uniformMatrix4` (API version 1), e.g. a
  per-chunk model matrix for geometry that moves;
- the first setter rebinds the pack program and its framebuffer; after that they stay bound until `close()`, so
  between `begin` and `close` bind only vertex arrays and buffers, never another program or framebuffer;
- the pack programs are picked by file name: if the pack has `dh_terrain`/`dh_water`, they're used. Otherwise Avel
  draws the source with the pack's terrain and water programs, drops it wherever vanilla geometry was drawn, applies
  vanilla side shading by `avel_normal`, and, when the format's `fragment` is not empty, passes the color the pack
  wrote through its `vec3 avel_foreignShade(vec3 color)` (Distant Horizons uses it for its block textures);
- `api.geometry().projection(near, far, dest)` and `modelView(dest)` give you the current camera matrices with your
  own clip planes, `shadowView(...)` the shadow matrices inside the shadow pass;
- each source has its own depth buffer (`depthTexture(id, opaqueOnly)`) that the pack's fullscreen passes see merged
  with the scene, so fog and lighting work across your geometry, see [Depth](#depth) below;
- the shadow caster runs in the shadow pass after opaque terrain and draws with `AvelGeometryLayer.SHADOW`; the pack
  can turn it off with the `enabledFlag` key in its `shaders.properties`.

The full working example is `compat/distanthorizons/AvelDhIntegration`.

### Depth

Every source has two depth buffers: the full one (opaque plus translucent) and an opaque copy.

- both are cleared once when the frame starts. Every `begin` of that frame draws on top, so a source that runs its
  opaque layer several times per frame (Distant Horizons does) keeps everything it drew;
- the opaque copy is refreshed each time an `OPAQUE` draw closes, so draw translucent layers after opaque ones;
- `clearDepth(id)` wipes both immediately, for a source that redraws from scratch mid-frame. Call it outside
  `begin`/`close`.

How fullscreen passes see the source is set per source with `setSceneDepthMode(id, mode)`:

| Mode | depthtex0/1, `far`, projection in fullscreen passes |
|---|---|
| `AUTO` (default) | `MERGED`, unless a fullscreen program of the pack reads your `projectionUniform` (then the pack composes your depth itself) |
| `MERGED` | your depth merged in, `far` and the projection widened to `reach` |
| `SEPARATE` | vanilla depth, `far` and projection; the pack reads your buffer through your own samplers |

`depthState(id)` reports this frame's state: whether anything was drawn, whether it's merged into scene
depth, and the near/far planes of the last projection drawn with:

```java
AvelGeometryDepthState depth = api.geometry().depthState("mylod");
if (depth != null && depth.isDrawn() && !depth.isMergedIntoScene()) {
    // the pack composes mylod itself from its own depth sampler
}
```

## Hands

```java
AvelHandControl hands = api.hands();
hands.set(AvelOverride.of(OWNER), AvelHandValue.FOV, 50.0f);       // hand projection fov
hands.set(AvelOverride.of(OWNER), AvelHandValue.SCALE, 0.8f);
hands.setHidden(OWNER, InteractionHand.OFF_HAND, true);
hands.setItemRenderer(OWNER, MyItems.SCOPE.get(), context -> {
    if (!context.drawsOpaque()) {
        return true;
    }
    drawScope(context);
    return true;                                                       // false lets vanilla draw it
});
```

- `DEPTH_RANGE` is how much of the depth range the hands take (0.125 by default), smaller keeps held items in front
  of everything for packs that read hand depth;
- a custom item renderer is called once per hand pass: with a pack the opaque and translucent parts go in separate
  passes (`drawsOpaque()`/`drawsTranslucent()`), and it's shaded by the pack's hand programs;
- hiding and item renderers also work without a pack.

## Extra cameras (portals, mirrors, security cameras)

```java
AvelView camera = api.views().create(OWNER, 512, 288,
        partialTick -> new AvelViewCamera(cameraPos, yRot, xRot, 0.0f, 70.0f));
camera.setInterval(2);                     // render every 2nd frame

// draw it like any texture
RenderType screen = RenderType.entityCutout(camera.texture());
```

- each update is a full level render, so keep views small and use `setInterval`, `setActive(false)` pauses one and
  keeps its last image;
- at most 4 views render per frame, the rest wait;
- hands, block outline and post effects aren't drawn into views;
- your own renderers can skip work in views with `api.views().isRenderingView()`;
- `camera.close()` when you're done.

## Second world in a window of the frame

A view renders to a texture; a region renders another world straight into the pack's G-buffer, inside one screen
rectangle of the running frame. The window is lit with its own camera, level, sky, fog and time, and shares the
frame's composite, bloom, upscaler and TAA.

```java
api.regions().register(OWNER, partialTick -> {
    AvelRegionView view = new AvelRegionView(otherLevel, camera, modelView, projection, partialTick, x, y, w, h);
    if (!api.regions().beginRegion(view)) return;
    try {
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        levelRenderer.renderLevel(...);
    } finally {
        api.regions().endRegion();
    }
});
```

- the callback runs once per frame, after the main world's opaque geometry and before deferred lighting; call
  `beginRegion`/`endRegion` only inside it; regions don't nest, but one callback can open several windows in turn;
- the rectangle is in window pixels, origin bottom left; `beginRegion` returns false when it covers no pixel, then
  skip the nested render;
- the region replaces everything the main world drew inside the rectangle, so the rectangle must match what the
  window shows; there is no stencil;
- `api.regions().setPassPolicy(OWNER, (pass, stage) -> ...)` chooses the pack passes skipped inside the window;
  the default skips reflection, ray, bloom, ssao, spark and heat passes;
- the window has no shadows and doesn't touch the main frame's shadow cache or TAA history;
- `isSupported()` is false without a pack and on 26.3; `isRenderingRegion()` is true during the nested render;
- `unregister(OWNER)` when you're done.
