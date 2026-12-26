# Distant Horizons

## Requirements

Avel works with Distant Horizons 3.4 or newer, and 3.5 or newer on 26.3; the loader refuses older releases. Without a shader pack Distant Horizons draws as usual.

## Under a shader pack

With a pack active, LODs are drawn with the pack's Distant Horizons programs: `dh_terrain` for terrain, `dh_water` for water and `dh_shadow` for the shadow map. Packs written for Iris with Distant Horizons support carry them; a pack converted to AvelSL keeps them as passes that draw `far_terrain` and `far_water`. The built-in pack places its fog and underwater floor by LOD depth, so both reach past the vanilla render distance.

Known issue: the water can show a darker edge where normal chunks change to LODs.

## Settings

The Distant Horizons page of Avel Settings appears only with Distant Horizons installed.

| Setting | Key | Default | What it does |
| --- | --- | --- | --- |
| LOD Shadows | `distantHorizonsShadows` | on | LODs are drawn into the shadow map and cast shadows. Off: distant terrain casts no shadows and the shadow pass draws far less. Applies at once |
| Translucent LODs | `distantHorizonsTranslucent` | on | LODs such as water are drawn translucent. Off: distant water is opaque and the translucent LOD pass is skipped. LODs rebuild after a change |

See also: [Performance](Performance.md), [Compatibility](Compatibility.md), [Configuration](Configuration.md).
