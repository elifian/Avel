package dev.elifian.chaoslumen.common.runtime.texture;

import com.mojang.blaze3d.platform.NativeImage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.system.MemoryUtil;

final class LumenCustomTextures {
    private static final String PACK_NOISE_KEY = "texture.noise";
    private static final String GENERATED_NOISE_KEY = "lumen:noise";
    private static final long NOISE_SEED = 1L;
    private static final int DEFAULT_NOISE_RESOLUTION = 256;
    private static final int BYTE_VALUES = 256;
    private static final byte OPAQUE_ALPHA = (byte) 255;
    private static final int BYTES_PER_RGBA_PIXEL = 4;
    private static final int DEFAULT_DIMENSIONS = 2;
    private static final String DYNAMIC_TEXTURE_PREFIX = "dynamic/";
    private static final String SHADERS_DIRECTORY = "shaders";

    private final ChaosGpuExecutor executor;
    private final LumenPack pack;
    private final List<String> problems;
    private final Map<String, ChaosGpuTexture> texturesByKey = new HashMap<>();
    private final Map<ChaosGpuTexture, Integer> dimensionsByTexture = new IdentityHashMap<>();
    private ChaosGpuTexture noise;

    LumenCustomTextures(ChaosGpuExecutor executor, LumenPack pack, LumenPackSource source, List<String> problems) {
        this.executor = executor;
        this.pack = pack;
        this.problems = problems;
        for (Map.Entry<String, String> entry : pack.properties().textures().entrySet()) {
            loadTexture(entry.getKey(), entry.getValue(), source);
        }
    }

    ChaosGpuTexture noiseTexture() {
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

    ChaosGpuTexture textureFor(String stage, String sampler) {
        ChaosGpuTexture texture = this.texturesByKey.get(textureKey(stage, sampler));
        if (texture != null) {
            return texture;
        }
        String alias = colorBufferAlias(sampler);
        return alias == null ? null : this.texturesByKey.get(textureKey(stage, alias));
    }

    int dimensions(ChaosGpuTexture texture) {
        Integer dimensions = this.dimensionsByTexture.get(texture);
        return dimensions == null ? DEFAULT_DIMENSIONS : dimensions;
    }

    void close() {
        for (ChaosGpuTexture texture : this.texturesByKey.values()) {
            LumenGpuResources.closeIfOpen(texture);
        }
    }

    private static String textureKey(String stage, String sampler) {
        return "texture." + stage + "." + sampler;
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

    private void loadTexture(String key, String declaration, LumenPackSource source) {
        String[] fields = declaration.trim().split("\\s+");
        String path = fields[0];
        if (path.contains(":")) {
            loadMinecraftTexture(key, path);
            return;
        }
        boolean isRawTexture = fields.length > 1;
        loadPackTexture(key, declaration, path, isRawTexture, source);
    }

    private void loadMinecraftTexture(String key, String path) {
        ResourceLocation location = ResourceLocation.tryParse(path);
        if (location == null || location.getPath().startsWith(DYNAMIC_TEXTURE_PREFIX)) {
            this.problems.add(key + ": unsupported resource texture " + path);
            return;
        }
        this.texturesByKey.put(key, this.executor.minecraftTexture(location));
    }

    private void loadPackTexture(String key, String declaration, String path, boolean isRawTexture,
            LumenPackSource source) {
        String shadersPath = path.startsWith("/") ? SHADERS_DIRECTORY + path : SHADERS_DIRECTORY + "/" + path;
        try {
            byte[] bytes = readFirstExisting(source, shadersPath, path);
            if (bytes == null) {
                this.problems.add(key + ": missing texture " + path);
                return;
            }
            ChaosGpuTexture texture = isRawTexture
                    ? uploadRawTexture(key, LumenRawTexture.parse(declaration), bytes)
                    : uploadPng(key, bytes);
            this.executor.setSampler(texture, packTextureSampler(source.readBytes(shadersPath + ".mcmeta")));
            this.texturesByKey.put(key, texture);
        } catch (IOException | RuntimeException exception) {
            this.problems.add(key + ": cannot load " + path + " (" + exception.getMessage() + ")");
        }
    }

    private static byte[] readFirstExisting(LumenPackSource source, String preferredPath, String fallbackPath)
            throws IOException {
        byte[] bytes = source.readBytes(preferredPath);
        return bytes != null ? bytes : source.readBytes(fallbackPath);
    }

    private static ChaosGpuSampler packTextureSampler(byte[] mcmeta) {
        String json = mcmeta == null ? null : new String(mcmeta, StandardCharsets.UTF_8);
        boolean isBlurred = json != null && mcmetaFlag(json, "blur");
        boolean isClamped = json != null && mcmetaFlag(json, "clamp");
        if (isBlurred) {
            return isClamped ? ChaosGpuSampler.LINEAR_CLAMP : ChaosGpuSampler.LINEAR_REPEAT;
        }
        return isClamped ? ChaosGpuSampler.NEAREST_CLAMP : ChaosGpuSampler.NEAREST_REPEAT;
    }

    private static boolean mcmetaFlag(String json, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\"\\s*:\\s*(true|false)").matcher(json);
        return matcher.find() && matcher.group(1).equals("true");
    }

    private ChaosGpuTexture uploadRawTexture(String key, LumenRawTexture raw, byte[] bytes) {
        ByteBuffer pixels = raw.convert(bytes);
        String label = "lumen " + key;
        ChaosGpuTexture texture = switch (raw.dimensions()) {
            case 1 -> {
                ChaosGpuTexture line = this.executor.createTexture1D(label, raw.format(), raw.width());
                this.executor.writeTexture1D(line, 0, raw.width(), raw.format(), pixels);
                yield line;
            }
            case 3 -> {
                ChaosGpuTexture volume = this.executor.createTexture3D(label, raw.format(), raw.width(), raw.height(),
                        raw.depth());
                this.executor.writeTexture3D(volume, 0, 0, 0, raw.width(), raw.height(), raw.depth(), raw.format(),
                        pixels);
                yield volume;
            }
            default -> {
                ChaosGpuTexture plane = this.executor.createTexture2D(label, raw.format(), raw.width(), raw.height(),
                        1);
                this.executor.writeTexture2D(plane, 0, 0, raw.width(), raw.height(), raw.format(), pixels);
                yield plane;
            }
        };
        this.dimensionsByTexture.put(texture, raw.dimensions());
        return texture;
    }

    private ChaosGpuTexture uploadPng(String key, byte[] bytes) throws IOException {
        try (NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes))) {
            int width = image.getWidth();
            int height = image.getHeight();
            ByteBuffer pixels = MemoryUtil.memAlloc(width * height * BYTES_PER_RGBA_PIXEL);
            try {
                copyAsRgbaBytes(image, pixels);
                ChaosGpuTexture texture = this.executor.createTexture2D("lumen " + key, ChaosGpuTextureFormat.RGBA8,
                        width, height, 1);
                this.executor.writeTexture2D(texture, 0, 0, width, height, ChaosGpuTextureFormat.RGBA8, pixels);
                return texture;
            } finally {
                MemoryUtil.memFree(pixels);
            }
        }
    }

    private static void copyAsRgbaBytes(NativeImage image, ByteBuffer pixels) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                putAbgrAsRgba(pixels, image.getPixelRGBA(x, y));
            }
        }
        pixels.flip();
    }

    private static void putAbgrAsRgba(ByteBuffer pixels, int abgr) {
        byte red = (byte) abgr;
        byte green = (byte) (abgr >> 8);
        byte blue = (byte) (abgr >> 16);
        byte alpha = (byte) (abgr >>> 24);
        pixels.put(red).put(green).put(blue).put(alpha);
    }
}
