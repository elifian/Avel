package dev.elifian.avel.common.runtime.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.vertex.PoseStack;
//#if MC < 26.3
import com.mojang.math.Axis;
//#endif
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.GpuFormat;
//#endif
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.view.AvelView;
import dev.elifian.avel.common.api.view.AvelViewCamera;
import dev.elifian.avel.common.api.view.AvelViewCameraSource;
import dev.elifian.avel.common.api.view.AvelViews;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.mixin.render.client.vk.GameRendererTargetAccessor;
//#else
import dev.elifian.avel.common.mixin.render.client.gl.MinecraftMainTargetAccessor;
//#endif
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

public final class AvelViewsImpl implements AvelViews {
    private static final Comparator<AvelViewImpl> LONGEST_WAITING_FIRST = Comparator.comparingInt(AvelViewImpl::framesWaiting).reversed();

    private final List<AvelViewImpl> views = new ArrayList<>();
    private RenderTarget scratchTarget;
    private AvelViewImpl renderingView;
    private AvelViewCamera renderingCamera;
    private int createdViewCount;

    @Override
    public AvelView create(String owner, int width, int height, AvelViewCameraSource camera) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(camera, "camera");
        requirePositiveSize(width, height);
        this.createdViewCount++;
        AvelViewImpl view = new AvelViewImpl(owner, Avel.id("view/" + this.createdViewCount), width, height, camera);
        this.views.add(view);
        return view;
    }

    @Override
    public void clear(String owner) {
        for (AvelViewImpl view : List.copyOf(this.views)) {
            if (view.owner().equals(owner)) {
                view.close();
            }
        }
    }

    @Override
    public boolean isRenderingView() {
        return this.renderingView != null;
    }

    public AvelViewCamera renderingCamera() {
        return this.renderingCamera;
    }

    public Object renderingViewKey() {
        return this.renderingView;
    }

    public void adjustProjectionAspect(Matrix4f projection) {
        if (this.renderingView == null) {
            return;
        }
        RenderTarget scratch = this.scratchTarget;
        float renderedAspect = (float) scratch.width / scratch.height;
        projection.scaleLocal(renderedAspect / this.renderingView.aspectRatio(), 1.0f, 1.0f);
    }

    public void renderDueViews(float partialTick, Runnable renderLevel) {
        this.views.removeIf(AvelViewImpl::isClosed);
        Minecraft minecraft = Minecraft.getInstance();
        if (this.views.isEmpty() || this.renderingView != null || minecraft.player == null) {
            return;
        }
        this.views.forEach(AvelViewImpl::waitOneFrame);
        List<AvelViewImpl> dueViews = new ArrayList<>();
        for (AvelViewImpl view : this.views) {
            if (view.isDue()) {
                dueViews.add(view);
            }
        }
        dueViews.sort(LONGEST_WAITING_FIRST);
        int renderedViews = 0;
        for (AvelViewImpl view : dueViews) {
            if (renderedViews >= MAX_VIEWS_PER_FRAME) {
                return;
            }
            view.markVisited();
            AvelViewCamera camera = cameraOf(view, partialTick);
            if (camera != null) {
                render(minecraft, view, camera, renderLevel);
                renderedViews++;
            }
        }
    }

    static void requirePositiveSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("View size must be positive: " + width + "x" + height);
        }
    }

    //#if MC >= 26.3
    //$$ private void render(Minecraft minecraft, AvelViewImpl view, AvelViewCamera camera, Runnable renderLevel) {
        //$$ GameRendererTargetAccessor access = (GameRendererTargetAccessor) minecraft.gameRenderer;
        //$$ RenderTarget mainTarget = access.avel$getMainRenderTarget();
        //$$ RenderTarget scratch = scratchTargetSized(mainTarget.width, mainTarget.height);
        //$$ this.renderingView = view;
        //$$ this.renderingCamera = camera;
        //$$ access.avel$setMainRenderTarget(scratch);
        //$$ try {
            //$$ renderLevel.run();
            //$$ view.copyImageFrom(scratch);
        //$$ } catch (RuntimeException failure) {
            //$$ Avel.LOGGER.error("Extra view of {} failed to render; pausing it", view.owner(), failure);
            //$$ view.setActive(false);
        //$$ } finally {
            //$$ access.avel$setMainRenderTarget(mainTarget);
            //$$ this.renderingView = null;
            //$$ this.renderingCamera = null;
        //$$ }
    //$$ }
//$$
    //$$ private RenderTarget scratchTargetSized(int width, int height) {
        //$$ if (this.scratchTarget == null) {
            //$$ this.scratchTarget = new TextureTarget("avel_view_scratch", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        //$$ } else if (this.scratchTarget.width != width || this.scratchTarget.height != height) {
            //$$ this.scratchTarget.resize(width, height);
        //$$ }
        //$$ return this.scratchTarget;
    //$$ }
    //#else
    private void render(Minecraft minecraft, AvelViewImpl view, AvelViewCamera camera, Runnable renderLevel) {
        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        RenderTarget scratch = scratchTargetSized(mainTarget.width, mainTarget.height);
        MinecraftMainTargetAccessor mainTargetAccess = (MinecraftMainTargetAccessor) minecraft;
        this.renderingView = view;
        this.renderingCamera = camera;
        mainTargetAccess.avel$setMainRenderTarget(scratch);
        try {
            scratch.clear(Minecraft.ON_OSX);
            scratch.bindWrite(true);
            renderLevel.run();
            view.copyImageFrom(scratch);
        } catch (RuntimeException failure) {
            Avel.LOGGER.error("Extra view of {} failed to render; pausing it", view.owner(), failure);
            view.setActive(false);
        } finally {
            mainTargetAccess.avel$setMainRenderTarget(mainTarget);
            this.renderingView = null;
            this.renderingCamera = null;
            mainTarget.bindWrite(true);
        }
    }

    private RenderTarget scratchTargetSized(int width, int height) {
        if (this.scratchTarget == null) {
            this.scratchTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            this.scratchTarget.setClearColor(0.0f, 0.0f, 0.0f, 0.0f);
        } else if (this.scratchTarget.width != width || this.scratchTarget.height != height) {
            this.scratchTarget.resize(width, height, Minecraft.ON_OSX);
        }
        return this.scratchTarget;
    }
    //#endif

    private static AvelViewCamera cameraOf(AvelViewImpl view, float partialTick) {
        try {
            return view.cameraSource().camera(partialTick);
        } catch (RuntimeException failure) {
            Avel.LOGGER.error("Camera of the extra view of {} failed; pausing it", view.owner(), failure);
            view.setActive(false);
            return null;
        }
    }

    public boolean applyViewRoll(PoseStack poseStack) {
        AvelViewCamera camera = renderingCamera();
        if (camera == null) return false;
        //#if MC >= 26.3
        //$$ poseStack.mulPose(new Matrix4f().rotationZ((float) Math.toRadians(camera.roll())));
        //#else
        poseStack.mulPose(Axis.ZP.rotationDegrees(camera.roll()));
        //#endif
        return true;
    }

    public Double viewFov() {
        AvelViewCamera camera = renderingCamera();
        return camera == null ? null : (double) camera.fov();
    }
}
