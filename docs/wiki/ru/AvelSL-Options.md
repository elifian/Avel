# AvelSL: настройки

Настройки, live-настройки, которые хост передаёт каждый кадр, блоки `world` и `shadow` и меню, которое пак раскладывает для настроек сам: экраны, профили, тексты, цвета и слои.

## Настройки и live-настройки

```avelsl
option bool BLOOM = true;
option int SHADOW_RESOLUTION = 2048 values(1024, 2048, 4096);
option float EXPOSURE = 1.0 range(0.25, 4.0, 0.25) slider;
option live bool VIGNETTE = true;
```

У настройки скалярный тип (`bool`, `int`, `uint` или `float`) и литерал по умолчанию. `values(a, b, ...)` перечисляет допустимые значения. `range(min, max, step)` строит такой же список с шагом; нужны все три аргумента, шаг больше нуля, максимум не меньше минимума. Значение по умолчанию должно входить в список. Настройка `bool` - переключатель, эти атрибуты ей не подходят. В списке не больше 1000 значений, без повторов. Ещё два атрибута влияют на меню:

- `slider` показывает значения ползунком; для `bool` не годится.
- `role(name)` сообщает хосту, что означает настройка, и хост подстраивает под неё свои настройки: `shadows`, `shadow_resolution`, `shadow_distance`, `sun_path_rotation`, `ambient_occlusion`, `volumetric_light`, `bloom`, `depth_of_field`, `motion_blur`, `reflections`, `clouds` или `anti_aliasing`. Одну роль можно дать только одной настройке.

Любой другой атрибут - ошибка: "unknown option attribute tooltip; options take values, range, slider and role".

Обычная настройка попадает в программу как константа. При загрузке пака `if (BLOOM)` вычисляется заранее: ложная ветка не попадает в GLSL и не компилируется. Смена обычной настройки пересобирает программы, которые её читают, а проход с `when(BLOOM)` при `false` исчезает из кадра.

Значение `live`-настройки хост передаёт каждый кадр, в шейдер оно приходит как uniform. Поэтому `if (VIGNETTE)` остаётся ветвлением в шейдере, а смена значения ничего не пересобирает. Там, где решение принимается при загрузке, у live-настройки есть ограничения:

- `when(...)` у полноэкранного или вычислительного прохода может использовать live-настройки `bool` только через `&&`, `||` и `!`. Любое другое использование - ошибка: "when(...) of pass X still depends on a live option here; a pass switches at runtime only through &&, || and ! over live bool options".
- `when(...)` у прохода сцены вычисляется при загрузке с текущими значениями live-настроек и действует до следующей загрузки. Выключенный так проход сцены отдаёт свою геометрию проходу `draws(default)`.
- Размер цели или изображения не может зависеть от live-настройки: "the size of X depends on a live option; sizes change only when the pack reloads".
- Имена настроек уникальны во всём паке: два модуля не могут оба объявить `EXPOSURE`.
- Если live-настройку называет ключ `world` или `shadow` либо `when(...)` прохода сцены, её смена перезагружает пак.

В остальных случаях смена live-настройки обходится без перезагрузки пака: новое значение попадает уже в следующий кадр.

Экраны, профили и тексты меню объявляются в разделе [Меню](#меню).

## Настройки мира и теней

Блоки `world`, `shadow` и `menu` состоят из строк `key = value;`. Значение - литерал или имя настройки. Каждый ключ задаётся в паке один раз, неизвестный ключ - ошибка ("is set twice", "unknown setting").

| Блок | Ключи |
|---|---|
| `world` | `sun`, `moon`, `stars`, `sky`, `weather`, `weatherParticles`, `dynamicHandLight`, `vignette`, `underwaterOverlay`, `separateAo`, `oldLighting`, `separateEntityDraws` (bool), `clouds` (`off`, `fast`, `fancy`), `sunPathRotation` (float, degrees) |
| `shadow` | `resolution`, `distance`, `renderDistanceMul`, `entityDistanceMul`, `distortion`, `hardwareFiltering`, `terrain`, `translucent`, `entities`, `player`, `blockEntities`, `distant` |
| `menu` | цвета меню, строки `"#RRGGBB"` или `"#AARRGGBB"` (см. [Цвета меню](#цвета-меню)) |

## Меню

Настройки пака показывает экран настроек шейдера, и раскладывает его сам пак.

```avelsl
option bool SHADOWS = true role(shadows);
option int QUALITY = 2 values(1, 2, 3);
option float GLOW = 1.0 values(0.5, 1.0) slider;

menu {
    accent = "#9FD8FF";
    row = "#80000000";
}

profile LOW {
    SHADOWS = false;
    QUALITY = 1;
}

profile HIGH : LOW {
    QUALITY = 3;
    GLOW = 0.5;
}

screen main columns(1) { profile, empty, SHADOWS, DETAILS }
screen DETAILS { QUALITY, others }

text en_us {
    option.SHADOWS = "Shadows";
    option.SHADOWS.comment = "Sun and moon shadows";
    value.QUALITY.3 = "Best";
    value.GLOW.0.5 = "Dim";
    screen.DETAILS = "Details";
    profile.HIGH.comment = "Everything on";
    profile.comment = "Preset";
}

layer backdrop color("#90000000", "#F0000000") place(background);

layer glow blend(add) opacity(0.5) pages(DETAILS) {
    vec2 uv = screen.uv;
    float pulse = 0.5 + 0.5 * sin(menu.time);
    screen.color = vec4(menu.accent.rgb * pulse * (1.0 - uv.y), 1.0);
}
```

### Экраны

`screen NAME [columns(n)] { item, ... }` - одна страница меню. Элементы:

| Элемент | Показывает |
|---|---|
| `OPTION` | строку настройки |
| `SCREEN` | кнопку, открывающую другой экран |
| `profile` | переключатель профилей |
| `empty` | промежуток |
| `others` | каждую настройку, не перечисленную ни на одном экране, в порядке объявления |

Если в паке есть хоть один экран, нужен экран `main`: с него открывается меню. Каждое имя - настройка или экран; на одном экране настройка встречается не больше одного раза. Экран, до которого не добраться из `main`, и настройка, которой нет ни на одном доступном экране, дают предупреждения, а не ошибки ("screen ORPHAN cannot be reached from main", "option LOST is on no screen reached from main, so players cannot change it").

### Профили

`profile NAME [: PARENT] { OPTION = value; }` - пресет. Профиль берёт значения родителя и меняет перечисленные. Значение должно быть допустимым для своей настройки (у `bool` это `true` или `false`), а цепочка родителей не может замыкаться в кольцо. Элемент `profile` на экране переключает профили пака.

### Тексты

`text LANGUAGE { key = "string"; }` задаёт тексты для игроков, по одному блоку на язык (`en_us`, `ru_ru`, ...). Ключи:

| Ключ | Называет |
|---|---|
| `option.X`, `option.X.comment` | настройку и её подсказку |
| `value.X.<value>` | одно значение настройки X, например `value.GLOW.0.5` |
| `prefix.X`, `suffix.X` | текст до и после значения X |
| `screen.S`, `screen.S.comment` | экран и его подсказку |
| `profile.P`, `profile.P.comment` | профиль и его подсказку |
| `profile.comment` | подсказку переключателя профилей |

### Цвета меню

`menu { name = "#RRGGBB"; }` задаёт палитру. Имена: `accent`, `accentLight`, `accentDark`, `text`, `muted`, `error`, `row`, `header`, `hover`, `highlight`, `focus`, `title`, `tooltip`, `scrollTrack` и `scrollThumb`.

### Слои

Слой - полноэкранная картинка, которая рисуется под меню или поверх него.

| Атрибут | Значение |
|---|---|
| `{ body }` | фрагментный шейдер, пишущий `screen.color` |
| `color("#RRGGBB")` или `color(top, bottom)` | сплошной цвет или градиент; `"#AARRGGBB"` добавляет прозрачность |
| `texture("path")` | картинка пака |
| `fit(stretch \| cover \| tile)` | как картинка заполняет экран; только для слоёв-текстур |
| `place(background \| overlay)` | под меню или над ним (по умолчанию `background`) |
| `blend(alpha \| add \| multiply)` | способ наложения |
| `opacity(0..1)` | непрозрачность |
| `pages(SCREEN, ...)` | показывать только на этих экранах; каждый должен быть объявленным экраном |

У слоя есть ровно одно из трёх: тело, `color` или `texture`. Слои рисуются снизу вверх в порядке импортов и объявлений, а имена слоёв уникальны во всём паке.

Встроенные имена шейдера слоя: `screen.uv`, `screen.color`, `fragment.coord`, `menu.time` (секунды), `menu.resolution`, `menu.mouse` (пиксели) и `menu.accent` (`vec4`). `hover.NAME` - `float`, который плавно растёт от 0 до 1, пока курсор наведён на строку настройки `NAME`; он есть у каждой настройки, которую видит модуль. Слои могут вызывать функции пака и читать настройки.

См. также: [AvelSL](AvelSL.md), [AvelSL: проходы](AvelSL-Passes.md), [AvelSL: ресурсы](AvelSL-Resources.md), [Нативные паки](Native-Packs.md)
