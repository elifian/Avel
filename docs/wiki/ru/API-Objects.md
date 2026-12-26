# API: объекты

Изменение вида конкретных объектов в мире без написания GLSL: динамические источники света, декали, свечение, обводка и растворение одной сущности.

## Динамический свет

Точечный источник добавляет блочный свет вокруг себя без пересборки чанков: факел в руке, светящийся снаряд, вспышка заклинания.

```java
AvelLights lights = api.lights();

// fixed position
AvelLightHandle flash = lights.add(OWNER, AvelLight.ofLevel(hitPos, 0xFFAA55, 15));
// follows an entity, disappears when it leaves the level
AvelLightHandle wisp = lights.attach(OWNER, wispEntity, new AvelLight(new Vec3(0, 0.5, 0), 0x66CCFF, 8.0f, 0.8f));

flash.update(flash.light().at(newPos));
flash.remove();
lights.removeAll(OWNER);
```

- `AvelLight(position, color, radius, intensity)`: цвет `0xRRGGBB`, радиус в блоках, на котором свет угасает, яркость 0..1 от самого яркого блочного света (15). Для привязанных источников `position` - смещение от сущности;
- `AvelLight.ofLevel(pos, color, level)` светит так же ярко и так же далеко, как блок с излучением `level`;
- каждый кадр загружаются 64 ближайших источника (`MAX_VISIBLE_LIGHTS`), более далёкие пропускаются;
- ландшафт, сущности, предметы и частицы получают свет автоматически, а цвет виден там, где работает цветной блочный свет.

По умолчанию источник светит из точки во все стороны. `shaped` это меняет (версия API 1):

```java
// flashlight: full light 20° around the look direction, gone at 35°
AvelLight beam = new AvelLight(eyeOffset, 0xFFF2D0, 24.0f, 1.0f)
        .shaped(AvelLightShape.spot(new Vector3f(look.x, look.y, look.z), 20, 35));
// glowing panel 3x2 blocks, 0.1 thick: radius counts from the box surface, not from the center
AvelLight panel = AvelLight.ofLevel(panelCenter, 0x88CCFF, 10).shaped(AvelLightShape.box(1.5f, 1.0f, 0.05f));
```

- `spot(direction, inner, outer)`: направление в мировых координатах, углы - половинные углы в градусах, свет затухает между внутренним и внешним;
- `box(halfX, halfY, halfZ)`: половинные размеры в блоках, по осям. Он подходит для лавовых озёр, окон, световых панелей.

Динамический свет обычно проходит сквозь стены. `occluded(true)` заставляет блоки останавливать свет: там, где включён цветной свет ChaosLib, свет ограничивается блочным светом, который реально доходит до каждой точки, поэтому лампа под полом не освещает того, кто стоит на полу. Без этого объёма флаг не действует. Источники блоков на движущихся конструкциях считаются закрытыми.

Собственная инъекция мода тоже может читать источники: она добавляет `.declarations(AvelLights.GLSL_FUNCTIONS)` и в хуке `VERTEX_BEFORE` вызывает `avel_dynamicLight(avel_dynamicLightPlayerPosition(avel_position))`. Вызов возвращает смешанный цвет в `rgb` и самый сильный уровень 0..1 в `a`; во фрагментный хук он попадает через `varying`.

## Декали

Текстура, спроецированная на ландшафт внутри коробки: кровь, следы гари, отпечатки, трещины, масло. Декали идут через хук `SURFACE`, поэтому любой пак освещает их, затуманивает и затеняет так же, как ландшафт под ними.

```java
AvelDecal scorch = AvelDecal.builder(ResourceLocation.fromNamespaceAndPath("mymod", "block/scorch"))
        .at(hit.getLocation())
        .facing(hit.getDirection(), Direction.NORTH)
        .size(2.0f, 2.0f)
        .tint(0xCC202020)
        .emission(0.2f)
        .lasting(30_000)
        .fadingOut(2_000)
        .build();

AvelDecalHandle handle = api.decals().add(OWNER, scorch);
handle.remove(); // fades out
```

- текстура - спрайт атласа блоков, поэтому её добавляют как текстуру блока (`textures/block/` или источник атласа). Любая другая текстура работает через `AvelDecal.builder(AvelDecalTexture.image(...))` (версия API 1): `image(location)` берёт весь файл, `image(location, minU, minV, maxU, maxV)` одну его часть в 0..1 с началом в левом верхнем углу, например один кадр листа спрайтов. Все декали-изображения делят одну текстуру 2048x2048;
- `facing(face, up)` подходит для поверхностей вдоль осей, `oriented(normal, up)` для любых других;
- `depth` - толщина коробки вдоль нормали (по умолчанию 0.25), поверхности за её пределами не покрываются;
- первая декаль один раз пересобирает программы пака, дальше добавление и удаление обходятся без пересборки;
- одновременно живёт до 4096 декалей, рисуются 1024 ближайшие.

## Свечение, обводка, растворение одной сущности

Эффекты на отдельный объект, которые работают в любом паке: выделить цель, показать, что босс в ярости, растворить умирающего моба.

```java
AvelObjectEffects effects = api.objects();
AvelObjectTarget target = AvelObjectTarget.entity(boss);

effects.apply(AvelOverride.of(OWNER), target, AvelObjectEffect.outline(0xFF3030, 0.3f));
effects.apply(AvelOverride.of(OWNER).fading(Duration.ZERO, Duration.ofMillis(500)), target,
        AvelObjectEffect.glow(0xFFAA00, 0.6f));

// dissolve over 2 seconds: the fade-in animates progress from 0 to 1
effects.apply(AvelOverride.of(OWNER).fading(Duration.ofSeconds(2), Duration.ZERO), target,
        AvelObjectEffect.dissolve(1.0f, 0xFF6600, 0.1f));

effects.remove(OWNER, target, AvelObjectEffect.Kind.OUTLINE);
```

- `glow(rgb, strength)` сдвигает объект к цвету и делает его самосветящимся;
- `outline(rgb, width)` - кайма по силуэту, около 0.3 читается как обводка;
- `dissolve(progress, edgeRgb, edgeWidth)` растворяет объект по шумовому узору с горящей кромкой, тень тоже;
- block entity: `AvelObjectTarget.blockEntity(level, pos)`;
- один эффект каждого вида на объект, разные виды комбинируются; вес перехода масштабирует эффект, поэтому `fading` его анимирует;
- первый эффект ставит общую инъекцию и один раз пересобирает программы пака.

## Частицы и тени

Флаги частиц (излучающие, неосвещаемые, сортируемые, отбрасывающие тень) описаны в [API: поддержка модов](API-Mod-Support.md#частицы), а то, что отбрасывает тени, в [API: поддержка модов](API-Mod-Support.md#тени).

См. также: [API](API.md), [API: шейдеры](API-Shaders.md), [API: поддержка модов](API-Mod-Support.md)
