package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelRecentDraws;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.runtime.host.AvelTerrainBackend;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;
//#if MC < 26.3
import dev.elifian.avel.common.mixin.access.GameRendererAccessor;
import net.minecraft.client.Minecraft;
//#endif

/**
 * Draw keys scene draws are known to take, which the plan lifecycle warms up with each plan: the vanilla shaders in every
 * phase they draw in (1.x; 26.3 render pipelines are keyed on first draw), each layer of the terrain backend's layout
 * and the geometry sources' layers, plus every key the scene drew lately (keys made on first use: ChaosLib effect
 * injections, 26.3 pipelines), which the next plan's first frame draws again. Other keys compile on first draw. Render
 * thread only.
 */
public final class AvelWarmupDrawKeys implements Supplier<Collection<AvelDrawKey>> {
    //#if MC < 26.3
    private final AvelVanillaShaderBinding vanillaShaders;
    //#endif

    @Override
    public Collection<AvelDrawKey> get() {
        Set<AvelDrawKey> keys = new LinkedHashSet<>();
        //#if MC < 26.3
        this.vanillaShaders.collectDrawKeys(((GameRendererAccessor) Minecraft.getInstance().gameRenderer).avel$shaders().values(), keys);
        //#endif
        AvelTerrainBackend terrain = AvelWorld.terrainBackend();
        if (terrain.isPresent()) {
            for (TerrainLayer layer : TerrainLayer.values()) keys.add(AvelDrawClass.terrainKey(layer, terrain.terrainVertexLayout()));
        }
        AvelRuntimeManager.get().geometrySources().collectDrawKeys(keys);
        keys.addAll(AvelRecentDraws.keys(false));
        keys.addAll(AvelRecentDraws.keys(true));
        return keys;
    }

    //#if MC < 26.3
    public AvelWarmupDrawKeys(AvelVanillaShaderBinding vanillaShaders) {
        this.vanillaShaders = vanillaShaders;
    }
    //#endif
}
