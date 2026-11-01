package dev.elifian.avel.common.runtime.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.api.view.AvelView;
import dev.elifian.avel.common.api.view.AvelViewCameraSource;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
//#else
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
//#endif
//#if MC < 26.3
import com.mojang.blaze3d.pipeline.TextureTarget;
import org.lwjgl.opengl.GL11;
//#endif

final class AvelViewImpl implements AvelView {

    private final String owner;
    private final ResourceLocation textureLocation;
    private final AvelViewCameraSource cameraSource;
    private final AvelViewTexture texture = new AvelViewTexture();
    private int width;
    private int height;
    private int interval = 1;
    private int framesWaiting = Integer.MAX_VALUE;
    private boolean isActive = true;
    private boolean hasImage;
    private boolean isClosed;

    AvelViewImpl(String owner, ResourceLocation textureLocation, int width, int height, AvelViewCameraSource cameraSource) {
        this.owner = owner;
        this.textureLocation = textureLocation;
        this.cameraSource = cameraSource;
        this.width = width;
        this.height = height;
        //#if MC >= 26.3
        //$$ createImage();
        //#else
        this.target = this.createShownTarget(width, height);
        //#endif
        Minecraft.getInstance().getTextureManager().register(textureLocation, this.texture);
    }

    @Override
    public ResourceLocation texture() {
        return this.textureLocation;
    }

    @Override
    public int width() {
        return this.width;
    }

    @Override
    public int height() {
        return this.height;
    }

    @Override
    public void resize(int width, int height) {
        AvelViewsImpl.requirePositiveSize(width, height);
        this.width = width;
        this.height = height;
    }

    @Override
    public void setInterval(int frames) {
        this.interval = Math.max(frames, 1);
    }

    @Override
    public void setActive(boolean isActive) {
        this.isActive = isActive;
    }

    @Override
    public boolean hasImage() {
        return this.hasImage;
    }

    @Override
    public void close() {
        if (this.isClosed) return;
        this.isClosed = true;
        Minecraft.getInstance().getTextureManager().release(this.textureLocation);
        this.releaseTarget();
    }

    @Override
    public boolean isClosed() {
        return this.isClosed;
    }

    String owner() {
        return this.owner;
    }

    AvelViewCameraSource cameraSource() {
        return this.cameraSource;
    }

    float aspectRatio() {
        return (float) this.width / this.height;
    }

    int framesWaiting() {
        return this.framesWaiting;
    }

    boolean isDue() {
        return this.isActive && !this.isClosed && this.framesWaiting >= this.interval;
    }

    void waitOneFrame() {
        if (this.framesWaiting < Integer.MAX_VALUE) this.framesWaiting++;
    }

    void markVisited() {
        this.framesWaiting = 0;
    }

    //#if MC >= 26.3
    //$$ private static final String LABEL_PREFIX = "avel_view_";
//$$
    //$$ private final ChaosGpuExecutor executor = ChaosGpu.executor();
    //$$ private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    //$$ private ChaosGpuTexture colorTexture;
    //$$ private ChaosGpuRenderTarget colorTarget;
    //$$ private ChaosGpuTexture sourceTexture;
    //$$ private ChaosGpuRenderTarget sourceTarget;
//$$
    //$$ @Override
    //$$ public ChaosGpuTexture colorTexture() {
        //$$ return this.colorTexture;
    //$$ }
//$$
    //$$ void copyImageFrom(RenderTarget source) {
        //$$ if (this.colorTexture.width() != this.width || this.colorTexture.height() != this.height) {
            //$$ releaseImage();
            //$$ createImage();
        //$$ }
        //$$ ChaosGpuTexture sourceColor = this.executor.foreignTexture(source.getColorTextureView());
        //$$ if (sourceColor != this.sourceTexture) {
            //$$ releaseSource();
            //$$ this.sourceTexture = sourceColor;
            //$$ this.sourceTarget = this.executor.createRenderTarget(LABEL_PREFIX + "source", new ChaosGpuTexture[] {sourceColor}, null);
        //$$ }
        //$$ this.executor.captureHostState(this.hostState, ChaosGpuHostState.TEXTURE_UNIT);
        //$$ this.executor.blitColor(this.sourceTarget, 0, this.colorTarget, 0, true);
        //$$ this.executor.restoreHostState(this.hostState);
        //$$ this.hasImage = true;
    //$$ }
//$$
    //$$ private void createImage() {
        //$$ this.colorTexture = this.executor.createHostTexture2D(LABEL_PREFIX + this.textureLocation.getPath(), ChaosGpuTextureFormat.RGBA8, this.width, this.height);
        //$$ this.colorTarget = this.executor.createRenderTarget(LABEL_PREFIX + this.textureLocation.getPath(), new ChaosGpuTexture[] {this.colorTexture}, null);
        //$$ this.texture.show(this.executor.hostView(this.colorTexture));
    //$$ }
//$$
    //$$ private void releaseImage() {
        //$$ this.colorTarget.close();
        //$$ this.colorTexture.close();
    //$$ }
//$$
    //$$ private void releaseSource() {
        //$$ if (this.sourceTarget != null) {
            //$$ this.sourceTarget.close();
            //$$ this.sourceTarget = null;
            //$$ this.sourceTexture = null;
        //$$ }
    //$$ }
//$$
    //$$ private void releaseTarget() {
        //$$ releaseImage();
        //$$ releaseSource();
    //$$ }
    //#else
    private static final int DEFAULT_FRAMEBUFFER = 0;

    private final RenderTarget target;

    @Override
    public int textureId() {
        return this.target.getColorTextureId();
    }

    void copyImageFrom(RenderTarget source) {
        applyPendingSize();
        ChaosGlInterop.blitColor(source, this.target, true);
        ChaosGlInterop.bindFramebuffer(DEFAULT_FRAMEBUFFER);
        this.hasImage = true;
    }

    private void applyPendingSize() {
        if (this.target.width == this.width && this.target.height == this.height) return;
        this.target.resize(this.width, this.height, Minecraft.ON_OSX);
        this.target.setFilterMode(GL11.GL_LINEAR);
        this.texture.show(this.target.getColorTextureId());
    }

    private RenderTarget createShownTarget(int width, int height) {
        TextureTarget target = new TextureTarget(width, height, false, Minecraft.ON_OSX);
        target.setFilterMode(GL11.GL_LINEAR);
        this.texture.show(target.getColorTextureId());
        return target;
    }

    private void releaseTarget() {
        this.target.destroyBuffers();
    }
    //#endif
}
