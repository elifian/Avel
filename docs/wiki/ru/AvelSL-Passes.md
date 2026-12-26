# AvelSL: проходы

Три вида проходов, их атрибуты и то, что каждый рисует или запускает.

## Виды и атрибуты

```text
pass name attribute... { stage blocks }
```

Имя - одно слово. `composite.bloom`, `gbuffers.terrain` и других имён слотов Iris здесь нет: проходы идут в кадре в том порядке, в каком написаны блоки `pass`. Имена уникальны во всём паке.

Вид прохода определяется его блоками:

| Блоки | Вид | Выполняется как |
|---|---|---|
| блок `vertex`, по желанию тесселяция, геометрия и `fragment` | сцены | вызовы отрисовки для перечисленных классов геометрии |
| только блок `fragment` | полноэкранный | один треугольник на всю цель (или её часть) |
| только `compute(x[, y[, z]]) { ... }` | вычислительный | запуск рабочими группами |

Атрибуты по видам:

| Атрибут | Сцена | Полноэкранный | Вычислительный |
|---|---|---|---|
| `when(cond)` | да | да | да |
| `mipmaps(target, ...)` | да | да | да |
| `draws(...)` | обязателен | нет | нет |
| `view(main \| shadow)` | да | нет | нет |
| `depth(...)` | да | нет | нет |
| `blend(...)` | да | да | нет |
| `scale(...)` | нет | да | да |
| `groups(...)` | нет | нет | обязателен, если нет `scale` |
| `once` | нет | нет | да |

Повторять атрибут нельзя, неизвестный атрибут тоже ошибка.

## Проходы сцены: draws и классы геометрии

`draws(class, ...)` перечисляет, что рисует проход. `draws(default)` забирает все классы своего вида, которые не рисует другой проход, кроме дальних, и других классов рядом с собой не принимает.

| Сегмент кадра | Классы |
|---|---|
| непрозрачный рельеф | `sky`, `celestial`, `far_terrain`, `terrain_solid`, `terrain_cutout_mipped`, `terrain_cutout` |
| непрозрачные объекты | `entities`, `block_entities`, `lines`, `basic`, `destroy_overlay`, `opaque_particles`, `early_particles` |
| рука | `hand_solid` |
| полупрозрачные | `translucent_entities`, `far_water`, `terrain_translucent`, `tripwire`, `lightning`, `particles`, `clouds`, `weather`, `world_border` |
| после полупрозрачных | `hand_translucent` |

Хост рисует сегменты в этом порядке, и проход сцены не может его поменять. Проход с классами нескольких сегментов делится на части, по одной на сегмент: первая выполняется там, где проход написан, каждая следующая там, где хост рисует её сегмент. Проход, написанный после того, от которого он зависит, не может выполняться между более ранними сегментами хоста; такой пак загрузчик не принимает и называет оба прохода.

`lines` - контур блока и другие линии с текстурой; `basic` - геометрия без текстуры: поводки, отладочные фигуры и всё, что Iris отправляет в `gbuffers_basic`. Как и любой класс, кроме дальних, `basic` уходит в `draws(default)`, если его не называет ни один проход.

`far_terrain` и `far_water` - непрозрачный и полупрозрачный слои геометрии, которую добавляют моды, например LOD Distant Horizons. Их рисует только проход, который их называет; без такого прохода эта геометрия рисуется тем проходом, который рисует `terrain_solid` или `terrain_translucent`.

Теневой вид рисует только классы, которые отбрасывают тень: `terrain_solid`, `terrain_cutout_mipped`, `terrain_cutout`, `entities`, `block_entities`, `terrain_translucent`, `tripwire`, `translucent_entities` и `lightning`. Теневой проход с `far_terrain` рисует и тени этой геометрии.

```avelsl fragment
pass water draws(terrain_translucent) depth(less_equal, readonly) blend(alpha, normalTex: off) {
    vertex {
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        position = projectionMatrix * modelViewMatrix * vertex.position;
    }
    fragment {
        vec4 water = texture(gtexture, uv) * vec4(0.4, 0.7, 1.0, 0.6);
        sceneTex = water;
        normalTex = vec4(0.0);
    }
}
```

- `view(main)` действует по умолчанию. `view(shadow)` рисует в карту теней.
- `depth(off)` выключает тест глубины. `depth(compare)` принимает `never`, `less`, `equal`, `less_equal`, `greater`, `not_equal`, `greater_equal` или `always` и по желанию `readonly` после него. Проход сцены по умолчанию использует тест глубины хоста; у остальных проходов его нет.
- `blend(off)`, `blend(alpha)`, `blend(add)`, `blend(src dst)` и `blend(srcColor dstColor srcAlpha dstAlpha)` задают смешивание, имена множителей OpenGL (`ONE`, `SRC_ALPHA`, `ONE_MINUS_SRC_ALPHA`, ...) пишутся без кавычек. Имя цели с двоеточием задаёт смешивание отдельно для неё: `blend(alpha, normalTex: off)`. Это должна быть цель, которую пишет проход, и назвать её можно один раз. Проход сцены без `blend` оставляет смешивание хоста для каждого класса геометрии; у полноэкранных проходов по умолчанию `off`.

## Полноэкранные проходы

```avelsl fragment
pass corner when(BLOOM) scale(0.5, 0.0, 0.0) blend(add) {
    fragment {
        hazeTex = vec4(texture(sceneTex, screen.uv).rgb * 0.25, 1.0);
    }
}
```

`scale(f)` рисует в квадратную часть цели, `scale(f, x, y)` задаёт положение её угла. Остальная часть цели не меняется. `mipmaps(sceneTex)` перестраивает цепочку мип-уровней цели прямо перед проходом, так что проход может читать `textureLod` того, что записал более ранний проход. Цель должна быть объявлена с `mipmaps`. Нижние мип-уровни цели читаются только после прохода с `mipmaps(target)` и до следующей записи в эту цель. Так устроен проход bloom в паке из раздела [Небольшой пак целиком](AvelSL.md#небольшой-пак-целиком).

## Вычислительные проходы

```avelsl fragment
image heat : R8 size(256, 256);

pass clearHeat groups(heat) {
    compute(8, 8) {
        imageStore(heat, ivec2(compute.id.xy), vec4(0.0));
    }
}

pass halfBlur scale(0.5, 0.5) {
    compute(8, 8) {
        vec2 uv = (vec2(compute.id.xy) + 0.5) / vec2(256.0);
        imageStore(heat, ivec2(compute.id.xy), vec4(texture(hazeTex, uv).r));
    }
}
```

`compute(x, y, z)` задаёт локальный размер. Число групп берётся из одного из вариантов:

- `groups(x[, y[, z]])`: число групп задано числами.
- `groups(image)` или `groups(target)`: групп столько, чтобы покрыть каждый тексель; у ресурса должен быть один размер.
- `groups(buffer[, byteOffset])`: косвенный запуск; смещение кратно 4.
- `scale(x, y)`: групп столько, чтобы покрыть размер рендера, умноженный на `x`, `y`, по одному вызову на тексель.

`groups` и `scale` вместе не допускаются.

`once` запускает проход в первом кадре после загрузки пака или смены настройки, а в остальных кадрах пропускает: таблица, заполненная из констант, вроде цветов источников света в паке с воксельным освещением, дальше ничего не стоит. Всё, что проход пишет, должно быть `keep` и иметь постоянный `size`: следующие кадры читают то, что сохранил первый, а ресурс, размер которого зависит от окна, пересоздаётся без повторного запуска прохода.

```avelsl fragment
image lightColors : RGBA16F size(32, 1) keep;

pass fillLightColors once groups(1) {
    compute(32) {
        imageStore(lightColors, ivec2(compute.id.x, 0), vec4(vec3(float(compute.id.x) / 31.0), 1.0));
    }
}
```

## Условия

`when(expression)` принимает выражение `bool` над настройками, измерениями и константами. При ложном условии проход и его отрисовка пропадают из кадра. Ограничения для live-настроек `bool` описаны в разделе [Настройки и live-настройки](AvelSL-Options.md#настройки-и-live-настройки).

См. также: [AvelSL](AvelSL.md), [AvelSL: стадии](AvelSL-Stages.md), [AvelSL: ресурсы](AvelSL-Resources.md), [AvelSL: настройки](AvelSL-Options.md)
