package dev.elifian.chaoslumen.common.pack.load.manifest;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives.BoundResource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class LumenManifestImages {
    private static final String IMAGE_UNIFORM_PREFIX = "lumenImage_";
    private static final String SAMPLER_UNIFORM_PREFIX = "lumenSampler_";
    private static final Set<String> IMAGE_KEYS = Set.of("format", "size", "scale", "clear");
    private static final String PACKED_RGB_WITH_ALPHA = "RGB10_A2";
    private static final int MIN_SIZE_COMPONENTS = 2;
    private static final int MAX_SIZE_COMPONENTS = 3;
    private static final int SCALE_COMPONENTS = 2;

    private LumenManifestImages() {
    }

    static Map<String, Image> read(LumenManifestObject section, Predicate<String> isUsableName,
            Map<String, String> entries) {
        Map<String, Image> images = new LinkedHashMap<>();
        for (String name : section.keys()) {
            if (!isUsableName.test(name)) {
                section.problem(name, "is not a usable image name; it is taken by a target or a built-in sampler");
                continue;
            }
            LumenManifestObject definition = section.object(name);
            definition.rejectKeysOtherThan(IMAGE_KEYS);
            ChaosGpuTextureFormat format = format(definition);
            String size = size(definition);
            if (format == null || size == null) {
                continue;
            }
            boolean shouldClear = !definition.has("clear") || definition.literal("clear", "true").equals("true");
            if (definition.has("clear") && !LumenManifestObject.isBoolean(definition.get("clear"))) {
                definition.problem("clear", "must be true or false");
            }
            boolean is3D = definition.has("size") && definition.literals("size").size() == MAX_SIZE_COMPONENTS;
            Image image = new Image(name, format, is3D, shouldClear);
            entries.put("image." + image.imageUniform(), image.samplerUniform() + " " + format.name() + " "
                    + format.name() + " " + format.name() + " " + shouldClear + " " + size);
            images.put(name, image);
        }
        return images;
    }

    private static ChaosGpuTextureFormat format(LumenManifestObject definition) {
        String name = definition.string("format", ChaosGpuTextureFormat.RGBA8.name());
        ChaosGpuTextureFormat format;
        try {
            format = ChaosGpuTextureFormat.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknownFormat) {
            definition.problem("format", name + " is not a texture format");
            return null;
        }
        String formatName = format.name();
        boolean isThreeChannel = formatName.startsWith("RGB") && !formatName.startsWith("RGBA")
                && !formatName.equals(PACKED_RGB_WITH_ALPHA);
        if (isThreeChannel || format.isDepth()) {
            definition.problem("format", formatName + " cannot be written by shaders; use a 1, 2 or 4 channel format");
            return null;
        }
        return format;
    }

    private static String size(LumenManifestObject definition) {
        if (definition.has("size") == definition.has("scale")) {
            definition.problem("size", "and scale: set exactly one of them");
            return null;
        }
        if (definition.has("scale")) {
            List<String> scale = definition.literals("scale");
            if (scale.size() != SCALE_COMPONENTS || !scale.stream().allMatch(LumenManifestImages::isPositiveNumber)) {
                definition.problem("scale", "must be two positive numbers, a fraction of the render size");
                return null;
            }
            return "true " + String.join(" ", scale);
        }
        List<String> size = definition.literals("size");
        boolean isValid = size.size() >= MIN_SIZE_COMPONENTS && size.size() <= MAX_SIZE_COMPONENTS
                && size.stream().allMatch(value -> value.matches("[1-9][0-9]*"));
        if (!isValid) {
            definition.problem("size", "must be two or three whole numbers above zero");
            return null;
        }
        return "false " + String.join(" ", size);
    }

    static boolean isPositiveNumber(String value) {
        try {
            return Float.parseFloat(value) > 0.0f;
        } catch (NumberFormatException notANumber) {
            return false;
        }
    }

    static String typePrefix(ChaosGpuTextureFormat format) {
        String formatName = format.name();
        if (formatName.endsWith("UI")) {
            return "u";
        }
        return formatName.endsWith("I") ? "i" : "";
    }

    record Image(String name, ChaosGpuTextureFormat format, boolean is3D, boolean shouldClear) {
        String imageUniform() {
            return IMAGE_UNIFORM_PREFIX + this.name;
        }

        String samplerUniform() {
            return SAMPLER_UNIFORM_PREFIX + this.name;
        }

        BoundResource sampled() {
            return new BoundResource(samplerUniform(), typePrefix(this.format) + "sampler" + shape(), null);
        }

        BoundResource written() {
            return new BoundResource(imageUniform(), typePrefix(this.format) + "image" + shape(),
                    this.format.name().toLowerCase(Locale.ROOT));
        }

        private String shape() {
            return this.is3D ? "3D" : "2D";
        }
    }
}
