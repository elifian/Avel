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
import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelProgramProvider;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.graph.AvelGraphDrawKind;
import dev.elifian.avel.common.runtime.AvelPackAssembly;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.runtime.coreshader.AvelCorePipelineShaders;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreProgram;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.DrawPass;
import dev.elifian.avel.common.runtime.draw.host.AvelDynamicData;
import dev.elifian.avel.common.runtime.draw.host.AvelHostDraw;
import dev.elifian.avel.common.runtime.draw.host.AvelHostPipelines;
import dev.elifian.avel.common.runtime.draw.host.AvelHostVertexInputs;
import dev.elifian.avel.common.runtime.draw.host.AvelTerrainOcclusion;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.frame.AvelGraphFrame;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelHostBatch;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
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
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Draws 26.3 host draws a pack takes over with the bound plan's programs through the frame's scene draws, one draw per
 * {@link #apply}. Render thread only.
 */
public final class AvelHostDrawBinding {
    private static final String SAMPLER_PREFIX = "Sampler";
    private static final String ALBEDO_SAMPLER = SAMPLER_PREFIX + 0;
    private static final String DYNAMIC_TRANSFORMS = "DynamicTransforms";
    private static final String TERRAIN_UNIFORM = "TerrainUniform";
    private static final String CHUNK_SECTION = "ChunkSection";
    private static final String PROJECTION = "Projection";
    private static final Matrix4fc IDENTITY = new Matrix4f();
    private static final ChaosGpuRenderState DEPTH_WRITE = ChaosGpuRenderState.create().depthWrite(true);
    private static final Vector4f NO_COLOR_MODULATION = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final int FIRST_CORE_BLOCK_BINDING = 2;

    private final ChaosGpuExecutor executor;
    private final AvelFrameState frameState;
    private final AvelDrawUniforms drawUniforms;
    private final AvelGraphFrame frame;
    private final AvelPackAssembly assembly;
    private final Supplier<List<AvelProgramProvider>> programProviders;
    private final Runnable bindMaterialIds;
    private final boolean doesBeaconBeamWriteDepth;
    private final AvelParticleDraws particleDraws;
    private final Map<FrontendRenderPipeline, HostShader> shaders = new IdentityHashMap<>();
    private final Map<List<VertexFormat>, AvelVertexLayout> layoutsByFormats = new HashMap<>();
    private final Matrix4f modelView = new Matrix4f();
    private final Vector3f chunkOffset = new Vector3f();
    private final AvelSceneBatch batch = new AvelSceneBatch(new AvelHostBatch(this::shaderTexture));
    private @Nullable ChaosGpuVertexInput input;
    private @Nullable ChaosGpuBuffer indices;
    private @Nullable ChaosGpuBuffer commands;
    private long commandOffset;
    private @Nullable AvelProgramFamily forcedFamily;
    private @Nullable AvelHostDraw drawing;

    public AvelHostDrawBinding(ChaosGpuExecutor executor, AvelFrameState frameState, AvelDrawUniforms drawUniforms, AvelGraphFrame frame, AvelPackAssembly assembly, Supplier<List<AvelProgramProvider>> programProviders, Runnable bindMaterialIds, boolean doesBeaconBeamWriteDepth) {
        this.executor = executor;
        this.frameState = frameState;
        this.drawUniforms = drawUniforms;
        this.frame = frame;
        this.assembly = assembly;
        this.programProviders = programProviders;
        this.bindMaterialIds = bindMaterialIds;
        this.doesBeaconBeamWriteDepth = doesBeaconBeamWriteDepth;
        this.particleDraws = new AvelParticleDraws(programProviders);
    }

    public void forceFamily(@Nullable AvelProgramFamily family) {
        this.forcedFamily = family;
    }

    public boolean canTakeOverDraws() {
        return !this.frame.skyOverride().isBound() && this.frameState.isFrameActive() && this.drawing == null && this.frameState.isDrawingGeometry();
    }

    /** Draws the host draw with the plan's program; true also drops a shadow draw the plan does not take. */
    public boolean apply(AvelHostDraw draw) {
        return drawTakenOver(draw) || canTakeOverDraws() && this.frameState.isShadowPass();
    }

    /** Writes the draw state of a terrain layer and returns the scene draws its batches begin with, or null. */
    public @Nullable AvelSceneDraws terrainDraws(TerrainLayer layer, boolean isShadow) {
        AvelSceneDraws sceneDraws = this.frame.sceneDraws();
        if (sceneDraws == null || !this.frameState.isFrameActive() || !this.frameState.isDrawingGeometry() || this.frameState.isShadowPass() != isShadow) return null;
        this.drawUniforms.writeTerrainDraw(layer);
        return sceneDraws;
    }

    private boolean drawTakenOver(AvelHostDraw draw) {
        AvelSceneDraws sceneDraws = this.frame.sceneDraws();
        AvelWorldPhase phase = this.frameState.geometryPhase();
        HostShader host = sceneDraws == null || phase == null ? null : drawableShader(draw);
        if (host == null) return false;
        AvelVanillaShader shader = host.shaderFor(this, draw);
        DrawPass drawPass = AvelVanillaShader.drawPass(this.frameState.isShadowPass(), this.frameState.haveDeferredPassesRun(), this.assembly.particleOrdering());
        AvelDrawKey key = shader.drawKey(host.name, phase, drawPass, this.frameState.haveDeferredPassesRun());
        if (key == null || !sceneDraws.covers(key) || !prepareGeometry(draw, host)) return false;
        this.drawing = draw;
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(host.name);
        try {
            ChaosGpuRenderState hostState = AvelHostPipelines.renderState(host.source);
            ChaosGpuTexture albedo = writeDrawUniforms(draw, shader, key.alphaTest(), hostState);
            pass.setVertexInput(this.input);
            if (this.batch.begin(sceneDraws, pass, key, hostState.blend(), AvelHostPipelines.geometryState(host.source), albedo, AvelDrawClass.drawFlags(host.name) | this.particleDraws.drawFlags(), null) == null) return false;
            bindCoreShaderBlocks(pass, draw, host.corePack);
            boolean writesBeaconDepth = key.drawKind() == AvelGraphDrawKind.BEACON_BEAM && this.doesBeaconBeamWriteDepth && drawPass != DrawPass.SHADOW;
            if (writesBeaconDepth || AvelDrawClass.writesShadowDepth(host.name, shader.providedFamily(), phase, drawPass)) pass.setRenderState(DEPTH_WRITE);
            submitDraw(pass, draw, host.source);
            return true;
        } finally {
            this.batch.end();
            pass.close();
            this.particleDraws.resetDrawState(this.drawUniforms);
            this.drawing = null;
        }
    }

    /** Returns the host shader of a draw the pack can take over in this pass, or null when the host keeps it. */
    private @Nullable HostShader drawableShader(AvelHostDraw draw) {
        if (!canTakeOverDraws()) return null;
        FrontendRenderPipeline pipeline = draw.pipeline();
        RenderPipeline source = AvelHostPipelines.source(pipeline);
        if (source == null) return null;
        VertexFormat format = source.getVertexFormatBinding(0);
        VertexFormat instanceFormat = draw.instanceBuffer() == null ? null : source.getVertexFormatBinding(1);
        if (format == null || AvelHostPipelines.renderState(source) == null || this.frameState.isShadowPass() && !castsShadow(source)) return null;
        return cachedShader(pipeline, source, format, instanceFormat);
    }

    /** Wraps the draw's vertex, index and indirect buffers into {@link #input}, {@link #indices} and {@link #commands}. */
    private boolean prepareGeometry(AvelHostDraw draw, HostShader host) {
        this.indices = draw.indexBuffer() == null ? null : this.executor.foreignBuffer(draw.indexBuffer());
        VertexFormat instanceFormat = draw.instanceBuffer() == null ? null : host.source.getVertexFormatBinding(1);
        this.input = vertexInput(draw, host.source.getVertexFormatBinding(0), instanceFormat, this.indices);
        if (this.input == null) return false;
        GpuBufferSlice indirectCommands = draw.indirectCommands();
        this.commands = null;
        this.commandOffset = 0L;
        if (indirectCommands == null) return true;
        if (!this.frameState.isShadowPass() && AvelTerrainOcclusion.redirects(indirectCommands)) {
            this.commands = culledCommands(draw);
            this.commandOffset = AvelTerrainOcclusion.offset(indirectCommands);
        } else {
            this.commands = this.executor.foreignBuffer(indirectCommands.buffer());
            this.commandOffset = indirectCommands.offset();
        }
        return true;
    }

    private void submitDraw(ChaosGpuRenderPass pass, AvelHostDraw draw, RenderPipeline source) {
        ChaosGpuPrimitive primitive = primitive(source.getPrimitiveTopology());
        if (this.indices == null) {
            pass.drawInstanced(primitive, draw.first(), draw.count(), draw.instanceCount());
        } else if (this.commands != null) {
            pass.drawIndexedIndirect(primitive, this.indices, draw.indexType() == IndexType.INT, this.commands, this.commandOffset, draw.count());
        } else {
            pass.drawIndexed(primitive, this.indices, draw.indexType() == IndexType.INT, draw.count(), draw.instanceCount(), draw.first(), draw.baseVertex());
        }
    }

    private ChaosGpuBuffer culledCommands(AvelHostDraw draw) {
        AvelDynamicData.TerrainTransform terrain = AvelDynamicData.terrainTransform(declaredUniform(draw, TERRAIN_UNIFORM));
        Matrix4fc projection = AvelDynamicData.projection(declaredUniform(draw, PROJECTION));
        return AvelTerrainOcclusion.commands(this.executor, this.frame.sceneDepth().texture(), projection == null ? IDENTITY : projection, terrain == null ? IDENTITY : terrain.modelView, Minecraft.getInstance().gameRenderer.mainCamera().position());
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

    private ChaosGpuVertexInput vertexInput(AvelHostDraw draw, VertexFormat format, VertexFormat instanceFormat, ChaosGpuBuffer indices) {
        GpuBufferSlice slice = draw.vertexBuffer();
        ChaosGpuBuffer vertices = this.executor.foreignBuffer(slice.buffer());
        GpuBufferSlice instanceSlice = draw.instanceBuffer();
        ChaosGpuBuffer instances = instanceSlice == null ? null : this.executor.foreignBuffer(instanceSlice.buffer());
        long instanceOffset = instanceSlice == null ? 0L : instanceSlice.offset();
        return AvelHostVertexInputs.create(this.executor, draw.pipeline().name(), format, vertices, slice.offset(), instanceFormat, instances, instanceOffset, indices);
    }

    /** Writes the draw's uniforms and returns the albedo the host bound, or null for an untextured draw. */
    private @Nullable ChaosGpuTexture writeDrawUniforms(AvelHostDraw draw, AvelVanillaShader shader, AvelAlphaTest alphaTest, ChaosGpuRenderState hostState) {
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
        this.drawUniforms.writeHostDraw(this.modelView, projection == null ? IDENTITY : projection, textureMatrix, colorModulator, this.chunkOffset, albedoTexture, hostState.blend());
        this.bindMaterialIds.run();
        this.drawUniforms.writeAlphaTest(alphaTest);
        this.drawUniforms.writeVanillaDrawRenderStage(shader.renderStage(this.drawUniforms.renderStage()));
        this.particleDraws.writeDrawState(this.drawUniforms);
        return albedoTexture;
    }

    private void bindCoreShaderBlocks(ChaosGpuRenderPass pass, AvelHostDraw draw, AvelCoreProgram.PackLink corePack) {
        if (corePack == null) return;
        List<AvelCoreProgram.DrawUniform> blocks = corePack.drawUniforms();
        for (int i = 0; i < blocks.size(); i++) {
            AvelCoreProgram.DrawUniform block = blocks.get(i);
            if (!(declaredUniform(draw, block.vanillaName()) instanceof GpuBufferSlice slice)) continue;
            pass.uniformBlock(block.glslName(), FIRST_CORE_BLOCK_BINDING + i, this.executor.foreignBuffer(slice.buffer()), slice.offset(), slice.length());
        }
    }

    private @Nullable ChaosGpuTexture shaderTexture(int index) {
        return declaredUniform(this.drawing, SAMPLER_PREFIX + index) instanceof TextureViewAndSampler sampled ? this.executor.foreignTexture(sampled.view(), sampled.sampler()) : null;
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
            return AvelVertexLayouts.vanilla(attributes);
        });
    }

    private AvelProgramFamily providedFamily(RenderPipeline source) {
        AvelCoreProgram coreShader = AvelCorePipelineShaders.program(source);
        if (coreShader != null) return coreShader.family();
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelProgramFamily family = provider.familyFor(source);
            if (family != null) return family;
        }
        return null;
    }

    private List<AvelShaderInjection> shaderInjections(RenderPipeline source) {
        List<AvelShaderInjection> injections = new ArrayList<>(0);
        AvelCoreProgram coreShader = AvelCorePipelineShaders.program(source);
        if (coreShader != null) injections.addAll(coreShader.pack(AvelCorePipelineShaders.bindings(source)).injections());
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
        private final AvelCoreProgram.PackLink corePack;
        private final boolean readsOnlyHostInputs;
        private final Map<AvelProgramFamily, AvelVanillaShader> forced = new EnumMap<>(AvelProgramFamily.class);
        private AvelVanillaShader plain;

        private HostShader(String name, RenderPipeline source, AvelVertexLayout layout) {
            this.name = name;
            this.source = source;
            this.layout = layout;
            AvelCoreProgram coreShader = AvelCorePipelineShaders.program(source);
            Set<String> bindings = AvelCorePipelineShaders.bindings(source);
            this.corePack = coreShader == null ? null : coreShader.pack(bindings);
            this.readsOnlyHostInputs = AvelDrawClass.readsOnlyHostInputs(AvelCoreProgram.Host.PIPELINE, bindings);
        }

        private AvelVanillaShader shaderFor(AvelHostDrawBinding binding, AvelHostDraw draw) {
            AvelProgramFamily family = binding.forcedFamily != null ? binding.forcedFamily : binding.particleDraws.familyFor(draw.pipeline().name());
            AvelVanillaShader cached = family == null ? this.plain : this.forced.get(family);
            if (cached != null) return cached;
            AvelRenderStage stage = AvelRenderStage.forVanillaShader(this.name, AvelVanillaShader.PHASE_RENDER_STAGE);
            if (family == null) {
                this.plain = new AvelVanillaShader(binding, binding.providedFamily(this.source), binding.shaderInjections(this.source), stage, this.layout, this.readsOnlyHostInputs);
                return this.plain;
            }
            AvelVanillaShader created = new AvelVanillaShader(binding, family, binding.shaderInjections(this.source), stage, this.layout, this.readsOnlyHostInputs);
            this.forced.put(family, created);
            return created;
        }
    }
}
