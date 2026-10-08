package dev.elifian.chaoslumen.common.api.view;

/** Supplies the camera of an extra view each time the view is due to render. */
@FunctionalInterface
public interface LumenViewCameraSource {
    /** Camera for this frame, or {@code null} to keep the previous image. Render thread. */
    LumenViewCamera camera(float partialTick);
}
