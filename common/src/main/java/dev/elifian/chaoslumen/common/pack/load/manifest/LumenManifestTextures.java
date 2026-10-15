package dev.elifian.chaoslumen.common.pack.load.manifest;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives.BoundResource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class LumenManifestTextures {
    private static final String UNIFORM_PREFIX = "lumenTexture_";
    private static final String SHADERS_FOLDER = "shaders/";
    private static final String RESOURCE_SEPARATOR = ":";
    private static final Set<String> TEXTURE_KEYS = Set.of("file", "format", "size", "pixelFormat", "pixelType");
    private static final Set<String> RAW_KEYS = Set.of("format", "size", "pixelFormat", "pixelType");
    private static final int MAX_SIZE_COMPONENTS = 3;

    private LumenManifestTextures() {
    }

    static Map<String, BoundResource> read(LumenManifestObject section, Predicate<String> isUsableName,
            Set<String> packFiles, Map<String, String> entries) {
        Map<String, BoundResource> textures = new LinkedHashMap<>();
        for (String name : section.keys()) {
            if (!isUsableName.test(name)) {
                section.problem(name, "is not a usable texture name; it is taken by another resource or a "
                        + "built-in sampler");
                continue;
            }
            LumenManifestObject definition = section.isString(name) ? null : section.object(name);
            String file = definition == null ? section.string(name, null) : definition.string("file", null);
            if (file == null) {
                definition.problem("file", "is required");
                continue;
            }
            if (!file.contains(RESOURCE_SEPARATOR) && !packFiles.contains(SHADERS_FOLDER + stripSlash(file))) {
                section.problem(name, file + " is not in the pack's shaders folder");
                continue;
            }
            if (definition != null) {
                definition.rejectKeysOtherThan(TEXTURE_KEYS);
            }
            String uniform = UNIFORM_PREFIX + name;
            if (definition == null || RAW_KEYS.stream().noneMatch(definition::has)) {
                entries.put("customTexture." + uniform, file);
                textures.put(name, new BoundResource(uniform, "sampler2D", null));
                continue;
            }
            BoundResource raw = rawTexture(definition, file, uniform, entries);
            if (raw != null) {
                textures.put(name, raw);
            }
        }
        return textures;
    }

    private static BoundResource rawTexture(LumenManifestObject definition, String file, String uniform,
            Map<String, String> entries) {
        if (file.contains(RESOURCE_SEPARATOR)) {
            definition.problem("file", "must be in the pack; raw textures can't come from resource locations");
            return null;
        }
        String formatName = definition.string("format", null);
        ChaosGpuTextureFormat format = formatName == null ? null : format(formatName);
        if (format == null) {
            definition.problem("format", (formatName == null ? "is required" : formatName
                    + " is not a texture format") + " for a raw texture file");
            return null;
        }
        List<String> size = definition.literals("size");
        boolean isValidSize = !size.isEmpty() && size.size() <= MAX_SIZE_COMPONENTS
                && size.stream().allMatch(value -> value.matches("[1-9][0-9]*"));
        if (!isValidSize) {
            definition.problem("size", "must be one to three whole numbers above zero");
            return null;
        }
        String pixelFormat = definition.string("pixelFormat", null);
        String pixelType = definition.string("pixelType", null);
        if (pixelFormat == null || pixelType == null) {
            definition.problem(pixelFormat == null ? "pixelFormat" : "pixelType", "is required for a raw texture file");
            return null;
        }
        String shape = size.size() + "D";
        entries.put("customTexture." + uniform, file + " TEXTURE_" + shape + " " + format.name() + " "
                + String.join(" ", size) + " " + pixelFormat + " " + pixelType);
        return new BoundResource(uniform, LumenManifestImages.typePrefix(format) + "sampler" + shape, null);
    }

    static ChaosGpuTextureFormat format(String name) {
        try {
            return ChaosGpuTextureFormat.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknownFormat) {
            return null;
        }
    }

    private static String stripSlash(String file) {
        return file.startsWith("/") ? file.substring(1) : file;
    }
}
