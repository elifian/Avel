# Passes and post effects

Two ways to change the image as a whole:

- **a pass in the pack's graph** (`api.programControl()`) - runs between the pack's own passes, sees all its targets
  (colortex, depth, shadows) and uniforms. For things that should live "inside" the pack: your fog before its
  composite, a mask in a target the pack reads later;
- **a post effect** (`api.postEffects()`) - runs on the finished frame, after the pack's `final`, before the GUI.
  For screen effects: vignettes, colour grading, damage, night vision, vanilla post chains.

If in doubt, take a post effect: it doesn't depend on how the pack is built.

## Post effect

```java
LumenPostEffect frost = LumenPostEffect.shader("mymod:frost", id("shaders/post/frost.fsh"))
        .blending(LumenPostBlend.REPLACE)
        .withStrength(0.8f);

api.postEffects().add(LumenOverride.of(OWNER).fading(Duration.ofSeconds(1), Duration.ofSeconds(2)), frost);
// later
api.postEffects().remove(OWNER, "mymod:frost"); // fades out
```

The shader reads the image below as `lumen_screen` and writes `gl_FragData[0]`; every pack uniform is available:

```glsl
#version 120

uniform sampler2D lumen_screen;
uniform float frameTimeCounter;
uniform float mymod_Frost;

varying vec2 texcoord;

void main() {
    vec3 color = texture2D(lumen_screen, texcoord).rgb;
    float edge = smoothstep(0.4, 1.0, length(texcoord - 0.5) * 1.4142);
    gl_FragData[0] = vec4(mix(color, vec3(0.8, 0.9, 1.0), edge * mymod_Frost), 1.0);
}
```

`mymod_Frost` here comes from your `LumenUniformProvider` (see [shaders.md](shaders.md#uniforms-without-an-injection)).

- `blending`: `REPLACE` (default), `ADD`, `MULTIPLY`;
- `withStrength` multiplies the fade weight, 0..1;
- order in the stack is by ascending override priority; vanilla's entity view effect (creeper/spider/enderman) sits at
  priority 0, so priority below 0 runs before it, above after it;
- `LumenPostEffect.postChain(id, ResourceLocation)` runs a vanilla post chain JSON, like
  `minecraft:shaders/post/creeper.json` or your own;
- `api.postEffects().stack()` shows what ran in the last frame and in which order.

## A pass inside the pack

```java
LumenModPass vignette = LumenModPass.screen("mymod:low_health", id("shaders/low_health.fsh"));
api.programControl().insert(LumenOverride.of(OWNER), LumenPassPoint.stageEnd(LumenStage.FINAL), vignette);
```

Where to put it:

- `LumenPassPoint.before(stage, "composite2")` / `after(stage, "deferred1")` - next to a specific pack pass;
- `stageStart(stage)` / `stageEnd(stage)` - at the start or end of a stage (`SHADOW`, `PREPARE`, `DEFERRED`,
  `COMPOSITE`, `FINAL` and others from `LumenStage`).

Pass names differ between packs: `api.passes()` gives the current pack's passes with their stages in execution order.
Hard-coding `composite2` only makes sense if you target one specific pack, otherwise use `stageStart`/`stageEnd`.

Pass kinds:

| Method | What it is |
| --- | --- |
| `screen(id, fragment)` | reads the current image as `lumen_screen` and replaces it, written like a pack `final` program |
| `fullscreen(id, fragment, drawBuffers...)` | fragment shader over the whole screen, writes into `colortex` targets: output `i` goes to `drawBuffers[i]`; compiled like a pack composite, so every pack sampler and uniform is there |
| `compute(id, source, x, y, z)` | compute dispatch with a fixed group count |
| `computePerPixel(id, source, localX, localY)` | one invocation per pixel of the internal resolution; local size must match the shader |
| `callback(id, context -> ...)` | your Java code with raw GL: `LumenPassContext` gives the GL names of colortex (read/write, double-buffered, `flip` after writing), depthtex, the sky buffer and builds a framebuffer for you |

`fullscreen` and `screen` can take their own vertex stage through `withVertex(source)`.

A few things to know:

- a screen pass at an early stage can be overwritten by the pack's `final`; to see the finished frame put it at
  `stageEnd(LumenStage.FINAL)`;
- several screen passes at one point form a chain, each one reads the result of the previous;
- passes at one point run by descending priority, then by insertion order; reusing an id replaces your previous pass;
- a pass that fails to compile is switched off and reported, the frame keeps rendering.

## Your own targets

Blur chains, masks, feedback effects need buffers the pack doesn't have. `LumenModTarget` is a screen-sized texture
that belongs to your mod (API version 1):

```java
static final LumenModTarget BRIGHT = LumenModTarget.of("mymod_bright", LumenModTarget.Format.RGBA16F).scaled(0.25f);
static final LumenModTarget BLURRED = LumenModTarget.of("mymod_blur", LumenModTarget.Format.RGBA16F).scaled(0.25f);

LumenModPass bright = LumenModPass.intoTargets("mymod:bright", brightSource, BRIGHT);
LumenModPass blur = LumenModPass.intoTargets("mymod:blur", blurSource, BLURRED);
LumenPostEffect glow = LumenPostEffect.shader("mymod:glow", id("shaders/post/glow_add.fsh"))
        .withPassesBefore(bright, blur);
api.postEffects().add(LumenOverride.of(OWNER), glow);
```

- `name` is the GLSL sampler name, so it must be unique across mods: prefix it with your mod id. Every mod pass and
  every pack program can read it as `uniform sampler2D mymod_blur;`;
- `format`: `RGBA8`, `RGBA16F`, `RGBA32F`, `R16F`, `R32F`, `RG16F`;
- `scaled(s)` makes it `s` times the pack's internal resolution, 0..1. `nearest()` turns off linear filtering;
- it keeps its content between frames, so it can read its own last frame. It starts black after a resize or reload;
- `intoTargets(id, fragmentSource, targets...)` is a fullscreen pass where output `i` goes to `targets[i]`. All
  targets of one pass must have the same scale, the pass is drawn at that size;
- `withPassesBefore(passes...)` runs these passes every frame right before the effect, in order. They see the image
  below the effect as `lumen_screen`. Compute passes work there too. You can also `insert` `intoTargets` passes into
  the pack's graph like any other pass.

Working example: `screen/LumenExampleSoftGlow` (quarter-res bright pass, two blur passes, additive effect).

## Switching off or replacing pack passes

```java
LumenProgramControl programs = api.programControl();
programs.setEnabled(LumenOverride.of(OWNER), "composite5", false);   // e.g. the pack's own motion blur
programs.replace(LumenOverride.of(OWNER), "final", LumenModPass.screen("mymod:final", id("shaders/final.fsh")));
```

- a disabled gbuffers program falls back like the pack's own fallback chain;
- a disabled `final` just copies colortex0 to the screen;
- a disabled shadow pass keeps the previous shadow map;
- a screen pass that replaces `final` reads colortex0 as its input.

`programs.isEnabled(name)` tells you whether a pass runs this frame after overrides, `clearProgram(owner, name)` and
`removePass(owner, passId)` undo your changes.

Working examples: `api/example/screen/LumenExampleLowHealth` (screen pass + uniforms),
`LumenExampleThermalVision` (screen pass reading what an entity injection wrote), `LumenExampleHeatHaze`.
