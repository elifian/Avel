# API: сцена

Всё, что пак читает о сцене (цвет неба, туман, солнце, луна, дождь, время), идёт через Avel, поэтому мод может менять это для любого пака, а ваниль не расходится с паком. Про переопределения и плавные переходы см. [API](API.md#владельцы-и-переопределения).

## Значения сцены

```java
AvelSceneControl scene = api.sceneControl();
AvelOverride night = AvelOverride.of(OWNER).fading(Duration.ofSeconds(3), Duration.ofSeconds(3));

scene.setVec3(night, AvelSceneValue.SKY_COLOR, new Vector3f(0.45f, 0.04f, 0.04f));
scene.setVec3(night, AvelSceneValue.FOG_COLOR, new Vector3f(0.30f, 0.03f, 0.03f));
scene.setFloat(night, AvelSceneValue.FOG_DENSITY, 3.0f);
scene.setInt(night, AvelSceneValue.MOON_PHASE, 0);
scene.setTexture(night, AvelSceneValue.MOON_TEXTURE, MY_MOON_PHASES);
```

Метод записи должен соответствовать типу значения (`value.type()`): float и vec3 плавно смешиваются при переходе, int и текстуры переключаются, пока вес переопределения выше нуля.

Часто используемые значения:

| Значение | Тип | Что делает |
| --- | --- | --- |
| `SKY_COLOR`, `FOG_COLOR`, `CLOUD_COLOR` | vec3 | цвета, в ванили и в паке |
| `FOG_DENSITY` | float | множитель плотности тумана пака |
| `FOG_START`, `FOG_END`, `FOG_SHAPE` | float/int | расстояние тумана в блоках, сфера или цилиндр |
| `CELESTIAL_ANGLE`, `WORLD_TIME` | float/int | время суток, которое видит пак (положение солнца, тени) |
| `SUN_DIRECTION`, `MOON_DIRECTION` | vec3 | нормированное направление на солнце или луну в системе камеры, только для пака |
| `SUN_COLOR`, `MOON_COLOR` | vec3 | оттенок спрайтов солнца и луны |
| `SUN_GLOW` | float | 0..1, насколько светит солнце пака (блики, лучи, дневное небо) |
| `SUN_TEXTURE`, `MOON_TEXTURE` | texture | заменяют спрайты (раскладка как в ванили) |
| `MOON_PHASE`, `STAR_BRIGHTNESS` | int/float | фаза луны 0..7, яркость звёзд |
| `CLOUD_HEIGHT` | float | высота слоя облаков в блоках |
| `RAIN_STRENGTH`, `THUNDER_STRENGTH` | float | сила погоды, только визуально |
| `WETNESS`, `PUDDLE_WETNESS` | float | мокрые поверхности и лужи, независимо от дождя |
| `CAVE_FOG` | float | 0 открытое небо, 1 под землёй |
| `NIGHT_VISION`, `BLINDNESS`, `AMBIENT_LIGHT` | float | значения этих эффектов, которые видит пак |
| `BLOCK_LIGHT_TINT` | float | сила цветного блочного света, 0 отключает его |
| `EXPOSURE` | float | 0..2, яркость итогового изображения |

Полный список и точный смысл каждого значения описаны в `AvelSceneValue`.

Для значения, которое каждый кадр следует за чем-то (здоровье босса, расстояние до портала), есть `setDynamic`. Avel вызывает поставщик раз в кадр; `null` значит «оставить то, что ниже»:

```java
scene.setDynamic(AvelOverride.of(OWNER), AvelSceneValue.FOG_DENSITY,
        (value, partialTick) -> boss == null ? null : 1.0f + boss.rage() * 4.0f);
```

`scene.clear(owner, value)` убирает одно значение, `api.clearOverrides(owner)` убирает всё. `currentFloat`, `currentVec3` и остальные методы `current*` возвращают действующее значение после всех переопределений.

## Только в некоторых местах

`within(scope)` ограничивает переопределение местом, где находится камера. Область плавно входит и выходит сама, поэтому вход в биом смешивается постепенно:

```java
AvelScope swamp = AvelScope.biomeTag(MyTags.TOXIC_BIOMES).blending(Duration.ofSeconds(4));
api.sceneControl().within(swamp)
        .setVec3(AvelOverride.of(OWNER), AvelSceneValue.FOG_COLOR, new Vector3f(0.3f, 0.42f, 0.12f));
```

Области: `dimension`, `biome`, `biomeTag`, `region(AABB)`, `cameraFluid(FogType)`, `cameraFluid(TagKey<Fluid>)`, объединяются через `and`. Собственная область реализует `AvelScope` и требует стабильного `equals`; его даёт record.

## Кто рисует небо, солнце, луну, звёзды, облака, погоду

У каждого `AvelSkyElement` есть режим:

- `PACK`: рисует пак (по умолчанию);
- `VANILLA`: рисует ваниль, поверх пака;
- `HIDDEN`: не рисует никто;
- `MOD`: рисует мод.

```java
AvelElementControl elements = api.elementControl();
elements.setMode(eclipse, AvelSkyElement.SUN, AvelElementMode.HIDDEN);
elements.setMode(eclipse, AvelSkyElement.CLOUDS, AvelElementMode.VANILLA);
elements.setRenderer(eclipse, AvelSkyElement.MOON, MyMoon::draw, false);
```

`setRenderer(..., packShaded)`:

- `false`: мод рисует со своим затенением, результат попадает в отдельный буфер неба и накладывается на небо пака. Альфа предумноженная: записанная альфа закрывает небо пака, цвет с альфой 0 добавляется к нему. При аддитивном смешивании альфа приёмника остаётся нетронутой (`colorMask(true, true, true, false)`), а ванильное смешивание затем восстанавливается;
- `true`: отрисовка идёт через программу пака для этого элемента, как если бы рисовала ваниль.

`Context` рендерера даёт `weight()` (плавный переход, его умножают на альфу), камеру, `modelView()` без сдвига, `projection()` и `sunPathRotation()`, чтобы объекты можно было пустить по тому же пути, что и солнце. Рабочие примеры: `api/example/sky/AvelExampleBloodMoon` (своя луна) и `AvelExampleEclipse` (своё солнце, закрывающее солнце пака).

Скрытые элементы Avel передаёт и паку (`avelFlags`), поэтому пак с процедурными облаками, например, может их пропустить. Флаг читают не все паки; для остальных есть compat-соответствия, см. [API: поддержка модов](API-Mod-Support.md).

## Карта освещения

Из карты освещения 16x16 (блочный свет по небесному) ваниль и каждый пак берут освещение. Мод может пересчитать её:

```java
api.lightmap().set(AvelOverride.of(OWNER).fading(Duration.ofSeconds(1), Duration.ofSeconds(1)),
        (blockLight, skyLight, vanillaColor, context) -> {
            int red = Math.min(255, ((vanillaColor >> 16) & 0xFF) + blockLight * 6);
            return red << 16 | (vanillaColor & 0x00FFFF);
        });
```

Avel вызывает генератор после того, как ваниль посчитала свой цвет; несколько генераторов смешиваются по весу. Работает с паком и без него.

## Модовые измерения

См. [API: поддержка модов](API-Mod-Support.md#своё-измерение): `api.renderDimensionAs(dimension, Level.OVERWORLD)`.

См. также: [API](API.md), [API: поддержка модов](API-Mod-Support.md), [API: события](API-Events.md)
