package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.event.AvelPassSkipReason;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanAccess;
import dev.elifian.avel.common.graph.AvelPlanResource;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.profiler.AvelCpuWork;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.draw.AvelGraphSceneDraws;
import dev.elifian.avel.common.runtime.draw.AvelPlanSceneFrame;
import dev.elifian.avel.common.runtime.draw.AvelRenderStage;
import dev.elifian.avel.common.runtime.effect.AvelBuiltinGraph;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.avel.common.runtime.effect.AvelTemporalUpscaler;
import dev.elifian.avel.common.runtime.graph.AvelFrameExecutor;
import dev.elifian.avel.common.runtime.graph.AvelPlanInstance;
import dev.elifian.avel.common.runtime.graph.AvelPlanLifecycle;
import dev.elifian.avel.common.runtime.graph.AvelRecentDraws;
import dev.elifian.avel.common.runtime.host.AvelFrameInput;
import dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.runtime.pack.AvelDimensionEffects;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.pack.AvelWorldLoading;
import dev.elifian.avel.common.runtime.program.AvelElementVariantSelector;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.texture.target.AvelGraphTextures;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.host.AvelRuntime;
import dev.elifian.avel.common.runtime.region.AvelGraphRegionHost;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import net.minecraft.client.renderer.ShaderInstance;
//#endif

/**
 * The frame of a loaded pack: takes the host's phases, sizes and frame input, writes the frame uniforms and walks the
 * active plan of {@link AvelPlanLifecycle}, which it swaps at frame start once a newer plan has linked.
 *
 * <p>Render thread only. Until a plan has linked, frames run without the pack and the host draws as it would without
 * one; scene draws then return no binding.
 */
public final class AvelGraphFrame implements AutoCloseable {
    private static final String OPAQUE_GBUFFERS_PASS = "gbuffers";
    private static final String TRANSLUCENT_GBUFFERS_PASS = "gbuffers_translucent";
    private static final int MINIMUM_VIEW_SIZE = 1;
    private static final float OPAQUE_ALPHA = 1.0f;
    /** Pack pass name prefixes of the API stages; native pass names carry none. */
    private static final String[] STAGE_PREFIXES = {"setup", "begin", "shadowcomp", "prepare", "deferred", "composite", "final"};
    private static final AvelStage[] PREFIX_STAGES = {AvelStage.SETUP, AvelStage.BEGIN, AvelStage.SHADOW_COMPUTE, AvelStage.PREPARE, AvelStage.DEFERRED, AvelStage.COMPOSITE, AvelStage.FINAL};

    /** Where the pipeline of a dimension comes from: a pack import or native load, loaded into the plan lifecycle. */
    public interface Pipelines {
        /**
         * Loads the pipeline of dimension into the lifecycle; called when the frame enters another dimension.
         *
         * @return the pack folder the dimension's programs come from, empty for the pack root
         */
        String select(ResourceLocation dimension, ResourceLocation referenceDimension, ResourceLocation effects);

        /**
         * Loads the selected pipeline into the lifecycle once the background work {@link #select} started is done, at
         * once with waits; called before the lifecycle starts each frame.
         */
        void importSelected(boolean waits);

        /** Takes a newly swapped-in plan before its first frame: scene sources and effects that hold plan state. */
        void bound(AvelPlanInstance instance);

        /** Sets the pack's own flags of this frame and fetches the frame resources; runs after the host flags, before the first step. */
        void beginFrame(AvelPlanInstance instance, boolean drawsShadowMap);

        /** The temporal upscaler the frame jitters its geometry for, or null when the scene resolves without one. */
        @Nullable AvelTemporalUpscaler activeTemporal();
    }

    private final float renderScale;
    private final int shadowCadence;
    private final boolean mainHandCarriesBrighterLight;
    private final ChaosGpuExecutor executor;
    private final AvelPlanLifecycle plans;
    private final Pipelines pipelines;
    private final AvelElementVariantSelector elementVariants;
    private final AvelFamilyInjections injections;
    private final AvelEvents events;
    private final AvelMaterialRegistryImpl materials;
    private final AvelFrameState frameState;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelFrameWriter frame;
    private final AvelDrawUniforms drawUniforms;
    private final AvelStandardUniforms standardUniforms;
    private final AvelVanillaFade vanillaFade;
    private final AvelMovedBlocks movedBlocks;
    private final ToIntFunction<String> shadowResolution;
    private final Consumer<String> problemReporter;
    private final AvelProfiler profiler;
    private final StepScopes stepScopes = new StepScopes();
    private final AvelAdaptiveResolution adaptiveResolution = new AvelAdaptiveResolution();
    private final AvelSceneDepth sceneDepth;
    private final AvelSkyOverride skyOverride;
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    //#if MC < 26.3
    private final AvelGraphRegionHost regions;
    /** The scene color access vanilla draws are redirected into while gbuffers draw, or null when the plan has none. */
    private @Nullable AvelPlanAccess redirectColor;
    //#endif
    private @Nullable AvelPlanInstance instance;
    private @Nullable AvelGraphSceneDraws sceneDraws;
    private int[] hostResources = new int[0];
    /** API stage of each step of the running plan, by its node's pass name; null for steps no stage names. */
    private @Nullable AvelStage[] stepStages = new AvelStage[0];
    private @Nullable AvelPlanInstance setupInstance;
    private float frameRenderScale;
    private int frameCounter;
    private int framesSinceShadowMap;
    private boolean drawsShadowMap;
    private boolean hasLoggedPhaseFailure;
    private @Nullable ResourceLocation selectedDimension;
    private String dimensionFolder = "";
    private @Nullable ResourceLocation reportedDimension;
    private int reportedTargetWidth;
    private int reportedTargetHeight;

    /**
     * @param plans built with {@link #listener()} of this frame as its step listener
     * @param sceneDepth closed with the frame
     * @param shadowResolution side in texels of the shadow map of a shadow view
     * @param black what the sky override samples as in frames that drew nothing into it
     */
    public AvelGraphFrame(float renderScale, int shadowCadence, boolean mainHandCarriesBrighterLight, ChaosGpuExecutor executor, AvelPlanLifecycle plans, Pipelines pipelines, AvelElementVariantSelector elementVariants, AvelFamilyInjections injections, AvelEvents events, AvelMaterialRegistryImpl materials, AvelFrameState frameState, AvelUniformBlocks uniformBlocks, AvelDrawUniforms drawUniforms, AvelStandardUniforms standardUniforms, AvelVanillaFade vanillaFade, AvelMovedBlocks movedBlocks, AvelSceneDepth sceneDepth, ToIntFunction<String> shadowResolution, ChaosGpuTexture black, Consumer<String> problemReporter, AvelProfiler profiler) {
        this.renderScale = renderScale;
        this.shadowCadence = shadowCadence;
        this.mainHandCarriesBrighterLight = mainHandCarriesBrighterLight;
        this.executor = executor;
        this.plans = plans;
        this.pipelines = pipelines;
        this.elementVariants = elementVariants;
        this.injections = injections;
        this.events = events;
        this.materials = materials;
        this.frameState = frameState;
        this.uniformBlocks = uniformBlocks;
        this.frame = uniformBlocks.frame();
        this.drawUniforms = drawUniforms;
        this.standardUniforms = standardUniforms;
        this.vanillaFade = vanillaFade;
        this.movedBlocks = movedBlocks;
        this.shadowResolution = shadowResolution;
        this.problemReporter = problemReporter;
        this.profiler = profiler;
        this.frameRenderScale = renderScale;
        this.sceneDepth = sceneDepth;
        //#if MC < 26.3
        this.regions = new AvelGraphRegionHost(executor, frameState, uniformBlocks, drawUniforms, standardUniforms, this.sceneDepth, this::gbuffersTarget);
        //#endif
        this.skyOverride = this.createSkyOverride(black);
    }

    /** The step listener the plan lifecycle of this frame is built with: pass events and profiler scopes per step. */
    public AvelFrameExecutor.Listener listener() {
        return this.stepScopes;
    }

    /** Returns the API stage of a pack pass by the name prefixes {@link AvelStage} documents, or null for other names. */
    public static @Nullable AvelStage stageOf(String pass) {
        for (int i = 0; i < STAGE_PREFIXES.length; i++) {
            if (pass.startsWith(STAGE_PREFIXES[i])) return PREFIX_STAGES[i];
        }
        return null;
    }

    /** Scene depth and the depths geometry sources draw into. */
    public AvelSceneDepth sceneDepth() {
        return this.sceneDepth;
    }

    /** Where unshaded sky elements draw instead of the pack's gbuffers; the sky composite blends it over the image. */
    public AvelSkyOverride skyOverride() {
        return this.skyOverride;
    }

    /** Returns the scene draws of the running plan, or null while no plan has linked. */
    public @Nullable AvelGraphSceneDraws sceneDraws() {
        return this.sceneDraws;
    }

    /** Starts the dimension of the current level loading and compiling; returns whether its plan runs. */
    public boolean prepareForCurrentLevel() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null || this.prepare(level, warmupBudget());
    }

    /** Starts the dimension a singleplayer world is joining loading and compiling while the loading screen shows. */
    public void prepareForLevelBeingLoaded() {
        AvelWorldLoading.JoiningDimension joining = AvelWorldLoading.singleplayerJoiningDimension();
        if (joining == null) return;
        this.select(joining.dimension(), joining.effects());
        this.beginPlans(warmupBudget());
    }

    public @Nullable AvelLoadingStatus loadingStatus() {
        AvelShaderWarmup warmup = this.plans.pendingWarmup();
        return warmup == null ? null : warmup.status();
    }

    public void leaveLevel() {
        this.standardUniforms.leaveLevel();
    }

    @Override
    public void close() {
        this.plans.close();
        this.instance = null;
        this.sceneDraws = null;
        //#if MC < 26.3
        this.regions.close();
        //#endif
        this.skyOverride.close();
        this.sceneDepth.close();
    }

    public void enterPhase(AvelWorldPhase phase, AvelFrameInput frameInput) {
        if (phase == AvelWorldPhase.FRAME_BEGIN) {
            this.frameState.setFrameActive(false);
        } else if (!this.frameState.isFrameActive()) {
            return;
        }
        try {
            this.runPhase(phase, frameInput);
        } catch (RuntimeException exception) {
            this.reportPhaseFailure(phase, exception);
        }
        this.restoreMainTargetAfterPhase();
    }

    private void runPhase(AvelWorldPhase phase, AvelFrameInput frameInput) {
        switch (phase) {
            case FRAME_BEGIN -> this.beginFrame(frameInput);
            case DEFERRED -> this.runDeferred();
            case COMPOSITE -> this.endGbuffers();
            case FINAL -> this.runFinal();
            case HAND -> {
                this.renderRegions();
                this.enterGbuffersPhase(phase, AvelRenderStage.HAND_SOLID);
            }
            case HAND_TRANSLUCENT -> this.enterGbuffersPhase(phase, AvelRenderStage.HAND_TRANSLUCENT);
            case SKY -> this.enterFoggedGbuffersPhase(phase, AvelRenderStage.SKY);
            case TERRAIN_OPAQUE -> this.enterFoggedGbuffersPhase(phase, AvelRenderStage.TERRAIN_SOLID);
            case ENTITIES, ENTITIES_TRANSLUCENT -> this.enterGbuffersPhase(phase, AvelRenderStage.ENTITIES);
            case BLOCK_ENTITIES -> this.enterGbuffersPhase(phase, AvelRenderStage.BLOCK_ENTITIES);
            case DESTROY_OVERLAY -> this.enterGbuffersPhase(phase, AvelRenderStage.DESTROY);
            case TERRAIN_TRANSLUCENT -> this.enterGbuffersPhase(phase, AvelRenderStage.TERRAIN_TRANSLUCENT);
            case TRIPWIRE -> this.enterGbuffersPhase(phase, AvelRenderStage.TRIPWIRE);
            case PARTICLES -> this.enterGbuffersPhase(phase, AvelRenderStage.PARTICLES);
            case CLOUDS -> this.enterGbuffersPhase(phase, AvelRenderStage.CLOUDS);
            case WEATHER -> this.enterGbuffersPhase(phase, AvelRenderStage.RAIN_SNOW);
            case WORLD_BORDER -> this.enterGbuffersPhase(phase, AvelRenderStage.WORLD_BORDER);
            case FRAME_END -> this.endFrame();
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
        if (level == null || !this.prepare(level, warmupBudget())) return;
        AvelPlanInstance current = this.plans.active();
        if (current != this.instance) this.bind(current);
        ResourceLocation dimension = level.dimension().location();
        if (!dimension.equals(this.reportedDimension)) {
            this.reportedDimension = dimension;
            this.events.dimensionChanged(dimension, this.dimensionFolder);
        }
        this.selectElementVariants();
        this.injections.selectForFrame();
        this.skyOverride.resetForFrame();
        this.updateRenderScale();
        int width = this.scaledViewSize(frameInput.width);
        int height = this.scaledViewSize(frameInput.height);
        this.resize(width, height, frameInput.width, frameInput.height);
        this.jitter(frameInput, width, height);
        this.executor.captureHostState(this.hostState, AvelGraphTextures.HOST_PARTS);
        this.sceneDepth.clearFrame();
        this.executor.restoreHostState(this.hostState);
        this.vanillaFade.setDrewForeignSceneGeometry(this.sceneDepth.drewForeignSceneGeometry());
        int uniformsScope = this.profiler.beginCpu(AvelCpuWork.FRAME_UNIFORMS);
        this.writeFrameUniforms(frameInput, level, width, height);
        this.profiler.end(uniformsScope);
        this.setFrameInputs();
        //#if MC < 26.3
        this.regions.beginFrame(this.instance, this.frameCounter);
        //#endif
        this.frameState.setFrameActive(true);
        this.frameState.setWorldPhase(AvelWorldPhase.FRAME_BEGIN);
        this.frameState.setGbuffersPhase(false);
        this.frameState.setDeferredPassesRun(false);
        this.instance.walk().enterPhase(AvelWorldPhase.FRAME_BEGIN);
        this.frameCounter++;
        AvelRecentDraws.beginFrame();
        this.events.beforePass(OPAQUE_GBUFFERS_PASS, AvelStage.GBUFFERS_OPAQUE);
    }

    /** Selects the pipeline of the level's dimension and spends the budget on the pending plan; true once a plan runs. */
    private boolean prepare(ClientLevel level, AvelPlanLifecycle.Budget budget) {
        this.select(level.dimension().location(), AvelDimensionEffects.of(level.dimensionType()));
        return this.beginPlans(budget) != null;
    }

    private @Nullable AvelPlanInstance beginPlans(AvelPlanLifecycle.Budget budget) {
        this.pipelines.importSelected(budget == AvelPlanLifecycle.Budget.ALL);
        return this.plans.beginFrame(budget, ChaosClock.millis());
    }

    private void select(ResourceLocation dimension, ResourceLocation effects) {
        if (dimension.equals(this.selectedDimension)) return;
        this.selectedDimension = dimension;
        this.dimensionFolder = this.pipelines.select(dimension, AvelRuntimeManager.get().dimensionReference(dimension), effects);
    }

    private static AvelPlanLifecycle.Budget warmupBudget() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (!manager.setting(AvelConfig.SHOW_LOADING_PROGRESS)) return AvelPlanLifecycle.Budget.ALL;
        if (manager.setting(AvelConfig.WARMUP_ON_WORLD_LOAD) && AvelWorldLoading.isLoadingScreenShown()) return AvelPlanLifecycle.Budget.LOADING_SCREEN;
        return AvelPlanLifecycle.Budget.FRAME;
    }

    /** Points the frame at a newly swapped-in plan; runs once per swap, so the allocations here are not per frame. */
    private void bind(AvelPlanInstance instance) {
        this.instance = instance;
        AvelFramePlan plan = instance.plan();
        this.bindHostTargets(instance);
        AvelPlanSceneFrame sceneFrame = new AvelPlanSceneFrame(this.executor, instance.binding(), instance.walk(), instance.recorder(), this.drawUniforms, () -> this.isDrawingGeometry(instance), this.frameState);
        this.sceneDraws = new AvelGraphSceneDraws(sceneFrame);
        List<AvelPlanStep> steps = plan.steps();
        this.stepStages = new AvelStage[steps.size()];
        for (int step = 0; step < steps.size(); step++) {
            if (steps.get(step) instanceof AvelPlanStep.Run run) this.stepStages[step] = stageOf(run.node().id());
        }
        List<AvelPlanResource> resources = plan.resources();
        int hostCount = 0;
        for (AvelPlanResource resource : resources) {
            if (resource.residency() == AvelPlanResource.Residency.HOST) hostCount++;
        }
        this.hostResources = new int[hostCount];
        hostCount = 0;
        for (int i = 0; i < resources.size(); i++) {
            if (resources.get(i).residency() == AvelPlanResource.Residency.HOST) this.hostResources[hostCount++] = i;
        }
        this.pipelines.bound(instance);
    }

    private boolean isDrawingGeometry(AvelPlanInstance instance) {
        return this.frameState.isFrameActive() && (this.frameState.isGbuffersPhase() || instance.recorder().sceneStep() >= 0);
    }

    private void selectElementVariants() {
        int previousSet = this.elementVariants.currentSet();
        if (this.elementVariants.selectForFrame()) {
            this.events.elementVariantSwitched(this.elementVariants.optionsOf(previousSet), this.elementVariants.optionsOf(this.elementVariants.currentSet()));
        }
        this.instance.recorder().setElementSet(this.plans.elementSet(this.elementVariants.currentSet(), warmupBudget()));
    }

    private void resize(int width, int height, int screenWidth, int screenHeight) {
        this.instance.textures().resize(width, height, screenWidth, screenHeight, this.shadowResolution);
        this.sceneDepth.resize(width, height);
        ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        for (int resource : this.hostResources) {
            boolean isDepth = this.instance.plan().resources().get(resource).definition() instanceof AvelGraphResource.Texture texture && texture.isDepth();
            this.instance.textures().setHost(resource, isDepth ? this.sceneDepth.texture() : main.colorAttachment(0));
        }
        if (width != this.reportedTargetWidth || height != this.reportedTargetHeight) {
            this.reportedTargetWidth = width;
            this.reportedTargetHeight = height;
            this.events.targetsResized(width, height);
        }
    }

    /** Starts the temporal upscaler's frame before any geometry draws, which then draws with its jitter. */
    private void jitter(AvelFrameInput frameInput, int width, int height) {
        AvelTemporalUpscaler temporal = this.pipelines.activeTemporal();
        if (temporal == null) {
            this.drawUniforms.setJitter(0.0f, 0.0f);
            return;
        }
        temporal.beginFrame(frameInput, width, frameInput.width);
        this.drawUniforms.setJitter(2.0f * temporal.jitterX() / width, 2.0f * temporal.jitterY() / height);
    }

    private int scaledViewSize(int windowSize) {
        return Math.max(MINIMUM_VIEW_SIZE, Math.round(windowSize * this.frameRenderScale));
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

    private void writeFrameUniforms(AvelFrameInput frameInput, ClientLevel level, int width, int height) {
        this.drawsShadowMap = this.standardUniforms.writeFrameUniforms(this.frame, frameInput, this.frameRenderScale, this.frameCounter, width, height, this.scheduleShadowMap());
        this.vanillaFade.writeFrame(this.frame, level, frameInput.camera.getPosition());
        this.movedBlocks.update(level, frameInput.partialTick);
        AvelMaterialIds.beginFrame(this.frame, this.materials, this.mainHandCarriesBrighterLight);
        this.uniformBlocks.writeBiomeUniforms(level, frameInput.camera.getPosition());
        //#if MC >= 26.3
        //$$ this.drawUniforms.resetForFrame(this.executor.minecraftTexture(TextureAtlas.LOCATION_BLOCKS), frameInput.modelView);
        //#else
        this.drawUniforms.resetForFrame(Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId(), frameInput.modelView);
        //#endif
        int customScope = this.profiler.beginCpu(AvelCpuWork.CUSTOM_UNIFORMS);
        this.uniformBlocks.evaluateCustomUniforms();
        this.profiler.end(customScope);
        int providerScope = this.profiler.beginCpu(AvelCpuWork.UNIFORM_PROVIDERS);
        this.uniformBlocks.updateProviderUniforms(frameInput.partialTick, this.profiler);
        this.profiler.end(providerScope);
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

    /** Hands the plan its host flags and the recorder the fog and debug settings of this frame. */
    private void setFrameInputs() {
        AvelPlanInstance current = this.instance;
        current.setFlag(AvelHostGraphIds.SHADOW_FRAME, this.drawsShadowMap);
        current.setFlag(AvelHostGraphIds.SETUP_FRAME, this.setupInstance != current);
        current.setFlag(AvelHostGraphIds.JITTERED, this.drawUniforms.isJittered());
        current.setFlag(AvelBuiltinGraph.VIEW_FRAME, AvelRuntimeManager.get().views().isRenderingView());
        this.setupInstance = current;
        float[] fogColor = this.frame.read("fogColor");
        if (fogColor != null) current.recorder().setFog(fogColor[0], fogColor[1], fogColor[2], OPAQUE_ALPHA);
        current.recorder().setFullBarriers(AvelRuntimeManager.get().setting(AvelConfig.FULL_BARRIERS));
        this.pipelines.beginFrame(current, this.drawsShadowMap);
    }

    private void enterFoggedGbuffersPhase(AvelWorldPhase phase, AvelRenderStage stage) {
        this.enterGbuffersPhase(phase, stage);
        this.standardUniforms.writeFogUniforms(this.frame);
    }

    private void enterGbuffersPhase(AvelWorldPhase phase, AvelRenderStage stage) {
        this.frameState.setWorldPhase(phase);
        this.frameState.setGbuffersPhase(true);
        this.drawUniforms.enterRenderStage(stage, skyObjectOf(phase));
        this.drawUniforms.resetChunkOffset();
        this.instance.walk().enterPhase(phase);
    }

    private static int skyObjectOf(AvelWorldPhase phase) {
        return switch (phase) {
            case CLOUDS -> AvelFrameLayout.SKY_OBJECT_CLOUDS;
            case WEATHER -> AvelFrameLayout.SKY_OBJECT_WEATHER;
            default -> AvelFrameLayout.SKY_OBJECT_NONE;
        };
    }

    private void runDeferred() {
        this.renderRegions();
        this.events.afterPass(OPAQUE_GBUFFERS_PASS, AvelStage.GBUFFERS_OPAQUE);
        this.frameState.setWorldPhase(AvelWorldPhase.DEFERRED);
        this.instance.walk().enterPhase(AvelWorldPhase.DEFERRED);
        this.frameState.setDeferredPassesRun(true);
        this.events.beforePass(TRANSLUCENT_GBUFFERS_PASS, AvelStage.GBUFFERS_TRANSLUCENT);
    }

    private void endGbuffers() {
        this.frameState.setWorldPhase(AvelWorldPhase.COMPOSITE);
        this.frameState.setGbuffersPhase(false);
        this.instance.walk().enterPhase(AvelWorldPhase.COMPOSITE);
        this.events.afterPass(TRANSLUCENT_GBUFFERS_PASS, AvelStage.GBUFFERS_TRANSLUCENT);
    }

    private void runFinal() {
        this.frameState.setGbuffersPhase(false);
        this.frameState.setWorldPhase(AvelWorldPhase.FINAL);
        this.instance.setFlag(AvelBuiltinGraph.SKY_COMPOSITE_FLAG, this.skyOverride.isUsedThisFrame());
        this.instance.walk().enterPhase(AvelWorldPhase.FINAL);
        //#if MC < 26.3
        AvelRuntimeManager.get().regions().drawOverlays();
        //#endif
    }

    private void renderRegions() {
        //#if MC < 26.3
        this.regions.renderOncePerFrame();
        //#endif
    }

    private void endFrame() {
        this.instance.walk().enterPhase(AvelWorldPhase.FRAME_END);
        this.frameState.setFrameActive(false);
        this.frameState.setGbuffersPhase(false);
        this.frameState.setShadowPass(false);
        this.frameState.setWorldPhase(null);
        this.plans.endFrame();
    }

    /**
     * Pass events and a profiler scope per step of the running plan, named by its node; a listener that cancels the
     * pass skips the step and its flips.
     */
    private final class StepScopes implements AvelFrameExecutor.Listener {
        private int scope = AvelProfiler.NO_SCOPE;

        @Override
        public boolean beforeStep(int step) {
            AvelGraphFrame frame = AvelGraphFrame.this;
            if (!(frame.instance.plan().steps().get(step) instanceof AvelPlanStep.Run run)) return true;
            AvelStage stage = frame.stepStages[step];
            if (stage != null && !frame.events.beforePass(run.node().id(), stage)) {
                frame.events.passSkipped(run.node().id(), stage, AvelPassSkipReason.CANCELLED);
                return false;
            }
            if (frame.profiler.isProfiling()) this.scope = frame.profiler.begin(kindOf(run.node().work()), run.node().id());
            frame.drawUniforms.writeFullscreenState();
            return true;
        }

        @Override
        public void afterStep(int step) {
            AvelGraphFrame frame = AvelGraphFrame.this;
            AvelStage stage = frame.stepStages[step];
            if (stage != null) frame.events.afterPass(((AvelPlanStep.Run) frame.instance.plan().steps().get(step)).node().id(), stage);
            if (this.scope == AvelProfiler.NO_SCOPE) return;
            frame.profiler.end(this.scope);
            this.scope = AvelProfiler.NO_SCOPE;
        }

        private static AvelProfileKind kindOf(AvelGraphWork work) {
            if (work instanceof AvelGraphWork.Compute) return AvelProfileKind.COMPUTE;
            if (work instanceof AvelGraphWork.External) return AvelProfileKind.EXTERNAL;
            return AvelProfileKind.PASS;
        }
    }

    //#if MC < 26.3
    private AvelSkyOverride createSkyOverride(ChaosGpuTexture black) {
        return new AvelSkyOverride(this.executor, black, this.sceneDepth, this.regions.mainTarget());
    }

    public AvelGraphRegionHost regions() {
        return this.regions;
    }

    public boolean redirectMainTarget() {
        return this.regions.mainTarget().redirectToGbuffers();
    }

    /** GL name of the scene depth while the main view draws gbuffers or region overlays draw, else no scene depth. */
    public int sceneDepthTexture() {
        boolean isShared = this.drawsMainView() || AvelRuntimeManager.get().regions().isDrawingOverlays();
        return isShared ? ChaosGlInterop.id(this.sceneDepth.texture()) : AvelRuntime.NO_SCENE_DEPTH;
    }

    /** Sets a vanilla shader's screen size to the render size while the main view draws gbuffers. */
    public void fitScreenSize(ShaderInstance shader) {
        if (shader.SCREEN_SIZE == null || !this.drawsMainView()) return;
        ChaosGpuTexture depth = this.sceneDepth.texture();
        shader.SCREEN_SIZE.set((float) depth.width(), (float) depth.height());
    }

    /** Copies the scene depth for phase renderers and returns the copy's GL name; 0 outside a main view frame. */
    public int copyTranslucentDepth() {
        if (!this.frameState.isFrameActive() || this.frameState.isShadowPass()) return 0;
        return ChaosGlInterop.id(this.sceneDepth.copyTranslucentDepth());
    }

    private boolean drawsMainView() {
        return this.frameState.isDrawingGbuffers() && !this.frameState.isShadowPass();
    }

    /** Steps the walk ran left their own framebuffer bound; vanilla draws next into the redirect or the main target. */
    private void restoreMainTargetAfterPhase() {
        if (this.frameState.isFrameActive() && !this.frameState.isShadowPass()) this.regions.mainTarget().restoreMainTarget();
    }

    private void bindHostTargets(AvelPlanInstance instance) {
        instance.recorder().setRegionWindows(this.regions.windows());
        this.redirectColor = redirectColor(instance.plan());
    }

    private @Nullable ChaosGpuRenderTarget gbuffersTarget() {
        AvelPlanInstance current = this.instance;
        if (current == null || this.redirectColor == null) return null;
        return this.sceneDepth.redirectTarget(current.textures().texture(this.redirectColor, current.state()));
    }

    /** The first color attachment of a scene draw to colortex0, which the importer gives vanilla draws without a program. */
    private static @Nullable AvelPlanAccess redirectColor(AvelFramePlan plan) {
        int sceneColor = plan.resourceIndex(AvelIrisGraphImporter.colorTarget(0));
        for (AvelPlanStep step : plan.steps()) {
            if (!(step instanceof AvelPlanStep.Run run) || !(run.node().work() instanceof AvelGraphWork.SceneDraw)) continue;
            for (AvelPlanAccess access : run.accesses()) {
                if (access.resource() == sceneColor && access.usage() == AvelGraphUsage.COLOR_ATTACHMENT) return access;
            }
        }
        return null;
    }
    //#else
    //$$ private AvelSkyOverride createSkyOverride(ChaosGpuTexture black) {
        //$$ return new AvelSkyOverride(this.executor, black);
    //$$ }
//$$
    //$$ /** The translucent depth copy phase renderers read, or null outside a main view frame. */
    //$$ public @Nullable ChaosGpuTexture translucentDepthTexture() {
        //$$ return !this.frameState.isFrameActive() || this.frameState.isShadowPass() ? null : this.sceneDepth.translucentDepth();
    //$$ }
//$$
    //$$ public void copyTranslucentDepth() {
        //$$ if (this.frameState.isFrameActive() && !this.frameState.isShadowPass()) this.sceneDepth.copyTranslucentDepth();
    //$$ }
//$$
    //$$ private void restoreMainTargetAfterPhase() {
    //$$ }
//$$
    //$$ private void bindHostTargets(AvelPlanInstance instance) {
    //$$ }
    //#endif
}
