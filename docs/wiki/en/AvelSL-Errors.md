# AvelSL: Errors

A message is one line, `line: text`, preceded by the module's name, and it says how to fix the problem. The examples below produce exactly the text shown.

## Preprocessor lines and raw blocks

```avelsl error
#define BLOOM 1
raw {
}
```

```text
1: AvelSL has no preprocessor: test an option with if, declare constants with const and import files with import
2: raw blocks are gone: declare host resources in the prelude and write shader code in AvelSL
```

## GLSL declarations AvelSL does not have

```avelsl error
float strength = 1.0;
in vec2 texcoord;
```

```text
1: top-level variables do not exist in AvelSL: use const for a constant, a local inside a function, or a buffer for shared state
2: 'in' declarations do not exist in AvelSL: use out in a stage block for interpolants and target, image, texture or uniform for resources
```

## GLSL built-ins and Iris pass names

```avelsl error
pass composite.bloom {
    fragment { sceneTex = vec4(1.0); }
}
pass haze {
    fragment { sceneTex = gl_FragColor; }
}
```

```text
1: a pass name is one word; Iris slot names like composite.bloom are gone, the pass order is the order of the pass blocks
5: gl_FragColor does not exist in AvelSL; use position, fragment.coord, compute.id and the other stage built-ins
```

## Targets and history

```avelsl error
pass early draws(sky) {
    vertex {
        sceneTex = vec4(1.0);
    }
}

pass again {
    fragment {
        previous(historyTex) = vec4(1.0);
    }
}
```

```text
3: target sceneTex is written only in fragment blocks of passes; sample it with texture(sceneTex, uv)
9: previous(...) is last frame's contents and read-only; write the target itself
```

## Flags and recursion

```avelsl error
float up(float x) {
    return down(x);
}

float down(float x) {
    return up(x);
}

bool spectating() {
    return isSpectator == 1;
}
```

```text
1: recursion is not allowed in shaders: up(float) -> down(float) -> up(float)
10: no operator == for bool and int
```

## Options and layers

```avelsl error
option int A = 3 values(1, 2, 4);
option int C = 1;
option bool E = true slider;
layer f color("#000000") pages(NOWHERE);
```

```text
1: the default 3 of option A is not one of its values
2: option C needs values(...) or range(minimum, maximum, step)
3: bool option E is a toggle and takes no slider
4: layer f shows on page NOWHERE, which is not a screen
```

## Passes and targets

```avelsl error
target a : RGBA8 when(true);
target b : RGBA8 scale(0.5, 0.5) size(4, 4);
target c : RGBA8 shadow size(4, 4);
target d : RGBA8 keep clear(fog);
target g : RGBA8 shadow output;
```

```text
1: when(...) on a target picks the scale(...) or size(...) right before it
2: size(...) after a size without when(...) is never used
2: target b takes scale(...) or size(...), not both
3: shadow target c has the size of the shadow map and takes no scale(...) or size(...)
4: target d cannot both keep last frame's contents and clear them
5: shadow target g cannot be the frame output
```

```avelsl error
target a : RGBA8 surface(gloss);
target b : RGBA8 shadow surface(color);
target c : R8 surface(normal);
target d : RG8 surface(lightmap: rb);
target e : RGBA8UI surface(color);
target f : RGBA8 surface();
target g : RGBA8 surface(lightmap: rr);
target h : RGBA8 surface(normal, material: b);
```

```text
1: unknown surface field gloss; fields are color, gamma_color, albedo, normal, lightmap, material, emission and specular
2: shadow target b holds the shadow map and takes no surface(...)
3: surface field normal takes 3 component(s), not 1
4: surface field lightmap names component b, but format RG8 of target d has only rg
5: target e has the integer format RGBA8UI and cannot hold surface(...); a surface is stored in float or normalized components
6: surface(...) on target f names no field; fields are color, gamma_color, albedo, normal, lightmap, material, emission and specular
7: components rr of surface field lightmap must be distinct letters of rgba
8: surface fields normal and material both store component b of target h
```

```avelsl error
pass a draws(terrain_solid) frobnicate(1) {
    vertex { position = vertex.position; }
    fragment { sceneTex = vec4(1.0); }
}
pass b draws(sky, default) {
    vertex { position = vertex.position; }
    fragment { sceneTex = vec4(1.0); }
}
pass d {
    vertex { position = vertex.position; }
    fragment { sceneTex = vec4(1.0); }
}
pass e draws(sky) {
    fragment { sceneTex = vec4(1.0); }
}
pass g {
    compute(8) { }
}
pass i view(side) depth(sometimes) draws(sky) {
    vertex { position = vertex.position; }
    fragment { sceneTex = vec4(1.0); }
}
```

```text
1: unknown pass attribute frobnicate; passes take when, draws, view, depth, blend, mipmaps, groups, scale and once
5: draws(default) takes every class no other pass draws and lists nothing else
9: pass d has a vertex block but draws nothing; name its geometry with draws(...)
13: pass e is a fullscreen pass (it has no vertex block) and takes no draws(...)
16: compute pass g needs groups(...) or scale(...)
19: view takes main or shadow
19: depth takes off, or a test (never, less, equal, less_equal, greater, not_equal, greater_equal, always) optionally followed by readonly
```

See also: [AvelSL](AvelSL.md), [AvelSL: Stages](AvelSL-Stages.md), [AvelSL: Passes](AvelSL-Passes.md), [AvelSL: Levels and Limits](AvelSL-Levels-and-Limits.md)
