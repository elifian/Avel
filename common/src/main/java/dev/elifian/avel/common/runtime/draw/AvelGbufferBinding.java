package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.pass.AvelAttachments;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramResources;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import org.joml.Matrix4fc;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
//#endif
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
//#endif

public final class AvelGbufferBinding {

    private final AvelTargets targets;
    private final AvelFrameState frameState;
    private final AvelPassStates passStates;
    private final AvelDrawUniforms drawUniforms;
    //#if MC < 26.3
    private final AvelMainTargetRedirect mainTarget;
    //#endif
    private final AvelProgramResources resources;
    private final ChaosGpuTexture[][] attachmentsByCount = AvelAttachments.reusableTextureArrays();
    private ChaosGpuTexture depthOverride;

    public void bindDraw(ChaosGpuRenderPass pass, AvelProgram program, AvelProgram.Variant variant) {
        pass.setPipeline(variant.pipeline());
        int[] drawBuffers = variant.drawBuffers();
        ChaosGpuTexture depth = this.frameState.isShadowPass() ? this.targets.shadowDrawDepthTexture() : drawDepth();
        boolean writesSway = variant.writesSwayMotion() && !this.frameState.isShadowPass();
        int attachmentCount = writesSway ? drawBuffers.length + 1 : drawBuffers.length;
        ChaosGpuTexture[] colors = colorAttachments(drawBuffers, attachmentCount);
        if (writesSway) colors[drawBuffers.length] = this.targets.swayMotionTexture();
        pass.setRenderTarget(this.targets.framebuffer(colors, depth));
        pass.setDrawBuffers(AvelAttachments.sequential(attachmentCount));
        int[] region = this.frameState.isShadowPass() ? null : this.frameState.regionRect();
        ChaosGpuRenderState state = this.passStates.drawState(program, variant);
        pass.setRenderState(region == null ? state.viewport(0, 0, depth.width(), depth.height()) : state.viewport(region[0], region[1], region[2], region[3]));
        this.resources.bind(pass, program, variant);
    }

    public ChaosGpuTexture drawDepth() {
        return this.depthOverride != null ? this.depthOverride : this.targets.depthTexture(AvelTargets.MAIN_DEPTH);
    }

    public void overrideDepth(ChaosGpuTexture depth) {
        this.depthOverride = depth;
    }

    public void writeDrawMatrices(Matrix4fc modelView, Matrix4fc projection) {
        this.drawUniforms.writeDrawMatrices(modelView, projection);
    }

    private ChaosGpuTexture[] colorAttachments(int[] drawBuffers, int attachmentCount) {
        ChaosGpuTexture[] colors = AvelAttachments.reusableTextures(this.attachmentsByCount, attachmentCount);
        boolean isShadowPass = this.frameState.isShadowPass();
        for (int i = 0; i < drawBuffers.length; i++) {
            colors[i] = isShadowPass ? this.targets.shadowDrawColorTexture(drawBuffers[i]) : this.targets.colorBuffer(drawBuffers[i]).readTexture();
        }
        return colors;
    }

//#if MC < 26.3
    public void unbindDraw() {
        this.passStates.restoreBlendBeforeDraw();
        this.mainTarget.restoreMainTargetBeforeHostUse();
    }
//#else
    //$$ public void unbindDraw() {
    //$$ }
//#endif

    //#if MC >= 26.3
    //$$ public AvelGbufferBinding(AvelTargets targets, AvelFrameState frameState, AvelPassStates passStates, AvelDrawUniforms drawUniforms, AvelProgramResources resources) {
        //$$ this.targets = targets;
        //$$ this.frameState = frameState;
        //$$ this.passStates = passStates;
        //$$ this.drawUniforms = drawUniforms;
        //$$ this.resources = resources;
    //$$ }
//$$
    //$$ public void bindHostDraw(ChaosGpuRenderPass pass, AvelProgram program, AvelProgram.Variant variant, ChaosGpuBlend hostBlend, ChaosGpuRenderState geometryState) {
        //$$ this.passStates.hostBlend(hostBlend);
        //$$ bindDraw(pass, program, variant);
        //$$ this.passStates.hostBlend(ChaosGpuBlend.OFF);
        //$$ pass.setRenderState(geometryState);
    //$$ }
//$$
    //$$ public void bindTerrainDraw(ChaosGpuRenderPass pass, AvelProgram program, AvelProgram.Variant variant, ChaosGpuBlend hostBlend, ChaosGpuRenderState geometryState) {
        //$$ bindHostDraw(pass, program, variant, hostBlend, geometryState);
        //$$ this.drawUniforms.writeTerrainDraw(hostBlend);
    //$$ }
    //#else
    public AvelGbufferBinding(AvelTargets targets, AvelFrameState frameState, AvelPassStates passStates, AvelDrawUniforms drawUniforms, AvelMainTargetRedirect mainTarget, AvelProgramResources resources) {
        this.targets = targets;
        this.frameState = frameState;
        this.passStates = passStates;
        this.drawUniforms = drawUniforms;
        this.mainTarget = mainTarget;
        this.resources = resources;
    }
    //#endif
}
