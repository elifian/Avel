package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.runtime.frame.AvelFrameState;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
//#endif
import dev.elifian.avel.common.runtime.pass.AvelAttachments;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramResources;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
//#endif
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
//#endif
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
//#endif
import org.joml.Matrix4fc;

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
    private ChaosGpuRenderTarget drawTarget;

    //#if MC >= 26.3
    //$$ public AvelGbufferBinding(AvelTargets targets, AvelFrameState frameState, AvelPassStates passStates, AvelDrawUniforms drawUniforms, AvelProgramResources resources) {
        //$$ this.targets = targets;
        //$$ this.frameState = frameState;
        //$$ this.passStates = passStates;
        //$$ this.drawUniforms = drawUniforms;
        //$$ this.resources = resources;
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

    public void bindDraw(ChaosGpuRenderPass pass, AvelProgram program, AvelProgram.Variant variant) {
        pass.setPipeline(variant.pipeline());
        int[] drawBuffers = variant.drawBuffers();
        ChaosGpuTexture depth = this.frameState.isShadowPass() ? this.targets.shadowDrawDepthTexture() : drawDepth();
        boolean writesSway = variant.writesSwayMotion() && !this.frameState.isShadowPass();
        int attachmentCount = writesSway ? drawBuffers.length + 1 : drawBuffers.length;
        ChaosGpuTexture[] colors = colorAttachments(drawBuffers, attachmentCount);
        if (writesSway) colors[drawBuffers.length] = this.targets.swayMotionTexture();
        this.drawTarget = this.targets.framebuffer(colors, depth);
        pass.setRenderTarget(this.drawTarget);
        pass.setDrawBuffers(AvelAttachments.sequential(attachmentCount));
        pass.setRenderState(this.passStates.drawState(program, variant).viewport(0, 0, depth.width(), depth.height()));
        this.resources.bind(pass, program, variant);
    }

    public ChaosGpuTexture drawDepth() {
        return this.depthOverride != null ? this.depthOverride : this.targets.depthTexture(AvelTargets.MAIN_DEPTH);
    }

    //#if MC >= 26.3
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
//$$
    //#endif
    public void overrideDepth(ChaosGpuTexture depth) {
        this.depthOverride = depth;
    }

    public void writeDrawMatrices(Matrix4fc modelView, Matrix4fc projection) {
        this.drawUniforms.writeDrawMatrices(modelView, projection);
    }

    public void unbindDraw() {
        //#if MC < 26.3
        this.passStates.restoreBlendBeforeDraw();
        this.mainTarget.restoreMainTargetBeforeHostUse(ChaosGlInterop.id(this.drawTarget));
        //#endif
    }

    private ChaosGpuTexture[] colorAttachments(int[] drawBuffers, int attachmentCount) {
        ChaosGpuTexture[] colors = AvelAttachments.reusableTextures(this.attachmentsByCount, attachmentCount);
        boolean isShadowPass = this.frameState.isShadowPass();
        for (int i = 0; i < drawBuffers.length; i++) {
            colors[i] = isShadowPass ? this.targets.shadowDrawColorTexture(drawBuffers[i]) : this.targets.colorBuffer(drawBuffers[i]).readTexture();
        }
        return colors;
    }
}
