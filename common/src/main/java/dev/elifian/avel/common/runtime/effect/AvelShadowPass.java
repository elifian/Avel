package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.scene.AvelShadowControlImpl;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.pass.AvelPassChains;
import dev.elifian.avel.common.runtime.pass.AvelPhaseRenderers;
import dev.elifian.avel.common.runtime.pass.AvelRenderStage;
import dev.elifian.avel.common.runtime.texture.target.AvelShadowDirtyRegion;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowMatrices;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowMatrices.CacheUpdate;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.render.AvelShadowEntities;
import dev.elifian.avel.common.world.render.AvelShadowEntities.EntityGroup;
import dev.elifian.avel.common.world.render.AvelShadowEntities.PackCasters;
import dev.elifian.avel.common.world.terrain.AvelShadowCasterBounds;
import dev.elifian.avel.common.world.terrain.AvelShadowSkirt;
import dev.elifian.avel.common.world.terrain.AvelVanillaTerrain;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.draw.AvelVanillaShaderBinding;
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
//#endif
//#if MC >= 1.21.1 && MC < 26.3
import dev.elifian.avel.common.compat.sable.AvelSableShadowCasters;
//#endif
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.pipeline.RenderTarget;
//$$ import com.mojang.blaze3d.systems.RenderSystem;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import com.mojang.renderpearl.api.textures.FilterMode;
//$$ import com.mojang.renderpearl.api.textures.GpuSampler;
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//$$ import java.util.Optional;
//$$ import java.util.OptionalDouble;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
//$$ import net.minecraft.client.renderer.texture.TextureAtlas;
//#else
import java.util.List;
import net.minecraft.client.renderer.RenderType;
//#endif

public final class AvelShadowPass {
    private static final String SHADOW_PASS = "shadow";
    private static final int MINIMUM_SHADOW_COLOR_BUFFERS = 2;
    private static final float DEFAULT_SHADOW_DISTANCE = 160.0f;
    private static final float DEFAULT_VOXEL_DISTANCE = 160.0f;
    private static final float UNSET_RENDER_DISTANCE_MULTIPLIER = -1.0f;
    private static final float NEUTRAL_DISTANCE_MULTIPLIER = 1.0f;
    private static final String SHADOW_CULLING_FLAG = "shadow.culling";
    private static final String REVERSED_CULLING = "reversed";
    private static final int ALL_SHADOW_REGIONS = AvelSodiumCompat.ALL_SHADOW_REGIONS;
    private static final int FIRST_SHADOW_REGION_HALF = AvelSodiumCompat.FIRST_SHADOW_REGION_HALF;
    private static final int SECOND_SHADOW_REGION_HALF = AvelSodiumCompat.SECOND_SHADOW_REGION_HALF;

    private final AvelPackProperties properties;
    private final AvelShadowMatrices shadowMatrices;
    private final AvelEvents events;
    private final AvelTargets targets;
    private final AvelFrameState frameState;
    private final AvelDrawUniforms drawUniforms;
    private final AvelFrameWriter frame;
    //#if MC < 26.3
    private final AvelVanillaShaderBinding vanillaShaderBinding;
    //#endif
    private final AvelPassChains passChains;
    private final double entityShadowDistance;
    private final AvelProfiler profiler;
    private final AvelShadowCasterBounds terrainCasterBounds;
    private int heldEntityUpdates;

//#if MC >= 26.3
    //$$ public AvelShadowPass(AvelPack pack, AvelStandardUniforms standardUniforms, AvelEvents events, AvelTargets targets, AvelFrameState frameState, AvelDrawUniforms drawUniforms, AvelFrameWriter frame, AvelPassChains passChains, double maxCasterDistance, AvelProfiler profiler) {
//#else
    public AvelShadowPass(AvelPack pack, AvelStandardUniforms standardUniforms, AvelEvents events, AvelTargets targets, AvelFrameState frameState, AvelDrawUniforms drawUniforms, AvelFrameWriter frame, AvelVanillaShaderBinding vanillaShaderBinding, AvelPassChains passChains, double maxCasterDistance, AvelProfiler profiler) {
//#endif
        this.profiler = profiler;
        this.properties = pack.properties();
        this.shadowMatrices = standardUniforms.shadowMatrices();
        this.events = events;
        this.targets = targets;
        this.frameState = frameState;
        this.drawUniforms = drawUniforms;
        this.frame = frame;
        //#if MC < 26.3
        this.vanillaShaderBinding = vanillaShaderBinding;
        //#endif
        this.passChains = passChains;
        this.entityShadowDistance = Math.min(entityShadowDistance(pack), maxCasterDistance);
        this.terrainCasterBounds = terrainCasterBounds(pack, maxCasterDistance);
        if (!shouldDrawOpaqueTerrain() && !shouldDrawTranslucentTerrain() || !targets.canCacheShadowCasters()) {
            this.shadowMatrices.disableCache();
        }
    }

    public void render(Camera camera) {
        CacheUpdate update = cacheUpdate();
        ShadowView view = new ShadowView(this.shadowMatrices.modelView(), this.shadowMatrices.projection(), camera.getPosition());
        this.events.beforePass(SHADOW_PASS, AvelStage.SHADOW);
        this.passChains.dispatchShadowCompute();
        if (update == CacheUpdate.DIRECT) {
            this.targets.releaseShadowCache();
            this.targets.clearShadowTargets(MINIMUM_SHADOW_COLOR_BUFFERS);
            this.targets.shadowDirtyRegion().invalidate();
        }
        enterShadowPass();
        //#if MC >= 26.3
        //$$ this.drawUniforms.setShadowProjection(view.projection());
        //#endif
        this.events.shadowPassBegin(view.modelView(), view.projection());
        try {
            if (update == CacheUpdate.DIRECT) drawAllShadowCasters(camera, view);
            else drawCachedShadowCasters(camera, view, update);
        } finally {
            leaveShadowPass();
        }
        this.shadowMatrices.commit(update);
        this.events.shadowPassEnd();
        this.events.afterPass(SHADOW_PASS, AvelStage.SHADOW);
        this.passChains.run(AvelProgramKind.SHADOWCOMP, AvelStage.SHADOW_COMPUTE);
    }

    private CacheUpdate cacheUpdate() {
        CacheUpdate update = this.shadowMatrices.cacheUpdate();
        if (update != CacheUpdate.DIRECT && !this.targets.canCacheShadowCasters()) {
            this.shadowMatrices.disableCache();
            return CacheUpdate.DIRECT;
        }
        return update;
    }

    private void drawAllShadowCasters(Camera camera, ShadowView view) {
        boolean isSodiumDrawingTerrain = false;
        try {
            isSodiumDrawingTerrain = beginTerrain(view);
            drawShadowCasters(camera, view, isSodiumDrawingTerrain);
        } finally {
            endTerrain(isSodiumDrawingTerrain);
        }
    }

    private void drawShadowCasters(Camera camera, ShadowView view, boolean isSodiumDrawingTerrain) {
        AvelShadowControlImpl casters = AvelRuntimeManager.get().shadowControl();
        if (shouldDrawOpaqueTerrain()) {
            drawOpaqueTerrainAndGeometry(view, isSodiumDrawingTerrain, casters, ALL_SHADOW_REGIONS, true);
        }
        drawEntities(camera, view, casters, EntityGroup.ALL);
        drawBlockEntities(camera, view, casters);
        drawModCasters(camera, view, false);
        releaseVanillaShader();
        int copiesScope = this.profiler.begin(AvelProfileKind.SHADOW, "copies");
        this.targets.copyShadowDepth();
        this.profiler.end(copiesScope);
        if (castsTranslucentTerrain(casters)) drawTranslucentTerrain(view, isSodiumDrawingTerrain);
        drawModCasters(camera, view, true);
        releaseVanillaShader();
        finishShadowPass();
    }

    private void drawCachedShadowCasters(Camera camera, ShadowView view, CacheUpdate update) {
        AvelShadowControlImpl casters = AvelRuntimeManager.get().shadowControl();
        AvelShadowDirtyRegion dirtyRegion = this.targets.shadowDirtyRegion();
        Vec3 cameraPosition = view.cameraPosition();
        dirtyRegion.begin(view.modelView(), view.projection(), cameraPosition.x, cameraPosition.y, cameraPosition.z);
        if (update != CacheUpdate.KEEP) drawStaticCasters(cameraPosition, update, casters);
        int entityCadence = AvelRuntimeManager.get().setting(AvelConfig.SHADOW_ENTITY_CADENCE);
        boolean holdsEntities = entityCadence > AvelConfig.MIN_SHADOW_ENTITY_CADENCE;
        boolean reusesEntities = holdsEntities && update == CacheUpdate.KEEP && this.targets.holdsShadowCasters() && this.heldEntityUpdates + 1 < entityCadence;
        int restoreScope = this.profiler.begin(AvelProfileKind.SHADOW, "copies");
        if (reusesEntities) this.targets.restoreHeldShadowCasters(MINIMUM_SHADOW_COLOR_BUFFERS);
        else this.targets.restoreShadowCache(MINIMUM_SHADOW_COLOR_BUFFERS, update == CacheUpdate.KEEP);
        this.profiler.end(restoreScope);
        if (reusesEntities) {
            this.heldEntityUpdates++;
            drawEntities(camera, view, casters, EntityGroup.PLAYER);
        } else if (holdsEntities) {
            drawEntities(camera, view, casters, EntityGroup.OTHERS);
            drawBlockEntities(camera, view, casters);
            this.targets.holdShadowCasters();
            this.heldEntityUpdates = 0;
            drawEntities(camera, view, casters, EntityGroup.PLAYER);
        } else {
            drawEntities(camera, view, casters, EntityGroup.ALL);
            drawBlockEntities(camera, view, casters);
        }
        //#if MC >= 1.21.1 && MC < 26.3
        if (shouldDrawOpaqueTerrain()) drawSubLevels(view);
        //#endif
        drawModCasters(camera, view, false);
        releaseVanillaShader();
        int copiesScope = this.profiler.begin(AvelProfileKind.SHADOW, "copies");
        this.targets.copyShadowDepth();
        this.targets.mergeShadowCache();
        this.profiler.end(copiesScope);
        drawModCasters(camera, view, true);
        releaseVanillaShader();
        finishShadowPass();
        dirtyRegion.end();
    }

    private void drawStaticCasters(Vec3 cameraPosition, CacheUpdate update, AvelShadowControlImpl casters) {
        ShadowView view = new ShadowView(this.shadowMatrices.staticModelView(), this.shadowMatrices.staticProjection(), cameraPosition);
        boolean drawsFreshView = update == CacheUpdate.FIRST_HALF;
        if (drawsFreshView) this.shadowMatrices.writeStaticMatrices(this.frame);
        this.targets.beginStaticShadowCasters(update != CacheUpdate.FULL, update != CacheUpdate.SECOND_HALF);
        //#if MC >= 26.3
        //$$ this.drawUniforms.setShadowProjection(view.projection());
        //#endif
        boolean isSodiumDrawingTerrain = false;
        //#if MC >= 1.21.1 && MC < 26.3
        AvelSableShadowCasters.beginStaticCasters();
        //#endif
        try {
            this.frameState.setShadowPhase(AvelWorldPhase.TERRAIN_OPAQUE);
            isSodiumDrawingTerrain = beginTerrain(view);
            if (shouldDrawOpaqueTerrain()) {
                drawOpaqueTerrainAndGeometry(view, isSodiumDrawingTerrain, casters, regionHalf(update), update != CacheUpdate.SECOND_HALF);
            }
            releaseVanillaShader();
            if (update != CacheUpdate.FIRST_HALF && castsTranslucentTerrain(casters)) {
                this.targets.beginStaticTranslucentShadowCasters();
                drawTranslucentTerrain(view, isSodiumDrawingTerrain);
                releaseVanillaShader();
            }
        } finally {
            endTerrain(isSodiumDrawingTerrain);
            releaseVanillaShader();
            //#if MC >= 1.21.1 && MC < 26.3
            AvelSableShadowCasters.endStaticCasters();
            //#endif
            this.targets.endStaticShadowCasters();
            //#if MC >= 26.3
            //$$ this.drawUniforms.setShadowProjection(this.shadowMatrices.projection());
            //#endif
            if (drawsFreshView) this.shadowMatrices.writeLiveMatrices(this.frame);
        }
        if (update == CacheUpdate.SECOND_HALF) this.targets.promoteStaticShadowCasters();
    }

    private static int regionHalf(CacheUpdate update) {
        return switch (update) {
            case FIRST_HALF -> FIRST_SHADOW_REGION_HALF;
            case SECOND_HALF -> SECOND_SHADOW_REGION_HALF;
            default -> ALL_SHADOW_REGIONS;
        };
    }

    private void drawOpaqueTerrainAndGeometry(ShadowView view, boolean isSodiumDrawingTerrain, AvelShadowControlImpl casters, int regionHalf, boolean drawsGeometry) {
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "terrain");
        drawOpaqueTerrain(view, isSodiumDrawingTerrain, casters, regionHalf);
        if (drawsGeometry) drawTerrainSkirt(view);
        this.profiler.end(scope);
        if (drawsGeometry) {
            int geometryScope = this.profiler.begin(AvelProfileKind.SHADOW, "geometry");
            AvelRuntimeManager.get().geometrySources().drawShadowCasters(view.modelView(), view.projection());
            this.profiler.end(geometryScope);
        }
    }

    private void drawTerrainSkirt(ShadowView view) {
        enterCasterPhase(AvelWorldPhase.BLOCK_ENTITIES, AvelRenderStage.BLOCK_ENTITIES);
        AvelShadowSkirt.render(view.modelView(), view.projection(), view.cameraPosition(), this.terrainCasterBounds.maxDistance());
        enterCasterPhase(AvelWorldPhase.TERRAIN_OPAQUE, AvelRenderStage.TERRAIN_SOLID);
    }

    private void finishShadowPass() {
        int finishScope = this.profiler.begin(AvelProfileKind.SHADOW, "copies");
        this.targets.finishShadowPass();
        this.profiler.end(finishScope);
    }

    private void releaseVanillaShader() {
        //#if MC < 26.3
        this.vanillaShaderBinding.release();
        //#endif
    }

    private void drawModCasters(Camera camera, ShadowView view, boolean isTranslucentPass) {
        AvelPhaseRenderers phaseRenderers = AvelRuntimeManager.get().phaseRenderers();
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "mod_casters");
        if (!isTranslucentPass) phaseRenderers.collectShadowBounds(this.targets.shadowDirtyRegion());
        phaseRenderers.drawShadowCasters(isTranslucentPass, camera, view.modelView(), view.projection(), phase -> enterCasterPhase(phase, renderStageOf(phase)));
        this.profiler.end(scope);
    }

    private static AvelRenderStage renderStageOf(AvelWorldPhase phase) {
        return switch (phase) {
            case BLOCK_ENTITIES -> AvelRenderStage.BLOCK_ENTITIES;
            case ENTITIES -> AvelRenderStage.ENTITIES;
            case TERRAIN_TRANSLUCENT -> AvelRenderStage.TERRAIN_TRANSLUCENT;
            default -> AvelRenderStage.TERRAIN_SOLID;
        };
    }

    private void enterShadowPass() {
        this.frameState.setShadowPass(true);
        this.frameState.setShadowPhase(AvelWorldPhase.TERRAIN_OPAQUE);
        this.drawUniforms.writeShadowPassFlag(true);
    }

    private void leaveShadowPass() {
        //#if MC < 26.3
        AvelMainTargetRedirect.restorePendingMainTarget();
        //#endif
        releaseVanillaShader();
        //#if MC >= 26.3
        //$$ AvelShadowEntities.endShadowPass();
        //#endif
        this.frameState.setShadowPass(false);
        this.frameState.setShadowPhase(null);
        this.drawUniforms.writeShadowPassFlag(false);
        this.drawUniforms.enterRenderStage(AvelRenderStage.NONE, AvelFrameLayout.SKY_OBJECT_NONE);
        this.drawUniforms.resetChunkOffset();
    }

    private boolean beginTerrain(ShadowView view) {
        if (!shouldDrawOpaqueTerrain() && !shouldDrawTranslucentTerrain()) return false;
        Vec3 camera = view.cameraPosition();
        boolean isSodiumDrawingTerrain = AvelSodiumCompat.beginShadowTerrain(view.modelView(), view.projection(), camera.x, camera.y, camera.z, this.terrainCasterBounds);
        if (!isSodiumDrawingTerrain) {
            AvelVanillaTerrain.beginShadow(view.modelView(), view.projection(), camera.x, camera.y, camera.z, this.terrainCasterBounds);
        }
        return isSodiumDrawingTerrain;
    }

    private static void endTerrain(boolean isSodiumDrawingTerrain) {
        if (isSodiumDrawingTerrain) AvelSodiumCompat.endShadowTerrain();
        AvelVanillaTerrain.endShadow();
    }

    private void drawEntities(Camera camera, ShadowView view, AvelShadowControlImpl casters, EntityGroup group) {
        double distance = Math.min(this.entityShadowDistance, AvelRuntimeManager.get().setting(AvelConfig.SHADOW_ENTITY_DISTANCE));
        if (distance <= 0.0) return;
        PackCasters packEntities = packCasters("shadowEntities", "shadowPlayer");
        if (packEntities == PackCasters.NONE && !casters.hasForcedEntityCasters()) return;
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "entities");
        enterCasterPhase(AvelWorldPhase.ENTITIES, AvelRenderStage.ENTITIES);
        AvelShadowEntities.renderEntities(camera, view.modelView(), view.projection(), packEntities, group, distance, casters, this.targets.shadowDirtyRegion());
        releaseVanillaShader();
        if (group != EntityGroup.PLAYER && AvelShadowEntities.drawsRetainedEntities(packEntities)) {
            AvelShadowEntities.renderRetainedEntities(camera, view.modelView(), view.projection(), distance);
        }
        this.profiler.end(scope);
    }

    private void drawBlockEntities(Camera camera, ShadowView view, AvelShadowControlImpl casters) {
        PackCasters packBlockEntities = packCasters("shadowBlockEntities", "shadowLightBlockEntities");
        double blockEntityDistance = Math.min(this.entityShadowDistance, AvelRuntimeManager.get().setting(AvelConfig.SHADOW_BLOCK_ENTITY_DISTANCE));
        if (blockEntityDistance <= 0.0 || packBlockEntities == PackCasters.NONE && !casters.hasForcedBlockEntityCasters()) return;
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "block_entities");
        enterCasterPhase(AvelWorldPhase.BLOCK_ENTITIES, AvelRenderStage.BLOCK_ENTITIES);
        AvelShadowEntities.renderBlockEntities(camera, view.modelView(), view.projection(), packBlockEntities, blockEntityDistance, casters, this.targets.shadowDirtyRegion());
        releaseVanillaShader();
        this.profiler.end(scope);
    }

    private PackCasters packCasters(String allFlag, String selectedFlag) {
        if (this.properties.flag(allFlag, true)) return PackCasters.ALL;
        return this.properties.flag(selectedFlag, false) ? PackCasters.LIGHTS_OR_PLAYER : PackCasters.NONE;
    }

    private void enterCasterPhase(AvelWorldPhase phase, AvelRenderStage stage) {
        releaseVanillaShader();
        this.frameState.setShadowPhase(phase);
        this.drawUniforms.enterRenderStage(stage, AvelFrameLayout.SKY_OBJECT_NONE);
        this.drawUniforms.resetChunkOffset();
    }

    private boolean shouldDrawOpaqueTerrain() {
        return this.properties.flag("shadowTerrain", true);
    }

    private boolean shouldDrawTranslucentTerrain() {
        return this.properties.flag("shadowTranslucent", true);
    }

    private static double entityShadowDistance(AvelPack pack) {
        float renderDistanceMultiplier = pack.constants().number("shadowDistanceRenderMul", UNSET_RENDER_DISTANCE_MULTIPLIER);
        float entityDistanceMultiplier = pack.constants().number("entityShadowDistanceMul", NEUTRAL_DISTANCE_MULTIPLIER);
        float renderScale = renderDistanceMultiplier < 0.0f ? NEUTRAL_DISTANCE_MULTIPLIER : renderDistanceMultiplier;
        float entityScale = entityDistanceMultiplier < 0.0f ? NEUTRAL_DISTANCE_MULTIPLIER : entityDistanceMultiplier;
        return pack.constants().number("shadowDistance", DEFAULT_SHADOW_DISTANCE) * renderScale * entityScale;
    }

    private static double terrainShadowDistance(AvelPack pack) {
        float renderDistanceMultiplier = pack.constants().number("shadowDistanceRenderMul", UNSET_RENDER_DISTANCE_MULTIPLIER);
        if (renderDistanceMultiplier < 0.0f) return Double.POSITIVE_INFINITY;
        return pack.constants().number("shadowDistance", DEFAULT_SHADOW_DISTANCE) * renderDistanceMultiplier;
    }

    private static AvelShadowCasterBounds terrainCasterBounds(AvelPack pack, double maxCasterDistance) {
        double shadowDistance = terrainShadowDistance(pack);
        String culling = pack.properties().flags().get(SHADOW_CULLING_FLAG);
        if (culling != null && culling.trim().equalsIgnoreCase(REVERSED_CULLING)) {
            double voxelDistance = pack.constants().number("voxelDistance", DEFAULT_VOXEL_DISTANCE);
            return new AvelShadowCasterBounds(Math.min(Math.max(shadowDistance, voxelDistance), maxCasterDistance), voxelDistance);
        }
        double maxDistance = Math.min(shadowDistance, maxCasterDistance);
        boolean isCulled = pack.properties().flag(SHADOW_CULLING_FLAG, true);
        double unculledDistance = isCulled ? AvelShadowCasterBounds.NEVER_UNCULLED : maxDistance;
        return new AvelShadowCasterBounds(maxDistance, unculledDistance);
    }

    private record ShadowView(Matrix4fc modelView, Matrix4fc projection, Vec3 cameraPosition) {
    }

    //#if MC >= 26.3
    //$$ private static void drawOpaqueTerrain(ShadowView view, boolean isSodiumDrawingTerrain, AvelShadowControlImpl casters, int regionHalf) {
        //$$ if (isSodiumDrawingTerrain) {
            //$$ if (casters.castsShadow(ChunkSectionLayer.SOLID) || casters.castsShadow(ChunkSectionLayer.CUTOUT)) {
                //$$ AvelSodiumCompat.renderOpaqueShadowTerrain(regionHalf);
            //$$ }
            //$$ return;
        //$$ }
        //$$ if (regionHalf == SECOND_SHADOW_REGION_HALF || !casters.castsShadow(ChunkSectionLayer.SOLID) && !casters.castsShadow(ChunkSectionLayer.CUTOUT)) {
            //$$ return;
        //$$ }
        //$$ drawVanillaGroup(view, ChunkSectionLayerGroup.OPAQUE);
    //$$ }
//$$
    //$$ private boolean castsTranslucentTerrain(AvelShadowControlImpl casters) {
        //$$ return shouldDrawTranslucentTerrain() && casters.castsShadow(ChunkSectionLayer.TRANSLUCENT);
    //$$ }
//$$
    //$$ private void drawTranslucentTerrain(ShadowView view, boolean isSodiumDrawingTerrain) {
        //$$ int scope = this.profiler.begin(AvelProfileKind.SHADOW, "translucent");
        //$$ enterCasterPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelRenderStage.TERRAIN_TRANSLUCENT);
        //$$ if (isSodiumDrawingTerrain) AvelSodiumCompat.renderTranslucentShadowTerrain();
        //$$ else drawVanillaGroup(view, ChunkSectionLayerGroup.TRANSLUCENT);
        //$$ this.profiler.end(scope);
    //$$ }
//$$
    //$$ private static void drawVanillaGroup(ShadowView view, ChunkSectionLayerGroup group) {
        //$$ Minecraft minecraft = Minecraft.getInstance();
        //$$ RenderTarget target = minecraft.getMainRenderTarget();
        //$$ ChunkSectionsToRender draws = AvelVanillaTerrain.prepareShadowDraws(view.modelView(), true);
        //$$ GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        //$$ GpuTextureView atlas = minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
        //$$ try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Avel shadow terrain", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            //$$ RenderSystem.bindDefaultUniforms(pass);
            //$$ draws.renderGroup(group, pass, sampler, atlas, false);
        //$$ }
    //$$ }
    //#else
    private static void drawOpaqueTerrain(ShadowView view, boolean isSodiumDrawingTerrain, AvelShadowControlImpl casters, int regionHalf) {
        if (isSodiumDrawingTerrain) {
            if (casters.castsShadow(RenderType.solid()) || casters.castsShadow(RenderType.cutoutMipped()) || casters.castsShadow(RenderType.cutout())) {
                AvelSodiumCompat.renderOpaqueShadowTerrain(regionHalf);
            }
            return;
        }
        if (regionHalf == SECOND_SHADOW_REGION_HALF) return;
        for (RenderType layer : List.of(RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout())) {
            if (casters.castsShadow(layer)) drawVanillaLayer(layer, view);
        }
    }

    private boolean castsTranslucentTerrain(AvelShadowControlImpl casters) {
        return shouldDrawTranslucentTerrain() && casters.castsShadow(RenderType.translucent());
    }

    private void drawTranslucentTerrain(ShadowView view, boolean isSodiumDrawingTerrain) {
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "translucent");
        enterCasterPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelRenderStage.TERRAIN_TRANSLUCENT);
        if (isSodiumDrawingTerrain) AvelSodiumCompat.renderTranslucentShadowTerrain();
        else drawVanillaLayer(RenderType.translucent(), view);
        this.profiler.end(scope);
    }

    private static void drawVanillaLayer(RenderType layer, ShadowView view) {
        Vec3 camera = view.cameraPosition();
        AvelVanillaTerrain.renderLayer(layer, view.modelView(), view.projection(), camera.x, camera.y, camera.z);
    }
    //#endif
    //#if MC >= 1.21.1 && MC < 26.3

    private void drawSubLevels(ShadowView view) {
        if (!AvelSableShadowCasters.hasSubLevels()) return;
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "sublevels");
        this.targets.shadowDirtyRegion().markUnbounded();
        enterCasterPhase(AvelWorldPhase.TERRAIN_OPAQUE, AvelRenderStage.TERRAIN_SOLID);
        AvelSableShadowCasters.drawShadowCasters(view.modelView(), view.projection(), view.cameraPosition());
        releaseVanillaShader();
        this.profiler.end(scope);
    }
    //#endif
}
