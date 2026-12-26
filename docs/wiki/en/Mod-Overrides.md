# Mod Overrides

Other mods can change the picture through Avel's API: sky and fog values, pack programs, extra passes, the menu style. The **Mod Overrides** screen on the Tools page lists what each mod changes and lets you block it.

## The screen

| Row | What it does |
| --- | --- |
| Allow Mod Overrides | the master switch; off ignores every override from every mod |
| a mod section | one section per mod that uses the API; a click on the header folds it |
| an owner row | one row per owner a mod registered, with the number of targets. The arrow opens the targets, the box on the right blocks the whole owner |
| a target row | one thing an owner changes, such as a scene value or a program; the box blocks only this target |
| an active override | what is in effect right now, with its priority, weight and time left; blocked and overruled ones are marked |

The line at the bottom counts active overrides, blocked mods and blocked overrides. Blocks apply at once and stay in `config/avel/client.json5`.

## API examples

The **Example API** section at the end turns on examples that ship with Avel. Each shows part of the API on a real effect, and you can leave it on as a feature.

| Example | What it does |
| --- | --- |
| Blood Moon | red sky and fog, a huge moon |
| Low-Health Vignette | pulsing red edges and a grey world at low health |
| Gold Menu | gold accents, deepslate tiles and a glow behind the cursor in Avel's screens |
| Toxic Swamp Fog | thick green fog and sky in swamps |
| Solar Eclipse | a dark sun with a corona, a dim day and stars |
| Aurora Night | volumetric aurora curtains and a greenish night sky |
| Thermal Vision | a thermal palette with warm mobs |
| Heat Haze | the image ripples near lava and fire |
| Glowing Ores | diamond, emerald and redstone ores shimmer |
| Wind Sway | leaves and plants sway, stronger in thunderstorms |
| Underwater Caustics | moving light patterns under water |
| Floating Section | the chunk section in front of the player rises and bobs; works with Sodium |
| Soft Glow | bright parts of the frame glow softly |

## Config keys

| Key | Default | Effect |
| --- | --- | --- |
| `modOverrides` | `true` | Allow Mod Overrides |
| `blockedOwners` | `[]` | owners whose overrides are ignored completely |
| `blockedOverrides` | `{}` | single blocked targets per owner, `{"owner": ["kind:target"]}` |
| `examples` | `[]` | ids of enabled examples, such as `blood_moon` |
| `collapsedOverrideSections` | `[]` | folded sections: mod ids and `example_api` |

A target key is the kind and the name: `scene`, `element`, `program`, `pass`, `post`, `hand`, `lightmap`, `object` or `menu`, then a colon and the target name as the screen shows it.

See also: [API](API.md), [Configuration](Configuration.md), [Getting Started](Getting-Started.md).
