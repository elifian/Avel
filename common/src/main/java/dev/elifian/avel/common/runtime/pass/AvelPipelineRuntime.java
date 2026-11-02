package dev.elifian.avel.common.runtime.pass;

import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.geometry.AvelGeometryDepthState;
import dev.elifian.avel.common.api.geometry.AvelSceneDepthMode;
import dev.elifian.avel.common.api.material.AvelEmission;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.pass.AvelTargetInfo;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.compat.AvelElementVariantPacks;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.directive.AvelAlphaTest;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.profiler.AvelCpuWork;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelGpuCapabilities;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.region.AvelRegionFrame;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.control.scene.AvelElementControlImpl;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.draw.AvelGbufferBinding;
import dev.elifian.avel.common.runtime.effect.AvelCenterDepth;
import dev.elifian.avel.common.runtime.effect.AvelFsrUpscaler;
import dev.elifian.avel.common.runtime.effect.AvelSceneDepthMerge;
import dev.elifian.avel.common.runtime.effect.AvelScreenCopy;
import dev.elifian.avel.common.runtime.effect.AvelShadowLimits;
import dev.elifian.avel.common.runtime.effect.AvelShadowPass;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.avel.common.runtime.frame.AvelFrameScheduler;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.material.AvelObjectDrawEffects;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus;
import dev.elifian.avel.common.runtime.pack.AvelShaderDump;
import dev.elifian.avel.common.runtime.post.AvelFinalOverlays;
import dev.elifian.avel.common.runtime.post.AvelModPasses;
import dev.elifian.avel.common.runtime.post.AvelPostStack;
import dev.elifian.avel.common.runtime.program.AvelElementVariantSelector;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramCompiler;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.runtime.program.AvelProgramResources;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.texture.AvelImage;
import dev.elifian.avel.common.runtime.texture.AvelPackTextures;
import dev.elifian.avel.common.runtime.texture.AvelPbrTextures;
import dev.elifian.avel.common.runtime.texture.AvelStorageBuffers;
import dev.elifian.avel.common.runtime.texture.target.AvelColorBuffer;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.world.AvelFrameInput;
import dev.elifian.avel.common.world.AvelRuntime;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.terrain.AvelTerrainProgram;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import org.joml.Matrix4fc;
//#if MC < 26.3
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
import dev.elifian.avel.common.runtime.post.AvelModPassContext;
import dev.elifian.avel.common.runtime.post.AvelPostChains;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import net.minecraft.client.renderer.ShaderInstance;
//#else
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//#endif
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.runtime.draw.AvelHostDrawBinding;
//$$ import dev.elifian.avel.common.runtime.draw.host.AvelHostDraw;
//#else
import dev.elifian.avel.common.runtime.draw.AvelVanillaShaderBinding;
import dev.elifian.avel.common.runtime.region.AvelRegionPipeline;
//#endif

public final class AvelPipelineRuntime implements AvelRuntime {
    private static final float DEFAULT_RENDER_SCALE = 1.0f;
    private static final int MINIMUM_SHADOW_CADENCE = 1;
    private static final String IMAGE_FLAG_PREFIX = "image.";
    private static final String CLOUDS_OFF = "off";
    private static final String COLOR_TEXTURE_PREFIX = "colortex";
    private static final String DEPTH_TEXTURE_PREFIX = "depthtex";
    private static final String SHADOW_DEPTH_TEXTURE_PREFIX = "shadowtex";
    private static final String DEPTH_FORMAT = "DEPTH";
    private static final int DEPTH_TEXTURE_COUNT = 3;
    private static final int SHADOW_DEPTH_TEXTURE_COUNT = 2;

    private final AvelFsrUpscaler upscaler;
    private final AvelPackProperties properties;
    private final AvelElementVariantSelector variantSelector;
    private final boolean hasSeparateAo;
    private final boolean hasDirectionalShading;
    private final boolean voxelizesLightBlocks;
    private final boolean hasFrustumCulling;
    private final boolean separatesEntityDraws;
    private final boolean writesWeatherDepth;
    private final float sunPathRotation;
    private final AvelElementControlImpl elementControl;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelTargets targets;
    private final AvelPbrTextures pbrTextures;
    private final AvelStorageBuffers storageBuffers;
    private final AvelFrameState frameState = new AvelFrameState();
    private final AvelDrawUniforms drawUniforms;
    private final AvelSkyOverride skyOverride;
    private final AvelScreenCopy screenCopy;
    private final AvelProgramLibrary library;
    private final AvelImageClears imageClears;
    private final AvelFrameScheduler frameScheduler;
    private final AvelProfiler profiler;
    private final AvelPostStack postStack;
    private final AvelGbufferBinding gbufferBinding;
    private final AvelSceneDepthMerge sceneDepthMerge;
    private final AvelCenterDepth centerDepth;
    private final ChaosGpuExecutor executor;

    public AvelPipelineRuntime(AvelRuntimeManager manager, AvelPack pack, AvelElementVariantPacks elementVariants, AvelGbufferLayout gbufferLayout, boolean appliesSkyColor, AvelPackTextures packTextures, float renderScale, int shadowCadence, AvelShadowLimits shadowLimits, boolean temporalUpscale) {
        Consumer<String> problemReporter = message -> manager.runtimeProblem(this, message);
        ChaosGpuExecutor executor = ChaosGpu.executor();
        this.executor = executor;
        this.profiler = manager.profiler();
        AvelPassDirectives passDirectives = pack.passes();
        this.properties = pack.properties();
        this.hasSeparateAo = this.properties.flag("separateAo", false);
        this.hasDirectionalShading = this.properties.flag("oldLighting", false);
        this.voxelizesLightBlocks = this.properties.flag("voxelizeLightBlocks", false);
        this.hasFrustumCulling = this.properties.flag("frustum.culling", true);
        this.separatesEntityDraws = this.properties.flag("separateEntityDraws", false);
        this.writesWeatherDepth = this.properties.flag("rain.depth", false);
        this.sunPathRotation = pack.constants().number("sunPathRotation", 0.0f);
        this.elementControl = manager.elements();
        AvelStandardUniforms standardUniforms = new AvelStandardUniforms(pack, manager.scene(), this.elementControl, manager.geometrySources()::shadowReach, !this.voxelizesLightBlocks);
        AvelCustomUniforms customUniforms = new AvelCustomUniforms(this.properties, manager.uniformProviders());
        AvelFamilyInjections familyInjections = new AvelFamilyInjections(manager.injectionProviders());
        this.uniformBlocks = new AvelUniformBlocks(executor, customUniforms);
        this.targets = createTargets(executor, pack, packTextures, shadowLimits.maxMapResolution(), this.uniformBlocks);
        this.pbrTextures = new AvelPbrTextures(executor, this.targets.defaultNormalsTexture(), this.targets.blackTexture());
        List<AvelImage> imagesClearedEachFrame = imagesClearedEachFrame(this.properties, this.targets);
        reportLoadProblems(pack, customUniforms, problemReporter);
        this.storageBuffers = createStorageBuffers(executor, passDirectives, problemReporter);

        this.drawUniforms = new AvelDrawUniforms(this.uniformBlocks, this.pbrTextures);
        //#if MC < 26.3
        this.mainTarget = new AvelMainTargetRedirect(this.targets, this.frameState);
        //#endif
        //#if MC >= 26.3
        //$$ this.skyOverride = new AvelSkyOverride(executor, this.targets);
        //#else
        this.skyOverride = new AvelSkyOverride(executor, this.targets, this.mainTarget);
        //#endif
        this.screenCopy = new AvelScreenCopy(executor, this.targets);
        AvelPassStates passStates = new AvelPassStates(passDirectives, executor.supports(ChaosGpuFeature.PER_ATTACHMENT_BLEND));
        AvelProgramResources resources = new AvelProgramResources(executor, this.targets, this.pbrTextures, customUniforms, this.storageBuffers, this.uniformBlocks, this.frameState, this.skyOverride, this.screenCopy);
        this.gbufferBinding = createGbufferBinding(passStates, resources);
        AvelProgramCompiler compiler = new AvelProgramCompiler(executor, customUniforms, this.targets.packConstantOverrides(), gbufferLayout, problemReporter, this.targets::markDepthSampled, this.targets::markShadowAllGeometryDepthSampled, temporalUpscale, shaderDump(manager, pack));
        this.variantSelector = new AvelElementVariantSelector(elementVariants, this.elementControl::currentMode);
        this.library = new AvelProgramLibrary(pack, compiler, this.gbufferBinding, familyInjections, problemReporter, this.variantSelector);
        this.imageClears = new AvelImageClears(executor, imagesClearedEachFrame, problemReporter);
        //#if MC >= 26.3
        //$$ this.hostDrawBinding = new AvelHostDrawBinding(executor, this.library, this.frameState, this.drawUniforms, gbufferBinding, this.skyOverride, familyInjections, manager::programProviders, () -> AvelMaterialIds.bind(this), problemReporter, this.properties.flag("beacon.beam.depth", false));
        //#else
        this.vanillaShaderBinding = new AvelVanillaShaderBinding(executor, this.library, this.frameState, this.drawUniforms, gbufferBinding, this.skyOverride, familyInjections, manager::programProviders, () -> AvelMaterialIds.bind(this), problemReporter, this.properties.flag("beacon.beam.depth", false));
        //#endif

        AvelComputeDispatch computeDispatch = new AvelComputeDispatch(executor, this.targets, resources, passDirectives, this.storageBuffers);
        this.upscaler = new AvelFsrUpscaler(executor, problemReporter, temporalUpscale);
        AvelRegionFrame regionFrame = new AvelRegionFrame(this.uniformBlocks, this.targets);
        AvelFullscreenPass fullscreenPass = new AvelFullscreenPass(executor, this.targets, passDirectives, passStates, resources, this.upscaler, regionFrame);
        //#if MC < 26.3
        this.regionPipeline = new AvelRegionPipeline(executor, this.frameState, this.uniformBlocks, this.drawUniforms, standardUniforms, this.targets, this.mainTarget, regionFrame);
        //#endif
        AvelModPasses modPasses = createModPasses(manager, executor, fullscreenPass, computeDispatch, problemReporter);
        AvelFinalOverlays finalOverlays = new AvelFinalOverlays(this.library, fullscreenPass, this.skyOverride, standardUniforms, appliesSkyColor);
        //#if MC >= 26.3
        //$$ this.postStack = new AvelPostStack(executor, this.library, fullscreenPass, modPasses, this.screenCopy, this.uniformBlocks, manager.postEffects(), problemReporter, this.profiler);
        //#else
        this.postStack = new AvelPostStack(executor, this.library, fullscreenPass, modPasses, this.screenCopy, this.uniformBlocks, this.mainTarget, manager.postEffects(), new AvelPostChains(problemReporter), this.profiler);
        //#endif
        AvelPassChains passChains = new AvelPassChains(this.library, manager.programs(), manager.events(), this.targets, this.drawUniforms, computeDispatch, fullscreenPass, modPasses, finalOverlays, this.postStack, passDirectives, this.profiler);
        this.sceneDepthMerge = new AvelSceneDepthMerge(executor, this.library, fullscreenPass, standardUniforms, this.uniformBlocks, this.drawUniforms, this.targets, manager.geometrySources()::sceneReach);
        this.centerDepth = AvelCenterDepth.createIfRead(executor, pack, this.targets, standardUniforms, problemReporter);
        AvelShadowPass shadowPass = createShadowPass(pack, manager, standardUniforms, passChains, shadowLimits);
        this.frameScheduler = createFrameScheduler(manager, executor, standardUniforms, passChains, shadowPass, renderScale, shadowCadence, problemReporter);
        //#if MC < 26.3
        manager.regions().attach(this.regionPipeline);
        //#endif
    }

    private AvelGbufferBinding createGbufferBinding(AvelPassStates passStates, AvelProgramResources resources) {
        //#if MC >= 26.3
        //$$ return new AvelGbufferBinding(this.targets, this.frameState, passStates, this.drawUniforms, resources);
        //#else
        return new AvelGbufferBinding(this.targets, this.frameState, passStates, this.drawUniforms, this.mainTarget, resources);
        //#endif
    }

    private AvelModPasses createModPasses(AvelRuntimeManager manager, ChaosGpuExecutor executor, AvelFullscreenPass fullscreenPass, AvelComputeDispatch computeDispatch, Consumer<String> problemReporter) {
        //#if MC >= 26.3
        //$$ return new AvelModPasses(executor, this.targets, this.library, manager.programs(), manager.events(), fullscreenPass, computeDispatch, this.drawUniforms, this.screenCopy, problemReporter, this.profiler);
        //#else
        return new AvelModPasses(executor, this.targets, this.library, manager.programs(), manager.events(), fullscreenPass, computeDispatch, this.drawUniforms, this.mainTarget, this.screenCopy, new AvelModPassContext(this.targets, this.skyOverride), problemReporter, this.profiler);
        //#endif
    }

    private AvelShadowPass createShadowPass(AvelPack pack, AvelRuntimeManager manager, AvelStandardUniforms standardUniforms, AvelPassChains passChains, AvelShadowLimits shadowLimits) {
        //#if MC >= 26.3
        //$$ return new AvelShadowPass(pack, standardUniforms, manager.events(), this.targets, this.frameState, this.drawUniforms, this.uniformBlocks.frame(), passChains, shadowLimits.maxCasterDistanceBlocks(), this.profiler);
        //#else
        return new AvelShadowPass(pack, standardUniforms, manager.events(), this.targets, this.frameState, this.drawUniforms, this.uniformBlocks.frame(), this.vanillaShaderBinding, passChains, shadowLimits.maxCasterDistanceBlocks(), this.profiler);
        //#endif
    }

    private AvelFrameScheduler createFrameScheduler(AvelRuntimeManager manager, ChaosGpuExecutor executor, AvelStandardUniforms standardUniforms, AvelPassChains passChains, AvelShadowPass shadowPass, float renderScale, int shadowCadence, Consumer<String> problemReporter) {
        int effectiveShadowCadence = this.voxelizesLightBlocks ? MINIMUM_SHADOW_CADENCE : Math.max(MINIMUM_SHADOW_CADENCE, shadowCadence);
        //#if MC >= 26.3
        //$$ return new AvelFrameScheduler(positiveRenderScale(renderScale), effectiveShadowCadence, this.properties, executor, manager.events(), manager.materials(), this.library, this.frameState, this.uniformBlocks, this.drawUniforms, standardUniforms, this.targets, this.storageBuffers, this.imageClears, this.skyOverride, passChains, this.sceneDepthMerge, this.centerDepth, shadowPass, this.upscaler, problemReporter, this.profiler);
        //#else
        return new AvelFrameScheduler(positiveRenderScale(renderScale), effectiveShadowCadence, this.properties, executor, manager.events(), manager.materials(), this.library, this.frameState, this.uniformBlocks, this.drawUniforms, standardUniforms, this.targets, this.storageBuffers, this.imageClears, this.skyOverride, this.mainTarget, this.vanillaShaderBinding, this.regionPipeline, passChains, this.sceneDepthMerge, this.centerDepth, shadowPass, this.upscaler, problemReporter, this.profiler);
        //#endif
    }

    public boolean runsOn(ChaosGpuExecutor current) {
        return this.executor == current;
    }

    public void close() {
        //#if MC < 26.3
        AvelRuntimeManager.get().regions().detach(this.regionPipeline);
        //#endif
        //#if MC < 26.3
        this.regionPipeline.close();
        //#endif
        //#if MC < 26.3
        this.vanillaShaderBinding.release();
        //#endif
        this.frameState.setFrameActive(false);
        this.frameScheduler.cancelShaderWarmup();
        this.library.close();
        this.imageClears.close();
        this.skyOverride.close();
        this.postStack.close();
        this.screenCopy.close();
        this.upscaler.close();
        this.sceneDepthMerge.close();
        if (this.centerDepth != null) this.centerDepth.close();
        if (this.storageBuffers != null) this.storageBuffers.close();
        this.pbrTextures.close();
        this.targets.close();
        this.uniformBlocks.close();
    }

    public boolean prepareProgramsForCurrentLevel() {
        return this.frameScheduler.prepareProgramsForCurrentLevel();
    }

    public void prepareProgramsForLevelBeingLoaded() {
        this.frameScheduler.prepareProgramsForLevelBeingLoaded();
    }

    public AvelLoadingStatus loadingStatus() {
        return this.frameScheduler.loadingStatus();
    }

    public Map<String, AvelStage> passes() {
        return this.library.passesInExecutionOrder();
    }

    public List<AvelTargetInfo> targetInfo() {
        List<AvelTargetInfo> info = new ArrayList<>();
        int width = this.targets.width();
        int height = this.targets.height();
        for (int i = 0; i < AvelTargets.MAX_COLOR_BUFFERS; i++) {
            AvelColorBuffer buffer = this.targets.allocatedColorBuffer(i);
            if (buffer != null) {
                info.add(new AvelTargetInfo(COLOR_TEXTURE_PREFIX + i, buffer.format().name(), width, height));
            }
        }
        for (int i = 0; i < DEPTH_TEXTURE_COUNT; i++) {
            info.add(new AvelTargetInfo(DEPTH_TEXTURE_PREFIX + i, DEPTH_FORMAT, width, height));
        }
        if (this.library.hasShadowPass()) {
            int resolution = this.targets.shadowMapResolution();
            for (int i = 0; i < SHADOW_DEPTH_TEXTURE_COUNT; i++) {
                info.add(new AvelTargetInfo(SHADOW_DEPTH_TEXTURE_PREFIX + i, DEPTH_FORMAT, resolution, resolution));
            }
        }
        return info;
    }

    public ChaosGpuTexture targetTexture(String name) {
        if (name.startsWith(COLOR_TEXTURE_PREFIX)) {
            AvelColorBuffer buffer = this.targets.allocatedColorBuffer(Integer.parseInt(name.substring(COLOR_TEXTURE_PREFIX.length())));
            return buffer == null ? null : buffer.readTexture();
        }
        if (name.startsWith(DEPTH_TEXTURE_PREFIX)) {
            return this.targets.depthTexture(Integer.parseInt(name.substring(DEPTH_TEXTURE_PREFIX.length())));
        }
        if (name.startsWith(SHADOW_DEPTH_TEXTURE_PREFIX)) {
            return this.targets.shadowDepthTexture(Integer.parseInt(name.substring(SHADOW_DEPTH_TEXTURE_PREFIX.length())));
        }
        return this.targets.modTarget(name);
    }

    public String activeProgram(AvelProgramFamily family) {
        AvelWorldPhase phase = this.frameState.geometryPhase();
        if (!this.frameState.isFrameActive() || phase == null) return null;
        AvelProgramKind kind = activeProgramKind(family, phase);
        AvelProgram program = kind == null ? null : this.library.resolve(kind);
        return program == null ? null : program.stem();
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

    @Override
    public boolean isActive() {
        return this.frameState.isFrameActive();
    }

    @Override
    public void enterPhase(AvelWorldPhase phase, AvelFrameInput frameInput) {
        this.frameScheduler.enterPhase(phase, frameInput);
    }

    @Override
    public void beginTerrainSetup() {
        this.profiler.continuePhaseAs(AvelCpuWork.TERRAIN_SETUP);
    }

    @Override
    public boolean isRenderingShadow() {
        return this.frameState.isShadowPass();
    }

    @Override
    public boolean shouldDrawVanillaEntityShadows() {
        return !(this.frameState.isFrameActive() && this.library.hasShadowPass());
    }

    @Override
    public boolean shouldDrawClouds() {
        String cloudSetting = Objects.requireNonNullElse(elementFlag("clouds"), "").trim();
        return !CLOUDS_OFF.equalsIgnoreCase(cloudSetting);
    }

    @Override
    public float sunPathRotation() {
        return this.sunPathRotation;
    }

    @Override
    public boolean hasSeparateAo() {
        return this.hasSeparateAo;
    }

    @Override
    public boolean hasDirectionalShading() {
        return this.hasDirectionalShading;
    }

    @Override
    public boolean voxelizesLightBlocks() {
        return this.voxelizesLightBlocks;
    }

    @Override
    public boolean hasFrustumCulling() {
        return this.hasFrustumCulling;
    }

    @Override
    public boolean separatesEntityDraws() {
        return this.separatesEntityDraws;
    }

    @Override
    public boolean writesWeatherDepth() {
        return this.writesWeatherDepth;
    }

    @Override
    public boolean shouldDrawSkyObject(SkyObject object) {
        return switch (object) {
            case SUN -> elementFlag("sun", true);
            case MOON -> elementFlag("moon", true);
            case STARS -> elementFlag("stars", true);
            case HORIZON -> elementFlag("sky", true);
            default -> true;
        };
    }

    private String elementFlag(String key) {
        return this.variantSelector.elementFlag(this.properties.flags(), key);
    }

    private boolean elementFlag(String key, boolean fallback) {
        String value = elementFlag(key);
        return value == null ? fallback : Boolean.parseBoolean(value.trim());
    }

    @Override
    public boolean shouldDrawOverlay(Overlay overlay) {
        return switch (overlay) {
            case VIGNETTE -> this.properties.flag("vignette", true);
            case UNDERWATER -> this.properties.flag("underwaterOverlay", true);
            case PORTAL -> true;
        };
    }

    @Override
    public boolean shouldDrawWeather() {
        return this.properties.flag("weather", true);
    }

    @Override
    public boolean shouldSpawnWeatherParticles() {
        return this.properties.flag("weatherParticles", true);
    }

    @Override
    public boolean allowsDynamicHandLight() {
        return this.properties.flag("dynamicHandLight", true);
    }

    @Override
    public AvelParticleOrdering particleOrdering() {
        return this.frameState.isFrameActive() ? this.library.particleOrdering() : null;
    }

    @Override
    public float[] skyObjectTint(SkyObject object) {
        //#if MC >= 26.3
        //$$ return object == SkyObject.HORIZON ? this.executor.hostGlobals().fogColor() : null;
        //#else
        return object == SkyObject.HORIZON ? RenderSystem.getShaderFogColor() : null;
        //#endif
    }

    @Override
    public void setCurrentSkyObject(SkyObject object) {
        if (!this.frameState.isFrameActive()) return;
        routeSkyObjectDraws(object);
        this.drawUniforms.enterRenderStage(AvelRenderStage.forSkyObject(object), skyObjectUniformOf(object));
    }

    @Override
    public AvelTerrainProgram terrainProgram(TerrainLayer layer) {
        if (!this.frameState.isFrameActive() || !this.frameState.isDrawingGeometry()) return null;
        int bindingScope = this.profiler.beginCpu(AvelCpuWork.TERRAIN_PROGRAM_BINDING);
        AvelProgram program = this.library.terrainProgram(layer, this.frameState.isShadowPass());
        AvelTerrainProgram terrainDraw = null;
        if (program != null) {
            AvelAlphaTest alphaTest = AvelProgramLibrary.terrainAlphaTest(program, layer);
            writeTerrainDrawUniforms(layer, alphaTest);
            terrainDraw = program.terrainDraw(alphaTest);
        }
        this.profiler.end(bindingScope);
        return terrainDraw;
    }

    public AvelTerrainProgram addonProgram(String name, TerrainLayer layer, boolean isShadow) {
        if (!this.frameState.isFrameActive() || !this.frameState.isDrawingGeometry() || this.frameState.isShadowPass() != isShadow) {
            return null;
        }
        AvelProgram program = this.library.addonProgram(name);
        if (program == null) return null;
        AvelAlphaTest alphaTest = AvelProgramLibrary.terrainAlphaTest(program, layer);
        writeTerrainDrawUniforms(layer, alphaTest);
        return program.terrainDraw(alphaTest);
    }

    public boolean isDrawingGbuffers(AvelWorldPhase phase) {
        return this.frameState.isDrawingGbuffers() && this.frameState.geometryPhase() == phase;
    }

    public boolean hasAddonProgram(String name) {
        return this.library.addonProgram(name) != null;
    }

    public boolean packFlag(String key, boolean fallback) {
        return this.properties.flag(key, fallback);
    }

    public void drawIntoGeometryDepth(String source) {
        this.gbufferBinding.overrideDepth(source == null ? null : this.targets.drawGeometryDepth(source));
    }

    public void markGeometryInScene(String source, AvelSceneDepthMode mode, String opaqueProgram, String translucentProgram) {
        boolean isMerged = switch (mode) {
            case AUTO -> !this.library.composesAddonGeometry(opaqueProgram, translucentProgram);
            case MERGED -> true;
            case SEPARATE -> false;
        };
        if (isMerged) this.targets.markGeometryInScene(source);
    }

    public void setBindingForeignGeometry(boolean isBindingForeignGeometry, boolean isForeignSurfaceDetail) {
        this.frameState.setBindingForeignGeometry(isBindingForeignGeometry, isForeignSurfaceDetail);
    }

    public void clearGeometryDepth(String source) {
        this.targets.clearGeometryDepth(source);
    }

    public AvelGeometryDepthState geometryDepthState(String source) {
        return this.targets.geometryDepthState(source);
    }

    public void copyGeometryOpaqueDepth(String source) {
        this.targets.copyGeometryOpaqueDepth(source);
    }

    public void setGeometryProjection(String source, Matrix4fc projection) {
        this.targets.setGeometryProjection(source, projection);
    }

    public ChaosGpuTexture geometryDepth(String source, boolean opaqueOnly) {
        return this.targets.geometryDepth(source, opaqueOnly);
    }

    public float nearestUnmeshedColumn() {
        return this.targets.vanillaColumns().nearestMissingDistance();
    }

    private boolean drawsMainView() {
        return this.frameState.isDrawingGbuffers() && !this.frameState.isShadowPass();
    }

    private static AvelTargets createTargets(ChaosGpuExecutor executor, AvelPack pack, AvelPackTextures packTextures, int maxShadowMapResolution, AvelUniformBlocks uniformBlocks) {
        try {
            return new AvelTargets(executor, pack, packTextures, maxShadowMapResolution);
        } catch (RuntimeException exception) {
            uniformBlocks.close();
            throw exception;
        }
    }

    private static AvelShaderDump shaderDump(AvelRuntimeManager manager, AvelPack pack) {
        if (!manager.setting(AvelConfig.DUMP_SHADERS)) return null;
        return AvelShaderDump.open(manager.shaderpacksDirectory().resolve("avsl_dump"), pack.name());
    }

    private static List<AvelImage> imagesClearedEachFrame(AvelPackProperties properties, AvelTargets targets) {
        List<AvelImage> images = new ArrayList<>();
        for (String flag : properties.flags().keySet()) {
            if (!flag.startsWith(IMAGE_FLAG_PREFIX)) continue;
            AvelImage image = targets.image(flag.substring(IMAGE_FLAG_PREFIX.length()));
            if (image != null && image.shouldClear()) images.add(image);
        }
        return images;
    }

    private void reportLoadProblems(AvelPack pack, AvelCustomUniforms customUniforms, Consumer<String> problemReporter) {
        this.targets.problems().forEach(problemReporter);
        customUniforms.problems().forEach(problemReporter);
        pack.diagnostics().forEach(problemReporter);
    }

    private static AvelStorageBuffers createStorageBuffers(ChaosGpuExecutor executor, AvelPassDirectives passDirectives, Consumer<String> problemReporter) {
        if (passDirectives.bufferObjects().isEmpty()) return null;
        if (!AvelGpuCapabilities.hasStorageBuffers(executor)) {
            problemReporter.accept("bufferObject.* storage buffers are unavailable: the GPU has no shader storage buffers");
            return null;
        }
        return new AvelStorageBuffers(executor, passDirectives.bufferObjects().values());
    }

    private static float positiveRenderScale(float renderScale) {
        return renderScale > 0.0f ? renderScale : DEFAULT_RENDER_SCALE;
    }

    private AvelProgramKind activeProgramKind(AvelProgramFamily family, AvelWorldPhase phase) {
        AvelProgramKind kind = AvelVanillaShaderMap.kind(family, phase);
        if (kind != null && this.frameState.isShadowPass()) return AvelVanillaShaderMap.shadowKind(kind);
        return kind;
    }

    private boolean isAdditiveVanillaSprite(AvelSkyElement element) {
        return element != AvelSkyElement.SKY && !this.elementControl.isDrawnByUnshadedModRenderer(element);
    }

    private static AvelSkyElement skyElementOf(SkyObject object) {
        if (object == null) return null;
        return switch (object) {
            case SUN -> AvelSkyElement.SUN;
            case MOON -> AvelSkyElement.MOON;
            case STARS -> AvelSkyElement.STARS;
            case HORIZON -> null;
            default -> AvelSkyElement.SKY;
        };
    }

    private static int skyObjectUniformOf(SkyObject object) {
        if (object == null) return AvelFrameLayout.SKY_OBJECT_NONE;
        return switch (object) {
            case SUN -> AvelFrameLayout.SKY_OBJECT_SUN;
            case MOON -> AvelFrameLayout.SKY_OBJECT_MOON;
            case STARS -> AvelFrameLayout.SKY_OBJECT_STARS;
            default -> AvelFrameLayout.SKY_OBJECT_NONE;
        };
    }

    private void writeTerrainDrawUniforms(TerrainLayer layer, AvelAlphaTest alphaTest) {
        this.drawUniforms.writeDrawRenderStage(AvelRenderStage.forTerrainLayer(layer), AvelFrameLayout.SKY_OBJECT_NONE);
        this.drawUniforms.resetChunkOffset();
        this.drawUniforms.writeAlphaTest(alphaTest);
    }

    //#if MC >= 26.3
    //$$ private final AvelHostDrawBinding hostDrawBinding;
//$$
    //$$ @Override
    //$$ public void forceDrawFamily(AvelProgramFamily family) {
        //$$ this.hostDrawBinding.forceFamily(family);
    //$$ }
//$$
    //$$ @Override
    //$$ public ChaosGpuTexture translucentDepthTexture() {
        //$$ return this.frameScheduler.translucentDepthTexture();
    //$$ }
//$$
    //$$ @Override
    //$$ public void copyTranslucentDepth() {
        //$$ this.frameScheduler.copyTranslucentDepth();
    //$$ }
//$$
    //$$ @Override
    //$$ public boolean takeOverDraw(AvelHostDraw draw) {
        //$$ if (!this.hostDrawBinding.canTakeOverDraws()) return false;
        //$$ int bindingScope = this.profiler.beginCpu(AvelCpuWork.VANILLA_SHADER_BINDING);
        //$$ boolean isDrawn = this.hostDrawBinding.apply(draw);
        //$$ this.profiler.end(bindingScope);
        //$$ return isDrawn;
    //$$ }
//$$
    //$$ @Override
    //$$ public boolean takesOverTerrainDraws() {
        //$$ return true;
    //$$ }
//$$
    //$$ private void routeSkyObjectDraws(SkyObject object) {
        //$$ AvelSkyElement element = skyElementOf(object);
        //$$ boolean isUnshaded = element != null && this.elementControl.isUnshaded(element);
        //$$ this.skyOverride.route(isUnshaded, isUnshaded && isAdditiveVanillaSprite(element));
    //$$ }
    //#else
    private final AvelVanillaShaderBinding vanillaShaderBinding;
    private final AvelRegionPipeline regionPipeline;

    @Override
    public void forceDrawFamily(AvelProgramFamily family) {
        this.vanillaShaderBinding.release();
        this.vanillaShaderBinding.forceFamily(family);
    }

    @Override
    public int copyTranslucentDepth() {
        return this.frameScheduler.copyTranslucentDepth();
    }

    @Override
    public boolean applyVanillaShader(ShaderInstance shader) {
        if (!this.vanillaShaderBinding.canTakeOverDraws()) return false;
        int bindingScope = this.profiler.beginCpu(AvelCpuWork.VANILLA_SHADER_BINDING);
        boolean isApplied = this.vanillaShaderBinding.apply(shader);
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
        this.vanillaShaderBinding.release();
    }

    @Override
    public ChaosGpuPipeline bindRetainedGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        if (!this.vanillaShaderBinding.canTakeOverDraws()) return null;
        return this.vanillaShaderBinding.bindRetained(pass, shader, injections);
    }

    @Override
    public ChaosGpuPipeline bindEffectGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        if (!this.vanillaShaderBinding.canTakeOverDraws()) return null;
        return this.vanillaShaderBinding.bindEffect(pass, shader, injections);
    }

    @Override
    public ChaosGpuPipeline bindForeignGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVertexLayout layout) {
        if (!this.vanillaShaderBinding.canTakeOverDraws()) return null;
        return this.vanillaShaderBinding.bindForeign(pass, shader, layout);
    }

    @Override
    public void releaseChaosGeometry() {
        this.vanillaShaderBinding.releaseRetained();
    }

    @Override
    public boolean vanillaShaderMatches(VertexFormat format) {
        return this.vanillaShaderBinding.matches(format);
    }

    private void routeSkyObjectDraws(SkyObject object) {
        AvelSkyElement element = skyElementOf(object);
        boolean isUnshaded = element != null && this.elementControl.isUnshaded(element);
        if (!isUnshaded) this.skyOverride.unbindIfBound();
        else if (isAdditiveVanillaSprite(element)) this.skyOverride.bindForAdditiveSprites();
        else this.skyOverride.bind();
    }
    //#endif

    //#if MC < 26.3
    @Override
    public boolean beginWeatherMaskOverSkyOverride() {
        if (!this.frameState.isFrameActive() || this.frameState.isShadowPass() || !this.skyOverride.isUsedThisFrame()) {
            return false;
        }
        this.vanillaShaderBinding.release();
        this.skyOverride.bind();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        return true;
    }

    @Override
    public void endWeatherMaskOverSkyOverride() {
        RenderSystem.defaultBlendFunc();
        this.skyOverride.unbindIfBound();
    }

    private final AvelMainTargetRedirect mainTarget;

    @Override
    public boolean interceptVanillaUniform(Uniform uniform) {
        return this.vanillaShaderBinding.interceptUniform(uniform);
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
        return this.mainTarget.redirectToGbuffers();
    }

    @Override
    public int sceneDepthTexture() {
        return drawsMainView() || AvelRuntimeManager.get().regions().isDrawingOverlays() ? ChaosGlInterop.id(this.targets.depthTexture(AvelTargets.MAIN_DEPTH)) : AvelShaderHooks.NO_SCENE_DEPTH;
    }

    @Override
    public void fitScreenSizeToTargets(ShaderInstance shader) {
        if (shader.SCREEN_SIZE != null && drawsMainView()) {
            ChaosGpuTexture depth = this.targets.depthTexture(AvelTargets.MAIN_DEPTH);
            shader.SCREEN_SIZE.set((float) depth.width(), (float) depth.height());
        }
    }
    //#else
    //$$ @Override
    //$$ public GpuTextureView routeVanillaSkyPass(int width, int height) {
        //$$ boolean hasUnshadedElement = this.frameState.isFrameActive() && !this.frameState.isShadowPass() && this.elementControl.unshadedMask() != 0;
        //$$ return hasUnshadedElement ? this.skyOverride.routeVanillaPass(width, height) : null;
    //$$ }
//$$
    //$$ @Override
    //$$ public void endVanillaSkyPass() {
        //$$ this.skyOverride.endVanillaPass();
    //$$ }
//$$
    //$$ @Override
    //$$ public boolean masksSkyAlpha() {
        //$$ return this.skyOverride.isMaskingAlpha();
    //$$ }
//$$
    //$$ @Override
    //$$ public GpuTextureView weatherMaskTarget() {
        //$$ return this.frameState.isFrameActive() && !this.frameState.isShadowPass() ? this.skyOverride.weatherMaskTarget() : null;
    //$$ }
    //#endif

}
