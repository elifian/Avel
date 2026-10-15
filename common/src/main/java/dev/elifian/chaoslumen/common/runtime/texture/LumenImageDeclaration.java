package dev.elifian.chaoslumen.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTextureFormats;

public record LumenImageDeclaration(String name, String samplerName, ChaosGpuTextureFormat format, boolean shouldClear,
        boolean followsRenderSize, float widthScale, float heightScale, boolean is3D, int width, int height,
        int depth) {
    private static final int SAMPLER_FIELD = 0;
    private static final int INTERNAL_FORMAT_FIELD = 2;
    private static final int CLEAR_FIELD = 4;
    private static final int RELATIVE_FIELD = 5;
    private static final int WIDTH_FIELD = 6;
    private static final int HEIGHT_FIELD = 7;
    private static final int DEPTH_FIELD = 8;
    private static final int REQUIRED_FIELDS = 8;
    private static final String NO_SAMPLER = "none";

    public static LumenImageDeclaration parse(String name, String declaration) {
        String[] fields = declaration.trim().split("\\s+");
        if (fields.length < REQUIRED_FIELDS) {
            throw new IllegalArgumentException("malformed image declaration");
        }
        ChaosGpuTextureFormat format = LumenTextureFormats.parse(fields[INTERNAL_FORMAT_FIELD], null);
        if (format == null) {
            throw new IllegalArgumentException("unsupported format " + fields[INTERNAL_FORMAT_FIELD]);
        }
        try {
            return parseSize(name, fields, format);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("malformed size");
        }
    }

    public boolean hasSampler() {
        return !this.samplerName.equalsIgnoreCase(NO_SAMPLER);
    }

    private static LumenImageDeclaration parseSize(String name, String[] fields, ChaosGpuTextureFormat format) {
        String sampler = fields[SAMPLER_FIELD];
        boolean shouldClear = Boolean.parseBoolean(fields[CLEAR_FIELD]);
        if (Boolean.parseBoolean(fields[RELATIVE_FIELD])) {
            return new LumenImageDeclaration(name, sampler, format, shouldClear, true,
                    Float.parseFloat(fields[WIDTH_FIELD]), Float.parseFloat(fields[HEIGHT_FIELD]), false, 0, 0, 0);
        }
        boolean is3D = fields.length > DEPTH_FIELD;
        int width = Integer.parseInt(fields[WIDTH_FIELD]);
        int height = Integer.parseInt(fields[HEIGHT_FIELD]);
        int depth = is3D ? Integer.parseInt(fields[DEPTH_FIELD]) : 1;
        return new LumenImageDeclaration(name, sampler, format, shouldClear, false, 0.0f, 0.0f, is3D, width, height,
                depth);
    }
}
