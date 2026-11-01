//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.draw;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import com.mojang.renderpearl.util.TextureViewAndSampler;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelModProgram;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelProgramProvider;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.avsl.compile.AvslCoreShader;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.Draw;
import dev.elifian.avel.common.runtime.draw.host.AvelDynamicData;
import dev.elifian.avel.common.runtime.draw.host.AvelHostDraw;
import dev.elifian.avel.common.runtime.draw.host.AvelHostPipelines;
import dev.elifian.avel.common.runtime.draw.host.AvelHostVertexInputs;
import dev.elifian.avel.common.runtime.draw.host.AvelTerrainOcclusion;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.pass.AvelRenderStage;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.world.hook.AvelCorePipelines;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPrimitive;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class AvelHostDrawBinding {
    private static final int DRAW_HOST_STATE = ChaosGpuHostState.TEXTURE_UNIT;
    private static final String LAYOUT_NAME_SEPARATOR = "_";
    private static final String UV0_ATTRIBUTE = "UV0";
    private static final String ALBEDO_SAMPLER = "Sampler0";
    private static final String DYNAMIC_TRANSFORMS = "DynamicTransforms";
    private static final String TERRAIN_UNIFORM = "TerrainUniform";
    private static final String CHUNK_SECTION = "ChunkSection";
    private static final String PROJECTION = "Projection";
    private static final Matrix4fc IDENTITY = new Matrix4f();
    private static final ChaosGpuRenderState DEPTH_WRITE = ChaosGpuRenderState.create().depthWrite(true);
    private static final Vector4f NO_COLOR_MODULATION = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final int FIRST_CORE_BLOCK_BINDING = 2;

    private final ChaosGpuExecutor executor;
    private final AvelProgramLibrary library;
    private final AvelFrameState frameState;
    private final AvelVanillaDraws draws;
    private final AvelDrawUniforms drawUniforms;
    private final AvelGbufferBinding gbufferBinding;
    private final AvelSkyOverride skyOverride;
    private final Supplier<List<AvelProgramProvider>> programProviders;
    private final Runnable bindMaterialIds;
    private final Consumer<String> problemReporter;
    private final boolean doesBeaconBeamWriteDepth;
    private final AvelParticleDraws particleDraws;
    private final ChaosGpuHostState hostStateBeforeDraw = new ChaosGpuHostState();
    private final Map<FrontendRenderPipeline, HostShader> shaders = new IdentityHashMap<>();
    private final Map<List<VertexFormat>, AvelVertexLayout> layoutsByFormats = new HashMap<>();
    private final Matrix4f modelView = new Matrix4f();
    private final Vector3f chunkOffset = new Vector3f();
    private AvelProgramFamily forcedFamily;
    private boolean isDrawing;

    public AvelHostDrawBinding(ChaosGpuExecutor executor, AvelProgramLibrary library, AvelFrameState frameState, AvelDrawUniforms drawUniforms, AvelGbufferBinding gbufferBinding, AvelSkyOverride skyOverride, AvelFamilyInjections familyInjections, Supplier<List<AvelProgramProvider>> programProviders, Runnable bindMaterialIds, Consumer<String> problemReporter, boolean doesBeaconBeamWriteDepth) {
        this.executor = executor;
        this.library = library;
        this.frameState = frameState;
        this.draws = new AvelVanillaDraws(library, frameState, familyInjections);
        this.drawUniforms = drawUniforms;
        this.gbufferBinding = gbufferBinding;
        this.skyOverride = skyOverride;
        this.programProviders = programProviders;
        this.bindMaterialIds = bindMaterialIds;
        this.problemReporter = problemReporter;
        this.doesBeaconBeamWriteDepth = doesBeaconBeamWriteDepth;
        this.particleDraws = new AvelParticleDraws(programProviders);
    }

    public void forceFamily(AvelProgramFamily family) {
        this.forcedFamily = family;
    }

    public boolean canTakeOverDraws() {
        return !this.skyOverride.isBound() && this.frameState.isFrameActive() && !this.isDrawing && this.frameState.isDrawingGeometry();
    }

    public boolean apply(AvelHostDraw draw) {
        return drawTakenOver(draw) || canTakeOverDraws() && this.frameState.isShadowPass();
    }

    private boolean drawTakenOver(AvelHostDraw draw) {
        if (!canTakeOverDraws()) return false;
        FrontendRenderPipeline pipeline = draw.pipeline();
        RenderPipeline source = AvelHostPipelines.source(pipeline);
        if (source == null) return false;
        VertexFormat format = source.getVertexFormatBinding(0);
        VertexFormat instanceFormat = draw.instanceBuffer() == null ? null : source.getVertexFormatBinding(1);
        if (format == null) return false;
        ChaosGpuRenderState hostState = AvelHostPipelines.renderState(source);
        if (hostState == null || this.frameState.isShadowPass() && !castsShadow(source)) return false;
        HostShader host = cachedShader(pipeline, source, format, instanceFormat);
        AvelVanillaShader shader = host.shaderFor(this, draw);
        Draw choice = this.draws.drawFor(host.name, shader);
        if (choice.keepsVanilla()) return false;
        AvelProgram program = choice.program();
        AvelProgram.Variant variant = program.pollDrawVariant(shader.layout(), choice.alphaTest().canDiscard());
        if (variant == null || variant.isFailed()) return false;
        ChaosGpuBuffer indices = draw.indexBuffer() == null ? null : this.executor.foreignBuffer(draw.indexBuffer());
        ChaosGpuVertexInput input = vertexInput(draw, format, instanceFormat, indices);
        if (input == null) return false;
        this.isDrawing = true;
        this.executor.captureHostState(this.hostStateBeforeDraw, DRAW_HOST_STATE);
        GpuBufferSlice indirectCommands = draw.indirectCommands();
        ChaosGpuBuffer commands = null;
        long commandOffset = 0L;
        if (indirectCommands != null) {
            if (!this.frameState.isShadowPass() && AvelTerrainOcclusion.redirects(indirectCommands)) {
                commands = culledCommands(draw);
                commandOffset = AvelTerrainOcclusion.offset(indirectCommands);
            } else {
                commands = this.executor.foreignBuffer(indirectCommands.buffer());
                commandOffset = indirectCommands.offset();
            }
        }
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(program.stem());
        try {
            pass.retainRenderTarget();
            this.frameState.setBindingVanillaShader(true);
            writeDrawUniforms(draw, shader, choice, hostState);
            this.gbufferBinding.bindHostDraw(pass, program, variant, hostState.blend(), AvelHostPipelines.geometryState(source));
            bindCoreShaderBlocks(pass, draw, host.coreShader);
            if (shouldBeaconBeamWriteDepth(choice.kind()) || choice.writesShadowDepth()) {
                pass.setRenderState(DEPTH_WRITE);
            }
            submitDraw(pass, draw, source, input, indices, commands, commandOffset);
            return true;
        } catch (RuntimeException exception) {
            Avel.LOGGER.debug("Cannot draw {}", program.stem(), exception);
            this.problemReporter.accept("Cannot draw " + program.stem() + ": " + exception);
            return false;
        } finally {
            this.frameState.setBindingVanillaShader(false);
            this.frameState.setHostAlbedo(null);
            this.frameState.setHostDrawUniforms(Map.of());
            pass.close();
            this.executor.restoreHostState(this.hostStateBeforeDraw);
            this.isDrawing = false;
        }
    }

    private static void submitDraw(ChaosGpuRenderPass pass, AvelHostDraw draw, RenderPipeline source, ChaosGpuVertexInput input, ChaosGpuBuffer indices, ChaosGpuBuffer commands, long commandOffset) {
        pass.setVertexInput(input);
        ChaosGpuPrimitive primitive = primitive(source.getPrimitiveTopology());
        if (indices == null) {
            pass.drawInstanced(primitive, draw.first(), draw.count(), draw.instanceCount());
        } else if (commands != null) {
            pass.drawIndexedIndirect(primitive, indices, draw.indexType() == IndexType.INT, commands, commandOffset, draw.count());
        } else {
            pass.drawIndexed(primitive, indices, draw.indexType() == IndexType.INT, draw.count(), draw.instanceCount(), draw.first(), draw.baseVertex());
        }
    }

    private ChaosGpuBuffer culledCommands(AvelHostDraw draw) {
        AvelDynamicData.TerrainTransform terrain = AvelDynamicData.terrainTransform(declaredUniform(draw, TERRAIN_UNIFORM));
        Matrix4fc projection = AvelDynamicData.projection(declaredUniform(draw, PROJECTION));
        return AvelTerrainOcclusion.commands(this.executor, this.gbufferBinding.drawDepth(), projection == null ? IDENTITY : projection, terrain == null ? IDENTITY : terrain.modelView, Minecraft.getInstance().gameRenderer.mainCamera().position());
    }

    private static boolean castsShadow(RenderPipeline source) {
        for (ChunkSectionLayer layer : ChunkSectionLayer.values()) {
            if (layer.pipeline(false) == source || layer.pipeline(true) == source) {
                return AvelRuntimeManager.get().shadowControl().castsShadow(layer);
            }
        }
        return true;
    }

    private static ChaosGpuPrimitive primitive(PrimitiveTopology topology) {
        return switch (topology) {
            case LINES, QUADS, TRIANGLES -> ChaosGpuPrimitive.TRIANGLES;
            case DEBUG_LINES -> ChaosGpuPrimitive.LINES;
            case DEBUG_LINE_STRIP -> ChaosGpuPrimitive.LINE_STRIP;
            case POINTS -> ChaosGpuPrimitive.POINTS;
            case TRIANGLE_STRIP -> ChaosGpuPrimitive.TRIANGLE_STRIP;
            case TRIANGLE_FAN -> ChaosGpuPrimitive.TRIANGLE_FAN;
        };
    }

    private boolean shouldBeaconBeamWriteDepth(AvelProgramKind kind) {
        return this.doesBeaconBeamWriteDepth && kind == AvelProgramKind.GBUFFERS_BEACONBEAM && !this.frameState.isShadowPass();
    }

    private ChaosGpuVertexInput vertexInput(AvelHostDraw draw, VertexFormat format, VertexFormat instanceFormat, ChaosGpuBuffer indices) {
        GpuBufferSlice slice = draw.vertexBuffer();
        ChaosGpuBuffer vertices = this.executor.foreignBuffer(slice.buffer());
        GpuBufferSlice instanceSlice = draw.instanceBuffer();
        ChaosGpuBuffer instances = instanceSlice == null ? null : this.executor.foreignBuffer(instanceSlice.buffer());
        long instanceOffset = instanceSlice == null ? 0L : instanceSlice.offset();
        return AvelHostVertexInputs.create(this.executor, draw.pipeline().name(), format, vertices, slice.offset(), instanceFormat, instances, instanceOffset, indices);
    }

    private void writeDrawUniforms(AvelHostDraw draw, AvelVanillaShader shader, Draw choice, ChaosGpuRenderState hostState) {
        AvelDynamicData.Transform transform = AvelDynamicData.transform(declaredUniform(draw, DYNAMIC_TRANSFORMS));
        AvelDynamicData.TerrainTransform terrain = AvelDynamicData.terrainTransform(declaredUniform(draw, TERRAIN_UNIFORM));
        AvelDynamicData.ChunkSection section = AvelDynamicData.chunkSection(declaredUniform(draw, CHUNK_SECTION));
        Matrix4fc projection = AvelDynamicData.projection(declaredUniform(draw, PROJECTION));
        Matrix4fc textureMatrix = transform == null ? IDENTITY : transform.textureMatrix;
        Vector4f colorModulator = transform == null ? NO_COLOR_MODULATION : transform.colorModulator;
        this.chunkOffset.zero();
        if (section != null) {
            Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
            this.chunkOffset.set((float) (section.x - camera.x), (float) (section.y - camera.y), (float) (section.z - camera.z));
            AvelChunkDrawTransform.selectSectionAt(this.chunkOffset.x, this.chunkOffset.y, this.chunkOffset.z);
        } else {
            AvelChunkDrawTransform.clearSection();
            if (transform != null) this.chunkOffset.set(transform.modelOffset);
        }
        this.modelView.set(terrain != null ? terrain.modelView : transform != null ? transform.modelView : IDENTITY);
        TextureViewAndSampler albedo = declaredUniform(draw, ALBEDO_SAMPLER) instanceof TextureViewAndSampler sampled ? sampled : null;
        GpuSampler albedoSampler = null;
        if (albedo != null) {
            albedoSampler = terrain != null ? RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true) : albedo.sampler();
        }
        ChaosGpuTexture albedoTexture = albedo == null ? null : this.executor.foreignTexture(albedo.view(), albedoSampler);
        boolean isTextured = shader.layout().attributes().contains(UV0_ATTRIBUTE);
        this.frameState.setVanillaShaderTextured(isTextured);
        this.frameState.setHostAlbedo(albedoTexture);
        this.frameState.setHostDrawUniforms(draw.uniforms());
        this.drawUniforms.writeHostDraw(this.modelView, projection == null ? IDENTITY : projection, textureMatrix, colorModulator, this.chunkOffset, albedoTexture, hostState.blend());
        this.bindMaterialIds.run();
        this.drawUniforms.writeAlphaTest(choice.alphaTest());
        this.drawUniforms.writeVanillaDrawRenderStage(shader.renderStage(this.drawUniforms.renderStage()));
        this.particleDraws.writeDrawState(this.drawUniforms);
    }

    private void bindCoreShaderBlocks(ChaosGpuRenderPass pass, AvelHostDraw draw, AvslCoreShader coreShader) {
        if (coreShader == null) return;
        List<AvslCoreShader.DrawUniform> blocks = coreShader.drawUniforms();
        for (int i = 0; i < blocks.size(); i++) {
            AvslCoreShader.DrawUniform block = blocks.get(i);
            if (!(declaredUniform(draw, block.vanillaName()) instanceof GpuBufferSlice slice)) continue;
            pass.uniformBlock(block.glslName(), FIRST_CORE_BLOCK_BINDING + i, this.executor.foreignBuffer(slice.buffer()), slice.offset(), slice.length());
        }
    }

    private static Object declaredUniform(AvelHostDraw draw, String name) {
        return draw.pipeline().uniformIndices().containsKey(name) ? draw.uniforms().get(name) : null;
    }

    private HostShader cachedShader(FrontendRenderPipeline pipeline, RenderPipeline source, VertexFormat format, VertexFormat instanceFormat) {
        return this.shaders.computeIfAbsent(pipeline, key -> new HostShader(AvelHostPipelines.shaderName(key.name()), source, layoutFor(format, instanceFormat)));
    }

    private AvelVertexLayout layoutFor(VertexFormat format, VertexFormat instanceFormat) {
        List<VertexFormat> formats = instanceFormat == null ? List.of(format) : List.of(format, instanceFormat);
        return this.layoutsByFormats.computeIfAbsent(formats, key -> {
            List<String> attributes = key.stream()
                    .flatMap(binding -> binding.getElements().stream())
                    .map(element -> element.name())
                    .toList();
            return AvelVertexLayouts.vanilla(String.join(LAYOUT_NAME_SEPARATOR, attributes), attributes);
        });
    }

    private AvelProgramFamily providedFamily(RenderPipeline source) {
        AvslCoreShader coreShader = AvelCorePipelines.shader(source);
        if (coreShader != null) return coreShader.family();
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelProgramFamily family = provider.familyFor(source);
            if (family != null) return family;
        }
        return null;
    }

    private AvelModProgram modProgram(RenderPipeline source) {
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelModProgram program = provider.programFor(source);
            if (program != null) return program;
        }
        return null;
    }

    private List<AvelShaderInjection> shaderInjections(RenderPipeline source) {
        List<AvelShaderInjection> injections = new ArrayList<>(0);
        AvslCoreShader coreShader = AvelCorePipelines.shader(source);
        if (coreShader != null) injections.add(coreShader.injection());
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelShaderInjection injection = provider.injection(source);
            if (injection != null && !injection.isEmpty()) injections.add(injection);
        }
        return List.copyOf(injections);
    }

    private static final class HostShader {
        private final String name;
        private final RenderPipeline source;
        private final AvelVertexLayout layout;
        private final AvslCoreShader coreShader;
        private final Map<AvelProgramFamily, AvelVanillaShader> forced = new EnumMap<>(AvelProgramFamily.class);
        private AvelVanillaShader plain;

        private HostShader(String name, RenderPipeline source, AvelVertexLayout layout) {
            this.name = name;
            this.source = source;
            this.layout = layout;
            this.coreShader = AvelCorePipelines.shader(source);
        }

        private AvelVanillaShader shaderFor(AvelHostDrawBinding binding, AvelHostDraw draw) {
            AvelProgramFamily family = binding.forcedFamily != null ? binding.forcedFamily : binding.particleDraws.familyFor(draw.pipeline().name());
            AvelDimension dimension = binding.library.dimension();
            AvelVanillaShader cached = family == null ? this.plain : this.forced.get(family);
            if (cached != null && cached.isCurrentFor(binding, dimension)) return cached;
            AvelRenderStage stage = AvelRenderStage.forVanillaShader(this.name, AvelVanillaShader.PHASE_RENDER_STAGE);
            if (family == null) {
                this.plain = new AvelVanillaShader(binding, dimension, binding.providedFamily(this.source), binding.modProgram(this.source), binding.shaderInjections(this.source), stage, this.layout);
                return this.plain;
            }
            AvelVanillaShader created = new AvelVanillaShader(binding, dimension, family, null, binding.shaderInjections(this.source), stage, this.layout);
            this.forced.put(family, created);
            return created;
        }
    }
}
