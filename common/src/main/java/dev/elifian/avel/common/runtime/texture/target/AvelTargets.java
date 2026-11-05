package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.avel.common.api.geometry.AvelGeometryDepthState;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.runtime.AvelGpuCapabilities;
import dev.elifian.avel.common.runtime.frame.AvelMovedBlocks;
import dev.elifian.avel.common.runtime.frame.AvelVanillaColumns;
import dev.elifian.avel.common.runtime.texture.AvelCustomTextures;
import dev.elifian.avel.common.runtime.texture.AvelGpuResources;
import dev.elifian.avel.common.runtime.texture.AvelImage;
import dev.elifian.avel.common.runtime.texture.AvelImageDeclaration;
import dev.elifian.avel.common.runtime.texture.AvelPackTextures;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.BiConsumer;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
//#endif

public final class AvelTargets implements AutoCloseable {
    public static final int MAX_COLOR_BUFFERS = 32;
    private static final List<String> LEGACY_COLOR_BUFFER_NAMES = List.of("gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4");
    private static final int MAX_BUFFER_INDEX_DIGITS = 2;
    public static final int MAIN_DEPTH = 0;
    public static final int DEPTH_WITHOUT_TRANSLUCENTS = 1;
    public static final int DEPTH_WITHOUT_HAND = 2;
    public static final int DEPTH_OPAQUE_TERRAIN = 3;
    private static final int DEPTH_TEXTURE_COUNT = 4;
    public static final int SCENE_DEPTH_COUNT = 3;
    private static final String IMAGE_PREFIX = "image.";
    private static final int RGBA_PIXEL_BYTES = 4;
    private static final int SURFACE_DETAIL_SIZE = 64;
    private static final int SURFACE_DETAIL_LEVELS = 7;
    private static final int SURFACE_DETAIL_DARKEST = 225;
    private static final long SURFACE_DETAIL_SEED = 0x5EED_D157L;
    private static final int MAX_CLEAR_ATTACHMENTS = 8;
    private static final int RGBA_COMPONENTS = 4;
    private static final int DEPTH_REALLOCATION_DELAY_FRAMES = 3;
    private static boolean hasAllocatedSceneDepth;

    private final ChaosGpuExecutor executor;
    private final AvelPack pack;
    private final List<String> problems = new ArrayList<>();
    private final AvelFramebuffers framebuffers;
    private final AvelModTargets modTargets;
    private final AvelShadowTargets shadow;
    private final AvelColorBuffer[] colorBuffers = new AvelColorBuffer[MAX_COLOR_BUFFERS];
    private final AvelColorBufferSpec[] colorBufferSpecs = new AvelColorBufferSpec[MAX_COLOR_BUFFERS];
    private final ChaosGpuTexture[] depthTextures = new ChaosGpuTexture[DEPTH_TEXTURE_COUNT];
    private final boolean[] sampledDepth = new boolean[DEPTH_TEXTURE_COUNT];
    private final ChaosGpuTexture[][] clearGroups = clearGroups();
    private final float[] clearColors = new float[MAX_CLEAR_ATTACHMENTS * RGBA_COMPONENTS];
    private final Map<String, AvelImage> imagesByName = new HashMap<>();
    private final Map<String, AvelImage> imagesBySampler = new HashMap<>();
    private final ChaosGpuTexture blackTexture;
    private final ChaosGpuTexture whiteTexture;
    private final ChaosGpuTexture defaultNormalsTexture;
    private final ChaosGpuTexture surfaceDetailTexture;
    private final AvelCustomTextures customTextures;
    private final AvelVanillaColumns vanillaColumns;
    private final AvelMovedBlocks movedBlocks;
    private final Map<String, GeometryDepth> geometryDepths = new HashMap<>();
    private final ChaosGpuTexture[] sceneDepthTextures = new ChaosGpuTexture[SCENE_DEPTH_COUNT];
    private boolean isSceneDepthMerged;
    private boolean drewForeignSceneGeometry;
    private boolean hasEmptyShadows;
    private static final float[] NO_SWAY = {0.0f, 0.0f, 0.0f, 0.0f};
    private static final ChaosGpuTextureFormat SWAY_FORMAT = ChaosGpuTextureFormat.RGBA16F;
    private ChaosGpuTexture translucentDepthCopy;
    private ChaosGpuTexture swayMotion;
    private int width;
    private int height;
    private int framesSinceDepthAllocation = -1;
    private boolean adoptsGeometryDepth;

    public AvelTargets(ChaosGpuExecutor executor, AvelPack pack, AvelPackTextures packTextures, int maxShadowMapResolution) {
        this.executor = executor;
        this.pack = pack;
        AvelRenderableFormats renderableFormats = AvelRenderableFormats.of(executor, this.problems::add);
        for (int i = 0; i < MAX_COLOR_BUFFERS; i++) {
            this.colorBufferSpecs[i] = AvelColorBufferSpec.fromConstants(pack.constants(), i, renderableFormats);
        }
        this.framebuffers = new AvelFramebuffers(executor);
        this.modTargets = new AvelModTargets(executor, this.framebuffers);
        this.shadow = new AvelShadowTargets(executor, pack, this.framebuffers, maxShadowMapResolution, renderableFormats, this.problems::add);
        this.blackTexture = createSolidTexture("avel black", 0, 0, 0, 0);
        this.whiteTexture = createSolidTexture("avel white", 255, 255, 255, 255);
        this.defaultNormalsTexture = createSolidTexture("avel normals", 128, 128, 255, 255);
        this.surfaceDetailTexture = createSurfaceDetailTexture();
        this.customTextures = new AvelCustomTextures(executor, pack, packTextures, this.problems);
        this.vanillaColumns = new AvelVanillaColumns(executor);
        this.movedBlocks = new AvelMovedBlocks(executor);
        createDeclaredImages();
    }

    public static int legacyColorBufferIndex(String name) {
        return LEGACY_COLOR_BUFFER_NAMES.indexOf(name);
    }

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

    public List<String> problems() {
        return this.problems;
    }

    public int width() {
        return this.width;
    }

    public int height() {
        return this.height;
    }

    public int shadowMapResolution() {
        return this.shadow.resolution();
    }

    public Map<String, String> packConstantOverrides() {
        return this.shadow.constantOverrides();
    }

    public void resize(int width, int height) {
        if (width == this.width && height == this.height) return;
        this.width = width;
        this.height = height;
        releaseColorBuffers();
        recreateDepthTextures();
        reallocateRenderSizedImages();
        this.modTargets.closeAll();
        this.framebuffers.closeAll();
    }

    public ChaosGpuTexture modTarget(String name) {
        return this.modTargets.texture(name, this.width, this.height);
    }

    public AvelColorBuffer colorBuffer(int index) {
        AvelColorBuffer buffer = this.colorBuffers[index];
        if (buffer == null) {
            buffer = new AvelColorBuffer(this.colorBufferSpecs[index]);
            ColorBufferSize size = colorBufferSize(index);
            buffer.allocateTextures(this.executor, size.width(), size.height(), 1);
            this.colorBuffers[index] = buffer;
            this.framebuffers.clearColor(buffer.readTexture(), buffer.spec().clearColor());
            this.framebuffers.clearColor(buffer.writeTexture(), buffer.spec().clearColor());
        }
        return buffer;
    }

    public AvelColorBuffer allocatedColorBuffer(int index) {
        return this.colorBuffers[index];
    }

    public void generateColorMipmaps(int index) {
        AvelColorBuffer buffer = colorBuffer(index);
        if (!buffer.hasMipChain()) {
            ColorBufferSize size = colorBufferSize(index);
            int mipLevels = AvelTextureFormats.fullMipChainLength(Math.max(size.width(), size.height()));
            if (mipLevels > 1) {
                buffer.reallocateWithMipChain(this.executor, size.width(), size.height(), mipLevels);
                this.framebuffers.closeAll();
            }
        }
        if (buffer.hasMipChain()) buffer.generateReadTextureMipmaps(this.executor);
    }

    public void flipColorBuffer(int index) {
        AvelColorBuffer buffer = this.colorBuffers[index];
        if (buffer != null) buffer.swapReadAndWriteTextures();
    }

    public void clearFrame(float[] fogColor) {
        clearColorBuffers(fogColor);
        if (this.framesSinceDepthAllocation >= 0 && ++this.framesSinceDepthAllocation > DEPTH_REALLOCATION_DELAY_FRAMES) {
            reallocateMainDepth();
        }
        this.framebuffers.clearDepthToFar(this.depthTextures[MAIN_DEPTH]);
        if (this.swayMotion != null) this.framebuffers.clearColor(this.swayMotion, NO_SWAY);
        this.drewForeignSceneGeometry = false;
        for (GeometryDepth depth : this.geometryDepths.values()) {
            if (depth.isDrawn) {
                this.drewForeignSceneGeometry |= depth.isInScene;
                depth.isDrawn = false;
                depth.isInScene = false;
                this.framebuffers.clearDepthToFar(depth.full);
                this.framebuffers.clearDepthToFar(depth.opaque);
            }
        }
        this.isSceneDepthMerged = false;
    }

    public void clearRegion(float[] fogColor) {
        clearColorBuffers(fogColor);
        this.framebuffers.clearDepthToFar(this.depthTextures[MAIN_DEPTH]);
        if (this.swayMotion != null) this.framebuffers.clearColor(this.swayMotion, NO_SWAY);
    }

    public void forEachRegionColor(BiConsumer<ChaosGpuTexture, ChaosGpuTextureFormat> consumer) {
        for (AvelColorBuffer buffer : this.colorBuffers) {
            if (buffer == null || !buffer.spec().shouldClear() || AvelTextureFormats.isInteger(buffer.format())) continue;
            consumer.accept(buffer.readTexture(), buffer.format());
        }
        if (this.swayMotion != null) consumer.accept(this.swayMotion, SWAY_FORMAT);
    }

    private void clearColorBuffers(float[] fogColor) {
        ChaosGpuTexture[] group = this.clearGroups[MAX_CLEAR_ATTACHMENTS];
        int grouped = 0;
        for (AvelColorBuffer buffer : this.colorBuffers) {
            if (buffer == null) continue;
            buffer.restoreSamplerAfterMipmapping(this.executor);
            if (buffer.spec().shouldClear()) {
                ChaosGpuTexture texture = buffer.readTexture();
                if (grouped == MAX_CLEAR_ATTACHMENTS || grouped > 0 && (texture.width() != group[0].width() || texture.height() != group[0].height())) {
                    clearGroup(grouped);
                    grouped = 0;
                }
                group[grouped] = texture;
                System.arraycopy(buffer.spec().frameClearColor(fogColor), 0, this.clearColors, grouped * RGBA_COMPONENTS, RGBA_COMPONENTS);
                grouped++;
            }
        }
        clearGroup(grouped);
    }

    private void clearGroup(int count) {
        if (count == 0) return;
        ChaosGpuTexture[] colors = this.clearGroups[count];
        System.arraycopy(this.clearGroups[MAX_CLEAR_ATTACHMENTS], 0, colors, 0, count);
        this.framebuffers.clearColors(colors, this.clearColors);
    }

    private static ChaosGpuTexture[][] clearGroups() {
        ChaosGpuTexture[][] groups = new ChaosGpuTexture[MAX_CLEAR_ATTACHMENTS + 1][];
        for (int count = 0; count <= MAX_CLEAR_ATTACHMENTS; count++) groups[count] = new ChaosGpuTexture[count];
        return groups;
    }

    public ChaosGpuTexture swayMotionTexture() {
        if (this.swayMotion == null) {
            this.swayMotion = this.executor.createTexture2D("avel sway motion", SWAY_FORMAT, Math.max(1, this.width), Math.max(1, this.height), 1);
            this.executor.setSampler(this.swayMotion, ChaosGpuSampler.NEAREST_CLAMP);
            this.framebuffers.clearColor(this.swayMotion, NO_SWAY);
        }
        return this.swayMotion;
    }

    public ChaosGpuTexture depthTexture(int index) {
        if (index <= MAIN_DEPTH || index >= DEPTH_TEXTURE_COUNT) return this.depthTextures[MAIN_DEPTH];
        if (this.depthTextures[index] == null) {
            this.depthTextures[index] = createScreenDepthTexture("avel depthtex" + index);
        }
        return this.depthTextures[index];
    }

    public void copyDepthInto(int depthIndex) {
        if (isDepthSampled(depthIndex)) {
            this.executor.copyTexture(this.depthTextures[MAIN_DEPTH], depthTexture(depthIndex));
        }
    }

    public void markDepthSampled(int index) {
        if (index > MAIN_DEPTH && index < DEPTH_TEXTURE_COUNT) this.sampledDepth[index] = true;
    }

    public boolean isDepthSampled(int index) {
        return index > MAIN_DEPTH && index < DEPTH_TEXTURE_COUNT && this.sampledDepth[index];
    }

    public void markShadowAllGeometryDepthSampled() {
        this.shadow.markAllGeometryDepthSampled();
    }

    public ChaosGpuTexture translucentDepthTexture() {
        if (this.translucentDepthCopy == null) {
            this.translucentDepthCopy = createScreenDepthTexture("avel translucent depth");
        }
        return this.translucentDepthCopy;
    }

    public ChaosGpuTexture copyTranslucentDepth() {
        ChaosGpuTexture copy = translucentDepthTexture();
        this.executor.copyTexture(this.depthTextures[MAIN_DEPTH], copy);
        return copy;
    }

    public ChaosGpuTexture geometryDepth(String source, boolean opaqueOnly) {
        GeometryDepth depth = geometryDepth(source);
        return opaqueOnly ? depth.opaque : depth.full;
    }

    public ChaosGpuTexture drawnGeometryDepth() {
        for (GeometryDepth depth : this.geometryDepths.values()) {
            if (depth.isDrawn) return depth.full;
        }
        return this.depthTextures[MAIN_DEPTH];
    }

    public ChaosGpuTexture drawnGeometryOpaqueDepth() {
        for (GeometryDepth depth : this.geometryDepths.values()) {
            if (depth.isDrawn) return depth.opaque;
        }
        return this.depthTextures[MAIN_DEPTH];
    }

    public ChaosGpuTexture drawGeometryDepth(String source) {
        GeometryDepth depth = geometryDepth(source);
        depth.isDrawn = true;
        return depth.full;
    }

    private GeometryDepth geometryDepth(String source) {
        GeometryDepth depth = this.geometryDepths.get(source);
        if (depth == null) {
            depth = new GeometryDepth(createScreenDepthTexture("avel " + source + " depth"), createScreenDepthTexture("avel " + source + " opaque depth"));
            this.framebuffers.clearDepthToFar(depth.full);
            this.framebuffers.clearDepthToFar(depth.opaque);
            this.geometryDepths.put(source, depth);
        }
        return depth;
    }

    public void clearGeometryDepth(String source) {
        GeometryDepth depth = this.geometryDepths.get(source);
        if (depth == null) return;
        this.framebuffers.clearDepthToFar(depth.full);
        this.framebuffers.clearDepthToFar(depth.opaque);
    }

    public void copyGeometryOpaqueDepth(String source) {
        GeometryDepth depth = this.geometryDepths.get(source);
        if (depth != null) this.executor.copyTexture(depth.full, depth.opaque);
    }

    public AvelGeometryDepthState geometryDepthState(String source) {
        GeometryDepth depth = this.geometryDepths.get(source);
        return depth == null ? null : new AvelGeometryDepthState(depth.isDrawn, depth.isInScene, depth.near, depth.far);
    }

    public void setGeometryProjection(String source, Matrix4fc projection) {
        GeometryDepth depth = this.geometryDepths.get(source);
        if (depth != null) {
            depth.inverseProjection.set(projection).invert();
            depth.near = projection.m32() / (projection.m22() - 1.0f);
            depth.far = projection.m32() / (projection.m22() + 1.0f);
            depth.isCurrent = true;
        }
    }

    public void markGeometryInScene(String source) {
        GeometryDepth depth = this.geometryDepths.get(source);
        if (depth != null) depth.isInScene = true;
    }

    public boolean drewForeignSceneGeometry() {
        return this.drewForeignSceneGeometry;
    }

    public AvelVanillaColumns vanillaColumns() {
        return this.vanillaColumns;
    }

    public AvelMovedBlocks movedBlocks() {
        return this.movedBlocks;
    }

    public float[] sceneGeometryDepthRange() {
        for (GeometryDepth depth : this.geometryDepths.values()) {
            if (depth.isInScene && depth.isDrawn && depth.far > 0.0f) {
                depth.depthRange[0] = depth.near;
                depth.depthRange[1] = depth.far;
                return depth.depthRange;
            }
        }
        return null;
    }

    public ChaosGpuTexture[] sceneDepthMergeTargets() {
        if (this.sceneDepthTextures[0] == null) {
            for (int i = 0; i < SCENE_DEPTH_COUNT; i++) {
                ChaosGpuTexture texture = this.executor.createTexture2D("avel scene depthtex" + i, ChaosGpuTextureFormat.R32F, Math.max(1, this.width), Math.max(1, this.height), 1);
                this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_CLAMP);
                this.sceneDepthTextures[i] = texture;
            }
        }
        this.isSceneDepthMerged = true;
        return this.sceneDepthTextures;
    }

    public ChaosGpuTexture mergedSceneDepth(int index) {
        return this.isSceneDepthMerged && index < SCENE_DEPTH_COUNT ? this.sceneDepthTextures[index] : null;
    }

    public ChaosGpuTexture takeCurrentGeometryDepth(Matrix4f inverseProjection) {
        ChaosGpuTexture current = null;
        for (GeometryDepth depth : this.geometryDepths.values()) {
            if (depth.isCurrent && current == null) {
                inverseProjection.set(depth.inverseProjection);
                current = depth.full;
            }
            depth.isCurrent = false;
        }
        return current;
    }

    public ChaosGpuTexture shadowDepthTexture(int index) {
        return this.hasEmptyShadows ? this.shadow.emptyDepthTexture(index, false) : this.shadow.depthTexture(index);
    }

    public ChaosGpuTexture shadowHardwareDepthTexture(int index) {
        return this.hasEmptyShadows ? this.shadow.emptyDepthTexture(index, true) : this.shadow.hardwareDepthTexture(index);
    }

    public ChaosGpuTexture shadowColorTexture(int index) {
        return this.hasEmptyShadows ? this.shadow.emptyColorTexture(index) : this.shadow.colorTexture(index);
    }

    public void setEmptyShadows(boolean hasEmptyShadows) {
        this.hasEmptyShadows = hasEmptyShadows;
    }

    public ChaosGpuTexture shadowColorCompositeWriteTexture(int index) {
        return this.shadow.compositeWriteTexture(index);
    }

    public void flipShadowColorBuffer(int index) {
        this.shadow.flipColor(index);
    }

    public void clearShadowTargets(int minimumColorBuffers) {
        this.shadow.clear(minimumColorBuffers);
    }

    public void copyShadowDepth() {
        this.shadow.copyOpaqueDepthToAllGeometryDepth();
    }

    public void finishShadowPass() {
        this.shadow.finishShadowPass();
    }

    public ChaosGpuTexture shadowDrawDepthTexture() {
        return this.shadow.drawDepthTexture();
    }

    public ChaosGpuTexture shadowDrawColorTexture(int index) {
        return this.shadow.drawColorTexture(index);
    }

    public boolean canCacheShadowCasters() {
        return this.shadow.canCache();
    }

    public void beginStaticShadowCasters(boolean drawsBackCache, boolean clears) {
        this.shadow.cache().beginStaticCasters(drawsBackCache, clears);
    }

    public void beginStaticTranslucentShadowCasters() {
        this.shadow.cache().beginStaticTranslucentCasters();
    }

    public void endStaticShadowCasters() {
        this.shadow.cache().endStaticCasters();
    }

    public void promoteStaticShadowCasters() {
        this.shadow.cache().promoteBack();
    }

    public void restoreShadowCache(int minimumColorBuffers, boolean mayRestoreRegion) {
        this.shadow.restoreCache(minimumColorBuffers, mayRestoreRegion);
    }

    public void holdShadowCasters() {
        this.shadow.holdCasters();
    }

    public boolean holdsShadowCasters() {
        return this.shadow.cache().holdsCasters();
    }

    public void restoreHeldShadowCasters(int minimumColorBuffers) {
        this.shadow.restoreHeldCasters(minimumColorBuffers);
    }

    public AvelShadowDirtyRegion shadowDirtyRegion() {
        return this.shadow.dirtyRegion();
    }

    public void mergeShadowCache() {
        this.shadow.mergeCachedTranslucents();
    }

    public void releaseShadowCache() {
        this.shadow.cache().release();
    }

    public ChaosGpuTexture noiseTexture() {
        return this.customTextures.noiseTexture();
    }

    public ChaosGpuTexture customTexture(String stage, String sampler) {
        return this.customTextures.textureFor(stage, sampler);
    }

    public ChaosGpuTexture typedCustomTexture(String stage, String sampler, int dimensions) {
        return this.customTextures.typedTextureFor(stage, sampler, dimensions);
    }

    public ChaosGpuTexture currentCustomTexture(ChaosGpuTexture texture) {
        return this.customTextures.current(texture);
    }

    public AvelImage image(String name) {
        return this.imagesByName.get(name);
    }

    public AvelImage imageForSampler(String sampler) {
        return this.imagesBySampler.get(sampler);
    }

    public ChaosGpuTexture blackTexture() {
        return this.blackTexture;
    }

    public ChaosGpuTexture whiteTexture() {
        return this.whiteTexture;
    }

    public ChaosGpuTexture defaultNormalsTexture() {
        return this.defaultNormalsTexture;
    }

    public ChaosGpuTexture surfaceDetailTexture() {
        return this.surfaceDetailTexture;
    }

    public ChaosGpuRenderTarget framebuffer(ChaosGpuTexture[] colors, ChaosGpuTexture depth) {
        return this.framebuffers.framebuffer(colors, depth);
    }

    public ChaosGpuRenderTarget framebuffer(ChaosGpuTexture color, ChaosGpuTexture depth) {
        return this.framebuffers.framebuffer(color, depth);
    }

    @Override
    public void close() {
        this.modTargets.closeAll();
        this.framebuffers.closeAll();
        releaseColorBuffers();
        for (ChaosGpuTexture depth : this.depthTextures) AvelGpuResources.closeIfOpen(depth);
        AvelGpuResources.closeIfOpen(this.translucentDepthCopy);
        this.translucentDepthCopy = null;
        closeGeometryDepths();
        closeSceneDepthTextures();
        AvelGpuResources.closeIfOpen(this.swayMotion);
        this.swayMotion = null;
        this.shadow.close();
        this.customTextures.close();
        this.vanillaColumns.close();
        this.movedBlocks.close();
        for (AvelImage image : this.imagesByName.values()) image.close();
        AvelGpuResources.closeIfOpen(this.blackTexture);
        AvelGpuResources.closeIfOpen(this.whiteTexture);
        AvelGpuResources.closeIfOpen(this.defaultNormalsTexture);
        AvelGpuResources.closeIfOpen(this.surfaceDetailTexture);
        //#if MC < 26.3
        this.minecraftTextures.clear();
        //#endif
    }

    private void releaseColorBuffers() {
        for (AvelColorBuffer buffer : this.colorBuffers) {
            if (buffer != null) buffer.close();
        }
        Arrays.fill(this.colorBuffers, null);
    }

    private void recreateDepthTextures() {
        for (int i = 0; i < DEPTH_TEXTURE_COUNT; i++) {
            AvelGpuResources.closeIfOpen(this.depthTextures[i]);
            this.depthTextures[i] = null;
        }
        AvelGpuResources.closeIfOpen(this.translucentDepthCopy);
        this.translucentDepthCopy = null;
        AvelGpuResources.closeIfOpen(this.swayMotion);
        this.swayMotion = null;
        closeGeometryDepths();
        closeSceneDepthTextures();
        this.depthTextures[MAIN_DEPTH] = createScreenDepthTexture("avel depthtex" + MAIN_DEPTH);
        this.framesSinceDepthAllocation = 0;
        this.adoptsGeometryDepth = !hasAllocatedSceneDepth;
        hasAllocatedSceneDepth = true;
    }

    private void reallocateMainDepth() {
        this.framesSinceDepthAllocation = -1;
        ChaosGpuTexture replaced = this.depthTextures[MAIN_DEPTH];
        ChaosGpuTexture adopted = this.adoptsGeometryDepth ? adoptGeometryDepth() : null;
        this.depthTextures[MAIN_DEPTH] = adopted != null ? adopted : createScreenDepthTexture("avel depthtex" + MAIN_DEPTH);
        AvelGpuResources.closeIfOpen(replaced);
        this.framebuffers.closeAll();
    }

    private ChaosGpuTexture adoptGeometryDepth() {
        for (Map.Entry<String, GeometryDepth> entry : this.geometryDepths.entrySet()) {
            GeometryDepth depth = entry.getValue();
            ChaosGpuTexture adopted = depth.full;
            depth.full = createScreenDepthTexture("avel " + entry.getKey() + " depth");
            this.framebuffers.clearDepthToFar(depth.full);
            return adopted;
        }
        return null;
    }

    private void closeGeometryDepths() {
        for (GeometryDepth depth : this.geometryDepths.values()) {
            AvelGpuResources.closeIfOpen(depth.full);
            AvelGpuResources.closeIfOpen(depth.opaque);
        }
        this.geometryDepths.clear();
    }

    private void closeSceneDepthTextures() {
        for (int i = 0; i < SCENE_DEPTH_COUNT; i++) {
            AvelGpuResources.closeIfOpen(this.sceneDepthTextures[i]);
            this.sceneDepthTextures[i] = null;
        }
    }

    private void reallocateRenderSizedImages() {
        for (AvelImage image : this.imagesByName.values()) {
            if (image.followsRenderSize()) {
                image.close();
                image.allocate(this.executor, this.width, this.height);
            }
        }
    }

    private ColorBufferSize colorBufferSize(int index) {
        Map<String, String> renderTargets = this.pack.properties().renderTargets();
        String declaration = renderTargets.get("size.buffer.colortex" + index);
        String legacyName = legacyColorBufferName(index);
        if (declaration == null && legacyName != null) declaration = renderTargets.get("size.buffer." + legacyName);
        ColorBufferSize declared = declaration == null ? null : parseDeclaredSize(index, declaration);
        return declared != null ? declared : new ColorBufferSize(Math.max(1, this.width), Math.max(1, this.height));
    }

    private ColorBufferSize parseDeclaredSize(int index, String declaration) {
        String[] fields = declaration.trim().split("\\s+");
        if (fields.length < 2) return null;
        try {
            boolean isScreenRelative = fields[0].contains(".") || fields[1].contains(".");
            if (isScreenRelative) {
                int scaledWidth = Math.round(this.width * Float.parseFloat(fields[0]));
                int scaledHeight = Math.round(this.height * Float.parseFloat(fields[1]));
                return new ColorBufferSize(Math.max(1, scaledWidth), Math.max(1, scaledHeight));
            }
            return new ColorBufferSize(Math.max(1, Integer.parseInt(fields[0])), Math.max(1, Integer.parseInt(fields[1])));
        } catch (NumberFormatException exception) {
            this.problems.add("Malformed size.buffer.colortex" + index + " = " + declaration);
            return null;
        }
    }

    private ChaosGpuTexture createScreenDepthTexture(String label) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, ChaosGpuTextureFormat.DEPTH32F, Math.max(1, this.width), Math.max(1, this.height), 1);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_CLAMP);
        return texture;
    }

    private ChaosGpuTexture createSurfaceDetailTexture() {
        ChaosGpuTexture texture = this.executor.createTexture2D("avel surface detail", ChaosGpuTextureFormat.RGBA8, SURFACE_DETAIL_SIZE, SURFACE_DETAIL_SIZE, SURFACE_DETAIL_LEVELS);
        int texels = SURFACE_DETAIL_SIZE * SURFACE_DETAIL_SIZE;
        ByteBuffer pixels = MemoryUtil.memAlloc(texels * RGBA_PIXEL_BYTES);
        SplittableRandom random = new SplittableRandom(SURFACE_DETAIL_SEED);
        for (int i = 0; i < texels; i++) {
            byte value = (byte) random.nextInt(SURFACE_DETAIL_DARKEST, 256);
            pixels.put(value)
                    .put(value)
                    .put(value)
                    .put((byte) 255);
        }
        pixels.flip();
        this.executor.writeTexture2D(texture, 0, 0, SURFACE_DETAIL_SIZE, SURFACE_DETAIL_SIZE, ChaosGpuTextureFormat.RGBA8, pixels);
        MemoryUtil.memFree(pixels);
        this.executor.generateMipmaps(texture);
        this.executor.setSampler(texture, ChaosGpuSampler.of(ChaosGpuSampler.Filter.LINEAR, ChaosGpuSampler.Filter.NEAREST, ChaosGpuSampler.Wrap.REPEAT, true, false));
        return texture;
    }

    private ChaosGpuTexture createSolidTexture(String label, int red, int green, int blue, int alpha) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, ChaosGpuTextureFormat.RGBA8, 1, 1, 1);
        ByteBuffer pixel = MemoryUtil.memAlloc(RGBA_PIXEL_BYTES);
        pixel.put((byte) red)
                .put((byte) green)
                .put((byte) blue)
                .put((byte) alpha)
                .flip();
        this.executor.writeTexture2D(texture, 0, 0, 1, 1, ChaosGpuTextureFormat.RGBA8, pixel);
        MemoryUtil.memFree(pixel);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_REPEAT);
        return texture;
    }

    private void createDeclaredImages() {
        boolean hasShaderImages = AvelGpuCapabilities.hasCustomImages(this.executor);
        for (Map.Entry<String, String> entry : this.pack.properties().flags().entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(IMAGE_PREFIX)) continue;
            if (!hasShaderImages) {
                this.problems.add("image.* declarations are skipped: this GPU has no shader images");
                return;
            }
            AvelImageDeclaration declaration = parseImageDeclaration(key, entry.getValue());
            if (declaration != null) registerImage(declaration);
        }
    }

    private AvelImageDeclaration parseImageDeclaration(String key, String declaration) {
        try {
            return AvelImageDeclaration.parse(key.substring(IMAGE_PREFIX.length()), declaration);
        } catch (IllegalArgumentException exception) {
            this.problems.add(key + ": " + exception.getMessage());
            return null;
        }
    }

    private void registerImage(AvelImageDeclaration declaration) {
        AvelImage image = new AvelImage(declaration);
        image.allocate(this.executor, this.width, this.height);
        this.imagesByName.put(declaration.name(), image);
        if (declaration.hasSampler()) this.imagesBySampler.put(declaration.samplerName(), image);
    }

    private record ColorBufferSize(int width, int height) {
    }

    private static final class GeometryDepth {
        private ChaosGpuTexture full;
        private final ChaosGpuTexture opaque;
        private final Matrix4f inverseProjection = new Matrix4f();
        private boolean isDrawn;
        private final float[] depthRange = new float[2];
        private boolean isCurrent;
        private boolean isInScene;
        private float near;
        private float far;

        GeometryDepth(ChaosGpuTexture full, ChaosGpuTexture opaque) {
            this.full = full;
            this.opaque = opaque;
        }
    }

    //#if MC < 26.3
    private final Int2ObjectOpenHashMap<ChaosGpuTexture> minecraftTextures = new Int2ObjectOpenHashMap<>();

    public ChaosGpuTexture minecraftTexture(int glTextureId) {
        if (glTextureId <= 0) return this.blackTexture;
        ChaosGpuTexture texture = this.minecraftTextures.get(glTextureId);
        if (texture == null) {
            texture = ChaosGlInterop.wrapTexture(glTextureId, "minecraft texture " + glTextureId);
            this.minecraftTextures.put(glTextureId, texture);
        }
        return texture;
    }
    //#endif
}
