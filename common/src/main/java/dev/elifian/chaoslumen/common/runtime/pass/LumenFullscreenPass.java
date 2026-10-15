package dev.elifian.chaoslumen.common.runtime.pass;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.runtime.effect.LumenFsrUpscaler;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramResources;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenBlendTracker;
import net.minecraft.client.Minecraft;

public final class LumenFullscreenPass {
    private static final int SCENE_COLOR_BUFFER = 0;
    private static final int FIRST_ATTACHMENT = 0;
    private static final boolean IS_LINEAR_FILTERED = true;

    private final ChaosGpuExecutor executor;
    private final LumenTargets targets;
    private final LumenPassDirectives passDirectives;
    private final LumenPassStates passStates;
    private final LumenProgramResources resources;
    private final LumenFsrUpscaler upscaler;
    private final ChaosGpuTexture[][] attachmentsByCount = LumenAttachments.reusableTextureArrays();
    private final ChaosGpuHostState framebufferBeforeChain = new ChaosGpuHostState();
    private boolean isInChain;
    private boolean hasCapturedFramebuffer;

    LumenFullscreenPass(ChaosGpuExecutor executor, LumenTargets targets, LumenPassDirectives passDirectives,
            LumenPassStates passStates, LumenProgramResources resources, LumenFsrUpscaler upscaler) {
        this.executor = executor;
        this.targets = targets;
        this.passDirectives = passDirectives;
        this.passStates = passStates;
        this.resources = resources;
        this.upscaler = upscaler;
    }

    public void render(LumenProgram program, boolean isShadowComposite) {
        LumenProgram.Variant variant = program.drawVariant(LumenVertexLayouts.fullscreen());
        if (variant.isFailed()) {
            return;
        }
        if (!isShadowComposite) {
            generateRequestedMipmaps(program);
        }
        drawIntoTargets(program, variant, isShadowComposite);
        if (variant.hasAttachmentBlends()) {
            LumenBlendTracker.resync();
        }
        flipWrittenBuffers(program, variant, isShadowComposite);
    }

    void beginGroup() {
        this.resources.forgetWrittenColorBuffers();
        beginChain();
    }

    void beginChain() {
        this.isInChain = true;
        this.hasCapturedFramebuffer = false;
    }

    void endChain() {
        this.isInChain = false;
        this.executor.releaseVertexInput();
        if (this.hasCapturedFramebuffer) {
            this.hasCapturedFramebuffer = false;
            this.executor.restoreHostState(this.framebufferBeforeChain);
        }
    }

    public void renderToMainTarget(LumenProgram program, LumenProgram.Variant variant, ChaosGpuRenderState state,
            String label) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        renderToTarget(program, variant, this.executor.mainRenderTarget(), state.viewport(0, 0, main.width,
                main.height), 1, label);
    }

    public void renderToTextures(LumenProgram program, LumenProgram.Variant variant, ChaosGpuTexture[] colors,
            String label) {
        int width = colors[0].width();
        int height = colors[0].height();
        renderToTarget(program, variant, this.targets.framebuffer(colors, null),
                this.passStates.unblendedFullscreenState(width, height), colors.length, label);
    }

    void presentFinal(LumenProgram program, LumenProgram.Variant variant, String label) {
        if (!isUpscaling()) {
            renderUnblendedToMainTarget(program, variant, label);
            return;
        }
        int width = this.targets.width();
        int height = this.targets.height();
        renderToTarget(program, variant, this.upscaler.input(width, height),
                this.passStates.unblendedFullscreenState(width, height), 1, label);
        upscaleToMainTarget();
    }

    void presentSceneColor() {
        if (!isUpscaling()) {
            copySceneColorToMainTarget();
            return;
        }
        ChaosGpuTexture sceneColor = this.targets.colorBuffer(SCENE_COLOR_BUFFER).readTexture();
        this.executor.blitColor(this.targets.framebuffer(sceneColor, null), FIRST_ATTACHMENT,
                this.upscaler.input(this.targets.width(), this.targets.height()), FIRST_ATTACHMENT, false);
        upscaleToMainTarget();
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

    private void renderToTarget(LumenProgram program, LumenProgram.Variant variant, ChaosGpuRenderTarget target,
            ChaosGpuRenderState state, int attachments, String label) {
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(label);
        try {
            pass.setPipeline(variant.pipeline());
            pass.setRenderTarget(target);
            pass.setDrawBuffers(LumenAttachments.sequential(attachments));
            pass.setRenderState(state);
            this.resources.bind(pass, program, variant);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    public void renderUnblendedToMainTarget(LumenProgram program, LumenProgram.Variant variant, String label) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        renderToMainTarget(program, variant, this.passStates.unblendedFullscreenState(main.width, main.height), label);
    }

    void copySceneColorToMainTarget() {
        ChaosGpuTexture sceneColor = this.targets.colorBuffer(SCENE_COLOR_BUFFER).readTexture();
        this.executor.blitColor(this.targets.framebuffer(sceneColor, null), FIRST_ATTACHMENT,
                this.executor.mainRenderTarget(), FIRST_ATTACHMENT, IS_LINEAR_FILTERED);
    }

    private void generateRequestedMipmaps(LumenProgram program) {
        int[] mipmappedBuffers = program.source().directives().mipmappedBuffers();
        if (mipmappedBuffers == null) {
            return;
        }
        for (int buffer : mipmappedBuffers) {
            this.targets.generateColorMipmaps(buffer);
        }
    }

    private void retainTargetAndInputUntilChainEnd(ChaosGpuRenderPass pass) {
        if (!this.hasCapturedFramebuffer) {
            this.executor.captureHostState(this.framebufferBeforeChain, ChaosGpuHostState.FRAMEBUFFER);
            this.hasCapturedFramebuffer = true;
        }
        pass.retainRenderTarget();
        pass.retainVertexInput();
    }

    private void drawIntoTargets(LumenProgram program, LumenProgram.Variant variant, boolean isShadowComposite) {
        int[] drawBuffers = variant.drawBuffers();
        ChaosGpuTexture[] colors = writeTextures(drawBuffers, isShadowComposite);
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(program.stem());
        if (this.isInChain) {
            retainTargetAndInputUntilChainEnd(pass);
        }
        try {
            pass.setPipeline(variant.pipeline());
            pass.setRenderTarget(this.targets.framebuffer(colors, null));
            pass.setDrawBuffers(LumenAttachments.sequential(drawBuffers.length));
            pass.setRenderState(this.passStates.fullscreenState(program, variant, colors[0].width(),
                    colors[0].height()));
            this.resources.bind(pass, program, variant);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private ChaosGpuTexture[] writeTextures(int[] drawBuffers, boolean isShadowComposite) {
        ChaosGpuTexture[] colors = LumenAttachments.reusableTextures(this.attachmentsByCount, drawBuffers.length);
        for (int i = 0; i < drawBuffers.length; i++) {
            colors[i] = isShadowComposite ? this.targets.shadowColorCompositeWriteTexture(drawBuffers[i])
                    : this.targets.colorBuffer(drawBuffers[i]).writeTexture();
        }
        return colors;
    }

    private void flipWrittenBuffers(LumenProgram program, LumenProgram.Variant variant, boolean isShadowComposite) {
        int[] flippedBuffers = variant.buffersFlippedAfterPass();
        if (flippedBuffers == null) {
            flippedBuffers = this.passDirectives.passFlips(program.stem(), variant.drawBuffers());
            variant.cacheBuffersFlippedAfterPass(flippedBuffers);
        }
        for (int buffer : flippedBuffers) {
            if (isShadowComposite) {
                this.targets.flipShadowColorBuffer(buffer);
            } else {
                this.targets.flipColorBuffer(buffer);
                this.resources.markColorBufferWritten(buffer);
            }
        }
    }
}
