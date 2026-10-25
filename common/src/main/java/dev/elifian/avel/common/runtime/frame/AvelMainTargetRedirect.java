//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.frame;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import net.minecraft.client.Minecraft;

public final class AvelMainTargetRedirect {
    private static AvelMainTargetRedirect pendingRestore;
    private static int pendingFramebuffer;
    private final AvelTargets targets;
    private final AvelFrameState frameState;

    public AvelMainTargetRedirect(AvelTargets targets, AvelFrameState frameState) {
        this.targets = targets;
        this.frameState = frameState;
    }

    public boolean redirectToGbuffers() {
        if (!this.frameState.isDrawingGbuffers()) return false;
        ChaosGpuTexture depth = this.targets.depthTexture(0);
        int gbuffers = ChaosGlInterop.id(this.targets.framebuffer(this.targets.colorBuffer(0).readTexture(), depth));
        ChaosGlInterop.bindFramebuffer(gbuffers);
        RenderSystem.viewport(0, 0, depth.width(), depth.height());
        return true;
    }

    public void restoreMainTarget() {
        pendingRestore = null;
        if (!redirectToGbuffers()) Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    public void restoreMainTargetBeforeHostUse(int leftFramebuffer) {
        if (!this.frameState.isDrawingGbuffers()) {
            restoreMainTarget();
            return;
        }
        pendingRestore = this;
        pendingFramebuffer = leftFramebuffer;
    }

    public static void restorePendingMainTarget() {
        AvelMainTargetRedirect redirect = pendingRestore;
        if (redirect != null) redirect.restoreMainTarget();
    }

    public static void onFramebufferBound(int framebuffer) {
        if (framebuffer != pendingFramebuffer) pendingRestore = null;
    }
}
