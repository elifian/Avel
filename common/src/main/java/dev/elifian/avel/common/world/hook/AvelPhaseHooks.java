package dev.elifian.avel.common.world.hook;

import dev.elifian.avel.common.runtime.material.AvelTranslucentEntityDraws;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.render.AvelEntityBatching;
import dev.elifian.avel.common.world.render.AvelParticles;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//#endif

public final class AvelPhaseHooks {
    private AvelPhaseHooks() {
    }

    public static void enterPhase(AvelWorldPhase phase) {
        if (AvelFrameHooks.isInFrame()) {
            AvelFrameHooks.announcePhase(phase, null);
        }
    }

    public static void onEntitiesSection() {
        enterPhase(AvelWorldPhase.ENTITIES);
        AvelTranslucentEntityDraws.beginCapture();
        AvelEntityBatching.begin();
    }

    public static void onTerrainSetupSection() {
        if (AvelFrameHooks.isInFrame()) {
            AvelWorld.runtime().beginTerrainSetup();
        }
    }

    public static void onLoaderSolidParticlesSection() {
        enterPhase(AvelWorldPhase.PARTICLES);
        AvelParticles.onLoaderSolidParticlesSection();
    }

//#if MC >= 1.21.1
    public static void onTranslucentSection(LightTexture lightTexture, Camera camera, float partialTick) {
        boolean holdsEntityDraws = AvelTranslucentEntityDraws.endCapture();
        if (AvelParticles.selectParticlesBeforeDeferred()) {
            enterPhase(AvelWorldPhase.PARTICLES);
            Minecraft.getInstance().particleEngine.render(lightTexture, camera, partialTick);
        }
        finishOpaqueGeometry(holdsEntityDraws);
    }
//#else
    //$$ public static void onTranslucentSection(PoseStack poseStack, LightTexture lightTexture, Camera camera,
            //$$ float partialTick) {
        //$$ boolean holdsEntityDraws = AvelTranslucentEntityDraws.endCapture();
        //$$ if (AvelParticles.selectParticlesBeforeDeferred()) {
            //$$ enterPhase(AvelWorldPhase.PARTICLES);
            //$$ Minecraft minecraft = Minecraft.getInstance();
            //$$ minecraft.particleEngine.render(poseStack, minecraft.renderBuffers().bufferSource(), lightTexture,
                    //$$ camera,
                    //$$ partialTick);
        //$$ }
        //$$ finishOpaqueGeometry(holdsEntityDraws);
    //$$ }
//#endif

    public static void onParticlesSection() {
        enterPhase(AvelWorldPhase.PARTICLES);
        AvelParticles.onParticlesSection();
    }

    public static void onLevelRenderEnd() {
        AvelHandHooks.drawTranslucentHands();
        enterPhase(AvelWorldPhase.COMPOSITE);
    }

    private static void finishOpaqueGeometry(boolean holdsEntityDraws) {
        AvelHandHooks.drawSolidHands();
        enterPhase(AvelWorldPhase.DEFERRED);
        if (holdsEntityDraws) {
            enterPhase(AvelWorldPhase.ENTITIES_TRANSLUCENT);
            AvelTranslucentEntityDraws.drawHeld();
        }
        enterPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT);
    }
}
