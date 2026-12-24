package dev.elifian.avel.common.runtime.shadow;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.scene.AvelShadowControlImpl;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.host.AvelTerrainBackend;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.draw.AvelPhaseRenderers;
import dev.elifian.avel.common.runtime.draw.AvelRenderStage;
import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities.EntityGroup;
import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities.PackCasters;
import dev.elifian.avel.common.runtime.texture.target.AvelShadowDirtyRegion;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowMatrices;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowMatrices.CacheUpdate;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.pipeline.RenderTarget;
//$$ import com.mojang.blaze3d.systems.RenderSystem;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import com.mojang.renderpearl.api.textures.FilterMode;
//$$ import com.mojang.renderpearl.api.textures.GpuSampler;
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//$$ import java.util.Optional;
//$$ import java.util.OptionalDouble;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
//$$ import net.minecraft.client.renderer.texture.TextureAtlas;
//#else
import java.util.List;
import net.minecraft.client.renderer.RenderType;
//#endif

/**
 * The game side of the shadow pass: pass state and events, terrain culling for the shadow view and every kind of
 * caster with the pack's caster flags and distances.
 */
public final class AvelShadowHost implements AvelShadowScene.Host {
    private static final String SHADOW_PASS = "shadow";
    private static final String DISTORTION_CONSTANT = "shadowDistortion";
    private static final float DEFAULT_SHADOW_DISTANCE = 160.0f;
    private static final float DEFAULT_VOXEL_DISTANCE = 160.0f;
    private static final float UNSET_RENDER_DISTANCE_MULTIPLIER = -1.0f;
    private static final float NEUTRAL_DISTANCE_MULTIPLIER = 1.0f;
    private static final String SHADOW_CULLING_FLAG = "shadow.culling";
    private static final String REVERSED_CULLING = "reversed";

    private final AvelPackProperties properties;
    private final AvelShadowMatrices shadowMatrices;
    private final AvelEvents events;
    private final AvelFrameState frameState;
    private final AvelDrawUniforms drawUniforms;
    private final AvelFrameWriter frame;
    //#if MC < 26.3
    /** Lets go of the vanilla shader the host draw binding holds, so shadow casters bind their own. */
    private final Runnable shaderRelease;
    //#endif
    private final float distortion;
    private final double entityShadowDistance;
    private final AvelProfiler profiler;
    private final AvelShadowCasterBounds terrainCasterBounds;
    private Camera camera;

//#if MC >= 26.3
    //$$ public AvelShadowHost(AvelPack pack, AvelStandardUniforms standardUniforms, AvelEvents events, AvelFrameState frameState, AvelDrawUniforms drawUniforms, AvelFrameWriter frame, double maxCasterDistance, AvelProfiler profiler) {
//#else
    public AvelShadowHost(AvelPack pack, AvelStandardUniforms standardUniforms, AvelEvents events, AvelFrameState frameState, AvelDrawUniforms drawUniforms, AvelFrameWriter frame, Runnable shaderRelease, double maxCasterDistance, AvelProfiler profiler) {
//#endif
        this.profiler = profiler;
        this.properties = pack.properties();
        this.shadowMatrices = standardUniforms.shadowMatrices();
        this.events = events;
        this.frameState = frameState;
        this.drawUniforms = drawUniforms;
        this.frame = frame;
        //#if MC < 26.3
        this.shaderRelease = shaderRelease;
        //#endif
        this.distortion = pack.constants().number(DISTORTION_CONSTANT, Float.NaN);
        this.entityShadowDistance = Math.min(entityShadowDistance(pack), maxCasterDistance);
        this.terrainCasterBounds = terrainCasterBounds(pack, maxCasterDistance);
    }

    @Override
    public CacheUpdate plannedUpdate() {
        return this.shadowMatrices.cacheUpdate();
    }

    @Override
    public void disableCache() {
        this.shadowMatrices.disableCache();
    }

    @Override
    public int entityCadence() {
        return AvelRuntimeManager.get().setting(AvelConfig.SHADOW_ENTITY_CADENCE);
    }

    @Override
    public boolean redrawsOwnCasters() {
        return this.shadowMatrices.redrawsOwnCasters();
    }

    @Override
    public float distortion() {
        return this.distortion;
    }

    @Override
    public boolean drawsTerrain() {
        return shouldDrawOpaqueTerrain() || shouldDrawTranslucentTerrain();
    }

    @Override
    public void beginPass() {
        this.camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        this.events.beforePass(SHADOW_PASS, AvelStage.SHADOW);
    }

    @Override
    public void enterPass() {
        this.frameState.setShadowPass(true);
        this.frameState.setShadowPhase(AvelWorldPhase.TERRAIN_OPAQUE);
        this.drawUniforms.writeShadowPassFlag(true);
        //#if MC >= 26.3
        //$$ this.drawUniforms.setShadowProjection(this.shadowMatrices.projection());
        //#endif
        this.events.shadowPassBegin(this.shadowMatrices.modelView(), this.shadowMatrices.projection());
    }

    @Override
    public void beginDirtyRegion(AvelShadowDirtyRegion dirtyRegion) {
        Vec3 cameraPosition = this.camera.getPosition();
        dirtyRegion.begin(this.shadowMatrices.modelView(), this.shadowMatrices.projection(), cameraPosition.x, cameraPosition.y, cameraPosition.z);
    }

    @Override
    public void leavePass() {
        releaseShader();
        //#if MC >= 26.3
        //$$ AvelShadowEntities.endShadowPass();
        //#endif
        this.frameState.setShadowPass(false);
        this.frameState.setShadowPhase(null);
        this.drawUniforms.writeShadowPassFlag(false);
        this.drawUniforms.enterRenderStage(AvelRenderStage.NONE, AvelFrameLayout.SKY_OBJECT_NONE);
        this.drawUniforms.resetChunkOffset();
    }

    @Override
    public void endPass(CacheUpdate performed) {
        this.shadowMatrices.commit(performed);
        this.events.shadowPassEnd();
        this.events.afterPass(SHADOW_PASS, AvelStage.SHADOW);
    }

    @Override
    public boolean beginTerrain(View view) {
        if (!drawsTerrain()) return false;
        Vec3 cameraPosition = this.camera.getPosition();
        Matrix4fc modelView = modelView(view);
        Matrix4fc projection = projection(view);
        boolean isSodiumDrawingTerrain = AvelWorld.terrainBackend().beginShadowTerrain(modelView, projection, cameraPosition.x, cameraPosition.y, cameraPosition.z, this.terrainCasterBounds);
        if (!isSodiumDrawingTerrain) AvelVanillaTerrain.beginShadow(modelView, projection, cameraPosition.x, cameraPosition.y, cameraPosition.z, this.terrainCasterBounds);
        return isSodiumDrawingTerrain;
    }

    @Override
    public void endTerrain(boolean isSodiumDrawingTerrain) {
        if (isSodiumDrawingTerrain) AvelWorld.terrainBackend().endShadowTerrain();
        AvelVanillaTerrain.endShadow();
    }

    /** The second half of a split update draws no skirt or geometry sources: the first half drew them whole. */
    @Override
    public void drawOpaqueTerrain(View view, boolean isSodiumDrawingTerrain, CacheUpdate update) {
        if (!shouldDrawOpaqueTerrain()) return;
        boolean drawsGeometry = update != CacheUpdate.SECOND_HALF;
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "terrain");
        drawOpaqueTerrain(view, isSodiumDrawingTerrain, AvelRuntimeManager.get().shadowControl(), regionHalf(update));
        if (drawsGeometry) drawTerrainSkirt(view);
        this.profiler.end(scope);
        if (drawsGeometry) {
            int geometryScope = this.profiler.begin(AvelProfileKind.SHADOW, "geometry");
            AvelRuntimeManager.get().geometrySources().drawShadowCasters(modelView(view), projection(view));
            this.profiler.end(geometryScope);
        }
    }

    @Override
    public boolean castsTranslucentTerrain() {
        return shouldDrawTranslucentTerrain() && castsTranslucentTerrain(AvelRuntimeManager.get().shadowControl());
    }

    @Override
    public void drawTranslucentTerrain(View view, boolean isSodiumDrawingTerrain) {
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "translucent");
        enterCasterPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelRenderStage.TERRAIN_TRANSLUCENT);
        if (isSodiumDrawingTerrain) AvelWorld.terrainBackend().renderTranslucentShadowTerrain();
        else drawVanillaTranslucentTerrain(view);
        this.profiler.end(scope);
    }

    @Override
    public void drawEntities(EntityGroup group, AvelShadowDirtyRegion dirtyRegion) {
        AvelShadowControlImpl casters = AvelRuntimeManager.get().shadowControl();
        double distance = Math.min(this.entityShadowDistance, AvelRuntimeManager.get().setting(AvelConfig.SHADOW_ENTITY_DISTANCE));
        if (distance <= 0.0) return;
        PackCasters packEntities = packCasters("shadowEntities", "shadowPlayer");
        if (packEntities == PackCasters.NONE && !casters.hasForcedEntityCasters()) return;
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "entities");
        enterCasterPhase(AvelWorldPhase.ENTITIES, AvelRenderStage.ENTITIES);
        AvelShadowEntities.renderEntities(this.camera, this.shadowMatrices.modelView(), this.shadowMatrices.projection(), packEntities, group, distance, casters, dirtyRegion);
        releaseShader();
        if (group != EntityGroup.PLAYER && AvelShadowEntities.drawsRetainedCasters(packEntities)) {
            AvelShadowEntities.renderRetainedEntities(this.camera, this.shadowMatrices.modelView(), this.shadowMatrices.projection(), distance);
        }
        this.profiler.end(scope);
    }

    @Override
    public void drawBlockEntities(AvelShadowDirtyRegion dirtyRegion) {
        AvelShadowControlImpl casters = AvelRuntimeManager.get().shadowControl();
        PackCasters packBlockEntities = packCasters("shadowBlockEntities", "shadowLightBlockEntities");
        double blockEntityDistance = Math.min(this.entityShadowDistance, AvelRuntimeManager.get().setting(AvelConfig.SHADOW_BLOCK_ENTITY_DISTANCE));
        if (blockEntityDistance <= 0.0 || packBlockEntities == PackCasters.NONE && !casters.hasForcedBlockEntityCasters()) return;
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "block_entities");
        enterCasterPhase(AvelWorldPhase.BLOCK_ENTITIES, AvelRenderStage.BLOCK_ENTITIES);
        AvelShadowEntities.renderBlockEntities(this.camera, this.shadowMatrices.modelView(), this.shadowMatrices.projection(), packBlockEntities, blockEntityDistance, casters, dirtyRegion);
        releaseShader();
        if (AvelShadowEntities.drawsRetainedCasters(packBlockEntities)) {
            AvelShadowEntities.renderRetainedBlockEntities(this.camera, this.shadowMatrices.modelView(), this.shadowMatrices.projection(), blockEntityDistance);
        }
        this.profiler.end(scope);
    }

    @Override
    public void drawModCasters(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion) {
        AvelPhaseRenderers phaseRenderers = AvelRuntimeManager.get().phaseRenderers();
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "mod_casters");
        if (!isTranslucentPass) phaseRenderers.collectShadowBounds(dirtyRegion);
        phaseRenderers.drawShadowCasters(isTranslucentPass, this.camera, this.shadowMatrices.modelView(), this.shadowMatrices.projection(), phase -> enterCasterPhase(phase, renderStageOf(phase)));
        this.profiler.end(scope);
    }

    @Override
    public void drawSubLevels(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion) {
        //#if MC >= 1.21.1 && MC < 26.3
        drawSableSubLevels(isTranslucentPass, dirtyRegion);
        //#endif
    }

    @Override
    public void beginStaticCasters(boolean drawsFreshView) {
        if (drawsFreshView) this.shadowMatrices.writeStaticMatrices(this.frame);
        //#if MC >= 26.3
        //$$ this.drawUniforms.setShadowProjection(this.shadowMatrices.staticProjection());
        //#endif
        //#if MC >= 1.21.1 && MC < 26.3
        AvelSableShadowCasters.beginStaticCasters();
        //#endif
        this.frameState.setShadowPhase(AvelWorldPhase.TERRAIN_OPAQUE);
    }

    @Override
    public void endStaticCasters(boolean drawsFreshView) {
        //#if MC >= 1.21.1 && MC < 26.3
        AvelSableShadowCasters.endStaticCasters();
        //#endif
        //#if MC >= 26.3
        //$$ this.drawUniforms.setShadowProjection(this.shadowMatrices.projection());
        //#endif
        if (drawsFreshView) this.shadowMatrices.writeLiveMatrices(this.frame);
    }

    @Override
    public void releaseShader() {
        //#if MC < 26.3
        this.shaderRelease.run();
        //#endif
    }

    private Matrix4fc modelView(View view) {
        return view == View.LIVE ? this.shadowMatrices.modelView() : this.shadowMatrices.staticModelView();
    }

    private Matrix4fc projection(View view) {
        return view == View.LIVE ? this.shadowMatrices.projection() : this.shadowMatrices.staticProjection();
    }

    private static int regionHalf(CacheUpdate update) {
        return switch (update) {
            case FIRST_HALF -> AvelTerrainBackend.FIRST_SHADOW_REGION_HALF;
            case SECOND_HALF -> AvelTerrainBackend.SECOND_SHADOW_REGION_HALF;
            default -> AvelTerrainBackend.ALL_SHADOW_REGIONS;
        };
    }

    private void drawTerrainSkirt(View view) {
        enterCasterPhase(AvelWorldPhase.BLOCK_ENTITIES, AvelRenderStage.BLOCK_ENTITIES);
        AvelShadowSkirt.render(modelView(view), projection(view), this.camera.getPosition(), this.terrainCasterBounds.maxDistance());
        enterCasterPhase(AvelWorldPhase.TERRAIN_OPAQUE, AvelRenderStage.TERRAIN_SOLID);
    }

    private static AvelRenderStage renderStageOf(AvelWorldPhase phase) {
        return switch (phase) {
            case BLOCK_ENTITIES -> AvelRenderStage.BLOCK_ENTITIES;
            case ENTITIES -> AvelRenderStage.ENTITIES;
            case TERRAIN_TRANSLUCENT -> AvelRenderStage.TERRAIN_TRANSLUCENT;
            default -> AvelRenderStage.TERRAIN_SOLID;
        };
    }

    private PackCasters packCasters(String allFlag, String selectedFlag) {
        if (this.properties.flag(allFlag, true)) return PackCasters.ALL;
        return this.properties.flag(selectedFlag, false) ? PackCasters.LIGHTS_OR_PLAYER : PackCasters.NONE;
    }

    private void enterCasterPhase(AvelWorldPhase phase, AvelRenderStage stage) {
        releaseShader();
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

    //#if MC >= 26.3
    //$$ private void drawOpaqueTerrain(View view, boolean isSodiumDrawingTerrain, AvelShadowControlImpl casters, int regionHalf) {
        //$$ if (isSodiumDrawingTerrain) {
            //$$ if (casters.castsShadow(ChunkSectionLayer.SOLID) || casters.castsShadow(ChunkSectionLayer.CUTOUT)) {
                //$$ AvelWorld.terrainBackend().renderOpaqueShadowTerrain(regionHalf);
            //$$ }
            //$$ return;
        //$$ }
        //$$ if (regionHalf == AvelTerrainBackend.SECOND_SHADOW_REGION_HALF || !casters.castsShadow(ChunkSectionLayer.SOLID) && !casters.castsShadow(ChunkSectionLayer.CUTOUT)) {
            //$$ return;
        //$$ }
        //$$ drawVanillaGroup(modelView(view), ChunkSectionLayerGroup.OPAQUE);
    //$$ }
//$$
    //$$ private static boolean castsTranslucentTerrain(AvelShadowControlImpl casters) {
        //$$ return casters.castsShadow(ChunkSectionLayer.TRANSLUCENT);
    //$$ }
//$$
    //$$ private void drawVanillaTranslucentTerrain(View view) {
        //$$ drawVanillaGroup(modelView(view), ChunkSectionLayerGroup.TRANSLUCENT);
    //$$ }
//$$
    //$$ private static void drawVanillaGroup(Matrix4fc modelView, ChunkSectionLayerGroup group) {
        //$$ Minecraft minecraft = Minecraft.getInstance();
        //$$ RenderTarget target = minecraft.getMainRenderTarget();
        //$$ ChunkSectionsToRender draws = AvelVanillaTerrain.prepareShadowDraws(modelView, true);
        //$$ GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        //$$ GpuTextureView atlas = minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
        //$$ try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Avel shadow terrain", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            //$$ RenderSystem.bindDefaultUniforms(pass);
            //$$ draws.renderGroup(group, pass, sampler, atlas, false);
        //$$ }
    //$$ }
    //#else
    private void drawOpaqueTerrain(View view, boolean isSodiumDrawingTerrain, AvelShadowControlImpl casters, int regionHalf) {
        if (isSodiumDrawingTerrain) {
            if (casters.castsShadow(RenderType.solid()) || casters.castsShadow(RenderType.cutoutMipped()) || casters.castsShadow(RenderType.cutout())) {
                AvelWorld.terrainBackend().renderOpaqueShadowTerrain(regionHalf);
            }
            return;
        }
        if (regionHalf == AvelTerrainBackend.SECOND_SHADOW_REGION_HALF) return;
        for (RenderType layer : List.of(RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout())) {
            if (casters.castsShadow(layer)) drawVanillaLayer(layer, view);
        }
    }

    private static boolean castsTranslucentTerrain(AvelShadowControlImpl casters) {
        return casters.castsShadow(RenderType.translucent());
    }

    private void drawVanillaTranslucentTerrain(View view) {
        drawVanillaLayer(RenderType.translucent(), view);
    }

    private void drawVanillaLayer(RenderType layer, View view) {
        Vec3 cameraPosition = this.camera.getPosition();
        AvelVanillaTerrain.renderLayer(layer, modelView(view), projection(view), cameraPosition.x, cameraPosition.y, cameraPosition.z);
    }
    //#endif

    //#if MC >= 1.21.1 && MC < 26.3
    /** The scene asks for translucent sublevels only where translucent terrain casts. */
    private void drawSableSubLevels(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion) {
        if (!isTranslucentPass && !shouldDrawOpaqueTerrain() || !AvelSableShadowCasters.hasSubLevels()) return;
        int scope = this.profiler.begin(AvelProfileKind.SHADOW, "sublevels");
        dirtyRegion.markUnbounded();
        if (isTranslucentPass) enterCasterPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelRenderStage.TERRAIN_TRANSLUCENT);
        else enterCasterPhase(AvelWorldPhase.TERRAIN_OPAQUE, AvelRenderStage.TERRAIN_SOLID);
        AvelSableShadowCasters.drawShadowCasters(isTranslucentPass, this.shadowMatrices.modelView(), this.shadowMatrices.projection(), this.camera.getPosition());
        releaseShader();
        this.profiler.end(scope);
    }
    //#endif
}
