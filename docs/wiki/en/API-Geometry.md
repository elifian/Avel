# API: Geometry

Mod geometry in the pack pipeline, in three cases from simple to heavy:

1. a few things drawn with `MultiBufferSource` (beams, holograms, portals, debris): a phase renderer;
2. own meshes and VAOs for a lot of terrain (LODs, custom terrain): `api.geometry()`;
3. whole chunks moved with a matrix (ships, contraptions): chunk transforms, see [API: Mod Support](API-Mod-Support.md#moving-blocks-ships-contraptions).

Hands and extra cameras come at the end.

## Drawing inside a pack phase

Under a pack, a draw in `RenderLevelStageEvent` or similar lands on top of the finished frame: no shadows, no fog, not in the G-buffer, so the pack's lighting never touches it. A phase renderer draws at the right point in the frame through the chosen family's pack program, and the geometry is lit like vanilla geometry of that family.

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

- `poseStack()` already has the view rotation, so the draw translates by `worldPos - camera`; in the shadow pass it holds the shadow view, so the same code draws the shadow;
- whatever goes into `bufferSource()` is drawn by Avel after the callback with the family's pack program, so there is no need to call `endBatch`;
- `castingShadow()` also calls the renderer in the shadow pass with `isShadowPass() == true`;
- a shadow caster is assumed to draw anywhere, so Avel redraws the whole cached shadow map every frame. `boundedBy(boxes -> ...)` lists the world boxes it draws into (`boxes.addBox(box, margin)`, `boxes.markUnbounded()` as an escape) and only those are redrawn. The boxes must cover everything it draws, including where moving parts were last frame;
- phases: anything from `AvelPhase` that draws geometry (`TERRAIN_OPAQUE`, `ENTITIES`, `BLOCK_ENTITIES`, `PARTICLES`, `WEATHER` and others), not `DEFERRED`, `COMPOSITE` or `FINAL`;
- a renderer that throws is unregistered and reported.

### Translucent geometry and water

Translucent geometry has to be ordered against the pack's water, otherwise it either vanishes behind it or draws over it:

```java
api.registerPhaseRenderer(AvelPhaseRenderer.Registration.translucent(OWNER, AvelTranslucentLayer.AFTER_WATER,
                AvelProgramFamily.BLOCK_TRANSLUCENT, this::drawForceFields)
        .sortedBy(() -> distanceToNearestField())
        .readingTranslucentDepth());
```

- layers: `BEFORE_WATER`, `AFTER_WATER`, `LAST`;
- `sortedBy` orders the renderer against other mods in the same layer;
- `readingTranslucentDepth()` provides `context.translucentDepthTexture()`, a copy of the depth with water already in it, for soft edges, refraction and depth fades.

## Foreign geometry (LODs)

For mods that have their own meshes, VAOs and draw calls; Avel's Distant Horizons support uses the same API. The mod describes its vertex format once, Avel compiles pack programs for it, and the mod binds and draws.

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
        () -> lodDistanceInBlocks,         // how far the geometry can reach
        () -> generatedDistanceInBlocks,   // how far it is drawn already; packs end their border fog there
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

- besides `uniform1f` and `uniform3f` there are `uniform4f`, `uniform1i` and `uniformMatrix4` (API version 1), for example a per-chunk model matrix for geometry that moves;
- the first setter rebinds the pack program and its framebuffer; after that they stay bound until `close()`, so between `begin` and `close` only vertex arrays and buffers are bound, never another program or framebuffer;
- the pack programs are picked by file name: if the pack has `dh_terrain` and `dh_water`, Avel uses them. Otherwise it draws the source with the pack's terrain and water programs, drops it wherever vanilla geometry was drawn and applies vanilla side shading by `avel_normal`. When the format's `fragment` is not empty, the colour the pack wrote also goes through its `vec3 avel_foreignShade(vec3 color)` (Distant Horizons uses it for its block textures). A native pack's far-geometry passes do the same on OpenGL, on the output of the target declared `surface(color)`;
- `api.geometry().projection(near, far, dest)` and `modelView(dest)` give the current camera matrices with the mod's own clip planes, `shadowView(...)` the shadow matrices inside the shadow pass;
- each source has its own depth buffer (`depthTexture(id, opaqueOnly)`) that the pack's fullscreen passes see merged with the scene, so fog and lighting work across the geometry, see [Depth](#depth) below;
- the shadow caster runs in the shadow pass after opaque terrain and draws with `AvelGeometryLayer.SHADOW`; the pack can turn it off with the `enabledFlag` key in its `shaders.properties`.

The full working example is `compat/distanthorizons/AvelDhIntegration`.

### Depth

Every source has two depth buffers: the full one (opaque plus translucent) and an opaque copy.

- both are cleared once when the frame starts. Every `begin` of that frame draws on top, so a source that runs its opaque layer several times per frame (Distant Horizons does) keeps everything it drew;
- the opaque copy is refreshed each time an `OPAQUE` draw closes, so translucent layers are drawn after opaque ones;
- `clearDepth(id)` wipes both immediately, for a source that redraws from scratch mid-frame. It is called outside `begin` and `close`.

How fullscreen passes see the source is set per source with `setSceneDepthMode(id, mode)`:

| Mode | depthtex0/1, `far`, projection in fullscreen passes |
| --- | --- |
| `AUTO` (default) | `MERGED`, unless a fullscreen program of the pack reads the source's `projectionUniform` (then the pack composes the depth itself) |
| `MERGED` | the source's depth merged in, `far` and the projection widened to `reach` |
| `SEPARATE` | vanilla depth, `far` and projection; the pack reads the source's buffer through its own samplers |

`depthState(id)` reports this frame's state: whether anything was drawn, whether it is merged into scene depth, and the near and far planes of the last projection drawn with:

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

- `DEPTH_RANGE` is how much of the depth range the hands take (0.125 by default); a smaller value keeps held items in front of everything for packs that read hand depth;
- a custom item renderer is called once per hand pass: with a pack the opaque and translucent parts go in separate passes (`drawsOpaque()` and `drawsTranslucent()`), and the item is shaded by the pack's hand programs;
- hiding and item renderers also work without a pack.

## Extra cameras (portals, mirrors, security cameras)

```java
AvelView camera = api.views().create(OWNER, 512, 288,
        partialTick -> new AvelViewCamera(cameraPos, yRot, xRot, 0.0f, 70.0f));
camera.setInterval(2);                     // render every 2nd frame

// draw it like any texture
RenderType screen = RenderType.entityCutout(camera.texture());
```

- each update is a full level render, so views stay small and use `setInterval`; `setActive(false)` pauses one and keeps its last image;
- at most 4 views render per frame, the rest wait;
- hands, block outline and post effects are not drawn into views;
- the mod's own renderers can skip work in views with `api.views().isRenderingView()`;
- `camera.close()` when the view is no longer needed.

## Second world in a window of the frame

A view renders to a texture; a region renders another world straight into the pack's G-buffer, inside one screen rectangle of the current frame. The window is lit with its own camera, level, sky, fog and time, and shares the frame's composite, bloom, upscaler and TAA.

```java
api.regions().register(OWNER, partialTick -> {
    AvelRegionView view = new AvelRegionView(otherLevel, camera, modelView, projection, partialTick, x, y, w, h, null);
    if (!api.regions().beginRegion(view)) return;
    try {
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        levelRenderer.renderLevel(...);
    } finally {
        api.regions().endRegion();
    }
});
```

- the callback runs once per frame, after the main world's opaque geometry and before deferred lighting; `beginRegion` and `endRegion` are called only inside it; regions do not nest, but one callback can open several windows in turn;
- the rectangle is in window pixels, origin bottom left; `beginRegion` returns false when it covers no pixel, and the nested render is then skipped;
- the last argument of `AvelRegionView` is the shape: `null` for the whole rectangle, otherwise an `AvelRegionShape` limits the second world to part of the window and the rest keeps the main world. Without a shape the region replaces everything the main world drew inside the rectangle, so the rectangle must match what the window shows;
- `AvelRegionShape(screenToSurface, isOval, mask, flipsMask)` describes the shape on a flat surface with coordinates (u, v) in 0..1: `screenToSurface` maps the normalised device coordinates of the main view (-1..1, origin at the centre) to surface coordinates, dividing by the third component; `isOval` takes the ellipse inscribed in the unit square instead of the whole square; the optional `mask` texture has one texel per surface pixel with the top row at v = 1 and keeps the pixels where its red channel is at least one half; `flipsMask` reads the mask mirrored along u;
- `api.regions().setPassPolicy(OWNER, (pass, stage) -> ...)` chooses the pack passes skipped inside the window; the default skips reflection, ray, bloom, ssao, spark and heat passes;
- `api.regions().setOverlay(OWNER, () -> ...)` adds a draw that runs once per frame right after the final pass, with the main target bound and holding the frame's colours; `null` removes it;
- the window has no shadows and does not touch the main frame's shadow cache or TAA history; translucent geometry of the second world is lit like opaque geometry; prepare and shadow passes run once with the main world's values;
- `isSupported()` is false without a pack and on 26.3; `isRenderingRegion()` is true during the nested render;
- `unregister(OWNER)` when the region is no longer needed.

See also: [API](API.md), [API: Mod Support](API-Mod-Support.md), [API: Temporal](API-Temporal.md), [API: Passes](API-Passes.md)
