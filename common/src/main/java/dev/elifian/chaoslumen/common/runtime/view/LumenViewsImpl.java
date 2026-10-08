package dev.elifian.chaoslumen.common.runtime.view;

import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.view.LumenView;
import dev.elifian.chaoslumen.common.api.view.LumenViewCamera;
import dev.elifian.chaoslumen.common.api.view.LumenViewCameraSource;
import dev.elifian.chaoslumen.common.api.view.LumenViews;
import dev.elifian.chaoslumen.common.mixin.render.client.MinecraftMainTargetAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

public final class LumenViewsImpl implements LumenViews {
    private static final Comparator<LumenViewImpl> LONGEST_WAITING_FIRST =
            Comparator.comparingInt(LumenViewImpl::framesWaiting).reversed();

    private final List<LumenViewImpl> views = new ArrayList<>();
    private RenderTarget scratchTarget;
    private LumenViewImpl renderingView;
    private LumenViewCamera renderingCamera;
    private int createdViewCount;

    @Override
    public LumenView create(String owner, int width, int height, LumenViewCameraSource camera) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(camera, "camera");
        requirePositiveSize(width, height);
        this.createdViewCount++;
        LumenViewImpl view = new LumenViewImpl(owner, ChaosLumen.id("view/" + this.createdViewCount), width, height,
                camera);
        this.views.add(view);
        return view;
    }

    @Override
    public void clear(String owner) {
        for (LumenViewImpl view : List.copyOf(this.views)) {
            if (view.owner().equals(owner)) {
                view.close();
            }
        }
    }

    @Override
    public boolean isRenderingView() {
        return this.renderingView != null;
    }

    public LumenViewCamera renderingCamera() {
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
        this.views.removeIf(LumenViewImpl::isClosed);
        Minecraft minecraft = Minecraft.getInstance();
        if (this.views.isEmpty() || this.renderingView != null || minecraft.player == null) {
            return;
        }
        this.views.forEach(LumenViewImpl::waitOneFrame);
        List<LumenViewImpl> dueViews = new ArrayList<>();
        for (LumenViewImpl view : this.views) {
            if (view.isDue()) {
                dueViews.add(view);
            }
        }
        dueViews.sort(LONGEST_WAITING_FIRST);
        int renderedViews = 0;
        for (LumenViewImpl view : dueViews) {
            if (renderedViews >= MAX_VIEWS_PER_FRAME) {
                return;
            }
            view.markVisited();
            LumenViewCamera camera = cameraOf(view, partialTick);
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

    private void render(Minecraft minecraft, LumenViewImpl view, LumenViewCamera camera, Runnable renderLevel) {
        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        RenderTarget scratch = scratchTargetSized(mainTarget.width, mainTarget.height);
        MinecraftMainTargetAccessor mainTargetAccess = (MinecraftMainTargetAccessor) minecraft;
        this.renderingView = view;
        this.renderingCamera = camera;
        mainTargetAccess.chaoslumen$setMainRenderTarget(scratch);
        try {
            scratch.clear(Minecraft.ON_OSX);
            scratch.bindWrite(true);
            renderLevel.run();
            view.copyImageFrom(scratch);
        } catch (RuntimeException failure) {
            ChaosLumen.LOGGER.error("Extra view of {} failed to render; pausing it", view.owner(), failure);
            view.setActive(false);
        } finally {
            mainTargetAccess.chaoslumen$setMainRenderTarget(mainTarget);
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

    private static LumenViewCamera cameraOf(LumenViewImpl view, float partialTick) {
        try {
            return view.cameraSource().camera(partialTick);
        } catch (RuntimeException failure) {
            ChaosLumen.LOGGER.error("Camera of the extra view of {} failed; pausing it", view.owner(), failure);
            view.setActive(false);
            return null;
        }
    }

    /** Rolls {@code poseStack} for the view being rendered; false on the main view. */
    public boolean applyViewRoll(PoseStack poseStack) {
        LumenViewCamera camera = renderingCamera();
        if (camera == null) {
            return false;
        }
        poseStack.mulPose(Axis.ZP.rotationDegrees(camera.roll()));
        return true;
    }

    /** FOV of the view being rendered, or null on the main view. */
    public Double viewFov() {
        LumenViewCamera camera = renderingCamera();
        return camera == null ? null : (double) camera.fov();
    }
}
