package dev.elifian.avel.common.runtime.uniform.view;

import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.runtime.control.scene.AvelShadowControlImpl;
import net.minecraft.client.renderer.RenderType;

public final class AvelShadowReuse {
    private static final long BLOCK_CHANGE_SETTLE_NANOS = 500_000_000L;
    private static final int SOLID_LAYER = 1;
    private static final int CUTOUT_MIPPED_LAYER = 1 << 1;
    private static final int CUTOUT_LAYER = 1 << 2;
    private static final int TRANSLUCENT_LAYER = 1 << 3;

    private static int terrainChanges;
    private static long lastBlockChangeNanos;
    private static boolean hasBlockChange;

    private boolean isAllowed;
    private int keptFrames;
    private int plannedTerrainChanges;
    private int builtTerrainChanges;
    private int plannedCasterLayers;
    private int builtCasterLayers;

    public AvelShadowReuse(boolean isAllowed) {
        this.isAllowed = isAllowed;
    }

    public static void onTerrainChanged() {
        terrainChanges++;
    }

    public static void onBlockChanged() {
        lastBlockChangeNanos = System.nanoTime();
        hasBlockChange = true;
    }

    void disallow() {
        this.isAllowed = false;
    }

    void plan() {
        this.plannedTerrainChanges = terrainChanges;
        this.plannedCasterLayers = casterLayers();
    }

    boolean isEnabled() {
        return this.isAllowed && AvelRuntimeManager.get().setting(AvelConfig.SHADOW_REUSE) && !AvelChunkDrawTransform.hasMovingGeometry();
    }

    boolean isStale() {
        return this.plannedTerrainChanges != this.builtTerrainChanges
                || this.plannedCasterLayers != this.builtCasterLayers
                || this.keptFrames >= AvelRuntimeManager.get().setting(AvelConfig.SHADOW_REUSE_FRAMES)
                || !AvelSodiumCompat.isSodiumPresent() && areBlocksSettling();
    }

    void rebuilt() {
        this.builtTerrainChanges = this.plannedTerrainChanges;
        this.builtCasterLayers = this.plannedCasterLayers;
        this.keptFrames = 0;
    }

    void kept() {
        this.keptFrames++;
    }

    private static int casterLayers() {
        AvelShadowControlImpl casters = AvelRuntimeManager.get().shadowControl();
        return (casters.castsShadow(RenderType.solid()) ? SOLID_LAYER : 0)
                | (casters.castsShadow(RenderType.cutoutMipped()) ? CUTOUT_MIPPED_LAYER : 0)
                | (casters.castsShadow(RenderType.cutout()) ? CUTOUT_LAYER : 0)
                | (casters.castsShadow(RenderType.translucent()) ? TRANSLUCENT_LAYER : 0);
    }

    private static boolean areBlocksSettling() {
        if (hasBlockChange && System.nanoTime() - lastBlockChangeNanos > BLOCK_CHANGE_SETTLE_NANOS) {
            hasBlockChange = false;
        }
        return hasBlockChange;
    }
}
