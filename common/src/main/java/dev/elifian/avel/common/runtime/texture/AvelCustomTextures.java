package dev.elifian.avel.common.runtime.texture;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.system.MemoryUtil;

/** GPU textures of the {@link AvelCustomTextureSlots} entries, by their shaders.properties key. */
public final class AvelCustomTextures {
    private static final String PACK_NOISE_KEY = "texture.noise";
    private static final String GENERATED_NOISE_KEY = "avel:noise";
    private static final long NOISE_SEED = 1L;
    private static final int DEFAULT_NOISE_RESOLUTION = 256;
    private static final int BYTE_VALUES = 256;
    private static final byte OPAQUE_ALPHA = (byte) 255;
    private static final int BYTES_PER_RGBA_PIXEL = 4;

    private final ChaosGpuExecutor executor;
    private final AvelPack pack;
    private final Map<String, ChaosGpuTexture> texturesByKey = new HashMap<>();
    private final Map<ChaosGpuTexture, ResourceLocation> minecraftTextures = new HashMap<>();
    private ChaosGpuTexture noise;

    public AvelCustomTextures(ChaosGpuExecutor executor, AvelPack pack, AvelCustomTextureSlots slots) {
        this.executor = executor;
        this.pack = pack;
        for (AvelCustomTextureSlots.Entry entry : slots.entries()) {
            if (entry instanceof AvelCustomTextureSlots.GameTexture game) this.loadMinecraftTexture(game);
            else this.upload((AvelCustomTextureSlots.FileTexture) entry);
        }
    }

    public ChaosGpuTexture noiseTexture() {
        if (this.noise != null) return this.noise;
        ChaosGpuTexture packNoise = this.texturesByKey.get(PACK_NOISE_KEY);
        if (packNoise != null) {
            this.noise = packNoise;
        } else {
            this.noise = generateNoiseTexture();
            this.texturesByKey.put(GENERATED_NOISE_KEY, this.noise);
        }
        return this.noise;
    }

    /** Texture of a key {@link AvelCustomTextureSlots} answered; a game texture as the resource manager holds it now. */
    public ChaosGpuTexture texture(String key) {
        ChaosGpuTexture texture = this.texturesByKey.get(key);
        ResourceLocation location = this.minecraftTextures.get(texture);
        return location == null ? texture : this.executor.minecraftTexture(location);
    }

    public void close() {
        for (ChaosGpuTexture texture : this.texturesByKey.values()) {
            if (!this.minecraftTextures.containsKey(texture)) AvelGpuResources.closeIfOpen(texture);
        }
    }

    private ChaosGpuTexture generateNoiseTexture() {
        int size = Math.max(1, this.pack.constants().integer("noiseTextureResolution", DEFAULT_NOISE_RESOLUTION));
        ByteBuffer pixels = MemoryUtil.memAlloc(size * size * BYTES_PER_RGBA_PIXEL);
        try {
            Random random = new Random(NOISE_SEED);
            for (int i = 0; i < size * size; i++) {
                pixels.put((byte) random.nextInt(BYTE_VALUES))
                        .put((byte) random.nextInt(BYTE_VALUES))
                        .put((byte) random.nextInt(BYTE_VALUES))
                        .put(OPAQUE_ALPHA);
            }
            pixels.flip();
            ChaosGpuTexture texture = this.executor.createTexture2D("avel noisetex", ChaosGpuTextureFormat.RGBA8, size, size, 1);
            this.executor.writeTexture2D(texture, 0, 0, size, size, ChaosGpuTextureFormat.RGBA8, pixels);
            this.executor.setSampler(texture, ChaosGpuSampler.LINEAR_REPEAT);
            return texture;
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    private void loadMinecraftTexture(AvelCustomTextureSlots.GameTexture game) {
        ChaosGpuTexture texture = this.executor.minecraftTexture(game.location());
        this.minecraftTextures.put(texture, game.location());
        this.texturesByKey.put(game.key(), texture);
    }

    private void upload(AvelCustomTextureSlots.FileTexture file) {
        AvelPackTextures.Decoded decoded = file.decoded();
        AvelRawTexture raw = decoded.raw();
        int dimensions = file.dimensions();
        ChaosGpuTextureFormat format = raw == null ? ChaosGpuTextureFormat.RGBA8 : raw.format();
        String label = "avel " + file.key();
        ByteBuffer pixels = decoded.pixels();
        ChaosGpuTexture texture = switch (dimensions) {
            case 1 -> {
                ChaosGpuTexture line = this.executor.createTexture1D(label, format, decoded.width());
                this.executor.writeTexture1D(line, 0, decoded.width(), format, pixels);
                yield line;
            }
            case 3 -> {
                ChaosGpuTexture volume = this.executor.createTexture3D(label, format, decoded.width(), decoded.height(), raw.depth());
                this.executor.writeTexture3D(volume, 0, 0, 0, decoded.width(), decoded.height(), raw.depth(), format, pixels);
                yield volume;
            }
            default -> {
                ChaosGpuTexture plane = this.executor.createTexture2D(label, format, decoded.width(), decoded.height(), 1);
                this.executor.writeTexture2D(plane, 0, 0, decoded.width(), decoded.height(), format, pixels);
                yield plane;
            }
        };
        this.executor.setSampler(texture, decoded.sampler());
        this.texturesByKey.put(file.key(), texture);
    }
}
