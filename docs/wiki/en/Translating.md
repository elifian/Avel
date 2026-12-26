# Translating

Avel is written in English; Russian is fully translated. Other languages go through the translation kit. Below: the kit, testing in the game and the menu texts of the built-in pack.

## What there is to translate

- **Interface**: the Avel Settings pages and their tooltips, the pack list and Shader Options, pack loading stages, the profiler, the pipeline editor, Mod Overrides, Color Blindness Calibration, key bindings, the menu button and the names of the API examples. One file of about 600 lines.
- **Built-in pack menu**: names and tooltips of the built-in pack's options, screens and quality profiles. A separate AvelSL file of about 170 lines; the kit does not cover it, see [Built-in pack menu](#built-in-pack-menu).

Anything left untranslated shows in English, so a half-finished translation still works.

## Coverage

| Language | Locale | Interface | Built-in pack menu |
|---|---|---|---|
| English | `en_us` | 100% | 100% |
| Русский | `ru_ru` | 100% | 100% |

A line counts as translated when it is filled and differs from English. Lines that stay the same in most languages, like `%s FPS`, `GPU` or `Vulkan`, count as they are.

## Step by step

### With the translation kit

The kit needs nothing installed and no source folder: it downloads the current English texts itself and opens an editor in the browser.

1. Download the kit for the system from the [latest release](https://github.com/elifian/Avel/releases/latest) and unzip it anywhere:

   | System | x64 | arm64 |
   |---|---|---|
   | Windows | `avel-translation-kit-windows-x64.zip` | `avel-translation-kit-windows-arm64.zip` |
   | macOS | `avel-translation-kit-macos-x64.zip` | `avel-translation-kit-macos-arm64.zip` |
   | Linux | `avel-translation-kit-linux-x64.zip` | `avel-translation-kit-linux-arm64.zip` |

   Most Windows and Linux PCs are x64; a Mac with Apple Silicon (M1 and newer) is arm64, an Intel Mac is x64.

2. Start `fallen-translate` in the unzipped folder (on Windows and macOS a double-click is enough). A console window opens, then the editor in the browser; keep the window open while translating.
3. Pick the language by its Minecraft code (`de_de`, `ja_jp`, `zh_cn` and so on) and translate. The editor checks placeholders, flags lines left in English and marks lines whose English changed since they were translated. Avel draws its interface with the regular Minecraft font, so the editor shows no font preview.
4. Press Save, then Build resource pack. The work and `Avel de_de.zip` are in the folder `avel_translation` next to the program.
5. Check the pack in the game, see [Testing in the game](#testing-in-the-game). Every later start of the kit downloads the English again and adds the lines that appeared since.
6. When the work is done, send `de_de.json` from that folder to the mod author or open a pull request with it.

Without internet the kit works from the texts it downloaded last time.
On macOS Gatekeeper stops the first start: System Settings > Privacy & Security > Open Anyway lets it through.

![The first start asks for the language code; the languages already in the mod are one click away](../images/translate/picker_en.png)

![The Interface tab: English, Russian to compare and the German translation of the Shader Options lines](../images/translate/interface_en.png)

![The Problems filter: a line left in English and a missing %s placeholder](../images/translate/problems_en.png)

### Testing in the game

Drop the zip into the `resourcepacks` folder of the game, turn it on in Options > Resource Packs and pick the language in Options > Language. The pack declares resource pack formats 15 to 97, so the same zip fits every Minecraft version Avel runs on, from 1.20.1 to 26.3.

Most lines are on the Avel Settings screen, in the pack list (Shader Packs... in Video Settings) and in Shader Options; the rest open from the Avel Settings pages. After the pack is rebuilt, F3+T reloads resources without restarting the game.

## Placeholders

Some lines contain `%s`, `%d` or `%1$s`. The game puts a value there: a name, a number, a key. Every placeholder stays in the translated line, as many as English has. They can move around: if the language needs the second value first, the line uses `%2$s` and `%1$s` instead of two `%s`. `%%` is a plain percent sign, as in `%s%%`. The editor marks lines whose placeholders do not match English, and the kit builds no pack until they are fixed.

## Built-in pack menu

The menu texts of the built-in pack are not in the lang file but in `examples/Avel/lang/` of the Avel source, one AvelSL file per language. Avel shows the `text` block whose code matches the game language and takes any key missing there from `en_us`. A new language starts as a copy of the English file:

1. Copy `examples/Avel/lang/en_us.avsl` to `examples/Avel/lang/de_de.avsl`.
2. In the copy, change `text en_us {` to `text de_de {` and translate the strings in quotes. The keys before `=` and the first line `import "/options.avsl";` stay: the keys name the pack's options, screens and profiles and are checked against them.
3. Add the file to `examples/Avel/menu.avsl`, next to the other two:

   ```
   import "lang/en_us.avsl";
   import "lang/ru_ru.avsl";
   import "lang/de_de.avsl";
   ```

   Only modules reached through `import` belong to the pack, so a file without this line is ignored. `pack.avsl` and `screens.avsl` stay as they are.

To check the menu without building the mod, copy the folder `examples/Avel` into `shaderpacks` under another name, such as `Avel-de`, pick it in the pack list and open Shader Options with the game language set to German. Avel reloads a selected folder pack a moment after a file in it is saved. The finished file goes to the mod author or into a pull request. The text keys are described in [AvelSL: Options](AvelSL-Options.md#texts).

See also: [Built-in Pack](Built-in-Pack.md), [Getting Started](Getting-Started.md), [AvelSL: Options](AvelSL-Options.md).
