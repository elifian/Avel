package dev.elifian.avel.common.runtime.pass;

//#if MC < 26.3
import com.mojang.blaze3d.pipeline.RenderTarget;
//#endif
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.runtime.effect.AvelFsrUpscaler;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramResources;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.uniform.AvelBlendTracker;
//#endif
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#if MC < 26.3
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
    private final ChaosGpuTexture[][] attachmentsByCount = AvelAttachments.reusableTextureArrays();
    private final ChaosGpuHostState framebufferBeforeChain = new ChaosGpuHostState();
    private boolean isInChain;
    private boolean hasCapturedFramebuffer;

    AvelFullscreenPass(ChaosGpuExecutor executor, AvelTargets targets, AvelPassDirectives passDirectives, AvelPassStates passStates, AvelProgramResources resources, AvelFsrUpscaler upscaler) {
        this.executor = executor;
        this.targets = targets;
        this.passDirectives = passDirectives;
        this.passStates = passStates;
        this.resources = resources;
        this.upscaler = upscaler;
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

    public void renderToMainTarget(AvelProgram program, AvelProgram.Variant variant, ChaosGpuRenderState state, String label) {
        //#if MC >= 26.3
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ renderToTarget(program, variant, main, state.viewport(0, 0, main.width(), main.height()), 1, label);
        //#else
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        renderToTarget(program, variant, this.executor.mainRenderTarget(), state.viewport(0, 0, main.width, main.height), 1, label);
        //#endif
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

    private boolean isUpscaling() {
        //#if MC >= 26.3
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ boolean isScaled = this.targets.width() < main.width() || this.targets.height() < main.height();
        //#else
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        boolean isScaled = this.targets.width() < main.width || this.targets.height() < main.height;
        //#endif
        return isScaled ? this.upscaler.isAvailable() : this.upscaler.activeTemporal() != null;
    }

    private void upscaleToMainTarget() {
        //#if MC >= 26.3
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ this.upscaler.upscaleToMainTarget(this.targets, main.width(), main.height());
        //#else
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        this.upscaler.upscaleToMainTarget(this.targets, main.width, main.height);
        //#endif
    }

    private void renderToTarget(AvelProgram program, AvelProgram.Variant variant, ChaosGpuRenderTarget target, ChaosGpuRenderState state, int attachments, String label) {
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(label);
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

    public void renderUnblendedToMainTarget(AvelProgram program, AvelProgram.Variant variant, String label) {
        //#if MC >= 26.3
        //$$ ChaosGpuRenderTarget main = this.executor.mainRenderTarget();
        //$$ renderToMainTarget(program, variant, this.passStates.unblendedFullscreenState(main.width(), main.height()), label);
        //#else
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        renderToMainTarget(program, variant, this.passStates.unblendedFullscreenState(main.width, main.height), label);
        //#endif
    }

    void copySceneColorToMainTarget() {
        ChaosGpuTexture sceneColor = this.targets.colorBuffer(SCENE_COLOR_BUFFER).readTexture();
        this.executor.blitColor(this.targets.framebuffer(sceneColor, null), FIRST_ATTACHMENT, this.executor.mainRenderTarget(), FIRST_ATTACHMENT, IS_LINEAR_FILTERED);
    }

    private void generateRequestedMipmaps(AvelProgram program) {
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

    private void drawIntoTargets(AvelProgram program, AvelProgram.Variant variant, boolean isShadowComposite) {
        int[] drawBuffers = variant.drawBuffers();
        ChaosGpuTexture[] colors = writeTextures(drawBuffers, isShadowComposite);
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(program.stem());
        if (this.isInChain) {
            retainTargetAndInputUntilChainEnd(pass);
        }
        try {
            pass.setPipeline(variant.pipeline());
            pass.setRenderTarget(this.targets.framebuffer(colors, null));
            pass.setDrawBuffers(AvelAttachments.sequential(drawBuffers.length));
            pass.setRenderState(this.passStates.fullscreenState(program, variant, colors[0].width(), colors[0].height()));
            this.resources.bind(pass, program, variant);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private ChaosGpuTexture[] writeTextures(int[] drawBuffers, boolean isShadowComposite) {
        ChaosGpuTexture[] colors = AvelAttachments.reusableTextures(this.attachmentsByCount, drawBuffers.length);
        for (int i = 0; i < drawBuffers.length; i++) {
            colors[i] = isShadowComposite ? this.targets.shadowColorCompositeWriteTexture(drawBuffers[i]) : this.targets.colorBuffer(drawBuffers[i]).writeTexture();
        }
        return colors;
    }

    private void flipWrittenBuffers(AvelProgram program, AvelProgram.Variant variant, boolean isShadowComposite) {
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
