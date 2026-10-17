package dev.elifian.avel.common.world.hook;

import dev.elifian.avel.common.debug.AvelGlDebug;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.world.AvelFrameInput;
import dev.elifian.avel.common.world.AvelTerrainRemesher;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.render.AvelParticles;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

public final class AvelFrameHooks {
    private static final AvelFrameInput FRAME_INPUT = new AvelFrameInput();

    private static boolean isInFrame;
    private static boolean hasEnteredFinalPhase;

    private AvelFrameHooks() {
    }

    public static void beginFrame(Matrix4f modelView, Matrix4f projection, Camera camera, float partialTick,
            float handPartialTick) {
        AvelParticles.beginFrame();
        RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();
        isInFrame = true;
        hasEnteredFinalPhase = false;
        AvelHandHooks.beginFrame(handPartialTick);
        AvelSkyHooks.beginFrame();
        FRAME_INPUT.set(modelView, projection, camera, partialTick, Util.getNanos(), mainTarget.width,
                mainTarget.height);
        AvelTerrainRemesher.remeshIfStale();
        AvelWorld.control().beginFrame(partialTick);
        announcePhase(AvelWorldPhase.FRAME_BEGIN, FRAME_INPUT);
    }

    public static void enterFinalPhase() {
        if (isInFrame && !hasEnteredFinalPhase) {
            hasEnteredFinalPhase = true;
            announcePhase(AvelWorldPhase.FINAL, null);
        }
    }

    public static void endFrame() {
        if (!isInFrame) {
            return;
        }
        enterFinalPhase();
        isInFrame = false;
        announcePhase(AvelWorldPhase.FRAME_END, null);
        AvelWorld.control().endFrame();
    }

    public static boolean isInFrame() {
        return isInFrame;
    }

    public static AvelFrameInput frameInput() {
        return FRAME_INPUT;
    }

    static void announcePhase(AvelWorldPhase phase, AvelFrameInput frameInput) {
        AvelGlDebug.enterPhase(phase);
        AvelWorld.control().enterPhase(phase);
        AvelMaterialIds.resetAtPhaseBoundary();
        AvelWorld.runtime().enterPhase(phase, frameInput);
        AvelWorld.control().phaseEntered(phase);
    }
}
