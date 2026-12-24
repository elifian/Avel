package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.runtime.texture.AvelGpuResources;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.function.Consumer;

/**
 * Static shadow casters (terrain) drawn once into cache textures of the shadow map's size and copied back on later
 * shadow frames, so only dynamic casters redraw. Colors are kept per slot, a slot being one shadow color target.
 * Owned by the shadow scene; textures are created on first use and live until {@link #release}.
 */
public final class AvelShadowCache {
    private static final String VERTEX_SHADER = "runtime/fsr/fullscreen.vsh";
    private static final String MERGE_SHADER = "runtime/shadow_cache_merge.fsh";
    private static final String MERGE_LABEL = "avel shadow cache merge";
    private static final String COLOR_DECLARATIONS = "AVEL_CACHED_COLORS";
    private static final String COLOR_WRITES = "AVEL_CACHED_COLOR_WRITES";
    private static final String COLOR_SAMPLER = "avel_cachedColor";
    private static final String COLOR_OUTPUT = "avel_color";
    private static final int DEPTH_UNIT = 0;
    private static final int OPAQUE_DEPTH_UNIT = 1;
    private static final int FIRST_COLOR_UNIT = 2;
    private static final int SINGLE_LEVEL = 1;

    private final ChaosGpuExecutor executor;
    private final AvelFramebuffers framebuffers;
    private final int resolution;
    private final ChaosGpuTextureFormat[] colorFormats;
    private final float[][] clearColors;
    private final Consumer<String> problemReporter;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuRenderState mergeState;
    private ChaosGpuTexture[] mergeTargets;
    private int[] mergeDrawBuffers;
    private Layers front;
    private Layers back;
    private Layers drawn;
    private ChaosGpuTexture heldCasterDepth;
    private boolean drawsTranslucent;
    private ChaosGpuPipeline mergePipeline;
    private int mergePipelineColors;
    private int mergeDepthUniform;
    private int mergeOpaqueDepthUniform;
    private int[] mergeColorUniforms;
    private boolean hasFailed;

    /**
     * @param colorFormats format of each color slot
     * @param clearColors RGBA each color slot clears to
     */
    public AvelShadowCache(ChaosGpuExecutor executor, int resolution, ChaosGpuTextureFormat[] colorFormats, float[][] clearColors, Consumer<String> problemReporter) {
        this.executor = executor;
        this.framebuffers = new AvelFramebuffers(executor);
        this.resolution = resolution;
        this.colorFormats = colorFormats;
        this.clearColors = clearColors;
        this.problemReporter = problemReporter;
        this.front = new Layers(colorFormats.length);
        this.back = new Layers(colorFormats.length);
        this.mergeState = ChaosGpuRenderState.create()
                .depthWrite(true)
                .colorWrite(true)
                .depthTestLessEqual()
                .cullMode(ChaosGpuRenderState.CullMode.NONE)
                .noScissor()
                .polygonOffset(0.0f, 0.0f)
                .blend(ChaosGpuBlend.OFF)
                .viewport(0, 0, resolution, resolution);
    }

    /** Side in texels of the shadow map the cache was made for. */
    public int resolution() {
        return this.resolution;
    }

    /** False once the merge failed to build; the caller then redraws every shadow frame. */
    public boolean isAvailable() {
        return !this.hasFailed;
    }

    boolean isDrawing() {
        return this.drawn != null;
    }

    /**
     * Starts drawing static casters into the back layers when drawsBack (the second half of a split update lands on top
     * of the first), else into the front; clears clears them first. Layers drawn for the first time always clear.
     */
    public void beginStaticCasters(boolean drawsBack, boolean clears) {
        Layers layers = drawsBack ? this.back : this.front;
        boolean isNew = layers.opaqueDepth == null;
        if (isNew) layers.opaqueDepth = createTexture("avel shadow cache opaque depth", ChaosGpuTextureFormat.DEPTH32F);
        if (clears || isNew) {
            this.framebuffers.clearDepthToFar(layers.opaqueDepth);
            for (int index = 0; index < layers.colors.length; index++) {
                if (layers.colors[index] != null) {
                    this.framebuffers.clearColor(layers.colors[index], this.clearColors[index]);
                }
            }
            layers.hasTranslucent = false;
            layers.translucentColors = 0;
        }
        this.drawn = layers;
    }

    /** Continues with translucent static casters on a copy of the opaque cache depth. */
    public void beginStaticTranslucentCasters() {
        Layers layers = this.drawn;
        if (layers.depth == null) {
            layers.depth = createTexture("avel shadow cache depth", ChaosGpuTextureFormat.DEPTH32F);
        }
        this.executor.copyTexture(layers.opaqueDepth, layers.depth);
        layers.hasTranslucent = true;
        this.drawsTranslucent = true;
    }

    public void endStaticCasters() {
        this.drawn = null;
        this.drawsTranslucent = false;
    }

    public void promoteBack() {
        Layers promoted = this.back;
        this.back = this.front;
        this.front = promoted;
    }

    /** Depth static casters draw into, or liveDepth outside a static draw. */
    public ChaosGpuTexture depthAttachment(ChaosGpuTexture liveDepth) {
        Layers layers = this.drawn;
        if (layers == null) return liveDepth;
        return this.drawsTranslucent ? layers.depth : layers.opaqueDepth;
    }

    /** Cache color of a slot static casters draw into; a translucent static draw marks the slot for the merge. */
    public ChaosGpuTexture colorAttachment(int index) {
        Layers layers = this.drawn;
        ChaosGpuTexture texture = layers.colors[index];
        if (texture == null) {
            texture = createTexture("avel shadow cache color" + index, this.colorFormats[index]);
            this.framebuffers.clearColor(texture, this.clearColors[index]);
            layers.colors[index] = texture;
        }
        if (this.drawsTranslucent) layers.translucentColors |= 1 << index;
        return texture;
    }

    boolean hasTranslucent() {
        return this.front.hasTranslucent;
    }

    /** Puts the cached color of a slot into the live target, or the slot's clear color when static casters left none. */
    public void restoreColor(int index, ChaosGpuTexture liveColor) {
        ChaosGpuTexture cached = this.front.colors[index];
        if (cached != null) this.executor.copyTexture(cached, liveColor);
        else this.framebuffers.clearColor(liveColor, this.clearColors[index]);
    }

    public void restoreOpaqueDepth(ChaosGpuTexture liveDepth, AvelShadowDirtyRegion dirtyRegion, boolean mayRestoreRegion) {
        dirtyRegion.restore(this.executor, this.front.opaqueDepth, liveDepth, mayRestoreRegion);
    }

    /** Keeps the live depth with the casters drawn so far, so frames between entity updates restore it instead. */
    public void holdCasters(ChaosGpuTexture liveDepth, AvelShadowDirtyRegion dirtyRegion) {
        if (this.heldCasterDepth == null) {
            this.heldCasterDepth = createTexture("avel shadow cache held casters", ChaosGpuTextureFormat.DEPTH32F);
        }
        this.executor.copyTexture(liveDepth, this.heldCasterDepth);
        dirtyRegion.hold();
    }

    public boolean holdsCasters() {
        return this.heldCasterDepth != null;
    }

    public void restoreHeldCasters(ChaosGpuTexture liveDepth, AvelShadowDirtyRegion dirtyRegion) {
        dirtyRegion.restore(this.executor, this.heldCasterDepth, liveDepth, true);
        dirtyRegion.addHeld();
    }

    /**
     * Draws cached translucent casters over the live targets where they lie in front of cached opaque ones and pass the
     * live depth test; liveColors is indexed by slot.
     */
    public void mergeTranslucent(ChaosGpuTexture liveDepth, ChaosGpuTexture[] liveColors, AvelShadowDirtyRegion dirtyRegion) {
        Layers layers = this.front;
        if (!layers.hasTranslucent) return;
        dirtyRegion.markUnbounded();
        ChaosGpuPipeline pipeline = mergePipeline(layers.translucentColors);
        if (pipeline == null) return;
        int colorCount = Integer.bitCount(layers.translucentColors);
        this.bindings.clear().texture2D(DEPTH_UNIT, layers.depth).texture2D(OPAQUE_DEPTH_UNIT, layers.opaqueDepth);
        int attachment = 0;
        for (int index = 0; index < liveColors.length; index++) {
            if ((layers.translucentColors & 1 << index) != 0) {
                this.mergeTargets[attachment] = liveColors[index];
                this.bindings.texture2D(FIRST_COLOR_UNIT + attachment, layers.colors[index]);
                attachment++;
            }
        }
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(MERGE_LABEL);
        try {
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.framebuffers.framebuffer(this.mergeTargets, liveDepth));
            pass.setDrawBuffers(this.mergeDrawBuffers);
            pass.setRenderState(this.mergeState);
            pass.bind(this.bindings);
            pass.uniformInt(this.mergeDepthUniform, DEPTH_UNIT);
            pass.uniformInt(this.mergeOpaqueDepthUniform, OPAQUE_DEPTH_UNIT);
            for (attachment = 0; attachment < colorCount; attachment++) {
                pass.uniformInt(this.mergeColorUniforms[attachment], FIRST_COLOR_UNIT + attachment);
            }
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    /** Drops the cached casters; the next cached frame draws them again. */
    public void release() {
        if (this.front.opaqueDepth == null && this.back.opaqueDepth == null) return;
        this.front.close();
        this.back.close();
        releaseHeldCasters();
        this.framebuffers.closeAll();
    }

    public void close() {
        this.front.close();
        this.back.close();
        releaseHeldCasters();
        this.framebuffers.closeAll();
        AvelGpuResources.closeIfOpen(this.mergePipeline);
        this.mergePipeline = null;
    }

    private void releaseHeldCasters() {
        AvelGpuResources.closeIfOpen(this.heldCasterDepth);
        this.heldCasterDepth = null;
    }

    private ChaosGpuTexture createTexture(String label, ChaosGpuTextureFormat format) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, format, this.resolution, this.resolution, SINGLE_LEVEL);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_CLAMP);
        return texture;
    }

    private ChaosGpuPipeline mergePipeline(int colors) {
        if (this.mergePipeline != null && this.mergePipelineColors == colors) return this.mergePipeline;
        AvelGpuResources.closeIfOpen(this.mergePipeline);
        this.mergePipeline = null;
        int colorCount = Integer.bitCount(colors);
        try {
            ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw(MERGE_LABEL, ChaosGpuShaderSource.raw(MERGE_LABEL + " vertex", AvelShaderResources.load(VERTEX_SHADER)), ChaosGpuShaderSource.raw(MERGE_LABEL + " fragment", mergeFragmentSource(colors)));
            for (int attachment = 0; attachment < colorCount; attachment++) {
                descriptor.fragmentOutput(COLOR_OUTPUT + attachment, attachment);
            }
            this.mergePipeline = this.executor.createPipeline(descriptor);
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Cannot build the shadow cache merge", exception);
            this.problemReporter.accept("Shadow caching is off, terrain shadows are redrawn every shadow frame: " + exception.getMessage());
            this.hasFailed = true;
            return null;
        }
        this.mergePipelineColors = colors;
        this.mergeTargets = new ChaosGpuTexture[colorCount];
        this.mergeDrawBuffers = new int[colorCount];
        for (int attachment = 0; attachment < colorCount; attachment++) this.mergeDrawBuffers[attachment] = attachment;
        this.mergeDepthUniform = this.mergePipeline.uniform("avel_cachedDepth");
        this.mergeOpaqueDepthUniform = this.mergePipeline.uniform("avel_cachedOpaqueDepth");
        this.mergeColorUniforms = new int[colorCount];
        for (int attachment = 0; attachment < colorCount; attachment++) {
            this.mergeColorUniforms[attachment] = this.mergePipeline.uniform(COLOR_SAMPLER + attachment);
        }
        return this.mergePipeline;
    }

    private String mergeFragmentSource(int colors) {
        StringBuilder declarations = new StringBuilder();
        StringBuilder writes = new StringBuilder();
        int attachment = 0;
        for (int index = 0; index < this.colorFormats.length; index++) {
            if ((colors & 1 << index) == 0) continue;
            String type = AvelTextureFormats.glslTypePrefix(this.colorFormats[index]);
            declarations.append("uniform ")
                    .append(type)
                    .append("sampler2D ")
                    .append(COLOR_SAMPLER)
                    .append(attachment)
                    .append(";\nout ")
                    .append(type)
                    .append("vec4 ")
                    .append(COLOR_OUTPUT)
                    .append(attachment)
                    .append(";\n");
            writes.append("    ")
                    .append(COLOR_OUTPUT)
                    .append(attachment)
                    .append(" = texelFetch(")
                    .append(COLOR_SAMPLER)
                    .append(attachment)
                    .append(", texel, 0);\n");
            attachment++;
        }
        return AvelShaderResources.load(MERGE_SHADER).replace(COLOR_DECLARATIONS, declarations).replace(COLOR_WRITES, writes);
    }

    private static final class Layers {
        private final ChaosGpuTexture[] colors;
        private ChaosGpuTexture opaqueDepth;
        private ChaosGpuTexture depth;
        private int translucentColors;
        private boolean hasTranslucent;

        Layers(int colorCount) {
            this.colors = new ChaosGpuTexture[colorCount];
        }

        void close() {
            AvelGpuResources.closeIfOpen(this.opaqueDepth);
            AvelGpuResources.closeIfOpen(this.depth);
            for (int index = 0; index < this.colors.length; index++) {
                AvelGpuResources.closeIfOpen(this.colors[index]);
                this.colors[index] = null;
            }
            this.opaqueDepth = null;
            this.depth = null;
            this.translucentColors = 0;
            this.hasTranslucent = false;
        }
    }
}
