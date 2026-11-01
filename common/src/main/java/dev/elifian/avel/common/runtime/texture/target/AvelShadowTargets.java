package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.runtime.texture.AvelGpuResources;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.Map;
import java.util.function.Consumer;

final class AvelShadowTargets {
    private static final int SHADOW_DEPTH_TEXTURES = 2;
    private static final int SHADOW_COLOR_BUFFERS = 8;
    private static final int OPAQUE_DEPTH_INDEX = 0;
    private static final int ALL_GEOMETRY_DEPTH_INDEX = 1;
    private static final int MIN_RESOLUTION = 16;
    private static final int DEFAULT_RESOLUTION = 1024;
    private static final String RESOLUTION_CONSTANT = "shadowMapResolution";
    private static final String DISTORTION_CONSTANT = "shadowDistortion";
    private static final String[] FEATURE_LIST_KEYS = {"iris.features.required", "iris.features.optional"};

    private final ChaosGpuExecutor executor;
    private final AvelPackConstants constants;
    private final AvelFramebuffers framebuffers;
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
    private final AvelShadowCache cache;
    private final AvelShadowDirtyRegion dirtyRegion;
    private final ChaosGpuTexture[] emptyDepthTextures = new ChaosGpuTexture[SHADOW_DEPTH_TEXTURES * 2];
    private final ChaosGpuTexture[] emptyColorTextures = new ChaosGpuTexture[SHADOW_COLOR_BUFFERS];
    private boolean samplesAllGeometryDepth;

    AvelShadowTargets(ChaosGpuExecutor executor, AvelPack pack, AvelFramebuffers framebuffers, int maxResolution, AvelRenderableFormats renderableFormats, Consumer<String> problemReporter) {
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
        for (int i = 0; i < SHADOW_DEPTH_TEXTURES; i++) this.depthMipmaps[i] = isDepthMipmapped(i);
        this.usesSeparateHardwareSamplers = packRequestsFeature(pack, "SEPARATE_HARDWARE_SAMPLERS");
        this.cache = new AvelShadowCache(executor, framebuffers, this.resolution, this.colorFormats, this.colorClearColors, problemReporter);
        this.dirtyRegion = new AvelShadowDirtyRegion(this.resolution, this.constants.number(DISTORTION_CONSTANT, Float.NaN));
    }

    int resolution() {
        return this.resolution;
    }

    Map<String, String> constantOverrides() {
        boolean isDeclared = this.constants.raw(RESOLUTION_CONSTANT) != null;
        float declaredResolution = this.constants.number(RESOLUTION_CONSTANT, Float.NaN);
        if (!isDeclared || declaredResolution == this.resolution) return Map.of();
        return Map.of(RESOLUTION_CONSTANT, Integer.toString(this.resolution));
    }

    ChaosGpuTexture depthTexture(int index) {
        createDepthTexturesOnFirstUse();
        ChaosGpuTexture allGeometryDepth = this.depthTextures[ALL_GEOMETRY_DEPTH_INDEX];
        return index == ALL_GEOMETRY_DEPTH_INDEX && allGeometryDepth != null ? allGeometryDepth : this.depthTextures[OPAQUE_DEPTH_INDEX];
    }

    void markAllGeometryDepthSampled() {
        this.samplesAllGeometryDepth = true;
        if (this.depthTextures[OPAQUE_DEPTH_INDEX] == null || this.depthTextures[ALL_GEOMETRY_DEPTH_INDEX] != null) {
            return;
        }
        this.depthTextures[ALL_GEOMETRY_DEPTH_INDEX] = createDepthTexture(ALL_GEOMETRY_DEPTH_INDEX);
        copyOpaqueDepthToAllGeometryDepth();
    }

    ChaosGpuTexture hardwareDepthTexture(int index) {
        ChaosGpuTexture depth = depthTexture(index);
        if (!this.usesSeparateHardwareSamplers || !hasHardwareFiltering(index)) return depth;
        ChaosGpuTexture copy = this.hardwareDepthCopies[index];
        if (copy == null) {
            copy = createSquareTexture("avel shadowtex" + index + "HW", ChaosGpuTextureFormat.DEPTH32F, 1);
            this.executor.setSampler(copy, shadowSampler(isDepthNearest(index), false, true));
            this.executor.copyTexture(depth, copy);
            this.hardwareDepthCopies[index] = copy;
        }
        return copy;
    }

    ChaosGpuTexture emptyDepthTexture(int index, boolean isHardware) {
        boolean comparesDepth = hasHardwareFiltering(index) && (!this.usesSeparateHardwareSamplers || isHardware);
        int slot = index * 2 + (comparesDepth ? 1 : 0);
        ChaosGpuTexture texture = this.emptyDepthTextures[slot];
        if (texture != null) return texture;
        texture = this.executor.createTexture2D("avel shadowtex" + index + " empty", ChaosGpuTextureFormat.DEPTH32F, 1, 1, 1);
        this.executor.setSampler(texture, shadowSampler(isDepthNearest(index), false, comparesDepth));
        this.framebuffers.clearDepthToFar(texture);
        this.emptyDepthTextures[slot] = texture;
        return texture;
    }

    ChaosGpuTexture emptyColorTexture(int index) {
        ChaosGpuTexture texture = this.emptyColorTextures[index];
        if (texture != null) return texture;
        texture = this.executor.createTexture2D("avel shadowcolor" + index + " empty", this.colorFormats[index], 1, 1, 1);
        this.executor.setSampler(texture, shadowSampler(true, false, false));
        this.framebuffers.clearColor(texture, clearColor(index));
        this.emptyColorTextures[index] = texture;
        return texture;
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
        if (index >= SHADOW_COLOR_BUFFERS) return;
        ChaosGpuTexture written = compositeWriteTexture(index);
        this.alternateColorTextures[index] = this.colorTextures[index];
        this.colorTextures[index] = written;
    }

    void clear(int minimumColorBuffers) {
        resetColors(minimumColorBuffers, false);
        this.framebuffers.clearDepthToFar(this.depthTextures[OPAQUE_DEPTH_INDEX]);
    }

    boolean canCache() {
        if (!this.cache.isAvailable()) return false;
        for (boolean clears : this.colorClears) {
            if (!clears) return false;
        }
        return true;
    }

    ChaosGpuTexture drawDepthTexture() {
        return this.cache.depthAttachment(depthTexture(OPAQUE_DEPTH_INDEX));
    }

    ChaosGpuTexture drawColorTexture(int index) {
        return this.cache.isDrawing() ? this.cache.colorAttachment(index) : colorTexture(index);
    }

    AvelShadowCache cache() {
        return this.cache;
    }

    void restoreCache(int minimumColorBuffers, boolean mayRestoreRegion) {
        resetColors(minimumColorBuffers, true);
        this.cache.restoreOpaqueDepth(this.depthTextures[OPAQUE_DEPTH_INDEX], this.dirtyRegion, mayRestoreRegion);
    }

    void holdCasters() {
        this.cache.holdCasters(this.depthTextures[OPAQUE_DEPTH_INDEX]);
        this.dirtyRegion.hold();
    }

    void restoreHeldCasters(int minimumColorBuffers) {
        resetColors(minimumColorBuffers, true);
        this.cache.restoreHeldCasters(this.depthTextures[OPAQUE_DEPTH_INDEX], this.dirtyRegion);
        this.dirtyRegion.addHeld();
    }

    void mergeCachedTranslucents() {
        if (this.cache.hasTranslucent()) this.dirtyRegion.markUnbounded();
        this.cache.mergeTranslucent(this.depthTextures[OPAQUE_DEPTH_INDEX], this.colorTextures);
    }

    AvelShadowDirtyRegion dirtyRegion() {
        return this.dirtyRegion;
    }

    void copyOpaqueDepthToAllGeometryDepth() {
        ChaosGpuTexture allGeometryDepth = this.depthTextures[ALL_GEOMETRY_DEPTH_INDEX];
        if (allGeometryDepth == null) return;
        this.executor.copyTexture(this.depthTextures[OPAQUE_DEPTH_INDEX], allGeometryDepth);
    }

    void finishShadowPass() {
        createDepthTexturesOnFirstUse();
        for (int i = 0; i < SHADOW_DEPTH_TEXTURES; i++) refreshDepthDerivatives(i);
        for (int i = 0; i < SHADOW_COLOR_BUFFERS; i++) {
            if (this.colorTextures[i] != null && this.colorMipmaps[i]) {
                this.executor.generateMipmaps(this.colorTextures[i]);
            }
        }
    }

    void close() {
        for (ChaosGpuTexture texture : this.depthTextures) AvelGpuResources.closeIfOpen(texture);
        for (ChaosGpuTexture texture : this.hardwareDepthCopies) AvelGpuResources.closeIfOpen(texture);
        for (ChaosGpuTexture texture : this.colorTextures) AvelGpuResources.closeIfOpen(texture);
        for (ChaosGpuTexture texture : this.alternateColorTextures) AvelGpuResources.closeIfOpen(texture);
        for (ChaosGpuTexture texture : this.emptyDepthTextures) AvelGpuResources.closeIfOpen(texture);
        for (ChaosGpuTexture texture : this.emptyColorTextures) AvelGpuResources.closeIfOpen(texture);
        this.cache.close();
    }

    private void resetColors(int minimumColorBuffers, boolean restoresCache) {
        createDepthTexturesOnFirstUse();
        for (int i = 0; i < SHADOW_COLOR_BUFFERS; i++) {
            ChaosGpuTexture cached = restoresCache ? this.cache.cachedColor(i) : null;
            if (cached != null) {
                this.executor.copyTexture(cached, colorTexture(i));
            } else if ((i < minimumColorBuffers || this.colorTextures[i] != null) && this.colorClears[i]) {
                this.framebuffers.clearColor(colorTexture(i), this.colorClearColors[i]);
            }
        }
    }

    private void refreshDepthDerivatives(int index) {
        if (this.depthTextures[index] == null) return;
        ChaosGpuTexture depth = this.depthTextures[index];
        if (this.depthMipmaps[index]) this.executor.generateMipmaps(depth);
        if (this.hardwareDepthCopies[index] != null) this.executor.copyTexture(depth, this.hardwareDepthCopies[index]);
    }

    private void createDepthTexturesOnFirstUse() {
        if (this.depthTextures[OPAQUE_DEPTH_INDEX] != null) return;
        this.depthTextures[OPAQUE_DEPTH_INDEX] = createDepthTexture(OPAQUE_DEPTH_INDEX);
        if (this.samplesAllGeometryDepth) {
            this.depthTextures[ALL_GEOMETRY_DEPTH_INDEX] = createDepthTexture(ALL_GEOMETRY_DEPTH_INDEX);
        }
    }

    private ChaosGpuTexture createDepthTexture(int index) {
        boolean isMipmapped = isDepthMipmapped(index);
        ChaosGpuTexture texture = createSquareTexture("avel shadowtex" + index, ChaosGpuTextureFormat.DEPTH32F, mipLevels(isMipmapped));
        boolean comparesDepth = !this.usesSeparateHardwareSamplers && hasHardwareFiltering(index);
        this.executor.setSampler(texture, shadowSampler(isDepthNearest(index), isMipmapped, comparesDepth));
        return texture;
    }

    private ChaosGpuTexture createColorTexture(int index) {
        String prefix = "shadowcolor" + index;
        ChaosGpuTextureFormat format = this.colorFormats[index];
        boolean isMipmapped = isColorMipmapped(index);
        boolean isNearest = lastDefinedFlag(prefix + "Nearest", "shadowColor" + index + "Nearest", "shadowColor" + index + "MinMagNearest") || AvelTextureFormats.isInteger(format);
        ChaosGpuTexture texture = createSquareTexture("avel " + prefix, format, mipLevels(isMipmapped));
        this.executor.setSampler(texture, shadowSampler(isNearest, isMipmapped, false));
        return texture;
    }

    private ChaosGpuTexture createSquareTexture(String label, ChaosGpuTextureFormat format, int mipLevels) {
        return this.executor.createTexture2D(label, format, this.resolution, this.resolution, mipLevels);
    }

    private int mipLevels(boolean isMipmapped) {
        return isMipmapped ? AvelTextureFormats.fullMipChainLength(this.resolution) : 1;
    }

    private int clampedResolution(int maxResolution, Consumer<String> problemReporter) {
        int requested = Math.max(MIN_RESOLUTION, this.constants.integer(RESOLUTION_CONSTANT, DEFAULT_RESOLUTION));
        if (requested <= maxResolution) return requested;
        problemReporter.accept("shadowMapResolution " + requested + " is above the " + maxResolution + " limit for this GPU, using " + maxResolution);
        return maxResolution;
    }

    private void resolveColorFormats(AvelRenderableFormats renderableFormats) {
        for (int i = 0; i < SHADOW_COLOR_BUFFERS; i++) {
            String formatSetting = "shadowcolor" + i + "Format";
            ChaosGpuTextureFormat parsedFormat = AvelTextureFormats.parse(this.constants.raw(formatSetting), ChaosGpuTextureFormat.RGBA8);
            this.colorFormats[i] = renderableFormats.resolve(formatSetting, parsedFormat);
        }
    }

    private float[] clearColor(int index) {
        float[] clearColor = AvelColorBufferSpec.parseVec4(this.constants.raw("shadowcolor" + index + "ClearColor"));
        return clearColor == null ? new float[] {1, 1, 1, 1} : clearColor;
    }

    private boolean hasHardwareFiltering(int index) {
        return lastDefinedFlag("shadowHardwareFiltering", "shadowHardwareFiltering" + index);
    }

    private boolean isDepthMipmapped(int index) {
        if (hasHardwareFiltering(index)) return false;
        String firstDepthOnlyName = index == OPAQUE_DEPTH_INDEX ? "shadowtexMipmap" : null;
        return lastDefinedFlag("generateShadowMipmap", firstDepthOnlyName, "shadowtex" + index + "Mipmap");
    }

    private boolean isDepthNearest(int index) {
        String firstDepthOnlyName = index == OPAQUE_DEPTH_INDEX ? "shadowtexNearest" : null;
        return lastDefinedFlag(firstDepthOnlyName, "shadowtex" + index + "Nearest", "shadow" + index + "MinMagNearest");
    }

    private boolean isColorMipmapped(int index) {
        return lastDefinedFlag("generateShadowColorMipmap", "shadowcolor" + index + "Mipmap", "shadowColor" + index + "Mipmap");
    }

    private boolean lastDefinedFlag(String... namesFromGroupToSpecific) {
        boolean value = false;
        for (String name : namesFromGroupToSpecific) {
            if (name != null && this.constants.raw(name) != null) value = this.constants.flag(name, value);
        }
        return value;
    }

    private static ChaosGpuSampler shadowSampler(boolean isNearest, boolean isMipmapped, boolean comparesDepth) {
        ChaosGpuSampler.Filter filter = AvelTextureFormats.filterFor(isNearest);
        return ChaosGpuSampler.of(filter, filter, ChaosGpuSampler.Wrap.CLAMP_TO_EDGE, isMipmapped, comparesDepth);
    }

    private static boolean packRequestsFeature(AvelPack pack, String feature) {
        Map<String, String> properties = pack.properties().raw();
        for (String key : FEATURE_LIST_KEYS) {
            String features = properties.get(key);
            if (features != null && listsFeature(features, feature)) return true;
        }
        return false;
    }

    private static boolean listsFeature(String features, String feature) {
        for (String listed : features.trim().split("\\s+")) {
            if (listed.equalsIgnoreCase(feature)) return true;
        }
        return false;
    }
}
