package dev.elifian.avel.common.world.hook;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.runtime.draw.AvelParticles;
import dev.elifian.avel.common.runtime.host.AvelFrameInput;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.avel.common.world.AvelTerrainRemesher;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostGlobals;
//#endif

public final class AvelFrameHooks {
    private AvelFrameHooks() {
    }

//#if MC >= 26.3
    //$$ public static void beginFrame(Matrix4f modelView, Matrix4f projection, Camera camera, ClientLevel level, LevelRenderer levelRenderer, float partialTick) {
//#else
    public static void beginFrame(Matrix4f modelView, Matrix4f projection, Camera camera, ClientLevel level, LevelRenderer levelRenderer, float partialTick, float handPartialTick) {
//#endif
        if (AvelWorldFrame.isRenderingRegion()) {
            AvelWorldFrame.frameInput().levelRenderer = levelRenderer;
            return;
        }
        AvelParticles.beginFrame();
        RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();
        AvelWorldFrame.begin();
//#if MC >= 26.3
        //$$ AvelHandHooks.beginFrame();
//#else
        AvelHandHooks.beginFrame(handPartialTick);
//#endif
        AvelSkyHooks.beginFrame();
        AvelFrameInput frameInput = AvelWorldFrame.mainFrameInput();
        frameInput.set(modelView, projection, camera, level, levelRenderer, partialTick, ChaosClock.nanos(), mainTarget.width, mainTarget.height);
//#if MC >= 26.3
        //$$ ChaosGpuHostGlobals.toOpenGlProjection(projection, frameInput.projection);
//#endif
        AvelTerrainRemesher.remeshIfStale();
        AvelWorld.control().beginFrame(partialTick);
        AvelWorldFrame.announcePhase(AvelWorldPhase.FRAME_BEGIN, frameInput);
//#if MC >= 26.3
        //$$ AvelWorld.control().prepareModElements(frameInput);
//#endif
    }

    public static void endFrame() {
        if (!AvelWorldFrame.isInFrame()) return;
        AvelWorldFrame.enterFinalPhase();
//#if MC >= 26.3
        //$$ AvelHandHooks.finishHands();
//#endif
        AvelWorldFrame.end();
        AvelWorld.control().endFrame();
    }
}
