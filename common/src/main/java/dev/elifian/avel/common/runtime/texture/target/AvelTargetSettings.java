package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.runtime.AvelGpuCapabilities;
import dev.elifian.avel.common.runtime.texture.AvelImageDeclaration;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Render target settings of a classic pack, parsed once: color buffer formats, clears and sizes, the shadow map
 * resolution and flags, and the declared images. The graph import reads them
 * through the Iris facts.
 */
public final class AvelTargetSettings {
    public static final int COLOR_BUFFERS = 32;
    public static final int SHADOW_COLOR_BUFFERS = 8;
    public static final int SHADOW_DEPTH_TEXTURES = 2;
    private static final List<String> LEGACY_COLOR_BUFFER_NAMES = List.of("gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4");
    private static final int MAX_BUFFER_INDEX_DIGITS = 2;
    private static final String IMAGE_PREFIX = "image.";
    private static final int OPAQUE_DEPTH_INDEX = 0;
    private static final int MIN_SHADOW_RESOLUTION = 16;
    private static final int DEFAULT_SHADOW_RESOLUTION = 1024;
    private static final String RESOLUTION_CONSTANT = "shadowMapResolution";
    private static final String[] FEATURE_LIST_KEYS = {"iris.features.required", "iris.features.optional"};

    private final AvelPackConstants constants;
    private final AvelColorBufferSpec[] colors = new AvelColorBufferSpec[COLOR_BUFFERS];
    private final AvelGraphSize[] colorSizes = new AvelGraphSize[COLOR_BUFFERS];
    private final int shadowResolution;
    private final ChaosGpuTextureFormat[] shadowColorFormats = new ChaosGpuTextureFormat[SHADOW_COLOR_BUFFERS];
    private final boolean[] shadowColorClears = new boolean[SHADOW_COLOR_BUFFERS];
    private final float[][] shadowColorClearColors = new float[SHADOW_COLOR_BUFFERS][];
    private final boolean[] shadowColorMipmaps = new boolean[SHADOW_COLOR_BUFFERS];
    private final boolean[] shadowColorNearest = new boolean[SHADOW_COLOR_BUFFERS];
    private final boolean[] shadowDepthMipmaps = new boolean[SHADOW_DEPTH_TEXTURES];
    private final boolean[] shadowDepthNearest = new boolean[SHADOW_DEPTH_TEXTURES];
    private final boolean[] shadowHardwareFiltering = new boolean[SHADOW_DEPTH_TEXTURES];
    private final boolean usesSeparateHardwareSamplers;
    private final List<AvelImageDeclaration> images;

    AvelTargetSettings(AvelPack pack, AvelRenderableFormats renderableFormats, int maxShadowResolution, boolean hasShaderImages, Consumer<String> problems) {
        this.constants = pack.constants();
        Map<String, String> renderTargets = pack.properties().renderTargets();
        for (int i = 0; i < COLOR_BUFFERS; i++) {
            this.colors[i] = AvelColorBufferSpec.fromConstants(this.constants, i, renderableFormats);
            this.colorSizes[i] = colorSize(renderTargets, i, problems);
        }
        this.shadowResolution = shadowResolution(maxShadowResolution, problems);
        for (int i = 0; i < SHADOW_COLOR_BUFFERS; i++) {
            String prefix = "shadowcolor" + i;
            ChaosGpuTextureFormat parsedFormat = AvelTextureFormats.parse(this.constants.raw(prefix + "Format"), ChaosGpuTextureFormat.RGBA8);
            this.shadowColorFormats[i] = renderableFormats.resolve(prefix + "Format", parsedFormat);
            this.shadowColorClears[i] = this.constants.flag(prefix + "Clear", true);
            float[] clearColor = AvelColorBufferSpec.parseVec4(this.constants.raw(prefix + "ClearColor"));
            this.shadowColorClearColors[i] = clearColor == null ? new float[] {1, 1, 1, 1} : clearColor;
            this.shadowColorMipmaps[i] = lastDefinedFlag("generateShadowColorMipmap", prefix + "Mipmap", "shadowColor" + i + "Mipmap");
            this.shadowColorNearest[i] = lastDefinedFlag(prefix + "Nearest", "shadowColor" + i + "Nearest", "shadowColor" + i + "MinMagNearest") || AvelTextureFormats.isInteger(this.shadowColorFormats[i]);
        }
        for (int i = 0; i < SHADOW_DEPTH_TEXTURES; i++) {
            this.shadowHardwareFiltering[i] = lastDefinedFlag("shadowHardwareFiltering", "shadowHardwareFiltering" + i);
            this.shadowDepthMipmaps[i] = !this.shadowHardwareFiltering[i] && lastDefinedFlag("generateShadowMipmap", i == OPAQUE_DEPTH_INDEX ? "shadowtexMipmap" : null, "shadowtex" + i + "Mipmap");
            this.shadowDepthNearest[i] = lastDefinedFlag(i == OPAQUE_DEPTH_INDEX ? "shadowtexNearest" : null, "shadowtex" + i + "Nearest", "shadow" + i + "MinMagNearest");
        }
        this.usesSeparateHardwareSamplers = requestsFeature(pack.properties().raw(), "SEPARATE_HARDWARE_SAMPLERS");
        this.images = images(pack.properties().flags(), hasShaderImages, problems);
    }

    /** Settings for a GPU: its renderable formats, texture size limit and shader image support. */
    public static AvelTargetSettings of(ChaosGpuExecutor executor, AvelPack pack, int maxShadowMapResolution, Consumer<String> problems) {
        return new AvelTargetSettings(pack, AvelRenderableFormats.of(executor, problems), Math.min(maxShadowMapResolution, executor.maxTextureSize()), AvelGpuCapabilities.hasCustomImages(executor), problems);
    }

    public static int legacyColorBufferIndex(String name) {
        return LEGACY_COLOR_BUFFER_NAMES.indexOf(name);
    }

    /** Index of a buffer name suffix of one or two digits, -1 for anything else. */
    public static int parseBufferIndex(String digits) {
        if (digits.isEmpty() || digits.length() > MAX_BUFFER_INDEX_DIGITS) return -1;
        for (int i = 0; i < digits.length(); i++) {
            if (!Character.isDigit(digits.charAt(i))) return -1;
        }
        return Integer.parseInt(digits);
    }

    public static String legacyColorBufferName(int index) {
        return index < LEGACY_COLOR_BUFFER_NAMES.size() ? LEGACY_COLOR_BUFFER_NAMES.get(index) : null;
    }

    AvelColorBufferSpec color(int index) {
        return this.colors[index];
    }

    public ChaosGpuTextureFormat colorFormat(int index) {
        return this.colors[index].format();
    }

    /** Integer formats can't be filtered, so their buffers sample nearest. */
    public boolean isColorNearest(int index) {
        return AvelTextureFormats.isInteger(this.colors[index].format());
    }

    public boolean colorClears(int index) {
        return this.colors[index].shouldClear();
    }

    public float[] colorClearColor(int index) {
        return this.colors[index].clearColor();
    }

    public boolean hasExplicitColorClearColor(int index) {
        return this.colors[index].hasExplicitClearColor();
    }

    /** Declared {@code size.buffer} of a color buffer: render size, a fraction of it, or fixed pixels. */
    public AvelGraphSize colorSize(int index) {
        return this.colorSizes[index];
    }

    public int shadowResolution() {
        return this.shadowResolution;
    }

    /** The resolution constant the programs compile with, when the GPU limit lowered the declared one. */
    public Map<String, String> constantOverrides() {
        boolean isDeclared = this.constants.raw(RESOLUTION_CONSTANT) != null;
        float declaredResolution = this.constants.number(RESOLUTION_CONSTANT, Float.NaN);
        if (!isDeclared || declaredResolution == this.shadowResolution) return Map.of();
        return Map.of(RESOLUTION_CONSTANT, Integer.toString(this.shadowResolution));
    }

    public ChaosGpuTextureFormat shadowColorFormat(int index) {
        return this.shadowColorFormats[index];
    }

    public boolean shadowColorClears(int index) {
        return this.shadowColorClears[index];
    }

    public float[] shadowColorClearColor(int index) {
        return this.shadowColorClearColors[index];
    }

    public boolean isShadowColorMipmapped(int index) {
        return this.shadowColorMipmaps[index];
    }

    /** Nearest filtering of a shadow color buffer, always for integer formats. */
    public boolean isShadowColorNearest(int index) {
        return this.shadowColorNearest[index];
    }

    /** Never with hardware filtering, whose comparison sampler can't take mipmaps. */
    public boolean isShadowDepthMipmapped(int index) {
        return this.shadowDepthMipmaps[index];
    }

    public boolean isShadowDepthNearest(int index) {
        return this.shadowDepthNearest[index];
    }

    /** SEPARATE_HARDWARE_SAMPLERS: shadowtexNHW samples a comparing copy while shadowtexN keeps plain depth. */
    public boolean usesSeparateHardwareSamplers() {
        return this.usesSeparateHardwareSamplers;
    }

    /** Parsed {@code image.*} declarations; none when the GPU has no shader images. */
    public List<AvelImageDeclaration> images() {
        return this.images;
    }

    private static AvelGraphSize colorSize(Map<String, String> renderTargets, int index, Consumer<String> problems) {
        String declaration = renderTargets.get("size.buffer.colortex" + index);
        String legacyName = legacyColorBufferName(index);
        if (declaration == null && legacyName != null) declaration = renderTargets.get("size.buffer." + legacyName);
        if (declaration == null) return AvelGraphSize.RENDER;
        String[] fields = declaration.trim().split("\\s+");
        if (fields.length < 2) return AvelGraphSize.RENDER;
        try {
            if (fields[0].contains(".") || fields[1].contains(".")) {
                float x = Float.parseFloat(fields[0]);
                float y = Float.parseFloat(fields[1]);
                return x == 1.0f && y == 1.0f ? AvelGraphSize.RENDER : new AvelGraphSize.Scaled(x, y);
            }
            return new AvelGraphSize.Fixed(Math.max(1, Integer.parseInt(fields[0])), Math.max(1, Integer.parseInt(fields[1])), 1);
        } catch (NumberFormatException exception) {
            problems.accept("Malformed size.buffer.colortex" + index + " = " + declaration);
            return AvelGraphSize.RENDER;
        }
    }

    private int shadowResolution(int maxResolution, Consumer<String> problems) {
        int requested = Math.max(MIN_SHADOW_RESOLUTION, this.constants.integer(RESOLUTION_CONSTANT, DEFAULT_SHADOW_RESOLUTION));
        if (requested <= maxResolution) return requested;
        problems.accept("shadowMapResolution " + requested + " is above the " + maxResolution + " limit for this GPU, using " + maxResolution);
        return maxResolution;
    }

    private boolean lastDefinedFlag(String... namesFromGroupToSpecific) {
        boolean value = false;
        for (String name : namesFromGroupToSpecific) {
            if (name != null && this.constants.raw(name) != null) value = this.constants.flag(name, value);
        }
        return value;
    }

    private static boolean requestsFeature(Map<String, String> properties, String feature) {
        for (String key : FEATURE_LIST_KEYS) {
            String features = properties.get(key);
            if (features == null) continue;
            for (String listed : features.trim().split("\\s+")) {
                if (listed.equalsIgnoreCase(feature)) return true;
            }
        }
        return false;
    }

    private static List<AvelImageDeclaration> images(Map<String, String> flags, boolean hasShaderImages, Consumer<String> problems) {
        List<AvelImageDeclaration> images = new ArrayList<>();
        for (Map.Entry<String, String> entry : flags.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(IMAGE_PREFIX)) continue;
            if (!hasShaderImages) {
                problems.accept("image.* declarations are skipped: this GPU has no shader images");
                return List.of();
            }
            try {
                images.add(AvelImageDeclaration.parse(key.substring(IMAGE_PREFIX.length()), entry.getValue()));
            } catch (IllegalArgumentException exception) {
                problems.accept(key + ": " + exception.getMessage());
            }
        }
        return List.copyOf(images);
    }
}
