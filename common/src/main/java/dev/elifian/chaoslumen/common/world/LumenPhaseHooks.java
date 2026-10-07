package dev.elifian.chaoslumen.common.world;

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
        if (LumenParticles.selectParticlesBeforeDeferred()) {
            enterPhase(LumenWorldPhase.PARTICLES);
            Minecraft.getInstance().particleEngine.render(lightTexture, camera, partialTick);
        }
        finishOpaqueGeometry();
    }
//#else
    //$$ public static void onTranslucentSection(PoseStack poseStack, LightTexture lightTexture, Camera camera,
            //$$ float partialTick) {
        //$$ if (LumenParticles.selectParticlesBeforeDeferred()) {
            //$$ enterPhase(LumenWorldPhase.PARTICLES);
            //$$ Minecraft minecraft = Minecraft.getInstance();
            //$$ minecraft.particleEngine.render(poseStack, minecraft.renderBuffers().bufferSource(), lightTexture, camera,
                    //$$ partialTick);
        //$$ }
        //$$ finishOpaqueGeometry();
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

    private static void finishOpaqueGeometry() {
        LumenHandHooks.drawSolidHands();
        enterPhase(LumenWorldPhase.DEFERRED);
        enterPhase(LumenWorldPhase.TERRAIN_TRANSLUCENT);
    }
}
