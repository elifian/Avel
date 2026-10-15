package dev.elifian.chaoslumen.common.world.hook;

import dev.elifian.chaoslumen.common.runtime.material.LumenTranslucentEntityDraws;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.render.LumenEntityBatching;
import dev.elifian.chaoslumen.common.world.render.LumenParticles;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//#endif

public final class LumenPhaseHooks {
    private LumenPhaseHooks() {
    }

    public static void enterPhase(LumenWorldPhase phase) {
        if (LumenFrameHooks.isInFrame()) {
            LumenFrameHooks.announcePhase(phase, null);
        }
    }

    public static void onEntitiesSection() {
        enterPhase(LumenWorldPhase.ENTITIES);
        LumenTranslucentEntityDraws.beginCapture();
        LumenEntityBatching.begin();
    }

    public static void onTerrainSetupSection() {
        if (LumenFrameHooks.isInFrame()) {
            LumenWorld.runtime().beginTerrainSetup();
        }
    }

    public static void onLoaderSolidParticlesSection() {
        enterPhase(LumenWorldPhase.PARTICLES);
        LumenParticles.onLoaderSolidParticlesSection();
    }

//#if MC >= 1.21.1
    public static void onTranslucentSection(LightTexture lightTexture, Camera camera, float partialTick) {
        boolean holdsEntityDraws = LumenTranslucentEntityDraws.endCapture();
        if (LumenParticles.selectParticlesBeforeDeferred()) {
            enterPhase(LumenWorldPhase.PARTICLES);
            Minecraft.getInstance().particleEngine.render(lightTexture, camera, partialTick);
        }
        finishOpaqueGeometry(holdsEntityDraws);
    }
//#else
    //$$ public static void onTranslucentSection(PoseStack poseStack, LightTexture lightTexture, Camera camera,
            //$$ float partialTick) {
        //$$ boolean holdsEntityDraws = LumenTranslucentEntityDraws.endCapture();
        //$$ if (LumenParticles.selectParticlesBeforeDeferred()) {
            //$$ enterPhase(LumenWorldPhase.PARTICLES);
            //$$ Minecraft minecraft = Minecraft.getInstance();
            //$$ minecraft.particleEngine.render(poseStack, minecraft.renderBuffers().bufferSource(), lightTexture,
                    //$$ camera,
                    //$$ partialTick);
        //$$ }
        //$$ finishOpaqueGeometry(holdsEntityDraws);
    //$$ }
//#endif

    public static void onParticlesSection() {
        enterPhase(LumenWorldPhase.PARTICLES);
        LumenParticles.onParticlesSection();
    }

    public static void onLevelRenderEnd() {
        LumenHandHooks.drawTranslucentHands();
        enterPhase(LumenWorldPhase.COMPOSITE);
    }

    private static void finishOpaqueGeometry(boolean holdsEntityDraws) {
        LumenHandHooks.drawSolidHands();
        enterPhase(LumenWorldPhase.DEFERRED);
        if (holdsEntityDraws) {
            enterPhase(LumenWorldPhase.ENTITIES_TRANSLUCENT);
            LumenTranslucentEntityDraws.drawHeld();
        }
        enterPhase(LumenWorldPhase.TERRAIN_TRANSLUCENT);
    }
}
