# API: меню

Экраны Avel (список паков, настройки шейдера, переопределения модов) можно оформлять цветами темы и слоями поверх фона или поверх всего. Пак оформляет собственный экран настроек шейдера в своём исходнике AvelSL (см. [AvelSL: настройки](AvelSL-Options.md)); мод оформляет любой из экранов из кода, с паком или без него.

## Из мода

```java
AvelMenuStyle gold = AvelMenuStyle.create("gold")
        .on(AvelMenuScreen.OPTIONS, AvelMenuScreen.PACKS)
        .color(AvelMenuColor.ACCENT, 0xFFFFC857)
        .color(AvelMenuColor.ACCENT_LIGHT, 0xFFFFE9B0)
        .layer(AvelMenuLayer.texture(TILES).fitting(AvelMenuLayer.Fit.TILE).withOpacity(0.3f))
        .layer(AvelMenuLayer.shader(id("shaders/menu_glow.fsh")).blending(AvelMenuLayer.Blend.ADD))
        .layer(AvelMenuLayer.custom("gold line", (graphics, context) -> drawLine(graphics, context))
                .placed(AvelMenuLayer.Placement.OVERLAY));

api.menuStyles().add(AvelOverride.of(OWNER).fading(Duration.ofMillis(600), Duration.ofMillis(600)), gold);
// later
api.menuStyles().remove(OWNER, "gold");
```

- `on(...)` выбирает экраны (`PACKS`, `OPTIONS`, `OVERRIDES`), без него стиль ложится на все сразу;
- `color(AvelMenuColor, argb)`: акцент, текст, строки, подсказки, полосы прокрутки, всё из `AvelMenuColor`;
- слои: `color` и `gradient`, `texture(ResourceLocation)` или `texture(label, pngBytes)` с `Fit` `STRETCH`, `COVER`, `TILE`, `shader(fragment)`, `custom(label, renderer)`, рисующий через `GuiGraphics`;
- у каждого слоя: `placed(BACKGROUND | OVERLAY)`, `blending(ALPHA | ADD | MULTIPLY)`, `withOpacity`, `onPages(...)`;
- несколько стилей накладываются по приоритету переопределения, а переход смешивает цвета и прозрачность слоёв, поэтому стили плавно входят и выходят. Собственный стиль пака всегда лежит внизу.

Собственный рендерер получает `AvelMenuContext`: экран, страницу, размер, мышь, секунды и `opacity()` (переход; его нужно умножить на альфу).

## Слои-шейдеры

Слой-шейдер - полный фрагментный шейдер:

```glsl
#version 410 core

layout(location = 0) in vec2 texcoord;   // 0..1, origin bottom left
layout(location = 0) out vec4 color;

uniform float menuTime;                  // seconds
uniform vec2 menuResolution;             // framebuffer pixels
uniform vec2 menuMouse;                  // framebuffer pixels, origin bottom left
uniform vec4 menuAccent;                 // resolved accent colour

void main() {
    vec2 point = texcoord * menuResolution;
    float glow = 1.0 - smoothstep(0.0, 200.0, distance(point, menuMouse));
    color = vec4(menuAccent.rgb * glow * 0.3, 1.0);
}
```

Любой `uniform float menuOption_<NAME>` читает настройку `<NAME>` загруженного пака вживую: значение, показанное в меню до нажатия «Применить» (переключатели 1 или 0, числа как есть, прочие значения как их индекс в списке значений настройки, с 0). Так слой показывает, что делает настройка, пока игрок тянет ползунок.

`uniform float menuHover_<NAME>` плавно растёт от 0 до 1 за четверть секунды, пока игрок наводит курсор на настройку `<NAME>`, и обратно, когда курсор уходит.

Слои скрываются, пока игрок просматривает настройки поверх живого мира.

Рабочий пример: `api/example/menu/AvelExampleMenuStyle`.

См. также: [API](API.md), [API: настройки](API-Settings.md), [AvelSL: настройки](AvelSL-Options.md)
