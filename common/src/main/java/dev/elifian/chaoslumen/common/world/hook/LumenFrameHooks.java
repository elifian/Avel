package dev.elifian.chaoslumen.common.world.hook;

import dev.elifian.chaoslumen.common.debug.LumenGlDebug;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenTerrainRemesher;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.render.LumenParticles;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

public final class LumenFrameHooks {
    private static final LumenFrameInput FRAME_INPUT = new LumenFrameInput();

    private static boolean isInFrame;
    private static boolean hasEnteredFinalPhase;

    private LumenFrameHooks() {
    }

    public static void beginFrame(Matrix4f modelView, Matrix4f projection, Camera camera, float partialTick,
            float handPartialTick) {
        LumenParticles.beginFrame();
        RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();
        isInFrame = true;
        hasEnteredFinalPhase = false;
        LumenHandHooks.beginFrame(handPartialTick);
        LumenSkyHooks.beginFrame();
        FRAME_INPUT.set(modelView, projection, camera, partialTick, Util.getNanos(), mainTarget.width,
                mainTarget.height);
        LumenTerrainRemesher.remeshIfStale();
        LumenWorld.control().beginFrame(partialTick);
        announcePhase(LumenWorldPhase.FRAME_BEGIN, FRAME_INPUT);
    }

    public static void enterFinalPhase() {
        if (isInFrame && !hasEnteredFinalPhase) {
            hasEnteredFinalPhase = true;
            announcePhase(LumenWorldPhase.FINAL, null);
        }
    }

    public static void endFrame() {
        if (!isInFrame) {
            return;
        }
        enterFinalPhase();
        isInFrame = false;
        announcePhase(LumenWorldPhase.FRAME_END, null);
        LumenWorld.control().endFrame();
    }

    public static boolean isInFrame() {
        return isInFrame;
    }

    public static LumenFrameInput frameInput() {
        return FRAME_INPUT;
    }

    static void announcePhase(LumenWorldPhase phase, LumenFrameInput frameInput) {
        LumenGlDebug.enterPhase(phase);
        LumenWorld.control().enterPhase(phase);
        LumenMaterialIds.resetAtPhaseBoundary();
        LumenWorld.runtime().enterPhase(phase, frameInput);
        LumenWorld.control().phaseEntered(phase);
    }
}
