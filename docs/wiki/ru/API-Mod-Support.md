# API: поддержка модов

Памятка по совместимости мода с шейдерпаками. Паки пишут под ваниль: они знают ванильные id блоков, типы рендера и шейдеры, а всё, что добавляет мод, считают неизвестным и рисуют по умолчанию. Отсюда обычные проблемы: листва не качается, лампы не светятся, жидкость выглядит камнем, корабль или механизм оставляет шлейф при движении.

Каждый раздел ниже - проблема и её решение, обычно пара строк в клиентской инициализации мода.

```java
AvelApi api = AvelApi.get();
AvelMaterialRegistry materials = api.materials();
```

## Блоки ведут себя не так, как ванильные блоки, на которые похожи

Пак находит листву, траву, стекло и остальное по id из своего `block.properties`, а блоков мода там нет. Проще всего сказать Avel, на какой ванильный блок похож блок мода:

```java
materials.treatBlockLike(MyBlocks.CRYSTAL_LEAVES.get(), Blocks.OAK_LEAVES);
materials.treatBlockLike(MyBlocks.TALL_REED.get(), Blocks.SHORT_GRASS);
materials.treatItemLike(MyItems.LANTERN.get(), Items.LANTERN);
materials.treatEntityLike(MyEntities.WISP.get(), EntityType.ALLAY);
```

Это работает с любым паком: id берётся у ванильного блока из того пака, что загружен.

Если известны id конкретного пака, их можно закрепить напрямую:

```java
materials.assignBlockId(MyBlocks.GLOW_MOSS.get(), 10005);
materials.assignBlockStateId(MyBlocks.LAMP.get().defaultBlockState().setValue(LIT, true), 10005);
```

Приоритет: id состояния, затем id блока, затем `treat*Like`, затем `materials.json`, затем собственные записи пака. `forgetBlock` сбрасывает всё, что назначено из кода.

### Без кода: materials.json

Те же соответствия можно положить в ресурсы, в `assets/<namespace>/avel/materials.json`. Так удобно модам без жёсткой зависимости, а ресурспаки могут добавлять и править записи для любого мода:

```json
{
  "blocks": {
    "mymod:crystal_leaves": { "like": "minecraft:oak_leaves" },
    "mymod:glow_moss": { "id": 10005 },
    "mymod:rune_stone": { "emission": 1.0, "emission_threshold": 0.7 }
  },
  "items": { "mymod:lantern": { "like": "minecraft:lantern" } },
  "entities": { "mymod:wisp": { "like": "minecraft:allay" } },
  "fluids": { "mymod:acid": { "like": "minecraft:water" } }
}
```

Ключи: `like`, `id`, `emission`, `emission_threshold`; у жидкостей свечения нет. Незарегистрированные id пропускаются, поэтому в одном файле можно перечислять необязательные моды. Читаются все файлы всех пространств имён; верхний ресурспак побеждает нижний, а заданное из кода - все файлы. F3+T перечитывает их.

## Что-то должно светиться

```java
// the whole block glows
materials.setEmission(MyBlocks.MAGMA_BRICKS.get(), AvelEmission.uniform(0.8f));
// only bright texels of the texture glow (runes, eyes, veins)
materials.setEmission(MyBlocks.RUNE_STONE.get(), AvelEmission.brightTexels(1.0f, 0.7f));
materials.setEmission(MyItems.FIRE_SWORD.get(), AvelEmission.brightTexels(1.0f, 0.6f));
materials.setEmission(MyEntities.BLAZE_KNIGHT.get(), AvelEmission.brightTexels(1.0f, 0.8f));
// a separate glow layer your renderer draws over the model
materials.setEmission(MyRenderTypes.GLOW_LAYER, AvelEmission.uniform(1.0f));
```

Свечение попадает в канал свечения пака и в его bloom; пак без такого канала получает вместо этого более яркий цвет. Задание свечения блокам перестраивает ландшафт. Разных значений свечения у блоков не больше 15, остальные получают ближайшее.

## Своя жидкость

```java
materials.treatFluidLike(MyFluids.ACID.get(), Fluids.WATER);
materials.treatFluidLike(MyFluids.MOLTEN_IRON.get(), Fluids.LAVA);
```

Жидкость получает id воды или лавы и попадает в тот же слой чанка. Камера внутри неё считается подводной, так что подводный туман и искажение пака тоже работают.

## Свои типы рендера и шейдеры

Когда мод рисует собственными `ShaderInstance` (Create, Botania, Flywheel и подобные), Avel не знает, какой программой пака их заменить. Это ему подсказывает `AvelProgramProvider`:

```java
api.registerProgramProvider(new AvelProgramProvider() {
    @Override
    public String id() {
        return "mymod:programs";
    }

    @Override
    public AvelProgramFamily familyFor(ShaderInstance shader) {
        if (shader == MyShaders.hologram()) {
            return AvelProgramFamily.ENTITIES_TRANSLUCENT;
        }
        return shader == MyShaders.machine() ? AvelProgramFamily.BLOCK : null;
    }
});
```

`null` значит «не моё», и спрашивается следующий провайдер. Типы рендера без шейдера (инстансинг) идут через `familyFor(RenderType)`, частицы через `familyFor(ParticleRenderType)`.

Регистрация не перезагружает пак: его программы пересобираются в фоне, пока старые продолжают рисовать, а потом подменяются за один кадр. То же касается провайдеров инъекций и uniform и снятия с регистрации.

### Особая обработка геометрии мода в паках

Семейство - только запасной вариант. Чтобы пак мог нарисовать голограмму по-своему, шейдеру нужно задать имя программы:

```java
static final AvelModProgram HOLOGRAM =
        new AvelModProgram("gbuffers_mymod_hologram", AvelProgramFamily.ENTITIES_TRANSLUCENT);

@Override
public AvelModProgram programFor(ShaderInstance shader) {
    return shader == MyShaders.hologram() ? HOLOGRAM : null;
}

@Override
public List<AvelModProgram> programs() {
    return List.of(HOLOGRAM);
}
```

Пак с файлами `gbuffers_mymod_hologram.vsh` и `.fsh` рисует шейдер этой программой, остальные берут программу семейства. Тени всегда идут по семейству. Провайдер с `programs()` один раз перезагружает пак при регистрации: паку нужно поискать новые файлы. Поэтому провайдер регистрируется при запуске.

`api.activeProgram(family)` возвращает программу пака, которая реально рисует семейство.

## Частицы

```java
api.particles().setFlags(MyParticles.SPARK_RENDER_TYPE,
        AvelParticleFlags.NONE.emissive(AvelEmission.uniform(1.0f)).unlit());
api.particles().setFlags(MyParticles.SMOKE_RENDER_TYPE,
        AvelParticleFlags.NONE.translucentSorted().castingShadow());
```

- `emissive`: светится и даёт bloom;
- `unlit`: всегда полная яркость, свет не учитывается;
- `translucentSorted`: рисуется после освещения и сортируется, поэтому пересекающиеся полупрозрачные частицы смешиваются правильно;
- `castingShadow`: отбрасывает тень (столбы дыма, крупные обломки).

## Движущиеся блоки (корабли, механизмы)

Если мод двигает куски мира матрицей, пак об этом не знает: позиции в шейдерах сбиты, а векторы движения (TAA, размытие движения) нулевые - отсюда шлейфы (см. также [API: история кадров](API-Temporal.md)). Отрисовку нужно обернуть в область с матрицами текущего и прошлого кадра:

```java
AvelChunkTransform transform = AvelChunkTransform.moving(shipModel, shipModelLastFrame);
try (AvelChunkTransforms.Scope scope = api.chunkTransforms().push(transform)) {
    renderShip(poseStack, buffers);
    buffers.endBatch(); // batched buffers must be flushed inside the scope
}
```

Матрицы заданы в абсолютных координатах уровня (double) и переводят позицию, где блок хранится, в позицию, где его видно. Если мод уже сам сдвинул вершины, `alreadyMoved(...)` заставляет Avel добавить только историю движения.

Если секции рисует сам Minecraft, а мод лишь сдвигает их, нужно зарегистрировать `AvelChunkSectionTransformProvider`. Он возвращает преобразование для каждой `SectionPos` или `null` для секции, которая стоит на месте. Работает с ванилью, Sodium и Embeddium. В Sodium регион с подвижными секциями рисуется несколькими вызовами вместо одного, поэтому таких секций лучше держать немного. Пример: `floating_section`.

## Модели с собственным рендерером

Мод, который рисует в `RenderLevelStageEvent` или подобном, под паком обычно выглядит наклейкой поверх кадра: без теней, без тумана, вне G-buffer. Отрисовку нужно перенести внутрь фазы пака; см. [API: геометрия](API-Geometry.md#отрисовка-внутри-фазы-пака).

## Свой рендерер LOD или меши ландшафта

Для модов вроде Distant Horizons (свои меши, свои VAO) есть `api.geometry()`; см. [API: геометрия](API-Geometry.md#чужая-геометрия-lod). Сам Distant Horizons подключён через этот API.

## Своё измерение

Паки поставляют программы для обычного мира, Нижнего мира и Края. По умолчанию измерение берёт эффекты из своего `dimension_type` (небо как в обычном мире, Нижнем мире или Крае); если в паке нет такой папки, берётся папка обычного мира. Задать явно можно так:

```java
api.renderDimensionAs(MyDimensions.SKY_ISLANDS, Level.OVERWORLD);
api.renderDimensionAs(MyDimensions.VOID, Level.END);
```

Если пак называет это измерение в собственном `dimension.properties`, побеждает пак.

## Тени

Чтобы что-то перестало отбрасывать тень (щиты, голограммы, эффекты) или, наоборот, начало:

```java
api.shadows().setCastsShadow("mymod:shadows", MyEntities.GHOST.get(), false);
api.shadows().setCastsShadow("mymod:shadows", MyRenderTypes.SHIELD, false);
api.shadows().setEntityFilter("mymod:shadows",
        AvelShadowControl.EntityFilter.skippingWhen(Entity::isInvisible));
```

## Конкретный пак неправильно рисует содержимое мода, а код трогать не нужно

Мод может положить в ресурсы папку поддержки для одного пака: `assets/<namespace>/shaderpacks/<packKey>/` с `compat.json` (соответствия настроек пака, патчи `find` и `replace` исходников пака, раскладка G-buffer пака) и `lang/` с переводами настроек пака. Формат описан в `DESIGN.md`, раздел Pack compat mappings.

См. также: [API](API.md), [API: сцена](API-Scene.md), [API: геометрия](API-Geometry.md), [API: история кадров](API-Temporal.md)
