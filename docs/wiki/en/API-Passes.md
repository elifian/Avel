# API: Passes

Two ways to change the image as a whole:

- a pass in the pack's graph (`api.programControl()`) runs between the pack's own passes and sees all its targets (colortex, depth, shadows) and uniforms. It fits things that should live inside the pack: fog before its composite, a mask in a target the pack reads later;
- a post effect (`api.postEffects()`) runs on the finished frame, after the pack's `final` and before the GUI. It is for screen effects: vignettes, colour grading, damage, night vision, vanilla post chains.

When in doubt, a post effect is the safer choice: it does not depend on how the pack is built.

## Post effect

```java
AvelPostEffect frost = AvelPostEffect.shader("mymod:frost", id("shaders/post/frost.fsh"))
        .blending(AvelPostBlend.REPLACE)
        .withStrength(0.8f);

api.postEffects().add(AvelOverride.of(OWNER).fading(Duration.ofSeconds(1), Duration.ofSeconds(2)), frost);
// later
api.postEffects().remove(OWNER, "mymod:frost"); // fades out
```

The shader reads the image below as `avel_screen` and writes `gl_FragData[0]`; every pack uniform is available:

```glsl
#version 120

uniform sampler2D avel_screen;
uniform float frameTimeCounter;
uniform float mymod_Frost;

varying vec2 texcoord;

void main() {
    vec3 color = texture2D(avel_screen, texcoord).rgb;
    float edge = smoothstep(0.4, 1.0, length(texcoord - 0.5) * 1.4142);
    gl_FragData[0] = vec4(mix(color, vec3(0.8, 0.9, 1.0), edge * mymod_Frost), 1.0);
}
```

`mymod_Frost` here comes from the mod's `AvelUniformProvider` (see [API: Shaders](API-Shaders.md#uniforms-without-an-injection)).

- `blending`: `REPLACE` (default), `ADD`, `MULTIPLY`;
- `withStrength` multiplies the fade weight, 0..1;
- the order in the stack is by ascending override priority; vanilla's entity view effect (creeper, spider, enderman) sits at priority 0, so a priority below 0 runs before it and above 0 after it;
- `AvelPostEffect.postChain(id, ResourceLocation)` runs a vanilla post chain JSON, like `minecraft:shaders/post/creeper.json` or the mod's own;
- `api.postEffects().stack()` shows what ran in the last frame and in which order.

## A pass inside the pack

```java
AvelModPass vignette = AvelModPass.screen("mymod:low_health", id("shaders/low_health.fsh"));
api.programControl().insert(AvelOverride.of(OWNER), AvelPassPoint.stageEnd(AvelStage.FINAL), vignette);
```

Where a pass goes:

- `AvelPassPoint.before(stage, "composite2")` and `after(stage, "deferred1")`: next to a specific pack pass;
- `stageStart(stage)` and `stageEnd(stage)`: at the start or end of a stage (`SETUP`, `BEGIN`, `SHADOW`, `SHADOW_COMPUTE`, `PREPARE`, `GBUFFERS_OPAQUE`, `DEFERRED`, `GBUFFERS_TRANSLUCENT`, `COMPOSITE`, `FINAL` from `AvelStage`).

Pass names differ between packs: `api.passes()` returns the current pack's passes with their stages in execution order. Hard-code `composite2` only when you target one specific pack; otherwise use `stageStart` and `stageEnd`.

In an AvelSL pack a pass is addressed by its own name from the pack source. Its stage follows from what it draws: passes that draw the shadow view belong to `SHADOW`, scene draws to `GBUFFERS_OPAQUE` or `GBUFFERS_TRANSLUCENT`, and a fullscreen pass follows the pass before it: `PREPARE` before any draw, `SHADOW_COMPUTE` after the shadow draws, `DEFERRED` after opaque scene draws, `COMPOSITE` after translucent ones. The pass that writes the frame result is the only one in `FINAL`.

Pass kinds:

| Method | What it is |
| --- | --- |
| `screen(id, fragment)` | reads the current image as `avel_screen` and replaces it, written like a pack `final` program |
| `fullscreen(id, fragment, drawBuffers...)` | fragment shader over the whole screen, writes into `colortex` targets: output `i` goes to `drawBuffers[i]`; compiled like a pack composite, so every pack sampler and uniform is there |
| `compute(id, source, x, y, z)` | compute dispatch with a fixed group count |
| `computePerPixel(id, source, localX, localY)` | one invocation per pixel of the internal resolution; the local size must match the shader |
| `callback(id, context -> ...)` | mod Java code with raw GL: `AvelPassContext` gives the GL names of colortex (read and write, double-buffered, `flip` after writing), depthtex and the sky buffer, and builds a framebuffer |

`fullscreen` and `screen` can take their own vertex stage through `withVertex(source)`.

- a screen pass at an early stage can be overwritten by the pack's `final`; to see the finished frame it goes at `stageEnd(AvelStage.FINAL)`;
- several screen passes at one point form a chain, and each one reads the result of the previous;
- passes at one point run by descending priority, then by insertion order; reusing an id replaces the previous pass;
- a pass that fails to compile is switched off and reported, and the frame keeps rendering.

## Own targets

Blur chains, masks and feedback effects need buffers the pack does not have. `AvelModTarget` is a screen-sized texture that belongs to the mod (API version 1):

```java
static final AvelModTarget BRIGHT = AvelModTarget.of("mymod_bright", AvelModTarget.Format.RGBA16F).scaled(0.25f);
static final AvelModTarget BLURRED = AvelModTarget.of("mymod_blur", AvelModTarget.Format.RGBA16F).scaled(0.25f);

AvelModPass bright = AvelModPass.intoTargets("mymod:bright", brightSource, BRIGHT);
AvelModPass blur = AvelModPass.intoTargets("mymod:blur", blurSource, BLURRED);
AvelPostEffect glow = AvelPostEffect.shader("mymod:glow", id("shaders/post/glow_add.fsh"))
        .withPassesBefore(bright, blur);
api.postEffects().add(AvelOverride.of(OWNER), glow);
```

- `name` is the GLSL sampler name and must be unique across mods, so it is prefixed with the mod id. Every mod pass and every pack program can read it as `uniform sampler2D mymod_blur;`;
- `format`: `RGBA8`, `RGBA16F`, `RGBA32F`, `R16F`, `R32F`, `RG16F`;
- `scaled(s)` makes the target `s` times the pack's internal resolution, 0..1. `nearest()` turns off linear filtering;
- the target keeps its content between frames, so it can read its own last frame. It starts black after a resize or reload;
- `intoTargets(id, fragmentSource, targets...)` is a fullscreen pass where output `i` goes to `targets[i]`. All targets of one pass must have the same scale, and the pass is drawn at that size;
- `withPassesBefore(passes...)` runs these passes every frame right before the effect, in order. They see the image below the effect as `avel_screen`. Compute passes work there too. `intoTargets` passes can also be inserted into the pack's graph like any other pass.

Working example: `screen/AvelExampleSoftGlow` (quarter-resolution bright pass, two blur passes, additive effect).

## Switching off or replacing pack passes

```java
AvelProgramControl programs = api.programControl();
programs.setEnabled(AvelOverride.of(OWNER), "composite5", false);   // e.g. the pack's own motion blur
programs.replace(AvelOverride.of(OWNER), "final", AvelModPass.screen("mymod:final", id("shaders/final.fsh")));
```

- a disabled gbuffers program is replaced by its fallback, as in the pack's own fallback chain;
- a disabled `final` copies colortex0 to the screen;
- a disabled shadow pass keeps the previous shadow map;
- a screen pass that replaces `final` reads colortex0 as its input.

`programs.isEnabled(name)` tells whether a pass runs this frame after overrides, `clearProgram(owner, name)` and `removePass(owner, passId)` undo the changes.

Working examples: `api/example/screen/AvelExampleLowHealth` (screen pass and uniforms), `AvelExampleThermalVision` (screen pass reading what an entity injection wrote), `AvelExampleHeatHaze`.

See also: [API](API.md), [API: Shaders](API-Shaders.md), [API: Events](API-Events.md)
