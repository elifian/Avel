package dev.elifian.chaoslumen.common.world.hook;

import dev.elifian.chaoslumen.common.world.LumenRuntime.Overlay;
import dev.elifian.chaoslumen.common.world.LumenWorld;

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
