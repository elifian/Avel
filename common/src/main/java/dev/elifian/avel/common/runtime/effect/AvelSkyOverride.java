package dev.elifian.avel.common.runtime.effect;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
//#if MC < 26.3
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
import dev.elifian.avel.common.runtime.frame.AvelSceneDepth;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
//#else
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//#endif

/**
 * The texture unshaded sky elements draw into instead of the pack's gbuffers; the sky composite after the final pass
 * blends it over the image, and packs sample it as {@link AvelBuiltinGraph#SKY_OVERRIDE}. Cleared on its first use in a
 * frame; frames that never draw into it sample black.
 *
 * <p>Render thread only.
 */
public final class AvelSkyOverride implements AutoCloseable {
    private static final String TEXTURE_LABEL = "avel_skyOverride";

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTexture black;
    private ChaosGpuTexture texture;
    private boolean isUsedThisFrame;
    private boolean isBound;

    public boolean isBound() {
        return this.isBound;
    }

    public boolean isUsedThisFrame() {
        return this.isUsedThisFrame;
    }

    /** This frame's sky override, or black while nothing drew into it; the frame resource packs sample. */
    public ChaosGpuTexture sampledTexture() {
        return this.isUsedThisFrame ? this.texture : this.black;
    }

    @Override
    public void close() {
        //#if MC < 26.3
        this.closeTarget();
        //#endif
        if (this.texture != null) {
            this.texture.close();
            this.texture = null;
        }
    }

    private void ensureTextureSize(int width, int height) {
        if (this.texture != null && this.texture.width() == width && this.texture.height() == height) return;
        this.close();
        this.createTexture(width, height);
        this.executor.setSampler(this.texture, ChaosGpuSampler.LINEAR_CLAMP);
    }

    //#if MC < 26.3
    private static final int SINGLE_MIP_LEVEL = 1;
    private static final int COLOR_ATTACHMENT = 0;
    private static final int NO_TEXTURE = 0;

    private final AvelSceneDepth sceneDepth;
    private final AvelMainTargetRedirect mainTarget;
    private final ChaosGpuHostState hostStateBeforeClear = new ChaosGpuHostState();
    private ChaosGpuRenderTarget target;

    /** @param sceneDepth sized at the render size, which the override follows */
    public AvelSkyOverride(ChaosGpuExecutor executor, ChaosGpuTexture black, AvelSceneDepth sceneDepth, AvelMainTargetRedirect mainTarget) {
        this.executor = executor;
        this.black = black;
        this.sceneDepth = sceneDepth;
        this.mainTarget = mainTarget;
    }

    public int glTextureIdOrZero() {
        return this.isUsedThisFrame ? ChaosGlInterop.id(this.texture) : NO_TEXTURE;
    }

    public void bind() {
        this.bindWithAlphaWrites(true);
    }

    public void bindForAdditiveSprites() {
        this.bindWithAlphaWrites(false);
    }

    public void unbindIfBound() {
        if (!this.isBound) return;
        this.isBound = false;
        RenderSystem.colorMask(true, true, true, true);
        this.mainTarget.restoreMainTarget();
    }

    public void resetForFrame() {
        this.isUsedThisFrame = false;
        this.isBound = false;
    }

    private void createTexture(int width, int height) {
        this.texture = this.executor.createTexture2D(TEXTURE_LABEL, ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_MIP_LEVEL);
        this.target = this.executor.createRenderTarget(TEXTURE_LABEL, new ChaosGpuTexture[] {this.texture}, null);
    }

    private void closeTarget() {
        if (this.target == null) return;
        this.target.close();
        this.target = null;
    }

    private void bindWithAlphaWrites(boolean shouldWriteAlpha) {
        ChaosGpuTexture depth = this.sceneDepth.texture();
        int width = depth.width();
        int height = depth.height();
        this.ensureTextureSize(width, height);
        if (!this.isUsedThisFrame) {
            this.isUsedThisFrame = true;
            this.clear();
        }
        ChaosGlInterop.bindFramebuffer(this.target);
        RenderSystem.viewport(0, 0, width, height);
        RenderSystem.colorMask(true, true, true, shouldWriteAlpha);
        this.isBound = true;
    }

    private void clear() {
        this.executor.captureHostState(this.hostStateBeforeClear, ChaosGpuHostState.WITHOUT_FRAMEBUFFER);
        try {
            this.executor.clearRenderTarget(this.target, COLOR_ATTACHMENT, 0.0f, 0.0f, 0.0f, 0.0f);
        } finally {
            this.executor.restoreHostState(this.hostStateBeforeClear);
        }
    }
    //#else
    //$$ private boolean isRoutingVanillaPass;
    //$$ private boolean isMaskingAlpha;
//$$
    //$$ private void createTexture(int width, int height) {
        //$$ this.texture = this.executor.createHostTexture2D(TEXTURE_LABEL, ChaosGpuTextureFormat.RGBA8, width, height);
    //$$ }
//$$
    //$$ public AvelSkyOverride(ChaosGpuExecutor executor, ChaosGpuTexture black) {
        //$$ this.executor = executor;
        //$$ this.black = black;
    //$$ }
//$$
    //$$ public GpuTextureView routeVanillaPass(int width, int height) {
        //$$ this.ensureTextureSize(width, height);
        //$$ this.isUsedThisFrame = true;
        //$$ this.isRoutingVanillaPass = true;
        //$$ return this.executor.hostView(this.texture);
    //$$ }
//$$
    //$$ public void endVanillaPass() {
        //$$ this.isRoutingVanillaPass = false;
        //$$ this.isBound = false;
        //$$ this.isMaskingAlpha = false;
    //$$ }
//$$
    //$$ public void route(boolean isUnshaded, boolean masksAlpha) {
        //$$ this.isBound = this.isRoutingVanillaPass && isUnshaded;
        //$$ this.isMaskingAlpha = this.isBound && masksAlpha;
    //$$ }
//$$
    //$$ public boolean isMaskingAlpha() {
        //$$ return this.isMaskingAlpha;
    //$$ }
//$$
    //$$ public GpuTextureView weatherMaskTarget() {
        //$$ return this.isUsedThisFrame ? this.executor.hostView(this.texture) : null;
    //$$ }
//$$
    //$$ public void resetForFrame() {
        //$$ this.isUsedThisFrame = false;
        //$$ this.isBound = false;
        //$$ this.isRoutingVanillaPass = false;
        //$$ this.isMaskingAlpha = false;
    //$$ }
    //#endif
}
