package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelPlanState;
import dev.elifian.avel.common.runtime.graph.AvelFrameResources;
import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/**
 * Uniform buffer of a native pack's live options, filled from the live parameters of the plan the frame runs, so an edit
 * that blends a parameter reaches the shaders without a rebuild. Render thread only.
 */
public final class AvelLiveOptions implements AutoCloseable {
    private static final int OPTION_BYTES = 4;
    private static final int BLOCK_ALIGNMENT = 16;

    private final ChaosGpuExecutor executor;
    private final List<Option> options;
    private final AvelHostBlock block;
    private final ChaosGpuBuffer buffer;
    private final ByteBuffer values;
    private boolean isUploaded;

    public AvelLiveOptions(ChaosGpuExecutor executor, List<Option> options) {
        this.executor = executor;
        this.options = List.copyOf(options);
        this.block = AvelHostBlock.liveOptions(this.options);
        int size = Math.max(BLOCK_ALIGNMENT, (this.options.size() * OPTION_BYTES + BLOCK_ALIGNMENT - 1) / BLOCK_ALIGNMENT * BLOCK_ALIGNMENT);
        this.values = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
        this.buffer = executor.createBuffer("avel options", size, ChaosGpuBufferUsage.DYNAMIC);
    }

    public AvelHostBlock block() {
        return this.block;
    }

    public void addTo(AvelFrameResources resources) {
        resources.addFixed(this.block.name(), this.buffer);
    }

    /** Uploads the parameter values of this frame when one changed; call before the frame's first program runs. */
    public void upload(AvelFramePlan plan, AvelPlanState state) {
        boolean hasChanges = !this.isUploaded;
        for (int i = 0; i < this.options.size(); i++) {
            Option option = this.options.get(i);
            float value = state.parameter(plan.parameterIndex(option.id().name()));
            int bits = option.type().equals(AvelShaderType.FLOAT) ? Float.floatToRawIntBits(value) : Math.round(value);
            if (this.values.getInt(i * OPTION_BYTES) == bits) continue;
            this.values.putInt(i * OPTION_BYTES, bits);
            hasChanges = true;
        }
        if (!hasChanges) return;
        this.executor.writeBuffer(this.buffer, 0, this.values);
        this.values.clear();
        this.isUploaded = true;
    }

    @Override
    public void close() {
        this.buffer.close();
    }
}
