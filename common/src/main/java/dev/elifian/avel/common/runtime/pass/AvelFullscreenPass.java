package dev.elifian.avel.common.runtime.pass;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.runtime.region.AvelRegionFrame;
import dev.elifian.avel.common.runtime.texture.target.AvelColorBuffer;
import dev.elifian.avel.common.runtime.effect.AvelFsrUpscaler;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramResources;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#if MC < 26.3
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.runtime.uniform.AvelBlendTracker;
import net.minecraft.client.Minecraft;
//#endif

public final class AvelFullscreenPass {
    private static final int SCENE_COLOR_BUFFER = 0;
    private static final int FIRST_ATTACHMENT = 0;
    private static final boolean IS_LINEAR_FILTERED = true;

    private final ChaosGpuExecutor executor;
    private final AvelTargets targets;
    private final AvelPassDirectives passDirectives;
    private final AvelPassStates passStates;
    private final AvelProgramResources resources;
    private final AvelFsrUpscaler upscaler;
    private final AvelRegionFrame regionFrame;
    private final ChaosGpuTexture[][] attachmentsByCount = AvelAttachments.reusableTextureArrays();
    private boolean isInChain;

    AvelFullscreenPass(ChaosGpuExecutor executor, AvelTargets targets, AvelPassDirectives passDirectives, AvelPassStates passStates, AvelProgramResources resources, AvelFsrUpscaler upscaler, AvelRegionFrame regionFrame) {
        this.executor = executor;
        this.targets = targets;
        this.passDirectives = passDirectives;
        this.passStates = passStates;
        this.resources = resources;
        this.upscaler = upscaler;
        this.regionFrame = regionFrame;
    }

    public void render(AvelProgram program, boolean isShadowComposite) {
        AvelProgram.Variant variant = program.drawVariant(AvelVertexLayouts.fullscreen());
        if (variant.isFailed()) return;
        if (!isShadowComposite) generateRequestedMipmaps(program);
        drawIntoTargets(program, variant, isShadowComposite);
        //#if MC < 26.3
        if (variant.hasAttachmentBlends()) AvelBlendTracker.resync();
        //#endif
        flipWrittenBuffers(program, variant, isShadowComposite);
    }

    void beginGroup(AvelStage regionStage) {
        this.resources.forgetWrittenColorBuffers();
        this.regionFrame.enterGroup(regionStage);
        beginChain();
    }

    void beginChain() {
        this.isInChain = true;
    }

    void endChain() {
        this.isInChain = false;
        this.regionFrame.enterGroup(null);
        this.executor.releaseVertexInput();
    }

    public void renderToTextures(AvelProgram program, AvelProgram.Variant variant, ChaosGpuTexture[] colors, String label) {
        int width = colors[0].width();
        int height = colors[0].height();
        renderToTarget(program, variant, this.targets.framebuffer(colors, null), this.passStates.unblendedFullscreenState(width, height), colors.length, label);
    }

    void presentFinal(AvelProgram program, AvelProgram.Variant variant, String label) {
        if (!isUpscaling()) {
            renderUnblendedToMainTarget(program, variant, label);
            return;
        }
        int width = this.targets.width();
        int height = this.targets.height();
        renderToTarget(program, variant, this.upscaler.input(width, height), this.passStates.unblendedFullscreenState(width, height), 1, label);
        upscaleToMainTarget();
    }

    void presentSceneColor() {
        if (!isUpscaling()) {
            copySceneColorToMainTarget();
            return;
        }
        ChaosGpuTexture sceneColor = this.targets.colorBuffer(SCENE_COLOR_BUFFER).readTexture();
        this.executor.blitColor(this.targets.framebuffer(sceneColor, null), FIRST_ATTACHMENT, this.upscaler.input(this.targets.width(), this.targets.height()), FIRST_ATTACHMENT, false);
        upscaleToMainTarget();
    }

    private void renderToTarget(AvelProgram program, AvelProgram.Variant variant, ChaosGpuRenderTarget target, ChaosGpuRenderState state, int attachments, String label) {
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(label);
        //#if MC < 26.3
        pass.retainRenderTarget();
        //#endif
        try {
            pass.setPipeline(variant.pipeline());
            pass.setRenderTarget(target);
            pass.setDrawBuffers(AvelAttachments.sequential(attachments));
            pass.setRenderState(state);
            this.resources.bind(pass, program, variant);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    void copySceneColorToMainTarget() {
        ChaosGpuTexture sceneColor = this.targets.colorBuffer(SCENE_COLOR_BUFFER).readTexture();
        this.executor.blitColor(this.targets.framebuffer(sceneColor, null), FIRST_ATTACHMENT, this.executor.mainRenderTarget(), FIRST_ATTACHMENT, IS_LINEAR_FILTERED);
    }

    private void generateRequestedMipmaps(AvelProgram program) {
        int[] mipmappedBuffers = program.source().directives().mipmappedBuffers();
        if (mipmappedBuffers == null) return;
        for (int buffer : mipmappedBuffers) this.targets.generateColorMipmaps(buffer);
    }

    private void retainTargetAndInputUntilChainEnd(ChaosGpuRenderPass pass) {
        pass.retainRenderTarget();
        pass.retainVertexInput();
    }

    private void drawIntoTargets(AvelProgram program, AvelProgram.Variant variant, boolean isShadowComposite) {
        int[] drawBuffers = variant.drawBuffers();
        ChaosGpuTexture[] colors = writeTextures(drawBuffers, isShadowComposite);
        if (isShadowComposite || !this.regionFrame.isInRegionGroup()) {
            drawRect(program, variant, colors, null, null);
            return;
        }
        for (int[] rect : this.regionFrame.outside(this.targets.width(), this.targets.height())) drawRect(program, variant, colors, rect, null);
        for (AvelRegionFrame.Window window : this.regionFrame.windows()) drawWindow(program, variant, colors, window);
    }

    private void drawWindow(AvelProgram program, AvelProgram.Variant variant, ChaosGpuTexture[] colors, AvelRegionFrame.Window window) {
        int[] rect = {window.x(), window.y(), window.width(), window.height()};
        boolean isMasked = window.isShaped() && isMaskable(program, colors);
        if (this.regionFrame.skips(window, program.stem())) {
            carryOverWindow(program, variant, window);
            if (isMasked) drawRect(program, variant, colors, rect, ChaosGpuCompare.GREATER);
            return;
        }
        this.regionFrame.swapIn(window);
        try {
            drawRect(program, variant, colors, rect, isMasked ? ChaosGpuCompare.LESS : null);
        } finally {
            this.regionFrame.swapOut(window);
        }
        if (isMasked) drawRect(program, variant, colors, rect, ChaosGpuCompare.GREATER);
    }

    private boolean isMaskable(AvelProgram program, ChaosGpuTexture[] colors) {
        return program.viewportScale() == null && colors[0].width() == this.targets.width() && colors[0].height() == this.targets.height();
    }

    private void carryOverWindow(AvelProgram program, AvelProgram.Variant variant, AvelRegionFrame.Window window) {
        for (int buffer : flippedBuffers(program, variant)) {
            AvelColorBuffer colorBuffer = this.targets.colorBuffer(buffer);
            this.executor.copyTexture(colorBuffer.readTexture(), colorBuffer.writeTexture(), window.x(), window.y(), window.width(), window.height());
        }
    }

    private void drawRect(AvelProgram program, AvelProgram.Variant variant, ChaosGpuTexture[] colors, int[] rect, ChaosGpuCompare maskCompare) {
        int[] drawBuffers = variant.drawBuffers();
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(program.stem());
        if (this.isInChain) {
            retainTargetAndInputUntilChainEnd(pass);
        } else {
            //#if MC < 26.3
            pass.retainRenderTarget();
            //#endif
        }
        ChaosGpuRenderState state = this.passStates.fullscreenState(program, variant, colors[0].width(), colors[0].height());
        if (rect != null) scissorTo(state, program, rect);
        if (maskCompare != null) state.depthTest(maskCompare);
        try {
            pass.setPipeline(variant.pipeline());
            pass.setRenderTarget(this.targets.framebuffer(colors, maskCompare == null ? null : this.regionFrame.maskDepth()));
            pass.setDrawBuffers(AvelAttachments.sequential(drawBuffers.length));
            pass.setRenderState(state);
            this.resources.bind(pass, program, variant);
            pass.drawFullscreen();
        } finally {
            pass.close();
            state.noScissor();
            if (maskCompare != null) state.depthTest(ChaosGpuCompare.ALWAYS);
        }
    }

    private void scissorTo(ChaosGpuRenderState state, AvelProgram program, int[] rect) {
        AvelPassDirectives.Scale scale = program.viewportScale();
        if (scale == null) {
            state.scissor(rect[0], rect[1], rect[2], rect[3]);
            return;
        }
        int width = this.targets.width();
        int height = this.targets.height();
        state.scissor((int) (width * scale.x()) + (int) (rect[0] * scale.scale()), (int) (height * scale.y()) + (int) (rect[1] * scale.scale()), (int) Math.ceil(rect[2] * scale.scale()), (int) Math.ceil(rect[3] * scale.scale()));
    }

    private ChaosGpuTexture[] writeTextures(int[] drawBuffers, boolean isShadowComposite) {
        ChaosGpuTexture[] colors = AvelAttachments.reusableTextures(this.attachmentsByCount, drawBuffers.length);
        for (int i = 0; i < drawBuffers.length; i++) {
            colors[i] = isShadowComposite ? this.targets.shadowColorCompositeWriteTexture(drawBuffers[i]) : this.targets.colorBuffer(drawBuffers[i]).writeTexture();
        }
        return colors;
    }

    private int[] flippedBuffers(AvelProgram program, AvelProgram.Variant variant) {
        int[] flippedBuffers = variant.buffersFlippedAfterPass();
        if (flippedBuffers == null) {
            flippedBuffers = this.passDirectives.passFlips(program.stem(), variant.drawBuffers());
            variant.cacheBuffersFlippedAfterPass(flippedBuffers);
        }
        return flippedBuffers;
    }

    private void flipWrittenBuffers(AvelProgram program, AvelProgram.Variant variant, boolean isShadowComposite) {
        for (int buffer : flippedBuffers(program, variant)) {
            if (isShadowComposite) {
                this.targets.flipShadowColorBuffer(buffer);
            } else {
                this.targets.flipColorBuffer(buffer);
                this.resources.markColorBufferWritten(buffer);
            }
        }
    }

//#if MC >= 26.3
    //$$ public void renderToMainTarget(AvelProgram program, AvelProgram.Variant variant, ChaosGpuRenderState state, String label) {
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ renderToTarget(program, variant, main, state.viewport(0, 0, main.width(), main.height()), 1, label);
    //$$ }
//$$
    //$$ private boolean isUpscaling() {
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ boolean isScaled = this.targets.width() < main.width() || this.targets.height() < main.height();
        //$$ return isScaled ? this.upscaler.isAvailable() : this.upscaler.activeTemporal() != null;
    //$$ }
//$$
    //$$ private void upscaleToMainTarget() {
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ this.upscaler.upscaleToMainTarget(this.targets, main.width(), main.height());
    //$$ }
//$$
    //$$ public void renderUnblendedToMainTarget(AvelProgram program, AvelProgram.Variant variant, String label) {
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ renderToMainTarget(program, variant, this.passStates.unblendedFullscreenState(main.width(), main.height()), label);
    //$$ }
//#else
    public void renderToMainTarget(AvelProgram program, AvelProgram.Variant variant, ChaosGpuRenderState state, String label) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        renderToTarget(program, variant, this.executor.mainRenderTarget(), state.viewport(0, 0, main.width, main.height), 1, label);
    }

    private boolean isUpscaling() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        boolean isScaled = this.targets.width() < main.width || this.targets.height() < main.height;
        return isScaled ? this.upscaler.isAvailable() : this.upscaler.activeTemporal() != null;
    }

    private void upscaleToMainTarget() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        this.upscaler.upscaleToMainTarget(this.targets, main.width, main.height);
    }

    public void renderUnblendedToMainTarget(AvelProgram program, AvelProgram.Variant variant, String label) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        renderToMainTarget(program, variant, this.passStates.unblendedFullscreenState(main.width, main.height), label);
    }
//#endif
}
