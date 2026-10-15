package dev.elifian.chaoslumen.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;

public final class LumenImage {
    private final LumenImageDeclaration declaration;
    private ChaosGpuTexture texture;

    public LumenImage(LumenImageDeclaration declaration) {
        this.declaration = declaration;
    }

    public String name() {
        return this.declaration.name();
    }

    public ChaosGpuTexture texture() {
        return this.texture;
    }

    public ChaosGpuTextureFormat format() {
        return this.declaration.format();
    }

    public boolean is3D() {
        return this.declaration.is3D();
    }

    public boolean shouldClear() {
        return this.declaration.shouldClear();
    }

    public boolean followsRenderSize() {
        return this.declaration.followsRenderSize();
    }

    public void allocate(ChaosGpuExecutor executor, int renderWidth, int renderHeight) {
        String label = "lumen image " + name();
        LumenImageDeclaration image = this.declaration;
        if (image.followsRenderSize()) {
            int width = Math.max(1, (int) (Math.max(1, renderWidth) * image.widthScale()));
            int height = Math.max(1, (int) (Math.max(1, renderHeight) * image.heightScale()));
            this.texture = executor.createTexture2D(label, format(), width, height, 1);
        } else if (image.is3D()) {
            this.texture = executor.createTexture3D(label, format(), image.width(), image.height(), image.depth());
        } else {
            this.texture = executor.createTexture2D(label, format(), image.width(), image.height(), 1);
        }
        executor.setSampler(this.texture, ChaosGpuSampler.NEAREST_CLAMP);
    }

    public void close() {
        LumenGpuResources.closeIfOpen(this.texture);
    }
}
