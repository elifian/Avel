package dev.elifian.chaoslumen.common.runtime.pass;

import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.pass.LumenTargetInfo;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.compat.LumenElementVariantPacks;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenAlphaTest;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenParticleOrdering;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.profiler.LumenCpuWork;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.LumenGpuCapabilities;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenFamilyInjections;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenElementControlImpl;
import dev.elifian.chaoslumen.common.runtime.draw.LumenDrawUniforms;
import dev.elifian.chaoslumen.common.runtime.draw.LumenGbufferBinding;
import dev.elifian.chaoslumen.common.runtime.draw.LumenVanillaShaderBinding;
import dev.elifian.chaoslumen.common.runtime.effect.LumenCenterDepth;
import dev.elifian.chaoslumen.common.runtime.effect.LumenFsrUpscaler;
import dev.elifian.chaoslumen.common.runtime.effect.LumenSceneDepthMerge;
import dev.elifian.chaoslumen.common.runtime.effect.LumenScreenCopy;
import dev.elifian.chaoslumen.common.runtime.effect.LumenShadowLimits;
import dev.elifian.chaoslumen.common.runtime.effect.LumenShadowPass;
import dev.elifian.chaoslumen.common.runtime.effect.LumenSkyOverride;
import dev.elifian.chaoslumen.common.runtime.frame.LumenFrameScheduler;
import dev.elifian.chaoslumen.common.runtime.frame.LumenFrameState;
import dev.elifian.chaoslumen.common.runtime.frame.LumenMainTargetRedirect;
import dev.elifian.chaoslumen.common.runtime.material.LumenObjectDrawEffects;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenVanillaShaderMap;
import dev.elifian.chaoslumen.common.runtime.pack.LumenLoadingStatus;
import dev.elifian.chaoslumen.common.runtime.pack.LumenShaderDump;
import dev.elifian.chaoslumen.common.runtime.post.LumenFinalOverlays;
import dev.elifian.chaoslumen.common.runtime.post.LumenModPassContext;
import dev.elifian.chaoslumen.common.runtime.post.LumenModPasses;
import dev.elifian.chaoslumen.common.runtime.post.LumenPostChains;
import dev.elifian.chaoslumen.common.runtime.post.LumenPostStack;
import dev.elifian.chaoslumen.common.runtime.program.LumenElementVariantSelector;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramCompiler;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramResources;
import dev.elifian.chaoslumen.common.runtime.program.LumenUniformBlocks;
import dev.elifian.chaoslumen.common.runtime.texture.LumenImage;
import dev.elifian.chaoslumen.common.runtime.texture.LumenPackTextures;
import dev.elifian.chaoslumen.common.runtime.texture.LumenPbrTextures;
import dev.elifian.chaoslumen.common.runtime.texture.LumenStorageBuffers;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenColorBuffer;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenCustomUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenStandardUniforms;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.hook.LumenShaderHooks;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainProgram;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4fc;

public final class LumenPipelineRuntime implements LumenRuntime {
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

    private final LumenFsrUpscaler upscaler;
    private final LumenPackProperties properties;
    private final LumenElementVariantSelector variantSelector;
    private final boolean hasSeparateAo;
    private final boolean hasDirectionalShading;
    private final boolean voxelizesLightBlocks;
    private final boolean hasFrustumCulling;
    private final boolean separatesEntityDraws;
    private final boolean writesWeatherDepth;
    private final float sunPathRotation;
    private final LumenElementControlImpl elementControl;
    private final LumenUniformBlocks uniformBlocks;
    private final LumenTargets targets;
    private final LumenPbrTextures pbrTextures;
    private final LumenStorageBuffers storageBuffers;
    private final LumenFrameState frameState = new LumenFrameState();
    private final LumenDrawUniforms drawUniforms;
    private final LumenMainTargetRedirect mainTarget;
    private final LumenSkyOverride skyOverride;
    private final LumenScreenCopy screenCopy;
    private final LumenProgramLibrary library;
    private final LumenImageClears imageClears;
    private final LumenVanillaShaderBinding vanillaShaderBinding;
    private final LumenFrameScheduler frameScheduler;
    private final LumenProfiler profiler;
    private final LumenPostStack postStack;
    private final LumenGbufferBinding gbufferBinding;
    private final LumenSceneDepthMerge sceneDepthMerge;
    private final LumenCenterDepth centerDepth;
    private final ChaosGpuExecutor executor;

    public LumenPipelineRuntime(LumenRuntimeManager manager, LumenPack pack, LumenElementVariantPacks elementVariants,
            LumenGbufferLayout gbufferLayout, boolean appliesSkyColor, LumenPackTextures packTextures,
            float renderScale, int shadowCadence, LumenShadowLimits shadowLimits, boolean temporalUpscale) {
        Consumer<String> problemReporter = message -> manager.runtimeProblem(this, message);
        ChaosGpuExecutor executor = ChaosGpu.executor();
        this.executor = executor;
        this.profiler = manager.profiler();
        LumenPassDirectives passDirectives = pack.passes();
        this.properties = pack.properties();
        this.hasSeparateAo = this.properties.flag("separateAo", false);
        this.hasDirectionalShading = this.properties.flag("oldLighting", false);
        this.voxelizesLightBlocks = this.properties.flag("voxelizeLightBlocks", false);
        this.hasFrustumCulling = this.properties.flag("frustum.culling", true);
        this.separatesEntityDraws = this.properties.flag("separateEntityDraws", false);
        this.writesWeatherDepth = this.properties.flag("rain.depth", false);
        this.sunPathRotation = pack.constants().number("sunPathRotation", 0.0f);
        this.elementControl = manager.elements();
        LumenStandardUniforms standardUniforms = new LumenStandardUniforms(pack, manager.scene(), this.elementControl,
                manager.geometrySources()::shadowReach, !this.voxelizesLightBlocks);
        LumenCustomUniforms customUniforms = new LumenCustomUniforms(this.properties, manager.uniformProviders());
        LumenFamilyInjections familyInjections = new LumenFamilyInjections(manager.injectionProviders());
        this.uniformBlocks = new LumenUniformBlocks(executor, customUniforms);
        this.targets = createTargets(executor, pack, packTextures, shadowLimits.maxMapResolution(),
                this.uniformBlocks);
        this.pbrTextures = new LumenPbrTextures(executor, this.targets.defaultNormalsTexture(),
                this.targets.blackTexture());
        List<LumenImage> imagesClearedEachFrame = imagesClearedEachFrame(this.properties, this.targets);
        reportLoadProblems(pack, customUniforms, problemReporter);
        this.storageBuffers = createStorageBuffers(executor, passDirectives, problemReporter);

        this.drawUniforms = new LumenDrawUniforms(this.uniformBlocks, this.pbrTextures);
        this.mainTarget = new LumenMainTargetRedirect(this.targets, this.frameState);
        this.skyOverride = new LumenSkyOverride(executor, this.targets, this.mainTarget);
        this.screenCopy = new LumenScreenCopy(executor, this.targets);
        LumenPassStates passStates = new LumenPassStates(passDirectives,
                executor.supports(ChaosGpuFeature.PER_ATTACHMENT_BLEND));
        LumenProgramResources resources = new LumenProgramResources(executor, this.targets, this.pbrTextures,
                customUniforms, this.storageBuffers, this.uniformBlocks, this.frameState, this.skyOverride,
                this.screenCopy);
        this.gbufferBinding = new LumenGbufferBinding(this.targets, this.frameState, passStates,
                this.drawUniforms, this.mainTarget, resources);
        LumenProgramCompiler compiler = new LumenProgramCompiler(executor, customUniforms,
                this.targets.packConstantOverrides(), gbufferLayout, problemReporter, this.targets::markDepthSampled,
                temporalUpscale, shaderDump(manager, pack));
        this.variantSelector = new LumenElementVariantSelector(elementVariants, this.elementControl::currentMode);
        this.library = new LumenProgramLibrary(pack, compiler, gbufferBinding, familyInjections, problemReporter,
                this.variantSelector);
        this.imageClears = new LumenImageClears(executor, imagesClearedEachFrame, problemReporter);
        this.vanillaShaderBinding = new LumenVanillaShaderBinding(executor, this.library, this.frameState,
                this.drawUniforms, gbufferBinding, this.skyOverride, familyInjections, manager::programProviders,
                () -> LumenMaterialIds.bind(this), problemReporter,
                this.properties.flag("beacon.beam.depth", false));

        LumenComputeDispatch computeDispatch = new LumenComputeDispatch(executor, this.targets, resources,
                passDirectives, this.storageBuffers);
        this.upscaler = new LumenFsrUpscaler(executor, problemReporter, temporalUpscale);
        LumenFullscreenPass fullscreenPass = new LumenFullscreenPass(executor, this.targets, passDirectives,
                passStates, resources, this.upscaler);
        LumenModPasses modPasses = new LumenModPasses(executor, this.targets, this.library, manager.programs(),
                manager.events(), fullscreenPass, computeDispatch, this.drawUniforms, this.mainTarget, this.screenCopy,
                new LumenModPassContext(this.targets, this.skyOverride), problemReporter, this.profiler);
        LumenFinalOverlays finalOverlays = new LumenFinalOverlays(this.library, fullscreenPass, this.skyOverride,
                standardUniforms, appliesSkyColor);
        this.postStack = new LumenPostStack(executor, this.library, fullscreenPass, modPasses, this.screenCopy,
                this.uniformBlocks, this.mainTarget, manager.postEffects(), new LumenPostChains(problemReporter),
                this.profiler);
        LumenPassChains passChains = new LumenPassChains(this.library, manager.programs(), manager.events(),
                this.targets, this.drawUniforms, computeDispatch, fullscreenPass, modPasses, finalOverlays,
                this.postStack, passDirectives, this.profiler);
        this.sceneDepthMerge = new LumenSceneDepthMerge(executor, this.library, fullscreenPass, standardUniforms,
                this.uniformBlocks, this.drawUniforms, this.targets, manager.geometrySources()::sceneReach);
        this.centerDepth = LumenCenterDepth.createIfRead(executor, pack, this.targets, standardUniforms,
                problemReporter);
        LumenShadowPass shadowPass = new LumenShadowPass(pack, standardUniforms, manager.events(), this.targets,
                this.frameState, this.drawUniforms, this.vanillaShaderBinding, passChains,
                shadowLimits.maxCasterDistanceBlocks(), this.profiler);
        this.frameScheduler = new LumenFrameScheduler(positiveRenderScale(renderScale),
                this.voxelizesLightBlocks ? MINIMUM_SHADOW_CADENCE : Math.max(MINIMUM_SHADOW_CADENCE, shadowCadence),
                this.properties, executor, manager.events(),
                manager.materials(), this.library, this.frameState, this.uniformBlocks, this.drawUniforms,
                standardUniforms, this.targets, this.storageBuffers, this.imageClears, this.skyOverride,
                this.mainTarget, this.vanillaShaderBinding, passChains,
                this.sceneDepthMerge, this.centerDepth,
                shadowPass, this.upscaler, problemReporter,
                this.profiler);
    }

    public boolean runsOn(ChaosGpuExecutor current) {
        return this.executor == current;
    }

    public void close() {
        this.vanillaShaderBinding.release();
        this.frameState.setFrameActive(false);
        this.frameScheduler.finishShaderWarmup();
        this.library.close();
        this.imageClears.close();
        this.skyOverride.close();
        this.postStack.close();
        this.screenCopy.close();
        this.upscaler.close();
        this.sceneDepthMerge.close();
        if (this.centerDepth != null) {
            this.centerDepth.close();
        }
        if (this.storageBuffers != null) {
            this.storageBuffers.close();
        }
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

    public LumenLoadingStatus loadingStatus() {
        return this.frameScheduler.loadingStatus();
    }

    public Map<String, LumenStage> passes() {
        return this.library.passesInExecutionOrder();
    }

    public List<LumenTargetInfo> targetInfo() {
        List<LumenTargetInfo> info = new ArrayList<>();
        int width = this.targets.width();
        int height = this.targets.height();
        for (int i = 0; i < LumenTargets.MAX_COLOR_BUFFERS; i++) {
            LumenColorBuffer buffer = this.targets.allocatedColorBuffer(i);
            if (buffer != null) {
                info.add(new LumenTargetInfo(COLOR_TEXTURE_PREFIX + i, buffer.format().name(), width, height));
            }
        }
        for (int i = 0; i < DEPTH_TEXTURE_COUNT; i++) {
            info.add(new LumenTargetInfo(DEPTH_TEXTURE_PREFIX + i, DEPTH_FORMAT, width, height));
        }
        if (this.library.hasShadowPass()) {
            int resolution = this.targets.shadowMapResolution();
            for (int i = 0; i < SHADOW_DEPTH_TEXTURE_COUNT; i++) {
                info.add(new LumenTargetInfo(SHADOW_DEPTH_TEXTURE_PREFIX + i, DEPTH_FORMAT, resolution, resolution));
            }
        }
        return info;
    }

    public String activeProgram(LumenProgramFamily family) {
        LumenWorldPhase phase = this.frameState.geometryPhase();
        if (!this.frameState.isFrameActive() || phase == null) {
            return null;
        }
        LumenProgramKind kind = activeProgramKind(family, phase);
        LumenProgram program = kind == null ? null : this.library.resolve(kind);
        return program == null ? null : program.stem();
    }

    public void writeMaterialIds(int entityId, int blockEntityId, int itemId) {
        this.drawUniforms.writeMaterialIds(entityId, blockEntityId, itemId);
    }

    public void writeDrawEmission(LumenEmission emission) {
        this.drawUniforms.writeDrawEmission(emission);
    }

    public void writeObjectEffects(LumenObjectDrawEffects effects) {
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
    public void enterPhase(LumenWorldPhase phase, LumenFrameInput frameInput) {
        this.frameScheduler.enterPhase(phase, frameInput);
    }

    @Override
    public void forceDrawFamily(LumenProgramFamily family) {
        this.vanillaShaderBinding.release();
        this.vanillaShaderBinding.forceFamily(family);
    }

    @Override
    public int copyTranslucentDepth() {
        return this.frameScheduler.copyTranslucentDepth();
    }

    @Override
    public void beginTerrainSetup() {
        this.profiler.continuePhaseAs(LumenCpuWork.TERRAIN_SETUP);
    }

    @Override
    public boolean applyVanillaShader(ShaderInstance shader) {
        if (!this.vanillaShaderBinding.canTakeOverDraws()) {
            return false;
        }
        int bindingScope = this.profiler.beginCpu(LumenCpuWork.VANILLA_SHADER_BINDING);
        boolean isApplied = this.vanillaShaderBinding.apply(shader);
        this.profiler.end(bindingScope);
        if (isApplied) {
            this.profiler.countDraw();
        }
        return isApplied;
    }

    @Override
    public void jitterKeptVanillaShader(ShaderInstance shader) {
        if (shader.PROJECTION_MATRIX != null && this.frameState.isDrawingGeometry()
                && !this.frameState.isShadowPass()) {
            this.drawUniforms.jitterProjection(shader.PROJECTION_MATRIX);
        }
    }

    @Override
    public void releaseVanillaShader() {
        this.vanillaShaderBinding.release();
    }

    @Override
    public ChaosGpuPipeline bindRetainedGeometry(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<LumenShaderInjection> injections) {
        return countDraw(this.vanillaShaderBinding.canTakeOverDraws()
                ? this.vanillaShaderBinding.bindRetained(pass, shader, injections) : null);
    }

    @Override
    public ChaosGpuPipeline bindEffectGeometry(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<LumenShaderInjection> injections) {
        return countDraw(this.vanillaShaderBinding.canTakeOverDraws()
                ? this.vanillaShaderBinding.bindEffect(pass, shader, injections) : null);
    }

    private ChaosGpuPipeline countDraw(ChaosGpuPipeline pipeline) {
        if (pipeline != null) {
            this.profiler.countDraw();
        }
        return pipeline;
    }

    @Override
    public void releaseChaosGeometry() {
        this.vanillaShaderBinding.releaseRetained();
    }

    @Override
    public boolean vanillaShaderMatches(VertexFormat format) {
        return this.vanillaShaderBinding.matches(format);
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
    public LumenParticleOrdering particleOrdering() {
        return this.frameState.isFrameActive() ? this.library.particleOrdering() : null;
    }

    @Override
    public float[] skyObjectTint(SkyObject object) {
        return object == SkyObject.HORIZON ? RenderSystem.getShaderFogColor() : null;
    }

    @Override
    public void setCurrentSkyObject(SkyObject object) {
        if (!this.frameState.isFrameActive()) {
            return;
        }
        routeSkyObjectDraws(object);
        this.drawUniforms.enterRenderStage(LumenRenderStage.forSkyObject(object), skyObjectUniformOf(object));
    }

    @Override
    public boolean beginWeatherMaskOverSkyOverride() {
        if (!this.frameState.isFrameActive() || this.frameState.isShadowPass() || !this.skyOverride.isUsedThisFrame()) {
            return false;
        }
        this.vanillaShaderBinding.release();
        this.skyOverride.bind();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        return true;
    }

    @Override
    public void endWeatherMaskOverSkyOverride() {
        RenderSystem.defaultBlendFunc();
        this.skyOverride.unbindIfBound();
    }

    @Override
    public LumenTerrainProgram terrainProgram(TerrainLayer layer) {
        if (!this.frameState.isFrameActive() || !this.frameState.isDrawingGeometry()) {
            return null;
        }
        int bindingScope = this.profiler.beginCpu(LumenCpuWork.TERRAIN_PROGRAM_BINDING);
        LumenProgram program = this.library.terrainProgram(layer, this.frameState.isShadowPass());
        LumenTerrainProgram terrainDraw = null;
        if (program != null) {
            LumenAlphaTest alphaTest = LumenProgramLibrary.terrainAlphaTest(program, layer);
            writeTerrainDrawUniforms(layer, alphaTest);
            terrainDraw = program.terrainDraw(alphaTest);
        }
        this.profiler.end(bindingScope);
        return terrainDraw;
    }

    public LumenTerrainProgram addonProgram(String name, TerrainLayer layer, boolean isShadow) {
        if (!this.frameState.isFrameActive() || !this.frameState.isDrawingGeometry()
                || this.frameState.isShadowPass() != isShadow) {
            return null;
        }
        LumenProgram program = this.library.addonProgram(name);
        if (program == null) {
            return null;
        }
        LumenAlphaTest alphaTest = LumenProgramLibrary.terrainAlphaTest(program, layer);
        writeTerrainDrawUniforms(layer, alphaTest);
        return program.terrainDraw(alphaTest);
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

    public void markGeometryInScene(String source, String programName) {
        if (!this.library.isPackAddonProgram(programName)) {
            this.targets.markGeometryInScene(source);
        }
    }

    public void setBindingForeignGeometry(boolean isBindingForeignGeometry, boolean isForeignSurfaceDetail) {
        this.frameState.setBindingForeignGeometry(isBindingForeignGeometry, isForeignSurfaceDetail);
    }

    public void clearGeometryDepth(String source) {
        this.targets.clearGeometryDepth(source);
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

    @Override
    public boolean interceptVanillaUniform(Uniform uniform) {
        return this.vanillaShaderBinding.interceptUniform(uniform);
    }

    @Override
    public void uploadInterceptedUniforms(VertexBuffer drawnStaticBuffer) {
        LumenWorldPhase phase = this.frameState.geometryPhase();
        boolean isTerrain = phase == LumenWorldPhase.TERRAIN_OPAQUE || phase == LumenWorldPhase.TERRAIN_TRANSLUCENT;
        this.drawUniforms.writeBufferMotion(isTerrain ? drawnStaticBuffer : null);
        this.uniformBlocks.uploadFrameChanges();
    }

    @Override
    public boolean redirectMainTarget() {
        return this.mainTarget.redirectToGbuffers();
    }

    @Override
    public int sceneDepthTexture() {
        return drawsMainView() ? ChaosGlInterop.id(this.targets.depthTexture(LumenTargets.MAIN_DEPTH))
                : LumenShaderHooks.NO_SCENE_DEPTH;
    }

    @Override
    public void fitScreenSizeToTargets(ShaderInstance shader) {
        if (shader.SCREEN_SIZE != null && drawsMainView()) {
            ChaosGpuTexture depth = this.targets.depthTexture(LumenTargets.MAIN_DEPTH);
            shader.SCREEN_SIZE.set((float) depth.width(), (float) depth.height());
        }
    }

    private boolean drawsMainView() {
        return this.frameState.isDrawingGbuffers() && !this.frameState.isShadowPass();
    }

    private static LumenTargets createTargets(ChaosGpuExecutor executor, LumenPack pack,
            LumenPackTextures packTextures, int maxShadowMapResolution, LumenUniformBlocks uniformBlocks) {
        try {
            return new LumenTargets(executor, pack, packTextures, maxShadowMapResolution);
        } catch (RuntimeException exception) {
            uniformBlocks.close();
            throw exception;
        }
    }

    private static LumenShaderDump shaderDump(LumenRuntimeManager manager, LumenPack pack) {
        if (!manager.setting(LumenConfig.DUMP_SHADERS)) {
            return null;
        }
        return LumenShaderDump.open(Minecraft.getInstance().gameDirectory.toPath(), pack.name());
    }

    private static List<LumenImage> imagesClearedEachFrame(LumenPackProperties properties, LumenTargets targets) {
        List<LumenImage> images = new ArrayList<>();
        for (String flag : properties.flags().keySet()) {
            if (!flag.startsWith(IMAGE_FLAG_PREFIX)) {
                continue;
            }
            LumenImage image = targets.image(flag.substring(IMAGE_FLAG_PREFIX.length()));
            if (image != null && image.shouldClear()) {
                images.add(image);
            }
        }
        return images;
    }

    private void reportLoadProblems(LumenPack pack, LumenCustomUniforms customUniforms,
            Consumer<String> problemReporter) {
        this.targets.problems().forEach(problemReporter);
        customUniforms.problems().forEach(problemReporter);
        pack.diagnostics().forEach(problemReporter);
    }

    private static LumenStorageBuffers createStorageBuffers(ChaosGpuExecutor executor,
            LumenPassDirectives passDirectives, Consumer<String> problemReporter) {
        if (passDirectives.bufferObjects().isEmpty()) {
            return null;
        }
        if (!LumenGpuCapabilities.hasStorageBuffers(executor)) {
            problemReporter.accept(
                    "bufferObject.* storage buffers are unavailable: the GPU has no shader storage buffers");
            return null;
        }
        return new LumenStorageBuffers(executor, passDirectives.bufferObjects().values());
    }

    private static float positiveRenderScale(float renderScale) {
        return renderScale > 0.0f ? renderScale : DEFAULT_RENDER_SCALE;
    }

    private LumenProgramKind activeProgramKind(LumenProgramFamily family, LumenWorldPhase phase) {
        LumenProgramKind kind = LumenVanillaShaderMap.kind(family, phase);
        if (kind != null && this.frameState.isShadowPass()) {
            return LumenVanillaShaderMap.shadowKind(kind);
        }
        return kind;
    }

    private void routeSkyObjectDraws(SkyObject object) {
        LumenSkyElement element = skyElementOf(object);
        if (element == null || !this.elementControl.isUnshaded(element)) {
            this.skyOverride.unbindIfBound();
        } else if (isAdditiveVanillaSprite(element)) {
            this.skyOverride.bindForAdditiveSprites();
        } else {
            this.skyOverride.bind();
        }
    }

    private boolean isAdditiveVanillaSprite(LumenSkyElement element) {
        return element != LumenSkyElement.SKY && !this.elementControl.isDrawnByUnshadedModRenderer(element);
    }

    private static LumenSkyElement skyElementOf(SkyObject object) {
        if (object == null) {
            return null;
        }
        return switch (object) {
            case SUN -> LumenSkyElement.SUN;
            case MOON -> LumenSkyElement.MOON;
            case STARS -> LumenSkyElement.STARS;
            case HORIZON -> null;
            default -> LumenSkyElement.SKY;
        };
    }

    private static int skyObjectUniformOf(SkyObject object) {
        if (object == null) {
            return LumenFrameLayout.SKY_OBJECT_NONE;
        }
        return switch (object) {
            case SUN -> LumenFrameLayout.SKY_OBJECT_SUN;
            case MOON -> LumenFrameLayout.SKY_OBJECT_MOON;
            case STARS -> LumenFrameLayout.SKY_OBJECT_STARS;
            default -> LumenFrameLayout.SKY_OBJECT_NONE;
        };
    }

    private void writeTerrainDrawUniforms(TerrainLayer layer, LumenAlphaTest alphaTest) {
        this.drawUniforms.writeDrawRenderStage(LumenRenderStage.forTerrainLayer(layer),
                LumenFrameLayout.SKY_OBJECT_NONE);
        this.drawUniforms.resetChunkOffset();
        this.drawUniforms.writeAlphaTest(alphaTest);
    }
}
