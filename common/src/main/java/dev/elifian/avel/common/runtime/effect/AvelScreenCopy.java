package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
//#endif
//#if MC < 26.3
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
//#endif

public final class AvelScreenCopy {
    private static final String TEXTURE_LABEL = "avel_screen";
    private static final int SINGLE_MIP_LEVEL = 1;
    private static final int COLOR_ATTACHMENT = 0;
    private static final boolean IS_LINEAR_FILTERED = false;

    private final ChaosGpuExecutor executor;
    private final AvelTargets targets;
    private ChaosGpuTexture texture;
    private boolean isSampled;

    public AvelScreenCopy(ChaosGpuExecutor executor, AvelTargets targets) {
        this.executor = executor;
        this.targets = targets;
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
        if (this.texture != null && this.texture.width() == width && this.texture.height() == height) return;
        close();
        this.texture = this.executor.createTexture2D(TEXTURE_LABEL, ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_MIP_LEVEL);
        this.executor.setSampler(this.texture, ChaosGpuSampler.LINEAR_CLAMP);
    }

//#if MC >= 26.3
    //$$ public void copyMainTarget() {
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ ensureTextureSize(main.width(), main.height());
        //$$ this.executor.blitColor(this.executor.mainRenderTarget(), COLOR_ATTACHMENT, this.targets.framebuffer(this.texture, null), COLOR_ATTACHMENT, IS_LINEAR_FILTERED);
        //$$ this.isSampled = true;
    //$$ }
//#else
    public void copyMainTarget() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensureTextureSize(main.width, main.height);
        this.executor.blitColor(this.executor.mainRenderTarget(), COLOR_ATTACHMENT, this.targets.framebuffer(this.texture, null), COLOR_ATTACHMENT, IS_LINEAR_FILTERED);
        this.isSampled = true;
    }
//#endif
}
