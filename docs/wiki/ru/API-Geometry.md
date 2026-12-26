# API: геометрия

Геометрия мода в конвейере пака, три случая от простого к тяжёлому:

1. несколько объектов, нарисованных через `MultiBufferSource` (лучи, голограммы, порталы, обломки): рендерер фазы;
2. собственные меши и VAO для большого объёма ландшафта (LOD, нестандартный ландшафт): `api.geometry()`;
3. целые чанки, двигаемые матрицей (корабли, механизмы): преобразования чанков, см. [API: поддержка модов](API-Mod-Support.md#движущиеся-блоки-корабли-механизмы).

Руки и дополнительные камеры описаны в конце.

## Отрисовка внутри фазы пака

Под паком отрисовка в `RenderLevelStageEvent` или подобном ложится поверх готового кадра: без теней, без тумана, вне G-buffer, так что освещение пака её не затрагивает. Рендерер фазы рисует в нужной точке кадра через программу пака выбранного семейства, и геометрия освещается как ванильная геометрия того же семейства.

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

- в `poseStack()` уже есть поворот вида, поэтому отрисовка сдвигается на `worldPos - camera`; в проходе теней он содержит вид теней, так что тот же код рисует тень;
- всё, что попало в `bufferSource()`, Avel дорисовывает после обратного вызова программой пака для семейства, поэтому `endBatch` вызывать не нужно;
- `castingShadow()` вызывает рендерер ещё и в проходе теней с `isShadowPass() == true`;
- источник тени считается рисующим где угодно, поэтому Avel каждый кадр перерисовывает всю кэшированную карту теней. `boundedBy(boxes -> ...)` перечисляет мировые коробки, в которые он рисует (`boxes.addBox(box, margin)`, `boxes.markUnbounded()` как запасной выход), и перерисовываются только они. Коробки должны покрывать всё нарисованное, включая места, где подвижные части были в прошлом кадре;
- фазы: любая из `AvelPhase`, которая рисует геометрию (`TERRAIN_OPAQUE`, `ENTITIES`, `BLOCK_ENTITIES`, `PARTICLES`, `WEATHER` и другие), но не `DEFERRED`, `COMPOSITE` и `FINAL`;
- рендерер, выбросивший исключение, снимается с регистрации и попадает в отчёт.

### Прозрачная геометрия и вода

Прозрачную геометрию нужно упорядочить относительно воды пака, иначе она либо исчезает за ней, либо рисуется поверх:

```java
api.registerPhaseRenderer(AvelPhaseRenderer.Registration.translucent(OWNER, AvelTranslucentLayer.AFTER_WATER,
                AvelProgramFamily.BLOCK_TRANSLUCENT, this::drawForceFields)
        .sortedBy(() -> distanceToNearestField())
        .readingTranslucentDepth());
```

- слои: `BEFORE_WATER`, `AFTER_WATER`, `LAST`;
- `sortedBy` упорядочивает рендерер относительно других модов в том же слое;
- `readingTranslucentDepth()` даёт `context.translucentDepthTexture()`, копию глубины с уже нарисованной водой, для мягких краёв, преломления и затухания по глубине.

## Чужая геометрия (LOD)

Для модов со своими мешами, VAO и вызовами отрисовки; поддержка Distant Horizons в Avel использует тот же API. Мод один раз описывает свой формат вершин, Avel компилирует для него программы пака, а мод привязывает и рисует.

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

Файл инициализации заполняет поля `avel_*`:

```glsl
avel_position = vec3(mylod_position.xyz) + mylod_offset;   // camera-relative
avel_color = mylod_color;
avel_uv2 = vec2(15.5 / 16.0, 15.5 / 16.0);                  // lightmap, normalised
avel_normal = MYLOD_NORMALS[mylod_position.w & 7u];
```

Отрисовка:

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

- кроме `uniform1f` и `uniform3f` есть `uniform4f`, `uniform1i` и `uniformMatrix4` (версия API 1), например модельная матрица на чанк для движущейся геометрии;
- первый вызов установки uniform перепривязывает программу пака и её framebuffer; дальше они остаются привязаны до `close()`, поэтому между `begin` и `close` привязывают только массивы вершин и буферы, но не другую программу и не другой framebuffer;
- программы пака выбираются по имени файла: если в паке есть `dh_terrain` и `dh_water`, Avel берёт их. Иначе он рисует источник программами ландшафта и воды пака, отбрасывает его везде, где была нарисована ванильная геометрия, и применяет ванильное боковое затенение по `avel_normal`. Если `fragment` формата не пуст, записанный паком цвет ещё проходит через его `vec3 avel_foreignShade(vec3 color)` (Distant Horizons использует это для текстур блоков). Проходы дальней геометрии нативного пака делают то же на OpenGL, над выходом цели, объявленной как `surface(color)`;
- `api.geometry().projection(near, far, dest)` и `modelView(dest)` дают текущие матрицы камеры с собственными плоскостями отсечения мода, `shadowView(...)` матрицы теней внутри прохода теней;
- у каждого источника свой буфер глубины (`depthTexture(id, opaqueOnly)`), который полноэкранные проходы пака видят объединённым со сценой, поэтому туман и освещение работают поверх геометрии, см. [Глубина](#глубина) ниже;
- источник тени выполняется в проходе теней после непрозрачного ландшафта и рисует с `AvelGeometryLayer.SHADOW`; пак может отключить его ключом `enabledFlag` в своём `shaders.properties`.

Полный рабочий пример: `compat/distanthorizons/AvelDhIntegration`.

### Глубина

У каждого источника два буфера глубины: полный (непрозрачное и прозрачное) и непрозрачная копия.

- оба очищаются один раз в начале кадра. Каждый `begin` этого кадра рисует поверх, поэтому источник, выполняющий свой непрозрачный слой несколько раз за кадр (Distant Horizons так и делает), сохраняет всё нарисованное;
- непрозрачная копия обновляется при каждом закрытии отрисовки `OPAQUE`, поэтому прозрачные слои рисуют после непрозрачных;
- `clearDepth(id)` сразу очищает оба, для источника, который перерисовывает всё с нуля посреди кадра. Его вызывают вне `begin` и `close`.

То, как полноэкранные проходы видят источник, задаётся для каждого источника через `setSceneDepthMode(id, mode)`:

| Режим | depthtex0/1, `far`, проекция в полноэкранных проходах |
| --- | --- |
| `AUTO` (по умолчанию) | `MERGED`, если только полноэкранная программа пака не читает `projectionUniform` источника (тогда пак сам компонует глубину) |
| `MERGED` | глубина источника объединена со сценой, `far` и проекция расширены до `reach` |
| `SEPARATE` | ванильные глубина, `far` и проекция; пак читает буфер источника через собственные сэмплеры |

`depthState(id)` сообщает состояние этого кадра: рисовалось ли что-нибудь, объединено ли оно с глубиной сцены, и ближнюю и дальнюю плоскости последней проекции, с которой рисовали:

```java
AvelGeometryDepthState depth = api.geometry().depthState("mylod");
if (depth != null && depth.isDrawn() && !depth.isMergedIntoScene()) {
    // the pack composes mylod itself from its own depth sampler
}
```

## Руки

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

- `DEPTH_RANGE` - доля диапазона глубины, которую занимают руки (по умолчанию 0.125); меньшее значение держит предметы в руках впереди всего для паков, читающих глубину рук;
- собственный рендерер предмета вызывается раз за проход рук: при паке непрозрачная и прозрачная части идут отдельными проходами (`drawsOpaque()` и `drawsTranslucent()`), а предмет затеняется программами рук пака;
- скрытие и рендереры предметов работают и без пака.

## Дополнительные камеры (порталы, зеркала, камеры наблюдения)

```java
AvelView camera = api.views().create(OWNER, 512, 288,
        partialTick -> new AvelViewCamera(cameraPos, yRot, xRot, 0.0f, 70.0f));
camera.setInterval(2);                     // render every 2nd frame

// draw it like any texture
RenderType screen = RenderType.entityCutout(camera.texture());
```

- каждое обновление - полная отрисовка уровня, поэтому виды делают небольшими и используют `setInterval`; `setActive(false)` ставит вид на паузу и сохраняет его последнее изображение;
- за кадр рисуется не больше 4 видов, остальные ждут;
- руки, обводка блока и постэффекты в виды не рисуются;
- собственные рендереры мода могут пропускать работу в видах через `api.views().isRenderingView()`;
- `camera.close()`, когда вид больше не нужен.

## Второй мир в окне кадра

Вид рисует в текстуру; регион рисует другой мир прямо в G-buffer пака, внутри одного экранного прямоугольника текущего кадра. Окно освещается собственными камерой, уровнем, небом, туманом и временем и делит с кадром composite, bloom, апскейлер и TAA.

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

- обратный вызов выполняется раз за кадр, после непрозрачной геометрии основного мира и до отложенного освещения; `beginRegion` и `endRegion` вызываются только внутри него; регионы не вкладываются, но один вызов может по очереди открыть несколько окон;
- прямоугольник задан в пикселях окна, начало внизу слева; `beginRegion` возвращает false, когда он не покрывает ни одного пикселя, и вложенную отрисовку тогда пропускают;
- последний аргумент `AvelRegionView` - форма: `null` означает весь прямоугольник, иначе `AvelRegionShape` ограничивает второй мир частью окна, а в остальном остаётся основной мир. Без формы регион заменяет всё, что основной мир нарисовал внутри прямоугольника, поэтому прямоугольник должен совпадать с тем, что показывает окно;
- `AvelRegionShape(screenToSurface, isOval, mask, flipsMask)` описывает форму на плоской поверхности с координатами (u, v) в 0..1: `screenToSurface` переводит нормированные координаты устройства основного вида (-1..1, начало в центре) в координаты поверхности с делением на третью компоненту; `isOval` берёт эллипс, вписанный в единичный квадрат, вместо всего квадрата; необязательная текстура `mask` содержит один тексель на пиксель поверхности, верхняя строка при v = 1, и оставляет пиксели, где её красный канал не меньше половины; `flipsMask` читает маску зеркально по u;
- `api.regions().setPassPolicy(OWNER, (pass, stage) -> ...)` выбирает проходы пака, пропускаемые внутри окна; по умолчанию пропускаются проходы отражений, лучей, bloom, ssao, spark и heat;
- `api.regions().setOverlay(OWNER, () -> ...)` добавляет отрисовку, которая выполняется раз за кадр сразу после финального прохода, с привязанной основной целью, где лежат цвета кадра; `null` её убирает;
- у окна нет теней, оно не трогает кэш теней основного кадра и историю TAA; прозрачная геометрия второго мира освещается как непрозрачная; проходы prepare и теней выполняются один раз со значениями основного мира;
- `isSupported()` равно false без пака и на 26.3; `isRenderingRegion()` равно true во время вложенной отрисовки;
- `unregister(OWNER)`, когда регион больше не нужен.

См. также: [API](API.md), [API: поддержка модов](API-Mod-Support.md), [API: история кадров](API-Temporal.md), [API: проходы](API-Passes.md)
