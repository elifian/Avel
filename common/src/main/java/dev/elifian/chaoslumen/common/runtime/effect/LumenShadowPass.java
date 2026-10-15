package dev.elifian.chaoslumen.common.runtime.effect;

import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.compat.chaoslib.LumenChaosLib;
import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumCompat;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.profiler.LumenProfileKind;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenShadowControlImpl;
import dev.elifian.chaoslumen.common.runtime.draw.LumenDrawUniforms;
import dev.elifian.chaoslumen.common.runtime.draw.LumenVanillaShaderBinding;
import dev.elifian.chaoslumen.common.runtime.frame.LumenFrameState;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPassChains;
import dev.elifian.chaoslumen.common.runtime.pass.LumenRenderStage;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenStandardUniforms;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.render.LumenShadowEntities.PackCasters;
import dev.elifian.chaoslumen.common.world.render.LumenShadowEntities;
import dev.elifian.chaoslumen.common.world.terrain.LumenShadowCasterBounds;
import dev.elifian.chaoslumen.common.world.terrain.LumenVanillaTerrain;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

public final class LumenShadowPass {
    private static final String SHADOW_PASS = "shadow";
    private static final int MINIMUM_SHADOW_COLOR_BUFFERS = 2;
    private static final float DEFAULT_SHADOW_DISTANCE = 160.0f;
    private static final float DEFAULT_VOXEL_DISTANCE = 160.0f;
    private static final float UNSET_RENDER_DISTANCE_MULTIPLIER = -1.0f;
    private static final float NEUTRAL_ENTITY_DISTANCE_MULTIPLIER = 1.0f;
    private static final String SHADOW_CULLING_FLAG = "shadow.culling";
    private static final String REVERSED_CULLING = "reversed";

    private final LumenPackProperties properties;
    private final LumenStandardUniforms standardUniforms;
    private final LumenEvents events;
    private final LumenTargets targets;
    private final LumenFrameState frameState;
    private final LumenDrawUniforms drawUniforms;
    private final LumenVanillaShaderBinding vanillaShaderBinding;
    private final LumenPassChains passChains;
    private final double entityShadowDistance;
    private final LumenProfiler profiler;
    private final LumenShadowCasterBounds terrainCasterBounds;

    public LumenShadowPass(LumenPack pack, LumenStandardUniforms standardUniforms, LumenEvents events,
            LumenTargets targets, LumenFrameState frameState, LumenDrawUniforms drawUniforms,
            LumenVanillaShaderBinding vanillaShaderBinding, LumenPassChains passChains, double maxCasterDistance,
            LumenProfiler profiler) {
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
        this.events.beforePass(SHADOW_PASS, LumenStage.SHADOW);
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
        this.events.afterPass(SHADOW_PASS, LumenStage.SHADOW);
        this.passChains.run(LumenProgramKind.SHADOWCOMP, LumenStage.SHADOW_COMPUTE);
    }

    private void drawShadowCasters(Camera camera, ShadowView view, boolean isSodiumDrawingTerrain) {
        LumenShadowControlImpl casters = LumenRuntimeManager.get().shadowControl();
        if (shouldDrawOpaqueTerrain()) {
            int scope = this.profiler.begin(LumenProfileKind.SHADOW, "terrain");
            drawOpaqueTerrain(view, isSodiumDrawingTerrain, casters);
            this.profiler.end(scope);
            int geometryScope = this.profiler.begin(LumenProfileKind.SHADOW, "geometry");
            LumenRuntimeManager.get().geometrySources().drawShadowCasters(view.modelView(), view.projection());
            this.profiler.end(geometryScope);
        }
        drawEntities(camera, view, casters);
        drawModCasters(camera, view, false);
        this.vanillaShaderBinding.release();
        int copiesScope = this.profiler.begin(LumenProfileKind.SHADOW, "copies");
        this.targets.copyShadowDepth();
        this.profiler.end(copiesScope);
        if (shouldDrawTranslucentTerrain() && casters.castsShadow(RenderType.translucent())) {
            int scope = this.profiler.begin(LumenProfileKind.SHADOW, "translucent");
            this.frameState.setShadowPhase(LumenWorldPhase.TERRAIN_TRANSLUCENT);
            drawTranslucentTerrain(view, isSodiumDrawingTerrain);
            this.profiler.end(scope);
        }
        drawModCasters(camera, view, true);
        this.vanillaShaderBinding.release();
        int finishScope = this.profiler.begin(LumenProfileKind.SHADOW, "copies");
        this.targets.finishShadowPass();
        this.profiler.end(finishScope);
    }

    private void drawModCasters(Camera camera, ShadowView view, boolean isTranslucentPass) {
        LumenRuntimeManager.get().phaseRenderers().drawShadowCasters(isTranslucentPass, camera, view.modelView(),
                view.projection(), phase -> enterCasterPhase(phase, renderStageOf(phase)));
    }

    private static LumenRenderStage renderStageOf(LumenWorldPhase phase) {
        return switch (phase) {
            case BLOCK_ENTITIES -> LumenRenderStage.BLOCK_ENTITIES;
            case ENTITIES -> LumenRenderStage.ENTITIES;
            case TERRAIN_TRANSLUCENT -> LumenRenderStage.TERRAIN_TRANSLUCENT;
            default -> LumenRenderStage.TERRAIN_SOLID;
        };
    }

    private void enterShadowPass() {
        this.frameState.setShadowPass(true);
        this.frameState.setShadowPhase(LumenWorldPhase.TERRAIN_OPAQUE);
        this.drawUniforms.writeShadowPassFlag(true);
    }

    private void leaveShadowPass() {
        this.vanillaShaderBinding.release();
        this.frameState.setShadowPass(false);
        this.frameState.setShadowPhase(null);
        this.drawUniforms.writeShadowPassFlag(false);
        this.drawUniforms.enterRenderStage(LumenRenderStage.NONE, LumenFrameLayout.SKY_OBJECT_NONE);
        this.drawUniforms.resetChunkOffset();
    }

    private boolean beginTerrain(ShadowView view) {
        if (!shouldDrawOpaqueTerrain() && !shouldDrawTranslucentTerrain()) {
            return false;
        }
        Vec3 camera = view.cameraPosition();
        boolean isSodiumDrawingTerrain = LumenSodiumCompat.beginShadowTerrain(view.modelView(), view.projection(),
                camera.x, camera.y, camera.z, this.terrainCasterBounds);
        if (!isSodiumDrawingTerrain) {
            LumenVanillaTerrain.beginShadow(view.modelView(), view.projection(), camera.x, camera.y, camera.z,
                    this.terrainCasterBounds);
        }
        return isSodiumDrawingTerrain;
    }

    private static void endTerrain(boolean isSodiumDrawingTerrain) {
        if (isSodiumDrawingTerrain) {
            LumenSodiumCompat.endShadowTerrain();
        }
        LumenVanillaTerrain.endShadow();
    }

    private static void drawOpaqueTerrain(ShadowView view, boolean isSodiumDrawingTerrain,
            LumenShadowControlImpl casters) {
        if (isSodiumDrawingTerrain) {
            if (casters.castsShadow(RenderType.solid()) || casters.castsShadow(RenderType.cutoutMipped())
                    || casters.castsShadow(RenderType.cutout())) {
                LumenSodiumCompat.renderOpaqueShadowTerrain();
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
            LumenSodiumCompat.renderTranslucentShadowTerrain();
            return;
        }
        drawVanillaLayer(RenderType.translucent(), view);
    }

    private static void drawVanillaLayer(RenderType layer, ShadowView view) {
        Vec3 camera = view.cameraPosition();
        LumenVanillaTerrain.renderLayer(layer, view.modelView(), view.projection(), camera.x, camera.y, camera.z);
    }

    private void drawEntities(Camera camera, ShadowView view, LumenShadowControlImpl casters) {
        if (this.entityShadowDistance <= 0.0) {
            return;
        }
        PackCasters packEntities = packCasters("shadowEntities", "shadowPlayer");
        if (packEntities != PackCasters.NONE || casters.hasForcedEntityCasters()) {
            int scope = this.profiler.begin(LumenProfileKind.SHADOW, "entities");
            enterCasterPhase(LumenWorldPhase.ENTITIES, LumenRenderStage.ENTITIES);
            LumenShadowEntities.renderEntities(camera, view.modelView(), view.projection(), packEntities,
                    this.entityShadowDistance, casters);
            this.vanillaShaderBinding.release();
            if (packEntities == PackCasters.ALL && LumenChaosLib.isPresent()) {
                LumenShadowEntities.renderRetainedEntities(camera, view.modelView(), view.projection());
            }
            this.profiler.end(scope);
        }
        PackCasters packBlockEntities = packCasters("shadowBlockEntities", "shadowLightBlockEntities");
        if (packBlockEntities != PackCasters.NONE || casters.hasForcedBlockEntityCasters()) {
            int scope = this.profiler.begin(LumenProfileKind.SHADOW, "block_entities");
            enterCasterPhase(LumenWorldPhase.BLOCK_ENTITIES, LumenRenderStage.BLOCK_ENTITIES);
            LumenShadowEntities.renderBlockEntities(camera, view.modelView(), view.projection(), packBlockEntities,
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

    private void enterCasterPhase(LumenWorldPhase phase, LumenRenderStage stage) {
        this.vanillaShaderBinding.release();
        this.frameState.setShadowPhase(phase);
        this.drawUniforms.enterRenderStage(stage, LumenFrameLayout.SKY_OBJECT_NONE);
        this.drawUniforms.resetChunkOffset();
    }

    private boolean shouldDrawOpaqueTerrain() {
        return this.properties.flag("shadowTerrain", true);
    }

    private boolean shouldDrawTranslucentTerrain() {
        return this.properties.flag("shadowTranslucent", true);
    }

    private static double entityShadowDistance(LumenPack pack) {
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

    private static double terrainShadowDistance(LumenPack pack) {
        float renderDistanceMultiplier = pack.constants().number("shadowDistanceRenderMul",
                UNSET_RENDER_DISTANCE_MULTIPLIER);
        if (renderDistanceMultiplier < 0.0f) {
            return Double.POSITIVE_INFINITY;
        }
        return pack.constants().number("shadowDistance", DEFAULT_SHADOW_DISTANCE) * renderDistanceMultiplier;
    }

    private static LumenShadowCasterBounds terrainCasterBounds(LumenPack pack, double maxCasterDistance) {
        double shadowDistance = terrainShadowDistance(pack);
        String culling = pack.properties().flags().get(SHADOW_CULLING_FLAG);
        if (culling != null && culling.trim().equalsIgnoreCase(REVERSED_CULLING)) {
            double voxelDistance = pack.constants().number("voxelDistance", DEFAULT_VOXEL_DISTANCE);
            return new LumenShadowCasterBounds(Math.min(Math.max(shadowDistance, voxelDistance), maxCasterDistance),
                    voxelDistance);
        }
        double maxDistance = Math.min(shadowDistance, maxCasterDistance);
        boolean isCulled = pack.properties().flag(SHADOW_CULLING_FLAG, true);
        double unculledDistance = isCulled ? LumenShadowCasterBounds.NEVER_UNCULLED : maxDistance;
        return new LumenShadowCasterBounds(maxDistance, unculledDistance);
    }

    private record ShadowView(Matrix4fc modelView, Matrix4fc projection, Vec3 cameraPosition) {
    }
}
