package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanAccess;
import dev.elifian.avel.common.graph.AvelPlanResource;
import dev.elifian.avel.common.graph.AvelPlanState;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.graph.AvelPlanTexture;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuColorAttachment;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPassDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureType;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureViewDescriptor;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import org.jetbrains.annotations.Nullable;

/**
 * Physical textures and buffers of one {@link AvelFramePlan}, indexed like {@link AvelFramePlan#textures()}, and the
 * host textures of its host resources, indexed like {@link AvelFramePlan#resources()}.
 *
 * <p>Nothing is allocated until the first {@link #resize}; after that only a size change allocates. A texture that holds
 * a resource whose contents outlive the frame is cleared to that resource's clear value when it is created, every
 * slot of a pair or history ring alike. A texture read by a {@code Mipmaps} step gets its full mip chain.
 *
 * <p>Render thread only. Owns every texture, view, target and buffer it creates; the host textures stay the host's.
 */
public final class AvelGraphTextures implements AutoCloseable {
    /** Host state the plan's GPU work disturbs: texture units, resource bindings, fixed-function state. */
    public static final int HOST_PARTS = ChaosGpuHostState.TEXTURE_UNIT | ChaosGpuHostState.RESET_BINDINGS | ChaosGpuHostState.RENDER_STATE;
    private static final String IMAGE_CLEAR_SHADER = "runtime/clear_image.csh";
    private static final int IMAGE_CLEAR_GROUP_SIZE = 8;
    private static final int IMAGE_CLEAR_UNIT = 0;
    private static final float FAR_DEPTH = 1.0f;
    private static final ChaosGpuTexture[] NO_COLORS = new ChaosGpuTexture[0];
    private static final long CLEAR_WORD_BYTES = Integer.BYTES;

    /** How a texture is cleared, chosen from its shape and format when it is created. */
    private enum ClearPath {
        /** Zero fill of a buffer. */
        BUFFER,
        /** One render target per layer: any color for float and normalized formats, any depth for depth formats. */
        TARGET,
        /** One render pass per layer that clears to zero: integer formats, whose float clear is undefined. */
        ZERO_PASS,
        /** Compute pass storing zero into every texel of a 3D texture, which no render target attaches whole. */
        IMAGE
    }

    private final ChaosGpuExecutor executor;
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final AvelFramePlan plan;
    private final Consumer<String> problems;
    private final AvelRenderableFormats renderableFormats;
    private final int count;
    private final ChaosGpuResource[] resources;
    private final ChaosGpuTextureFormat[] formats;
    private final int[] levels;
    private final int[] widths;
    private final int[] heights;
    private final int[] depths;
    private final ClearPath[] clearPaths;
    private final @Nullable ChaosGpuRenderTarget[][] clearTargets;
    private final @Nullable ChaosGpuRenderPassDescriptor[][] zeroPasses;
    private final @Nullable ChaosGpuTexture[][] layerViews;
    private final @Nullable AvelGraphClear[] creationClears;
    private final ChaosGpuTexture[] hostTextures;
    /** 1x1 stand-ins of the 2D shadow map textures, cleared to their frame clear, made on the first region window. */
    private final @Nullable ChaosGpuTexture[] emptyShadows;
    private final Map<ChaosGpuTextureFormat, ChaosGpuPipeline> imageClears = new EnumMap<>(ChaosGpuTextureFormat.class);
    private final Map<ChaosGpuTextureFormat, AvelPipelineBuild> imageClearBuilds = new EnumMap<>(ChaosGpuTextureFormat.class);
    private final ChaosGpuBindings imageClearBindings = new ChaosGpuBindings();
    private int renderWidth;
    private int renderHeight;
    private int screenWidth;
    private int screenHeight;
    private ToIntFunction<String> shadowResolution = view -> 1;
    private int generation;
    private boolean hasEmptyShadows;
    private boolean isEmptyShadows;

    public AvelGraphTextures(ChaosGpuExecutor executor, AvelFramePlan plan, Consumer<String> problems) {
        this.executor = executor;
        this.plan = plan;
        this.problems = problems;
        this.renderableFormats = AvelRenderableFormats.of(executor, problems);
        this.count = plan.textures().size();
        this.resources = new ChaosGpuResource[this.count];
        this.formats = new ChaosGpuTextureFormat[this.count];
        this.levels = new int[this.count];
        this.widths = new int[this.count];
        this.heights = new int[this.count];
        this.depths = new int[this.count];
        this.clearPaths = new ClearPath[this.count];
        this.clearTargets = new ChaosGpuRenderTarget[this.count][];
        this.zeroPasses = new ChaosGpuRenderPassDescriptor[this.count][];
        this.layerViews = new ChaosGpuTexture[this.count][];
        this.creationClears = new AvelGraphClear[this.count];
        this.hostTextures = new ChaosGpuTexture[plan.resources().size()];
        this.emptyShadows = new ChaosGpuTexture[this.count];
        boolean[] isMipmapped = mipmappedTextures(plan);
        for (int i = 0; i < this.count; i++) {
            AvelPlanTexture texture = plan.textures().get(i);
            this.creationClears[i] = creationClear(texture);
            if (texture.allocation() instanceof AvelGraphResource.Texture allocation) {
                this.formats[i] = format(texture, allocation);
                this.levels[i] = isMipmapped[i] || allocation.mipLevels() == 0 ? 0 : allocation.mipLevels();
            }
        }
    }

    /**
     * Brings every texture to the sizes of this frame, recreating and clearing those whose size changed, and bumps the
     * {@link #generation()} when anything was recreated. Callable at any point of the host's frame: the clears run
     * between a capture and a restore of the host state.
     *
     * @param shadowResolution side in texels of the shadow map of a shadow view; kept until the next call
     */
    public void resize(int renderWidth, int renderHeight, int screenWidth, int screenHeight, ToIntFunction<String> shadowResolution) {
        this.renderWidth = renderWidth;
        this.renderHeight = renderHeight;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.shadowResolution = shadowResolution;
        boolean isChanged = false;
        for (int i = 0; i < this.count; i++) {
            AvelGraphResource allocation = this.plan.textures().get(i).allocation();
            AvelGraphSize size = allocation.size();
            int width = width(size);
            int height = height(size);
            int depth = size instanceof AvelGraphSize.Fixed fixed ? fixed.depth() : 1;
            if (this.resources[i] != null && width == this.widths[i] && height == this.heights[i] && depth == this.depths[i]) continue;
            if (!isChanged) this.executor.captureHostState(this.hostState, HOST_PARTS);
            release(i);
            this.widths[i] = width;
            this.heights[i] = height;
            this.depths[i] = depth;
            create(i, allocation);
            AvelGraphClear clear = this.creationClears[i];
            if (clear != null) clearTexture(i, clear, null);
            isChanged = true;
        }
        if (!isChanged) return;
        this.executor.restoreHostState(this.hostState);
        this.generation++;
    }

    /**
     * Takes over textures of the plan this one replaces; call before the first {@link #resize}, which recreates an
     * adopted texture only when its size differs. Texture i gets previous's texture previousTextures[i] when that one
     * exists with the same format and mip levels. Adopted textures leave previous, whose close no longer releases them.
     *
     * @param previousTextures index into previous's textures for each texture of this plan, or -1, as
     *     {@code AvelPlanCarryOver} matched them
     */
    public void adopt(AvelGraphTextures previous, int[] previousTextures) {
        this.imageClears.putAll(previous.imageClears);
        previous.imageClears.clear();
        for (int i = 0; i < this.count; i++) {
            int source = previousTextures[i];
            if (source < 0 || previous.resources[source] == null || previous.formats[source] != this.formats[i] || previous.levels[source] != this.levels[i]) continue;
            this.resources[i] = previous.resources[source];
            this.widths[i] = previous.widths[source];
            this.heights[i] = previous.heights[source];
            this.depths[i] = previous.depths[source];
            this.clearPaths[i] = previous.clearPaths[source];
            this.clearTargets[i] = previous.clearTargets[source];
            this.zeroPasses[i] = previous.zeroPasses[source];
            this.layerViews[i] = previous.layerViews[source];
            if (this.clearPaths[i] == ClearPath.IMAGE) startImageClear(this.formats[i]);
            previous.resources[source] = null;
            previous.clearTargets[source] = null;
            previous.zeroPasses[source] = null;
            previous.layerViews[source] = null;
        }
    }

    /** Counts recreations; anything built on texture identities is stale once this changes. */
    public int generation() {
        return this.generation;
    }

    /** Sets the host texture behind a host resource; the host keeps ownership. */
    public void setHost(int resource, ChaosGpuTexture texture) {
        this.hostTextures[resource] = texture;
    }

    /**
     * Switches the shadow maps accesses touch to empty stand-ins and back: a region view draws without the main view's
     * shadows, whose shadow pass it never runs. On while a region window is open or swapped in for a replay.
     */
    public void setEmptyShadows(boolean isEmpty) {
        if (isEmpty && !this.hasEmptyShadows) this.createEmptyShadows();
        this.isEmptyShadows = isEmpty;
    }

    /** Returns the texture an access touches this frame, the host's own for a host resource. */
    public ChaosGpuTexture texture(AvelPlanAccess access, AvelPlanState state) {
        return (ChaosGpuTexture) this.resource(access, state);
    }

    /** Returns the texture or buffer an access touches this frame. */
    public ChaosGpuResource resource(AvelPlanAccess access, AvelPlanState state) {
        int texture = state.texture(access);
        if (texture == AvelPlanState.HOST_TEXTURE) return this.hostTextures[access.resource()];
        return this.isEmptyShadows && this.emptyShadows[texture] != null ? this.emptyShadows[texture] : this.resources[texture];
    }

    /**
     * Hands every render-sized color texture a region window clears, on its current side, to collector with its format:
     * the textures {@link #clearRegion} clears through a render target, depth formats left out.
     */
    public void forEachRegionColor(AvelPlanState state, BiConsumer<ChaosGpuTexture, ChaosGpuTextureFormat> collector) {
        for (int resource = 0; resource < this.plan.resources().size(); resource++) {
            if (this.regionClear(resource) == null) continue;
            int current = state.texture(resource, AvelPlanAccess.Side.CURRENT, 0);
            if (this.clearPaths[current] == ClearPath.TARGET && !this.formats[current].isDepth()) collector.accept((ChaosGpuTexture) this.resources[current], this.formats[current]);
        }
    }

    /** Returns the texture of a graph-owned texture resource on a pair side this frame. */
    public ChaosGpuTexture texture(int resource, AvelPlanAccess.Side side, AvelPlanState state) {
        return (ChaosGpuTexture) this.resources[state.texture(resource, side, 0)];
    }

    /** Returns the current texture of a resource, the host's own for a host resource. */
    public ChaosGpuResource current(int resource, AvelPlanState state) {
        int texture = state.texture(resource, AvelPlanAccess.Side.CURRENT, 0);
        return texture == AvelPlanState.HOST_TEXTURE ? this.hostTextures[resource] : this.resources[texture];
    }

    /** Returns the format of a texture resource's allocation; null for buffers and host resources. */
    public @Nullable ChaosGpuTextureFormat format(int resource) {
        List<Integer> textures = this.plan.resources().get(resource).textures();
        return textures.isEmpty() ? null : this.formats[textures.get(0)];
    }

    /**
     * Clears the current texture of a resource to value: a {@link AvelGraphClear.Color}, {@link AvelGraphClear.Depth},
     * {@link AvelGraphClear.Fog} with fog as red, green, blue and alpha, or anything else to zero and far depth. Formats
     * without a render target clear only to zero; another color is reported and cleared to zero.
     */
    public void clear(int resource, AvelGraphClear value, float @Nullable [] fog, AvelPlanState state) {
        clearTexture(state.texture(resource, AvelPlanAccess.Side.CURRENT, 0), value, fog);
    }

    /** Clears the texture an access touches this frame, like {@link #clear(int, AvelGraphClear, float[], AvelPlanState)}. */
    public void clear(AvelPlanAccess access, AvelGraphClear value, float @Nullable [] fog, AvelPlanState state) {
        clearTexture(state.texture(access), value, fog);
    }

    /**
     * Clears the current side of every render-sized texture the plan clears each frame, color and depth alike, to its
     * frame clear, with sky for {@link AvelGraphClear.Fog}; conditional clears clear unconditionally, since a region
     * window starts a new scene. The caller scissors the clears to the window; integer and 3D textures are left alone,
     * as a scissor doesn't reach their zero passes and compute clears.
     */
    public void clearRegion(float[] sky, AvelPlanState state) {
        for (int resource = 0; resource < this.plan.resources().size(); resource++) {
            AvelGraphClear clear = this.regionClear(resource);
            if (clear == null) continue;
            int current = state.texture(resource, AvelPlanAccess.Side.CURRENT, 0);
            if (this.clearPaths[current] == ClearPath.TARGET) clearTargets(current, clear, sky);
        }
    }

    /** Returns the frame clear of a graph-owned render-sized texture resource, conditional or not, or null for others. */
    private @Nullable AvelGraphClear regionClear(int resource) {
        AvelPlanResource planResource = this.plan.resources().get(resource);
        if (planResource.residency() == AvelPlanResource.Residency.HOST || !(planResource.definition() instanceof AvelGraphResource.Texture texture)) return null;
        if (!(texture.size() instanceof AvelGraphSize.Render)) return null;
        AvelGraphClear clear = texture.clear() instanceof AvelGraphClear.When when ? when.clear() : texture.clear();
        return clear instanceof AvelGraphClear.Color || clear instanceof AvelGraphClear.Fog || clear instanceof AvelGraphClear.Depth ? clear : null;
    }

    public int renderWidth() {
        return this.renderWidth;
    }

    public int renderHeight() {
        return this.renderHeight;
    }

    public int screenWidth() {
        return this.screenWidth;
    }

    public int screenHeight() {
        return this.screenHeight;
    }

    public int shadowResolution(String view) {
        return this.shadowResolution.applyAsInt(view);
    }

    @Override
    public void close() {
        for (int i = 0; i < this.count; i++) release(i);
        for (ChaosGpuTexture empty : this.emptyShadows) {
            if (empty != null) empty.close();
        }
        for (ChaosGpuPipeline pipeline : this.imageClears.values()) pipeline.close();
        this.imageClears.clear();
        for (AvelPipelineBuild build : this.imageClearBuilds.values()) build.cancel();
        this.imageClearBuilds.clear();
    }

    private void clearTexture(int texture, AvelGraphClear value, float @Nullable [] fog) {
        switch (this.clearPaths[texture]) {
            case BUFFER -> this.executor.clearBuffer((ChaosGpuBuffer) this.resources[texture]);
            case TARGET -> clearTargets(texture, value, fog);
            case ZERO_PASS -> {
                reportNonZero(texture, value);
                for (ChaosGpuRenderPassDescriptor descriptor : this.zeroPasses[texture]) this.executor.beginRenderPass(descriptor).close();
            }
            case IMAGE -> {
                reportNonZero(texture, value);
                clearImage(texture);
            }
        }
    }

    private void clearTargets(int texture, AvelGraphClear value, float @Nullable [] fog) {
        boolean isDepth = this.formats[texture].isDepth();
        for (ChaosGpuRenderTarget target : this.clearTargets[texture]) this.clearTarget(target, isDepth, value, fog);
    }

    private void clearTarget(ChaosGpuRenderTarget target, boolean isDepth, AvelGraphClear value, float @Nullable [] fog) {
        if (isDepth) {
            this.executor.clearDepth(target, value instanceof AvelGraphClear.Depth depth ? depth.depth() : FAR_DEPTH);
        } else if (value instanceof AvelGraphClear.Color color) {
            this.executor.clearRenderTarget(target, 0, color.red(), color.green(), color.blue(), color.alpha());
        } else if (value instanceof AvelGraphClear.Fog && fog != null) {
            this.executor.clearRenderTarget(target, 0, fog[0], fog[1], fog[2], fog[3]);
        } else {
            this.executor.clearRenderTarget(target, 0, 0.0f, 0.0f, 0.0f, 0.0f);
        }
    }

    /** Integer formats keep the real texture, as their stand-in would need a zero pass for one texel. */
    private void createEmptyShadows() {
        this.hasEmptyShadows = true;
        this.executor.captureHostState(this.hostState, HOST_PARTS);
        for (int i = 0; i < this.count; i++) {
            AvelPlanTexture planTexture = this.plan.textures().get(i);
            if (!(planTexture.allocation() instanceof AvelGraphResource.Texture allocation) || !(allocation.size() instanceof AvelGraphSize.ShadowMap)) continue;
            ChaosGpuTextureFormat format = this.formats[i];
            if (allocation.shape() != AvelGraphResource.Shape.TEXTURE_2D || format.isInteger()) continue;
            String label = "avel " + label(i) + " empty";
            ChaosGpuTexture empty = this.executor.createTexture2D(label, format, 1, 1, 1);
            AvelGraphClear clear = this.plan.resources().get(this.plan.resourceIndex(label(i))).definition().clear().value();
            try (ChaosGpuRenderTarget target = format.isDepth() ? this.executor.createRenderTarget(label, NO_COLORS, empty) : this.executor.createRenderTarget(label, new ChaosGpuTexture[] {empty}, null)) {
                this.clearTarget(target, format.isDepth(), clear, null);
            }
            this.emptyShadows[i] = empty;
        }
        this.executor.restoreHostState(this.hostState);
    }

    private void reportNonZero(int texture, AvelGraphClear value) {
        if (value instanceof AvelGraphClear.Color color && (color.red() != 0.0f || color.green() != 0.0f || color.blue() != 0.0f || color.alpha() != 0.0f)) {
            this.problems.accept("Texture " + label(texture) + " has format " + this.formats[texture] + " and shape that clear only to zero");
        }
    }

    private void clearImage(int texture) {
        ChaosGpuPipeline pipeline = imageClear(this.formats[texture]);
        if (pipeline == null) return;
        ChaosGpuTexture image = (ChaosGpuTexture) this.resources[texture];
        try (ChaosGpuComputePass pass = this.executor.beginComputePass("avel clear " + label(texture))) {
            pass.setPipeline(pipeline);
            pass.bind(this.imageClearBindings.clear().image(IMAGE_CLEAR_UNIT, image, 0, true, this.formats[texture]));
            pass.dispatch(groupsCovering(image.width()), groupsCovering(image.height()), 1);
        }
    }

    /** Size of a storage buffer holding bytes, rounded up to the 32-bit words the executor clears it in. */
    public static long storageBytes(long bytes) {
        return (bytes + CLEAR_WORD_BYTES - 1) & ~(CLEAR_WORD_BYTES - 1);
    }

    private void create(int texture, AvelGraphResource allocation) {
        String label = "avel " + label(texture);
        if (allocation instanceof AvelGraphResource.Buffer buffer) {
            long bytes = storageBytes(buffer.stride() * this.widths[texture] * this.heights[texture] * this.depths[texture]);
            this.resources[texture] = this.executor.createBuffer(label, bytes, ChaosGpuBufferUsage.DYNAMIC);
            this.clearPaths[texture] = ClearPath.BUFFER;
            return;
        }
        AvelGraphResource.Texture shape = (AvelGraphResource.Texture) allocation;
        ChaosGpuTextureFormat format = this.formats[texture];
        ChaosGpuTextureDescriptor descriptor = descriptor(label, shape, format, this.widths[texture], this.heights[texture], this.depths[texture], this.levels[texture]);
        ChaosGpuTexture created = this.executor.createTexture(descriptor);
        this.resources[texture] = created;
        if (descriptor.type() == ChaosGpuTextureType.TEXTURE_3D) {
            this.clearPaths[texture] = ClearPath.IMAGE;
            startImageClear(format);
            return;
        }
        int layers = descriptor.layers();
        if (format.isInteger()) {
            ChaosGpuRenderPassDescriptor[] passes = new ChaosGpuRenderPassDescriptor[layers];
            for (int layer = 0; layer < layers; layer++) passes[layer] = ChaosGpuRenderPassDescriptor.of(label + " clear", null, ChaosGpuColorAttachment.clear(created, 0.0f, 0.0f, 0.0f, 0.0f).at(0, layer));
            this.zeroPasses[texture] = passes;
            this.clearPaths[texture] = ClearPath.ZERO_PASS;
            return;
        }
        ChaosGpuTexture[] views = layers == 1 ? new ChaosGpuTexture[] {created} : new ChaosGpuTexture[layers];
        if (layers > 1) {
            for (int layer = 0; layer < layers; layer++) views[layer] = this.executor.createTextureView(created, ChaosGpuTextureViewDescriptor.layer(layer, 0, 1));
            this.layerViews[texture] = views;
        }
        ChaosGpuRenderTarget[] targets = new ChaosGpuRenderTarget[layers];
        for (int layer = 0; layer < layers; layer++) {
            ChaosGpuTexture view = views[layer];
            targets[layer] = format.isDepth() ? this.executor.createRenderTarget(label, NO_COLORS, view) : this.executor.createRenderTarget(label, new ChaosGpuTexture[] {view}, null);
        }
        this.clearTargets[texture] = targets;
        this.clearPaths[texture] = ClearPath.TARGET;
    }

    private void release(int texture) {
        ChaosGpuRenderTarget[] targets = this.clearTargets[texture];
        if (targets != null) {
            for (ChaosGpuRenderTarget target : targets) target.close();
            this.clearTargets[texture] = null;
        }
        ChaosGpuTexture[] views = this.layerViews[texture];
        if (views != null) {
            for (ChaosGpuTexture view : views) view.close();
            this.layerViews[texture] = null;
        }
        this.zeroPasses[texture] = null;
        ChaosGpuResource resource = this.resources[texture];
        if (resource != null) {
            resource.close();
            this.resources[texture] = null;
        }
    }

    private void startImageClear(ChaosGpuTextureFormat format) {
        if (!this.imageClears.containsKey(format)) this.imageClearBuilds.computeIfAbsent(format, this::imageClearBuild);
    }

    /** The clear pipeline of format once built; null while it builds or after it failed, and the image keeps its texels. */
    private @Nullable ChaosGpuPipeline imageClear(ChaosGpuTextureFormat format) {
        AvelPipelineBuild build = this.imageClearBuilds.get(format);
        if (build != null && build.isReady()) {
            this.imageClearBuilds.remove(format);
            try {
                this.imageClears.put(format, build.finish()[0]);
            } catch (RuntimeException exception) {
                this.problems.accept("Cannot clear 3D images of format " + format.name() + ": " + exception.getMessage());
            }
        }
        return this.imageClears.get(format);
    }

    private AvelPipelineBuild imageClearBuild(ChaosGpuTextureFormat format) {
        String label = "avel clear " + format.name() + ":3d";
        String prefix = format.isInteger() ? format.name().endsWith("UI") ? "u" : "i" : "";
        String zero = format.isInteger() ? format.name().endsWith("UI") ? "uvec4(0u)" : "ivec4(0)" : "vec4(0.0)";
        Map<String, String> defines = Map.of("IMAGE_FORMAT", format.name().toLowerCase(Locale.ROOT), "IMAGE_TYPE", prefix + "image3D", "ZERO_VALUE", zero, "IMAGE_IS_3D", "1");
        String source = AvelShaderResources.withDefines(AvelShaderResources.load(IMAGE_CLEAR_SHADER), defines);
        return new AvelPipelineBuild(this.executor, ChaosGpuPipelineDescriptor.compute(label, ChaosGpuShaderSource.raw(label, source)));
    }

    private ChaosGpuTextureFormat format(AvelPlanTexture texture, AvelGraphResource.Texture allocation) {
        ChaosGpuTextureFormat format = AvelTextureFormats.parse(allocation.format(), ChaosGpuTextureFormat.RGBA8);
        if (format.isDepth() || allocation.shape() == AvelGraphResource.Shape.TEXTURE_3D) return format;
        return this.renderableFormats.resolve(texture.resources().get(0), format);
    }

    private @Nullable AvelGraphClear creationClear(AvelPlanTexture texture) {
        for (String id : texture.resources()) {
            AvelGraphResource definition = this.plan.resources().get(this.plan.resourceIndex(id)).definition();
            if (definition.isPersistent()) return definition.clear().value();
        }
        return null;
    }

    private static boolean[] mipmappedTextures(AvelFramePlan plan) {
        boolean[] isMipmapped = new boolean[plan.textures().size()];
        for (AvelPlanStep step : plan.steps()) {
            if (!(step instanceof AvelPlanStep.Run run) || !(run.node().work() instanceof AvelGraphWork.Mipmaps)) continue;
            for (AvelPlanAccess access : run.accesses()) {
                if (access.usage() != AvelGraphUsage.MIPMAP) continue;
                AvelPlanResource resource = plan.resources().get(access.resource());
                for (int texture : resource.textures()) isMipmapped[texture] = true;
            }
        }
        return isMipmapped;
    }

    private static ChaosGpuTextureDescriptor descriptor(String label, AvelGraphResource.Texture shape, ChaosGpuTextureFormat format, int width, int height, int depth, int levels) {
        return switch (shape.shape()) {
            case TEXTURE_2D -> ChaosGpuTextureDescriptor.texture2D(label, format, width, height, levelCount(levels, width, height, 1));
            case ARRAY -> ChaosGpuTextureDescriptor.array2D(label, format, width, height, shape.layers(), levelCount(levels, width, height, 1));
            case CUBE -> ChaosGpuTextureDescriptor.cube(label, format, width, levelCount(levels, width, width, 1));
            case TEXTURE_3D -> ChaosGpuTextureDescriptor.texture3D(label, format, width, height, depth, levelCount(levels, width, height, depth));
        };
    }

    /** Level count of a texture; 0 asks for the full chain. */
    private static int levelCount(int levels, int width, int height, int depth) {
        int fullChain = ChaosGpuTextureDescriptor.maxLevels(width, height, depth);
        return levels == 0 ? fullChain : Math.min(levels, fullChain);
    }

    private int width(AvelGraphSize size) {
        if (size instanceof AvelGraphSize.Render) return this.renderWidth;
        if (size instanceof AvelGraphSize.Screen) return this.screenWidth;
        if (size instanceof AvelGraphSize.Scaled scaled) return scaled.width(this.renderWidth);
        if (size instanceof AvelGraphSize.Fixed fixed) return fixed.width();
        return this.shadowResolution.applyAsInt(((AvelGraphSize.ShadowMap) size).view());
    }

    private int height(AvelGraphSize size) {
        if (size instanceof AvelGraphSize.Render) return this.renderHeight;
        if (size instanceof AvelGraphSize.Screen) return this.screenHeight;
        if (size instanceof AvelGraphSize.Scaled scaled) return scaled.height(this.renderHeight);
        if (size instanceof AvelGraphSize.Fixed fixed) return fixed.height();
        return this.shadowResolution.applyAsInt(((AvelGraphSize.ShadowMap) size).view());
    }

    private String label(int texture) {
        return this.plan.textures().get(texture).resources().get(0);
    }

    private static int groupsCovering(int texels) {
        return (texels + IMAGE_CLEAR_GROUP_SIZE - 1) / IMAGE_CLEAR_GROUP_SIZE;
    }
}
