package dev.elifian.avel.common.runtime.uniform.view;

import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.runtime.control.scene.AvelShadowControlImpl;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
//#else
import net.minecraft.client.renderer.RenderType;
//#endif

public final class AvelShadowReuse {
    private static final long BLOCK_CHANGE_SETTLE_NANOS = 500_000_000L;
    private static final long TERRAIN_REBUILD_INTERVAL_NANOS = 250_000_000L;
    private static final int SOLID_LAYER = 1;
    //#if MC >= 26.3
    //$$ private static final int CUTOUT_LAYER = 1 << 1;
    //$$ private static final int TRANSLUCENT_LAYER = 1 << 2;
    //#else
    private static final int CUTOUT_MIPPED_LAYER = 1 << 1;
    private static final int CUTOUT_LAYER = 1 << 2;
    private static final int TRANSLUCENT_LAYER = 1 << 3;
    //#endif

    private static int terrainChanges;
    private static long lastBlockChangeNanos;
    private static boolean hasBlockChange;

    private boolean isAllowed;
    private int keptFrames;
    private int plannedTerrainChanges;
    private int builtTerrainChanges;
    private int plannedCasterLayers;
    private int builtCasterLayers;
    private long lastRebuildNanos;

    public AvelShadowReuse(boolean isAllowed) {
        this.isAllowed = isAllowed;
    }

    public static void onTerrainChanged() {
        terrainChanges++;
    }

    public static void onBlockChanged() {
        lastBlockChangeNanos = ChaosClock.nanos();
        hasBlockChange = true;
    }

    void disallow() {
        this.isAllowed = false;
    }

    void plan() {
        this.plannedTerrainChanges = terrainChanges;
        this.plannedCasterLayers = casterLayers();
    }

    /** Whether the pipeline can cache the shadow map at all, whatever the setting says. */
    boolean isAllowed() {
        return this.isAllowed;
    }

    boolean isEnabled() {
        return this.isAllowed && AvelRuntimeManager.get().setting(AvelConfig.SHADOW_REUSE) && !AvelChunkDrawTransform.hasMovingGeometry();
    }

    boolean isStale() {
        return hasNewTerrain() || this.plannedCasterLayers != this.builtCasterLayers || this.keptFrames >= AvelRuntimeManager.get().setting(AvelConfig.SHADOW_REUSE_FRAMES) || needsSettleRebuild();
    }

    private static boolean needsSettleRebuild() {
//#if MC < 26.3
        return !AvelWorld.terrainBackend().isPresent() && areBlocksSettling();
//#else
        //$$ return areBlocksSettling();
//#endif
    }

    void rebuilt() {
        this.builtTerrainChanges = this.plannedTerrainChanges;
        this.builtCasterLayers = this.plannedCasterLayers;
        this.keptFrames = 0;
        this.lastRebuildNanos = ChaosClock.nanos();
    }

    void kept() {
        this.keptFrames++;
    }

    private boolean hasNewTerrain() {
        return this.plannedTerrainChanges != this.builtTerrainChanges && (areBlocksSettling() || ChaosClock.nanos() - this.lastRebuildNanos >= TERRAIN_REBUILD_INTERVAL_NANOS);
    }

    private static int casterLayers() {
        AvelShadowControlImpl casters = AvelRuntimeManager.get().shadowControl();
        //#if MC >= 26.3
        //$$ return (casters.castsShadow(ChunkSectionLayer.SOLID) ? SOLID_LAYER : 0) | (casters.castsShadow(ChunkSectionLayer.CUTOUT) ? CUTOUT_LAYER : 0) | (casters.castsShadow(ChunkSectionLayer.TRANSLUCENT) ? TRANSLUCENT_LAYER : 0);
        //#else
        return (casters.castsShadow(RenderType.solid()) ? SOLID_LAYER : 0) | (casters.castsShadow(RenderType.cutoutMipped()) ? CUTOUT_MIPPED_LAYER : 0) | (casters.castsShadow(RenderType.cutout()) ? CUTOUT_LAYER : 0) | (casters.castsShadow(RenderType.translucent()) ? TRANSLUCENT_LAYER : 0);
        //#endif
    }

    private static boolean areBlocksSettling() {
        if (hasBlockChange && ChaosClock.nanos() - lastBlockChangeNanos > BLOCK_CHANGE_SETTLE_NANOS) {
            hasBlockChange = false;
        }
        return hasBlockChange;
    }
}
