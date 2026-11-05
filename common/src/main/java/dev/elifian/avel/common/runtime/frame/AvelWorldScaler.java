//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.runtime.frame;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.mixin.render.client.gl.MinecraftMainTargetAccessor;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.effect.AvelFsrUpscaler;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import net.minecraft.client.Minecraft;

public final class AvelWorldScaler {
    private static final AvelWorldScaler INSTANCE = new AvelWorldScaler();
    private static final String TEXTURE_LABEL = "avel scaled world";
    private static final int MINIMUM_SIZE = 16;
    private final AvelAdaptiveResolution adaptiveResolution = new AvelAdaptiveResolution();
    private AvelFsrUpscaler upscaler;
    private TextureTarget scaledTarget;
    private RenderTarget fullTarget;

    private AvelWorldScaler() {
    }

    public static AvelWorldScaler get() {
        return INSTANCE;
    }

    public void begin(Minecraft minecraft) {
        this.fullTarget = null;
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (!isEnabled(manager)) {
            release();
            return;
        }
        float scale = nextScale(manager, minecraft);
        if (scale >= 1.0F) return;
        if (this.upscaler == null) this.upscaler = new AvelFsrUpscaler(ChaosGpu.executor(), manager::problem, false);
        if (!this.upscaler.isAvailable()) return;
        RenderTarget main = minecraft.getMainRenderTarget();
        int width = Math.max(MINIMUM_SIZE, Math.round(main.width * scale));
        int height = Math.max(MINIMUM_SIZE, Math.round(main.height * scale));
        if (width >= main.width || height >= main.height) return;
        if (this.scaledTarget == null) {
            this.scaledTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            this.scaledTarget.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        } else if (this.scaledTarget.width != width || this.scaledTarget.height != height) {
            this.scaledTarget.resize(width, height, Minecraft.ON_OSX);
        }
        this.fullTarget = main;
        ((MinecraftMainTargetAccessor) minecraft).avel$setMainRenderTarget(this.scaledTarget);
        this.scaledTarget.bindWrite(true);
    }

    public void end(Minecraft minecraft) {
        RenderTarget main = this.fullTarget;
        if (main == null) return;
        this.fullTarget = null;
        ((MinecraftMainTargetAccessor) minecraft).avel$setMainRenderTarget(main);
        ChaosGpuTexture source = ChaosGlInterop.wrapTexture(this.scaledTarget.getColorTextureId(), TEXTURE_LABEL);
        this.upscaler.upscaleToMainTarget(source, this.scaledTarget.width, this.scaledTarget.height, main.width, main.height);
        main.bindWrite(true);
    }

    private boolean isEnabled(AvelRuntimeManager manager) {
        return manager.setting(AvelConfig.RENDER_SCALE_WITHOUT_SHADERS) && !manager.isActive() && !Minecraft.useShaderTransparency();
    }

    private float nextScale(AvelRuntimeManager manager, Minecraft minecraft) {
        float maxScale = manager.settingsPreview().renderScale(manager.config().effectiveRenderScale(manager.gpuTier()));
        if (!manager.setting(AvelConfig.ADAPTIVE_RENDER_SCALE)) return maxScale;
        long targetFrameNanos = manager.framePacer().targetFrameNanos(minecraft.getWindow());
        return this.adaptiveResolution.update(maxScale, targetFrameNanos, ChaosClock.nanos());
    }

    private void release() {
        if (this.scaledTarget != null) {
            this.scaledTarget.destroyBuffers();
            this.scaledTarget = null;
        }
        if (this.upscaler != null) {
            this.upscaler.close();
            this.upscaler = null;
        }
    }
}
