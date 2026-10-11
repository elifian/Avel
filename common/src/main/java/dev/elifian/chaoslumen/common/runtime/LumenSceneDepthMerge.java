package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.runtime.texture.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenStandardUniforms;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.IntSupplier;

final class LumenSceneDepthMerge {
    private static final String SHADER = "runtime/scene_depth_merge.fsh";
    private static final String LABEL = "lumen scene depth merge";

    private final LumenProgramLibrary library;
    private final LumenFullscreenPass fullscreenPass;
    private final LumenStandardUniforms standardUniforms;
    private final LumenUniformBlocks uniformBlocks;
    private final LumenDrawUniforms drawUniforms;
    private final LumenTargets targets;
    private final IntSupplier sceneReach;
    private LumenProgram program;

    LumenSceneDepthMerge(LumenProgramLibrary library, LumenFullscreenPass fullscreenPass,
            LumenStandardUniforms standardUniforms, LumenUniformBlocks uniformBlocks, LumenDrawUniforms drawUniforms,
            LumenTargets targets, IntSupplier sceneReach) {
        this.library = library;
        this.fullscreenPass = fullscreenPass;
        this.standardUniforms = standardUniforms;
        this.uniformBlocks = uniformBlocks;
        this.drawUniforms = drawUniforms;
        this.targets = targets;
        this.sceneReach = sceneReach;
    }

    void merge() {
        float[] geometryDepthRange = this.targets.sceneGeometryDepthRange();
        if (geometryDepthRange == null) {
            return;
        }
        for (int index = 1; index < LumenTargets.SCENE_DEPTH_COUNT; index++) {
            this.targets.markDepthSampled(index);
        }
        LumenProgram mergeProgram = program();
        if (mergeProgram == null) {
            return;
        }
        LumenProgram.Variant variant = mergeProgram.drawVariant(LumenVertexLayouts.fullscreen());
        if (variant.isFailed()) {
            return;
        }
        this.standardUniforms.writeSceneDepthUniforms(this.uniformBlocks.frame(), geometryDepthRange,
                this.sceneReach.getAsInt());
        this.drawUniforms.writeFullscreenMatrices();
        this.fullscreenPass.renderToTextures(mergeProgram, variant, this.targets.sceneDepthMergeTargets(), LABEL);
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
