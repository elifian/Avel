package dev.elifian.chaoslumen.common.api.view;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Supplies the camera of an extra view each time the view is due to render. */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface LumenViewCameraSource {
    /** Camera for this frame, or null to keep the previous image. Render thread. */
    LumenViewCamera camera(float partialTick);
}
