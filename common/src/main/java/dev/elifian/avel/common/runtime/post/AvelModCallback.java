package dev.elifian.avel.common.runtime.post;

import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;
import java.util.function.Consumer;
//#if MC < 26.3
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelPassContext;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.runtime.effect.AvelBuiltinGraph;
import dev.elifian.avel.common.runtime.texture.target.AvelTextureFormats;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntSupplier;
//#endif

/**
 * A callback mod pass as the effect of its {@code mod:<passId>} node. The pass gets the GL ids of the color buffers and
 * scene depths the node declares; one that throws is disabled for the rest of the session and reported once.
 */
public final class AvelModCallback implements AvelGraphEffect {
    private final AvelModPassEdits.Callback callback;
    private final Consumer<String> problemReporter;
    private boolean isDisabled;

    private void disable(String reason) {
        if (this.isDisabled) return;
        this.isDisabled = true;
        this.problemReporter.accept("Mod pass " + this.callback.active().pass().id() + " disabled: " + reason);
    }

    //#if MC >= 26.3
    //$$ public AvelModCallback(AvelModPassEdits.Callback callback, Consumer<String> problemReporter) {
        //$$ this.callback = callback;
        //$$ this.problemReporter = problemReporter;
    //$$ }
//$$
    //$$ @Override
    //$$ public void run(AvelEffectContext context) {
        //$$ disable("callback passes receive OpenGL object ids, which this renderer does not have");
    //$$ }
//$$
    //$$ @Override
    //$$ public void close() {
    //$$ }
    //#else
    private static final String[] COLOR_TARGETS = new String[AvelModPass.COLOR_TARGET_COUNT];
    private static final String[] DEPTHS = {AvelHostGraphIds.MAIN_DEPTH, AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS, AvelHostGraphIds.DEPTH_WITHOUT_HAND};
    private static final int NO_TEXTURE = 0;

    static {
        for (int index = 0; index < COLOR_TARGETS.length; index++) COLOR_TARGETS[index] = AvelIrisGraphImporter.colorTarget(index);
    }

    private final Context context;
    private final ChaosGpuHostState hostStateBeforeCallback = new ChaosGpuHostState();

    /** @param skyOverrideTexture OpenGL id of the sky override texture, 0 while none exists */
    public AvelModCallback(AvelModPassEdits.Callback callback, IntSupplier skyOverrideTexture, Consumer<String> problemReporter) {
        this.callback = callback;
        this.problemReporter = problemReporter;
        this.context = new Context(skyOverrideTexture);
    }

    @Override
    public void run(AvelEffectContext step) {
        if (this.isDisabled) return;
        AvelModPass pass = this.callback.active().pass();
        ChaosGpuExecutor executor = step.executor();
        this.context.step = step;
        executor.captureHostState(this.hostStateBeforeCallback, ChaosGpuHostState.WITHOUT_FRAMEBUFFER);
        try {
            RenderSystem.viewport(0, 0, step.renderWidth(), step.renderHeight());
            pass.callback().run(this.context);
        } catch (RuntimeException exception) {
            disable(exception.toString());
            Avel.LOGGER.error("Mod pass {} of {} failed", pass.id(), this.callback.active().owner(), exception);
        } finally {
            executor.restoreHostState(this.hostStateBeforeCallback);
            this.context.step = null;
        }
    }

    @Override
    public void close() {
        this.context.close();
    }

    /**
     * Context of one run. The node writes each color buffer in place, so the write texture of a buffer is a scratch
     * texture of the effect that {@code flip} copies back.
     */
    private final class Context implements AvelPassContext {
        private final IntSupplier skyOverrideTexture;
        private final ChaosGpuTexture[] writeTextures = new ChaosGpuTexture[AvelModPass.COLOR_TARGET_COUNT];
        private final List<ChaosGpuTexture[]> framebufferAttachments = new ArrayList<>();
        private final List<ChaosGpuRenderTarget> framebuffers = new ArrayList<>();
        private AvelEffectContext step;

        Context(IntSupplier skyOverrideTexture) {
            this.skyOverrideTexture = skyOverrideTexture;
        }

        @Override
        public String pass() {
            return AvelModCallback.this.callback.active().pass().id();
        }

        @Override
        public AvelStage stage() {
            return AvelModCallback.this.callback.stage();
        }

        @Override
        public float weight() {
            return AvelModCallback.this.callback.active().weight();
        }

        @Override
        public int width() {
            return this.step.renderWidth();
        }

        @Override
        public int height() {
            return this.step.renderHeight();
        }

        @Override
        public int colorTexture(int index) {
            ChaosGpuTexture color = color(index);
            return color == null ? NO_TEXTURE : ChaosGlInterop.id(color);
        }

        @Override
        public int colorWriteTexture(int index) {
            int access = colorAccess(index);
            if (access < 0) return NO_TEXTURE;
            ChaosGpuTexture color = this.step.texture(access);
            ChaosGpuTexture write = this.writeTextures[index];
            if (write == null || write.width() != color.width() || write.height() != color.height()) {
                if (write != null) write.close();
                AvelGraphResource.Texture resource = (AvelGraphResource.Texture) this.step.resource(access);
                write = this.step.executor().createTexture2D("avel callback " + COLOR_TARGETS[index], AvelTextureFormats.parse(resource.format(), ChaosGpuTextureFormat.RGBA8), color.width(), color.height(), 1);
                this.writeTextures[index] = write;
            }
            return ChaosGlInterop.id(write);
        }

        @Override
        public void flip(int index) {
            ChaosGpuTexture color = color(index);
            if (color != null && this.writeTextures[index] != null) this.step.executor().copyTexture(this.writeTextures[index], color);
        }

        @Override
        public int depthTexture(int index) {
            if (index < 0 || index >= DEPTHS.length) throw new IllegalArgumentException("depthtex index out of range: " + index);
            int access = AvelBuiltinGraph.access(this.step, DEPTHS[index]);
            return access < 0 ? NO_TEXTURE : ChaosGlInterop.id(this.step.texture(access));
        }

        @Override
        public int skyOverrideTexture() {
            return this.skyOverrideTexture.getAsInt();
        }

        @Override
        public int framebuffer(boolean depth, int... indices) {
            ChaosGpuTexture[] colors = new ChaosGpuTexture[indices.length];
            for (int i = 0; i < indices.length; i++) colors[i] = color(indices[i]);
            ChaosGpuTexture depthAttachment = null;
            if (depth) {
                int access = AvelBuiltinGraph.access(this.step, AvelHostGraphIds.MAIN_DEPTH);
                depthAttachment = access < 0 ? null : this.step.texture(access);
            }
            ChaosGpuTexture[] attachments = Arrays.copyOf(colors, colors.length + 1);
            attachments[colors.length] = depthAttachment;
            for (int i = 0; i < this.framebuffers.size(); i++) {
                if (Arrays.equals(this.framebufferAttachments.get(i), attachments)) return ChaosGlInterop.id(this.framebuffers.get(i));
            }
            ChaosGpuRenderTarget framebuffer = this.step.executor().createRenderTarget("avel callback " + pass(), colors, depthAttachment);
            this.framebufferAttachments.add(attachments);
            this.framebuffers.add(framebuffer);
            return ChaosGlInterop.id(framebuffer);
        }

        void close() {
            for (ChaosGpuTexture write : this.writeTextures) {
                if (write != null) write.close();
            }
            Arrays.fill(this.writeTextures, null);
            for (ChaosGpuRenderTarget framebuffer : this.framebuffers) framebuffer.close();
            this.framebuffers.clear();
            this.framebufferAttachments.clear();
        }

        private ChaosGpuTexture color(int index) {
            int access = colorAccess(index);
            return access < 0 ? null : this.step.texture(access);
        }

        private int colorAccess(int index) {
            if (index < 0 || index >= COLOR_TARGETS.length) throw new IllegalArgumentException("colortex index out of range: " + index);
            return AvelBuiltinGraph.access(this.step, COLOR_TARGETS[index]);
        }
    }
    //#endif
}
