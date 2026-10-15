package dev.elifian.chaoslumen.common.runtime.frame;

import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumCompat;
import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumProgramTakeover;
import dev.elifian.chaoslumen.common.mixin.render.client.pipeline.GameRendererAccessor;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.profiler.LumenCpuWork;
import dev.elifian.chaoslumen.common.profiler.LumenProfileKind;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.draw.LumenDrawUniforms;
import dev.elifian.chaoslumen.common.runtime.draw.LumenVanillaShaderBinding;
import dev.elifian.chaoslumen.common.runtime.effect.LumenCenterDepth;
import dev.elifian.chaoslumen.common.runtime.effect.LumenFsrUpscaler;
import dev.elifian.chaoslumen.common.runtime.effect.LumenSceneDepthMerge;
import dev.elifian.chaoslumen.common.runtime.effect.LumenShadowPass;
import dev.elifian.chaoslumen.common.runtime.effect.LumenSkyOverride;
import dev.elifian.chaoslumen.common.runtime.effect.LumenTemporalUpscaler;
import dev.elifian.chaoslumen.common.runtime.material.LumenMaterialRegistryImpl;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import dev.elifian.chaoslumen.common.runtime.pack.LumenLoadingStatus;
import dev.elifian.chaoslumen.common.runtime.pack.LumenShaderWarmup;
import dev.elifian.chaoslumen.common.runtime.pack.LumenWorldLoading;
import dev.elifian.chaoslumen.common.runtime.pass.LumenImageClears;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPassChains;
import dev.elifian.chaoslumen.common.runtime.pass.LumenRenderStage;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.runtime.program.LumenUniformBlocks;
import dev.elifian.chaoslumen.common.runtime.texture.LumenStorageBuffers;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenStandardUniforms;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

public final class LumenFrameScheduler {
    private static final int NO_TEXTURE = 0;
    private static final String OPAQUE_GBUFFERS_PASS = "gbuffers";
    private static final String TRANSLUCENT_GBUFFERS_PASS = "gbuffers_translucent";
    private static final String SHADOW_PROFILE_SCOPE = "shadow";
    private static final int MINIMUM_VIEW_SIZE = 1;
    private static final float OPAQUE_ALPHA = 1.0f;

    private final float renderScale;
    private final int shadowCadence;
    private final boolean mainHandCarriesBrighterLight;
    private final ChaosGpuExecutor executor;
    private final LumenEvents events;
    private final LumenMaterialRegistryImpl materials;
    private final LumenProgramLibrary library;
    private final LumenFrameState frameState;
    private final LumenUniformBlocks uniformBlocks;
    private final LumenFrameWriter frame;
    private final LumenDrawUniforms drawUniforms;
    private final LumenStandardUniforms standardUniforms;
    private final LumenTargets targets;
    private final LumenStorageBuffers storageBuffers;
    private final LumenImageClears imageClears;
    private final LumenSkyOverride skyOverride;
    private final LumenMainTargetRedirect mainTarget;
    private final LumenVanillaShaderBinding vanillaShaderBinding;
    private final LumenPassChains passChains;
    private final LumenSceneDepthMerge sceneDepthMerge;
    private final LumenCenterDepth centerDepth;
    private final LumenShadowPass shadowPass;
    private final LumenFsrUpscaler upscaler;
    private final Consumer<String> problemReporter;
    private final LumenProfiler profiler;
    private final ChaosGpuHostState hostStateBeforePasses = new ChaosGpuHostState();
    private final float[] fogClearColor = new float[4];
    private int frameCounter;
    private boolean haveSetupPassesRun;
    private boolean drawsShadowMap;
    private boolean hasLoggedPhaseFailure;
    private ResourceLocation reportedDimension;
    private int reportedTargetWidth;
    private int reportedTargetHeight;
    private LumenShaderWarmup shaderWarmup = LumenShaderWarmup.DONE;

    public LumenFrameScheduler(float renderScale, int shadowCadence, LumenPackProperties properties,
            ChaosGpuExecutor executor, LumenEvents events, LumenMaterialRegistryImpl materials,
            LumenProgramLibrary library, LumenFrameState frameState, LumenUniformBlocks uniformBlocks,
            LumenDrawUniforms drawUniforms, LumenStandardUniforms standardUniforms, LumenTargets targets,
            LumenStorageBuffers storageBuffers, LumenImageClears imageClears, LumenSkyOverride skyOverride,
            LumenMainTargetRedirect mainTarget, LumenVanillaShaderBinding vanillaShaderBinding,
            LumenPassChains passChains, LumenSceneDepthMerge sceneDepthMerge, LumenCenterDepth centerDepth,
            LumenShadowPass shadowPass, LumenFsrUpscaler upscaler, Consumer<String> problemReporter,
            LumenProfiler profiler) {
        this.upscaler = upscaler;
        this.renderScale = renderScale;
        this.shadowCadence = shadowCadence;
        this.mainHandCarriesBrighterLight = properties.flag("oldHandLight", true);
        this.executor = executor;
        this.events = events;
        this.materials = materials;
        this.library = library;
        this.frameState = frameState;
        this.uniformBlocks = uniformBlocks;
        this.frame = uniformBlocks.frame();
        this.drawUniforms = drawUniforms;
        this.standardUniforms = standardUniforms;
        this.targets = targets;
        this.storageBuffers = storageBuffers;
        this.imageClears = imageClears;
        this.skyOverride = skyOverride;
        this.mainTarget = mainTarget;
        this.vanillaShaderBinding = vanillaShaderBinding;
        this.passChains = passChains;
        this.sceneDepthMerge = sceneDepthMerge;
        this.centerDepth = centerDepth;
        this.shadowPass = shadowPass;
        this.problemReporter = problemReporter;
        this.profiler = profiler;
    }

    public void enterPhase(LumenWorldPhase phase, LumenFrameInput frameInput) {
        this.profiler.beforeWorldPhase(phase);
        runPhaseIfFrameActive(phase, frameInput);
        if (this.profiler.isProfiling()) {
            this.profiler.afterWorldPhase(phase, hasEnteredGbuffersPhase(phase));
        }
    }

    public boolean prepareProgramsForCurrentLevel() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null || preparePrograms(level);
    }

    public void prepareProgramsForLevelBeingLoaded() {
        LumenWorldLoading.JoiningDimension joining = LumenWorldLoading.singleplayerJoiningDimension();
        if (joining != null) {
            preparePrograms(joining.dimension(), joining.effects());
        }
    }

    public LumenLoadingStatus loadingStatus() {
        return this.shaderWarmup.isDone() ? null : this.shaderWarmup.status();
    }

    private boolean hasEnteredGbuffersPhase(LumenWorldPhase phase) {
        return this.frameState.isFrameActive() && this.frameState.isGbuffersPhase()
                && this.frameState.worldPhase() == phase;
    }

    private void runPhaseIfFrameActive(LumenWorldPhase phase, LumenFrameInput frameInput) {
        if (phase == LumenWorldPhase.FRAME_BEGIN) {
            this.vanillaShaderBinding.release();
            this.frameState.setFrameActive(false);
        } else if (!this.frameState.isFrameActive()) {
            return;
        }
        try {
            runPhase(phase, frameInput);
        } catch (RuntimeException exception) {
            reportPhaseFailure(phase, exception);
            this.mainTarget.restoreMainTarget();
        }
    }

    private void runPhase(LumenWorldPhase phase, LumenFrameInput frameInput) {
        switch (phase) {
            case FRAME_BEGIN -> beginFrame(frameInput);
            case DEFERRED -> runDeferredPasses();
            case COMPOSITE -> endGbuffers();
            case FINAL -> runCompositeAndFinalPasses();
            case HAND -> beginSolidHand();
            case HAND_TRANSLUCENT -> enterGbuffersPhase(phase, LumenRenderStage.HAND_TRANSLUCENT);
            case SKY -> enterFoggedGbuffersPhase(phase, LumenRenderStage.SKY);
            case TERRAIN_OPAQUE -> enterFoggedGbuffersPhase(phase, LumenRenderStage.TERRAIN_SOLID);
            case ENTITIES -> {
                copyDepthSnapshot(LumenTargets.DEPTH_OPAQUE_TERRAIN);
                enterGbuffersPhase(phase, LumenRenderStage.ENTITIES);
            }
            case BLOCK_ENTITIES -> {
                enterGbuffersPhase(phase, LumenRenderStage.BLOCK_ENTITIES);
            }
            case DESTROY_OVERLAY -> enterGbuffersPhase(phase, LumenRenderStage.DESTROY);
            case ENTITIES_TRANSLUCENT -> enterGbuffersPhase(phase, LumenRenderStage.ENTITIES);
            case TERRAIN_TRANSLUCENT -> enterGbuffersPhase(phase, LumenRenderStage.TERRAIN_TRANSLUCENT);
            case TRIPWIRE -> enterGbuffersPhase(phase, LumenRenderStage.TRIPWIRE);
            case PARTICLES -> enterGbuffersPhase(phase, LumenRenderStage.PARTICLES);
            case CLOUDS -> enterGbuffersPhase(phase, LumenRenderStage.CLOUDS);
            case WEATHER -> enterGbuffersPhase(phase, LumenRenderStage.RAIN_SNOW);
            case WORLD_BORDER -> enterGbuffersPhase(phase, LumenRenderStage.WORLD_BORDER);
            default -> endFrame();
        }
    }

    private void reportPhaseFailure(LumenWorldPhase phase, RuntimeException exception) {
        if (!this.hasLoggedPhaseFailure) {
            this.hasLoggedPhaseFailure = true;
            ChaosLumen.LOGGER.error("Shader pack phase {} failed", phase, exception);
        }
        this.problemReporter.accept("Phase " + phase + " failed: " + exception);
    }

    private void beginFrame(LumenFrameInput frameInput) {
        ClientLevel level = Minecraft.getInstance().level;
        if (frameInput == null || level == null || !preparePrograms(level)) {
            return;
        }
        ResourceLocation dimension = level.dimension().location();
        if (!dimension.equals(this.reportedDimension)) {
            this.reportedDimension = dimension;
            this.events.dimensionChanged(dimension, this.library.dimensionFolder());
        }
        this.library.selectElementVariantsForFrame(this.events);
        this.skyOverride.resetForFrame();
        this.frameState.setDeferredPassesRun(false);
        int width = scaledViewSize(frameInput.width);
        int height = scaledViewSize(frameInput.height);
        LumenTemporalUpscaler temporal = this.upscaler.activeTemporal();
        if (temporal != null) {
            temporal.beginFrame(frameInput, width, frameInput.width);
            this.targets.markDepthSampled(LumenTargets.DEPTH_WITHOUT_TRANSLUCENTS);
            this.targets.markDepthSampled(LumenTargets.DEPTH_OPAQUE_TERRAIN);
            this.drawUniforms.setJitter(2.0F * temporal.jitterX() / width, 2.0F * temporal.jitterY() / height);
        } else {
            this.drawUniforms.setJitter(0.0F, 0.0F);
        }
        this.executor.captureHostState(this.hostStateBeforePasses, ChaosGpuHostState.ALL);
        try {
            resizeTargets(width, height);
            int uniformsScope = this.profiler.beginCpu(LumenCpuWork.FRAME_UNIFORMS);
            writeFrameUniforms(frameInput, level, width, height);
            this.profiler.end(uniformsScope);
            startFrame();
            this.imageClears.clearImages();
            this.targets.clearFrame(fogClearColor());
            runFrameStartPasses(frameInput);
        } finally {
            restoreStateAfterPasses();
        }
        this.frameCounter++;
        this.events.beforePass(OPAQUE_GBUFFERS_PASS, LumenStage.GBUFFERS_OPAQUE);
    }

    private boolean preparePrograms(ClientLevel level) {
        return preparePrograms(level.dimension().location(), level.dimensionType().effectsLocation());
    }

    private boolean preparePrograms(ResourceLocation dimension, ResourceLocation effects) {
        ResourceLocation referenceDimension = LumenRuntimeManager.get().dimensionReference(dimension);
        if (this.library.selectDimension(dimension, referenceDimension, effects)) {
            this.shaderWarmup.finishStarted();
            this.shaderWarmup = collectShaderWarmup();
        }
        compileShaderWarmup();
        return this.shaderWarmup.isDone();
    }

    private void compileShaderWarmup() {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        if (!manager.setting(LumenConfig.SHOW_LOADING_PROGRESS)) {
            this.shaderWarmup.compileAll();
        } else if (manager.setting(LumenConfig.WARMUP_ON_WORLD_LOAD) && LumenWorldLoading.isLoadingScreenShown()) {
            this.shaderWarmup.compileWithinLoadingScreenBudget();
        } else {
            this.shaderWarmup.compileWithinFrameBudget();
        }
    }

    public void finishShaderWarmup() {
        this.shaderWarmup.finishStarted();
    }

    private LumenShaderWarmup collectShaderWarmup() {
        LumenShaderWarmup.Builder warmup = new LumenShaderWarmup.Builder();
        GameRendererAccessor gameRenderer = (GameRendererAccessor) Minecraft.getInstance().gameRenderer;
        this.vanillaShaderBinding.collectDrawCompilations(gameRenderer.chaoslumen$shaders().values(), warmup);
        if (LumenSodiumCompat.isSodiumPresent()) {
            this.library.collectTerrainCompilations(warmup, LumenSodiumProgramTakeover.terrainVertexLayout());
        }
        this.library.collectPassCompilations(warmup);
        LumenRuntimeManager.get().geometrySources().collectCompilations(this.library, warmup);
        return warmup.build();
    }

    private int scaledViewSize(int windowSize) {
        return Math.max(MINIMUM_VIEW_SIZE, Math.round(windowSize * this.renderScale()));
    }

    private float renderScale() {
        return LumenRuntimeManager.get().settingsPreview().renderScale(this.renderScale);
    }

    private void resizeTargets(int width, int height) {
        this.targets.resize(width, height);
        if (width != this.reportedTargetWidth || height != this.reportedTargetHeight) {
            this.reportedTargetWidth = width;
            this.reportedTargetHeight = height;
            this.events.targetsResized(width, height);
        }
        if (this.storageBuffers != null) {
            this.storageBuffers.resize(width, height);
        }
    }

    private void writeFrameUniforms(LumenFrameInput frameInput, ClientLevel level, int width, int height) {
        this.drawsShadowMap = this.standardUniforms.writeFrameUniforms(this.frame, frameInput, this.renderScale(),
                this.frameCounter, width, height, this.frameCounter % this.shadowCadence == 0);
        LumenMaterialIds.beginFrame(this.frame, this.materials, this.mainHandCarriesBrighterLight);
        this.uniformBlocks.writeBiomeUniforms(level, frameInput.camera.getPosition());
        this.drawUniforms.resetForFrame(blockAtlasTextureId(), frameInput.modelView);
        int customScope = this.profiler.beginCpu(LumenCpuWork.CUSTOM_UNIFORMS);
        this.uniformBlocks.evaluateCustomUniforms();
        this.profiler.end(customScope);
        int providerScope = this.profiler.beginCpu(LumenCpuWork.UNIFORM_PROVIDERS);
        this.uniformBlocks.updateProviderUniforms(frameInput.partialTick, this.profiler);
        this.profiler.end(providerScope);
        this.library.selectInjectionsForFrame();
        int uploadScope = this.profiler.beginCpu(LumenCpuWork.UNIFORM_UPLOAD);
        this.uniformBlocks.uploadCustomUniforms();
        this.uniformBlocks.uploadFrameChanges();
        this.profiler.end(uploadScope);
    }

    private static int blockAtlasTextureId() {
        return Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId();
    }

    private void startFrame() {
        this.frameState.setFrameActive(true);
        this.frameState.setWorldPhase(LumenWorldPhase.FRAME_BEGIN);
        this.frameState.setGbuffersPhase(false);
    }

    private float[] fogClearColor() {
        float[] fogColor = this.frame.read("fogColor");
        if (fogColor == null) {
            return null;
        }
        this.fogClearColor[0] = fogColor[0];
        this.fogClearColor[1] = fogColor[1];
        this.fogClearColor[2] = fogColor[2];
        this.fogClearColor[3] = OPAQUE_ALPHA;
        return this.fogClearColor;
    }

    private void runFrameStartPasses(LumenFrameInput frameInput) {
        if (!this.haveSetupPassesRun) {
            this.haveSetupPassesRun = true;
            this.passChains.run(LumenProgramKind.SETUP, LumenStage.SETUP);
        }
        this.passChains.run(LumenProgramKind.BEGIN, LumenStage.BEGIN);
        if (this.drawsShadowMap && this.library.hasShadowPass()) {
            int shadowScope = this.profiler.begin(LumenProfileKind.SHADOW, SHADOW_PROFILE_SCOPE);
            this.shadowPass.render(frameInput.camera);
            this.profiler.end(shadowScope);
        }
        this.passChains.run(LumenProgramKind.PREPARE, LumenStage.PREPARE);
    }

    private void enterFoggedGbuffersPhase(LumenWorldPhase phase, LumenRenderStage stage) {
        enterGbuffersPhase(phase, stage);
        this.standardUniforms.writeFogUniforms(this.frame);
    }

    private void enterGbuffersPhase(LumenWorldPhase phase, LumenRenderStage stage) {
        this.vanillaShaderBinding.release();
        this.frameState.setWorldPhase(phase);
        this.frameState.setGbuffersPhase(true);
        if (!this.frameState.isShadowPass()) {
            this.mainTarget.redirectToGbuffers();
        }
        this.drawUniforms.enterRenderStage(stage, skyObjectOf(phase));
        this.drawUniforms.resetChunkOffset();
    }

    private static int skyObjectOf(LumenWorldPhase phase) {
        return switch (phase) {
            case CLOUDS -> LumenFrameLayout.SKY_OBJECT_CLOUDS;
            case WEATHER -> LumenFrameLayout.SKY_OBJECT_WEATHER;
            default -> LumenFrameLayout.SKY_OBJECT_NONE;
        };
    }

    private void runDeferredPasses() {
        this.vanillaShaderBinding.release();
        this.events.afterPass(OPAQUE_GBUFFERS_PASS, LumenStage.GBUFFERS_OPAQUE);
        this.executor.captureHostState(this.hostStateBeforePasses, ChaosGpuHostState.ALL);
        try {
            this.targets.copyDepthInto(LumenTargets.DEPTH_WITHOUT_TRANSLUCENTS);
            this.sceneDepthMerge.merge();
            this.passChains.run(LumenProgramKind.DEFERRED, LumenStage.DEFERRED);
        } finally {
            restoreStateAfterPasses();
        }
        this.frameState.setWorldPhase(LumenWorldPhase.DEFERRED);
        this.frameState.setDeferredPassesRun(true);
        this.events.beforePass(TRANSLUCENT_GBUFFERS_PASS, LumenStage.GBUFFERS_TRANSLUCENT);
    }

    private void copyDepthSnapshot(int depthIndex) {
        if (!this.drawUniforms.isJittered()) {
            return;
        }
        this.vanillaShaderBinding.release();
        this.executor.captureHostState(this.hostStateBeforePasses, ChaosGpuHostState.ALL);
        try {
            this.targets.copyDepthInto(depthIndex);
        } finally {
            restoreStateAfterPasses();
        }
    }

    private void beginSolidHand() {
        this.vanillaShaderBinding.release();
        this.executor.captureHostState(this.hostStateBeforePasses, ChaosGpuHostState.ALL);
        try {
            this.targets.copyDepthInto(LumenTargets.DEPTH_WITHOUT_HAND);
        } finally {
            restoreStateAfterPasses();
        }
        enterGbuffersPhase(LumenWorldPhase.HAND, LumenRenderStage.HAND_SOLID);
    }

    public int copyTranslucentDepth() {
        if (!this.frameState.isFrameActive() || this.frameState.isShadowPass()) {
            return NO_TEXTURE;
        }
        this.vanillaShaderBinding.release();
        this.executor.captureHostState(this.hostStateBeforePasses, ChaosGpuHostState.ALL);
        try {
            return ChaosGlInterop.id(this.targets.copyTranslucentDepth());
        } finally {
            restoreStateAfterPasses();
        }
    }

    private void endGbuffers() {
        this.vanillaShaderBinding.release();
        this.frameState.setWorldPhase(LumenWorldPhase.COMPOSITE);
        this.frameState.setGbuffersPhase(false);
        this.mainTarget.restoreMainTarget();
        this.events.afterPass(TRANSLUCENT_GBUFFERS_PASS, LumenStage.GBUFFERS_TRANSLUCENT);
    }

    private void runCompositeAndFinalPasses() {
        this.vanillaShaderBinding.release();
        this.frameState.setGbuffersPhase(false);
        this.frameState.setWorldPhase(LumenWorldPhase.FINAL);
        this.executor.captureHostState(this.hostStateBeforePasses, ChaosGpuHostState.ALL);
        try {
            if (this.centerDepth != null) {
                this.centerDepth.sample();
            }
            this.sceneDepthMerge.merge();
            this.passChains.run(LumenProgramKind.COMPOSITE, LumenStage.COMPOSITE);
            this.passChains.runFinal();
        } finally {
            restoreStateAfterPasses();
        }
    }

    private void endFrame() {
        this.vanillaShaderBinding.release();
        this.frameState.setFrameActive(false);
        this.frameState.setGbuffersPhase(false);
        this.frameState.setShadowPass(false);
        this.frameState.setWorldPhase(null);
    }

    private void restoreStateAfterPasses() {
        this.executor.restoreHostState(this.hostStateBeforePasses);
        this.mainTarget.restoreMainTarget();
    }
}
