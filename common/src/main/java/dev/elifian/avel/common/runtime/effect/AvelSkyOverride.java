package dev.elifian.avel.common.runtime.effect;

//#if MC < 26.3
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
//#else
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//#endif
//#if MC < 26.3
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
//#endif
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
//#endif
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import org.lwjgl.opengl.GL30;
//#endif

public final class AvelSkyOverride {
    private static final String TEXTURE_LABEL = "avel_skyOverride";
    //#if MC < 26.3
    private static final int SINGLE_MIP_LEVEL = 1;
    private static final int COLOR_ATTACHMENT = 0;
    private static final int NO_TEXTURE = 0;
    //#endif

    private final ChaosGpuExecutor executor;
    private final AvelTargets targets;
    //#if MC < 26.3
    private final AvelMainTargetRedirect mainTarget;
    private final ChaosGpuHostState hostStateBeforeClear = new ChaosGpuHostState();
    //#endif
    private ChaosGpuTexture texture;
    private boolean isUsedThisFrame;
    private boolean isBound;
    //#if MC >= 26.3
    //$$ private boolean isRoutingVanillaPass;
    //$$ private boolean isMaskingAlpha;
    //#endif

    //#if MC >= 26.3
    //$$ public AvelSkyOverride(ChaosGpuExecutor executor, AvelTargets targets) {
        //$$ this.executor = executor;
        //$$ this.targets = targets;
    //$$ }
    //#else
    public AvelSkyOverride(ChaosGpuExecutor executor, AvelTargets targets, AvelMainTargetRedirect mainTarget) {
        this.executor = executor;
        this.targets = targets;
        this.mainTarget = mainTarget;
    }
    //#endif

    public void resetForFrame() {
        this.isUsedThisFrame = false;
        this.isBound = false;
        //#if MC >= 26.3
        //$$ this.isRoutingVanillaPass = false;
        //$$ this.isMaskingAlpha = false;
        //#endif
    }

    public boolean isBound() {
        return this.isBound;
    }

    public boolean isUsedThisFrame() {
        return this.isUsedThisFrame;
    }

    //#if MC >= 26.3
    //$$ public GpuTextureView routeVanillaPass(int width, int height) {
        //$$ ensureTextureSize(width, height);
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
    //#else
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
    //#endif

    public ChaosGpuTexture sampledTexture() {
        return this.isUsedThisFrame ? this.texture : this.targets.blackTexture();
    }

    //#if MC < 26.3
    public int glTextureIdOrZero() {
        return this.isUsedThisFrame ? ChaosGlInterop.id(this.texture) : NO_TEXTURE;
    }
    //#endif

    public void close() {
        if (this.texture != null) {
            this.texture.close();
            this.texture = null;
        }
    }

    //#if MC < 26.3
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

    private void clear(ChaosGpuRenderTarget framebuffer) {
        this.executor.captureHostState(this.hostStateBeforeClear, ChaosGpuHostState.ALL);
        try {
            this.executor.clearRenderTarget(framebuffer, COLOR_ATTACHMENT, 0.0f, 0.0f, 0.0f, 0.0f);
        } finally {
            this.executor.restoreHostState(this.hostStateBeforeClear);
        }
    }
    //#endif

    private void ensureTextureSize(int width, int height) {
        if (this.texture != null && this.texture.width() == width && this.texture.height() == height) return;
        close();
        //#if MC >= 26.3
        //$$ this.texture = this.executor.createHostTexture2D(TEXTURE_LABEL, ChaosGpuTextureFormat.RGBA8, width, height);
        //#else
        this.texture = this.executor.createTexture2D(TEXTURE_LABEL, ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_MIP_LEVEL);
        //#endif
        this.executor.setSampler(this.texture, ChaosGpuSampler.LINEAR_CLAMP);
    }
}
