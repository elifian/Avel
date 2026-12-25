package dev.elifian.avel.common.runtime;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphEditCodec;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphParameter;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraph;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.graph.AvelNativeGraph;
import dev.elifian.avel.common.pack.graph.AvelNativeGraphException;
import dev.elifian.avel.common.pack.graph.AvelNativeGraphLoader;
import dev.elifian.avel.common.pack.graph.AvelPassStages;
import dev.elifian.avel.common.pack.load.manifest.AvelNativeLoading;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.runtime.control.AvelPostEffectsImpl;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.edit.AvelPipelineEdits;
import dev.elifian.avel.common.runtime.edit.AvelPipelineExport;
import dev.elifian.avel.common.runtime.effect.AvelBuiltinGraph;
import dev.elifian.avel.common.runtime.effect.AvelCenterDepth;
import dev.elifian.avel.common.runtime.effect.AvelEffectProgram;
import dev.elifian.avel.common.runtime.effect.AvelFsrUpscaler;
import dev.elifian.avel.common.runtime.effect.AvelSceneDepthMerge;
import dev.elifian.avel.common.runtime.effect.AvelShadowFinish;
import dev.elifian.avel.common.runtime.effect.AvelTemporalUpscaler;
import dev.elifian.avel.common.runtime.frame.AvelGraphFrame;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelFrameExecutor;
import dev.elifian.avel.common.runtime.graph.AvelFrameResources;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffects;
import dev.elifian.avel.common.runtime.graph.AvelPlanInstance;
import dev.elifian.avel.common.runtime.graph.AvelPlanLifecycle;
import dev.elifian.avel.common.runtime.pack.AvelNativeSources;
import dev.elifian.avel.common.runtime.pack.AvelShaderDump;
import dev.elifian.avel.common.runtime.post.AvelModPassEdits;
import dev.elifian.avel.common.runtime.post.AvelPostStackEffect;
import dev.elifian.avel.common.runtime.program.AvelElementVariantSelector;
import dev.elifian.avel.common.runtime.program.AvelIrisFacts;
import dev.elifian.avel.common.runtime.program.AvelLiveOptions;
import dev.elifian.avel.common.runtime.program.AvelNativeProgram;
import dev.elifian.avel.common.runtime.program.AvelPrograms;
import dev.elifian.avel.common.runtime.program.AvelTransformCompiler;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.shadow.AvelShadowScene;
import dev.elifian.avel.common.runtime.texture.AvelCustomTextureSlots;
import dev.elifian.avel.common.runtime.texture.AvelCustomTextures;
import dev.elifian.avel.common.runtime.texture.AvelFixedTextures;
import dev.elifian.avel.common.runtime.texture.AvelPackTextures;
import dev.elifian.avel.common.runtime.texture.target.AvelTargetSettings;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.post.AvelPostChains;
//#endif

/**
 * A loaded pack built for the graph frame: the pipeline of each dimension (an Iris import or a native load) under the
 * built-in overlay and the pack's own edits, the programs, effects and frame resources it binds, and the plan lifecycle
 * that compiles them. Holds nothing of the game; {@link AvelGraphRuntime} adds the host side.
 *
 * <p>Render thread only.
 */
public final class AvelPackAssembly implements AvelGraphFrame.Pipelines, AutoCloseable {
    private static final String NORMALS = "normals";
    private static final String SPECULAR = "specular";
    private static final String NOISE = "noisetex";
    private static final String BLACK = "avel:black";

    /**
     * What the assembly takes from the game. The custom uniforms, uniform blocks and fixed textures belong to the caller,
     * whose draws and shadow host share them; the assembly does not close them.
     *
     * @param listener sees every step of every plan; forwards to the frame, which is built after the assembly
     * @param temporalInputs scene input of the temporal upscaler that lives outside the graph
     * @param sceneDepthMerge folds geometry source depth into the scene depths and closes with the assembly; null when no
     *     source draws or the GPU cannot run it
     * @param shadowHost draws the shadow view's casters for the shadow scene
     * @param modCallbacks builds the effect that runs a mod callback the mod passes translate to
     * @param materials installs the block, item and entity ids of a native pack's dimension
     * @param biomeConstants biome ids the AvelSL prelude declares for native packs
     * @param playerEdits the player's edits of the pack's pipeline, rebased on every pipeline the assembly loads
     * @param problems shows a message to the player as a problem of the pack
     */
    public record Host(ChaosGpuExecutor executor, Executor background, AvelStandardUniforms standardUniforms, AvelCustomUniforms customUniforms, AvelUniformBlocks uniformBlocks, AvelFixedTextures fixedTextures, AvelFamilyInjections injections, AvelElementVariantSelector variants, AvelFrameExecutor.Listener listener, AvelTemporalUpscaler.Inputs temporalInputs, @Nullable AvelSceneDepthMerge sceneDepthMerge, AvelShadowScene.Host shadowHost, AvelPostEffectsImpl postEffects, AvelProgramControlImpl programControl, Function<AvelModPassEdits.Callback, AvelGraphEffect> modCallbacks, Consumer<AvelMaterials> materials, Supplier<? extends Collection<AvelDrawKey>> drawKeys, Map<String, Integer> biomeConstants, boolean isDistantHorizonsPresent, @Nullable AvelShaderDump dump, AvelPipelineEdits playerEdits, Consumer<String> problems) {
    }

    /**
     * @param renderScale share of the window the scene renders at, in (0, 1]
     * @param temporalUpscale whether a scaled scene resolves through the temporal upscaler instead of FSR alone
     */
    public record Settings(float renderScale, boolean temporalUpscale, boolean appliesSkyColor, int maxShadowResolution) {
    }

    private final ChaosGpuExecutor executor;
    private final AvelPack pack;
    private final Settings settings;
    private final Consumer<String> problems;
    private final AvelStandardUniforms standardUniforms;
    private final AvelProgramControlImpl programControl;
    private final Function<AvelModPassEdits.Callback, AvelGraphEffect> modCallbacks;
    private final Consumer<AvelMaterials> materials;
    private final AvelPipelineEdits playerEdits;
    private AvelParticleOrdering particleOrdering = AvelParticleOrdering.AFTER;
    private final AvelTargetSettings targetSettings;
    private final AvelCustomUniforms customUniforms;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelFixedTextures fixedTextures;
    private final AvelCustomTextures customTextures;
    private final AvelPrograms programs;
    private final AvelGraphEffects effects = new AvelGraphEffects();
    private final AvelFrameResources frameResources = new AvelFrameResources();
    private final AvelPlanLifecycle lifecycle;
    private final AvelFsrUpscaler fsr;
    private final AvelTemporalUpscaler temporal;
    private final AvelBuiltinGraph.Upscale upscale;
    private final AvelShadowScene shadowScene;
    private final AvelPostStackEffect postStack;
    private final boolean readsCenterDepth;
    private final boolean mergesSceneDepth;
    private final AvelIrisFacts irisFacts;
    private final @Nullable Native nativePack;
    private final Executor background;
    /** Native graph {@link #select} started loading, imported once loaded. */
    private @Nullable NativeSelection nativeSelection;
    /** Checked modules of the native pack with their GPU side, set by the first native import. */
    private @Nullable NativeModules nativeModules;
    /** Player's option values the selected native graph runs with, taken with {@link #nativeModules}; live ones change without a new assembly. */
    private Map<SymbolId, Literal> optionValues = Map.of();
    /** Live options the selected native graph folded at load. */
    private Set<SymbolId> reloadOptions = Set.of();
    private @Nullable AvelIrisGraph irisGraph;
    private @Nullable Loaded loaded;
    private @Nullable AvelDimension dimension;
    /** Dimension {@link #select} picked whose import waits for {@link #transforms}. */
    private @Nullable AvelDimension selecting;
    private CompletableFuture<Void> transforms = CompletableFuture.completedFuture(null);
    private AvelBuiltinGraph.@Nullable Overlay overlay;
    private List<AvelEffectProgram> modPrograms = List.of();
    private int shadowResolution;
    /** Program control generation the mod edits were translated at; a new pipeline translates again. */
    private long modGeneration = -1;

    public AvelPackAssembly(Host host, AvelPack pack, AvelPackTextures packTextures, AvelGbufferLayout gbuffer, @Nullable AvelNativeSources nativeSources, Settings settings) {
        this.executor = host.executor();
        this.pack = pack;
        this.settings = settings;
        this.problems = host.problems();
        this.standardUniforms = host.standardUniforms();
        this.programControl = host.programControl();
        this.modCallbacks = host.modCallbacks();
        this.materials = host.materials();
        this.playerEdits = host.playerEdits();
        this.background = host.background();
        this.targetSettings = AvelTargetSettings.of(this.executor, pack, settings.maxShadowResolution(), this.problems);
        AvelCustomTextureSlots slots = new AvelCustomTextureSlots(pack, packTextures, this.problems);
        this.customUniforms = host.customUniforms();
        this.uniformBlocks = host.uniformBlocks();
        this.fixedTextures = host.fixedTextures();
        this.customTextures = new AvelCustomTextures(this.executor, pack, slots);
        this.fsr = new AvelFsrUpscaler(this.executor, this.problems);
        this.temporal = new AvelTemporalUpscaler(this.executor, this.problems, host.temporalInputs());
        this.upscale = upscale(settings);
        boolean writesSwayMotion = this.upscale == AvelBuiltinGraph.Upscale.TEMPORAL;
        AvelTransformCompiler compiler = new AvelTransformCompiler(this.executor, host.background(), this.customUniforms.declarations(), this.targetSettings.constantOverrides(), gbuffer, writesSwayMotion, host.dump());
        this.programs = new AvelPrograms(this.executor, host.background(), compiler, host.injections(), host.variants(), this.problems, this::programFailed);
        this.lifecycle = new AvelPlanLifecycle(this.executor, this.programs, this.effects, this.frameResources, host.listener(), host.drawKeys(), this.problems);
        this.effects.register(AvelIrisGraphImporter.SHADOW_FINISH, new AvelShadowFinish());
        this.effects.register(AvelBuiltinGraph.FSR, this.fsr);
        this.effects.register(AvelBuiltinGraph.TEMPORAL, this.temporal);
        AvelCenterDepth centerDepth = AvelCenterDepth.createIfRead(this.executor, pack, host.standardUniforms(), this.problems);
        this.readsCenterDepth = centerDepth != null;
        if (centerDepth != null) this.effects.register(AvelBuiltinGraph.CENTER_DEPTH, centerDepth);
        this.mergesSceneDepth = host.sceneDepthMerge() != null;
        if (host.sceneDepthMerge() != null) this.effects.register(AvelBuiltinGraph.SCENE_DEPTH_MERGE, host.sceneDepthMerge());
        this.shadowScene = new AvelShadowScene(this.executor, host.shadowHost(), this.problems);
        this.effects.registerSource(AvelHostGraphIds.SHADOW, this.shadowScene);
        //#if MC >= 26.3
        //$$ this.postStack = new AvelPostStackEffect(host.postEffects(), this.uniformBlocks, this.problems);
        //#else
        this.postStack = new AvelPostStackEffect(host.postEffects(), this.uniformBlocks, new AvelPostChains(this.problems));
        //#endif
        this.effects.register(AvelBuiltinGraph.POST_STACK, this.postStack);
        this.registerTextures(slots, nativeSources != null);
        this.irisFacts = new AvelIrisFacts(pack, this.targetSettings, slots, this.customUniforms, compiler);
        if (nativeSources == null) {
            this.nativePack = null;
            this.shadowResolution = this.targetSettings.shadowResolution();
        } else {
            this.nativePack = this.checkNative(host, nativeSources);
        }
        if (!pack.passes().bufferObjects().isEmpty() && !AvelGpuCapabilities.hasStorageBuffers(this.executor)) {
            this.problems.accept("bufferObject.* storage buffers are unavailable: the GPU has no shader storage buffers");
        }
        for (String problem : this.customUniforms.problems()) this.problems.accept(problem);
    }

    @Override
    public String select(ResourceLocation dimension, @Nullable ResourceLocation referenceDimension, @Nullable ResourceLocation effects) {
        return this.select(dimension.toString(), referenceDimension == null ? null : referenceDimension.toString(), effects == null ? null : effects.toString());
    }

    @Override
    public void bound(AvelPlanInstance instance) {
        this.shadowScene.bind(instance.plan(), instance.textures()::format);
    }

    @Override
    public void beginFrame(AvelPlanInstance instance, boolean drawsShadowMap) {
        instance.setFlag(AvelHostGraphIds.SHADOW_REDRAW, this.shadowScene.beginFrame(drawsShadowMap, instance.textures().shadowResolution(AvelHostGraphIds.SHADOW)));
        this.postStack.writeFlags(instance);
        if (this.nativeModules != null) this.nativeModules.liveOptions().upload(instance.plan(), instance.state());
        instance.setFlag(AvelBuiltinGraph.SKY_TINT_FLAG, this.standardUniforms.skyTintCoverage() > 0.0f);
        String exposureFlag = AvelBuiltinGraph.exposureFlag(this.standardUniforms.exposure());
        instance.setFlag(AvelBuiltinGraph.EXPOSURE_DARKEN_FLAG, AvelBuiltinGraph.EXPOSURE_DARKEN_FLAG.equals(exposureFlag));
        instance.setFlag(AvelBuiltinGraph.EXPOSURE_BRIGHTEN_FLAG, AvelBuiltinGraph.EXPOSURE_BRIGHTEN_FLAG.equals(exposureFlag));
    }

    /**
     * Takes this frame's post stack and translates the mod passes and the stack again when either changed; call at frame
     * begin, before the lifecycle starts the frame.
     */
    public void refreshModEdits() {
        boolean isStackChanged = this.postStack.beginFrame();
        if (!isStackChanged && this.programControl.generation() == this.modGeneration) return;
        this.modGeneration = this.programControl.generation();
        if (this.loaded != null) {
            for (Map.Entry<String, AvelModPassEdits.Callback> callback : this.applyModEdits().entrySet()) this.effects.register(callback.getKey(), this.modCallbacks.apply(callback.getValue()));
        }
        this.postStack.register(this.effects);
    }

    /**
     * Loads the pipeline of a dimension into the lifecycle, which compiles it on its next frame.
     *
     * @return the pack folder the dimension draws with; the native dimension id for a native pack
     */
    public String select(String dimensionId, @Nullable String referenceDimensionId, @Nullable String effectsId) {
        if (this.nativePack != null) return this.selectNative(dimensionId);
        AvelDimension selected = this.pack.dimensionFor(dimensionId, referenceDimensionId, effectsId);
        this.selecting = selected;
        this.transforms = this.irisFacts.prepare(selected);
        return selected.folder();
    }

    @Override
    public void importSelected(boolean waits) {
        if (this.nativeSelection != null) {
            this.importNative(waits);
            return;
        }
        if (this.selecting == null || !waits && !this.transforms.isDone()) return;
        AvelDimension selected = this.selecting;
        this.selecting = null;
        AvelIrisGraph graph = AvelIrisGraphImporter.importPack(this.pack, selected, this.irisFacts);
        this.programs.importIris(this.pack, graph);
        this.irisGraph = graph;
        this.dimension = selected;
        this.applyOverlay(graph.pipeline(), AvelBuiltinGraph.Points.iris(graph), selected);
        this.load(new Loaded(graph.pipeline(), graph.stages(), selected), selected.folder());
    }

    /**
     * Takes option values into the running native graph. False, with nothing changed, when an option that differs is not
     * live or was folded at load, or when no graph is selected yet.
     */
    public boolean adoptOptions(AvelOptionSet options) {
        if (this.nativeModules == null || this.loaded == null || this.nativeSelection != null) return false;
        Map<SymbolId, Literal> values = AvelNativeLoading.optionValues(this.nativeModules.checked(), options);
        Map<String, Double> parameterValues = new HashMap<>();
        for (AvelShaderModule module : this.nativeModules.checked().modules().values()) {
            for (Option option : module.options()) {
                double value = values.getOrDefault(option.id(), option.defaultValue()).value();
                if (value == this.optionValues.getOrDefault(option.id(), option.defaultValue()).value()) continue;
                if (!option.isLive() || this.reloadOptions.contains(option.id())) return false;
                parameterValues.put(option.id().name(), value);
            }
        }
        this.optionValues = values;
        AvelGraphPipeline pipeline = this.loaded.pipeline();
        List<AvelGraphParameter> parameters = pipeline.parameters().stream().map(parameter -> parameter.withValue(parameterValues.getOrDefault(parameter.id(), parameter.value()))).toList();
        this.load(new Loaded(pipeline.withParameters(parameters), this.loaded.stages(), this.loaded.dimension()), this.lifecycle.dimension());
        return true;
    }

    /** Loads a pipeline with the player's edits rebased on it; edits whose target it lacks are held back. */
    private void load(Loaded loaded, String dimension) {
        AvelGraphPipeline pipeline = loaded.pipeline();
        this.loaded = loaded;
        this.modGeneration = -1;
        this.lifecycle.load(pipeline, dimension);
        this.particleOrdering = particleOrdering(pipeline);
        this.playerEdits.rebase(pipeline);
        this.lifecycle.setEdits(AvelPipelineEdits.OWNER, this.playerEdits.applicable());
    }

    /** Puts the mod passes of program control and this frame's post stack in the lifecycle as the edits of {@link AvelModPassEdits#CONTROL_OWNER}. */
    private Map<String, AvelModPassEdits.Callback> applyModEdits() {
        AvelProgramControlImpl control = this.programControl;
        AvelModPassEdits.Translation translation = AvelModPassEdits.translate(this.loaded.pipeline(), this.loaded.stages(), this.irisFacts, this.loaded.dimension(), this.overlay, control.disabledPrograms(), control.replacements(), control.insertions(), this.postStack.stack());
        for (AvelEffectProgram program : this.modPrograms) this.programs.unregister(program.shader());
        this.modPrograms = translation.programs();
        for (AvelEffectProgram program : this.modPrograms) this.register(program);
        this.lifecycle.setEdits(AvelModPassEdits.CONTROL_OWNER, translation.edits());
        return translation.callbacks();
    }

    /** Side in texels of the shadow map of a shadow view; every pack kind has one shadow map. */
    public int shadowResolution(String view) {
        return this.shadowResolution;
    }

    /** Name of the program that draws kind in the selected dimension of an Iris pack, or null for a native pack or a kind it lacks. */
    public @Nullable String programName(AvelProgramKind kind) {
        if (this.dimension == null) return null;
        AvelProgramSource source = this.pack.resolve(this.dimension, kind);
        return source == null ? null : source.name();
    }

    /**
     * Whether a far class the plan draws takes a source's batches of this addon program: a native pack's far draws take
     * every source, an Iris pack's only the programs they were imported with.
     */
    public boolean drawsFar(String addonProgram) {
        return this.nativePack != null || this.irisGraph != null && this.irisGraph.farPrograms().contains(addonProgram);
    }

    /** Whether the Iris pack composes the geometry of a source with these addon programs itself. */
    public boolean composesAddonGeometry(String opaqueProgram, String translucentProgram) {
        if (this.irisGraph == null) return false;
        Set<String> composed = this.irisGraph.farPrograms();
        return composed.contains(opaqueProgram) || composed.contains(translucentProgram);
    }

    public AvelPack pack() {
        return this.pack;
    }

    public boolean isNative() {
        return this.nativePack != null;
    }

    public AvelPlanLifecycle lifecycle() {
        return this.lifecycle;
    }

    public AvelGraphEffects effects() {
        return this.effects;
    }

    public AvelFrameResources frameResources() {
        return this.frameResources;
    }

    public AvelTargetSettings targetSettings() {
        return this.targetSettings;
    }

    /** Where the loaded pipeline draws particles, read off the particle geometry its scene draws take. */
    public AvelParticleOrdering particleOrdering() {
        return this.particleOrdering;
    }

    private static AvelParticleOrdering particleOrdering(AvelGraphPipeline pipeline) {
        boolean drawsOpaqueParticles = false;
        for (AvelGraphNode node : pipeline.nodes()) {
            if (!(node.work() instanceof AvelGraphWork.SceneDraw draw)) continue;
            if (draw.filter().geometry().contains(AvelGraphGeometry.EARLY_PARTICLES)) return AvelParticleOrdering.BEFORE;
            drawsOpaqueParticles |= draw.filter().geometry().contains(AvelGraphGeometry.OPAQUE_PARTICLES);
        }
        return drawsOpaqueParticles ? AvelParticleOrdering.MIXED : AvelParticleOrdering.AFTER;
    }

    @Override
    public @Nullable AvelTemporalUpscaler activeTemporal() {
        return this.settings.temporalUpscale() && this.temporal.isAvailable() ? this.temporal : null;
    }

    /** Closes what the assembly owns; the plans close with the frame, or with {@link AvelPlanLifecycle#close()} without one. */
    @Override
    public void close() {
        this.lifecycle.close();
        this.shadowScene.close();
        this.effects.close();
        this.programs.close();
        if (this.nativeModules != null) this.nativeModules.liveOptions().close();
        this.customTextures.close();
    }

    private void programFailed(AvelGraphShader shader) {
        this.lifecycle.programFailed(shader);
    }

    private void registerTextures(AvelCustomTextureSlots slots, boolean isNative) {
        this.uniformBlocks.addTo(this.frameResources);
        this.frameResources.addFixed(AvelFrameResources.WHITE, this.fixedTextures.white());
        this.frameResources.addFixed(BLACK, this.fixedTextures.black());
        this.frameResources.addFixed(NOISE, this.customTextures.noiseTexture());
        this.frameResources.addFixed(NORMALS, this.fixedTextures.normals());
        this.frameResources.addFixed(SPECULAR, this.fixedTextures.black());
        for (AvelCustomTextureSlots.Entry entry : slots.entries()) {
            String key = entry.key();
            this.frameResources.addFrame(isNative ? entry.sampler() : key, () -> this.customTextures.texture(key), this.fixedTextures.black());
        }
    }

    private void applyOverlay(AvelGraphPipeline pipeline, AvelBuiltinGraph.Points points, AvelDimension overlayDimension) {
        this.overlay = AvelBuiltinGraph.edits(pipeline, points, new AvelBuiltinGraph.Settings(this.upscale, this.settings.appliesSkyColor(), this.readsCenterDepth, this.mergesSceneDepth));
        for (AvelEffectProgram program : AvelBuiltinGraph.programs(overlayDimension)) this.register(program);
        this.lifecycle.setEdits(AvelBuiltinGraph.OWNER, this.overlay.edits());
    }

    /**
     * Upscaling fixed for the assembly's life: the compiler gives programs the sway output only when the temporal
     * upscaler reads it. The upscalers build their pipelines only when something upscales.
     */
    private AvelBuiltinGraph.Upscale upscale(Settings settings) {
        boolean isScaled = settings.renderScale() < 1.0f;
        if (!isScaled && !settings.temporalUpscale()) return AvelBuiltinGraph.Upscale.NONE;
        return AvelBuiltinGraph.Upscale.of(isScaled, this.fsr.isAvailable(), this.activeTemporal() != null);
    }

    private void register(AvelEffectProgram program) {
        this.programs.register(program.shader(), program.source(), program.samplers(), program.colorOutputs());
    }

    /** Starts checking the pack's modules on the background executor; lexing and checking a whole pack takes several frames. */
    private Native checkNative(Host host, AvelNativeSources sources) {
        String prelude = AvelNativeLoading.prelude(host.isDistantHorizonsPresent(), host.biomeConstants(), this.customUniforms.providerUniforms());
        AvelShaderSession session = AvelNativeLoading.session(sources::file, prelude);
        AvelOptionSet options = this.pack.options();
        CompletableFuture<Checked> checked = CompletableFuture.supplyAsync(() -> checked(session.check(sources.root()), options), this.background);
        if (sources.edits() != null) this.lifecycle.setEdits(AvelPipelineExport.PACK_OWNER, this.packEdits(sources.edits()));
        return new Native(checked, new AvelNativeGraphLoader(AvelNativeProgram.target(this.executor), AvelGpuCapabilities.lackingStores(this.executor)));
    }

    private static Checked checked(AvelShaderSession.Result modules, AvelOptionSet options) {
        return new Checked(modules, AvelNativeLoading.optionValues(modules, options));
    }

    private NativeModules nativeModules(AvelShaderSession.Result checked) {
        List<Option> live = checked.modules().values().stream().flatMap(module -> module.options().stream()).filter(Option::isLive).toList();
        AvelLiveOptions liveOptions = new AvelLiveOptions(this.executor, live);
        liveOptions.addTo(this.frameResources);
        List<SymbolId> computed = checked.modules().values().stream().flatMap(module -> module.computedUniforms().stream()).map(Resource::id).toList();
        return new NativeModules(checked, liveOptions, AvelHostBlock.custom(this.customUniforms.declarations(), computed));
    }

    private List<AvelGraphEdit> packEdits(String text) {
        List<String> editProblems = new ArrayList<>();
        List<AvelGraphEdit> edits;
        try {
            edits = AvelGraphEditCodec.decode(JsonParser.parseString(text), editProblems);
        } catch (JsonParseException exception) {
            this.problems.accept(AvelPipelineExport.EDITS_FILE + " unreadable: " + exception.getMessage());
            return List.of();
        }
        for (String problem : editProblems) this.problems.accept(AvelPipelineExport.EDITS_FILE + ": " + problem);
        return edits;
    }

    /** Starts loading the dimension's graph on the background executor; reflecting and linking its shaders takes a frame. */
    private String selectNative(String dimensionId) {
        AvelNativeGraphLoader loader = this.nativePack.loader();
        Map<SymbolId, Literal> chosen = this.nativeModules != null ? this.optionValues : null;
        this.nativeSelection = new NativeSelection(dimensionId, this.nativePack.checked().thenApplyAsync(checked -> loader.load(checked.modules(), chosen != null ? chosen : checked.optionValues(), dimensionId), this.background));
        return dimensionId;
    }

    private void importNative(boolean waits) {
        NativeSelection selection = this.nativeSelection;
        if (!waits && !selection.graph().isDone()) return;
        this.nativeSelection = null;
        String dimensionId = selection.dimensionId();
        AvelNativeGraph graph;
        try {
            graph = selection.graph().join();
        } catch (CompletionException exception) {
            if (!(exception.getCause() instanceof AvelNativeGraphException failed)) throw exception;
            for (AvelShaderProblem problem : failed.problems()) this.problems.accept(problem.toString());
            return;
        }
        if (this.nativeModules == null) {
            Checked checked = this.nativePack.checked().join();
            this.nativeModules = this.nativeModules(checked.modules());
            this.optionValues = checked.optionValues();
        }
        this.materials.accept(graph.materials());
        this.programs.importNative(graph, List.of(AvelHostBlock.FRAME, this.nativeModules.customBlock(), this.nativeModules.liveOptions().block()));
        this.shadowResolution = graph.shadow().resolution();
        this.reloadOptions = graph.reloadOptions();
        AvelDimension overlayDimension = new AvelDimension(dimensionId);
        this.applyOverlay(graph.pipeline(), AvelBuiltinGraph.Points.nativeGraph(), overlayDimension);
        this.load(new Loaded(graph.pipeline(), AvelPassStages.ofNative(graph.pipeline(), this.overlay.finalNode()), overlayDimension), dimensionId);
    }

    private record NativeSelection(String dimensionId, CompletableFuture<AvelNativeGraph> graph) {
    }

    /** The selected pipeline before any edit, as mod passes find their place in it. */
    private record Loaded(AvelGraphPipeline pipeline, AvelPassStages stages, AvelDimension dimension) {
    }

    private record Native(CompletableFuture<Checked> checked, AvelNativeGraphLoader loader) {
    }

    /** Checked modules with the option values the pack's settings chose for them. */
    private record Checked(AvelShaderSession.Result modules, Map<SymbolId, Literal> optionValues) {
    }

    private record NativeModules(AvelShaderSession.Result checked, AvelLiveOptions liveOptions, AvelHostBlock customBlock) {
    }
}
