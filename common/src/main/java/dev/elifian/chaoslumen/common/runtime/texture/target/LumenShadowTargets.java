package dev.elifian.chaoslumen.common.runtime.texture.target;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.runtime.texture.LumenGpuResources;
import java.util.Map;
import java.util.function.Consumer;

final class LumenShadowTargets {
    private static final int SHADOW_DEPTH_TEXTURES = 2;
    private static final int SHADOW_COLOR_BUFFERS = 8;
    private static final int OPAQUE_DEPTH_INDEX = 0;
    private static final int ALL_GEOMETRY_DEPTH_INDEX = 1;
    private static final int MIN_RESOLUTION = 16;
    private static final int DEFAULT_RESOLUTION = 1024;
    private static final String RESOLUTION_CONSTANT = "shadowMapResolution";
    private static final String[] FEATURE_LIST_KEYS = {"iris.features.required", "iris.features.optional"};

    private final ChaosGpuExecutor executor;
    private final LumenPackConstants constants;
    private final LumenFramebuffers framebuffers;
    private final int resolution;
    private final boolean usesSeparateHardwareSamplers;
    private final ChaosGpuTexture[] depthTextures = new ChaosGpuTexture[SHADOW_DEPTH_TEXTURES];
    private final ChaosGpuTexture[] hardwareDepthCopies = new ChaosGpuTexture[SHADOW_DEPTH_TEXTURES];
    private final ChaosGpuTexture[] colorTextures = new ChaosGpuTexture[SHADOW_COLOR_BUFFERS];
    private final ChaosGpuTexture[] alternateColorTextures = new ChaosGpuTexture[SHADOW_COLOR_BUFFERS];
    private final ChaosGpuTextureFormat[] colorFormats = new ChaosGpuTextureFormat[SHADOW_COLOR_BUFFERS];
    private final boolean[] colorClears = new boolean[SHADOW_COLOR_BUFFERS];
    private final float[][] colorClearColors = new float[SHADOW_COLOR_BUFFERS][];
    private final boolean[] colorMipmaps = new boolean[SHADOW_COLOR_BUFFERS];
    private final boolean[] depthMipmaps = new boolean[SHADOW_DEPTH_TEXTURES];

    LumenShadowTargets(ChaosGpuExecutor executor, LumenPack pack, LumenFramebuffers framebuffers,
            int maxResolution, LumenRenderableFormats renderableFormats, Consumer<String> problemReporter) {
        this.executor = executor;
        this.constants = pack.constants();
        this.framebuffers = framebuffers;
        this.resolution = clampedResolution(Math.min(maxResolution, executor.maxTextureSize()), problemReporter);
        resolveColorFormats(renderableFormats);
        for (int i = 0; i < SHADOW_COLOR_BUFFERS; i++) {
            this.colorClears[i] = this.constants.flag("shadowcolor" + i + "Clear", true);
            this.colorClearColors[i] = clearColor(i);
            this.colorMipmaps[i] = isColorMipmapped(i);
        }
        for (int i = 0; i < SHADOW_DEPTH_TEXTURES; i++) {
            this.depthMipmaps[i] = isDepthMipmapped(i);
        }
        this.usesSeparateHardwareSamplers = packRequestsFeature(pack, "SEPARATE_HARDWARE_SAMPLERS");
    }

    int resolution() {
        return this.resolution;
    }

    Map<String, String> constantOverrides() {
        boolean isDeclared = this.constants.raw(RESOLUTION_CONSTANT) != null;
        float declaredResolution = this.constants.number(RESOLUTION_CONSTANT, Float.NaN);
        if (!isDeclared || declaredResolution == this.resolution) {
            return Map.of();
        }
        return Map.of(RESOLUTION_CONSTANT, Integer.toString(this.resolution));
    }

    ChaosGpuTexture depthTexture(int index) {
        createDepthTexturesOnFirstUse();
        return index == ALL_GEOMETRY_DEPTH_INDEX ? this.depthTextures[ALL_GEOMETRY_DEPTH_INDEX]
                : this.depthTextures[OPAQUE_DEPTH_INDEX];
    }

    ChaosGpuTexture hardwareDepthTexture(int index) {
        ChaosGpuTexture depth = depthTexture(index);
        if (!this.usesSeparateHardwareSamplers || !hasHardwareFiltering(index)) {
            return depth;
        }
        ChaosGpuTexture copy = this.hardwareDepthCopies[index];
        if (copy == null) {
            copy = createSquareTexture("lumen shadowtex" + index + "HW", ChaosGpuTextureFormat.DEPTH32F, 1);
            this.executor.setSampler(copy, shadowSampler(isDepthNearest(index), false, true));
            this.executor.copyTexture(depth, copy);
            this.hardwareDepthCopies[index] = copy;
        }
        return copy;
    }

    ChaosGpuTexture colorTexture(int index) {
        createDepthTexturesOnFirstUse();
        ChaosGpuTexture texture = this.colorTextures[index];
        if (texture == null) {
            texture = createColorTexture(index);
            this.colorTextures[index] = texture;
            this.framebuffers.clearColor(texture, clearColor(index));
        }
        return texture;
    }

    ChaosGpuTexture compositeWriteTexture(int index) {
        colorTexture(index);
        ChaosGpuTexture texture = this.alternateColorTextures[index];
        if (texture == null) {
            texture = createColorTexture(index);
            this.alternateColorTextures[index] = texture;
            this.framebuffers.clearColor(texture, clearColor(index));
        }
        return texture;
    }

    void flipColor(int index) {
        if (index >= SHADOW_COLOR_BUFFERS) {
            return;
        }
        ChaosGpuTexture written = compositeWriteTexture(index);
        this.alternateColorTextures[index] = this.colorTextures[index];
        this.colorTextures[index] = written;
    }

    void clear(int minimumColorBuffers) {
        createDepthTexturesOnFirstUse();
        for (int i = 0; i < SHADOW_COLOR_BUFFERS; i++) {
            boolean isInUse = i < minimumColorBuffers || this.colorTextures[i] != null;
            if (isInUse && this.colorClears[i]) {
                this.framebuffers.clearColor(colorTexture(i), this.colorClearColors[i]);
            }
        }
        this.framebuffers.clearDepthToFar(this.depthTextures[OPAQUE_DEPTH_INDEX]);
    }

    void copyOpaqueDepthToAllGeometryDepth() {
        this.executor.copyTexture(this.depthTextures[OPAQUE_DEPTH_INDEX],
                this.depthTextures[ALL_GEOMETRY_DEPTH_INDEX]);
    }

    void finishShadowPass() {
        createDepthTexturesOnFirstUse();
        for (int i = 0; i < SHADOW_DEPTH_TEXTURES; i++) {
            refreshDepthDerivatives(i);
        }
        for (int i = 0; i < SHADOW_COLOR_BUFFERS; i++) {
            if (this.colorTextures[i] != null && this.colorMipmaps[i]) {
                this.executor.generateMipmaps(this.colorTextures[i]);
            }
        }
    }

    void close() {
        for (ChaosGpuTexture texture : this.depthTextures) {
            LumenGpuResources.closeIfOpen(texture);
        }
        for (ChaosGpuTexture texture : this.hardwareDepthCopies) {
            LumenGpuResources.closeIfOpen(texture);
        }
        for (ChaosGpuTexture texture : this.colorTextures) {
            LumenGpuResources.closeIfOpen(texture);
        }
        for (ChaosGpuTexture texture : this.alternateColorTextures) {
            LumenGpuResources.closeIfOpen(texture);
        }
    }

    private void refreshDepthDerivatives(int index) {
        ChaosGpuTexture depth = depthTexture(index);
        if (this.depthMipmaps[index]) {
            this.executor.generateMipmaps(depth);
        }
        if (this.hardwareDepthCopies[index] != null) {
            this.executor.copyTexture(depth, this.hardwareDepthCopies[index]);
        }
    }

    private void createDepthTexturesOnFirstUse() {
        if (this.depthTextures[OPAQUE_DEPTH_INDEX] != null) {
            return;
        }
        for (int i = 0; i < SHADOW_DEPTH_TEXTURES; i++) {
            this.depthTextures[i] = createDepthTexture(i);
        }
    }

    private ChaosGpuTexture createDepthTexture(int index) {
        boolean isMipmapped = isDepthMipmapped(index);
        ChaosGpuTexture texture = createSquareTexture("lumen shadowtex" + index, ChaosGpuTextureFormat.DEPTH32F,
                mipLevels(isMipmapped));
        boolean comparesDepth = !this.usesSeparateHardwareSamplers && hasHardwareFiltering(index);
        this.executor.setSampler(texture, shadowSampler(isDepthNearest(index), isMipmapped, comparesDepth));
        return texture;
    }

    private ChaosGpuTexture createColorTexture(int index) {
        String prefix = "shadowcolor" + index;
        ChaosGpuTextureFormat format = this.colorFormats[index];
        boolean isMipmapped = isColorMipmapped(index);
        boolean isNearest = lastDefinedFlag(prefix + "Nearest", "shadowColor" + index + "Nearest",
                "shadowColor" + index + "MinMagNearest") || LumenTextureFormats.isInteger(format);
        ChaosGpuTexture texture = createSquareTexture("lumen " + prefix, format, mipLevels(isMipmapped));
        this.executor.setSampler(texture, shadowSampler(isNearest, isMipmapped, false));
        return texture;
    }

    private ChaosGpuTexture createSquareTexture(String label, ChaosGpuTextureFormat format, int mipLevels) {
        return this.executor.createTexture2D(label, format, this.resolution, this.resolution, mipLevels);
    }

    private int mipLevels(boolean isMipmapped) {
        return isMipmapped ? LumenTextureFormats.fullMipChainLength(this.resolution) : 1;
    }

    private int clampedResolution(int maxResolution, Consumer<String> problemReporter) {
        int requested = Math.max(MIN_RESOLUTION, this.constants.integer(RESOLUTION_CONSTANT, DEFAULT_RESOLUTION));
        if (requested <= maxResolution) {
            return requested;
        }
        problemReporter.accept("shadowMapResolution " + requested + " is above the " + maxResolution
                + " limit for this GPU, using " + maxResolution);
        return maxResolution;
    }

    private void resolveColorFormats(LumenRenderableFormats renderableFormats) {
        for (int i = 0; i < SHADOW_COLOR_BUFFERS; i++) {
            String formatSetting = "shadowcolor" + i + "Format";
            ChaosGpuTextureFormat parsedFormat = LumenTextureFormats.parse(this.constants.raw(formatSetting),
                    ChaosGpuTextureFormat.RGBA8);
            this.colorFormats[i] = renderableFormats.resolve(formatSetting, parsedFormat);
        }
    }

    private float[] clearColor(int index) {
        float[] clearColor = LumenColorBufferSpec.parseVec4(this.constants.raw("shadowcolor" + index + "ClearColor"));
        return clearColor == null ? new float[] {1, 1, 1, 1} : clearColor;
    }

    private boolean hasHardwareFiltering(int index) {
        return lastDefinedFlag("shadowHardwareFiltering", "shadowHardwareFiltering" + index);
    }

    private boolean isDepthMipmapped(int index) {
        if (hasHardwareFiltering(index)) {
            return false;
        }
        String firstDepthOnlyName = index == OPAQUE_DEPTH_INDEX ? "shadowtexMipmap" : null;
        return lastDefinedFlag("generateShadowMipmap", firstDepthOnlyName, "shadowtex" + index + "Mipmap");
    }

    private boolean isDepthNearest(int index) {
        String firstDepthOnlyName = index == OPAQUE_DEPTH_INDEX ? "shadowtexNearest" : null;
        return lastDefinedFlag(firstDepthOnlyName, "shadowtex" + index + "Nearest", "shadow" + index + "MinMagNearest");
    }

    private boolean isColorMipmapped(int index) {
        return lastDefinedFlag("generateShadowColorMipmap", "shadowcolor" + index + "Mipmap",
                "shadowColor" + index + "Mipmap");
    }

    private boolean lastDefinedFlag(String... namesFromGroupToSpecific) {
        boolean value = false;
        for (String name : namesFromGroupToSpecific) {
            if (name != null && this.constants.raw(name) != null) {
                value = this.constants.flag(name, value);
            }
        }
        return value;
    }

    private static ChaosGpuSampler shadowSampler(boolean isNearest, boolean isMipmapped, boolean comparesDepth) {
        ChaosGpuSampler.Filter filter = LumenTextureFormats.filterFor(isNearest);
        return new ChaosGpuSampler(filter, filter, ChaosGpuSampler.Wrap.CLAMP_TO_EDGE, isMipmapped, comparesDepth);
    }

    private static boolean packRequestsFeature(LumenPack pack, String feature) {
        Map<String, String> properties = pack.properties().raw();
        for (String key : FEATURE_LIST_KEYS) {
            String features = properties.get(key);
            if (features != null && listsFeature(features, feature)) {
                return true;
            }
        }
        return false;
    }

    private static boolean listsFeature(String features, String feature) {
        for (String listed : features.trim().split("\\s+")) {
            if (listed.equalsIgnoreCase(feature)) {
                return true;
            }
        }
        return false;
    }
}
