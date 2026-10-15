package dev.elifian.chaoslumen.common.world.hook;

import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.render.LumenHandRenderer;

public final class LumenHandHooks {
    private static boolean wereHandsDrawnByPack;
    private static float handPartialTick;

    private LumenHandHooks() {
    }

    static void beginFrame(float partialTick) {
        wereHandsDrawnByPack = false;
        handPartialTick = partialTick;
    }

    static void drawSolidHands() {
        drawHands(LumenWorldPhase.HAND, false);
    }

    static void drawTranslucentHands() {
        drawHands(LumenWorldPhase.HAND_TRANSLUCENT, true);
    }

    public static boolean shouldVanillaDrawHands() {
        return !wereHandsDrawnByPack && !isRenderingExtraView();
    }

    private static void drawHands(LumenWorldPhase handPhase, boolean translucent) {
        if (!LumenFrameHooks.isInFrame()) {
            return;
        }
        LumenPhaseHooks.enterPhase(handPhase);
        if (!LumenWorld.runtime().isActive()) {
            return;
        }
        wereHandsDrawnByPack = true;
        if (LumenHandRenderer.isVisible() && !isRenderingExtraView()) {
            LumenHandRenderer.render(translucent, LumenFrameHooks.frameInput().camera, handPartialTick);
        }
    }

    private static boolean isRenderingExtraView() {
        return LumenRuntimeManager.get().views().isRenderingView();
    }
}
