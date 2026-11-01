package dev.elifian.avel.common.world.hook;


import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.world.AvelFrameInput;
import dev.elifian.avel.common.world.AvelTerrainRemesher;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.render.AvelParticles;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
//#if MC < 26.3
import dev.elifian.avel.common.debug.AvelGlDebug;
//#endif
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostGlobals;
//#endif

public final class AvelFrameHooks {
    private static final AvelFrameInput FRAME_INPUT = new AvelFrameInput();

    private static AvelFrameInput regionInput;
    private static boolean isInFrame;
    private static boolean hasEnteredFinalPhase;
    private static AvelWorldPhase phase = AvelWorldPhase.FRAME_END;

    private AvelFrameHooks() {
    }

//#if MC >= 26.3
    //$$ public static void beginFrame(Matrix4f modelView, Matrix4f projection, Camera camera, ClientLevel level, LevelRenderer levelRenderer, float partialTick) {
//#else
    public static void beginFrame(Matrix4f modelView, Matrix4f projection, Camera camera, ClientLevel level, LevelRenderer levelRenderer, float partialTick, float handPartialTick) {
//#endif
        if (regionInput != null) {
            regionInput.levelRenderer = levelRenderer;
            return;
        }
        AvelParticles.beginFrame();
        RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();
        isInFrame = true;
        hasEnteredFinalPhase = false;
//#if MC >= 26.3
        //$$ AvelHandHooks.beginFrame();
//#else
        AvelHandHooks.beginFrame(handPartialTick);
//#endif
        AvelSkyHooks.beginFrame();
        FRAME_INPUT.set(modelView, projection, camera, level, levelRenderer, partialTick, ChaosClock.nanos(), mainTarget.width, mainTarget.height);
//#if MC >= 26.3
        //$$ ChaosGpuHostGlobals.toOpenGlProjection(projection, FRAME_INPUT.projection);
//#endif
        AvelTerrainRemesher.remeshIfStale();
        AvelWorld.control().beginFrame(partialTick);
        announcePhase(AvelWorldPhase.FRAME_BEGIN, FRAME_INPUT);
//#if MC >= 26.3
        //$$ AvelWorld.control().prepareModElements(FRAME_INPUT);
//#endif
    }

    public static void enterFinalPhase() {
        if (isInFrame && !hasEnteredFinalPhase) {
            hasEnteredFinalPhase = true;
            announcePhase(AvelWorldPhase.FINAL, null);
        }
    }

    public static void endFrame() {
        if (!isInFrame) return;
        enterFinalPhase();
//#if MC >= 26.3
        //$$ AvelHandHooks.finishHands();
//#endif
        isInFrame = false;
        announcePhase(AvelWorldPhase.FRAME_END, null);
        AvelWorld.control().endFrame();
    }

    public static boolean isInFrame() {
        return isInFrame;
    }

    public static boolean isRenderingRegion() {
        return regionInput != null;
    }

    public static void enterRegion(AvelFrameInput input) {
        regionInput = input;
    }

    public static void exitRegion() {
        regionInput = null;
    }

    public static AvelFrameInput frameInput() {
        return regionInput != null ? regionInput : FRAME_INPUT;
    }

    public static AvelFrameInput mainFrameInput() {
        return FRAME_INPUT;
    }

    public static AvelWorldPhase phase() {
        return phase;
    }

    static void announcePhase(AvelWorldPhase worldPhase, AvelFrameInput frameInput) {
//#if MC < 26.3
        AvelGlDebug.enterPhase(worldPhase);
//#endif
        phase = worldPhase;
        AvelWorld.control().enterPhase(worldPhase);
        AvelMaterialIds.resetAtPhaseBoundary();
        AvelWorld.runtime().enterPhase(worldPhase, frameInput);
        AvelWorld.control().phaseEntered(worldPhase);
    }
}
