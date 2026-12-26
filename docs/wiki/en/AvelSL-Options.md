# AvelSL: Options

Options, the live options the host passes every frame, the `world` and `shadow` settings, and the menu a pack lays out for its options: screens, profiles, texts, colours and layers.

## Options and live options

```avelsl
option bool BLOOM = true;
option int SHADOW_RESOLUTION = 2048 values(1024, 2048, 4096);
option float EXPOSURE = 1.0 range(0.25, 4.0, 0.25) slider;
option live bool VIGNETTE = true;
```

An option has a scalar type (`bool`, `int`, `uint` or `float`) and a literal default. `values(a, b, ...)` lists the allowed values. `range(min, max, step)` builds the same kind of list by steps; all three arguments are required, the step is above zero and the maximum is not below the minimum. The default must be one of the values. A `bool` option is a toggle and takes none of these attributes. A list holds at most 1000 values, with no repeats. Two more attributes affect the menu:

- `slider` shows the values as a slider; not for `bool`.
- `role(name)` tells the host what the option means, and the host fits its own settings to it: `shadows`, `shadow_resolution`, `shadow_distance`, `sun_path_rotation`, `ambient_occlusion`, `volumetric_light`, `bloom`, `depth_of_field`, `motion_blur`, `reflections`, `clouds` or `anti_aliasing`. Each role goes to one option only.

Any other attribute is an error: "unknown option attribute tooltip; options take values, range, slider and role".

A plain option goes into the program as a constant. When the pack loads, `if (BLOOM)` is folded: the false branch never reaches GLSL and is not compiled. Changing a plain option relinks the programs that read it, and a pass with `when(BLOOM)` leaves the frame while the option is `false`.

The host passes the value of a `live` option every frame, and shaders get it as a uniform. So `if (VIGNETTE)` stays a branch in the shader, and changing the value relinks nothing. Where a decision is made at load, a live option has limits:

- `when(...)` on a fullscreen or compute pass may use live bool options through `&&`, `||` and `!` only. Any other use is an error: "when(...) of pass X still depends on a live option here; a pass switches at runtime only through &&, || and ! over live bool options".
- `when(...)` on a scene pass is folded at load with the current values of the live options and holds until the next load. A scene pass switched off this way leaves its geometry to `draws(default)`.
- The size of a target or image cannot depend on a live option: "the size of X depends on a live option; sizes change only when the pack reloads".
- Option names are unique across the pack: two modules cannot both declare `EXPOSURE`.
- When a `world` or `shadow` key or the `when(...)` of a scene pass names a live option, changing that option reloads the pack.

In every other case a live option changes without a pack reload, and the new value reaches the next frame.

Screens, profiles and the texts of the menu are declared under [The menu](#the-menu).

## World and shadow settings

`world`, `shadow` and `menu` blocks hold `key = value;` lines. A value is a literal or the name of an option. Each key can be set once per pack, and an unknown key is an error ("is set twice", "unknown setting").

| Block | Keys |
|---|---|
| `world` | `sun`, `moon`, `stars`, `sky`, `weather`, `weatherParticles`, `dynamicHandLight`, `vignette`, `underwaterOverlay`, `separateAo`, `oldLighting`, `separateEntityDraws` (bool), `clouds` (`off`, `fast`, `fancy`), `sunPathRotation` (float, degrees) |
| `shadow` | `resolution`, `distance`, `renderDistanceMul`, `entityDistanceMul`, `distortion`, `hardwareFiltering`, `terrain`, `translucent`, `entities`, `player`, `blockEntities`, `distant` |
| `menu` | menu colours, strings `"#RRGGBB"` or `"#AARRGGBB"` (see [Menu colours](#menu-colours)) |

## The menu

The shader options screen shows a pack's options, and the pack lays that screen out itself.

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

### Screens

`screen NAME [columns(n)] { item, ... }` is one page of the menu. The items are:

| Item | Shows |
|---|---|
| `OPTION` | the row of an option |
| `SCREEN` | a button that opens another screen |
| `profile` | the profile switch |
| `empty` | a gap |
| `others` | every option not listed on any screen, in declaration order |

Once the pack has any screen, it needs a screen named `main`: the menu opens there. Each name is an option or a screen; an option appears at most once on a screen. A screen that `main` cannot reach and an option on no reachable screen give warnings, not errors ("screen ORPHAN cannot be reached from main", "option LOST is on no screen reached from main, so players cannot change it").

### Profiles

`profile NAME [: PARENT] { OPTION = value; }` is a preset. A profile starts from its parent's values and overrides the ones it lists. A value must be allowed by its option (a `bool` takes `true` or `false`), and the parent chain cannot loop. The `profile` item on a screen switches between the profiles of the pack.

### Texts

`text LANGUAGE { key = "string"; }` holds the texts players see, one block per language (`en_us`, `ru_ru`, ...). Keys:

| Key | Names |
|---|---|
| `option.X`, `option.X.comment` | an option and its tooltip |
| `value.X.<value>` | one value of option X, like `value.GLOW.0.5` |
| `prefix.X`, `suffix.X` | text before and after the value of X |
| `screen.S`, `screen.S.comment` | a screen and its tooltip |
| `profile.P`, `profile.P.comment` | a profile and its tooltip |
| `profile.comment` | the tooltip of the profile switch |

### Menu colours

`menu { name = "#RRGGBB"; }` sets the palette. The names are `accent`, `accentLight`, `accentDark`, `text`, `muted`, `error`, `row`, `header`, `hover`, `highlight`, `focus`, `title`, `tooltip`, `scrollTrack` and `scrollThumb`.

### Layers

A layer is a full-screen picture drawn under the menu or over it.

| Attribute | Meaning |
|---|---|
| `{ body }` | a fragment shader that writes `screen.color` |
| `color("#RRGGBB")` or `color(top, bottom)` | a flat colour or a gradient; `"#AARRGGBB"` adds alpha |
| `texture("path")` | a picture of the pack |
| `fit(stretch \| cover \| tile)` | how the picture fills the screen; texture layers only |
| `place(background \| overlay)` | below or above the menu (default `background`) |
| `blend(alpha \| add \| multiply)` | how it composes |
| `opacity(0..1)` | opacity |
| `pages(SCREEN, ...)` | show only on these screens; each must be a declared screen |

A layer has exactly one of a body, `color` and `texture`. Layers draw bottom to top in the order of their imports and declarations, and layer names are unique across the pack.

Layer shader built-ins: `screen.uv`, `screen.color`, `fragment.coord`, `menu.time` (seconds), `menu.resolution`, `menu.mouse` (pixels) and `menu.accent` (`vec4`). `hover.NAME` is a `float` that fades from 0 to 1 while the cursor is over the row of option `NAME`; it exists for each option the module sees. Layers may call functions of the pack and read options.

See also: [AvelSL](AvelSL.md), [AvelSL: Passes](AvelSL-Passes.md), [AvelSL: Resources](AvelSL-Resources.md), [Native Packs](Native-Packs.md)
