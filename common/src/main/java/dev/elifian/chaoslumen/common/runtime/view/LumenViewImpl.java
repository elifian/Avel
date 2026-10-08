package dev.elifian.chaoslumen.common.runtime.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.chaoslumen.common.api.view.LumenView;
import dev.elifian.chaoslumen.common.api.view.LumenViewCameraSource;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

final class LumenViewImpl implements LumenView {
    private static final int DEFAULT_FRAMEBUFFER = 0;

    private final String owner;
    private final ResourceLocation textureLocation;
    private final LumenViewCameraSource cameraSource;
    private final LumenViewTexture texture = new LumenViewTexture();
    private final RenderTarget target;
    private int width;
    private int height;
    private int interval = 1;
    private int framesWaiting = Integer.MAX_VALUE;
    private boolean isActive = true;
    private boolean hasImage;
    private boolean isClosed;

    LumenViewImpl(String owner, ResourceLocation textureLocation, int width, int height,
            LumenViewCameraSource cameraSource) {
        this.owner = owner;
        this.textureLocation = textureLocation;
        this.cameraSource = cameraSource;
        this.width = width;
        this.height = height;
        this.target = new TextureTarget(width, height, false, Minecraft.ON_OSX);
        this.target.setFilterMode(GL11.GL_LINEAR);
        this.texture.show(this.target.getColorTextureId());
        Minecraft.getInstance().getTextureManager().register(textureLocation, this.texture);
    }

    @Override
    public ResourceLocation texture() {
        return this.textureLocation;
    }

    @Override
    public int textureId() {
        return this.target.getColorTextureId();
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
        LumenViewsImpl.requirePositiveSize(width, height);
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
        if (this.isClosed) {
            return;
        }
        this.isClosed = true;
        Minecraft.getInstance().getTextureManager().release(this.textureLocation);
        this.target.destroyBuffers();
    }

    @Override
    public boolean isClosed() {
        return this.isClosed;
    }

    String owner() {
        return this.owner;
    }

    LumenViewCameraSource cameraSource() {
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
        if (this.framesWaiting < Integer.MAX_VALUE) {
            this.framesWaiting++;
        }
    }

    void markVisited() {
        this.framesWaiting = 0;
    }

    void copyImageFrom(RenderTarget source) {
        applyPendingSize();
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.target.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, source.width, source.height, 0, 0, this.target.width,
                this.target.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, DEFAULT_FRAMEBUFFER);
        this.hasImage = true;
    }

    private void applyPendingSize() {
        if (this.target.width == this.width && this.target.height == this.height) {
            return;
        }
        this.target.resize(this.width, this.height, Minecraft.ON_OSX);
        this.target.setFilterMode(GL11.GL_LINEAR);
        this.texture.show(this.target.getColorTextureId());
    }
}
