//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.region;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.api.region.AvelRegionView;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.world.AvelFrameInput;
import dev.elifian.avel.common.world.hook.AvelFrameHooks;
import dev.elifian.avel.common.world.hook.AvelSkyHooks;
import dev.elifian.avel.common.world.render.AvelParticles;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public final class AvelRegionPipeline implements AvelRegionHost {
    private static final int HOST_STATE_AROUND_CLEAR = ChaosGpuHostState.TEXTURE_UNIT | ChaosGpuHostState.RESET_BINDINGS;
    private static final float OPAQUE_ALPHA = 1.0f;

    private final ChaosGpuExecutor executor;
    private final AvelFrameState frameState;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelFrameWriter frame;
    private final AvelDrawUniforms drawUniforms;
    private final AvelStandardUniforms standardUniforms;
    private final AvelTargets targets;
    private final AvelMainTargetRedirect mainTarget;
    private final AvelRegionFrame regionFrame;
    private final AvelRegionMask mask;
    private final AvelFrameInput drawInput = new AvelFrameInput();
    private final AvelFrameInput uniformInput = new AvelFrameInput();
    private final Matrix4f uniformProjection = new Matrix4f();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final float[] clearColor = new float[4];
    private int[] shapedRect;
    private boolean hasRendered;
    private int frameCounter;

    public AvelRegionPipeline(ChaosGpuExecutor executor, AvelFrameState frameState, AvelUniformBlocks uniformBlocks, AvelDrawUniforms drawUniforms, AvelStandardUniforms standardUniforms, AvelTargets targets, AvelMainTargetRedirect mainTarget, AvelRegionFrame regionFrame) {
        this.executor = executor;
        this.frameState = frameState;
        this.uniformBlocks = uniformBlocks;
        this.frame = uniformBlocks.frame();
        this.drawUniforms = drawUniforms;
        this.standardUniforms = standardUniforms;
        this.targets = targets;
        this.mainTarget = mainTarget;
        this.regionFrame = regionFrame;
        this.mask = new AvelRegionMask(executor, targets);
    }

    public void beginFrame() {
        this.hasRendered = false;
        this.regionFrame.reset();
    }

    public void renderOncePerFrame(int frameCounter) {
        if (this.hasRendered) return;
        this.hasRendered = true;
        this.frameCounter = frameCounter;
        AvelRuntimeManager.get().regions().render(AvelFrameHooks.mainFrameInput().partialTick);
    }

    @Override
    public boolean isOpen() {
        return this.regionFrame.isOpen();
    }

    @Override
    public boolean begin(String owner, AvelRegionView view) {
        if (!this.frameState.isFrameActive() || this.frameState.isShadowPass()) return false;
        AvelFrameInput main = AvelFrameHooks.mainFrameInput();
        int targetWidth = this.targets.width();
        int targetHeight = this.targets.height();
        double scaleX = targetWidth / (double) main.width;
        double scaleY = targetHeight / (double) main.height;
        int left = Mth.clamp((int) Math.floor(view.x() * scaleX), 0, targetWidth);
        int bottom = Mth.clamp((int) Math.floor(view.y() * scaleY), 0, targetHeight);
        int right = Mth.clamp((int) Math.ceil((view.x() + view.width()) * scaleX), 0, targetWidth);
        int top = Mth.clamp((int) Math.ceil((view.y() + view.height()) * scaleY), 0, targetHeight);
        if (right <= left || top <= bottom) return false;
        int width = right - left;
        int height = top - bottom;
        float fractionX = width / (float) targetWidth;
        float fractionY = height / (float) targetHeight;
        float offsetX = (2.0f * left + width) / targetWidth - 1.0f;
        float offsetY = (2.0f * bottom + height) / targetHeight - 1.0f;
        this.uniformProjection.translation(offsetX, offsetY, 0.0f).scale(fractionX, fractionY, 1.0f).mul(view.projection());
        this.drawInput.set(view.modelView(), view.projection(), view.camera(), view.level(), main.levelRenderer, view.partialTick(), main.frameNanos, main.width, main.height);
        this.uniformInput.set(view.modelView(), this.uniformProjection, view.camera(), view.level(), main.levelRenderer, view.partialTick(), main.frameNanos, main.width, main.height);
        int[] rect = {left, bottom, width, height};
        this.regionFrame.open(owner, rect);
        this.standardUniforms.writeRegionUniforms(this.frame, this.uniformInput, this.regionFrame.windowCount(), this.frameCounter);
        this.regionFrame.markUniformsWritten();
        this.drawUniforms.beginRegion(view.modelView(), view.camera().getPosition(), fractionX, fractionY);
        this.uniformBlocks.uploadFrameChanges();
        if (view.shape() != null) {
            this.mask.capture(rect, view.shape());
            this.regionFrame.markShaped(this.mask.depth());
            this.shapedRect = rect;
        }
        clearWindow(rect);
        this.frameState.setRegionRect(rect);
        AvelFrameHooks.enterRegion(this.drawInput);
        AvelSkyHooks.enterRegion();
        AvelParticles.enterRegion();
        this.frameState.setGbuffersPhase(false);
        this.mainTarget.restoreMainTarget();
        return true;
    }

    @Override
    public void end() {
        AvelFrameHooks.exitRegion();
        AvelSkyHooks.exitRegion();
        AvelParticles.exitRegion();
        this.frameState.setRegionRect(null);
        if (this.shapedRect != null) {
            this.mask.restoreOutside(this.shapedRect);
            this.shapedRect = null;
        }
        this.regionFrame.close();
        this.drawUniforms.endRegion();
        this.standardUniforms.restoreMainCelestial(this.frame, AvelFrameHooks.mainFrameInput().partialTick);
        this.uniformBlocks.uploadFrameChanges();
        this.frameState.setGbuffersPhase(false);
        this.mainTarget.restoreMainTarget();
    }

    public void close() {
        this.mask.close();
    }

    private void clearWindow(int[] rect) {
        float[] sky = this.frame.read("skyColor");
        this.clearColor[0] = sky == null ? 0.0f : sky[0];
        this.clearColor[1] = sky == null ? 0.0f : sky[1];
        this.clearColor[2] = sky == null ? 0.0f : sky[2];
        this.clearColor[3] = OPAQUE_ALPHA;
        this.executor.captureHostState(this.hostState, HOST_STATE_AROUND_CLEAR);
        RenderSystem.enableScissor(rect[0], rect[1], rect[2], rect[3]);
        try {
            this.targets.clearRegion(this.clearColor);
        } finally {
            RenderSystem.disableScissor();
            this.executor.restoreHostState(this.hostState);
        }
    }
}
