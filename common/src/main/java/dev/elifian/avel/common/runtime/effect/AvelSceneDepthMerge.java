package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.List;
import java.util.function.IntSupplier;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4fc;

/**
 * Merges the depth a geometry source drew (distant terrain, LODs) into the scene depths, the effect of
 * {@link AvelBuiltinGraph#SCENE_DEPTH_MERGE}: depthtex0, depthtex1 and depthtex2 each get an R32F merged copy in the
 * scene's depth range, {@link AvelBuiltinGraph#MERGED_DEPTHS}, which programs after the merge sample under the scene
 * depth's name.
 */
public final class AvelSceneDepthMerge implements AvelGraphEffect {
    private static final String COMPUTE_SHADER = "runtime/scene_depth_merge.csh";
    private static final String LABEL = "avel scene depth merge";
    private static final int WORK_GROUP_SIZE = 8;
    private static final List<String> SCENE_DEPTHS = List.of(AvelHostGraphIds.MAIN_DEPTH, AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS, AvelHostGraphIds.DEPTH_WITHOUT_HAND);
    private static final int SCENE_DEPTH_COUNT = SCENE_DEPTHS.size();
    private static final int GEOMETRY_UNIT = SCENE_DEPTH_COUNT;
    private static final int GEOMETRY_OPAQUE_UNIT = GEOMETRY_UNIT + 1;

    private final ChaosGpuExecutor executor;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();

    private final AvelStandardUniforms standardUniforms;
    private final AvelUniformBlocks uniformBlocks;
    private final IntSupplier sceneReach;
    private final Sources sources;
    private final ChaosGpuTexture[] depths = new ChaosGpuTexture[SCENE_DEPTH_COUNT];
    private final ChaosGpuTexture[] merged = new ChaosGpuTexture[SCENE_DEPTH_COUNT];
    private @Nullable AvelPipelineBuild build;
    private @Nullable ChaosGpuPipeline computePipeline;

    /** Needs compute shaders and image load/store. */
    public AvelSceneDepthMerge(ChaosGpuExecutor executor, AvelStandardUniforms standardUniforms, AvelUniformBlocks uniformBlocks, IntSupplier sceneReach, Sources sources) {
        this.executor = executor;
        this.standardUniforms = standardUniforms;
        this.uniformBlocks = uniformBlocks;
        this.sceneReach = sceneReach;
        this.sources = sources;
        try {
            this.build = new AvelPipelineBuild(executor, ChaosGpuPipelineDescriptor.compute(LABEL, ChaosGpuShaderSource.raw(LABEL, AvelShaderResources.load(COMPUTE_SHADER))));
        } catch (RuntimeException exception) {
            Avel.LOGGER.warn("The scene depth merge shader failed to compile", exception);
        }
    }

    /** Geometry source depths of the frame, which live outside the graph. */
    public interface Sources {
        /** Returns the near and far plane of the source drawn into the scene this frame, or null when none drew. */
        float @Nullable [] sceneDepthRange();

        /** Returns the depth of every geometry the drawn source drew. */
        ChaosGpuTexture geometryDepth();

        /** Returns the depth of the opaque geometry the drawn source drew. */
        ChaosGpuTexture geometryOpaqueDepth();
    }

    /**
     * Reads the scene depths the graph has; a missing one merges from the main depth. Writes the copies every frame,
     * unmerged when no geometry source drew, since readers sample them in place of the scene depths. The node exists
     * only where compute shaders and image load/store do.
     */
    @Override
    public void run(AvelEffectContext context) {
        if (this.computePipeline == null) return;
        ChaosGpuTexture mainDepth = context.texture(AvelBuiltinGraph.access(context, AvelHostGraphIds.MAIN_DEPTH));
        for (int index = 0; index < SCENE_DEPTH_COUNT; index++) {
            int access = AvelBuiltinGraph.access(context, SCENE_DEPTHS.get(index));
            this.depths[index] = access >= 0 ? context.texture(access) : mainDepth;
            this.merged[index] = context.texture(AvelBuiltinGraph.access(context, AvelBuiltinGraph.MERGED_DEPTHS.get(index)));
        }
        float[] geometryDepthRange = this.sources.sceneDepthRange();
        boolean writesWithoutHand = AvelBuiltinGraph.access(context, AvelHostGraphIds.DEPTH_WITHOUT_HAND) >= 0;
        if (geometryDepthRange == null) {
            mergeInCompute(this.depths, null, null, writesWithoutHand, this.merged);
            return;
        }
        this.standardUniforms.writeSceneDepthUniforms(this.uniformBlocks.frame(), geometryDepthRange, this.sceneReach.getAsInt());
        mergeInCompute(this.depths, this.sources.geometryDepth(), this.sources.geometryOpaqueDepth(), writesWithoutHand, this.merged);
    }

    /** Null geometry depths copy the scene depths unchanged. */
    private void mergeInCompute(ChaosGpuTexture[] depths, @Nullable ChaosGpuTexture geometryDepth, @Nullable ChaosGpuTexture geometryOpaqueDepth, boolean writesWithoutHand, ChaosGpuTexture[] merged) {
        ChaosGpuPipeline pipeline = this.computePipeline;
        ChaosGpuComputePass pass = this.executor.beginComputePass(LABEL);
        try {
            pass.setPipeline(pipeline);
            this.bindings.clear();
            for (int index = 0; index < SCENE_DEPTH_COUNT; index++) {
                this.bindings.texture2D(index, depths[index]).image(index, merged[index], 0, true, ChaosGpuTextureFormat.R32F);
                pass.uniformInt(pipeline.uniform("avel_mainDepth" + index), index);
            }
            pass.uniformInt(pipeline.uniform("avel_writesWithoutHand"), writesWithoutHand ? 1 : 0);
            pass.uniformInt(pipeline.uniform("avel_hasGeometry"), geometryDepth != null ? 1 : 0);
            if (geometryDepth != null) this.bindings.texture2D(GEOMETRY_UNIT, geometryDepth).texture2D(GEOMETRY_OPAQUE_UNIT, geometryOpaqueDepth);
            pass.bind(this.bindings);
            pass.uniformInt(pipeline.uniform("avel_geometryDepth"), GEOMETRY_UNIT);
            pass.uniformInt(pipeline.uniform("avel_geometryOpaqueDepth"), GEOMETRY_OPAQUE_UNIT);
            Vector4fc planes = this.standardUniforms.sceneDepthPlanes();
            pass.uniformFloat4(pipeline.uniform("avel_sceneDepthPlanes"), planes.x(), planes.y(), planes.z(), planes.w());
            int width = merged[0].width();
            int height = merged[0].height();
            pass.uniformInt2(pipeline.uniform("avel_size"), width, height);
            pass.dispatch((width + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE, (height + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE, 1);
            pass.barrier(ChaosGpuBarrier.TEXTURE_FETCH);
        } finally {
            pass.close();
        }
    }

    /** True once the shader linked or failed; a failed merge leaves the copies as they were. */
    @Override
    public boolean isReady() {
        if (this.build == null) return true;
        if (!this.build.isReady()) return false;
        AvelPipelineBuild build = this.build;
        this.build = null;
        try {
            this.computePipeline = build.finish()[0];
        } catch (RuntimeException exception) {
            Avel.LOGGER.warn("The scene depth merge shader failed to compile", exception);
        }
        return true;
    }

    @Override
    public void close() {
        if (this.computePipeline != null) {
            this.computePipeline.close();
            this.computePipeline = null;
        }
        if (this.build != null) this.build.cancel();
        this.build = null;
    }
}
