# AvelSL

AvelSL - язык, на котором пишутся нативные паки Avel. Вместо GLSL-файлов с препроцессором, как в паках Iris, пак состоит из типизированных модулей: настройки, цели, проходы и код каждой стадии записаны на одном языке, и весь пак проверяется до того, как появится первая строка GLSL. Страницы рассчитаны на тех, кто уже знает GLSL и паки Iris.

Каждый блок кода с меткой `avelsl` на страницах AvelSL и на странице [Нативные паки](Native-Packs.md) тест `AvelSlDocsTest` прогоняет через ту же проверку, что и загрузчик паков. Сообщения на странице [AvelSL: ошибки](AvelSL-Errors.md) приведены слово в слово.

| Страница | О чём |
| --- | --- |
| [Нативные паки](Native-Packs.md) | Файл-метка, первый пак, два примера, моды и нативные паки |
| [AvelSL: настройки](AvelSL-Options.md) | Настройки, live-настройки, блоки `world` и `shadow`, экраны меню, профили, тексты, слои |
| [AvelSL: миры](AvelSL-Worlds.md) | Измерения, блоки, предметы и сущности |
| [AvelSL: ресурсы](AvelSL-Resources.md) | Цели, поля поверхности, изображения, буферы, история |
| [AvelSL: проходы](AvelSL-Passes.md) | Проходы сцены, полноэкранные и вычислительные, `draws`, условия |
| [AvelSL: стадии](AvelSL-Stages.md) | Блоки стадий, интерполируемые значения, встроенные имена, типы, интерфейсы и обобщения |
| [AvelSL: uniform](AvelSL-Uniforms.md) | Свои uniform, текстуры хоста, стадии отрисовки, uniform кадра и отрисовки |
| [AvelSL: библиотека](AvelSL-Library.md) | Библиотека функций `avel` |
| [AvelSL: core-шейдеры](AvelSL-Core-Shaders.md) | Блоки `shader` и core-шейдеры для модов |
| [AvelSL: ошибки](AvelSL-Errors.md) | Точные сообщения проверки |
| [AvelSL: уровни и пределы](AvelSL-Levels-and-Limits.md) | Уровни возможностей, пределы |
| [Переход с Iris](Moving-from-Iris.md) | Конструкции Iris и их форма в AvelSL |

## Небольшой пак целиком

Рельеф, один проход освещения, свечение и вывод кадра. Четыре модуля ниже и `avel.json5` со страницы [Нативные паки](Native-Packs.md) можно копировать как есть.

`options.avsl`:

```avelsl path=options.avsl
option bool BLOOM = true role(bloom);
option float BLOOM_STRENGTH = 0.6 range(0.0, 2.0, 0.1) slider;
option int BLOOM_TAPS = 4 range(1, 8, 1);
option bool SHADOWS = true role(shadows);
option int SHADOW_RESOLUTION = 2048 values(1024, 2048, 4096) role(shadow_resolution);
option live float EXPOSURE = 1.0 range(0.25, 4.0, 0.25);
option live bool VIGNETTE = true;
```

`resources.avsl`:

```avelsl path=resources.avsl
uniform float dryBiome = smooth(1, if(in(biome_category, CAT_DESERT, CAT_MESA), 1.0, 0.0), 8, 8);

target sceneTex : RGBA16F clear(fog) mipmaps;
target normalTex : RGBA16;
target historyTex : RGBA16F;
target hazeTex : RGBA16F scale(0.5, 0.5);
target frameTex : RGBA8 output;
```

`passes/light.avsl`:

```avelsl path=passes/light.avsl
import "/options.avsl";
import "/resources.avsl";

pass lighting {
    fragment {
        vec4 color = texture(sceneTex, screen.uv);
        if (texture(depthtex0, screen.uv).r < 1.0) {
            vec3 normal = avel.decodeNormal(texture(normalTex, screen.uv));
            vec3 sunDirection = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
            float sun = max(dot(normal, sunDirection), 0.0);
            color.rgb *= 0.35 + sun * avel.daylight() * (1.0 + dryBiome * 0.2);
        }
        sceneTex = color;
    }
}
```

`pack.avsl`, корень:

```avelsl path=pack.avsl
import "options.avsl";
import "resources.avsl";

world {
    clouds = fast;
    sunPathRotation = 20.0;
}

shadow {
    resolution = SHADOW_RESOLUTION;
    distance = 128.0;
    hardwareFiltering = true;
}

profile LOW {
    BLOOM = false;
    SHADOWS = false;
    SHADOW_RESOLUTION = 1024;
}

profile HIGH : LOW {
    BLOOM = true;
    SHADOWS = true;
    SHADOW_RESOLUTION = 4096;
}

screen main { profile, empty, BLOOM, BLOOM_STRENGTH, SHADOWS, SHADOW_RESOLUTION, EXPOSURE, VIGNETTE }

pass shadow when(SHADOWS) view(shadow) draws(default) {
    vertex {
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        position = projectionMatrix * modelViewMatrix * vertex.position;
    }
    fragment {
        if (texture(gtexture, uv).a < 0.1) discard;
    }
}

pass terrain draws(terrain_solid, terrain_cutout_mipped, terrain_cutout) {
    vertex {
        out vec2 uv = (textureMatrix * vec4(vertex.uv0, 0.0, 1.0)).xy;
        out vec2 lightUv = vertex.uv2;
        out vec4 tint = vertex.color;
        out vec3 viewNormal = normalize(mat3(normalMatrix) * vertex.normal);
        position = projectionMatrix * modelViewMatrix * vertex.position;
    }
    fragment {
        vec4 albedo = texture(gtexture, uv) * tint;
        if (fragment.alphaTested && albedo.a < 0.1) discard;
        vec3 light = texture(lightmap, lightUv).rgb;
        sceneTex = vec4(avel.toLinear(albedo.rgb) * light, albedo.a);
        normalTex = avel.encodeNormal(mat3(gbufferModelViewInverse) * viewNormal);
    }
}

import "passes/light.avsl";

vec3 brightPart(vec3 color) {
    return max(color - 1.0, vec3(0.0));
}

pass bloom when(BLOOM) mipmaps(sceneTex) {
    fragment {
        vec4 color = texture(sceneTex, screen.uv);
        vec3 glow = vec3(0.0);
        for (int level = 2; level <= 6; level++) {
            glow += brightPart(textureLod(sceneTex, screen.uv, float(level)).rgb);
        }
        color.rgb += glow * (BLOOM_STRENGTH / 5.0);
        sceneTex = color;
    }
}

pass final {
    fragment {
        vec3 color = texture(sceneTex, screen.uv).rgb * EXPOSURE;
        if (VIGNETTE) color *= 1.0 - 0.4 * dot(screen.uv - 0.5, screen.uv - 0.5);
        frameTex = vec4(pow(color / (color + 1.0), vec3(1.0 / 2.2)), 1.0);
    }
}
```

Проходы идут в том порядке, в каком написаны, а `import` ставит проходы импортированного модуля на своё место. Поэтому `lighting` оказывается между `terrain` и `bloom`. Фрагменты на других страницах AvelSL проверяются как модули, которые импортируют `options.avsl` и `resources.avsl` этого пака, так что `sceneTex`, `BLOOM` и остальные имена в них можно использовать без объявлений.

## Раскладка пака

Нативный пак - это папка модулей `.avsl`. Корневой модуль называется `pack.avsl`, остальные подключаются через `import`, поэтому раскладку по папкам выбирает автор пака:

```text
pack.avsl            root: world and shadow settings, passes, imports
options.avsl         option declarations
resources.avsl       targets, images, textures, custom uniforms
passes/light.avsl    a module that holds passes
lib/                 functions and structs
menu/                menu layers
```

Текстуры, названные объявлением `texture name = "path"`, читаются из пака: `"textures/dither.png"` - файл пака, а `"minecraft:textures/block/lava_still.png"` - ресурс игры. AvelSL не использует файлы `.properties`, ключи `shaders.properties` и `#include`.

## Модули и импорты

```avelsl fragment
import "passes/light.avsl" as light;
```

Путь, начинающийся с `/`, считается от корня пака. Любой другой путь считается от папки импортирующего модуля, `..` тоже работает. Без `as` все экспортируемые имена модуля доступны без префикса. С `as alias` они доступны как `alias.name`, и функции так же, как константы и ресурсы.

Правила:

- Импорты не транзитивны. Модуль видит только то, что импортирует сам, а не то, что импортируют его импорты. Поэтому `passes/light.avsl` выше заново импортирует `options.avsl` и `resources.avsl`.
- Если два импорта дают одно имя, ошибка появляется при первом его использовании; один из модулей тогда импортируется через `as`. Исключение - функции: перегрузки из нескольких модулей объединяются.
- Собственное имя модуля важнее импортированного.
- Повторный импорт одного модуля в одном файле - ошибка, как и цикл импортов; в сообщении печатается вся цепочка.
- Всё экспортируется, если не помечено `private`. `private` применяется к структурам, интерфейсам, константам и функциям.
- Объявления могут идти в любом порядке, прототипы функциям не нужны.

Два модуля импортируются в каждый модуль сами, без строки `import`:

| Модуль | Имя в коде | Содержит |
|---|---|---|
| прелюдия хоста | нет, имена без префикса | uniform кадра и отрисовки, текстуры хоста, константы окружения (см. [AvelSL: uniform](AvelSL-Uniforms.md#текстуры-хоста-и-флаги)) |
| библиотека | `avel` | вспомогательные функции вроде `avel.toLinear(...)` (см. [AvelSL: библиотека](AvelSL-Library.md)) |

Неявный модуль видит только неявные модули, которые стоят в таблице перед ним. Импорт любого из них по пути - ошибка ("@avel/avel.avsl is already imported").

См. также: [Нативные паки](Native-Packs.md), [AvelSL: настройки](AvelSL-Options.md), [AvelSL: проходы](AvelSL-Passes.md), [Переход с Iris](Moving-from-Iris.md)
