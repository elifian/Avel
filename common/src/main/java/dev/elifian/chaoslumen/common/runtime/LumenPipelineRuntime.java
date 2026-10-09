package dev.elifian.chaoslumen.common.runtime;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.pass.LumenTargetInfo;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.compat.LumenElementVariantPacks;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenAlphaTest;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.pack.properties.LumenParticleOrdering;
import dev.elifian.chaoslumen.common.pack.properties.LumenPassDirectives;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import dev.elifian.chaoslumen.common.runtime.control.LumenElementControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenFamilyInjections;
import dev.elifian.chaoslumen.common.runtime.material.LumenMaterialIds;
import dev.elifian.chaoslumen.common.runtime.material.LumenObjectDrawEffects;
import dev.elifian.chaoslumen.common.runtime.material.LumenVanillaShaderMap;
import dev.elifian.chaoslumen.common.profiler.LumenCpuWork;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.texture.LumenColorBuffer;
import dev.elifian.chaoslumen.common.runtime.texture.LumenImage;
import dev.elifian.chaoslumen.common.runtime.texture.LumenPbrTextures;
import dev.elifian.chaoslumen.common.runtime.texture.LumenStorageBuffers;
import dev.elifian.chaoslumen.common.runtime.texture.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenCustomUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenStandardUniforms;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenFrameHooks;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainProgram;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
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
    private final boolean hasSeparateAo;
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
    private final Matrix4f currentDistantProjection = new Matrix4f();
    private final Matrix4f previousDistantProjection = new Matrix4f();
    private final Matrix4f inverseDistantProjection = new Matrix4f();
    private final Matrix4f distantProjection = new Matrix4f();
    private boolean hasCurrentDistantProjection;
    private boolean distantOpaquePass;

    LumenPipelineRuntime(LumenRuntimeManager manager, LumenPack pack, LumenElementVariantPacks elementVariants,
            LumenGbufferLayout gbufferLayout, LumenPackSource source, float renderScale, int shadowCadence,
            LumenShadowLimits shadowLimits, boolean temporalUpscale) {
        Consumer<String> problemReporter = message -> manager.runtimeProblem(this, message);
        ChaosGpuExecutor executor = ChaosGpu.executor();
        this.profiler = manager.profiler();
        LumenPassDirectives passDirectives = pack.passes();
        this.properties = pack.properties();
        this.hasSeparateAo = this.properties.flag("separateAo", false);
        this.elementControl = manager.elements();
        LumenStandardUniforms standardUniforms = new LumenStandardUniforms(pack, manager.scene(), this.elementControl);
        LumenCustomUniforms customUniforms = new LumenCustomUniforms(this.properties, manager.uniformProviders());
        LumenFamilyInjections familyInjections = new LumenFamilyInjections(manager.injectionProviders());
        this.uniformBlocks = new LumenUniformBlocks(executor, customUniforms);
        this.targets = createTargets(executor, pack, source, shadowLimits.maxMapResolution(), this.uniformBlocks);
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
                temporalUpscale);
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
                standardUniforms);
        this.postStack = new LumenPostStack(executor, this.library, fullscreenPass, modPasses, this.screenCopy,
                this.uniformBlocks, this.mainTarget, manager.postEffects(), new LumenPostChains(problemReporter),
                this.profiler);
        LumenPassChains passChains = new LumenPassChains(this.library, manager.programs(), manager.events(),
                this.targets, this.drawUniforms, computeDispatch, fullscreenPass, modPasses, finalOverlays,
                this.postStack, passDirectives, this.profiler);
        LumenShadowPass shadowPass = new LumenShadowPass(pack, standardUniforms, manager.events(), this.targets,
                this.frameState, this.drawUniforms, this.vanillaShaderBinding, passChains,
                shadowLimits.maxCasterDistanceBlocks(), this.profiler);
        this.frameScheduler = new LumenFrameScheduler(positiveRenderScale(renderScale),
                Math.max(MINIMUM_SHADOW_CADENCE, shadowCadence), this.properties, executor, manager.events(),
                manager.materials(), this.library, this.frameState, this.uniformBlocks, this.drawUniforms,
                standardUniforms, this.targets, this.storageBuffers, this.imageClears, this.skyOverride,
                this.mainTarget, this.vanillaShaderBinding, passChains, shadowPass, this.upscaler, problemReporter,
                this.profiler);
    }

    void close() {
        this.vanillaShaderBinding.release();
        this.frameState.setFrameActive(false);
        this.library.close();
        this.imageClears.close();
        this.skyOverride.close();
        this.postStack.close();
        this.screenCopy.close();
        this.upscaler.close();
        if (this.storageBuffers != null) {
            this.storageBuffers.close();
        }
        this.pbrTextures.close();
        this.targets.close();
        this.uniformBlocks.close();
    }

    boolean prepareProgramsForCurrentLevel() {
        return this.frameScheduler.prepareProgramsForCurrentLevel();
    }

    void prepareProgramsForLevelBeingLoaded() {
        this.frameScheduler.prepareProgramsForLevelBeingLoaded();
    }

    LumenLoadingStatus loadingStatus() {
        return this.frameScheduler.loadingStatus();
    }

    Map<String, LumenStage> passes() {
        return this.library.passesInExecutionOrder();
    }

    List<LumenTargetInfo> targetInfo() {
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

    String activeProgram(LumenProgramFamily family) {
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
    public void releaseVanillaShader() {
        this.vanillaShaderBinding.release();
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
        String cloudSetting = this.properties.flags().getOrDefault("clouds", "").trim();
        return !CLOUDS_OFF.equalsIgnoreCase(cloudSetting);
    }

    @Override
    public boolean hasSeparateAo() {
        return this.hasSeparateAo;
    }

    @Override
    public boolean shouldDrawSkyObject(SkyObject object) {
        return switch (object) {
            case SUN -> this.properties.flag("sun", true);
            case MOON -> this.properties.flag("moon", true);
            case STARS -> this.properties.flag("stars", true);
            case HORIZON -> this.properties.flag("sky", true);
            default -> true;
        };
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
    @Override
    public LumenTerrainProgram distantTerrainProgram(boolean translucent) {
        if (!this.frameState.isFrameActive() || !this.frameState.isDrawingGeometry()) {
            return null;
        }
        LumenProgram program = this.library.distantTerrainProgram(translucent);
        if (program == null) {
            return null;
        }
        TerrainLayer layer = translucent ? TerrainLayer.TRANSLUCENT : TerrainLayer.SOLID;
        writeTerrainDrawUniforms(layer, LumenAlphaTest.OFF);
        return program.terrainDraw(LumenAlphaTest.OFF);
    }

    @Override
    public void beginDistantTerrain(boolean opaque) {
        this.gbufferBinding.useDistantDepth(true);
        this.distantOpaquePass = opaque;
        if (opaque) {
            this.targets.clearDistantDepth();
        }
    }

    @Override
    public void prepareDistantTerrain(Matrix4fc modelView, Matrix4fc projection, float nearPlane, float farPlane,
            float renderDistance) {
        LumenFrameInput input = LumenFrameHooks.frameInput();
        Matrix4fc cameraProjection = input.projection;
        this.distantProjection.setPerspective(cameraProjection.perspectiveFov(),
                cameraProjection.m11() / cameraProjection.m00(), nearPlane, farPlane);
        Matrix4fc cameraModelView = input.modelView;
        LumenFrameWriter frame = this.uniformBlocks.frame();
        frame.mat4("dhProjection", this.distantProjection);
        frame.mat4("dhProjectionInverse", this.distantProjection.invert(this.inverseDistantProjection));
        if (this.distantOpaquePass) {
            if (this.hasCurrentDistantProjection) {
                this.previousDistantProjection.set(this.currentDistantProjection);
            } else {
                this.previousDistantProjection.set(this.distantProjection);
            }
            this.currentDistantProjection.set(this.distantProjection);
            this.hasCurrentDistantProjection = true;
        }
        frame.mat4("dhPreviousProjection", this.previousDistantProjection);
        frame.scalar("dhNearPlane", nearPlane);
        frame.scalar("dhFarPlane", farPlane);
        frame.scalar("dhRenderDistance", renderDistance);
        this.drawUniforms.writeDrawMatrices(cameraModelView, this.distantProjection);
    }

    @Override
    public void setDistantModelOffset(float x, float y, float z) {
        this.uniformBlocks.frame().vec3("dhModelOffset", x, y, z);
        this.uniformBlocks.uploadFrameChanges();
    }

    @Override
    public void endDistantTerrain(boolean opaque) {
        this.gbufferBinding.useDistantDepth(false);
        if (opaque) {
            this.targets.copyDistantOpaqueDepth();
        }
    }


    @Override
    public boolean interceptVanillaUniform(Uniform uniform) {
        return this.vanillaShaderBinding.interceptUniform(uniform);
    }

    @Override
    public void uploadInterceptedUniforms() {
        this.uniformBlocks.uploadFrameChanges();
    }

    @Override
    public boolean redirectMainTarget() {
        return this.mainTarget.redirectToGbuffers();
    }

    private static LumenTargets createTargets(ChaosGpuExecutor executor, LumenPack pack, LumenPackSource source,
            int maxShadowMapResolution, LumenUniformBlocks uniformBlocks) {
        try {
            return new LumenTargets(executor, pack, source, maxShadowMapResolution);
        } catch (RuntimeException exception) {
            uniformBlocks.close();
            throw exception;
        }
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
