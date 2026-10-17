package dev.elifian.avel.common.world.hook;

import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.render.AvelHandRenderer;

public final class AvelHandHooks {
    private static boolean wereHandsDrawnByPack;
    private static float handPartialTick;

    private AvelHandHooks() {
    }

    static void beginFrame(float partialTick) {
        wereHandsDrawnByPack = false;
        handPartialTick = partialTick;
    }

    static void drawSolidHands() {
        drawHands(AvelWorldPhase.HAND, false);
    }

    static void drawTranslucentHands() {
        drawHands(AvelWorldPhase.HAND_TRANSLUCENT, true);
    }

    public static boolean shouldVanillaDrawHands() {
        return !wereHandsDrawnByPack && !isRenderingExtraView();
    }

    private static void drawHands(AvelWorldPhase handPhase, boolean translucent) {
        if (!AvelFrameHooks.isInFrame()) {
            return;
        }
        AvelPhaseHooks.enterPhase(handPhase);
        if (!AvelWorld.runtime().isActive()) {
            return;
        }
        wereHandsDrawnByPack = true;
        if (AvelHandRenderer.isVisible() && !isRenderingExtraView()) {
            AvelHandRenderer.render(translucent, AvelFrameHooks.frameInput().camera, handPartialTick);
        }
    }

    private static boolean isRenderingExtraView() {
        return AvelRuntimeManager.get().views().isRenderingView();
    }
}
