package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.avel.common.Avel;
import java.util.Locale;
import java.util.Map;

public final class AvelTextureFormats {
    private static final Map<String, ChaosGpuTextureFormat> ALIASES = Map.ofEntries(
            Map.entry("RGBA", ChaosGpuTextureFormat.RGBA8),
            Map.entry("RGBA8_UNORM", ChaosGpuTextureFormat.RGBA8),
            Map.entry("RGB", ChaosGpuTextureFormat.RGB8),
            Map.entry("RGB8_UNORM", ChaosGpuTextureFormat.RGB8),
            Map.entry("RG", ChaosGpuTextureFormat.RG8),
            Map.entry("R", ChaosGpuTextureFormat.R8),
            Map.entry("RED", ChaosGpuTextureFormat.R8),
            Map.entry("RGB8_SNORM", ChaosGpuTextureFormat.RGBA8_SNORM),
            Map.entry("RG8_SNORM", ChaosGpuTextureFormat.RGBA8_SNORM),
            Map.entry("R8_SNORM", ChaosGpuTextureFormat.RGBA8_SNORM),
            Map.entry("RGBA16_SNORM", ChaosGpuTextureFormat.RGBA8_SNORM),
            Map.entry("RGB16_SNORM", ChaosGpuTextureFormat.RGBA8_SNORM),
            Map.entry("RGBA2", ChaosGpuTextureFormat.RGBA8),
            Map.entry("RGBA4", ChaosGpuTextureFormat.RGBA8),
            Map.entry("RGB5_A1", ChaosGpuTextureFormat.RGBA8),
            Map.entry("R16_SNORM", ChaosGpuTextureFormat.RGBA16F),
            Map.entry("RG16_SNORM", ChaosGpuTextureFormat.RGBA16F));
    private static final String SIGNED_INTEGER_SUFFIX = "I";
    private static final String UNSIGNED_INTEGER_SUFFIX = "UI";
    private static final int BITS_PER_INT = 32;

    private AvelTextureFormats() {
    }

    public static ChaosGpuTextureFormat parse(String name, ChaosGpuTextureFormat fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        String upperCaseName = name.trim().toUpperCase(Locale.ROOT);
        ChaosGpuTextureFormat alias = ALIASES.get(upperCaseName);
        if (alias != null) {
            return alias;
        }
        try {
            return ChaosGpuTextureFormat.valueOf(upperCaseName);
        } catch (IllegalArgumentException exception) {
            Avel.LOGGER.warn("Unsupported texture format {}, using {}", name, fallback);
            return fallback;
        }
    }

    static boolean isInteger(ChaosGpuTextureFormat format) {
        String name = format.name();
        return name.endsWith(UNSIGNED_INTEGER_SUFFIX) || name.endsWith(SIGNED_INTEGER_SUFFIX);
    }

    static String glslTypePrefix(ChaosGpuTextureFormat format) {
        String name = format.name();
        if (name.endsWith(UNSIGNED_INTEGER_SUFFIX)) {
            return "u";
        }
        return name.endsWith(SIGNED_INTEGER_SUFFIX) ? "i" : "";
    }

    static ChaosGpuSampler clampedSampler(ChaosGpuTextureFormat format) {
        return isInteger(format) ? ChaosGpuSampler.NEAREST_CLAMP : ChaosGpuSampler.LINEAR_CLAMP;
    }

    static ChaosGpuSampler.Filter filterFor(boolean isNearest) {
        return isNearest ? ChaosGpuSampler.Filter.NEAREST : ChaosGpuSampler.Filter.LINEAR;
    }

    static int fullMipChainLength(int largestDimension) {
        return BITS_PER_INT - Integer.numberOfLeadingZeros(Math.max(1, largestDimension));
    }
}
