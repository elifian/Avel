package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslumen.common.runtime.texture.LumenTargets;
import org.joml.Matrix4fc;

final class LumenGbufferBinding {
    private static final int MAIN_DEPTH = 0;

    private final LumenTargets targets;
    private final LumenFrameState frameState;
    private final LumenPassStates passStates;
    private final LumenDrawUniforms drawUniforms;
    private final LumenMainTargetRedirect mainTarget;
    private final LumenProgramResources resources;
    private final ChaosGpuTexture[][] attachmentsByCount = LumenAttachments.reusableTextureArrays();

    private boolean useDistantDepth;
    LumenGbufferBinding(LumenTargets targets, LumenFrameState frameState, LumenPassStates passStates,
            LumenDrawUniforms drawUniforms, LumenMainTargetRedirect mainTarget, LumenProgramResources resources) {
        this.targets = targets;
        this.frameState = frameState;
        this.passStates = passStates;
        this.drawUniforms = drawUniforms;
        this.mainTarget = mainTarget;
        this.resources = resources;
    }

    void bindDraw(ChaosGpuRenderPass pass, LumenProgram program, LumenProgram.Variant variant) {
        pass.setPipeline(variant.pipeline());
        int[] drawBuffers = variant.drawBuffers();
        ChaosGpuTexture depth = this.frameState.isShadowPass() ? this.targets.shadowDepthTexture(MAIN_DEPTH)
                : this.useDistantDepth ? this.targets.distantDepthTexture(MAIN_DEPTH)
                        : this.targets.depthTexture(MAIN_DEPTH);
        boolean writesSway = variant.writesSwayMotion() && !this.frameState.isShadowPass();
        int attachmentCount = writesSway ? drawBuffers.length + 1 : drawBuffers.length;
        ChaosGpuTexture[] colors = colorAttachments(drawBuffers, attachmentCount);
        if (writesSway) {
            colors[drawBuffers.length] = this.targets.swayMotionTexture();
        }
        pass.setRenderTarget(this.targets.framebuffer(colors, depth));
        pass.setDrawBuffers(LumenAttachments.sequential(attachmentCount));
        pass.setRenderState(this.passStates.drawState(program, variant).viewport(0, 0, depth.width(), depth.height()));
        this.resources.bind(pass, program, variant);
    }

    void writeDrawMatrices(Matrix4fc modelView, Matrix4fc projection) {
        this.drawUniforms.writeDrawMatrices(modelView, projection);
    }
    void useDistantDepth(boolean value) {
        this.useDistantDepth = value;
    }


    void unbindDraw() {
        this.passStates.restoreBlendBeforeDraw();
        this.mainTarget.restoreMainTarget();
    }

    private ChaosGpuTexture[] colorAttachments(int[] drawBuffers, int attachmentCount) {
        ChaosGpuTexture[] colors = LumenAttachments.reusableTextures(this.attachmentsByCount, attachmentCount);
        boolean isShadowPass = this.frameState.isShadowPass();
        for (int i = 0; i < drawBuffers.length; i++) {
            colors[i] = isShadowPass ? this.targets.shadowColorTexture(drawBuffers[i])
                    : this.targets.colorBuffer(drawBuffers[i]).readTexture();
        }
        return colors;
    }
}
