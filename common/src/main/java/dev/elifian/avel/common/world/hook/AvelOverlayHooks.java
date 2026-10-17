package dev.elifian.avel.common.world.hook;

import dev.elifian.avel.common.world.AvelRuntime.Overlay;
import dev.elifian.avel.common.world.AvelWorld;

public final class AvelOverlayHooks {
    private AvelOverlayHooks() {
    }

    public static boolean shouldDrawVignette() {
        return AvelWorld.runtime().shouldDrawOverlay(Overlay.VIGNETTE);
    }

    public static boolean shouldDrawPortalOverlay() {
        return AvelWorld.runtime().shouldDrawOverlay(Overlay.PORTAL);
    }

    public static boolean shouldDrawUnderwaterOverlay() {
        return AvelWorld.runtime().shouldDrawOverlay(Overlay.UNDERWATER);
    }
}
