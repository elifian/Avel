package dev.elifian.avel.common.world.hook;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.avel.common.world.render.AvelHandRenderer;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//#endif

public final class AvelHandHooks {
    private static boolean wereHandsDrawnByPack;
//#if MC < 26.3
    private static float handPartialTick;
//#endif

    private AvelHandHooks() {
    }

    public static boolean shouldVanillaDrawHands() {
        return !wereHandsDrawnByPack && !isRenderingExtraView();
    }

    private static boolean takeOverHands(AvelWorldPhase handPhase) {
        if (!AvelWorldFrame.isInFrame() || AvelWorldFrame.isRenderingRegion()) return false;
        AvelWorldFrame.enterPhase(handPhase);
        if (!AvelWorld.runtime().isActive()) return false;
        wereHandsDrawnByPack = true;
        return true;
    }

    private static boolean isRenderingExtraView() {
        return AvelRuntimeManager.get().views().isRenderingView() || AvelWorldFrame.isRenderingRegion();
    }

//#if MC >= 26.3
    //$$ private static void drawHands(AvelWorldPhase handPhase, boolean translucent, RenderPass renderPass) {
        //$$ if (takeOverHands(handPhase)) AvelHandRenderer.draw(translucent, renderPass);
    //$$ }
//$$
    //$$ static void beginFrame() {
        //$$ wereHandsDrawnByPack = false;
        //$$ if (!isRenderingExtraView()) AvelHandRenderer.beginFrame();
    //$$ }
//$$
    //$$ public static void prepareHands() {
        //$$ if (AvelWorldFrame.isInFrame() && AvelWorld.runtime().isActive() && AvelHandRenderer.isVisible() && !isRenderingExtraView()) {
            //$$ AvelHandRenderer.prepare();
        //$$ }
    //$$ }
//$$
    //$$ static void finishHands() {
        //$$ AvelHandRenderer.finish();
    //$$ }
//$$
    //$$ static void drawSolidHands(RenderPass renderPass) {
        //$$ drawHands(AvelWorldPhase.HAND, false, renderPass);
    //$$ }
//$$
    //$$ static void drawTranslucentHands(RenderPass renderPass) {
        //$$ drawHands(AvelWorldPhase.HAND_TRANSLUCENT, true, renderPass);
    //$$ }
//#else
    private static void drawHands(AvelWorldPhase handPhase, boolean translucent) {
        if (takeOverHands(handPhase) && AvelHandRenderer.isVisible() && !isRenderingExtraView()) {
            AvelHandRenderer.render(translucent, AvelWorldFrame.frameInput().camera, handPartialTick);
        }
    }

    static void beginFrame(float partialTick) {
        wereHandsDrawnByPack = false;
        handPartialTick = partialTick;
        if (!isRenderingExtraView()) AvelHandRenderer.beginFrame();
    }

    static void drawSolidHands() {
        drawHands(AvelWorldPhase.HAND, false);
    }

    static void drawTranslucentHands() {
        drawHands(AvelWorldPhase.HAND_TRANSLUCENT, true);
    }
//#endif
}
