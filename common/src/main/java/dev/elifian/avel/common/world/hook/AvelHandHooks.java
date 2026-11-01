package dev.elifian.avel.common.world.hook;


import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldPhase;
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
        if (!AvelFrameHooks.isInFrame() || AvelFrameHooks.isRenderingRegion()) return false;
        AvelPhaseHooks.enterPhase(handPhase);
        if (!AvelWorld.runtime().isActive()) return false;
        wereHandsDrawnByPack = true;
        return true;
    }

    private static boolean isRenderingExtraView() {
        return AvelRuntimeManager.get().views().isRenderingView() || AvelFrameHooks.isRenderingRegion();
    }

//#if MC >= 26.3
    //$$ private static void drawHands(AvelWorldPhase handPhase, boolean translucent, RenderPass renderPass) {
        //$$ if (takeOverHands(handPhase)) AvelHandRenderer.draw(translucent, renderPass);
    //$$ }
//$$
    //$$ static void beginFrame() {
        //$$ wereHandsDrawnByPack = false;
    //$$ }
//$$
    //$$ public static void prepareHands() {
        //$$ if (AvelFrameHooks.isInFrame() && AvelWorld.runtime().isActive() && AvelHandRenderer.isVisible() && !isRenderingExtraView()) {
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
            AvelHandRenderer.render(translucent, AvelFrameHooks.frameInput().camera, handPartialTick);
        }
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
//#endif
}
