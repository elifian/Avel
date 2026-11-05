package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.profiler.AvelCpuWork;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.effect.AvelCenterDepth;
import dev.elifian.avel.common.runtime.effect.AvelFsrUpscaler;
import dev.elifian.avel.common.runtime.effect.AvelSceneDepthMerge;
import dev.elifian.avel.common.runtime.effect.AvelShadowPass;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.avel.common.runtime.effect.AvelTemporalUpscaler;
import dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.runtime.pack.AvelDimensionEffects;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.pack.AvelWorldLoading;
import dev.elifian.avel.common.runtime.pass.AvelImageClears;
import dev.elifian.avel.common.runtime.pass.AvelPassChains;
import dev.elifian.avel.common.runtime.pass.AvelRenderStage;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.texture.AvelStorageBuffers;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.world.AvelFrameInput;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
//#if MC < 26.3
import dev.elifian.avel.common.compat.sodium.AvelSodiumProgramTakeover;
import dev.elifian.avel.common.mixin.render.client.pipeline.GameRendererAccessor;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShaderBinding;
import dev.elifian.avel.common.runtime.region.AvelRegionPipeline;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
//#endif
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumTerrain;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

public final class AvelFrameScheduler {
    private static final int NO_TEXTURE = 0;
    private static final String OPAQUE_GBUFFERS_PASS = "gbuffers";
    private static final String TRANSLUCENT_GBUFFERS_PASS = "gbuffers_translucent";
    private static final String SHADOW_PROFILE_SCOPE = "shadow";
    private static final int MINIMUM_VIEW_SIZE = 1;
    private static final float OPAQUE_ALPHA = 1.0f;
    private static final int HOST_STATE_BEFORE_PASSES = ChaosGpuHostState.TEXTURE_UNIT | ChaosGpuHostState.RESET_BINDINGS | ChaosGpuHostState.RENDER_STATE;

    private final float renderScale;
    private final int shadowCadence;
    private final boolean mainHandCarriesBrighterLight;
    private final ChaosGpuExecutor executor;
    private final AvelEvents events;
    private final AvelMaterialRegistryImpl materials;
    private final AvelProgramLibrary library;
    private final AvelFrameState frameState;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelFrameWriter frame;
    private final AvelDrawUniforms drawUniforms;
    private final AvelStandardUniforms standardUniforms;
    private final AvelTargets targets;
    private final AvelStorageBuffers storageBuffers;
    private final AvelImageClears imageClears;
    private final AvelSkyOverride skyOverride;
    //#if MC < 26.3
    private final AvelMainTargetRedirect mainTarget;
    private final AvelVanillaShaderBinding vanillaShaderBinding;
    private final AvelRegionPipeline regionPipeline;
    //#endif
    private final AvelPassChains passChains;
    private final AvelSceneDepthMerge sceneDepthMerge;
    private final AvelCenterDepth centerDepth;
    private final AvelShadowPass shadowPass;
    private final AvelFsrUpscaler upscaler;
    private final Consumer<String> problemReporter;
    private final AvelProfiler profiler;
    private final ChaosGpuHostState hostStateBeforePasses = new ChaosGpuHostState();
    private final float[] fogClearColor = new float[4];
    private final AvelAdaptiveResolution adaptiveResolution = new AvelAdaptiveResolution();
    private float frameRenderScale;
    private int frameCounter;
    private int framesSinceShadowMap;
    private boolean haveSetupPassesRun;
    private boolean drawsShadowMap;
    private boolean hasLoggedPhaseFailure;
    private boolean hasCopiedOpaqueTerrainDepth;
    private ResourceLocation reportedDimension;
    private int reportedTargetWidth;
    private int reportedTargetHeight;
    private AvelShaderWarmup shaderWarmup = AvelShaderWarmup.DONE;

//#if MC >= 26.3
    //$$ public AvelFrameScheduler(float renderScale, int shadowCadence, AvelPackProperties properties, ChaosGpuExecutor executor, AvelEvents events, AvelMaterialRegistryImpl materials, AvelProgramLibrary library, AvelFrameState frameState, AvelUniformBlocks uniformBlocks, AvelDrawUniforms drawUniforms, AvelStandardUniforms standardUniforms, AvelTargets targets, AvelStorageBuffers storageBuffers, AvelImageClears imageClears, AvelSkyOverride skyOverride, AvelPassChains passChains, AvelSceneDepthMerge sceneDepthMerge, AvelCenterDepth centerDepth, AvelShadowPass shadowPass, AvelFsrUpscaler upscaler, Consumer<String> problemReporter, AvelProfiler profiler) {
//#else
    public AvelFrameScheduler(float renderScale, int shadowCadence, AvelPackProperties properties, ChaosGpuExecutor executor, AvelEvents events, AvelMaterialRegistryImpl materials, AvelProgramLibrary library, AvelFrameState frameState, AvelUniformBlocks uniformBlocks, AvelDrawUniforms drawUniforms, AvelStandardUniforms standardUniforms, AvelTargets targets, AvelStorageBuffers storageBuffers, AvelImageClears imageClears, AvelSkyOverride skyOverride, AvelMainTargetRedirect mainTarget, AvelVanillaShaderBinding vanillaShaderBinding, AvelRegionPipeline regionPipeline, AvelPassChains passChains, AvelSceneDepthMerge sceneDepthMerge, AvelCenterDepth centerDepth, AvelShadowPass shadowPass, AvelFsrUpscaler upscaler, Consumer<String> problemReporter, AvelProfiler profiler) {
//#endif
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
        //#if MC < 26.3
        this.mainTarget = mainTarget;
        //#endif
        //#if MC < 26.3
        this.vanillaShaderBinding = vanillaShaderBinding;
        //#endif
        //#if MC < 26.3
        this.regionPipeline = regionPipeline;
        //#endif
        this.passChains = passChains;
        this.sceneDepthMerge = sceneDepthMerge;
        this.centerDepth = centerDepth;
        this.shadowPass = shadowPass;
        this.problemReporter = problemReporter;
        this.profiler = profiler;
    }

    public void enterPhase(AvelWorldPhase phase, AvelFrameInput frameInput) {
        this.profiler.beforeWorldPhase(phase);
        runPhaseIfFrameActive(phase, frameInput);
        if (this.profiler.isProfiling()) this.profiler.afterWorldPhase(phase, hasEnteredGbuffersPhase(phase));
    }

    public boolean prepareProgramsForCurrentLevel() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null || preparePrograms(level);
    }

    public void prepareProgramsForLevelBeingLoaded() {
        AvelWorldLoading.JoiningDimension joining = AvelWorldLoading.singleplayerJoiningDimension();
        if (joining != null) preparePrograms(joining.dimension(), joining.effects());
    }

    public AvelLoadingStatus loadingStatus() {
        return this.shaderWarmup.isDone() ? null : this.shaderWarmup.status();
    }

    private boolean hasEnteredGbuffersPhase(AvelWorldPhase phase) {
        return this.frameState.isFrameActive() && this.frameState.isGbuffersPhase() && this.frameState.worldPhase() == phase;
    }

    private void runPhaseIfFrameActive(AvelWorldPhase phase, AvelFrameInput frameInput) {
        if (phase == AvelWorldPhase.FRAME_BEGIN) {
            releaseVanillaShader();
            this.frameState.setFrameActive(false);
        } else if (!this.frameState.isFrameActive()) {
            return;
        }
        try {
            runPhase(phase, frameInput);
        } catch (RuntimeException exception) {
            reportPhaseFailure(phase, exception);
            restoreMainTarget();
        }
    }

    private void runPhase(AvelWorldPhase phase, AvelFrameInput frameInput) {
        switch (phase) {
            case FRAME_BEGIN -> beginFrame(frameInput);
            case DEFERRED -> runDeferredPasses();
            case COMPOSITE -> endGbuffers();
            case FINAL -> runCompositeAndFinalPasses();
            case HAND -> {
                renderRegions();
                beginSolidHand();
            }
            case HAND_TRANSLUCENT -> enterGbuffersPhase(phase, AvelRenderStage.HAND_TRANSLUCENT);
            case SKY -> enterFoggedGbuffersPhase(phase, AvelRenderStage.SKY);
            case TERRAIN_OPAQUE -> enterFoggedGbuffersPhase(phase, AvelRenderStage.TERRAIN_SOLID);
            case ENTITIES -> {
                if (!this.hasCopiedOpaqueTerrainDepth) {
                    this.hasCopiedOpaqueTerrainDepth = true;
                    copyDepthSnapshot(AvelTargets.DEPTH_OPAQUE_TERRAIN);
                }
                enterGbuffersPhase(phase, AvelRenderStage.ENTITIES);
            }
            case BLOCK_ENTITIES -> {
                enterGbuffersPhase(phase, AvelRenderStage.BLOCK_ENTITIES);
            }
            case DESTROY_OVERLAY -> enterGbuffersPhase(phase, AvelRenderStage.DESTROY);
            case ENTITIES_TRANSLUCENT -> enterGbuffersPhase(phase, AvelRenderStage.ENTITIES);
            case TERRAIN_TRANSLUCENT -> enterGbuffersPhase(phase, AvelRenderStage.TERRAIN_TRANSLUCENT);
            case TRIPWIRE -> enterGbuffersPhase(phase, AvelRenderStage.TRIPWIRE);
            case PARTICLES -> enterGbuffersPhase(phase, AvelRenderStage.PARTICLES);
            case CLOUDS -> enterGbuffersPhase(phase, AvelRenderStage.CLOUDS);
            case WEATHER -> enterGbuffersPhase(phase, AvelRenderStage.RAIN_SNOW);
            case WORLD_BORDER -> enterGbuffersPhase(phase, AvelRenderStage.WORLD_BORDER);
            default -> endFrame();
        }
    }

    private void reportPhaseFailure(AvelWorldPhase phase, RuntimeException exception) {
        if (!this.hasLoggedPhaseFailure) {
            this.hasLoggedPhaseFailure = true;
            Avel.LOGGER.error("Shader pack phase {} failed", phase, exception);
        }
        this.problemReporter.accept("Phase " + phase + " failed: " + exception);
    }

    private void beginFrame(AvelFrameInput frameInput) {
        if (frameInput == null) return;
        ClientLevel level = frameInput.level;
        if (level == null || !preparePrograms(level)) return;
        ResourceLocation dimension = level.dimension().location();
        if (!dimension.equals(this.reportedDimension)) {
            this.reportedDimension = dimension;
            this.events.dimensionChanged(dimension, this.library.dimensionFolder());
        }
        this.library.selectElementVariantsForFrame(this.events);
        this.skyOverride.resetForFrame();
        this.frameState.setDeferredPassesRun(false);
        this.hasCopiedOpaqueTerrainDepth = false;
        //#if MC < 26.3
        this.regionPipeline.beginFrame();
        //#endif
        updateRenderScale();
        int width = scaledViewSize(frameInput.width);
        int height = scaledViewSize(frameInput.height);
        AvelTemporalUpscaler temporal = this.upscaler.activeTemporal();
        if (temporal != null) {
            temporal.beginFrame(frameInput, width, frameInput.width);
            this.targets.markDepthSampled(AvelTargets.DEPTH_WITHOUT_TRANSLUCENTS);
            this.targets.markDepthSampled(AvelTargets.DEPTH_OPAQUE_TERRAIN);
            this.drawUniforms.setJitter(2.0F * temporal.jitterX() / width, 2.0F * temporal.jitterY() / height);
        } else {
            this.drawUniforms.setJitter(0.0F, 0.0F);
        }
        this.executor.captureHostState(this.hostStateBeforePasses, HOST_STATE_BEFORE_PASSES);
        try {
            resizeTargets(width, height);
            int uniformsScope = this.profiler.beginCpu(AvelCpuWork.FRAME_UNIFORMS);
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
        this.events.beforePass(OPAQUE_GBUFFERS_PASS, AvelStage.GBUFFERS_OPAQUE);
    }

    private boolean preparePrograms(ClientLevel level) {
        return preparePrograms(level.dimension().location(), AvelDimensionEffects.of(level.dimensionType()));
    }

    private boolean preparePrograms(ResourceLocation dimension, ResourceLocation effects) {
        ResourceLocation referenceDimension = AvelRuntimeManager.get().dimensionReference(dimension);
        if (this.library.selectDimension(dimension, referenceDimension, effects)) {
            this.shaderWarmup.finishStarted();
            this.shaderWarmup = collectShaderWarmup();
        }
        compileShaderWarmup();
        return this.shaderWarmup.isDone();
    }

    private void renderRegions() {
        //#if MC < 26.3
        this.regionPipeline.renderOncePerFrame(this.frameCounter);
        //#endif
    }

    private void compileShaderWarmup() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (!manager.setting(AvelConfig.SHOW_LOADING_PROGRESS)) {
            this.shaderWarmup.compileAll();
        } else if (manager.setting(AvelConfig.WARMUP_ON_WORLD_LOAD) && AvelWorldLoading.isLoadingScreenShown()) {
            this.shaderWarmup.compileWithinLoadingScreenBudget();
        } else {
            this.shaderWarmup.compileWithinFrameBudget();
        }
    }

    public void cancelShaderWarmup() {
        this.shaderWarmup.cancelStarted();
    }

    private AvelShaderWarmup collectShaderWarmup() {
        AvelShaderWarmup.Builder warmup = new AvelShaderWarmup.Builder();
        //#if MC < 26.3
        this.vanillaShaderBinding.collectDrawCompilations(((GameRendererAccessor) Minecraft.getInstance().gameRenderer).avel$shaders().values(), warmup);
        //#endif
        if (AvelSodiumCompat.isSodiumPresent()) {
            //#if MC >= 26.3
            //$$ this.library.collectTerrainCompilations(warmup, AvelSodiumTerrain.terrainVertexLayout());
            //#else
            this.library.collectTerrainCompilations(warmup, AvelSodiumProgramTakeover.terrainVertexLayout());
            //#endif
        }
        this.library.collectPassCompilations(warmup);
        AvelRuntimeManager.get().geometrySources().collectCompilations(this.library, warmup);
        return warmup.build();
    }

    private int scaledViewSize(int windowSize) {
        return Math.max(MINIMUM_VIEW_SIZE, Math.round(windowSize * this.renderScale()));
    }

    private float renderScale() {
        return this.frameRenderScale;
    }

    private void updateRenderScale() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        float maxScale = manager.settingsPreview().renderScale(this.renderScale);
        if (!manager.setting(AvelConfig.ADAPTIVE_RENDER_SCALE)) {
            this.frameRenderScale = maxScale;
            return;
        }
        long targetFrameNanos = manager.framePacer().targetFrameNanos(Minecraft.getInstance().getWindow());
        this.frameRenderScale = this.adaptiveResolution.update(maxScale, targetFrameNanos, ChaosClock.nanos());
    }

    private void resizeTargets(int width, int height) {
        this.targets.resize(width, height);
        if (width != this.reportedTargetWidth || height != this.reportedTargetHeight) {
            this.reportedTargetWidth = width;
            this.reportedTargetHeight = height;
            this.events.targetsResized(width, height);
        }
        if (this.storageBuffers != null) this.storageBuffers.resize(width, height);
    }

    private void writeFrameUniforms(AvelFrameInput frameInput, ClientLevel level, int width, int height) {
        this.drawsShadowMap = this.standardUniforms.writeFrameUniforms(this.frame, frameInput, this.renderScale(), this.frameCounter, width, height, scheduleShadowMap());
        boolean fadesVanilla = this.targets.drewForeignSceneGeometry();
        this.frame.scalar("avelVanillaFadeStart", fadesVanilla ? AvelVanillaFade.start() : 0.0f);
        this.frame.scalar("avelVanillaFadeEnd", fadesVanilla ? AvelVanillaFade.end() : 0.0f);
        if (fadesVanilla) this.targets.vanillaColumns().update(level, frameInput.camera.getPosition());
        this.targets.movedBlocks().update(level, frameInput.partialTick);
        AvelMaterialIds.beginFrame(this.frame, this.materials, this.mainHandCarriesBrighterLight);
        this.uniformBlocks.writeBiomeUniforms(level, frameInput.camera.getPosition());
        //#if MC >= 26.3
        //$$ this.drawUniforms.resetForFrame(blockAtlasTexture(), frameInput.modelView);
        //#else
        this.drawUniforms.resetForFrame(blockAtlasTextureId(), frameInput.modelView);
        //#endif
        int customScope = this.profiler.beginCpu(AvelCpuWork.CUSTOM_UNIFORMS);
        this.uniformBlocks.evaluateCustomUniforms();
        this.profiler.end(customScope);
        int providerScope = this.profiler.beginCpu(AvelCpuWork.UNIFORM_PROVIDERS);
        this.uniformBlocks.updateProviderUniforms(frameInput.partialTick, this.profiler);
        this.profiler.end(providerScope);
        this.library.selectInjectionsForFrame();
        int uploadScope = this.profiler.beginCpu(AvelCpuWork.UNIFORM_UPLOAD);
        this.uniformBlocks.uploadCustomUniforms();
        this.uniformBlocks.uploadFrameChanges();
        this.profiler.end(uploadScope);
    }

    private boolean scheduleShadowMap() {
        int age = this.framesSinceShadowMap + 1;
        boolean postpones = this.shadowCadence > 1 && age == this.shadowCadence && AvelRuntimeManager.get().framePacer().hasTickedThisFrame();
        boolean isShadowFrame = age >= this.shadowCadence && !postpones;
        this.framesSinceShadowMap = isShadowFrame ? 0 : age;
        return isShadowFrame;
    }

    private void startFrame() {
        this.frameState.setFrameActive(true);
        this.frameState.setWorldPhase(AvelWorldPhase.FRAME_BEGIN);
        this.frameState.setGbuffersPhase(false);
    }

    private float[] fogClearColor() {
        float[] fogColor = this.frame.read("fogColor");
        if (fogColor == null) return null;
        this.fogClearColor[0] = fogColor[0];
        this.fogClearColor[1] = fogColor[1];
        this.fogClearColor[2] = fogColor[2];
        this.fogClearColor[3] = OPAQUE_ALPHA;
        return this.fogClearColor;
    }

    private void runFrameStartPasses(AvelFrameInput frameInput) {
        if (!this.haveSetupPassesRun) {
            this.haveSetupPassesRun = true;
            this.passChains.run(AvelProgramKind.SETUP, AvelStage.SETUP);
        }
        this.passChains.run(AvelProgramKind.BEGIN, AvelStage.BEGIN);
        if (this.drawsShadowMap && this.library.hasShadowPass()) {
            int shadowScope = this.profiler.begin(AvelProfileKind.SHADOW, SHADOW_PROFILE_SCOPE);
            this.shadowPass.render(frameInput.camera);
            this.profiler.end(shadowScope);
        }
        this.passChains.run(AvelProgramKind.PREPARE, AvelStage.PREPARE);
    }

    private void enterFoggedGbuffersPhase(AvelWorldPhase phase, AvelRenderStage stage) {
        enterGbuffersPhase(phase, stage);
        this.standardUniforms.writeFogUniforms(this.frame);
    }

    private void enterGbuffersPhase(AvelWorldPhase phase, AvelRenderStage stage) {
        releaseVanillaShader();
        this.frameState.setWorldPhase(phase);
        this.frameState.setGbuffersPhase(true);
        //#if MC < 26.3
        if (!this.frameState.isShadowPass()) this.mainTarget.redirectToGbuffers();
        //#endif
        this.drawUniforms.enterRenderStage(stage, skyObjectOf(phase));
        this.drawUniforms.resetChunkOffset();
    }

    private static int skyObjectOf(AvelWorldPhase phase) {
        return switch (phase) {
            case CLOUDS -> AvelFrameLayout.SKY_OBJECT_CLOUDS;
            case WEATHER -> AvelFrameLayout.SKY_OBJECT_WEATHER;
            default -> AvelFrameLayout.SKY_OBJECT_NONE;
        };
    }

    private void runDeferredPasses() {
        renderRegions();
        releaseVanillaShader();
        this.events.afterPass(OPAQUE_GBUFFERS_PASS, AvelStage.GBUFFERS_OPAQUE);
        this.executor.captureHostState(this.hostStateBeforePasses, HOST_STATE_BEFORE_PASSES);
        try {
            this.targets.copyDepthInto(AvelTargets.DEPTH_WITHOUT_TRANSLUCENTS);
            this.sceneDepthMerge.merge();
            this.passChains.run(AvelProgramKind.DEFERRED, AvelStage.DEFERRED);
        } finally {
            restoreStateAfterPasses();
        }
        this.frameState.setWorldPhase(AvelWorldPhase.DEFERRED);
        this.frameState.setDeferredPassesRun(true);
        this.events.beforePass(TRANSLUCENT_GBUFFERS_PASS, AvelStage.GBUFFERS_TRANSLUCENT);
    }

    private void copyDepthSnapshot(int depthIndex) {
        if (!this.drawUniforms.isJittered()) return;
        copyDepthOutsideHostPass(depthIndex);
    }

    private void beginSolidHand() {
        copyDepthOutsideHostPass(AvelTargets.DEPTH_WITHOUT_HAND);
        enterGbuffersPhase(AvelWorldPhase.HAND, AvelRenderStage.HAND_SOLID);
    }

    private void endGbuffers() {
        releaseVanillaShader();
        this.frameState.setWorldPhase(AvelWorldPhase.COMPOSITE);
        this.frameState.setGbuffersPhase(false);
        restoreMainTarget();
        this.events.afterPass(TRANSLUCENT_GBUFFERS_PASS, AvelStage.GBUFFERS_TRANSLUCENT);
    }

    private void runCompositeAndFinalPasses() {
        releaseVanillaShader();
        this.frameState.setGbuffersPhase(false);
        this.frameState.setWorldPhase(AvelWorldPhase.FINAL);
        this.executor.captureHostState(this.hostStateBeforePasses, HOST_STATE_BEFORE_PASSES);
        try {
            if (this.centerDepth != null) this.centerDepth.sample();
            this.sceneDepthMerge.merge();
            this.passChains.run(AvelProgramKind.COMPOSITE, AvelStage.COMPOSITE);
            this.passChains.runFinal();
        } finally {
            restoreStateAfterPasses();
        }
        drawRegionOverlays();
    }

    private void drawRegionOverlays() {
        //#if MC < 26.3
        AvelRuntimeManager.get().regions().drawOverlays();
        //#endif
    }

    private void endFrame() {
        releaseVanillaShader();
        this.frameState.setFrameActive(false);
        this.frameState.setGbuffersPhase(false);
        this.frameState.setShadowPass(false);
        this.frameState.setWorldPhase(null);
    }

    private void copyDepthOutsideHostPass(int depthIndex) {
        releaseVanillaShader();
        this.executor.captureHostState(this.hostStateBeforePasses, HOST_STATE_BEFORE_PASSES);
        try {
            this.targets.copyDepthInto(depthIndex);
        } finally {
            restoreStateAfterPasses();
        }
    }

    private void restoreStateAfterPasses() {
        this.executor.restoreHostState(this.hostStateBeforePasses);
        restoreMainTarget();
    }

    private void releaseVanillaShader() {
        //#if MC < 26.3
        this.vanillaShaderBinding.release();
        //#endif
    }

    private void restoreMainTarget() {
        //#if MC < 26.3
        this.mainTarget.restoreMainTarget();
        //#endif
    }

    //#if MC >= 26.3
    //$$ private ChaosGpuTexture blockAtlasTexture() {
        //$$ return this.executor.minecraftTexture(TextureAtlas.LOCATION_BLOCKS);
    //$$ }
//$$
    //$$ public ChaosGpuTexture translucentDepthTexture() {
        //$$ if (!this.frameState.isFrameActive() || this.frameState.isShadowPass()) return null;
        //$$ return this.targets.translucentDepthTexture();
    //$$ }
//$$
    //$$ public void copyTranslucentDepth() {
        //$$ if (this.frameState.isFrameActive() && !this.frameState.isShadowPass()) {
            //$$ this.targets.copyTranslucentDepth();
        //$$ }
    //$$ }
    //#else
    private static int blockAtlasTextureId() {
        return Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId();
    }

    public int copyTranslucentDepth() {
        if (!this.frameState.isFrameActive() || this.frameState.isShadowPass()) return NO_TEXTURE;
        releaseVanillaShader();
        return ChaosGlInterop.id(this.targets.copyTranslucentDepth());
    }
    //#endif
}
