# Menu styles

The Avel screens (pack list, pack options, mod overrides) can be dressed up: theme colours plus layers over the
background or over everything. A pack does it for its own options screen in `avel.json5` (see
[native-packs.md](../native-packs.md#menu)), a mod does it from code on any of the screens, with or without a pack.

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

- `on(...)` picks the screens, without it the style goes on all of them;
- `color(AvelMenuColor, argb)` - accent, text, rows, tooltips, scroll bars, everything in `AvelMenuColor`;
- layers: `color`/`gradient`, `texture(ResourceLocation)` or `texture(label, pngBytes)` with `Fit` `STRETCH`, `COVER`,
  `TILE`, `shader(fragment)`, `custom(label, renderer)` drawing with `GuiGraphics`;
- each layer: `placed(BACKGROUND | OVERLAY)`, `blending(ALPHA | ADD | MULTIPLY)`, `withOpacity`, `onPages(...)`;
- several styles stack by override priority, the fade blends colours and layer opacity, so styles appear and leave
  smoothly. The pack's own style is always at the bottom.

A custom renderer gets `AvelMenuContext`: screen, page, size, mouse, seconds and `opacity()` (the fade, multiply it
into your alpha).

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

Any `uniform float menuOption_<NAME>` reads the loaded pack's option `<NAME>` live, i.e. the value shown in the menu
before Apply (toggles 1/0, numbers as is, other values as their index in the option's list, from 0). That's how a
layer can show what a setting does while the player drags the slider. The full example is in
[native-packs.md](../native-packs.md#a-layer-that-shows-its-settings).

`uniform float menuHover_<NAME>` fades from 0 to 1 over a quarter second while the player hovers option `<NAME>` and
back when the pointer leaves it.

Layers are hidden while the player previews settings over the live world.

Working example: `api/example/menu/AvelExampleMenuStyle`.
