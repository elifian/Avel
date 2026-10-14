package dev.elifian.chaoslumen.common.runtime.texture;

import com.mojang.blaze3d.platform.NativeImage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LumenPackTextures {
    public static final LumenPackTextures NONE = new LumenPackTextures(Map.of(), List.of());

    private static final String SHADERS_DIRECTORY = "shaders";
    private static final int BYTES_PER_RGBA_PIXEL = 4;

    private final Map<String, Decoded> texturesByKey;
    private final List<String> problems;

    private LumenPackTextures(Map<String, Decoded> texturesByKey, List<String> problems) {
        this.texturesByKey = texturesByKey;
        this.problems = problems;
    }

    public static LumenPackTextures read(LumenPack pack, LumenPackSource source) {
        Map<String, Decoded> textures = new HashMap<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> entry : pack.properties().textures().entrySet()) {
            String key = entry.getKey();
            String declaration = entry.getValue();
            String[] fields = declaration.trim().split("\\s+");
            String path = fields[0];
            if (path.contains(":")) {
                continue;
            }
            String shadersPath = path.startsWith("/") ? SHADERS_DIRECTORY + path : SHADERS_DIRECTORY + "/" + path;
            try {
                byte[] bytes = readFirstExisting(source, shadersPath, path);
                if (bytes == null) {
                    problems.add(key + ": missing texture " + path);
                    continue;
                }
                ChaosGpuSampler sampler = sampler(source.readBytes(shadersPath + ".mcmeta"));
                textures.put(key, fields.length > 1 ? decodeRaw(LumenRawTexture.parse(declaration), bytes, sampler)
                        : decodePng(bytes, sampler));
            } catch (IOException | RuntimeException exception) {
                problems.add(key + ": cannot load " + path + " (" + exception.getMessage() + ")");
            }
        }
        return new LumenPackTextures(textures, problems);
    }

    Decoded texture(String key) {
        return this.texturesByKey.get(key);
    }

    List<String> problems() {
        return this.problems;
    }

    private static byte[] readFirstExisting(LumenPackSource source, String preferredPath, String fallbackPath)
            throws IOException {
        byte[] bytes = source.readBytes(preferredPath);
        return bytes != null ? bytes : source.readBytes(fallbackPath);
    }

    private static ChaosGpuSampler sampler(byte[] mcmeta) {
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

    private static Decoded decodeRaw(LumenRawTexture raw, byte[] bytes, ChaosGpuSampler sampler) {
        return new Decoded(raw, raw.width(), raw.height(), raw.convert(bytes), sampler);
    }

    private static Decoded decodePng(byte[] bytes, ChaosGpuSampler sampler) throws IOException {
        try (NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes))) {
            return new Decoded(null, image.getWidth(), image.getHeight(), rgbaPixels(image), sampler);
        }
    }

    public static ByteBuffer rgbaPixels(NativeImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * BYTES_PER_RGBA_PIXEL)
                .order(ByteOrder.nativeOrder());
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int abgr = image.getPixelRGBA(x, y);
                pixels.put((byte) abgr).put((byte) (abgr >> 8)).put((byte) (abgr >> 16)).put((byte) (abgr >>> 24));
            }
        }
        return pixels.flip();
    }

    record Decoded(LumenRawTexture raw, int width, int height, ByteBuffer pixels, ChaosGpuSampler sampler) {
    }
}
