# API: шейдеры

Инъекция - кусок GLSL мода, который Avel вставляет в каждую программу пака из выбранных семейств (ландшафт, вода, сущности и другие). Пак о ней ничего не знает, а моду не нужен код пака: он пользуется фиксированными переменными `avel_*`, а Avel переводит их в то, что делает конкретный пак.

GLSL лежит в файлах в ресурсах мода (`assets/<namespace>/...`); строки через `hookSource` и `declarationSource` годятся только для коротких вставок.

## Минимум

Каустика на ландшафте и воде, пока камера под водой (это `AvelExampleUnderwaterCaustics`):

```java
AvelShaderInjection caustics = AvelShaderInjection.builder("mymod_caustics")
        .uniformFloat("Strength", () -> strength)
        .varying("mymod_caustics_worldPosition", AvelVaryingType.VEC3)
        .declarations(id("shaders/caustics_functions.glsl"))
        .hook(AvelShaderHook.VERTEX_BEFORE, id("shaders/caustics_vertex.glsl"))
        .hook(AvelShaderHook.FRAGMENT_AFTER, id("shaders/caustics_fragment.glsl"))
        .build();

api.registerUniformProvider(caustics.uniformProvider());
api.registerInjectionProvider(new AvelInjectionProvider() {
    @Override
    public String id() {
        return "mymod:caustics";
    }

    @Override
    public Set<AvelProgramFamily> families() {
        return Set.of(AvelProgramFamily.TERRAIN, AvelProgramFamily.WATER);
    }

    @Override
    public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
        return isShadowPass ? AvelShaderInjection.none() : caustics;
    }
});
```

В `caustics_vertex.glsl` только операторы, без `main`:

```glsl
mymod_caustics_worldPosition = avel_position + cameraPosition;
```

`caustics_fragment.glsl`:

```glsl
if (isEyeInWater == 1) {
    float glint = mymod_caustics_light(mymod_caustics_worldPosition, frameTimeCounter);
    avel_gcolor.rgb *= 1.0 + glint * mymod_caustics_Strength;
}
```

В `caustics_functions.glsl` лежат `mymod_caustics_light(...)` и константы. Стандартные uniform пака (`cameraPosition`, `frameTimeCounter`, `isEyeInWater`, матрицы и остальные) доступны как обычно.

Правила:

- uniform инъекции появляются только после `api.registerUniformProvider(injection.uniformProvider())`;
- `uniformFloat("Strength", ...)` превращается в `uniform float <modId>_Strength`, здесь `mymod_caustics_Strength`;
- всё получает префикс с id мода (функции, константы, `varying`), иначе возникает конфликт с собственными именами пака;
- регистрация и снятие провайдера с регистрации пересобирают программы пака в фоне. Провайдер регистрируют один раз при запуске, а эффект переключают через uniform или `activeWhile`, а не повторной регистрацией.

## Хуки

| Хук | Где | Что доступно |
| --- | --- | --- |
| `VERTEX_BEFORE` | вершинная стадия, до пака | `inout vec3 avel_position` (пространство модели, относительно камеры), `avel_color`, `avel_uv0`, `avel_uv2` (карта освещения, нормированная), `avel_normal`; только для чтения `ivec2 avel_entity` (`x` - id блока в паке) и `vec2 avel_midTexCoord` |
| `VERTEX_AFTER` | вершинная стадия, после пака | `inout vec4 gl_Position` |
| `FRAGMENT_BEFORE` | фрагментная стадия, до пака | `inout vec4 avel_albedo`, только с `.replaceAlbedo()` |
| `SURFACE` | фрагментная стадия программ gbuffers, после пака | `inout AvelSurface avel_surface` |
| `FRAGMENT_AFTER` | фрагментная стадия, после пака | `inout vec4 avel_out_N` для каждого выхода пака, `avel_gcolor` для выхода в colortex0 (в нативном паке это цель, объявленная как `surface(color)`) |

Хук, который обращается к `avel_out_N` или `avel_gcolor`, не записываемым программой, пропускается. Нативные паки (AvelSL) выполняют хуки только на OpenGL (то есть никогда на 26.3, где только Vulkan), а фрагментные хуки и `SURFACE` только в проходах ровно из вершинной и фрагментной точек входа; см. [Нативные паки](Native-Packs.md).

Частые случаи:

- движение вершин (ветер, волны): `VERTEX_BEFORE` меняет `avel_position`. Инъекция возвращается и для `isShadowPass == true`, иначе тень стоит на месте, пока растение движется (см. `AvelExampleWindSway`);
- верхние вершины растения: `avel_uv0.y < avel_midTexCoord.y`;
- блоки мода по id: `avel_entity.x == <id>`, id берётся из `api.materials().blockStateId(state)`. `AvelExampleBlockIds.glslCondition(...)` превращает список состояний в готовое условие `#define`;
- подмена цвета текстуры до того, как его увидит пак: `.replaceAlbedo()` и `FRAGMENT_BEFORE`.

## SURFACE: один хук для любого пака

Паки хранят G-buffer как хотят: нормали в одной цели, specular в другой, свечение где-то ещё или нигде. `SURFACE` даёт `avel_surface` с именованными полями и кодирует любые изменения обратно в формат этого пака.

```glsl
struct AvelSurface {
    vec4 albedo;     // what the pack wrote as albedo
    vec3 normal;     // world space
    vec4 specular;
    float emission;
    int materialId;  // pack id of the block / entity / item
    vec2 lightmap;
    vec4 baseColor;  // texture colour times vertex tint, before the pack touched it
    vec3 position;   // camera-relative, world orientation (add cameraPosition for world space)
};
```

Светящиеся вкрапления руды (`AvelExampleGlowingOres`):

```glsl
if (mymod_ores_isOre != 0) {
    float glow = mymod_ores_mineralWeight(avel_surface.baseColor.rgb) * mymod_ores_Strength;
    avel_surface.emission = max(avel_surface.emission, glow);
}
```

Не в каждом паке есть каждое поле. `api.gbuffer().describe()` сообщает, что есть в этом паке, например может ли он вообще хранить свечение:

```java
AvelGbufferLayout layout = api.gbuffer().describe();
boolean hasEmission = layout.isForwardLit() || layout.channel(AvelSurfaceField.EMISSION) != null;
```

Если не может, вместо этого осветляют `avel_surface.albedo`. `SURFACE` пропускается в программах теней, неба и полноэкранных, а также в программах со стадией геометрии. В нативном паке поля берутся из целей, в которые пишет проход и которые объявлены с `surface(...)`; поле, которого нет ни в одной записываемой цели, сохраняет значение по умолчанию и не записывается.

## Включение и выключение эффекта

`activeWhile` заранее компилирует оба варианта и выбирает один каждый кадр, поэтому выключенный эффект ничего не стоит и не требует перезагрузки:

```java
AvelShaderInjection.builder("mymod_frost")
        .activeWhile(() -> frostLevel > 0.0f)
        ...
```

## Билдер вкратце

| Метод | Что делает |
| --- | --- |
| `hook(hook, file)` / `hookSource(hook, glsl)` | выполняет файл или строку операторов в хуке |
| `declarations(file)` / `declarationSource(glsl)` | функции и константы верхнего уровня, должны компилироваться в каждой стадии |
| `define(name[, value])` | `#define` перед объявлениями |
| `varying(name, type)` | значение из вершинных хуков во фрагментные (целочисленные типы идут как `flat`) |
| `uniformFloat/Int/Vec2/Vec3/Vec4/Mat4(name, supplier)` | `uniform <type> <modId>_<name>`, читается каждый кадр |
| `sampler(name, textureId)` / `samplerBuffer(name, textureId)` | текстура или буферная текстура мода, 0 ничего не привязывает |
| `beforeUniformUpdate(runnable)` | выполняется раз в кадр перед чтением uniform, для значений, считаемых вместе |
| `replaceAlbedo()` | чтения основной текстуры в паке идут через `avel_albedo` |
| `activeWhile(condition)` | см. выше |

В файле объявлений можно также объявить `uniform sampler2D avel_shaderTextureN`: это текстура шейдера `N` из `RenderSystem` для текущей отрисовки.

Программы со стадией геометрии пропускают инъекции с `varying`, потому что Avel не может провести их через эту стадию. Проходы нативных паков, кроме обычной пары вершинной и фрагментной стадий, их тоже пропускают.

## Uniform без инъекции

Для значений, нужных только в собственных проходах мода, или когда пак должен читать данные мода, есть `AvelUniformProvider`. Его видит каждая программа пака:

```java
api.registerUniformProvider(new AvelUniformProvider() {
    @Override
    public String id() {
        return "mymod";
    }

    @Override
    public void declare(Declarations declarations) {
        declarations.floatValue("Danger");
        declarations.vec3("PortalCenter");
    }

    @Override
    public void update(Writer writer, float partialTick) {
        writer.floatValue("Danger", danger());
        writer.vec3("PortalCenter", portalCenter);
    }
});
```

В GLSL это `mymod_Danger` и `mymod_PortalCenter`. `prefix()` меняет префикс; пустой публикует имена, которых какой-нибудь пак уже ждёт (например, контракт шейдеров другого мода). Кроме `floatValue`, `intValue`, `vec2`, `vec3`, `vec4` и `mat4`, у `Declarations` есть `sampler2D` и `samplerBuffer`, а `Writer.sampler(name, textureId)` привязывает текстуру.

## Свой шейдер для каждого ShaderInstance

`AvelProgramProvider.injection(shader)` возвращает инъекцию для одного конкретного `ShaderInstance` мода, поверх инъекций семейства. Каждый раз нужно возвращать один и тот же экземпляр; его `uniformProvider()` регистрируется один раз.

## Core-шейдеры в AvelSL

Мод может поставлять core-шейдер как `assets/<modid>/shaders/core/<name>.avsl` вместо `.json`, `.vsh` и `.fsh`. Без пака он работает как обычный ванильный шейдер; с паком Avel встраивает его в программу пака для его семейства. `api.coreShaders()` строит для него типы рендера (`renderType(id)...build()`, на всех версиях) и задаёт его uniform по имени (`uniforms(id).set("Tint", r, g, b)`) с раскладкой std140, прочитанной из файла. См. [AvelSL: core-шейдеры](AvelSL-Core-Shaders.md).

См. также: [API](API.md), [API: проходы](API-Passes.md), [API: поддержка модов](API-Mod-Support.md), [AvelSL: core-шейдеры](AvelSL-Core-Shaders.md)
