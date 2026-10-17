package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.compat.chaoslib.AvelChaosLib;
import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.scene.AvelShadowControlImpl;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShaderBinding;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.pass.AvelPassChains;
import dev.elifian.avel.common.runtime.pass.AvelRenderStage;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.render.AvelShadowEntities.PackCasters;
import dev.elifian.avel.common.world.render.AvelShadowEntities;
import dev.elifian.avel.common.world.terrain.AvelShadowCasterBounds;
import dev.elifian.avel.common.world.terrain.AvelVanillaTerrain;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

public final class AvelShadowPass {
    private static final String SHADOW_PASS = "shadow";
    private static final int MINIMUM_SHADOW_COLOR_BUFFERS = 2;
    private static final float DEFAULT_SHADOW_DISTANCE = 160.0f;
    private static final float DEFAULT_VOXEL_DISTANCE = 160.0f;
    private static final float UNSET_RENDER_DISTANCE_MULTIPLIER = -1.0f;
    private static final float NEUTRAL_ENTITY_DISTANCE_MULTIPLIER = 1.0f;
    private static final String SHADOW_CULLING_FLAG = "shadow.culling";
    private static final String REVERSED_CULLING = "reversed";

    private final AvelPackProperties properties;
    private final AvelStandardUniforms standardUniforms;
    private final AvelEvents events;
    private final AvelTargets targets;
    private final AvelFrameState frameState;
    private final AvelDrawUniforms drawUniforms;
    private final AvelVanillaShaderBinding vanillaShaderBinding;
    private final AvelPassChains passChains;
    private final double entityShadowDistance;
    private final AvelProfiler profiler;
    private final AvelShadowCasterBounds terrainCasterBounds;

    public AvelShadowPass(AvelPack pack, AvelStandardUniforms standardUniforms, AvelEvents events,
            AvelTargets targets, AvelFrameState frameState, AvelDrawUniforms drawUniforms,
            AvelVanillaShaderBinding vanillaShaderBinding, AvelPassChains passChains, double maxCasterDistance,
            AvelProfiler profiler) {
        this.profiler = profiler;
        this.properties = pack.properties();
        this.standardUniforms = standardUniforms;
        this.events = events;
        this.targets = targets;
        this.frameState = frameState;
        this.drawUniforms = drawUniforms;
        this.vanillaShaderBinding = vanillaShaderBinding;
        this.passChains = passChains;
        this.entityShadowDistance = Math.min(entityShadowDistance(pack), maxCasterDistance);
        this.terrainCasterBounds = terrainCasterBounds(pack, maxCasterDistance);
    }

    public void render(Camera camera) {
        ShadowView view = new ShadowView(this.standardUniforms.shadowModelView(),
                this.standardUniforms.shadowProjection(), camera.getPosition());
        this.events.beforePass(SHADOW_PASS, AvelStage.SHADOW);
        this.passChains.dispatchShadowCompute();
        this.targets.clearShadowTargets(MINIMUM_SHADOW_COLOR_BUFFERS);
        enterShadowPass();
        this.events.shadowPassBegin(this.standardUniforms.shadowModelView(), this.standardUniforms.shadowProjection());
        boolean isSodiumDrawingTerrain = false;
        try {
            isSodiumDrawingTerrain = beginTerrain(view);
            drawShadowCasters(camera, view, isSodiumDrawingTerrain);
        } finally {
            endTerrain(isSodiumDrawingTerrain);
            leaveShadowPass();
        }
        this.events.shadowPassEnd();
        this.events.afterPass(SHADOW_PASS, AvelStage.SHADOW);
        this.passChains.run(AvelProgramKind.SHADOWCOMP, AvelStage.SHADOW_COMPUTE);
    }

    private void drawShadowCasters(Camera camera, ShadowView view, boolean isSodiumDrawingTerrain) {
        AvelShadowControlImpl casters = AvelRuntimeManager.get().shadowControl();
        if (shouldDrawOpaqueTerrain()) {
            int scope = this.profiler.begin(AvelProfileKind.SHADOW, "terrain");
            drawOpaqueTerrain(view, isSodiumDrawingTerrain, casters);
            this.profiler.end(scope);
            int geometryScope = this.profiler.begin(AvelProfileKind.SHADOW, "geometry");
            AvelRuntimeManager.get().geometrySources().drawShadowCasters(view.modelView(), view.projection());
            this.profiler.end(geometryScope);
        }
        drawEntities(camera, view, casters);
        drawModCasters(camera, view, false);
        this.vanillaShaderBinding.release();
        int copiesScope = this.profiler.begin(AvelProfileKind.SHADOW, "copies");
        this.targets.copyShadowDepth();
        this.profiler.end(copiesScope);
        if (shouldDrawTranslucentTerrain() && casters.castsShadow(RenderType.translucent())) {
            int scope = this.profiler.begin(AvelProfileKind.SHADOW, "translucent");
            this.frameState.setShadowPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT);
            drawTranslucentTerrain(view, isSodiumDrawingTerrain);
            this.profiler.end(scope);
        }
        drawModCasters(camera, view, true);
        this.vanillaShaderBinding.release();
        int finishScope = this.profiler.begin(AvelProfileKind.SHADOW, "copies");
        this.targets.finishShadowPass();
        this.profiler.end(finishScope);
    }

    private void drawModCasters(Camera camera, ShadowView view, boolean isTranslucentPass) {
        AvelRuntimeManager.get().phaseRenderers().drawShadowCasters(isTranslucentPass, camera, view.modelView(),
                view.projection(), phase -> enterCasterPhase(phase, renderStageOf(phase)));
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
        this.vanillaShaderBinding.release();
        this.frameState.setShadowPass(false);
        this.frameState.setShadowPhase(null);
        this.drawUniforms.writeShadowPassFlag(false);
        this.drawUniforms.enterRenderStage(AvelRenderStage.NONE, AvelFrameLayout.SKY_OBJECT_NONE);
        this.drawUniforms.resetChunkOffset();
    }

    private boolean beginTerrain(ShadowView view) {
        if (!shouldDrawOpaqueTerrain() && !shouldDrawTranslucentTerrain()) {
            return false;
        }
        Vec3 camera = view.cameraPosition();
        boolean isSodiumDrawingTerrain = AvelSodiumCompat.beginShadowTerrain(view.modelView(), view.projection(),
                camera.x, camera.y, camera.z, this.terrainCasterBounds);
        if (!isSodiumDrawingTerrain) {
            AvelVanillaTerrain.beginShadow(view.modelView(), view.projection(), camera.x, camera.y, camera.z,
                    this.terrainCasterBounds);
        }
        return isSodiumDrawingTerrain;
    }

    private static void endTerrain(boolean isSodiumDrawingTerrain) {
        if (isSodiumDrawingTerrain) {
            AvelSodiumCompat.endShadowTerrain();
        }
        AvelVanillaTerrain.endShadow();
    }

    private static void drawOpaqueTerrain(ShadowView view, boolean isSodiumDrawingTerrain,
            AvelShadowControlImpl casters) {
        if (isSodiumDrawingTerrain) {
            if (casters.castsShadow(RenderType.solid()) || casters.castsShadow(RenderType.cutoutMipped())
                    || casters.castsShadow(RenderType.cutout())) {
                AvelSodiumCompat.renderOpaqueShadowTerrain();
            }
            return;
        }
        for (RenderType layer : List.of(RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout())) {
            if (casters.castsShadow(layer)) {
                drawVanillaLayer(layer, view);
            }
        }
    }

    private static void drawTranslucentTerrain(ShadowView view, boolean isSodiumDrawingTerrain) {
        if (isSodiumDrawingTerrain) {
            AvelSodiumCompat.renderTranslucentShadowTerrain();
            return;
        }
        drawVanillaLayer(RenderType.translucent(), view);
    }

    private static void drawVanillaLayer(RenderType layer, ShadowView view) {
        Vec3 camera = view.cameraPosition();
        AvelVanillaTerrain.renderLayer(layer, view.modelView(), view.projection(), camera.x, camera.y, camera.z);
    }

    private void drawEntities(Camera camera, ShadowView view, AvelShadowControlImpl casters) {
        if (this.entityShadowDistance <= 0.0) {
            return;
        }
        PackCasters packEntities = packCasters("shadowEntities", "shadowPlayer");
        if (packEntities != PackCasters.NONE || casters.hasForcedEntityCasters()) {
            int scope = this.profiler.begin(AvelProfileKind.SHADOW, "entities");
            enterCasterPhase(AvelWorldPhase.ENTITIES, AvelRenderStage.ENTITIES);
            AvelShadowEntities.renderEntities(camera, view.modelView(), view.projection(), packEntities,
                    this.entityShadowDistance, casters);
            this.vanillaShaderBinding.release();
            if (packEntities == PackCasters.ALL && AvelChaosLib.isPresent()) {
                AvelShadowEntities.renderRetainedEntities(camera, view.modelView(), view.projection());
            }
            this.profiler.end(scope);
        }
        PackCasters packBlockEntities = packCasters("shadowBlockEntities", "shadowLightBlockEntities");
        if (packBlockEntities != PackCasters.NONE || casters.hasForcedBlockEntityCasters()) {
            int scope = this.profiler.begin(AvelProfileKind.SHADOW, "block_entities");
            enterCasterPhase(AvelWorldPhase.BLOCK_ENTITIES, AvelRenderStage.BLOCK_ENTITIES);
            AvelShadowEntities.renderBlockEntities(camera, view.modelView(), view.projection(), packBlockEntities,
                    this.entityShadowDistance, casters);
            this.vanillaShaderBinding.release();
            this.profiler.end(scope);
        }
    }

    private PackCasters packCasters(String allFlag, String selectedFlag) {
        if (this.properties.flag(allFlag, true)) {
            return PackCasters.ALL;
        }
        return this.properties.flag(selectedFlag, false) ? PackCasters.LIGHTS_OR_PLAYER : PackCasters.NONE;
    }

    private void enterCasterPhase(AvelWorldPhase phase, AvelRenderStage stage) {
        this.vanillaShaderBinding.release();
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
        float renderDistanceMultiplier = pack.constants().number("shadowDistanceRenderMul",
                UNSET_RENDER_DISTANCE_MULTIPLIER);
        float entityDistanceMultiplier = pack.constants().number("entityShadowDistanceMul",
                NEUTRAL_ENTITY_DISTANCE_MULTIPLIER);
        boolean hasEntityDistanceMultiplier = entityDistanceMultiplier >= 0.0f
                && entityDistanceMultiplier != NEUTRAL_ENTITY_DISTANCE_MULTIPLIER;
        float distanceScale = hasEntityDistanceMultiplier ? renderDistanceMultiplier * entityDistanceMultiplier
                : renderDistanceMultiplier;
        if (distanceScale < 0.0f) {
            return Double.POSITIVE_INFINITY;
        }
        return pack.constants().number("shadowDistance", DEFAULT_SHADOW_DISTANCE) * distanceScale;
    }

    private static double terrainShadowDistance(AvelPack pack) {
        float renderDistanceMultiplier = pack.constants().number("shadowDistanceRenderMul",
                UNSET_RENDER_DISTANCE_MULTIPLIER);
        if (renderDistanceMultiplier < 0.0f) {
            return Double.POSITIVE_INFINITY;
        }
        return pack.constants().number("shadowDistance", DEFAULT_SHADOW_DISTANCE) * renderDistanceMultiplier;
    }

    private static AvelShadowCasterBounds terrainCasterBounds(AvelPack pack, double maxCasterDistance) {
        double shadowDistance = terrainShadowDistance(pack);
        String culling = pack.properties().flags().get(SHADOW_CULLING_FLAG);
        if (culling != null && culling.trim().equalsIgnoreCase(REVERSED_CULLING)) {
            double voxelDistance = pack.constants().number("voxelDistance", DEFAULT_VOXEL_DISTANCE);
            return new AvelShadowCasterBounds(Math.min(Math.max(shadowDistance, voxelDistance), maxCasterDistance),
                    voxelDistance);
        }
        double maxDistance = Math.min(shadowDistance, maxCasterDistance);
        boolean isCulled = pack.properties().flag(SHADOW_CULLING_FLAG, true);
        double unculledDistance = isCulled ? AvelShadowCasterBounds.NEVER_UNCULLED : maxDistance;
        return new AvelShadowCasterBounds(maxDistance, unculledDistance);
    }

    private record ShadowView(Matrix4fc modelView, Matrix4fc projection, Vec3 cameraPosition) {
    }
}
