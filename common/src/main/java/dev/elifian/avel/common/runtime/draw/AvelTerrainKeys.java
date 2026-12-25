package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;

/** Draw keys of one terrain vertex layout by layer, in the terrain and in the far classes, interned on first use. Render thread only. */
public final class AvelTerrainKeys {
    private final AvelVertexLayout layout;
    private final AvelDrawKey[] keys = new AvelDrawKey[TerrainLayer.values().length];
    private final AvelDrawKey[] farKeys = new AvelDrawKey[TerrainLayer.values().length];

    public AvelTerrainKeys(AvelVertexLayout layout) {
        this.layout = layout;
    }

    public AvelDrawKey key(TerrainLayer layer) {
        AvelDrawKey key = this.keys[layer.ordinal()];
        if (key == null) {
            key = AvelDrawClass.terrainKey(layer, this.layout);
            this.keys[layer.ordinal()] = key;
        }
        return key;
    }

    public AvelDrawKey farKey(TerrainLayer layer) {
        AvelDrawKey key = this.farKeys[layer.ordinal()];
        if (key == null) {
            key = AvelDrawClass.farKey(layer, this.layout);
            this.farKeys[layer.ordinal()] = key;
        }
        return key;
    }
}
