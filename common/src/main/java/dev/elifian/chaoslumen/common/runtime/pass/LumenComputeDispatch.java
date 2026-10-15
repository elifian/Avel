package dev.elifian.chaoslumen.common.runtime.pass;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramResources;
import dev.elifian.chaoslumen.common.runtime.texture.LumenStorageBuffers;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import java.util.function.Consumer;

public final class LumenComputeDispatch {
    private static final int AFTER_COMPUTE_BARRIERS = ChaosGpuBarrier.SHADER_IMAGE_ACCESS
            | ChaosGpuBarrier.TEXTURE_FETCH | ChaosGpuBarrier.SHADER_STORAGE | ChaosGpuBarrier.TEXTURE_UPDATE
            | ChaosGpuBarrier.COMMAND;
    private static final float FULL_RENDER_SIZE = 1.0f;

    private final ChaosGpuExecutor executor;
    private final LumenTargets targets;
    private final LumenProgramResources resources;
    private final LumenPassDirectives passDirectives;
    private final LumenStorageBuffers storageBuffers;

    LumenComputeDispatch(ChaosGpuExecutor executor, LumenTargets targets, LumenProgramResources resources,
            LumenPassDirectives passDirectives, LumenStorageBuffers storageBuffers) {
        this.executor = executor;
        this.targets = targets;
        this.resources = resources;
        this.passDirectives = passDirectives;
        this.storageBuffers = storageBuffers;
    }

    void dispatchPackProgram(LumenProgram program) {
        dispatchPackProgram(program, this.targets.width(), this.targets.height());
    }

    void dispatchShadowProgram(LumenProgram program) {
        int resolution = this.targets.shadowMapResolution();
        dispatchPackProgram(program, resolution, resolution);
    }

    private void dispatchPackProgram(LumenProgram program, int width, int height) {
        LumenProgram.Variant variant = program.computeVariant();
        if (variant.isFailed()) {
            return;
        }
        ChaosGpuBuffer indirectBuffer = indirectBuffer(program);
        if (indirectBuffer == null) {
            dispatch(program, variant, packWorkGroups(program.source().directives(), width, height));
            return;
        }
        long offset = this.passDirectives.indirectDispatch(program.stem()).offset();
        run(program, variant, pass -> pass.dispatchIndirect(indirectBuffer, offset));
    }

    private ChaosGpuBuffer indirectBuffer(LumenProgram program) {
        LumenPassDirectives.IndirectDispatch indirect = this.passDirectives.indirectDispatch(program.stem());
        if (indirect == null || this.storageBuffers == null) {
            return null;
        }
        return this.storageBuffers.buffer(indirect.buffer());
    }

    public void dispatchPerPixel(LumenProgram program, int localSizeX, int localSizeY) {
        WorkGroups groups = new WorkGroups(groupsCovering(this.targets.width(), localSizeX),
                groupsCovering(this.targets.height(), localSizeY), 1);
        dispatch(program, program.computeVariant(), groups);
    }

    public void dispatchFixed(LumenProgram program, int[] workGroups) {
        dispatch(program, program.computeVariant(), new WorkGroups(workGroups[0], workGroups[1], workGroups[2]));
    }

    private void dispatch(LumenProgram program, LumenProgram.Variant variant, WorkGroups groups) {
        run(program, variant, pass -> pass.dispatch(groups.x(), groups.y(), groups.z()));
    }

    private void run(LumenProgram program, LumenProgram.Variant variant, Consumer<ChaosGpuComputePass> command) {
        boolean isAsync = program.source().directives().runsAsync() && this.resources.bindsOnlyImages(program,
                variant);
        ChaosGpuComputePass pass = this.executor.beginComputePass(program.stem());
        try {
            if (isAsync) {
                pass.async();
                pass.setPipeline(variant.pipeline());
                this.resources.bindForAsync(pass, program, variant);
            } else {
                pass.setPipeline(variant.pipeline());
                this.resources.bind(pass, program, variant);
            }
            command.accept(pass);
        } finally {
            pass.close();
        }
        this.executor.barrier(AFTER_COMPUTE_BARRIERS);
        if (isAsync) {
            this.executor.flushCompute();
        }
    }

    private static WorkGroups packWorkGroups(LumenProgramDirectives directives, int width, int height) {
        int[] fixedGroups = directives.workGroups();
        if (fixedGroups != null && fixedGroups.length > 0) {
            return new WorkGroups(atLeastOne(fixedGroups, 0), atLeastOne(fixedGroups, 1), atLeastOne(fixedGroups, 2));
        }
        int[] localSize = directives.localSize();
        float[] renderFraction = directives.workGroupsRender();
        int coveredWidth = Math.max(1, (int) Math.ceil(width * fractionOrFull(renderFraction, 0)));
        int coveredHeight = Math.max(1, (int) Math.ceil(height * fractionOrFull(renderFraction, 1)));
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
