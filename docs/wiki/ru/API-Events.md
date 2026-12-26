# API: события

Подписка на события кадра, пака и мира, сведения о паке и изменение настроек пака из кода.

## Слушатель

У каждого метода `AvelListener` есть реализация по умолчанию, поэтому мод переопределяет только нужное:

```java
api.registerListener(new AvelListener() {
    @Override
    public void dayPhaseChanged(AvelDayPhase previous, AvelDayPhase current) {
        if (current == AvelDayPhase.NIGHT && isBloodMoonNight()) {
            startBloodMoon();
        } else if (previous == AvelDayPhase.NIGHT) {
            api.clearOverrides(OWNER);
        }
    }

    @Override
    public void levelTicked(ClientLevel level) {
        updateBiomeFog(level);   // world queries go here, not into frameBegin
    }
});
```

Обратные вызовы идут в потоке рендера, если не сказано иначе. Исключение в обратном вызове попадает в отчёт и не ломает отрисовку.

| Группа | Методы |
| --- | --- |
| Кадр | `frameBegin(partialTick)`, `frameEnd()`, `phaseBegin/phaseEnd(AvelPhase)` |
| Проходы пака | `beforePass(pass, stage)` (вернуть false, чтобы пропустить проход в этом кадре), `afterPass`, `passSkipped(pass, stage, reason)` |
| Тени | `shadowPassBegin(modelView, projection)`, `shadowPassEnd()` |
| Пак | `packLoaded(pack, isReload)`, `packUnloaded(pack)`, `packFailed(name, problems)`, `shadersToggled(enabled)` |
| Настройки | `optionChanging(option, old, new)` (вернуть false, чтобы отклонить), `optionsChanged(changed)` |
| Мир | `dimensionChanged(dimension, packFolder)`, `dayPhaseChanged`, `weatherChanged`, `levelTicked(level)` |
| Небо | `skyElementModeChanged(element, previous, current)`, `elementVariantSwitched(...)` |
| Прочее | `targetsResized(width, height)`, `rainSplash(level, particle, x, y, z)` |

Замечания:

- переопределения, заданные в `frameBegin`, действуют с того же кадра;
- `levelTicked` выполняется раз за клиентский тик, но не пока одиночная игра на паузе. Проверкам биомов, сканированию блоков и подобному место здесь; `frameBegin` выполняется каждый кадр и должен оставаться лёгким;
- `dayPhaseChanged` и `weatherChanged` получают `previous == null` в первом тике уровня;
- `rainSplash` вызывается для каждого ванильного всплеска дождя и клуба дыма рядом с игроком, в сильный дождь это много вызовов за тик; возврат false отбрасывает его (для мода, который рисует собственные всплески);
- `passSkipped` сообщает, почему проход пака не выполнился: `DISABLED` из-за переопределения или `CANCELLED` из-за слушателя.

## Сведения о паке

```java
if (api.isActive()) {
    AvelPackInfo pack = api.currentPack();
    pack.name();          // folder/zip name
    pack.profile();       // active profile
    pack.hasShadows();
    pack.isNative();      // AvelSL pack
}
api.availablePacks();     // what's in the shaderpacks folder
api.passes();             // passes of the current dimension, in execution order
api.targets();            // allocated render targets with format and size
```

`api.selectPack(name)` переключает пак (`null` отключает шейдеры), `api.reload()` перезагружает текущий.

## Настройки пака из кода

```java
AvelPackOptions options = api.packOptions();
options.value("SHADOW_DISTANCE");          // staged value if changed, else applied
options.allowedValues("SHADOW_DISTANCE");
options.set("SHADOW_DISTANCE", "128.0");   // false = unknown option, value not allowed, or a listener vetoed it
options.setProfile("LOW");
if (options.hasPendingChanges()) {
    options.apply();                       // stores and reloads, like Apply in the menu
}
```

Переключатели принимают `"true"` и `"false"`. Менять настройки игрока без его ведома не стоит; это для случаев вроде сборки со своим пресетом.

Имена настроек задаёт сам пак. Чтобы изменить общую настройку любого пака, мод запрашивает её роль (версия API 1):

```java
String shadows = options.option(AvelOptionRole.SHADOW_RESOLUTION);   // null: this pack has no such option
if (shadows != null && options.allowedValues(shadows).contains("1024")) {
    options.set(shadows, "1024");
}
```

Роли: `SHADOWS`, `SHADOW_RESOLUTION`, `SHADOW_DISTANCE`, `SUN_PATH_ROTATION`, `AMBIENT_OCCLUSION`, `VOLUMETRIC_LIGHT`, `BLOOM`, `DEPTH_OF_FIELD`, `MOTION_BLUR`, `REFLECTIONS`, `CLOUDS`, `ANTI_ALIASING`. Нативный пак называет их через `role(...)` у настройки AvelSL; см. [AvelSL: настройки](AvelSL-Options.md). Остальные паки сопоставляются по стандартным именам OptiFine (`shadowMapResolution`, `shadowDistance`, `sunPathRotation`, `ambientOcclusionLevel`) или по строке `role.<key>` в `shaders.properties`, например `role.bloom=BLOOM_ENABLED`.

См. также: [API](API.md), [API: проходы](API-Passes.md), [API: сцена](API-Scene.md)
