package dev.elifian.avel.common.runtime.feature.colorblindness;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.runtime.feature.AvelFeaturePipelines;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

public final class AvelColorStimulus {
    private static final String SHADER = "runtime/color/stimulus.fsh";
    private static final String LABEL = "avel color stimulus";
    private static final int MODE_RING = 0;
    private static final int MODE_MOSAIC = 1;
    private static final float[] NO_TARGET = {0.0f, 0.0f, 0.0f};

    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final ChaosGpuRenderState state = ChaosGpuRenderState.create()
            .colorWrite(true)
            .depthTest(ChaosGpuCompare.ALWAYS)
            .cullMode(ChaosGpuRenderState.CullMode.NONE)
            .blend(ChaosGpuBlend.OFF);
    private final ChaosGpuRenderState hostViewport = ChaosGpuRenderState.create().noScissor();
    private ChaosGpuExecutor executor;
    private @Nullable AvelPipelineBuild build;
    private ChaosGpuPipeline pipeline;
    private boolean hasFailed;

    public void drawRing(Viewport viewport, Ring ring, int noiseSeed) {
        ChaosGpuRenderPass pass = this.begin(viewport);
        if (pass == null) return;
        try {
            float[] target = ring.target();
            pass.uniformInt(this.pipeline.uniform("stimulusMode"), MODE_RING);
            pass.uniformInt(this.pipeline.uniform("stimulusSeed"), ring.layoutSeed());
            pass.uniformInt(this.pipeline.uniform("stimulusNoiseSeed"), noiseSeed);
            pass.uniformFloat(this.pipeline.uniform("stimulusNoise"), ring.noise());
            pass.uniformFloat3(this.pipeline.uniform("stimulusBackground"), ring.background()[0], ring.background()[1], ring.background()[2]);
            pass.uniformFloat3(this.pipeline.uniform("stimulusTarget"), target[0], target[1], target[2]);
            pass.uniformFloat(this.pipeline.uniform("stimulusGap"), ring.gapAngle());
            pass.drawFullscreen();
        } finally {
            this.end(pass);
        }
    }

    public void drawMosaic(Viewport viewport, int seed, float[] simulation) {
        ChaosGpuRenderPass pass = this.begin(viewport);
        if (pass == null) return;
        try {
            pass.uniformInt(this.pipeline.uniform("stimulusMode"), MODE_MOSAIC);
            pass.uniformInt(this.pipeline.uniform("stimulusSeed"), seed);
            pass.uniformInt(this.pipeline.uniform("stimulusNoiseSeed"), seed);
            pass.uniformFloat3(this.pipeline.uniform("stimulusTarget"), NO_TARGET[0], NO_TARGET[1], NO_TARGET[2]);
            pass.uniformFloat3(this.pipeline.uniform("stimulusSimulationRow0"), simulation[0], simulation[1], simulation[2]);
            pass.uniformFloat3(this.pipeline.uniform("stimulusSimulationRow1"), simulation[3], simulation[4], simulation[5]);
            pass.uniformFloat3(this.pipeline.uniform("stimulusSimulationRow2"), simulation[6], simulation[7], simulation[8]);
            pass.drawFullscreen();
        } finally {
            this.end(pass);
        }
    }

    private ChaosGpuRenderPass begin(Viewport viewport) {
        ChaosGpuExecutor current = ChaosGpu.executor();
        if (current != this.executor) {
            this.executor = current;
            this.build = null;
            this.pipeline = null;
            this.hasFailed = false;
        }
        if (this.pipeline == null && !this.hasFailed) takePipeline();
        if (this.pipeline == null) return null;
        this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(LABEL);
        //#if MC < 26.3
        pass.retainRenderTarget();
        //#endif
        pass.setPipeline(this.pipeline);
        pass.setRenderTarget(this.executor.mainRenderTarget());
        pass.setRenderState(this.state.viewport(viewport.x(), viewport.y(), viewport.width(), viewport.height()).scissor(viewport.x(), viewport.y(), viewport.width(), viewport.height()));
        pass.uniformFloat4(this.pipeline.uniform("stimulusViewport"), viewport.x(), viewport.y(), viewport.width(), viewport.height());
        return pass;
    }

    private void takePipeline() {
        if (this.build == null) this.build = new AvelPipelineBuild(this.executor, AvelFeaturePipelines.pipeline(LABEL, SHADER));
        if (!this.build.isReady()) return;
        ChaosGpuPipeline[] built = AvelFeaturePipelines.finish(this.build, LABEL);
        this.build = null;
        this.hasFailed = built == null;
        if (built != null) this.pipeline = built[0];
    }

    private void end(ChaosGpuRenderPass pass) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        pass.setRenderState(this.hostViewport.viewport(0, 0, main.width, main.height));
        pass.close();
        this.executor.restoreHostState(this.hostState);
    }

    public record Viewport(int x, int y, int width, int height) {
    }

    public record Ring(int layoutSeed, float[] background, float[] target, float gapAngle, float noise) {
    }
}
