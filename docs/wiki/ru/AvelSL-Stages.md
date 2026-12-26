# AvelSL: стадии

Блоки стадий в проходе идут в таком порядке: `vertex`, `tessControl`, `tessEvaluation`, `geometry`, `fragment`. Блок `compute` стоит один. Тесселяции нужен `tessEvaluation`, а тесселяции и геометрии - `vertex`.

Блок - тело функции без параметров и без возвращаемого значения. Он читает uniform хоста и встроенные имена и вызывает любые функции.

## Интерполируемые значения

Значение переходит от одной стадии к следующей через `out`, объявленное на верхнем уровне блока:

```avelsl fragment
pass tinted draws(terrain_solid) {
    vertex {
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        out flat int material = vertex.entity.x;
        out noperspective float height = vertex.position.y;
        position = projectionMatrix * modelViewMatrix * vertex.position;
    }
    fragment {
        vec4 color = texture(gtexture, uv);
        if (material == 10001) color.rgb *= 0.5 + height * 0.01;
        sceneTex = color;
    }
}
```

Следующая стадия читает имя как значение. Квалификаторы: `flat`, `smooth` (по умолчанию), `noperspective` и, в `tessControl`, `patch`. Целочисленные значения должны быть `flat`. Объявлений `in`, `varying` и `layout` нет: значение отдаёт предыдущая стадия, иначе проход не пройдёт проверку.

## Встроенные имена

Имён `gl_*` нет; у каждой стадии свои пространства имён.

| Стадия | Читает | Пишет |
|---|---|---|
| `vertex` сцены | `vertex.position` (`vec4`), `vertex.color`, `vertex.uv0`, `vertex.uv2`, `vertex.normal`, `vertex.entity` (`ivec2`), `vertex.midTex`, `vertex.midBlock`, `vertex.tangent` (`vec4`), `vertex.id`, `vertex.instance`, `vertex.dhMaterial` | `position` |
| `tessControl` | `tess.invocation`, `tess.vertices`, `tess.primitive`, `position.in[i]` | `tess.outer[i]`, `tess.inner[i]`, `position[i]` |
| `tessEvaluation` | то же, `tess.coord` (`vec3`), `tess.outer`, `tess.inner` | `position` |
| `geometry` | `position.in[i]`, `geometry.primitive`, `geometry.invocation` | `position` |
| `fragment` | `fragment.coord`, `fragment.front`, `fragment.alphaTested`; в полноэкранном проходе ещё `screen.uv` и `screen.color` | `fragment.depth`, цели, изображения; `discard` |
| `compute` | `compute.id`, `compute.local`, `compute.group`, `compute.index` (`uvec3`/`uint`), `compute.groups` | изображения, буферы |

`vertex.uv2` - координата карты освещения. `vertex.entity` - пара идентификаторов блока или сущности, в Iris это `mc_Entity`; её `x` - группа `blocks` (см. [AvelSL: миры](AvelSL-Worlds.md#блоки-предметы-и-сущности)). `vertex.midTex` и `vertex.midBlock` - атрибуты `mc_midTexCoord` и `at_midBlock`. `fragment.alphaTested` - `bool`: применяется ли к отрисовке альфа-тест хоста. Сам тест пак пишет через `discard`.

Проход сцены собирается отдельно для каждого вершинного формата, который он рисует. Атрибут, которого в формате нет, читается как константа и вычисляется заранее, как обычная настройка, поэтому ветвление по нему ничего не стоит:

| Атрибут | Без него |
|-------|------------|
| `vertex.position` | `vec4(0.0, 0.0, 0.0, 1.0)` |
| `vertex.color` | `vec4(1.0)` |
| `vertex.uv0` | `vec2(0.0)` |
| `vertex.uv2` | `vec2(248.0 / 256.0)`, полный свет |
| `vertex.normal` | `vec3(0.0, 1.0, 0.0)` |
| `vertex.tangent` | `vec4(1.0, 0.0, 0.0, 1.0)` |
| `vertex.entity`, `vertex.midTex`, `vertex.midBlock`, `vertex.dhMaterial` | ноль |

Атрибуты `vertex.*` для каждой раскладки хоста декодируют модули AvelSL из `assets/avel/shaders/layout/`: `vanilla.avsl`, `sodium_0.8.avsl`, `sodium_0.5.avsl`, `sodium_0.9.avsl` (26.3), `prelude.avsl` (раскладки Flywheel, ChaosLib и аддонов, читающие `avel_vertex_*()` из прелюдии Iris, только GL), а для Distant Horizons `assets/avel/shaders/compat/distant_horizons/vertex.avsl`. В каждом модуле есть перегрузки `vertexPosition`, `vertexColor`, `vertexUv0`, `vertexUv2`, `vertexNormal`, `vertexEntity`, `vertexMidTex`, `vertexMidBlock`, `vertexTangent` и `vertexDhMaterial`, а параметры названы по сырым атрибутам раскладки. Атрибут, который не декодирует ни один модуль, получает значение по умолчанию из таблицы, так что раскладка без модуля читает одни значения по умолчанию. Сущности Distant Horizons декодируются через `avel_dhMaterialBlocks`.

В модулях хоста под `@avel/` есть ещё два объявления, недоступных паку; в паке оба дают ошибку проверки. `extern uniform T name[N];` объявляет числовой uniform или числовой массив фиксированного размера: он сохраняет точное имя в GLSL, а записывает его хост. `extern T name(params);` объявляет функцию без тела, которую определяет GLSL хоста для этой раскладки. Этот GLSL ставится перед стадией, строки `#extension` поднимаются наверх, а необязательная функция инициализации вызывается в `main` первой. Так Sodium 0.9 читает `gl_BaseInstanceARB` через `extern avel_baseInstance`.

Встроенное имя существует только в своих стадиях. Чтение `fragment.coord` в вершинном блоке даёт "fragment.coord is not available in the vertex block of a pass".

## Операторы и типы

Система типов - GLSL 4.5 без двойной точности и атомарных счётчиков. `if`, `for`, `while`, `do`, `switch`, `break`, `continue`, `return`, тернарные операторы, свизлы, массивы и конструкторы структур работают как в GLSL, с теми же неявными преобразованиями (`int` в `uint` в `float`). Встроенные функции - те же, что в GLSL 4.5:

- `texture`, `textureLod`, `texelFetch`, `textureGather`, `textureSize` и остальные существуют для каждого типа сэмплера, `imageLoad`, `imageStore` и `imageAtomic*` - для каждого типа изображения.
- `dFdx`, `dFdy`, `fwidth` и `interpolateAt*` работают только во фрагментных блоках.
- `EmitVertex` и `EndPrimitive` работают только в блоках геометрии.
- `barrier` работает в блоках compute и `tessControl`; `memoryBarrierShared` и `groupMemoryBarrier` - в блоках compute.

Константы и функции:

```avelsl
const float PI = 3.14159265;
const vec3 CORNERS[2] = vec3[](vec3(0.0), vec3(1.0));

float wave(vec2 p, float time) {
    float sum = 0.0;
    for (int i = 0; i < 2; i++) sum += sin(dot(p, CORNERS[i].xy) + time);
    return sum;
}
```

Размер массива может быть настройкой `int` либо константой, вычисленной из настроек, если он не меньше 1 при каждом значении настройки. У такого массива нет конструктора.

```avelsl fragment
float spread() {
    float weights[BLOOM_TAPS];
    for (int i = 0; i < BLOOM_TAPS; i++) weights[i] = 1.0 / float(BLOOM_TAPS);
    return weights[0];
}
```

Параметры могут быть `in`, `out` или `inout`. Прототипов и рекурсии нет ("recursion is not allowed in shaders: a(float) -> b(float) -> a(float)"). Имя встроенной функции занимать нельзя. Функция читает uniform хоста, но не встроенные имена стадий вроде `fragment.coord` ("fragment.coord is only available in stage blocks"), их передают аргументами. Функцию, которая пишет в цель, можно вызвать только из фрагментных блоков проходов ("paint() writes target t, which only fragment blocks of passes can write"). Константа сворачивается при проверке из литералов, других констант и встроенных функций, но не из функции пака ("a call of f is not a constant").

Переменная модуля с `shared` (`shared vec4 tile[10][10];`) - это память рабочей группы. Её используют только вычислительные блоки, напрямую или через вызываемые функции; любая другая стадия даёт "shared X, which pass/P/STAGE cannot use".

## Интерфейсы и обобщения

Интерфейсы дают паку типы материалов без затрат во время работы: обобщённая функция порождается один раз для каждой структуры, с которой её вызывают, поэтому каждый вызов превращается в обычный GLSL.

```avelsl
interface Surface {
    vec3 albedo();
    float roughness();
}

struct Stone : Surface {
    vec3 tint;
    vec3 albedo() { return tint; }
    float roughness() { return 0.9; }
};

struct Metal : Surface {
    vec3 tint;
    float polish;
    vec3 albedo() { return tint * 0.15; }
    float roughness() { return 1.0 - polish; }
};

private float highlight(float roughness, float facing) {
    return pow(facing, 2.0 / max(roughness, 0.05));
}

vec3 shade<T : Surface>(T surface, float facing) {
    return surface.albedo() * (0.3 + facing) + vec3(highlight(surface.roughness(), facing));
}

vec3 sample() {
    return shade(Stone(vec3(0.5)), 0.7) + shade(Metal(vec3(0.8), 0.9), 0.7);
}
```

- Интерфейс перечисляет методы без тела. Методы нельзя перегружать, а их параметры не могут быть `out` или `inout`.
- Структура называет реализуемые интерфейсы после `:`; проверка сверяет каждый метод и его сигнатуру.
- У параметра типа есть ограничение, `T : Surface`, или несколько, `T : Surface & Tinted`. Параметр должен быть типом хотя бы одного параметра функции, чтобы вызов мог его вывести. Вызов, аргумент которого не реализует ограничение, сообщает "no overload of X takes (...)".
- Интерфейсы и структуры экспортируются как всё остальное, если не `private`.

См. также: [AvelSL](AvelSL.md), [AvelSL: проходы](AvelSL-Passes.md), [AvelSL: uniform](AvelSL-Uniforms.md), [AvelSL: ошибки](AvelSL-Errors.md)
