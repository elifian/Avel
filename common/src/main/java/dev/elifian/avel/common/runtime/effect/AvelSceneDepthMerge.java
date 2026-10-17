package dev.elifian.avel.common.runtime.effect;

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
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.pass.AvelFullscreenPass;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.IntSupplier;
import org.joml.Vector4fc;

public final class AvelSceneDepthMerge {
    private static final String SHADER = "runtime/scene_depth_merge.fsh";
    private static final String COMPUTE_SHADER = "runtime/scene_depth_merge.csh";
    private static final String LABEL = "avel scene depth merge";
    private static final int WORK_GROUP_SIZE = 8;
    private static final int GEOMETRY_UNIT = AvelTargets.SCENE_DEPTH_COUNT;
    private static final int GEOMETRY_OPAQUE_UNIT = GEOMETRY_UNIT + 1;

    private final ChaosGpuExecutor executor;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();

    private final AvelProgramLibrary library;
    private final AvelFullscreenPass fullscreenPass;
    private final AvelStandardUniforms standardUniforms;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelDrawUniforms drawUniforms;
    private final AvelTargets targets;
    private final IntSupplier sceneReach;
    private AvelProgram program;
    private ChaosGpuPipeline computePipeline;
    private boolean hasComputeFailed;

    public AvelSceneDepthMerge(ChaosGpuExecutor executor, AvelProgramLibrary library,
            AvelFullscreenPass fullscreenPass, AvelStandardUniforms standardUniforms,
            AvelUniformBlocks uniformBlocks, AvelDrawUniforms drawUniforms, AvelTargets targets,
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
        for (int index = 1; index < AvelTargets.SCENE_DEPTH_COUNT; index++) {
            this.targets.markDepthSampled(index);
        }
        int reach = this.sceneReach.getAsInt();
        if (computePipeline() != null) {
            this.standardUniforms.writeSceneDepthUniforms(this.uniformBlocks.frame(), geometryDepthRange, reach);
            mergeInCompute();
            return;
        }
        AvelProgram mergeProgram = program();
        if (mergeProgram == null) {
            return;
        }
        AvelProgram.Variant variant = mergeProgram.drawVariant(AvelVertexLayouts.fullscreen());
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
            for (int index = 0; index < AvelTargets.SCENE_DEPTH_COUNT; index++) {
                this.bindings.texture2D(index, this.targets.depthTexture(index))
                        .image(index, merged[index], 0, true, ChaosGpuTextureFormat.R32F);
                pass.uniformInt(pipeline.uniform("avel_mainDepth" + index), index);
            }
            pass.bind(this.bindings.texture2D(GEOMETRY_UNIT, this.targets.drawnGeometryDepth())
                    .texture2D(GEOMETRY_OPAQUE_UNIT, this.targets.drawnGeometryOpaqueDepth()));
            pass.uniformInt(pipeline.uniform("avel_geometryDepth"), GEOMETRY_UNIT);
            pass.uniformInt(pipeline.uniform("avel_geometryOpaqueDepth"), GEOMETRY_OPAQUE_UNIT);
            Vector4fc planes = this.standardUniforms.sceneDepthPlanes();
            pass.uniformFloat4(pipeline.uniform("avel_sceneDepthPlanes"), planes.x(), planes.y(), planes.z(),
                    planes.w());
            int width = merged[0].width();
            int height = merged[0].height();
            pass.uniformInt2(pipeline.uniform("avel_size"), width, height);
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
                            ChaosGpuShaderSource.raw(LABEL, AvelShaderResources.load(COMPUTE_SHADER))));
                } catch (RuntimeException exception) {
                    Avel.LOGGER.warn("The scene depth merge falls back to a fragment pass", exception);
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

    private AvelProgram program() {
        if (this.program == null && this.library.hasDimension()) {
            Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
            stages.put(AvelShaderStage.VERTEX, AvelModPass.DEFAULT_VERTEX);
            stages.put(AvelShaderStage.FRAGMENT, AvelShaderResources.load(SHADER));
            this.program = this.library.syntheticProgram(AvelProgramKind.FINAL, stages);
        }
        return this.program;
    }
}
