package dev.elifian.chaoslumen.common.runtime.effect;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import net.minecraft.client.Minecraft;

public final class LumenScreenCopy {
    private static final String TEXTURE_LABEL = "lumen_screen";
    private static final int SINGLE_MIP_LEVEL = 1;
    private static final int COLOR_ATTACHMENT = 0;
    private static final boolean IS_LINEAR_FILTERED = false;

    private final ChaosGpuExecutor executor;
    private final LumenTargets targets;
    private ChaosGpuTexture texture;
    private boolean isSampled;

    public LumenScreenCopy(ChaosGpuExecutor executor, LumenTargets targets) {
        this.executor = executor;
        this.targets = targets;
    }

    public void copyMainTarget() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensureTextureSize(main.width, main.height);
        this.executor.blitColor(this.executor.mainRenderTarget(), COLOR_ATTACHMENT,
                this.targets.framebuffer(this.texture, null), COLOR_ATTACHMENT, IS_LINEAR_FILTERED);
        this.isSampled = true;
    }

    public void stopSampling() {
        this.isSampled = false;
    }

    public ChaosGpuTexture sampledTexture() {
        return this.isSampled ? this.texture : this.targets.blackTexture();
    }

    public void close() {
        if (this.texture != null) {
            this.texture.close();
            this.texture = null;
        }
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
}
