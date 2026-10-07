package dev.elifian.chaoslumen.common.world;

import dev.elifian.chaoslumen.common.world.LumenRuntime.Overlay;

public final class LumenOverlayHooks {
    private LumenOverlayHooks() {
    }

    public static boolean shouldDrawVignette() {
        return LumenWorld.runtime().shouldDrawOverlay(Overlay.VIGNETTE);
    }

    public static boolean shouldDrawPortalOverlay() {
        return LumenWorld.runtime().shouldDrawOverlay(Overlay.PORTAL);
    }

    public static boolean shouldDrawUnderwaterOverlay() {
        return LumenWorld.runtime().shouldDrawOverlay(Overlay.UNDERWATER);
    }
}
