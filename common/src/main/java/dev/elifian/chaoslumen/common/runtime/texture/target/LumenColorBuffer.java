package dev.elifian.chaoslumen.common.runtime.texture.target;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;

public final class LumenColorBuffer {
    private ChaosGpuSampler mipmappedSampler;
    private static final int SINGLE_MIP_LEVEL = 1;

    private final LumenColorBufferSpec spec;
    private ChaosGpuTexture mainTexture;
    private ChaosGpuTexture alternateTexture;
    private boolean isReadingAlternate;
    private int mipLevels = SINGLE_MIP_LEVEL;
    private boolean hasMipmappedSampler;

    LumenColorBuffer(LumenColorBufferSpec spec) {
        this.spec = spec;
    }

    public ChaosGpuTextureFormat format() {
        return this.spec.format();
    }

    public ChaosGpuTexture readTexture() {
        return this.isReadingAlternate ? this.alternateTexture : this.mainTexture;
    }

    public ChaosGpuTexture writeTexture() {
        return this.isReadingAlternate ? this.mainTexture : this.alternateTexture;
    }

    LumenColorBufferSpec spec() {
        return this.spec;
    }

    boolean hasMipChain() {
        return this.mipLevels > SINGLE_MIP_LEVEL;
    }

    void allocateTextures(ChaosGpuExecutor executor, int width, int height, int mipLevels) {
        String label = "lumen colortex" + this.spec.index();
        this.mipLevels = mipLevels;
        this.mainTexture = executor.createTexture2D(label, format(), width, height, mipLevels);
        this.alternateTexture = executor.createTexture2D(label + " alt", format(), width, height, mipLevels);
        applySampler(executor, LumenTextureFormats.clampedSampler(format()));
    }

    void reallocateWithMipChain(ChaosGpuExecutor executor, int width, int height, int mipLevels) {
        ChaosGpuTexture previousMain = this.mainTexture;
        ChaosGpuTexture previousAlternate = this.alternateTexture;
        allocateTextures(executor, width, height, mipLevels);
        executor.copyTexture(previousMain, this.mainTexture);
        executor.copyTexture(previousAlternate, this.alternateTexture);
        previousMain.close();
        previousAlternate.close();
    }

    void swapReadAndWriteTextures() {
        this.isReadingAlternate = !this.isReadingAlternate;
    }

    void generateReadTextureMipmaps(ChaosGpuExecutor executor) {
        ChaosGpuTexture readTexture = readTexture();
        executor.generateMipmaps(readTexture);
        executor.setSampler(readTexture, mipmappedSampler());
        this.hasMipmappedSampler = true;
    }

    void restoreSamplerAfterMipmapping(ChaosGpuExecutor executor) {
        if (!this.hasMipmappedSampler) {
            return;
        }
        applySampler(executor, LumenTextureFormats.clampedSampler(format()));
        this.hasMipmappedSampler = false;
    }

    void close() {
        this.mainTexture.close();
        this.alternateTexture.close();
    }

    private ChaosGpuSampler mipmappedSampler() {
        if (this.mipmappedSampler == null) {
            ChaosGpuSampler.Filter filter = LumenTextureFormats.filterFor(LumenTextureFormats.isInteger(format()));
            this.mipmappedSampler = new ChaosGpuSampler(filter, filter, ChaosGpuSampler.Wrap.CLAMP_TO_EDGE, true,
                    false);
        }
        return this.mipmappedSampler;
    }

    private void applySampler(ChaosGpuExecutor executor, ChaosGpuSampler sampler) {
        executor.setSampler(this.mainTexture, sampler);
        executor.setSampler(this.alternateTexture, sampler);
    }
}
