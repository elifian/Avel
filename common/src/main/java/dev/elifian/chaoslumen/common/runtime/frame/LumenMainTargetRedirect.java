package dev.elifian.chaoslumen.common.runtime.frame;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public final class LumenMainTargetRedirect {
    private final LumenTargets targets;
    private final LumenFrameState frameState;

    public LumenMainTargetRedirect(LumenTargets targets, LumenFrameState frameState) {
        this.targets = targets;
        this.frameState = frameState;
    }

    public boolean redirectToGbuffers() {
        if (!this.frameState.isDrawingGbuffers()) {
            return false;
        }
        ChaosGpuTexture depth = this.targets.depthTexture(0);
        int gbuffers = ChaosGlInterop.id(this.targets.framebuffer(this.targets.colorBuffer(0).readTexture(), depth));
        if (GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != gbuffers
                || GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) != gbuffers) {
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
