# API

Другие моды работают с Avel через `dev.elifian.avel.common.api.AvelApi`. Через него мод подгоняет себя под шейдерпаки Avel или меняет картинку: небо, туман, дополнительные проходы, светящиеся блоки, собственную геометрию. Сам пак при этом не трогается: моду хватит Java и нескольких файлов GLSL в ресурсах.

Весь API лежит в `dev.elifian.avel.common.api`, у каждого класса есть Javadoc. Эти страницы говорят, что и когда использовать, а точный контракт метода описан в его Javadoc.

## Страницы

| Страница | О чём |
| --- | --- |
| [API: поддержка модов](API-Mod-Support.md) | Список для совместимости мода с паками: блоки, типы рендера, свечение, жидкости, корабли, LOD |
| [API: сцена](API-Scene.md) | Небо, туман, солнце и луна, погода, карта освещения, модовые измерения |
| [API: шейдеры](API-Shaders.md) | GLSL мода внутри программ пака: инъекции, хуки, uniform, G-buffer |
| [API: проходы](API-Passes.md) | Проходы мода в графе пака и постэффекты поверх кадра |
| [API: объекты](API-Objects.md) | Динамические источники света, декали, свечение и обводка сущностей, частицы, тени |
| [API: геометрия](API-Geometry.md) | Геометрия мода в конвейере пака, руки, дополнительные камеры |
| [API: история кадров](API-Temporal.md) | Шлейфы: векторы движения для геометрии мода, отказ от истории кадров и её сброс |
| [API: события](API-Events.md) | События кадра и пака, настройки пака из кода |
| [API: меню](API-Menu.md) | Оформление меню Avel из мода или пака |
| [API: настройки](API-Settings.md) | Страницы мода на экране настроек Avel |

## Подключение

Avel работает только на клиенте: 1.20.1 (Fabric и Forge), 1.21.1 (Fabric и NeoForge) и 26.3 (Fabric и NeoForge, бета, только Vulkan); построен на ChaosLib. На 1.20.1 Flywheel не поддерживается; на 26.3 не поддерживаются ещё и Veil, Sable, Figura и Lodestone.

Если Avel для мода необязателен, а так обычно и бывает, весь код API нужно держать в отдельном классе и обращаться к нему, только когда Avel загружен. Иначе игра упадёт с `NoClassDefFoundError`:

```java
// NeoForge
if (ModList.get().isLoaded("avel")) {
    MyAvelCompat.init();
}
// Fabric
if (FabricLoader.getInstance().isModLoaded("avel")) {
    MyAvelCompat.init();
}
```

## Получение API

```java
AvelApi api = AvelApi.get();
```

После клиентской инициализации Avel результат никогда не `null`, поэтому всё можно регистрировать прямо в клиентской инициализации мода. Вызовы идут в потоке рендера, если в Javadoc не сказано иначе.

Пака может не быть. `api.isActive()` говорит, рисует ли сейчас какой-нибудь пак, `api.currentPack()` возвращает сведения о нём или `null`. Регистрации и переопределения переживают перезагрузки и смену пака, повторять их не нужно.

## Владельцы и переопределения

Почти любое изменение картинки идёт через `AvelOverride`: запрос, в котором указано, кто что меняет, с каким приоритетом, как долго и как плавно входит и выходит.

```java
static final String OWNER = "mymod:storm";

api.registerOwner(OWNER);

AvelOverride storm = AvelOverride.of(OWNER)
        .withPriority(50)
        .lasting(Duration.ofSeconds(30))
        .fading(Duration.ofSeconds(2), Duration.ofSeconds(3));

api.sceneControl().setFloat(storm, AvelSceneValue.RAIN_STRENGTH, 1.0f);
```

- `owner` - строка вида `modid:something`. Игрок видит изменения под этим именем в меню «Переопределения модов».
- Приоритет: по каждой цели побеждает больший, при равенстве последний.
- `lasting` снимает переопределение через указанное время. Без него оно действует, пока его не уберут.
- `fading(in, out)` плавно смешивает числа и цвета с тем, что лежит под переопределением, и обратно.
- `api.clearOverrides(OWNER)` разом снимает все переопределения владельца, с плавным выходом.

`registerOwner` вызывается при инициализации, чтобы игрок мог заблокировать мод в настройках до первого изменения.

## Что игрок может отключить

В `config/avel/client.json5` и в меню «Переопределения модов» игрок может:

- `modOverrides: false` отключает все переопределения модов сразу;
- `blockedOwners` блокирует одного владельца;
- `blockedOverrides` блокирует отдельные цели владельца, например `scene:MOON_COLOR` или `element:SUN`.

Применение переопределения не гарантировано. `api.activeOverrides()` возвращает активные, у каждой записи есть `isEffective()`.

## Примеры в самом моде

В `api/example/` лежит рабочий пример почти для каждой части API. Игрок включает их в меню «Переопределения модов», раздел «Примеры API». Код там намеренно простой и годится как заготовка:

| id | Класс | Показывает |
| --- | --- | --- |
| `blood_moon` | `sky/AvelExampleBloodMoon` | переопределения неба и тумана, своя луна вместо луны пака |
| `eclipse` | `sky/AvelExampleEclipse` | своё солнце, закрывающее солнце пака |
| `aurora` | `sky/AvelExampleAurora` | свои программы GL в небе |
| `toxic_fog` | `weather/AvelExampleToxicFog` | туман по биому через `levelTicked` |
| `low_health` | `screen/AvelExampleLowHealth` | экранный проход и свои uniform |
| `thermal_vision` | `screen/AvelExampleThermalVision` | инъекция в сущности и экранный проход |
| `heat_haze` | `screen/AvelExampleHeatHaze` | марево над лавой |
| `glowing_ores` | `terrain/AvelExampleGlowingOres` | хук `SURFACE`, id блоков в GLSL |
| `floating_section` | `terrain/AvelExampleFloatingSection` | секция чанка, которая качается и поворачивается, как в моде кораблей |
| `wind_sway` | `terrain/AvelExampleWindSway` | двигающиеся вершины растений, тени тоже |
| `underwater_caustics` | `terrain/AvelExampleUnderwaterCaustics` | значения, передаваемые из вершинной стадии во фрагментную |
| `menu_style` | `menu/AvelExampleMenuStyle` | стиль меню |
| `soft_glow` | `screen/AvelExampleSoftGlow` | свои цели в четверть разрешения, проходы размытия перед постэффектом |

## Версии API

`AvelApi.apiVersion()` возвращает версию API установленного Avel. Она растёт на единицу при каждом добавлении. Мод проверяет её перед использованием нового API, чтобы на старом Avel он работал, а не падал с `NoSuchMethodError`:

```java
static int avelApiVersion() {
    try {
        return AvelApi.apiVersion();
    } catch (NoSuchMethodError oldAvel) {
        return 0;
    }
}

if (avelApiVersion() >= 1) {
    api.lights().add(OWNER, light.shaped(AvelLightShape.spot(direction, 20, 35)));
}
```

Что добавила каждая версия:

- 0: всё, что было до появления `apiVersion()`;
- 1: `apiVersion`, `materials.json`, `AvelModTarget` с `AvelModPass.intoTargets`, `AvelPostEffect.withPassesBefore`, `AvelModProgram`, `AvelLightShape`, `AvelDecalTexture`, `AvelOptionRole`, `uniform4f`, `uniform1i` и `uniformMatrix4` в вызовах геометрии, преобразования секций чанков под Sodium, строковые опции меню, регистрация провайдеров без заморозки на перезагрузке, `depthState`, `clearDepth` и `setSceneDepthMode` для глубины геометрии, `hookSource` и `declarationSource` в инъекциях шейдеров, core-шейдеры `.avsl` для модов (см. [AvelSL: core-шейдеры](AvelSL-Core-Shaders.md)), `regions()` с `AvelRegionView` (см. [API: геометрия](API-Geometry.md#второй-мир-в-окне-кадра)), `temporal()` (см. [API: история кадров](API-Temporal.md)), `settingsIntegrations()` (см. [API: настройки](API-Settings.md)).

### Метки релиза

Каждый тип API несёт `@ChaosApi.Since("<релиз Avel>")`; аннотация приходит из ChaosLib. Метка нужна сборке, а не рантайму:

- мод, собранный плагином Gradle nexa, получает `nexaApiCheck`: он читает метки, вычисляет самый старый Avel, на котором код запустится, и роняет сборку, если `fabric.mod.json` или `mods.toml` допускает более старый. Тогда загрузчик показывает понятный экран «нужен Avel x.y» вместо `NoSuchMethodError` посреди игры;
- API с `@ChaosApi.Experimental` может измениться без предупреждения; проверка выводит предупреждение, если мод его использует;
- когда метод переименовали или изменили типы параметров, старая сигнатура остаётся в jar как мост (`@ChaosApi.Formerly`), а удалённые методы возвращаются заглушками (`@ChaosApi.Removed`), поэтому мод, собранный под старый Avel, продолжает линковаться.

Метка на типе покрывает его члены и вложенные типы; добавленные позже члены получают свой `@Since`. Без плагина метки всё равно можно прочитать в Javadoc и подобрать диапазон зависимости вручную.

См. также: [API: поддержка модов](API-Mod-Support.md), [API: сцена](API-Scene.md), [API: события](API-Events.md), [Нативные паки](Native-Packs.md)
