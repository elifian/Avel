package dev.elifian.avel.common.runtime;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.material.AvelEmission;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.pass.AvelTargetInfo;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.glsl.program.AvelAddonPrograms;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelPlanResource;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.compat.AvelElementVariantPacks;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.profiler.AvelCpuWork;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.control.scene.AvelElementControlImpl;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.draw.AvelRenderStage;
import dev.elifian.avel.common.runtime.draw.AvelWarmupDrawKeys;
import dev.elifian.avel.common.runtime.edit.AvelPipelineEdits;
import dev.elifian.avel.common.runtime.effect.AvelBuiltinGraph;
import dev.elifian.avel.common.runtime.effect.AvelSceneDepthMerge;
import dev.elifian.avel.common.runtime.effect.AvelShadowLimits;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.frame.AvelGraphFrame;
import dev.elifian.avel.common.runtime.frame.AvelMovedBlocks;
import dev.elifian.avel.common.runtime.frame.AvelSceneDepth;
import dev.elifian.avel.common.runtime.frame.AvelVanillaFade;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelFrameExecutor;
import dev.elifian.avel.common.runtime.graph.AvelFrameResources;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;
import dev.elifian.avel.common.runtime.graph.AvelPlanInstance;
import dev.elifian.avel.common.runtime.graph.AvelPlanLifecycle;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import dev.elifian.avel.common.runtime.host.AvelFrameInput;
import dev.elifian.avel.common.runtime.host.AvelPackWorldFlags;
import dev.elifian.avel.common.runtime.host.AvelRuntime;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl;
import dev.elifian.avel.common.runtime.material.AvelObjectDrawEffects;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus;
import dev.elifian.avel.common.runtime.pack.AvelNativeSources;
import dev.elifian.avel.common.runtime.pack.AvelShaderDump;
import dev.elifian.avel.common.runtime.post.AvelModCallback;
import dev.elifian.avel.common.runtime.post.AvelModPassEdits;
import dev.elifian.avel.common.runtime.program.AvelElementVariantSelector;
import dev.elifian.avel.common.runtime.program.AvelIrisFacts;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.shadow.AvelShadowHost;
import dev.elifian.avel.common.runtime.texture.AvelFixedTextures;
import dev.elifian.avel.common.runtime.texture.AvelPackTextures;
import dev.elifian.avel.common.runtime.texture.AvelPbrTextures;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.runtime.uniform.world.AvelBiomeScope;
import dev.elifian.avel.common.shader.host.AvelHostTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.registries.Registries;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//$$ import dev.elifian.avel.common.runtime.draw.AvelHostDrawBinding;
//$$ import dev.elifian.avel.common.runtime.draw.host.AvelHostDraw;
//#else
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.mixin.access.LightTextureAccessor;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShaderBinding;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import net.minecraft.client.renderer.ShaderInstance;
//#endif

/**
 * A loaded pack running on the frame graph: the {@link AvelPackAssembly} that builds and compiles its plans, the
 * {@link AvelGraphFrame} that walks them through the world phases, and the bindings that put the host's own draws on the
 * plan's programs. Everything the game and other mods ask a running pack answers from here.
 *
 * <p>Render thread only. Owns every part it builds and closes them in {@link #close()}.
 */
public final class AvelGraphRuntime implements AvelRuntime {
    private static final float DEFAULT_RENDER_SCALE = 1.0f;
    private static final int EVERY_FRAME = 1;
    private static final String DUMP_FOLDER = "avsl_dump";

    private final ChaosGpuExecutor executor;
    private final Consumer<String> problems;
    private final AvelProfiler profiler;
    private final AvelElementControlImpl elementControl;
    private final AvelPackWorldFlags worldFlags;
    private final AvelCustomUniforms customUniforms;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelFixedTextures fixedTextures;
    private final AvelPbrTextures pbrTextures;
    private final AvelDrawUniforms drawUniforms;
    private final AvelVanillaFade vanillaFade;
    private final AvelMovedBlocks movedBlocks;
    private final AvelFrameState frameState = new AvelFrameState();
    private final AvelPackAssembly assembly;
    private final AvelGraphFrame frame;
    private final Supplier<Collection<AvelDrawKey>> warmupDrawKeys;
    private final AvelMaterialRegistryImpl materialRegistry;
    private AvelMaterials materials;
    private CompletableFuture<Void> materialsResolved;

    /**
     * @param name name the pack is selected by, which the player's edits of its pipeline are kept under
     * @param nativeSources modules of a native pack, or null for an Iris pack
     * @param renderScale share of the window the scene renders at; zero or less renders at full size
     * @param shadowCadence frames between redraws of the shadow map
     */
    public AvelGraphRuntime(AvelRuntimeManager manager, String name, AvelPack pack, AvelElementVariantPacks elementVariants, AvelGbufferLayout gbuffer, boolean appliesSkyColor, AvelPackTextures textures, @Nullable AvelNativeSources nativeSources, float renderScale, int shadowCadence, AvelShadowLimits limits, boolean temporalUpscale) {
        this.executor = ChaosGpu.executor();
        this.problems = message -> manager.runtimeProblem(this, message);
        this.profiler = manager.profiler();
        this.materialRegistry = manager.materials();
        this.selectMaterials(pack.materials());
        this.elementControl = manager.elements();
        AvelElementVariantSelector variants = new AvelElementVariantSelector(elementVariants, this.elementControl::currentMode);
        this.worldFlags = new AvelPackWorldFlags(pack, variants);
        AvelStandardUniforms standardUniforms = new AvelStandardUniforms(pack, manager.scene(), this.elementControl, manager.geometrySources()::shadowReach, !this.worldFlags.voxelizesLightBlocks());
        AvelFamilyInjections injections = new AvelFamilyInjections(manager.injectionProviders());
        this.customUniforms = new AvelCustomUniforms(pack.properties(), manager.uniformProviders());
        this.uniformBlocks = new AvelUniformBlocks(this.executor, this.customUniforms);
        this.fixedTextures = new AvelFixedTextures(this.executor);
        this.pbrTextures = new AvelPbrTextures(this.executor, this.fixedTextures.normals(), this.fixedTextures.black());
        this.drawUniforms = new AvelDrawUniforms(this.uniformBlocks, this.pbrTextures);
        this.vanillaFade = new AvelVanillaFade(this.executor, manager.geometrySources()::drawnReach);
        this.movedBlocks = new AvelMovedBlocks(this.executor);
        AvelSceneDepth sceneDepth = new AvelSceneDepth(this.executor);
        for (String problem : pack.diagnostics()) this.problems.accept(problem);

        AvelSceneDepthMerge sceneDepthMerge = this.mergesSceneDepth(manager) ? new AvelSceneDepthMerge(this.executor, standardUniforms, this.uniformBlocks, manager.geometrySources()::sceneReach, sceneDepth) : null;
        AvelShaderDump dump = manager.setting(AvelConfig.DUMP_SHADERS) ? AvelShaderDump.open(manager.shaderpacksDirectory().resolve(DUMP_FOLDER), pack.name()) : null;
        AvelPipelineEdits playerEdits = AvelPipelineEdits.open(manager.configDirectory(), name, pack.options().profile());
        AvelShadowHost shadowHost = this.createShadowHost(manager, pack, standardUniforms, limits);
        AvelPackAssembly.Host host = new AvelPackAssembly.Host(this.executor, Util.backgroundExecutor(), standardUniforms, this.customUniforms, this.uniformBlocks, this.fixedTextures, injections, variants, new FrameSteps(), sceneDepth::takeGeometryDepth, sceneDepthMerge, shadowHost, manager.postEffects(), manager.programs(), this::createModCallback, this::selectMaterials, this::drawKeysToWarmUp, biomeConstants(), AvelAddonPrograms.baseKind(AvelDistantHorizonsPrograms.TERRAIN) != null, dump, playerEdits, this.problems);
        AvelPackAssembly.Settings settings = new AvelPackAssembly.Settings(renderScale > 0.0f ? renderScale : DEFAULT_RENDER_SCALE, temporalUpscale, appliesSkyColor, limits.maxMapResolution());
        this.assembly = new AvelPackAssembly(host, pack, textures, gbuffer, nativeSources, settings);

        int effectiveShadowCadence = this.worldFlags.voxelizesLightBlocks() ? EVERY_FRAME : Math.max(EVERY_FRAME, shadowCadence);
        this.frame = new AvelGraphFrame(settings.renderScale(), effectiveShadowCadence, pack.properties().flag("oldHandLight", true), this.executor, this.assembly.lifecycle(), this.assembly, variants, injections, manager.events(), manager.materials(), this.frameState, this.uniformBlocks, this.drawUniforms, standardUniforms, this.vanillaFade, this.movedBlocks, sceneDepth, this.assembly::shadowResolution, this.fixedTextures.black(), this.problems, this.profiler);
        this.registerFrameResources();
        this.hostDraws = this.createHostDraws(manager, pack.properties().flag("beacon.beam.depth", false));
        //#if MC >= 26.3
        //$$ this.warmupDrawKeys = new AvelWarmupDrawKeys();
        //#else
        this.warmupDrawKeys = new AvelWarmupDrawKeys(this.hostDraws);
        //#endif
        //#if MC < 26.3
        manager.regions().attach(this.frame.regions());
        //#endif
    }

    /** Textures outside the plan that programs sample by name; the depth, sky and column textures change hands mid-frame. */
    private void registerFrameResources() {
        AvelFrameResources resources = this.assembly.frameResources();
        ChaosGpuTexture black = this.fixedTextures.black();
        resources.setMaterialMaps(this.pbrTextures);
        resources.addFrame(AvelHostTexture.GTEXTURE.slName(), () -> this.executor.minecraftTexture(TextureAtlas.LOCATION_BLOCKS), black);
        resources.addFrame(AvelHostTexture.LIGHTMAP.slName(), this::lightmap, black);
        resources.addFrame(AvelHostTexture.MOVED_BLOCKS.slName(), this.movedBlocks::texture, black);
        resources.addFrame(AvelBuiltinGraph.SKY_OVERRIDE, this.frame.skyOverride()::sampledTexture, black);
        resources.addFrame(AvelBuiltinGraph.GEOMETRY_DEPTH, this.frame.sceneDepth()::geometryDepth, black);
        resources.addFrame(AvelIrisFacts.GEOMETRY_OPAQUE_DEPTH, this.frame.sceneDepth()::geometryOpaqueDepth, black);
        resources.addFrame(AvelIrisFacts.MAIN_DEPTH, this.frame.sceneDepth()::texture, black);
        resources.addFrame(AvelIrisFacts.VANILLA_COLUMNS, this.vanillaFade.columns()::texture, black);
        for (String sampler : this.customUniforms.samplers().keySet()) {
            resources.addFrame(sampler, () -> this.providerTexture(sampler), this.customUniforms.isBufferSampler(sampler) ? this.fixedTextures.emptyTexels() : black);
        }
    }

    /** Only packs loaded with a geometry source pay for the merge, which runs on compute shaders with image load/store. */
    private boolean mergesSceneDepth(AvelRuntimeManager manager) {
        return manager.geometrySources().hasSources() && this.executor.supports(ChaosGpuFeature.COMPUTE) && this.executor.supports(ChaosGpuFeature.SHADER_IMAGE);
    }

    /**
     * Takes the materials of the selected graph: the registry installs them at once when the world draws this runtime,
     * otherwise resolves them in the background until the pack lifecycle activates it.
     */
    private void selectMaterials(AvelMaterials selected) {
        this.materials = selected;
        if (AvelWorld.runtime() == this) this.materialRegistry.install(selected);
        else this.materialsResolved = this.materialRegistry.prepare(selected);
    }

    public AvelMaterials materials() {
        return this.materials;
    }

    public boolean areMaterialsResolved() {
        return this.materialsResolved.isDone();
    }

    private Collection<AvelDrawKey> drawKeysToWarmUp() {
        return this.warmupDrawKeys.get();
    }

    /** Biome ids of the joined level, else of the vanilla biomes a pack loaded from the title screen starts with. */
    public static Map<String, Integer> biomeConstants() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return AvelBiomeScope.vanillaBiomeConstants();
        //#if MC >= 26.3
        //$$ return AvelBiomeScope.biomeConstants(level.registryAccess().lookupOrThrow(Registries.BIOME));
        //#else
        return AvelBiomeScope.biomeConstants(level.registryAccess().registryOrThrow(Registries.BIOME));
        //#endif
    }

    @Override
    public void leaveLevel() {
        this.frame.leaveLevel();
    }

    public void close() {
        //#if MC < 26.3
        this.detachHost();
        //#endif
        this.frameState.setFrameActive(false);
        this.frame.close();
        this.assembly.close();
        this.pbrTextures.close();
        this.vanillaFade.close();
        this.movedBlocks.close();
        this.fixedTextures.close();
        this.uniformBlocks.close();
    }

    /** Takes option values without a new runtime; false when they need one, see {@link AvelPackAssembly#adoptOptions}. */
    public boolean adoptOptions(AvelOptionSet options) {
        return this.assembly.adoptOptions(options);
    }

    public boolean runsOn(ChaosGpuExecutor current) {
        return this.executor == current;
    }

    public AvelGraphFrame frame() {
        return this.frame;
    }

    public AvelFixedTextures fixedTextures() {
        return this.fixedTextures;
    }

    public boolean packFlag(String key, boolean fallback) {
        return this.worldFlags.flag(key, fallback);
    }

    public boolean prepareProgramsForCurrentLevel() {
        return this.frame.prepareForCurrentLevel();
    }

    public void prepareProgramsForLevelBeingLoaded() {
        this.frame.prepareForLevelBeingLoaded();
    }

    public @Nullable AvelLoadingStatus loadingStatus() {
        return this.frame.loadingStatus();
    }

    /** Returns the stage of each pack pass the running plan executes, in execution order. */
    public Map<String, AvelStage> passes() {
        AvelPlanInstance active = this.assembly.lifecycle().active();
        if (active == null) return Map.of();
        Map<String, AvelStage> passes = new LinkedHashMap<>();
        for (AvelPlanStep step : active.plan().steps()) {
            if (!(step instanceof AvelPlanStep.Run run)) continue;
            AvelStage stage = AvelGraphFrame.stageOf(run.node().id());
            if (stage != null) passes.put(run.node().id(), stage);
        }
        return passes;
    }

    /** Returns the textures of the running plan, with the size and format they have now. */
    public List<AvelTargetInfo> targetInfo() {
        AvelPlanInstance active = this.assembly.lifecycle().active();
        if (active == null) return List.of();
        List<AvelTargetInfo> targets = new ArrayList<>();
        for (AvelPlanResource resource : active.plan().resources()) {
            if (resource.id().equals(AvelHostGraphIds.OUTPUT) || !(resource.definition() instanceof AvelGraphResource.Texture definition)) continue;
            ChaosGpuTexture texture = this.targetTexture(resource.id());
            if (texture != null) targets.add(new AvelTargetInfo(resource.id(), definition.format(), texture.width(), texture.height()));
        }
        return targets;
    }

    /** Returns the current texture of a resource of the running plan, or null when the plan has no such texture. */
    public @Nullable ChaosGpuTexture targetTexture(String name) {
        AvelPlanInstance active = this.assembly.lifecycle().active();
        int resource = active == null ? -1 : active.plan().resourceIndex(name);
        return resource >= 0 && active.textures().current(resource, active.state()) instanceof ChaosGpuTexture texture ? texture : null;
    }

    /** Returns the pack program the family draws with in this phase, or null outside geometry and for native packs. */
    public @Nullable String activeProgram(AvelProgramFamily family) {
        AvelWorldPhase phase = this.frameState.geometryPhase();
        if (!this.frameState.isFrameActive() || phase == null) return null;
        AvelProgramKind kind = AvelVanillaShaderMap.kind(family, phase);
        if (kind != null && this.frameState.isShadowPass()) kind = AvelVanillaShaderMap.shadowKind(kind);
        return kind == null ? null : this.assembly.programName(kind);
    }

    public boolean drawsFar(String addonProgram) {
        return this.assembly.drawsFar(addonProgram);
    }

    public boolean composesAddonGeometry(String opaqueProgram, String translucentProgram) {
        return this.assembly.composesAddonGeometry(opaqueProgram, translucentProgram);
    }

    public void writeMaterialIds(int entityId, int blockEntityId, int itemId) {
        this.drawUniforms.writeMaterialIds(entityId, blockEntityId, itemId);
    }

    public void writeDrawEmission(AvelEmission emission) {
        this.drawUniforms.writeDrawEmission(emission);
    }

    public void writeObjectEffects(AvelObjectDrawEffects effects) {
        this.drawUniforms.writeObjectEffects(effects);
    }

    public void writeEntityMotion(float x, float y, float z) {
        this.drawUniforms.writeEntityMotion(x, y, z);
    }

    public void writeHandMotion(Matrix4fc motion) {
        this.drawUniforms.writeHandMotion(motion);
    }

    @Override
    public boolean isActive() {
        return this.frameState.isFrameActive();
    }

    @Override
    public void enterPhase(AvelWorldPhase phase, AvelFrameInput frameInput) {
        if (phase == AvelWorldPhase.FRAME_BEGIN) this.assembly.refreshModEdits();
        this.frame.enterPhase(phase, frameInput);
    }

    @Override
    public boolean isRenderingShadow() {
        return this.frameState.isShadowPass();
    }

    @Override
    public boolean isDrawingGbuffers(AvelWorldPhase phase) {
        return this.frameState.isDrawingGbuffers() && this.frameState.geometryPhase() == phase;
    }

    @Override
    public float nearestUnmeshedColumn() {
        return this.vanillaFade.columns().nearestMissingDistance();
    }

    @Override
    public boolean shouldDrawVanillaEntityShadows() {
        AvelPlanInstance active = this.assembly.lifecycle().active();
        return !this.frameState.isFrameActive() || active == null || active.plan().resourceIndex(AvelHostGraphIds.SHADOW_DEPTH) < 0;
    }

    @Override
    public @Nullable AvelSceneDraws terrainDraws(TerrainLayer layer) {
        return this.hostDraws.terrainDraws(layer, this.frameState.isShadowPass());
    }

    @Override
    public AvelPlanLifecycle plans() {
        return this.assembly.lifecycle();
    }

    @Override
    public boolean shouldDrawClouds() {
        return this.worldFlags.shouldDrawClouds();
    }

    @Override
    public float sunPathRotation() {
        return this.worldFlags.sunPathRotation();
    }

    @Override
    public boolean hasSeparateAo() {
        return this.worldFlags.hasSeparateAo();
    }

    @Override
    public boolean hasDirectionalShading() {
        return this.worldFlags.hasDirectionalShading();
    }

    @Override
    public boolean voxelizesLightBlocks() {
        return this.worldFlags.voxelizesLightBlocks();
    }

    @Override
    public boolean hasFrustumCulling() {
        return this.worldFlags.hasFrustumCulling();
    }

    @Override
    public boolean separatesEntityDraws() {
        return this.worldFlags.separatesEntityDraws();
    }

    @Override
    public boolean writesWeatherDepth() {
        return this.worldFlags.writesWeatherDepth();
    }

    @Override
    public boolean shouldDrawSkyObject(SkyObject object) {
        return this.worldFlags.shouldDrawSkyObject(object);
    }

    @Override
    public boolean shouldDrawOverlay(Overlay overlay) {
        return this.worldFlags.shouldDrawOverlay(overlay);
    }

    @Override
    public boolean shouldDrawWeather() {
        return this.worldFlags.shouldDrawWeather();
    }

    @Override
    public boolean shouldSpawnWeatherParticles() {
        return this.worldFlags.shouldSpawnWeatherParticles();
    }

    @Override
    public boolean allowsDynamicHandLight() {
        return this.worldFlags.allowsDynamicHandLight();
    }

    @Override
    public @Nullable AvelParticleOrdering particleOrdering() {
        return this.frameState.isFrameActive() ? this.assembly.particleOrdering() : null;
    }

    @Override
    public float @Nullable [] skyObjectTint(SkyObject object) {
        return object == SkyObject.HORIZON ? this.executor.hostGlobals().fogColor() : null;
    }

    @Override
    public void setCurrentSkyObject(@Nullable SkyObject object) {
        if (!this.frameState.isFrameActive()) return;
        this.routeSkyObjectDraws(object);
        this.drawUniforms.enterRenderStage(AvelRenderStage.forSkyObject(object), skyObjectUniformOf(object));
    }

    private boolean isAdditiveVanillaSprite(AvelSkyElement element) {
        return element != AvelSkyElement.SKY && !this.elementControl.isDrawnByUnshadedModRenderer(element);
    }

    private static @Nullable AvelSkyElement skyElementOf(@Nullable SkyObject object) {
        if (object == null) return null;
        return switch (object) {
            case SUN -> AvelSkyElement.SUN;
            case MOON -> AvelSkyElement.MOON;
            case STARS -> AvelSkyElement.STARS;
            case HORIZON -> null;
            default -> AvelSkyElement.SKY;
        };
    }

    private static int skyObjectUniformOf(@Nullable SkyObject object) {
        if (object == null) return AvelFrameLayout.SKY_OBJECT_NONE;
        return switch (object) {
            case SUN -> AvelFrameLayout.SKY_OBJECT_SUN;
            case MOON -> AvelFrameLayout.SKY_OBJECT_MOON;
            case STARS -> AvelFrameLayout.SKY_OBJECT_STARS;
            default -> AvelFrameLayout.SKY_OBJECT_NONE;
        };
    }

    /** Forwards the steps of the plans to the frame, which is built after the lifecycle that calls this. */
    private final class FrameSteps implements AvelFrameExecutor.Listener {
        @Override
        public boolean beforeStep(int step) {
            return AvelGraphRuntime.this.frame.listener().beforeStep(step);
        }

        @Override
        public void afterStep(int step) {
            AvelGraphRuntime.this.frame.listener().afterStep(step);
        }
    }

    //#if MC >= 26.3
    //$$ private final AvelHostDrawBinding hostDraws;
//$$
    //$$ private AvelHostDrawBinding createHostDraws(AvelRuntimeManager manager, boolean doesBeaconBeamWriteDepth) {
        //$$ return new AvelHostDrawBinding(this.executor, this.frameState, this.drawUniforms, this.frame, this.assembly, manager::programProviders, () -> AvelMaterialIds.bind(this), doesBeaconBeamWriteDepth);
    //$$ }
//$$
    //$$ private AvelShadowHost createShadowHost(AvelRuntimeManager manager, AvelPack pack, AvelStandardUniforms standardUniforms, AvelShadowLimits limits) {
        //$$ return new AvelShadowHost(pack, standardUniforms, manager.events(), this.frameState, this.drawUniforms, this.uniformBlocks.frame(), limits.maxCasterDistanceBlocks(), this.profiler);
    //$$ }
//$$
    //$$ private AvelGraphEffect createModCallback(AvelModPassEdits.Callback callback) {
        //$$ return new AvelModCallback(callback, this.problems);
    //$$ }
//$$
    //$$ private ChaosGpuTexture lightmap() {
        //$$ return this.executor.lightmapTexture();
    //$$ }
//$$
    //$$ private @Nullable ChaosGpuTexture providerTexture(String sampler) {
        //$$ return this.customUniforms.samplerTexture(sampler);
    //$$ }
//$$
    //$$ @Override
    //$$ public void forceDrawFamily(@Nullable AvelProgramFamily family) {
        //$$ this.hostDraws.forceFamily(family);
    //$$ }
//$$
    //$$ @Override
    //$$ public @Nullable ChaosGpuTexture translucentDepthTexture() {
        //$$ return this.frame.translucentDepthTexture();
    //$$ }
//$$
    //$$ @Override
    //$$ public void copyTranslucentDepth() {
        //$$ this.frame.copyTranslucentDepth();
    //$$ }
//$$
    //$$ @Override
    //$$ public boolean takeOverDraw(AvelHostDraw draw) {
        //$$ if (!this.hostDraws.canTakeOverDraws()) return false;
        //$$ int bindingScope = this.profiler.beginCpu(AvelCpuWork.VANILLA_SHADER_BINDING);
        //$$ boolean isDrawn = this.hostDraws.apply(draw);
        //$$ this.profiler.end(bindingScope);
        //$$ return isDrawn;
    //$$ }
//$$
    //$$ @Override
    //$$ public boolean takesOverTerrainDraws() {
        //$$ return true;
    //$$ }
//$$
    //$$ private void routeSkyObjectDraws(@Nullable SkyObject object) {
        //$$ AvelSkyElement element = skyElementOf(object);
        //$$ boolean isUnshaded = element != null && this.elementControl.isUnshaded(element);
        //$$ this.frame.skyOverride().route(isUnshaded, isUnshaded && this.isAdditiveVanillaSprite(element));
    //$$ }
//$$
    //$$ @Override
    //$$ public @Nullable GpuTextureView routeVanillaSkyPass(int width, int height) {
        //$$ boolean hasUnshadedElement = this.frameState.isFrameActive() && !this.frameState.isShadowPass() && this.elementControl.unshadedMask() != 0;
        //$$ return hasUnshadedElement ? this.frame.skyOverride().routeVanillaPass(width, height) : null;
    //$$ }
//$$
    //$$ @Override
    //$$ public void endVanillaSkyPass() {
        //$$ this.frame.skyOverride().endVanillaPass();
    //$$ }
//$$
    //$$ @Override
    //$$ public boolean masksSkyAlpha() {
        //$$ return this.frame.skyOverride().isMaskingAlpha();
    //$$ }
//$$
    //$$ @Override
    //$$ public @Nullable GpuTextureView weatherMaskTarget() {
        //$$ return this.frameState.isFrameActive() && !this.frameState.isShadowPass() ? this.frame.skyOverride().weatherMaskTarget() : null;
    //$$ }
    //#else
    private final AvelVanillaShaderBinding hostDraws;

    private AvelVanillaShaderBinding createHostDraws(AvelRuntimeManager manager, boolean doesBeaconBeamWriteDepth) {
        return new AvelVanillaShaderBinding(this.executor, this.frameState, this.drawUniforms, this.frame, this.assembly, manager::programProviders, () -> AvelMaterialIds.bind(this), doesBeaconBeamWriteDepth);
    }

    private void detachHost() {
        AvelRuntimeManager.get().regions().detach(this.frame.regions());
        this.hostDraws.release();
    }

    private AvelShadowHost createShadowHost(AvelRuntimeManager manager, AvelPack pack, AvelStandardUniforms standardUniforms, AvelShadowLimits limits) {
        return new AvelShadowHost(pack, standardUniforms, manager.events(), this.frameState, this.drawUniforms, this.uniformBlocks.frame(), this::releaseVanillaShader, limits.maxCasterDistanceBlocks(), this.profiler);
    }

    private AvelGraphEffect createModCallback(AvelModPassEdits.Callback callback) {
        return new AvelModCallback(callback, () -> this.frame.skyOverride().glTextureIdOrZero(), this.problems);
    }

    private ChaosGpuTexture lightmap() {
        LightTextureAccessor lightTexture = (LightTextureAccessor) Minecraft.getInstance().gameRenderer.lightTexture();
        return ChaosGlInterop.wrapTexture(lightTexture.avel$lightTexture().getId(), "lightmap");
    }

    /** The texture a uniform provider set for its sampler, or null while it has set none. */
    private @Nullable ChaosGpuTexture providerTexture(String sampler) {
        int texture = this.customUniforms.samplerTexture(sampler);
        return texture > 0 ? ChaosGlInterop.wrapTexture(texture, sampler) : null;
    }

    @Override
    public void forceDrawFamily(@Nullable AvelProgramFamily family) {
        this.hostDraws.forceFamily(family);
    }

    @Override
    public int copyTranslucentDepth() {
        return this.frame.copyTranslucentDepth();
    }

    @Override
    public boolean applyVanillaShader(ShaderInstance shader, VertexFormat boundFormat) {
        if (!this.hostDraws.canTakeOverDraws()) return false;
        int bindingScope = this.profiler.beginCpu(AvelCpuWork.VANILLA_SHADER_BINDING);
        boolean isApplied = this.hostDraws.apply(shader, boundFormat);
        this.profiler.end(bindingScope);
        return isApplied;
    }

    @Override
    public void jitterKeptVanillaShader(ShaderInstance shader) {
        if (shader.PROJECTION_MATRIX != null && this.frameState.isDrawingGeometry() && !this.frameState.isShadowPass()) {
            this.drawUniforms.jitterProjection(shader.PROJECTION_MATRIX);
        }
    }

    @Override
    public void releaseVanillaShader() {
        this.hostDraws.release();
    }

    @Override
    public @Nullable ChaosGpuPipeline bindRetainedGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        return this.hostDraws.canTakeOverDraws() ? this.hostDraws.bindRetained(pass, shader, injections) : null;
    }

    @Override
    public @Nullable ChaosGpuPipeline bindEffectGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        return this.hostDraws.canTakeOverDraws() ? this.hostDraws.bindEffect(pass, shader, injections) : null;
    }

    @Override
    public @Nullable ChaosGpuPipeline bindForeignGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVertexLayout layout) {
        return this.hostDraws.canTakeOverDraws() ? this.hostDraws.bindForeign(pass, shader, layout) : null;
    }

    @Override
    public void releaseChaosGeometry() {
        this.hostDraws.releaseRetained();
    }

    @Override
    public boolean vanillaShaderMatches(VertexFormat format) {
        return this.hostDraws.matches(format);
    }

    private void routeSkyObjectDraws(@Nullable SkyObject object) {
        AvelSkyElement element = skyElementOf(object);
        AvelSkyOverride skyOverride = this.frame.skyOverride();
        if (element == null || !this.elementControl.isUnshaded(element)) skyOverride.unbindIfBound();
        else if (this.isAdditiveVanillaSprite(element)) skyOverride.bindForAdditiveSprites();
        else skyOverride.bind();
    }

    @Override
    public boolean beginWeatherMaskOverSkyOverride() {
        AvelSkyOverride skyOverride = this.frame.skyOverride();
        if (!this.frameState.isFrameActive() || this.frameState.isShadowPass() || !skyOverride.isUsedThisFrame()) return false;
        this.hostDraws.release();
        skyOverride.bind();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        return true;
    }

    @Override
    public void endWeatherMaskOverSkyOverride() {
        RenderSystem.defaultBlendFunc();
        this.frame.skyOverride().unbindIfBound();
    }

    @Override
    public boolean interceptVanillaUniform(Uniform uniform) {
        return this.hostDraws.interceptUniform(uniform);
    }

    @Override
    public void uploadInterceptedUniforms(VertexBuffer drawnStaticBuffer) {
        AvelWorldPhase phase = this.frameState.geometryPhase();
        boolean isTerrain = phase == AvelWorldPhase.TERRAIN_OPAQUE || phase == AvelWorldPhase.TERRAIN_TRANSLUCENT;
        this.drawUniforms.writeBufferMotion(isTerrain ? drawnStaticBuffer : null);
        this.uniformBlocks.uploadFrameChanges();
    }

    @Override
    public boolean redirectMainTarget() {
        return this.frame.redirectMainTarget();
    }

    @Override
    public int sceneDepthTexture() {
        return this.frame.sceneDepthTexture();
    }

    @Override
    public void fitScreenSizeToTargets(ShaderInstance shader) {
        this.frame.fitScreenSize(shader);
    }
    //#endif
}
