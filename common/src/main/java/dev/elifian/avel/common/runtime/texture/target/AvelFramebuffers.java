package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

final class AvelFramebuffers {
    private static final float FAR_DEPTH = 1.0f;
    private static final int FIRST_ATTACHMENT = 0;
    private static final ChaosGpuTexture[] NO_COLORS = new ChaosGpuTexture[0];

    private final ChaosGpuExecutor executor;
    private final Map<AttachmentKey, ChaosGpuRenderTarget> framebuffersByAttachments = new HashMap<>();
    private final AttachmentKey lookupKey = new AttachmentKey();
    private final ChaosGpuTexture[] singleColor = new ChaosGpuTexture[1];

    AvelFramebuffers(ChaosGpuExecutor executor) {
        this.executor = executor;
    }

    ChaosGpuRenderTarget framebuffer(ChaosGpuTexture[] colors, ChaosGpuTexture depth) {
        ChaosGpuRenderTarget framebuffer = this.framebuffersByAttachments.get(this.lookupKey.set(colors, depth));
        if (framebuffer == null) {
            String label = "avel fbo " + this.framebuffersByAttachments.size();
            framebuffer = this.executor.createRenderTarget(label, colors, depth);
            this.framebuffersByAttachments.put(this.lookupKey.copy(), framebuffer);
        }
        return framebuffer;
    }

    ChaosGpuRenderTarget framebuffer(ChaosGpuTexture color, ChaosGpuTexture depth) {
        this.singleColor[0] = color;
        return framebuffer(this.singleColor, depth);
    }

    void clearColor(ChaosGpuTexture texture, float[] rgba) {
        ChaosGpuRenderTarget framebuffer = framebuffer(texture, null);
        this.executor.clearRenderTarget(framebuffer, FIRST_ATTACHMENT, rgba[0], rgba[1], rgba[2], rgba[3]);
    }

    //#if MC >= 26.3
    //$$ void clearColors(ChaosGpuTexture[] colors, float[] rgba) {
        //$$ this.executor.clearColorAttachments(framebuffer(colors, null), rgba);
    //$$ }
//$$
    //#endif
    void clearDepthToFar(ChaosGpuTexture depth) {
        this.executor.clearDepth(framebuffer(NO_COLORS, depth), FAR_DEPTH);
    }

    void closeAll() {
        for (ChaosGpuRenderTarget framebuffer : this.framebuffersByAttachments.values()) framebuffer.close();
        this.framebuffersByAttachments.clear();
    }

    private static final class AttachmentKey {
        private ChaosGpuTexture[] colors;
        private ChaosGpuTexture depth;
        private int hash;

        AttachmentKey set(ChaosGpuTexture[] colors, ChaosGpuTexture depth) {
            this.colors = colors;
            this.depth = depth;
            int combined = System.identityHashCode(depth);
            for (ChaosGpuTexture color : colors) {
                combined = 31 * combined + System.identityHashCode(color);
            }
            this.hash = combined;
            return this;
        }

        AttachmentKey copy() {
            AttachmentKey copy = new AttachmentKey();
            copy.colors = Arrays.copyOf(this.colors, this.colors.length);
            copy.depth = this.depth;
            copy.hash = this.hash;
            return copy;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof AttachmentKey key) || key.hash != this.hash || key.depth != this.depth || key.colors.length != this.colors.length) {
                return false;
            }
            for (int i = 0; i < this.colors.length; i++) {
                if (key.colors[i] != this.colors[i]) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public int hashCode() {
            return this.hash;
        }
    }
}
