# API: проходы

Есть два способа изменить изображение целиком:

- проход в графе пака (`api.programControl()`) выполняется между собственными проходами пака и видит все его цели (colortex, глубину, тени) и uniform. Он годится для того, что должно жить внутри пака: туман перед его composite, маска в цели, которую пак прочитает позже;
- постэффект (`api.postEffects()`) выполняется на готовом кадре, после `final` пака и до GUI. Это место для экранных эффектов: виньеток, цветокоррекции, урона, ночного зрения, ванильных цепочек постобработки.

Когда есть сомнения, надёжнее постэффект: он не зависит от устройства пака.

## Постэффект

```java
AvelPostEffect frost = AvelPostEffect.shader("mymod:frost", id("shaders/post/frost.fsh"))
        .blending(AvelPostBlend.REPLACE)
        .withStrength(0.8f);

api.postEffects().add(AvelOverride.of(OWNER).fading(Duration.ofSeconds(1), Duration.ofSeconds(2)), frost);
// later
api.postEffects().remove(OWNER, "mymod:frost"); // fades out
```

Шейдер читает изображение ниже как `avel_screen` и пишет в `gl_FragData[0]`; доступны все uniform пака:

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

`mymod_Frost` здесь приходит из `AvelUniformProvider` мода (см. [API: шейдеры](API-Shaders.md#uniform-без-инъекции)).

- `blending`: `REPLACE` (по умолчанию), `ADD`, `MULTIPLY`;
- `withStrength` умножает вес перехода, 0..1;
- порядок в стеке идёт по возрастанию приоритета переопределения; ванильный эффект взгляда сущности (крипер, паук, эндермен) стоит на приоритете 0, поэтому приоритет ниже 0 выполняется до него, выше 0 после;
- `AvelPostEffect.postChain(id, ResourceLocation)` запускает JSON ванильной цепочки постобработки, например `minecraft:shaders/post/creeper.json` или собственный;
- `api.postEffects().stack()` показывает, что выполнялось в прошлом кадре и в каком порядке.

## Проход внутри пака

```java
AvelModPass vignette = AvelModPass.screen("mymod:low_health", id("shaders/low_health.fsh"));
api.programControl().insert(AvelOverride.of(OWNER), AvelPassPoint.stageEnd(AvelStage.FINAL), vignette);
```

Куда ставится проход:

- `AvelPassPoint.before(stage, "composite2")` и `after(stage, "deferred1")`: рядом с конкретным проходом пака;
- `stageStart(stage)` и `stageEnd(stage)`: в начало или конец стадии (`SETUP`, `BEGIN`, `SHADOW`, `SHADOW_COMPUTE`, `PREPARE`, `GBUFFERS_OPAQUE`, `DEFERRED`, `GBUFFERS_TRANSLUCENT`, `COMPOSITE`, `FINAL` из `AvelStage`).

Названия проходов различаются между паками: `api.passes()` возвращает проходы текущего пака с их стадиями в порядке выполнения. `composite2` стоит прописывать жёстко, только если цель - один конкретный пак; иначе нужны `stageStart` и `stageEnd`.

В паке AvelSL проход указывают его собственным именем из исходника пака. Его стадия следует из того, что он рисует: проходы теневого вида относятся к `SHADOW`, отрисовка сцены к `GBUFFERS_OPAQUE` или `GBUFFERS_TRANSLUCENT`, а полноэкранный проход следует за предыдущим: `PREPARE` до любой отрисовки, `SHADOW_COMPUTE` после отрисовки теней, `DEFERRED` после непрозрачной отрисовки сцены, `COMPOSITE` после прозрачной. Проход, записывающий результат кадра, единственный в `FINAL`.

Виды проходов:

| Метод | Что это |
| --- | --- |
| `screen(id, fragment)` | читает текущее изображение как `avel_screen` и заменяет его, пишется как программа `final` пака |
| `fullscreen(id, fragment, drawBuffers...)` | фрагментный шейдер на весь экран, пишет в цели `colortex`: выход `i` идёт в `drawBuffers[i]`; компилируется как composite пака, поэтому доступны все сэмплеры и uniform пака |
| `compute(id, source, x, y, z)` | запуск compute с фиксированным числом групп |
| `computePerPixel(id, source, localX, localY)` | один вызов на пиксель внутреннего разрешения; локальный размер должен совпадать с шейдером |
| `callback(id, context -> ...)` | Java-код мода с сырым GL: `AvelPassContext` даёт GL-имена colortex (чтение и запись, двойная буферизация, `flip` после записи), depthtex и буфера неба и строит framebuffer |

`fullscreen` и `screen` могут получить собственную вершинную стадию через `withVertex(source)`.

- экранный проход на ранней стадии может быть перезаписан `final` пака; чтобы увидеть готовый кадр, его ставят на `stageEnd(AvelStage.FINAL)`;
- несколько экранных проходов в одной точке образуют цепочку, каждый читает результат предыдущего;
- проходы в одной точке выполняются по убыванию приоритета, затем по порядку вставки; повторное использование id заменяет прежний проход;
- проход, который не скомпилировался, отключается и попадает в отчёт, а кадр продолжает рисоваться.

## Собственные цели

Цепочкам размытия, маскам и эффектам с обратной связью нужны буферы, которых у пака нет. `AvelModTarget` - текстура размером с экран, принадлежащая моду (версия API 1):

```java
static final AvelModTarget BRIGHT = AvelModTarget.of("mymod_bright", AvelModTarget.Format.RGBA16F).scaled(0.25f);
static final AvelModTarget BLURRED = AvelModTarget.of("mymod_blur", AvelModTarget.Format.RGBA16F).scaled(0.25f);

AvelModPass bright = AvelModPass.intoTargets("mymod:bright", brightSource, BRIGHT);
AvelModPass blur = AvelModPass.intoTargets("mymod:blur", blurSource, BLURRED);
AvelPostEffect glow = AvelPostEffect.shader("mymod:glow", id("shaders/post/glow_add.fsh"))
        .withPassesBefore(bright, blur);
api.postEffects().add(AvelOverride.of(OWNER), glow);
```

- `name` - имя сэмплера в GLSL, оно должно быть уникальным среди модов, поэтому к нему добавляется id мода. Каждый проход мода и каждая программа пака читают его как `uniform sampler2D mymod_blur;`;
- `format`: `RGBA8`, `RGBA16F`, `RGBA32F`, `R16F`, `R32F`, `RG16F`;
- `scaled(s)` делает цель в `s` раз от внутреннего разрешения пака, 0..1. `nearest()` отключает линейную фильтрацию;
- цель хранит содержимое между кадрами, поэтому может читать собственный прошлый кадр. После изменения размера или перезагрузки она начинается чёрной;
- `intoTargets(id, fragmentSource, targets...)` - полноэкранный проход, где выход `i` идёт в `targets[i]`. Все цели одного прохода должны иметь один масштаб, проход рисуется в этом размере;
- `withPassesBefore(passes...)` выполняет эти проходы каждый кадр прямо перед эффектом, по порядку. Они видят изображение под эффектом как `avel_screen`. Compute-проходы тоже работают. Проходы `intoTargets` можно также вставлять в граф пака, как любые другие.

Рабочий пример: `screen/AvelExampleSoftGlow` (яркий проход в четверть разрешения, два прохода размытия, аддитивный эффект).

## Отключение и замена проходов пака

```java
AvelProgramControl programs = api.programControl();
programs.setEnabled(AvelOverride.of(OWNER), "composite5", false);   // e.g. the pack's own motion blur
programs.replace(AvelOverride.of(OWNER), "final", AvelModPass.screen("mymod:final", id("shaders/final.fsh")));
```

- вместо отключённой программы gbuffers работает запасная, как в собственной цепочке запасных программ пака;
- отключённый `final` копирует colortex0 на экран;
- отключённый проход теней сохраняет прежнюю карту теней;
- экранный проход, заменяющий `final`, читает colortex0 как вход.

`programs.isEnabled(name)` сообщает, выполняется ли проход в этом кадре после переопределений, `clearProgram(owner, name)` и `removePass(owner, passId)` отменяют изменения.

Рабочие примеры: `api/example/screen/AvelExampleLowHealth` (экранный проход и uniform), `AvelExampleThermalVision` (экранный проход, читающий то, что записала инъекция сущностей), `AvelExampleHeatHaze`.

См. также: [API](API.md), [API: шейдеры](API-Shaders.md), [API: события](API-Events.md)
