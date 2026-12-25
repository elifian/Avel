package dev.elifian.avel.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureBufferFormat;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.ByteBuffer;
import java.util.SplittableRandom;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Constant textures of a loaded pack: the black texture unknown samplers read, the white albedo of untextured geometry,
 * the flat normal map and the surface detail foreign geometry draws with. Created once, released on close.
 */
public final class AvelFixedTextures implements AutoCloseable {
    private static final int RGBA_PIXEL_BYTES = 4;
    private static final int TEXEL_BYTES = 16;
    private static final int SURFACE_DETAIL_SIZE = 64;
    private static final int SURFACE_DETAIL_LEVELS = 7;
    private static final int SURFACE_DETAIL_DARKEST = 225;
    private static final long SURFACE_DETAIL_SEED = 0x5EED_D157L;

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTexture black;
    private final ChaosGpuTexture white;
    private final ChaosGpuTexture normals;
    private final ChaosGpuTexture surfaceDetail;
    private @Nullable ChaosGpuBuffer emptyTexelData;
    private @Nullable ChaosGpuTexture emptyTexels;

    public AvelFixedTextures(ChaosGpuExecutor executor) {
        this.executor = executor;
        this.black = this.createSolid("avel black", 0, 0, 0, 0);
        this.white = this.createSolid("avel white", 255, 255, 255, 255);
        this.normals = this.createSolid("avel normals", 128, 128, 255, 255);
        this.surfaceDetail = this.createSurfaceDetail();
    }

    public ChaosGpuTexture black() {
        return this.black;
    }

    public ChaosGpuTexture white() {
        return this.white;
    }

    public ChaosGpuTexture normals() {
        return this.normals;
    }

    public ChaosGpuTexture surfaceDetail() {
        return this.surfaceDetail;
    }

    /** A buffer texture of one zero texel, what a provider's {@code samplerBuffer} reads until the provider fills it. */
    public ChaosGpuTexture emptyTexels() {
        if (this.emptyTexels == null) {
            this.emptyTexelData = this.executor.createBuffer("avel empty texels", TEXEL_BYTES, ChaosGpuBufferUsage.STATIC);
            this.executor.clearBuffer(this.emptyTexelData);
            this.emptyTexels = this.executor.createTextureBuffer("avel empty texels", this.emptyTexelData, ChaosGpuTextureBufferFormat.RGBA32F);
        }
        return this.emptyTexels;
    }

    @Override
    public void close() {
        if (this.emptyTexels != null) {
            AvelGpuResources.closeIfOpen(this.emptyTexels);
            this.emptyTexelData.close();
        }
        AvelGpuResources.closeIfOpen(this.black);
        AvelGpuResources.closeIfOpen(this.white);
        AvelGpuResources.closeIfOpen(this.normals);
        AvelGpuResources.closeIfOpen(this.surfaceDetail);
    }

    private ChaosGpuTexture createSolid(String label, int red, int green, int blue, int alpha) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, ChaosGpuTextureFormat.RGBA8, 1, 1, 1);
        ByteBuffer pixel = MemoryUtil.memAlloc(RGBA_PIXEL_BYTES);
        pixel.put((byte) red)
                .put((byte) green)
                .put((byte) blue)
                .put((byte) alpha)
                .flip();
        this.executor.writeTexture2D(texture, 0, 0, 1, 1, ChaosGpuTextureFormat.RGBA8, pixel);
        MemoryUtil.memFree(pixel);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_REPEAT);
        return texture;
    }

    private ChaosGpuTexture createSurfaceDetail() {
        ChaosGpuTexture texture = this.executor.createTexture2D("avel surface detail", ChaosGpuTextureFormat.RGBA8, SURFACE_DETAIL_SIZE, SURFACE_DETAIL_SIZE, SURFACE_DETAIL_LEVELS);
        int texels = SURFACE_DETAIL_SIZE * SURFACE_DETAIL_SIZE;
        ByteBuffer pixels = MemoryUtil.memAlloc(texels * RGBA_PIXEL_BYTES);
        SplittableRandom random = new SplittableRandom(SURFACE_DETAIL_SEED);
        for (int i = 0; i < texels; i++) {
            byte value = (byte) random.nextInt(SURFACE_DETAIL_DARKEST, 256);
            pixels.put(value)
                    .put(value)
                    .put(value)
                    .put((byte) 255);
        }
        pixels.flip();
        this.executor.writeTexture2D(texture, 0, 0, SURFACE_DETAIL_SIZE, SURFACE_DETAIL_SIZE, ChaosGpuTextureFormat.RGBA8, pixels);
        MemoryUtil.memFree(pixels);
        this.executor.generateMipmaps(texture);
        this.executor.setSampler(texture, ChaosGpuSampler.of(ChaosGpuSampler.Filter.LINEAR, ChaosGpuSampler.Filter.NEAREST, ChaosGpuSampler.Wrap.REPEAT, true, false));
        return texture;
    }
}
