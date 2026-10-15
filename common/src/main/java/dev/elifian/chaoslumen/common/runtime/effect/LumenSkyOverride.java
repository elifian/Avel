package dev.elifian.chaoslumen.common.runtime.effect;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslumen.common.runtime.frame.LumenMainTargetRedirect;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import org.lwjgl.opengl.GL30;

public final class LumenSkyOverride {
    private static final String TEXTURE_LABEL = "lumen_skyOverride";
    private static final int SINGLE_MIP_LEVEL = 1;
    private static final int COLOR_ATTACHMENT = 0;
    private static final int NO_TEXTURE = 0;

    private final ChaosGpuExecutor executor;
    private final LumenTargets targets;
    private final LumenMainTargetRedirect mainTarget;
    private final ChaosGpuHostState hostStateBeforeClear = new ChaosGpuHostState();
    private ChaosGpuTexture texture;
    private boolean isUsedThisFrame;
    private boolean isBound;

    public LumenSkyOverride(ChaosGpuExecutor executor, LumenTargets targets, LumenMainTargetRedirect mainTarget) {
        this.executor = executor;
        this.targets = targets;
        this.mainTarget = mainTarget;
    }

    public void resetForFrame() {
        this.isUsedThisFrame = false;
        this.isBound = false;
    }

    public boolean isBound() {
        return this.isBound;
    }

    public boolean isUsedThisFrame() {
        return this.isUsedThisFrame;
    }

    public void bind() {
        bindWithAlphaWrites(true);
    }

    public void bindForAdditiveSprites() {
        bindWithAlphaWrites(false);
    }

    public void unbindIfBound() {
        if (this.isBound) {
            this.isBound = false;
            RenderSystem.colorMask(true, true, true, true);
            this.mainTarget.restoreMainTarget();
        }
    }

    public ChaosGpuTexture sampledTexture() {
        return this.isUsedThisFrame ? this.texture : this.targets.blackTexture();
    }

    public int glTextureIdOrZero() {
        return this.isUsedThisFrame ? ChaosGlInterop.id(this.texture) : NO_TEXTURE;
    }

    public void close() {
        if (this.texture != null) {
            this.texture.close();
            this.texture = null;
        }
    }

    private void bindWithAlphaWrites(boolean shouldWriteAlpha) {
        int width = this.targets.width();
        int height = this.targets.height();
        ensureTextureSize(width, height);
        ChaosGpuRenderTarget framebuffer = this.targets.framebuffer(this.texture, null);
        if (!this.isUsedThisFrame) {
            this.isUsedThisFrame = true;
            clear(framebuffer);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, ChaosGlInterop.id(framebuffer));
        RenderSystem.viewport(0, 0, width, height);
        RenderSystem.colorMask(true, true, true, shouldWriteAlpha);
        this.isBound = true;
    }

    private void ensureTextureSize(int width, int height) {
        if (this.texture != null && this.texture.width() == width && this.texture.height() == height) {
            return;
        }
        close();
        this.texture = this.executor.createTexture2D(TEXTURE_LABEL, ChaosGpuTextureFormat.RGBA8, width, height,
                SINGLE_MIP_LEVEL);
        this.executor.setSampler(this.texture, ChaosGpuSampler.LINEAR_CLAMP);
    }

    private void clear(ChaosGpuRenderTarget framebuffer) {
        this.executor.captureHostState(this.hostStateBeforeClear, ChaosGpuHostState.ALL);
        try {
            this.executor.clearRenderTarget(framebuffer, COLOR_ATTACHMENT, 0.0f, 0.0f, 0.0f, 0.0f);
        } finally {
            this.executor.restoreHostState(this.hostStateBeforeClear);
        }
    }
}
