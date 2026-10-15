package dev.elifian.chaoslumen.common.runtime.effect;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.runtime.draw.LumenDrawUniforms;
import dev.elifian.chaoslumen.common.runtime.pass.LumenFullscreenPass;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.runtime.program.LumenUniformBlocks;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenStandardUniforms;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.IntSupplier;
import org.joml.Vector4fc;

public final class LumenSceneDepthMerge {
    private static final String SHADER = "runtime/scene_depth_merge.fsh";
    private static final String COMPUTE_SHADER = "runtime/scene_depth_merge.csh";
    private static final String LABEL = "lumen scene depth merge";
    private static final int WORK_GROUP_SIZE = 8;
    private static final int GEOMETRY_UNIT = LumenTargets.SCENE_DEPTH_COUNT;
    private static final int GEOMETRY_OPAQUE_UNIT = GEOMETRY_UNIT + 1;

    private final ChaosGpuExecutor executor;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();

    private final LumenProgramLibrary library;
    private final LumenFullscreenPass fullscreenPass;
    private final LumenStandardUniforms standardUniforms;
    private final LumenUniformBlocks uniformBlocks;
    private final LumenDrawUniforms drawUniforms;
    private final LumenTargets targets;
    private final IntSupplier sceneReach;
    private LumenProgram program;
    private ChaosGpuPipeline computePipeline;
    private boolean hasComputeFailed;

    public LumenSceneDepthMerge(ChaosGpuExecutor executor, LumenProgramLibrary library,
            LumenFullscreenPass fullscreenPass, LumenStandardUniforms standardUniforms,
            LumenUniformBlocks uniformBlocks, LumenDrawUniforms drawUniforms, LumenTargets targets,
            IntSupplier sceneReach) {
        this.executor = executor;
        this.library = library;
        this.fullscreenPass = fullscreenPass;
        this.standardUniforms = standardUniforms;
        this.uniformBlocks = uniformBlocks;
        this.drawUniforms = drawUniforms;
        this.targets = targets;
        this.sceneReach = sceneReach;
    }

    public void merge() {
        float[] geometryDepthRange = this.targets.sceneGeometryDepthRange();
        if (geometryDepthRange == null) {
            return;
        }
        for (int index = 1; index < LumenTargets.SCENE_DEPTH_COUNT; index++) {
            this.targets.markDepthSampled(index);
        }
        int reach = this.sceneReach.getAsInt();
        if (computePipeline() != null) {
            this.standardUniforms.writeSceneDepthUniforms(this.uniformBlocks.frame(), geometryDepthRange, reach);
            mergeInCompute();
            return;
        }
        LumenProgram mergeProgram = program();
        if (mergeProgram == null) {
            return;
        }
        LumenProgram.Variant variant = mergeProgram.drawVariant(LumenVertexLayouts.fullscreen());
        if (variant.isFailed()) {
            return;
        }
        this.standardUniforms.writeSceneDepthUniforms(this.uniformBlocks.frame(), geometryDepthRange, reach);
        this.drawUniforms.writeFullscreenState();
        this.fullscreenPass.renderToTextures(mergeProgram, variant, this.targets.sceneDepthMergeTargets(), LABEL);
    }

    private void mergeInCompute() {
        ChaosGpuTexture[] merged = this.targets.sceneDepthMergeTargets();
        ChaosGpuPipeline pipeline = this.computePipeline;
        ChaosGpuComputePass pass = this.executor.beginComputePass(LABEL);
        try {
            pass.setPipeline(pipeline);
            this.bindings.clear();
            for (int index = 0; index < LumenTargets.SCENE_DEPTH_COUNT; index++) {
                this.bindings.texture2D(index, this.targets.depthTexture(index))
                        .image(index, merged[index], 0, true, ChaosGpuTextureFormat.R32F);
                pass.uniformInt(pipeline.uniform("lumen_mainDepth" + index), index);
            }
            pass.bind(this.bindings.texture2D(GEOMETRY_UNIT, this.targets.drawnGeometryDepth())
                    .texture2D(GEOMETRY_OPAQUE_UNIT, this.targets.drawnGeometryOpaqueDepth()));
            pass.uniformInt(pipeline.uniform("lumen_geometryDepth"), GEOMETRY_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_geometryOpaqueDepth"), GEOMETRY_OPAQUE_UNIT);
            Vector4fc planes = this.standardUniforms.sceneDepthPlanes();
            pass.uniformFloat4(pipeline.uniform("lumen_sceneDepthPlanes"), planes.x(), planes.y(), planes.z(),
                    planes.w());
            int width = merged[0].width();
            int height = merged[0].height();
            pass.uniformInt2(pipeline.uniform("lumen_size"), width, height);
            pass.dispatch((width + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE,
                    (height + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE, 1);
            pass.barrier(ChaosGpuBarrier.TEXTURE_FETCH);
        } finally {
            pass.close();
        }
    }

    private ChaosGpuPipeline computePipeline() {
        if (this.computePipeline == null && !this.hasComputeFailed) {
            this.hasComputeFailed = !this.executor.supports(ChaosGpuFeature.COMPUTE)
                    || !this.executor.supports(ChaosGpuFeature.SHADER_IMAGE);
            if (!this.hasComputeFailed) {
                try {
                    this.computePipeline = this.executor.createPipeline(ChaosGpuPipelineDescriptor.compute(LABEL,
                            ChaosGpuShaderSource.raw(LABEL, LumenShaderResources.load(COMPUTE_SHADER))));
                } catch (RuntimeException exception) {
                    ChaosLumen.LOGGER.warn("The scene depth merge falls back to a fragment pass", exception);
                    this.hasComputeFailed = true;
                }
            }
        }
        return this.computePipeline;
    }

    public void close() {
        if (this.computePipeline != null) {
            this.computePipeline.close();
            this.computePipeline = null;
        }
    }

    private LumenProgram program() {
        if (this.program == null && this.library.hasDimension()) {
            Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
            stages.put(LumenShaderStage.VERTEX, LumenModPass.DEFAULT_VERTEX);
            stages.put(LumenShaderStage.FRAGMENT, LumenShaderResources.load(SHADER));
            this.program = this.library.syntheticProgram(LumenProgramKind.FINAL, stages);
        }
        return this.program;
    }
}
