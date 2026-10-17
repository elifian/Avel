package dev.elifian.avel.common.runtime.draw;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
import dev.elifian.avel.common.runtime.pass.AvelAttachments;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramResources;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import org.joml.Matrix4fc;

public final class AvelGbufferBinding {

    private final AvelTargets targets;
    private final AvelFrameState frameState;
    private final AvelPassStates passStates;
    private final AvelDrawUniforms drawUniforms;
    private final AvelMainTargetRedirect mainTarget;
    private final AvelProgramResources resources;
    private final ChaosGpuTexture[][] attachmentsByCount = AvelAttachments.reusableTextureArrays();
    private ChaosGpuTexture depthOverride;

    public AvelGbufferBinding(AvelTargets targets, AvelFrameState frameState, AvelPassStates passStates,
            AvelDrawUniforms drawUniforms, AvelMainTargetRedirect mainTarget, AvelProgramResources resources) {
        this.targets = targets;
        this.frameState = frameState;
        this.passStates = passStates;
        this.drawUniforms = drawUniforms;
        this.mainTarget = mainTarget;
        this.resources = resources;
    }

    public void bindDraw(ChaosGpuRenderPass pass, AvelProgram program, AvelProgram.Variant variant) {
        pass.setPipeline(variant.pipeline());
        int[] drawBuffers = variant.drawBuffers();
        ChaosGpuTexture depth = this.frameState.isShadowPass()
                ? this.targets.shadowDepthTexture(AvelTargets.MAIN_DEPTH)
                : this.depthOverride != null ? this.depthOverride : this.targets.depthTexture(AvelTargets.MAIN_DEPTH);
        boolean writesSway = variant.writesSwayMotion() && !this.frameState.isShadowPass();
        int attachmentCount = writesSway ? drawBuffers.length + 1 : drawBuffers.length;
        ChaosGpuTexture[] colors = colorAttachments(drawBuffers, attachmentCount);
        if (writesSway) {
            colors[drawBuffers.length] = this.targets.swayMotionTexture();
        }
        pass.setRenderTarget(this.targets.framebuffer(colors, depth));
        pass.setDrawBuffers(AvelAttachments.sequential(attachmentCount));
        pass.setRenderState(this.passStates.drawState(program, variant).viewport(0, 0, depth.width(), depth.height()));
        this.resources.bind(pass, program, variant);
    }

    public void overrideDepth(ChaosGpuTexture depth) {
        this.depthOverride = depth;
    }

    public void writeDrawMatrices(Matrix4fc modelView, Matrix4fc projection) {
        this.drawUniforms.writeDrawMatrices(modelView, projection);
    }

    public void unbindDraw() {
        this.passStates.restoreBlendBeforeDraw();
        this.mainTarget.restoreMainTarget();
    }

    private ChaosGpuTexture[] colorAttachments(int[] drawBuffers, int attachmentCount) {
        ChaosGpuTexture[] colors = AvelAttachments.reusableTextures(this.attachmentsByCount, attachmentCount);
        boolean isShadowPass = this.frameState.isShadowPass();
        for (int i = 0; i < drawBuffers.length; i++) {
            colors[i] = isShadowPass ? this.targets.shadowColorTexture(drawBuffers[i])
                    : this.targets.colorBuffer(drawBuffers[i]).readTexture();
        }
        return colors;
    }
}
