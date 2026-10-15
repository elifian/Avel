package dev.elifian.chaoslumen.common.runtime.texture.target;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.runtime.LumenGpuCapabilities;
import dev.elifian.chaoslumen.common.runtime.texture.LumenCustomTextures;
import dev.elifian.chaoslumen.common.runtime.texture.LumenGpuResources;
import dev.elifian.chaoslumen.common.runtime.texture.LumenImage;
import dev.elifian.chaoslumen.common.runtime.texture.LumenImageDeclaration;
import dev.elifian.chaoslumen.common.runtime.texture.LumenPackTextures;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;

public final class LumenTargets implements AutoCloseable {
    public static final int MAX_COLOR_BUFFERS = 32;
    private static final List<String> LEGACY_COLOR_BUFFER_NAMES = List.of("gcolor", "gdepth", "gnormal", "composite",
            "gaux1", "gaux2", "gaux3", "gaux4");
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

    private final ChaosGpuExecutor executor;
    private final LumenPack pack;
    private final List<String> problems = new ArrayList<>();
    private final LumenFramebuffers framebuffers;
    private final LumenModTargets modTargets;
    private final LumenShadowTargets shadow;
    private final LumenColorBuffer[] colorBuffers = new LumenColorBuffer[MAX_COLOR_BUFFERS];
    private final LumenColorBufferSpec[] colorBufferSpecs = new LumenColorBufferSpec[MAX_COLOR_BUFFERS];
    private final ChaosGpuTexture[] depthTextures = new ChaosGpuTexture[DEPTH_TEXTURE_COUNT];
    private final boolean[] sampledDepth = new boolean[DEPTH_TEXTURE_COUNT];
    private final Int2ObjectOpenHashMap<ChaosGpuTexture> minecraftTextures = new Int2ObjectOpenHashMap<>();
    private final Map<String, LumenImage> imagesByName = new HashMap<>();
    private final Map<String, LumenImage> imagesBySampler = new HashMap<>();
    private final ChaosGpuTexture blackTexture;
    private final ChaosGpuTexture whiteTexture;
    private final ChaosGpuTexture defaultNormalsTexture;
    private final ChaosGpuTexture surfaceDetailTexture;
    private final LumenCustomTextures customTextures;
    private final Map<String, GeometryDepth> geometryDepths = new HashMap<>();
    private final ChaosGpuTexture[] sceneDepthTextures = new ChaosGpuTexture[SCENE_DEPTH_COUNT];
    private boolean isSceneDepthMerged;
    private static final float[] NO_SWAY = {0.0f, 0.0f, 0.0f, 0.0f};
    private ChaosGpuTexture translucentDepthCopy;
    private ChaosGpuTexture swayMotion;
    private int width;
    private int height;

    public LumenTargets(ChaosGpuExecutor executor, LumenPack pack, LumenPackTextures packTextures,
            int maxShadowMapResolution) {
        this.executor = executor;
        this.pack = pack;
        LumenRenderableFormats renderableFormats = LumenRenderableFormats.of(executor, this.problems::add);
        for (int i = 0; i < MAX_COLOR_BUFFERS; i++) {
            this.colorBufferSpecs[i] = LumenColorBufferSpec.fromConstants(pack.constants(), i, renderableFormats);
        }
        this.framebuffers = new LumenFramebuffers(executor);
        this.modTargets = new LumenModTargets(executor, this.framebuffers);
        this.shadow = new LumenShadowTargets(executor, pack, this.framebuffers, maxShadowMapResolution,
                renderableFormats, this.problems::add);
        this.blackTexture = createSolidTexture("lumen black", 0, 0, 0, 0);
        this.whiteTexture = createSolidTexture("lumen white", 255, 255, 255, 255);
        this.defaultNormalsTexture = createSolidTexture("lumen normals", 128, 128, 255, 255);
        this.surfaceDetailTexture = createSurfaceDetailTexture();
        this.customTextures = new LumenCustomTextures(executor, pack, packTextures, this.problems);
        createDeclaredImages();
    }

    public static int legacyColorBufferIndex(String name) {
        return LEGACY_COLOR_BUFFER_NAMES.indexOf(name);
    }

    public static int parseBufferIndex(String digits) {
        if (digits.isEmpty() || digits.length() > MAX_BUFFER_INDEX_DIGITS) {
            return -1;
        }
        for (int i = 0; i < digits.length(); i++) {
            if (!Character.isDigit(digits.charAt(i))) {
                return -1;
            }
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
        if (width == this.width && height == this.height) {
            return;
        }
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

    public LumenColorBuffer colorBuffer(int index) {
        LumenColorBuffer buffer = this.colorBuffers[index];
        if (buffer == null) {
            buffer = new LumenColorBuffer(this.colorBufferSpecs[index]);
            ColorBufferSize size = colorBufferSize(index);
            buffer.allocateTextures(this.executor, size.width(), size.height(), 1);
            this.colorBuffers[index] = buffer;
            this.framebuffers.clearColor(buffer.readTexture(), buffer.spec().clearColor());
            this.framebuffers.clearColor(buffer.writeTexture(), buffer.spec().clearColor());
        }
        return buffer;
    }

    public LumenColorBuffer allocatedColorBuffer(int index) {
        return this.colorBuffers[index];
    }

    public void generateColorMipmaps(int index) {
        LumenColorBuffer buffer = colorBuffer(index);
        if (!buffer.hasMipChain()) {
            ColorBufferSize size = colorBufferSize(index);
            int mipLevels = LumenTextureFormats.fullMipChainLength(Math.max(size.width(), size.height()));
            if (mipLevels > 1) {
                buffer.reallocateWithMipChain(this.executor, size.width(), size.height(), mipLevels);
                this.framebuffers.closeAll();
            }
        }
        if (buffer.hasMipChain()) {
            buffer.generateReadTextureMipmaps(this.executor);
        }
    }

    public void flipColorBuffer(int index) {
        LumenColorBuffer buffer = this.colorBuffers[index];
        if (buffer != null) {
            buffer.swapReadAndWriteTextures();
        }
    }

    public void clearFrame(float[] fogColor) {
        for (LumenColorBuffer buffer : this.colorBuffers) {
            if (buffer == null) {
                continue;
            }
            buffer.restoreSamplerAfterMipmapping(this.executor);
            if (buffer.spec().shouldClear()) {
                this.framebuffers.clearColor(buffer.readTexture(), buffer.spec().frameClearColor(fogColor));
            }
        }
        this.framebuffers.clearDepthToFar(this.depthTextures[MAIN_DEPTH]);
        if (this.swayMotion != null) {
            this.framebuffers.clearColor(this.swayMotion, NO_SWAY);
        }
        for (GeometryDepth depth : this.geometryDepths.values()) {
            if (depth.isDrawn) {
                depth.isDrawn = false;
                depth.isInScene = false;
                this.framebuffers.clearDepthToFar(depth.full);
                this.framebuffers.clearDepthToFar(depth.opaque);
            }
        }
        this.isSceneDepthMerged = false;
    }

    public ChaosGpuTexture swayMotionTexture() {
        if (this.swayMotion == null) {
            this.swayMotion = this.executor.createTexture2D("lumen sway motion", ChaosGpuTextureFormat.RG16F,
                    Math.max(1, this.width), Math.max(1, this.height), 1);
            this.executor.setSampler(this.swayMotion, ChaosGpuSampler.NEAREST_CLAMP);
            this.framebuffers.clearColor(this.swayMotion, NO_SWAY);
        }
        return this.swayMotion;
    }

    public ChaosGpuTexture depthTexture(int index) {
        return this.depthTextures[index > MAIN_DEPTH && index < DEPTH_TEXTURE_COUNT ? index : MAIN_DEPTH];
    }

    public void copyDepthInto(int depthIndex) {
        if (depthIndex > MAIN_DEPTH && depthIndex < DEPTH_TEXTURE_COUNT && this.sampledDepth[depthIndex]) {
            this.executor.copyTexture(this.depthTextures[MAIN_DEPTH], this.depthTextures[depthIndex]);
        }
    }

    public void markDepthSampled(int index) {
        if (index > MAIN_DEPTH && index < DEPTH_TEXTURE_COUNT) {
            this.sampledDepth[index] = true;
        }
    }

    public ChaosGpuTexture copyTranslucentDepth() {
        if (this.translucentDepthCopy == null) {
            this.translucentDepthCopy = createScreenDepthTexture("lumen translucent depth");
        }
        this.executor.copyTexture(this.depthTextures[MAIN_DEPTH], this.translucentDepthCopy);
        return this.translucentDepthCopy;
    }

    public ChaosGpuTexture geometryDepth(String source, boolean opaqueOnly) {
        GeometryDepth depth = geometryDepth(source);
        return opaqueOnly ? depth.opaque : depth.full;
    }

    public ChaosGpuTexture drawnGeometryDepth() {
        for (GeometryDepth depth : this.geometryDepths.values()) {
            if (depth.isDrawn) {
                return depth.full;
            }
        }
        return this.depthTextures[MAIN_DEPTH];
    }

    public ChaosGpuTexture drawnGeometryOpaqueDepth() {
        for (GeometryDepth depth : this.geometryDepths.values()) {
            if (depth.isDrawn) {
                return depth.opaque;
            }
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
            depth = new GeometryDepth(createScreenDepthTexture("lumen " + source + " depth"),
                    createScreenDepthTexture("lumen " + source + " opaque depth"));
            this.framebuffers.clearDepthToFar(depth.full);
            this.framebuffers.clearDepthToFar(depth.opaque);
            this.geometryDepths.put(source, depth);
        }
        return depth;
    }

    public void clearGeometryDepth(String source) {
        GeometryDepth depth = this.geometryDepths.get(source);
        if (depth != null && depth.isDrawn) {
            this.framebuffers.clearDepthToFar(depth.full);
        }
    }

    public void copyGeometryOpaqueDepth(String source) {
        GeometryDepth depth = this.geometryDepths.get(source);
        if (depth != null) {
            this.executor.copyTexture(depth.full, depth.opaque);
        }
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
        if (depth != null) {
            depth.isInScene = true;
        }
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
                ChaosGpuTexture texture = this.executor.createTexture2D("lumen scene depthtex" + i,
                        ChaosGpuTextureFormat.R32F, Math.max(1, this.width), Math.max(1, this.height), 1);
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
        return this.shadow.depthTexture(index);
    }

    public ChaosGpuTexture shadowHardwareDepthTexture(int index) {
        return this.shadow.hardwareDepthTexture(index);
    }

    public ChaosGpuTexture shadowColorTexture(int index) {
        return this.shadow.colorTexture(index);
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

    public ChaosGpuTexture noiseTexture() {
        return this.customTextures.noiseTexture();
    }

    public ChaosGpuTexture customTexture(String stage, String sampler) {
        return this.customTextures.textureFor(stage, sampler);
    }

    public ChaosGpuTexture typedCustomTexture(String stage, String sampler, int dimensions) {
        return this.customTextures.typedTextureFor(stage, sampler, dimensions);
    }

    public LumenImage image(String name) {
        return this.imagesByName.get(name);
    }

    public LumenImage imageForSampler(String sampler) {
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

    public ChaosGpuTexture minecraftTexture(int glTextureId) {
        if (glTextureId <= 0) {
            return this.blackTexture;
        }
        ChaosGpuTexture texture = this.minecraftTextures.get(glTextureId);
        if (texture == null) {
            texture = ChaosGlInterop.wrapTexture(glTextureId, "minecraft texture " + glTextureId);
            this.minecraftTextures.put(glTextureId, texture);
        }
        return texture;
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
        for (ChaosGpuTexture depth : this.depthTextures) {
            LumenGpuResources.closeIfOpen(depth);
        }
        LumenGpuResources.closeIfOpen(this.translucentDepthCopy);
        this.translucentDepthCopy = null;
        closeGeometryDepths();
        closeSceneDepthTextures();
        LumenGpuResources.closeIfOpen(this.swayMotion);
        this.swayMotion = null;
        this.shadow.close();
        this.customTextures.close();
        for (LumenImage image : this.imagesByName.values()) {
            image.close();
        }
        LumenGpuResources.closeIfOpen(this.blackTexture);
        LumenGpuResources.closeIfOpen(this.whiteTexture);
        LumenGpuResources.closeIfOpen(this.defaultNormalsTexture);
        LumenGpuResources.closeIfOpen(this.surfaceDetailTexture);
        this.minecraftTextures.clear();
    }

    private void releaseColorBuffers() {
        for (LumenColorBuffer buffer : this.colorBuffers) {
            if (buffer != null) {
                buffer.close();
            }
        }
        Arrays.fill(this.colorBuffers, null);
    }

    private void recreateDepthTextures() {
        for (int i = 0; i < DEPTH_TEXTURE_COUNT; i++) {
            LumenGpuResources.closeIfOpen(this.depthTextures[i]);
            this.depthTextures[i] = createScreenDepthTexture("lumen depthtex" + i);
        }
        LumenGpuResources.closeIfOpen(this.translucentDepthCopy);
        this.translucentDepthCopy = null;
        LumenGpuResources.closeIfOpen(this.swayMotion);
        this.swayMotion = null;
        closeGeometryDepths();
        closeSceneDepthTextures();
    }

    private void closeGeometryDepths() {
        for (GeometryDepth depth : this.geometryDepths.values()) {
            LumenGpuResources.closeIfOpen(depth.full);
            LumenGpuResources.closeIfOpen(depth.opaque);
        }
        this.geometryDepths.clear();
    }

    private void closeSceneDepthTextures() {
        for (int i = 0; i < SCENE_DEPTH_COUNT; i++) {
            LumenGpuResources.closeIfOpen(this.sceneDepthTextures[i]);
            this.sceneDepthTextures[i] = null;
        }
    }

    private void reallocateRenderSizedImages() {
        for (LumenImage image : this.imagesByName.values()) {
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
        if (declaration == null && legacyName != null) {
            declaration = renderTargets.get("size.buffer." + legacyName);
        }
        ColorBufferSize declared = declaration == null ? null : parseDeclaredSize(index, declaration);
        return declared != null ? declared : new ColorBufferSize(Math.max(1, this.width), Math.max(1, this.height));
    }

    private ColorBufferSize parseDeclaredSize(int index, String declaration) {
        String[] fields = declaration.trim().split("\\s+");
        if (fields.length < 2) {
            return null;
        }
        try {
            boolean isScreenRelative = fields[0].contains(".") || fields[1].contains(".");
            if (isScreenRelative) {
                int scaledWidth = Math.round(this.width * Float.parseFloat(fields[0]));
                int scaledHeight = Math.round(this.height * Float.parseFloat(fields[1]));
                return new ColorBufferSize(Math.max(1, scaledWidth), Math.max(1, scaledHeight));
            }
            return new ColorBufferSize(Math.max(1, Integer.parseInt(fields[0])),
                    Math.max(1, Integer.parseInt(fields[1])));
        } catch (NumberFormatException exception) {
            this.problems.add("Malformed size.buffer.colortex" + index + " = " + declaration);
            return null;
        }
    }

    private ChaosGpuTexture createScreenDepthTexture(String label) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, ChaosGpuTextureFormat.DEPTH32F,
                Math.max(1, this.width), Math.max(1, this.height), 1);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_CLAMP);
        return texture;
    }

    private ChaosGpuTexture createSurfaceDetailTexture() {
        ChaosGpuTexture texture = this.executor.createTexture2D("lumen surface detail", ChaosGpuTextureFormat.RGBA8,
                SURFACE_DETAIL_SIZE, SURFACE_DETAIL_SIZE, SURFACE_DETAIL_LEVELS);
        int texels = SURFACE_DETAIL_SIZE * SURFACE_DETAIL_SIZE;
        ByteBuffer pixels = MemoryUtil.memAlloc(texels * RGBA_PIXEL_BYTES);
        SplittableRandom random = new SplittableRandom(SURFACE_DETAIL_SEED);
        for (int i = 0; i < texels; i++) {
            byte value = (byte) random.nextInt(SURFACE_DETAIL_DARKEST, 256);
            pixels.put(value).put(value).put(value).put((byte) 255);
        }
        pixels.flip();
        this.executor.writeTexture2D(texture, 0, 0, SURFACE_DETAIL_SIZE, SURFACE_DETAIL_SIZE,
                ChaosGpuTextureFormat.RGBA8, pixels);
        MemoryUtil.memFree(pixels);
        this.executor.generateMipmaps(texture);
        this.executor.setSampler(texture, new ChaosGpuSampler(ChaosGpuSampler.Filter.LINEAR,
                ChaosGpuSampler.Filter.NEAREST, ChaosGpuSampler.Wrap.REPEAT, true, false));
        return texture;
    }

    private ChaosGpuTexture createSolidTexture(String label, int red, int green, int blue, int alpha) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, ChaosGpuTextureFormat.RGBA8, 1, 1, 1);
        ByteBuffer pixel = MemoryUtil.memAlloc(RGBA_PIXEL_BYTES);
        pixel.put((byte) red).put((byte) green).put((byte) blue).put((byte) alpha).flip();
        this.executor.writeTexture2D(texture, 0, 0, 1, 1, ChaosGpuTextureFormat.RGBA8, pixel);
        MemoryUtil.memFree(pixel);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_REPEAT);
        return texture;
    }

    private void createDeclaredImages() {
        boolean hasShaderImages = LumenGpuCapabilities.hasCustomImages(this.executor);
        for (Map.Entry<String, String> entry : this.pack.properties().flags().entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(IMAGE_PREFIX)) {
                continue;
            }
            if (!hasShaderImages) {
                this.problems.add("image.* declarations are skipped: this GPU has no shader images");
                return;
            }
            LumenImageDeclaration declaration = parseImageDeclaration(key, entry.getValue());
            if (declaration != null) {
                registerImage(declaration);
            }
        }
    }

    private LumenImageDeclaration parseImageDeclaration(String key, String declaration) {
        try {
            return LumenImageDeclaration.parse(key.substring(IMAGE_PREFIX.length()), declaration);
        } catch (IllegalArgumentException exception) {
            this.problems.add(key + ": " + exception.getMessage());
            return null;
        }
    }

    private void registerImage(LumenImageDeclaration declaration) {
        LumenImage image = new LumenImage(declaration);
        image.allocate(this.executor, this.width, this.height);
        this.imagesByName.put(declaration.name(), image);
        if (declaration.hasSampler()) {
            this.imagesBySampler.put(declaration.samplerName(), image);
        }
    }

    private record ColorBufferSize(int width, int height) {
    }

    private static final class GeometryDepth {
        private final ChaosGpuTexture full;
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
}
