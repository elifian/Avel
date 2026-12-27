# FAQ

Short answers for players. Pack and mod authors: [AvelSL](AvelSL.md) and [API](API.md).

**What do I need to install?**

The Avel jar for the right Minecraft version and loader; it carries the ChaosLib parts it needs. On Fabric, Fabric API is needed too. Sodium, Embeddium and Distant Horizons are optional.

**Does it work with Sodium?**

Yes, on every version, and with Embeddium on Forge 1.20.1. Avel's settings pages then appear in Sodium's video settings.

**Can I use it together with Iris or OptiFine?**

No. Avel replaces them, and the loader will not start with Avel and Iris (Oculus on Forge) together. Packs made for them load in Avel.

**Will my shader pack work?**

OptiFine and Iris packs load as they are. When a pack uses something Avel does not support, the pack list says what, see [Shader Packs](Shader-Packs.md). Attach that text to a bug report on the Avel issue tracker.

**Is it client or server side?**

Client only. A server does not need it, and Avel works on any server.

**Which versions are supported?**

Minecraft 1.21.1 on NeoForge and Fabric, stable; 1.20.1 on Forge and Fabric, without Flywheel support; 26.3 on NeoForge and Fabric, a beta with the limits listed on [Compatibility](Compatibility.md). 1.20.1 needs Java 17, 1.21.1 needs Java 21, 26.3 needs Java 25. On 26.3 shader packs need the Vulkan renderer.

**The game is slow with a shader pack. What helps first?**

Lower **Render Scale**, pick a lower pack profile, set **Shadow Updates** to every 2 or 3 frames. [Performance](Performance.md) explains each setting, and the [Profiler](Profiler.md) overlay shows where the frame time goes.

**Where are the settings stored?**

In `config/avel/client.json5`; pack options in `shaderpacks/<pack>.txt`. See [Configuration](Configuration.md).

**Can I put Avel in a modpack?**

Yes, under CC BY-NC-SA 4.0 with additional terms. Free modpacks are fine; selling, paywalls, paid modpacks and packs for paid servers need written permission, write to main@elifian.ru.

See also: [Getting Started](Getting-Started.md), [Compatibility](Compatibility.md), [Translating](Translating.md).
