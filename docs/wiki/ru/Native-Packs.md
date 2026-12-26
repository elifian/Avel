# Нативные паки

Нативный пак - это шейдерпак, написанный на [AvelSL](AvelSL.md): папка (или zip) из модулей `.avsl` и двухстрочный `avel.json5`, который помечает пак как нативный и называет корневой модуль. Пак с меткой Avel грузит как нативный, без метки - по-классически, из `shaders.properties` и имён файлов. AvelSL - единственный нативный формат: `format` должен быть `2`, с любым другим значением экран паков покажет ошибку пака.

```json5
{
    format: 2,
    source: "pack.avsl",
}
```

Метка лежит в `shaders/` или, если папки `shaders/` в паке нет, прямо в корне. Тогда корень заменяет `shaders/`, и пути на этих страницах, которые начинаются с `shaders/`, отсчитываются от корня. Оба примера устроены так.

В классическом паке одна вещь описана в пяти местах: строки `const`, спрятанные в комментариях, комментарии `RENDERTARGETS`, `composite3.fsh`, `program.composite3.enabled`, строки `#define` с допустимыми значениями в комментарии. В паке на AvelSL каждая вещь объявлена один раз и с типом: настройка со своими значениями, цель с форматом, проход с тем, что он рисует и куда пишет. Проверка читает весь пак до того, как он попадёт в игру, и сообщает о каждой ошибке с файлом и строкой.

В репозитории лежат два рабочих примера:

- `examples/AvelReference` - самый маленький полезный пак, с него стоит начинать.
- `examples/Avel` - полный пак: тени, вода, отражения, туман, лучи солнца, свечение, лава, профили и меню. Это и есть [Встроенный пак](Built-in-Pack.md) `Avel <версия>`, названный по версии мода.

## Перезагрузка во время работы

Пак можно править, не перезапуская игру. Avel следит за выбранным паком (папкой или zip) и за его файлом настроек `<pack>.txt` и перезагружает пак через мгновение после сохранения, не выгружая мир. То же делает клавиша `R` («Перезагрузить шейдерпак»). `watchPack: false` в `config/avel/client.json5` выключает слежение. `dumpShaders: true` в том же файле пишет каждый шейдер в скомпилированном виде в `shaderpacks/avsl_dump/<pack>/`, это удобно, когда номер строки в ошибке не сходится.

## Первый пак

`avel.json5` сверху плюс этот `pack.avsl` - уже рабочий пак. Он рисует мир с ванильной картой освещения и делает его серым по запросу:

```avelsl
option bool GREY = false;

target sceneTex : RGBA16F;

pass world draws(default) {
    vertex {
        position = projectionMatrix * modelViewMatrix * vertex.position;
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        out vec2 lightUv = vertex.uv2;
        out vec4 tint = vertex.color;
    }
    fragment {
        vec4 albedo = texture(gtexture, uv) * tint;
        if (albedo.a < 0.1) discard;
        sceneTex = vec4(albedo.rgb * texture(lightmap, lightUv).rgb, albedo.a);
    }
}

pass final {
    fragment {
        vec3 color = texture(sceneTex, screen.uv).rgb;
        screen.color = vec4(GREY ? vec3(avel.luminance(color)) : color, 1.0);
    }
}
```

`draws(default)` берёт все виды геометрии, которые не заняли другие проходы, кроме дальних классов источников геометрии от модов (`far_terrain`, `far_water`): они рисуются как рельеф, пока их не перечислит какой-нибудь проход. Проход только с блоком `fragment` - полноэкранный; проходы выполняются в порядке объявления. Результат кадра - тот проход, который пишет `screen.color`. `GREY` попадает в программу как константа, поэтому переключение пересобирает только `final`.

## Эталонный пак

`examples/AvelReference` - тот же пак, дополненный тем, с чего обычно начинается настоящий пак:

```text
avel.json5          marker
pack.avsl           target and passes
options.avsl        VIGNETTE, SATURATION and the main screen
lang/en_us.avsl     menu texts, one text block per language
lang/ru_ru.avsl
```

- `options.avsl` объявляет `option bool VIGNETTE = true;` и `option float SATURATION = 1.00 range(0.00, 2.00, 0.05) slider;`, а `screen main { VIGNETTE, SATURATION }` раскладывает меню. Без экранов меню просто перечисляет все настройки.
- `lang/*.avsl` дают настройкам имена для игроков: `text en_us { option.VIGNETTE = "Vignette"; ... }`. Каждый файл импортирует `/options.avsl`, чтобы проверка убедилась, что каждый ключ называет существующую настройку.
- `pass sky draws(sky)` рисует плоскость неба и, как ваниль, затуманивает её к горизонту, когда `renderStage == MC_RENDER_STAGE_SKY`.
- `pass lines draws(lines)` рисует контуры блоков и другие линии цветом вершин.
- `pass basic draws(basic)` рисует поводки и отладочные фигуры, то есть геометрию без текстуры, цветом вершин.
- `pass textured draws(default)` рисует всё остальное с ванильной картой освещения.
- `pass grade` читает и пишет `sceneTex`: насыщенность, затем виньетка под `if (VIGNETTE)`. Проход может читать ту же цель, в которую пишет, граф это учитывает.
- `pass final` копирует `sceneTex` на экран.

## Полный пак

`examples/Avel` показывает, как большой пак остаётся читаемым:

```text
avel.json5
pack.avsl            world and shadow settings, the scene passes, imports in the order passes run
options.avsl         every option, grouped by screen, with the roles the host reads
resources.avsl       targets, the cloud map image, textures and the CPU uniforms biome fades use
screens.avsl         profiles POTATO to ULTRA and every screen
menu.avsl            menu colours, then the layers in draw order
lang/en_us.avsl      menu texts
lang/ru_ru.avsl
lib/                 shared functions: lighting, sky, clouds, fog, water, lava, materials
passes/              fullscreen passes: reflections, lava sparks and heat, fog, light shafts, final
menu/                one module per menu layer
textures/            dither, storm noise
```

- Проходы сцены лежат в `pack.avsl`, а у каждого полноэкранного прохода свой модуль в `passes/`, который импортируется в том месте, где проход выполняется. Общий код лежит в `lib/`, и модуль импортирует только то, что использует.
- `shadow when(SHADOWS) view(shadow) draws(default)` - карта теней. Блок `shadow` берёт её разрешение, дальность и искажение из настроек пака, а через `role(...)` к ним привязаны собственные настройки Avel.
- `terrain` пишет цвет, нормаль и данные поверхности с `blend(surfaceTex: off)`. Сплошной рельеф оставляет освещение полноэкранному проходу `lighting`; всё остальное освещается там, где рисуется.
- `clouds when(CLOUDS) groups(cloudMap)` - вычислительный проход, раз в кадр заполняющий изображение `keep`. На GL 3.30 и 4.10, где нет вычислительных шейдеров, Avel отключает проход и пишет об этом в предупреждениях пака.
- `reflections` читает картинку прошлого кадра через `previous(historyTex)`. Туман, буря в Нижнем мире и туманность Энда разделены объявлениями `dimension`, поэтому в кадр каждого измерения попадает только его код.
- Каждый слой меню - модуль в `menu/` с `pages(...)`, поэтому на экране воды видна вода, а на экране ночного света луна.

## Идентификаторы блоков

Идентификаторы блоков, предметов и сущностей объявляются в исходнике: `blocks BLOCK_WATER("minecraft:water", "minecraft:flowing_water");` в `lib/common.avsl` пака `examples/Avel`. `BLOCK_WATER` - это `int`, который вершинные блоки сравнивают с `vertex.entity.x`. Номера выбирает загрузчик и сам передаёт их хосту, поэтому `block.properties` паку не нужен. См. [AvelSL: миры](AvelSL-Worlds.md#блоки-предметы-и-сущности).

## Моды и нативные паки

Моды попадают в нативный пак теми же правками графа, что и в любой другой. Их шейдерные хуки встают вокруг точек входа проходов сцены, но только на OpenGL: на Vulkan, а значит и на Minecraft 26.3, хуки не выполняются. Инъекция, которую мод включает и выключает через `activeWhile`, пока выключена, ничего не стоит. Проход, у которого ровно одна вершинная и одна фрагментная точка входа, принимает все хуки: `FRAGMENT_AFTER` видит каждый выход точки входа как `avel_out_<location>`, а выход цели с `surface(color)` как `avel_gcolor`, а `SURFACE` читает и пишет поля, которые цели прохода объявляют через `surface(...)`. Остальные проходы принимают только инъекции, которые трогают одну вершинную стадию (без varying, фрагментных хуков и `replaceAlbedo`). Отрисовка теней и неба пропускает `SURFACE`, как в классическом паке. Экранные проходы модов встают на те же стадии, что и в классическом паке (`AvelPassStages.ofNative`).

## Классические паки

Классические паки загружаются как есть. Экран паков может конвертировать такой пак в AvelSL (кнопка «Перевести в AvelSL» у пака, который ещё не нативный), а редактор конвейера сохраняет свои изменения в папку `shaderpacks`. Переведённый пак ложится в папку `<пак> AVSL` рядом с исходным, а его `CONVERSION.md` перечисляет, что не вошло и почему. Повторный перевод заменяет эту папку; если её сделала текущая версия Avel, экран сначала спрашивает, ведь в ней могут быть ваши правки. Папка, которую перевела старая версия Avel, не загружается: список паков просит перевести исходный пак заново, и перевод заменяет папку. Мод узнаёт, нативный ли загружен пак, через `AvelPackInfo.isNative()`.

См. также: [AvelSL](AvelSL.md), [AvelSL: настройки](AvelSL-Options.md), [Переход с Iris](Moving-from-Iris.md), [API: шейдеры](API-Shaders.md)
