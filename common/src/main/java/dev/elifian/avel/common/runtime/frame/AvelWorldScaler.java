//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.runtime.frame;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.mixin.access.LevelRendererInvoker;
import dev.elifian.avel.common.mixin.access.MinecraftMainTargetAccessor;
import dev.elifian.avel.common.mixin.access.PostChainAccessor;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.effect.AvelFsrUpscaler;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import java.util.Collections;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.ShaderInstance;

public final class AvelWorldScaler {
    private static final AvelWorldScaler INSTANCE = new AvelWorldScaler();
    private static final AvelTargetStencil STENCIL = ServiceLoader.load(AvelTargetStencil.class).findFirst().orElseGet(AvelTargetStencil.Vanilla::new);
    private static final String TEXTURE_LABEL = "avel scaled world";
    private static final int MINIMUM_SIZE = 16;
    private final AvelAdaptiveResolution adaptiveResolution = new AvelAdaptiveResolution();
    // Chains built while the scaled target is bound keep it as their screen target for life, so the world keeps rendering into
    // it, at full size once scaling stops, until their owners close them. Weak because owners may drop a chain without closing it.
    private final Set<PostChain> scaledChains = Collections.newSetFromMap(new WeakHashMap<>());
    private AvelFsrUpscaler upscaler;
    private TextureTarget scaledTarget;
    private RenderTarget fullTarget;
    private PostChain scaledOutline;

    private AvelWorldScaler() {
    }

    public static AvelWorldScaler get() {
        return INSTANCE;
    }

    public void begin(Minecraft minecraft) {
        this.fullTarget = null;
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (!isEnabled(manager)) {
            restoreEntityOutline(minecraft.levelRenderer);
            release();
            return;
        }
        if (bindScaledTarget(manager, minecraft)) {
            fitEntityOutline(minecraft.levelRenderer);
            fitScaledChains();
        } else {
            restoreEntityOutline(minecraft.levelRenderer);
        }
    }

    private boolean bindScaledTarget(AvelRuntimeManager manager, Minecraft minecraft) {
        RenderTarget main = minecraft.getMainRenderTarget();
        float scale = manager.setting(AvelConfig.RENDER_SCALE_WITHOUT_SHADERS) ? nextScale(manager, minecraft) : 1.0F;
        int width = Math.max(MINIMUM_SIZE, Math.round(main.width * scale));
        int height = Math.max(MINIMUM_SIZE, Math.round(main.height * scale));
        if (width >= main.width || height >= main.height || !isUpscalerAvailable(manager)) {
            if (!holdsForeignChains()) return false;
            width = main.width;
            height = main.height;
        }
        if (this.scaledTarget == null) {
            this.scaledTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            this.scaledTarget.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        } else if (this.scaledTarget.width != width || this.scaledTarget.height != height) {
            this.scaledTarget.resize(width, height, Minecraft.ON_OSX);
        }
        STENCIL.matchStencil(main, this.scaledTarget);
        this.fullTarget = main;
        ((MinecraftMainTargetAccessor) minecraft).avel$setMainRenderTarget(this.scaledTarget);
        this.scaledTarget.bindWrite(true);
        return true;
    }

    // Vanilla sets ScreenSize from the window, so shaders that turn gl_FragCoord into a screen UV would sample the scaled targets at the wrong place.
    public void fitScreenSize(ShaderInstance shader) {
        if (this.fullTarget != null && shader.SCREEN_SIZE != null) {
            shader.SCREEN_SIZE.set((float) this.scaledTarget.width, (float) this.scaledTarget.height);
        }
    }

    // Vanilla sizes the outline chain's projection from the main target it was built with and never resets the viewport after
    // drawing into it, so a full-size chain over the scaled world misplaces outlines and everything drawn after them.
    private void fitEntityOutline(LevelRenderer levelRenderer) {
        if (((LevelRendererInvoker) levelRenderer).avel$entityEffect() != this.scaledOutline) {
            levelRenderer.initOutline();
            this.scaledOutline = ((LevelRendererInvoker) levelRenderer).avel$entityEffect();
        }
    }

    public void trackPostChain(PostChain chain, RenderTarget screenTarget) {
        if (screenTarget == this.scaledTarget) this.scaledChains.add(chain);
    }

    public void forgetPostChain(PostChain chain) {
        this.scaledChains.remove(chain);
    }

    // Owners size their chains' targets to the window, while PostChain takes its projection from the screen target: window-sized
    // targets over the scaled target stretch the bottom-left part of the frame across the screen.
    private void fitScaledChains() {
        for (PostChain chain : this.scaledChains) {
            if (!fitsScaledTarget(chain)) chain.resize(this.scaledTarget.width, this.scaledTarget.height);
        }
    }

    private boolean fitsScaledTarget(PostChain chain) {
        for (RenderTarget target : ((PostChainAccessor) chain).avel$fullSizedTargets()) {
            if (target.width != this.scaledTarget.width || target.height != this.scaledTarget.height) return false;
        }
        return true;
    }

    private boolean holdsForeignChains() {
        for (PostChain chain : this.scaledChains) {
            if (chain != this.scaledOutline) return true;
        }
        return false;
    }

    private void restoreEntityOutline(LevelRenderer levelRenderer) {
        if (this.scaledOutline == null) return;
        this.scaledOutline = null;
        levelRenderer.initOutline();
    }

    public void end(Minecraft minecraft) {
        RenderTarget main = this.fullTarget;
        if (main == null) return;
        this.fullTarget = null;
        ((MinecraftMainTargetAccessor) minecraft).avel$setMainRenderTarget(main);
        if (this.scaledTarget.width == main.width && this.scaledTarget.height == main.height) {
            main.bindWrite(true);
            this.scaledTarget.blitToScreen(main.width, main.height);
        } else {
            ChaosGpuTexture source = ChaosGlInterop.wrapTexture(this.scaledTarget.getColorTextureId(), TEXTURE_LABEL);
            this.upscaler.upscaleToMainTarget(source, this.scaledTarget.width, this.scaledTarget.height, main.width, main.height);
        }
        main.bindWrite(true);
    }

    private boolean isEnabled(AvelRuntimeManager manager) {
        return (manager.setting(AvelConfig.RENDER_SCALE_WITHOUT_SHADERS) || holdsForeignChains()) && !manager.isActive() && !Minecraft.useShaderTransparency();
    }

    private boolean isUpscalerAvailable(AvelRuntimeManager manager) {
        if (this.upscaler == null) this.upscaler = new AvelFsrUpscaler(ChaosGpu.executor(), manager::problem);
        return this.upscaler.isAvailable() && this.upscaler.isReady();
    }

    private float nextScale(AvelRuntimeManager manager, Minecraft minecraft) {
        float maxScale = manager.settingsPreview().renderScale(manager.config().effectiveRenderScale(manager.gpuTier()));
        if (!manager.setting(AvelConfig.ADAPTIVE_RENDER_SCALE)) return maxScale;
        long targetFrameNanos = manager.framePacer().targetFrameNanos(minecraft.getWindow());
        return this.adaptiveResolution.update(maxScale, targetFrameNanos, ChaosClock.nanos());
    }

    private void release() {
        if (this.scaledTarget != null && !holdsForeignChains()) {
            this.scaledTarget.destroyBuffers();
            this.scaledTarget = null;
        }
        if (this.upscaler != null) {
            this.upscaler.close();
            this.upscaler = null;
        }
    }
}
