# API: Settings

A mod can add its own pages to the Avel settings screen (the Avel button in the pause menu and the shader packs key). They appear under Integrations after Avel's own pages and work with or without a pack. They fit settings players expect next to graphics, such as quality presets or the render distance of the mod's effects.

```java
AvelSettingsPage page = AvelSettingsPage.create("mymod:graphics", Component.translatable("mymod.settings.title"))
        .group(new AvelSettingsEntry.Toggle(name("fancy_trails"), tooltip("fancy_trails"), Config::fancyTrails, Config::setFancyTrails),
                new AvelSettingsEntry.Slider(name("trail_length"), tooltip("trail_length"), 4, 64, 4, Config::trailLength, Config::setTrailLength, length -> Component.literal(length + " blocks")))
        .group(new AvelSettingsEntry.Cycle(name("quality"), tooltip("quality"), 3, Config::quality, Config::setQuality, Quality::label),
                new AvelSettingsEntry.Action(name("advanced"), tooltip("advanced"), Component.translatable("mymod.settings.open"), parent -> Minecraft.getInstance().setScreen(new MyScreen(parent))));

AvelApi.get().settingsIntegrations().add(page);
```

- `Toggle`, `Cycle` (values `0..count-1`) and `Slider` (`min..max` in steps of `step`, where `max - min` must be a multiple of `step`) read their value with `load` when the screen opens and pass it to `apply` only when the player presses Apply. Leaving without applying changes nothing;
- `CheckedSlider` is a `Slider` with an enable checkbox in the same row, read and written through `loadEnabled` and `applyEnabled`;
- `Action` is a button that opens the mod's screen right away; the screen it receives is the one to return to;
- each group is drawn as one block of rows; the page title goes to the page list on the left;
- adding a page with an id that is already there replaces it in place, `remove(id)` takes it out. Screens opened afterwards show the change.

Register on the render thread once Avel is initialised, for example on the first client tick.

See also: [API](API.md), [API: Menu](API-Menu.md)
