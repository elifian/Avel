//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.frame;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public final class AvelMainTargetRedirect {
    private final AvelTargets targets;
    private final AvelFrameState frameState;

    public AvelMainTargetRedirect(AvelTargets targets, AvelFrameState frameState) {
        this.targets = targets;
        this.frameState = frameState;
    }

    public boolean redirectToGbuffers() {
        if (!this.frameState.isDrawingGbuffers()) {
            return false;
        }
        ChaosGpuTexture depth = this.targets.depthTexture(0);
        int gbuffers = ChaosGlInterop.id(this.targets.framebuffer(this.targets.colorBuffer(0).readTexture(), depth));
        if (GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != gbuffers || GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) != gbuffers) {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, gbuffers);
        }
        RenderSystem.viewport(0, 0, depth.width(), depth.height());
        return true;
    }

    public void restoreMainTarget() {
        if (!redirectToGbuffers()) {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }
}
