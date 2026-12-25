//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.region;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.region.AvelRegionView;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.draw.AvelParticles;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.frame.AvelGraphFrame;
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
import dev.elifian.avel.common.runtime.frame.AvelSceneDepth;
import dev.elifian.avel.common.runtime.graph.AvelPlanInstance;
import dev.elifian.avel.common.runtime.host.AvelFrameInput;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Region scenes of the graph frame on 1.x: maps a mod's view into a window of the render targets, points the frame
 * uniforms at it, clears the window and holds the plan walk while the scene renders; a shaped view is cut out of its
 * rectangle by the region mask. The windowed fullscreen steps of the plan later replay over the windows this records.
 */
public final class AvelGraphRegionHost implements AvelRegionHost, AvelRegionWindows.Host, AvelRegionMask.Targets {
    private static final int HOST_STATE_AROUND_CLEAR = ChaosGpuHostState.TEXTURE_UNIT | ChaosGpuHostState.RESET_BINDINGS;
    private static final float OPAQUE_ALPHA = 1.0f;

    private final ChaosGpuExecutor executor;
    private final AvelFrameState frameState;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelFrameWriter frame;
    private final AvelDrawUniforms drawUniforms;
    private final AvelStandardUniforms standardUniforms;
    private final AvelSceneDepth sceneDepth;
    private final AvelMainTargetRedirect mainTarget;
    private final AvelRegionWindows windows;
    private final AvelRegionMask mask;
    private final AvelFrameInput drawInput = new AvelFrameInput();
    private final AvelFrameInput uniformInput = new AvelFrameInput();
    private final Matrix4f uniformProjection = new Matrix4f();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final float[] skyColor = new float[4];
    /** The open window as x, y, width and height; frame state holds it until the window closes. */
    private final int[] regionRect = new int[4];
    private @Nullable AvelPlanInstance instance;
    private boolean isShaped;
    private boolean hasRendered;
    private int frameCounter;

    /** @param gbuffers the target vanilla draws are redirected into while gbuffers draw, or null when the plan has none */
    public AvelGraphRegionHost(ChaosGpuExecutor executor, AvelFrameState frameState, AvelUniformBlocks uniformBlocks, AvelDrawUniforms drawUniforms, AvelStandardUniforms standardUniforms, AvelSceneDepth sceneDepth, Supplier<@Nullable ChaosGpuRenderTarget> gbuffers) {
        this.executor = executor;
        this.frameState = frameState;
        this.uniformBlocks = uniformBlocks;
        this.frame = uniformBlocks.frame();
        this.drawUniforms = drawUniforms;
        this.standardUniforms = standardUniforms;
        this.sceneDepth = sceneDepth;
        this.mainTarget = new AvelMainTargetRedirect(frameState, gbuffers);
        this.windows = new AvelRegionWindows(this.frame, this);
        this.mask = new AvelRegionMask(executor);
    }

    /** Redirect of vanilla draws into the gbuffers target, which this host restores around region draws. */
    public AvelMainTargetRedirect mainTarget() {
        return this.mainTarget;
    }

    public AvelRegionWindows windows() {
        return this.windows;
    }

    /** Starts a frame of instance, whose textures the windows are cleared in; forgets the last frame's windows. */
    public void beginFrame(AvelPlanInstance instance, int frameCounter) {
        this.instance = instance;
        this.frameCounter = frameCounter;
        this.hasRendered = false;
        this.windows.reset();
    }

    /** Renders the mods' region scenes at the first host point of the frame that reaches here. */
    public void renderOncePerFrame() {
        if (this.hasRendered) return;
        this.hasRendered = true;
        AvelRuntimeManager.get().regions().render(AvelWorldFrame.mainFrameInput().partialTick);
    }

    /** Windowed steps of native packs carry no stage prefix and are post passes as composite ones are. */
    @Override
    public boolean skips(String owner, String pass) {
        AvelStage stage = AvelGraphFrame.stageOf(pass);
        return AvelRuntimeManager.get().regions().skipsInRegion(owner, pass, stage == null ? AvelStage.COMPOSITE : stage);
    }

    @Override
    public void enterWindow() {
        this.uniformBlocks.uploadFrameChanges();
        this.instance.textures().setEmptyShadows(true);
    }

    @Override
    public void exitWindow() {
        this.uniformBlocks.uploadFrameChanges();
        this.instance.textures().setEmptyShadows(false);
    }

    @Override
    public void forEachRegionColor(BiConsumer<ChaosGpuTexture, ChaosGpuTextureFormat> collector) {
        this.instance.textures().forEachRegionColor(this.instance.state(), collector);
    }

    @Override
    public ChaosGpuTexture sceneDepth() {
        return this.sceneDepth.texture();
    }

    @Override
    public boolean isOpen() {
        return this.windows.isOpen();
    }

    @Override
    public boolean begin(String owner, AvelRegionView view) {
        if (this.instance == null || !this.frameState.isFrameActive() || this.frameState.isShadowPass()) return false;
        if (view.shape() != null && !this.mask.isReady()) return false;
        AvelFrameInput main = AvelWorldFrame.mainFrameInput();
        int targetWidth = this.instance.textures().renderWidth();
        int targetHeight = this.instance.textures().renderHeight();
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
        this.windows.open(owner, left, bottom, width, height);
        this.instance.textures().setEmptyShadows(true);
        this.standardUniforms.writeRegionUniforms(this.frame, this.uniformInput, this.windows.count(), this.frameCounter);
        this.windows.markUniformsWritten();
        this.drawUniforms.beginRegion(view.modelView(), view.camera().getPosition(), fractionX, fractionY);
        this.uniformBlocks.uploadFrameChanges();
        this.regionRect[0] = left;
        this.regionRect[1] = bottom;
        this.regionRect[2] = width;
        this.regionRect[3] = height;
        this.isShaped = view.shape() != null;
        if (this.isShaped) {
            this.mask.capture(this.regionRect, view.shape(), this);
            this.windows.markShaped(this.mask.depth());
        }
        this.clearWindow(left, bottom, width, height);
        this.frameState.setRegionRect(this.regionRect);
        this.instance.walk().beginRegion();
        AvelWorldFrame.enterRegion(this.drawInput);
        AvelParticles.enterRegion();
        this.frameState.setGbuffersPhase(false);
        this.mainTarget.restoreMainTarget();
        return true;
    }

    @Override
    public void end() {
        AvelWorldFrame.exitRegion();
        AvelParticles.exitRegion();
        this.instance.walk().endRegion();
        this.frameState.setRegionRect(null);
        if (this.isShaped) this.mask.restoreOutside(this.regionRect);
        this.windows.close();
        this.drawUniforms.endRegion();
        this.standardUniforms.restoreMainCelestial(this.frame, AvelWorldFrame.mainFrameInput().partialTick);
        this.uniformBlocks.uploadFrameChanges();
        this.frameState.setGbuffersPhase(false);
        this.mainTarget.restoreMainTarget();
    }

    public void close() {
        this.mask.close();
    }

    /** Clears the window of the frame-cleared targets and the scene depth to the sky, as a new scene starts there. */
    private void clearWindow(int x, int y, int width, int height) {
        float[] sky = this.frame.read("skyColor");
        this.skyColor[0] = sky == null ? 0.0f : sky[0];
        this.skyColor[1] = sky == null ? 0.0f : sky[1];
        this.skyColor[2] = sky == null ? 0.0f : sky[2];
        this.skyColor[3] = OPAQUE_ALPHA;
        this.executor.captureHostState(this.hostState, HOST_STATE_AROUND_CLEAR);
        RenderSystem.enableScissor(x, y, width, height);
        try {
            this.instance.textures().clearRegion(this.skyColor, this.instance.state());
            this.sceneDepth.clear();
        } finally {
            RenderSystem.disableScissor();
            this.executor.restoreHostState(this.hostState);
        }
    }
}
