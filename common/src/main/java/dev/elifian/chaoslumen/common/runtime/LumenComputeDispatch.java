package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslumen.common.pack.properties.LumenProgramDirectives;
import dev.elifian.chaoslumen.common.runtime.texture.LumenTargets;

final class LumenComputeDispatch {
    private static final int AFTER_COMPUTE_BARRIERS = ChaosGpuBarrier.SHADER_IMAGE_ACCESS
            | ChaosGpuBarrier.TEXTURE_FETCH | ChaosGpuBarrier.SHADER_STORAGE | ChaosGpuBarrier.TEXTURE_UPDATE;
    private static final float FULL_RENDER_SIZE = 1.0f;

    private final ChaosGpuExecutor executor;
    private final LumenTargets targets;
    private final LumenProgramResources resources;

    LumenComputeDispatch(ChaosGpuExecutor executor, LumenTargets targets, LumenProgramResources resources) {
        this.executor = executor;
        this.targets = targets;
        this.resources = resources;
    }

    void dispatchPackProgram(LumenProgram program) {
        LumenProgram.Variant variant = program.computeVariant();
        if (variant.isFailed()) {
            return;
        }
        dispatch(program, variant, packWorkGroups(program.source().directives()));
    }

    void dispatchPerPixel(LumenProgram program, int localSizeX, int localSizeY) {
        WorkGroups groups = new WorkGroups(groupsCovering(this.targets.width(), localSizeX),
                groupsCovering(this.targets.height(), localSizeY), 1);
        dispatch(program, program.computeVariant(), groups);
    }

    void dispatchFixed(LumenProgram program, int[] workGroups) {
        dispatch(program, program.computeVariant(), new WorkGroups(workGroups[0], workGroups[1], workGroups[2]));
    }

    private void dispatch(LumenProgram program, LumenProgram.Variant variant, WorkGroups groups) {
        ChaosGpuComputePass pass = this.executor.beginComputePass(program.stem());
        try {
            pass.setPipeline(variant.pipeline());
            this.resources.bind(pass, program, variant);
            pass.dispatch(groups.x(), groups.y(), groups.z());
        } finally {
            pass.close();
        }
        this.executor.barrier(AFTER_COMPUTE_BARRIERS);
    }

    private WorkGroups packWorkGroups(LumenProgramDirectives directives) {
        int[] fixedGroups = directives.workGroups();
        if (fixedGroups != null && fixedGroups.length > 0) {
            return new WorkGroups(atLeastOne(fixedGroups, 0), atLeastOne(fixedGroups, 1), atLeastOne(fixedGroups, 2));
        }
        int[] localSize = directives.localSize();
        float[] renderFraction = directives.workGroupsRender();
        int coveredWidth = Math.max(1, (int) Math.ceil(this.targets.width() * fractionOrFull(renderFraction, 0)));
        int coveredHeight = Math.max(1, (int) Math.ceil(this.targets.height() * fractionOrFull(renderFraction, 1)));
        return new WorkGroups(groupsCovering(coveredWidth, atLeastOne(localSize, 0)),
                groupsCovering(coveredHeight, atLeastOne(localSize, 1)), 1);
    }

    private static int atLeastOne(int[] values, int index) {
        return values != null && values.length > index ? Math.max(1, values[index]) : 1;
    }

    private static float fractionOrFull(float[] fractions, int index) {
        return fractions != null && fractions.length > index ? fractions[index] : FULL_RENDER_SIZE;
    }

    private static int groupsCovering(int texels, int groupSize) {
        return (texels + groupSize - 1) / groupSize;
    }

    private record WorkGroups(int x, int y, int z) {
    }
}
