# Compatibility

The mods Avel works with, what it does for each and on which versions. None is required; Avel finds them at start.

## Mods with support

| Mod | Versions | What Avel does |
| --- | --- | --- |
| Sodium | all | terrain draws through the pack under Sodium; Avel's pages move into Sodium's video settings. Shadow section cache and Solid Far Leaves need it |
| Embeddium | Forge 1.20.1 | the same as Sodium |
| Distant Horizons | 3.4+, 3.5+ on 26.3 | LODs draw with the pack, with shadows and translucent water, see [Distant Horizons](Distant-Horizons.md) |
| Flywheel and Create | 1.21.1 | Flywheel instances draw with the pack and cast shadows; Avel re-applies its backend `avel:flywheel_instancing` once the pack is ready |
| Create (Catnip) | 1.20.1, 1.21.1 | lighting of Create's rendered parts inside solid blocks is taken from the neighbours |
| Figura | 1.20.1, 1.21.1 | avatar scripts do not run a second time for the shadow pass; the avatar model still casts a shadow |
| Veil | 1.20.1, 1.21.1 | Veil's framebuffer stack does not break Avel's frame |
| Lodestone | 1.21.1 | Lodestone effects (Malum motes) stay out of the main view while the shadow map draws |
| Sable | 1.20.1, 1.21.1 | sub-levels cast shadows and draw single blocks with motion vectors |
| High Seas | all | its Iris check sees an active Avel pack |
| ChaosLib | all | ChaosLib lights, colour volumes and shader effects reach the pack |
| Entity Texture Features, Entity Model Features | 7.2 and 3.3 on 1.20.1, 1.21.1, 26.3 | ChaosLib draws the looks they give chests, beds, bells, signs and heads through the pack, glint and emissive textures included; other versions of these mods keep those blocks vanilla |
| Fabric Indigo | Fabric | block shading under a pack |

## Not together

Avel replaces Iris and OptiFine, so neither is needed next to it. The mod metadata marks Iris, and Oculus on Forge, as incompatible, and the loader will not start the game with both.

26.3 is a beta. It has no support for Flywheel, Veil, Sable, Figura and Lodestone, native AvelSL packs get no GLSL hooks from mods, and shader packs need the Vulkan renderer. With the full ChaosLib installed, the blocks and mobs it draws on its engine go through their usual renderers while a pack is on, so they look right but cost as much as without ChaosLib.

## Packs

OptiFine and Iris packs load as they are. When a pack uses something Avel does not support, the pack list shows it as a problem instead of failing silently, see [Shader Packs](Shader-Packs.md).

See also: [Getting Started](Getting-Started.md), [Distant Horizons](Distant-Horizons.md), [FAQ](FAQ.md).
