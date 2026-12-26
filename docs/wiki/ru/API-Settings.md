# API: настройки

Мод может добавить свои страницы на экран настроек Avel (кнопка Avel в меню паузы и клавиша шейдерпаков). Они стоят в разделе «Интеграции» после страниц самого Avel и работают с паком и без него. Они годятся для настроек, которые игроки ждут рядом с графикой, например пресеты качества или дальность прорисовки эффектов мода.

```java
AvelSettingsPage page = AvelSettingsPage.create("mymod:graphics", Component.translatable("mymod.settings.title"))
        .group(new AvelSettingsEntry.Toggle(name("fancy_trails"), tooltip("fancy_trails"), Config::fancyTrails, Config::setFancyTrails),
                new AvelSettingsEntry.Slider(name("trail_length"), tooltip("trail_length"), 4, 64, 4, Config::trailLength, Config::setTrailLength, length -> Component.literal(length + " blocks")))
        .group(new AvelSettingsEntry.Cycle(name("quality"), tooltip("quality"), 3, Config::quality, Config::setQuality, Quality::label),
                new AvelSettingsEntry.Action(name("advanced"), tooltip("advanced"), Component.translatable("mymod.settings.open"), parent -> Minecraft.getInstance().setScreen(new MyScreen(parent))));

AvelApi.get().settingsIntegrations().add(page);
```

- `Toggle`, `Cycle` (значения `0..count-1`) и `Slider` (`min..max` с шагом `step`, причём `max - min` должно делиться на `step`) читают значение через `load` при открытии экрана и передают его в `apply`, только когда игрок нажимает «Применить». Выход без применения ничего не меняет;
- `CheckedSlider` - `Slider` с флажком включения в той же строке, который читается и записывается через `loadEnabled` и `applyEnabled`;
- `Action` - кнопка, которая сразу открывает экран мода; экран, который она получает, - тот, куда нужно вернуться;
- каждая группа рисуется одним блоком строк; заголовок страницы попадает в список страниц слева;
- добавление страницы с уже существующим id заменяет её на месте, `remove(id)` убирает её. Экраны, открытые после этого, показывают изменение.

Регистрировать нужно в потоке рендера после инициализации Avel, например в первом клиентском тике.

См. также: [API](API.md), [API: меню](API-Menu.md)
