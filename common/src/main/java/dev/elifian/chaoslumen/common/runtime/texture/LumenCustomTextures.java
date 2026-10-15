package dev.elifian.chaoslumen.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.system.MemoryUtil;

public final class LumenCustomTextures {
    private static final String PACK_NOISE_KEY = "texture.noise";
    private static final String GENERATED_NOISE_KEY = "lumen:noise";
    private static final long NOISE_SEED = 1L;
    private static final int DEFAULT_NOISE_RESOLUTION = 256;
    private static final int BYTE_VALUES = 256;
    private static final byte OPAQUE_ALPHA = (byte) 255;
    private static final int BYTES_PER_RGBA_PIXEL = 4;
    private static final int DEFAULT_DIMENSIONS = 2;
    private static final int UNTYPED = 0;
    private static final String TEXTURE_KEY_PREFIX = "texture.";
    private static final String CUSTOM_TEXTURE_KEY_PREFIX = "customTexture.";
    private static final String EVERY_STAGE = "";
    private static final String DYNAMIC_TEXTURE_PREFIX = "dynamic/";

    private final ChaosGpuExecutor executor;
    private final LumenPack pack;
    private final List<String> problems;
    private final Map<String, ChaosGpuTexture> texturesByKey = new HashMap<>();
    private final Map<SamplerSlot, ChaosGpuTexture> texturesBySlot = new HashMap<>();
    private final Set<ChaosGpuTexture> minecraftTextures = new HashSet<>();
    private ChaosGpuTexture noise;

    public LumenCustomTextures(ChaosGpuExecutor executor, LumenPack pack, LumenPackTextures files,
            List<String> problems) {
        this.executor = executor;
        this.pack = pack;
        this.problems = problems;
        problems.addAll(files.problems());
        for (Map.Entry<String, String> entry : pack.properties().textures().entrySet()) {
            String key = entry.getKey();
            String path = entry.getValue().trim().split("\\s+")[0];
            if (path.contains(":")) {
                loadMinecraftTexture(key, path);
            } else {
                LumenPackTextures.Decoded decoded = files.texture(key);
                if (decoded != null) {
                    upload(key, decoded);
                }
            }
        }
    }

    public ChaosGpuTexture noiseTexture() {
        if (this.noise != null) {
            return this.noise;
        }
        ChaosGpuTexture packNoise = this.texturesByKey.get(PACK_NOISE_KEY);
        if (packNoise != null) {
            this.noise = packNoise;
        } else {
            this.noise = generateNoiseTexture();
            this.texturesByKey.put(GENERATED_NOISE_KEY, this.noise);
        }
        return this.noise;
    }

    public ChaosGpuTexture textureFor(String stage, String sampler) {
        ChaosGpuTexture texture = untypedTexture(stage, sampler);
        return texture != null ? texture : untypedTexture(EVERY_STAGE, sampler);
    }

    public ChaosGpuTexture typedTextureFor(String stage, String sampler, int dimensions) {
        ChaosGpuTexture texture = this.texturesBySlot.get(new SamplerSlot(stage, sampler, dimensions));
        return texture != null ? texture : this.texturesBySlot.get(new SamplerSlot(EVERY_STAGE, sampler, dimensions));
    }

    private ChaosGpuTexture untypedTexture(String stage, String sampler) {
        ChaosGpuTexture texture = this.texturesBySlot.get(new SamplerSlot(stage, sampler, UNTYPED));
        if (texture != null) {
            return texture;
        }
        String alias = colorBufferAlias(sampler);
        return alias == null ? null : this.texturesBySlot.get(new SamplerSlot(stage, alias, UNTYPED));
    }

    public void close() {
        for (ChaosGpuTexture texture : this.texturesByKey.values()) {
            if (!this.minecraftTextures.contains(texture)) {
                LumenGpuResources.closeIfOpen(texture);
            }
        }
    }

    private void register(String key, ChaosGpuTexture texture, int dimensions) {
        this.texturesByKey.put(key, texture);
        if (key.startsWith(CUSTOM_TEXTURE_KEY_PREFIX)) {
            String sampler = key.substring(CUSTOM_TEXTURE_KEY_PREFIX.length());
            this.texturesBySlot.put(new SamplerSlot(EVERY_STAGE, sampler, dimensions), texture);
            return;
        }
        String[] stageAndSampler = key.substring(TEXTURE_KEY_PREFIX.length()).split("\\.");
        if (stageAndSampler.length > 1) {
            this.texturesBySlot.put(new SamplerSlot(stageAndSampler[0], stageAndSampler[1], dimensions), texture);
        }
    }

    private static String colorBufferAlias(String sampler) {
        int legacyIndex = LumenTargets.legacyColorBufferIndex(sampler);
        if (legacyIndex >= 0) {
            return "colortex" + legacyIndex;
        }
        if (!sampler.startsWith("colortex")) {
            return null;
        }
        int index = LumenTargets.parseBufferIndex(sampler.substring("colortex".length()));
        return index >= 0 ? LumenTargets.legacyColorBufferName(index) : null;
    }

    private ChaosGpuTexture generateNoiseTexture() {
        int size = Math.max(1, this.pack.constants().integer("noiseTextureResolution", DEFAULT_NOISE_RESOLUTION));
        ByteBuffer pixels = MemoryUtil.memAlloc(size * size * BYTES_PER_RGBA_PIXEL);
        try {
            Random random = new Random(NOISE_SEED);
            for (int i = 0; i < size * size; i++) {
                pixels.put((byte) random.nextInt(BYTE_VALUES)).put((byte) random.nextInt(BYTE_VALUES))
                        .put((byte) random.nextInt(BYTE_VALUES)).put(OPAQUE_ALPHA);
            }
            pixels.flip();
            ChaosGpuTexture texture = this.executor.createTexture2D("lumen noisetex", ChaosGpuTextureFormat.RGBA8,
                    size, size, 1);
            this.executor.writeTexture2D(texture, 0, 0, size, size, ChaosGpuTextureFormat.RGBA8, pixels);
            this.executor.setSampler(texture, ChaosGpuSampler.LINEAR_REPEAT);
            return texture;
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    private void loadMinecraftTexture(String key, String path) {
        ResourceLocation location = ResourceLocation.tryParse(path);
        if (location == null || location.getPath().startsWith(DYNAMIC_TEXTURE_PREFIX)) {
            this.problems.add(key + ": unsupported resource texture " + path);
            return;
        }
        ChaosGpuTexture texture = this.executor.minecraftTexture(location);
        this.minecraftTextures.add(texture);
        register(key, texture, UNTYPED);
    }

    private void upload(String key, LumenPackTextures.Decoded decoded) {
        LumenRawTexture raw = decoded.raw();
        int dimensions = raw == null ? DEFAULT_DIMENSIONS : raw.dimensions();
        ChaosGpuTextureFormat format = raw == null ? ChaosGpuTextureFormat.RGBA8 : raw.format();
        String label = "lumen " + key;
        ByteBuffer pixels = decoded.pixels();
        ChaosGpuTexture texture = switch (dimensions) {
            case 1 -> {
                ChaosGpuTexture line = this.executor.createTexture1D(label, format, decoded.width());
                this.executor.writeTexture1D(line, 0, decoded.width(), format, pixels);
                yield line;
            }
            case 3 -> {
                ChaosGpuTexture volume = this.executor.createTexture3D(label, format, decoded.width(),
                        decoded.height(), raw.depth());
                this.executor.writeTexture3D(volume, 0, 0, 0, decoded.width(), decoded.height(), raw.depth(), format,
                        pixels);
                yield volume;
            }
            default -> {
                ChaosGpuTexture plane = this.executor.createTexture2D(label, format, decoded.width(), decoded.height(),
                        1);
                this.executor.writeTexture2D(plane, 0, 0, decoded.width(), decoded.height(), format, pixels);
                yield plane;
            }
        };
        this.executor.setSampler(texture, decoded.sampler());
        register(key, texture, raw == null ? UNTYPED : dimensions);
    }

    private record SamplerSlot(String stage, String sampler, int dimensions) {
    }
}
