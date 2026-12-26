# API: Menu

The Avel screens (pack list, shader options, mod overrides) can be styled with theme colours and with layers over the background or over everything. A pack styles its own shader options screen in its AvelSL source (see [AvelSL: Options](AvelSL-Options.md)); a mod styles any of the screens from code, with or without a pack.

## From a mod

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

- `on(...)` picks the screens (`PACKS`, `OPTIONS`, `OVERRIDES`), without it the style goes on all of them;
- `color(AvelMenuColor, argb)`: accent, text, rows, tooltips, scroll bars, everything in `AvelMenuColor`;
- layers: `color` and `gradient`, `texture(ResourceLocation)` or `texture(label, pngBytes)` with `Fit` `STRETCH`, `COVER`, `TILE`, `shader(fragment)`, `custom(label, renderer)` drawing with `GuiGraphics`;
- each layer: `placed(BACKGROUND | OVERLAY)`, `blending(ALPHA | ADD | MULTIPLY)`, `withOpacity`, `onPages(...)`;
- several styles stack by override priority, and the fade blends colours and layer opacity, so styles fade in and out. The pack's own style is always at the bottom.

A custom renderer gets `AvelMenuContext`: screen, page, size, mouse, seconds and `opacity()` (the fade, multiplied into the alpha).

## Shader layers

A shader layer is a full fragment shader:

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

Any `uniform float menuOption_<NAME>` reads the loaded pack's option `<NAME>` live: the value shown in the menu before Apply (toggles 1 or 0, numbers as is, other values as their index in the option's list, from 0). This lets a layer show what a setting does while the player drags the slider.

`uniform float menuHover_<NAME>` fades from 0 to 1 over a quarter second while the player hovers option `<NAME>` and back when the pointer leaves it.

Layers are hidden while the player previews settings over the live world.

Working example: `api/example/menu/AvelExampleMenuStyle`.

See also: [API](API.md), [API: Settings](API-Settings.md), [AvelSL: Options](AvelSL-Options.md)
